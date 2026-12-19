package eu.darken.capod.monitor.core.aap

import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapDeviceInfo
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.upgrade.fakeUpgradeRepo

class EarDetectionSenderTest : BaseTest() {

    private val address = "AA:AA:AA:AA:AA:AA"

    private val allStates = MutableStateFlow<Map<String, AapPodState>>(emptyMap())
    private val profiles = MutableStateFlow<List<DeviceProfile>>(emptyList())
    private val aapManager = mockk<AapConnectionManager>(relaxed = true) {
        every { this@mockk.allStates } returns this@EarDetectionSenderTest.allStates
    }
    private val profilesRepo = mockk<DeviceProfilesRepo>(relaxed = true) {
        every { this@mockk.profiles } returns this@EarDetectionSenderTest.profiles
    }

    private fun profile(
        autoPlay: Boolean = false,
        autoPause: Boolean = false,
        model: PodModel = PodModel.AIRPODS_PRO2,
    ) = AppleDeviceProfile(
        label = "Test",
        model = model,
        address = address,
        autoPlay = autoPlay,
        autoPause = autoPause,
    )

    private fun state(
        earDetection: Boolean? = null,
        sessionId: Long? = 1L,
        connectionState: AapPodState.ConnectionState = AapPodState.ConnectionState.READY,
        modelNumber: String? = null,
    ) = AapPodState(
        connectionState = connectionState,
        sessionId = sessionId,
        deviceInfo = modelNumber?.let {
            AapDeviceInfo(name = "AirPods", modelNumber = it, manufacturer = "Apple Inc.", serialNumber = "X", firmwareVersion = "1")
        },
        settings = earDetection
            ?.let { mapOf(AapSetting.EarDetectionEnabled::class to AapSetting.EarDetectionEnabled(it)) }
            ?: emptyMap(),
    )

    private fun setState(state: AapPodState) {
        allStates.value = mapOf(address to state)
    }

    private val isPro = MutableStateFlow(true)

    private fun TestScope.startSender() = launch {
        EarDetectionSender(aapManager, profilesRepo, fakeUpgradeRepo(isPro)).monitor().collect {}
    }

    private fun verifyEnableSent(times: Int, sessionId: Long = 1L) = coVerify(exactly = times) {
        aapManager.sendCommand(address, AapCommand.SetEarDetectionEnabled(true), sessionId)
    }

    private fun verifyNothingSent() = coVerify(exactly = 0) { aapManager.sendCommand(any(), any(), any()) }

    @Test
    fun `enables ear detection when auto-play is on and the device reports it off`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPlay = true))
        setState(state(earDetection = false))

        val job = startSender()
        advanceUntilIdle()

        verifyEnableSent(1)
        job.cancel()
    }

    @Test
    fun `auto-pause alone is enough`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPause = true))
        setState(state(earDetection = false))

        val job = startSender()
        advanceUntilIdle()

        verifyEnableSent(1)
        job.cancel()
    }

    @Test
    fun `enables ear detection when the device has not reported the setting`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPlay = true))
        setState(state(earDetection = null))

        val job = startSender()
        advanceUntilIdle()

        verifyEnableSent(1)
        job.cancel()
    }

    @Test
    fun `leaves a device that reports it on alone for the whole session`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPlay = true))
        setState(state(earDetection = true))

        val job = startSender()
        advanceUntilIdle()
        setState(state(earDetection = false))
        advanceUntilIdle()

        verifyNothingSent()
        job.cancel()
    }

    @Test
    fun `sends once per session even if the device reports it off again`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPlay = true))
        setState(state(earDetection = false))

        val job = startSender()
        advanceUntilIdle()
        setState(state(earDetection = true))
        advanceUntilIdle()
        setState(state(earDetection = false))
        advanceUntilIdle()

        verifyEnableSent(1)
        job.cancel()
    }

    @Test
    fun `turning the reactions off and on again within a session re-arms it`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPlay = true))
        setState(state(earDetection = false))

        val job = startSender()
        advanceUntilIdle()
        profiles.value = listOf(profile())
        advanceUntilIdle()
        profiles.value = listOf(profile(autoPlay = true))
        advanceUntilIdle()

        verifyEnableSent(2)
        job.cancel()
    }

    @Test
    fun `enabling auto-play while connected sends once`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile())
        setState(state(earDetection = false))

        val job = startSender()
        advanceUntilIdle()
        verifyNothingSent()

        profiles.value = listOf(profile(autoPlay = true))
        advanceUntilIdle()
        verifyEnableSent(1)

        job.cancel()
    }

    @Test
    fun `sends again in a new session`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPlay = true))
        setState(state(earDetection = false, sessionId = 1L))

        val job = startSender()
        advanceUntilIdle()
        setState(state(connectionState = AapPodState.ConnectionState.DISCONNECTED, sessionId = null))
        advanceUntilIdle()
        setState(state(earDetection = false, sessionId = 2L))
        advanceUntilIdle()

        verifyEnableSent(1, sessionId = 1L)
        verifyEnableSent(1, sessionId = 2L)
        job.cancel()
    }

    @Test
    fun `never disables ear detection when both reactions are off`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile())
        setState(state(earDetection = true))

        val job = startSender()
        advanceUntilIdle()
        setState(state(earDetection = false))
        advanceUntilIdle()

        verifyNothingSent()
        job.cancel()
    }

    @Test
    fun `skips sessions that are not ready`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPlay = true))
        setState(state(earDetection = false, connectionState = AapPodState.ConnectionState.HANDSHAKING))

        val job = startSender()
        advanceUntilIdle()

        verifyNothingSent()
        job.cancel()
    }

    @Test
    fun `skips models without an ear detection toggle`() = runTest(UnconfinedTestDispatcher()) {
        val model = PodModel.entries.first { it != PodModel.UNKNOWN && !it.features.hasEarDetectionToggle }
        profiles.value = listOf(profile(autoPlay = true, model = model))
        setState(state(earDetection = false))

        val job = startSender()
        advanceUntilIdle()

        verifyNothingSent()
        job.cancel()
    }

    @Test
    fun `resolves an unknown profile model from the session's device info`() = runTest(UnconfinedTestDispatcher()) {
        profiles.value = listOf(profile(autoPlay = true, model = PodModel.UNKNOWN))
        setState(state(earDetection = false))

        val job = startSender()
        advanceUntilIdle()
        verifyNothingSent()

        setState(state(earDetection = false, modelNumber = "A2699"))
        advanceUntilIdle()
        verifyEnableSent(1)

        job.cancel()
    }

    @Test
    fun `without Pro a stored auto-play doesn't turn ear detection on`() = runTest(UnconfinedTestDispatcher()) {
        isPro.value = false
        profiles.value = listOf(profile(autoPlay = true))
        setState(state(earDetection = false))

        val job = startSender()
        advanceUntilIdle()

        verifyNothingSent()
        job.cancel()
    }
}
