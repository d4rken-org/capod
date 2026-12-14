package eu.darken.capod.common.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.TestTimeSource
import testhelpers.coroutine.TestDispatcherProvider
import java.time.Duration

class BluetoothManager2Test : BaseTest() {

    private val deviceA = mockk<BluetoothDevice>().apply {
        every { address } returns ADDRESS_A
        every { name } returns "Pods A"
    }
    private val deviceB = mockk<BluetoothDevice>().apply {
        every { address } returns ADDRESS_B
        every { name } returns "Pods B"
    }
    private val btAdapter = mockk<BluetoothAdapter>().apply {
        every { bondedDevices } returns setOf(deviceA, deviceB)
    }
    private val btManager = mockk<BluetoothManager>().apply {
        every { adapter } returns btAdapter
    }
    private val timeSource = TestTimeSource()

    // Unconfined, so the appScope.launch bodies of the mark* methods complete in place.
    private val appScope = CoroutineScope(UnconfinedTestDispatcher())

    @AfterEach
    fun teardown() {
        appScope.cancel()
    }

    private fun create() = BluetoothManager2(
        appScope = appScope,
        dispatcherProvider = TestDispatcherProvider(),
        context = mockk<Context>(),
        manager = btManager,
        timeSource = timeSource,
    )

    private suspend fun BluetoothManager2.bonded(address: BluetoothAddress) =
        bondedDevices().first().single { it.address == address }

    /**
     * A bonded device is not necessarily a connected one, so querying bonded devices must not put a
     * timestamp into the cache that [BluetoothManager2.connectedDevices] later reads as a connect
     * time.
     */
    @Test
    fun `querying bonded devices does not cache a timestamp`() = runTest {
        val manager = create()

        manager.bonded(ADDRESS_A).seenFirstAt shouldBe timeSource.now()

        timeSource.advanceBy(Duration.ofSeconds(60))

        manager.bonded(ADDRESS_A).seenFirstAt shouldBe timeSource.now()
    }

    /**
     * The ACL broadcast arrives whether or not anything is collecting the connected-devices flow,
     * so the stamp it leaves has to survive until the device disconnects.
     */
    @Test
    fun `an ACL connect stamp survives the passage of time`() = runTest {
        val manager = create()
        val connectedAt = timeSource.now()

        manager.markDeviceConnected(ADDRESS_A)

        timeSource.advanceBy(Duration.ofSeconds(60))

        manager.bonded(ADDRESS_A).seenFirstAt shouldBe connectedAt
    }

    @Test
    fun `a repeated ACL connect keeps the first stamp`() = runTest {
        val manager = create()
        val connectedAt = timeSource.now()

        manager.markDeviceConnected(ADDRESS_A)

        timeSource.advanceBy(Duration.ofSeconds(60))
        manager.markDeviceConnected(ADDRESS_A)

        manager.bonded(ADDRESS_A).seenFirstAt shouldBe connectedAt
    }

    @Test
    fun `an ACL disconnect drops the stamp`() = runTest {
        val manager = create()

        manager.markDeviceConnected(ADDRESS_A)

        timeSource.advanceBy(Duration.ofSeconds(60))
        manager.markDeviceDisconnected(ADDRESS_A)

        manager.bonded(ADDRESS_A).seenFirstAt shouldBe timeSource.now()
    }

    @Test
    fun `an accepted A2DP request is accepted`() {
        combine(a2dp = NudgeRouteOutcome.ACCEPTED, headset = NudgeRouteOutcome.SKIPPED) shouldBe
            NudgeAttemptResult.Accepted
    }

    @Test
    fun `an accepted HEADSET request is accepted after an A2DP refusal`() {
        combine(a2dp = NudgeRouteOutcome.REFUSED, headset = NudgeRouteOutcome.ACCEPTED) shouldBe
            NudgeAttemptResult.Accepted
    }

    @Test
    fun `an accepted HEADSET request is accepted while A2DP is connected`() {
        combine(a2dp = NudgeRouteOutcome.SKIPPED, headset = NudgeRouteOutcome.ACCEPTED) shouldBe
            NudgeAttemptResult.Accepted
    }

    @Test
    fun `a security refusal without BLUETOOTH_CONNECT is a missing permission`() {
        combine(
            a2dp = NudgeRouteOutcome.SECURITY_EXCEPTION,
            headset = NudgeRouteOutcome.SECURITY_EXCEPTION,
            missingBluetoothConnect = true,
        ) shouldBe NudgeAttemptResult.UnavailableMissingPermission
        combine(
            a2dp = NudgeRouteOutcome.FAILED,
            headset = NudgeRouteOutcome.SECURITY_EXCEPTION,
            missingBluetoothConnect = true,
        ) shouldBe NudgeAttemptResult.UnavailableMissingPermission
    }

    @Test
    fun `security refusals on both routes are a hidden API failure`() {
        combine(a2dp = NudgeRouteOutcome.SECURITY_EXCEPTION, headset = NudgeRouteOutcome.SECURITY_EXCEPTION) shouldBe
            NudgeAttemptResult.UnavailableHiddenApi
    }

    @Test
    fun `a missing A2DP method and a HEADSET security refusal are a hidden API failure`() {
        combine(a2dp = NudgeRouteOutcome.METHOD_MISSING, headset = NudgeRouteOutcome.SECURITY_EXCEPTION) shouldBe
            NudgeAttemptResult.UnavailableHiddenApi
    }

    @Test
    fun `an A2DP refusal and a HEADSET security refusal are only rejected`() {
        combine(a2dp = NudgeRouteOutcome.REFUSED, headset = NudgeRouteOutcome.SECURITY_EXCEPTION) shouldBe
            NudgeAttemptResult.Rejected
    }

    @Test
    fun `a HEADSET security refusal while A2DP is connected is only rejected`() {
        combine(a2dp = NudgeRouteOutcome.SKIPPED, headset = NudgeRouteOutcome.SECURITY_EXCEPTION) shouldBe
            NudgeAttemptResult.Rejected
    }

    @Test
    fun `a HEADSET security refusal after an A2DP proxy failure is only rejected`() {
        combine(a2dp = NudgeRouteOutcome.FAILED, headset = NudgeRouteOutcome.SECURITY_EXCEPTION) shouldBe
            NudgeAttemptResult.Rejected
    }

    @Test
    fun `refusals and failures without a security exception are rejected`() {
        combine(a2dp = NudgeRouteOutcome.REFUSED, headset = NudgeRouteOutcome.REFUSED) shouldBe
            NudgeAttemptResult.Rejected
        combine(a2dp = NudgeRouteOutcome.SECURITY_EXCEPTION, headset = NudgeRouteOutcome.FAILED) shouldBe
            NudgeAttemptResult.Rejected
        combine(
            a2dp = NudgeRouteOutcome.METHOD_MISSING,
            headset = NudgeRouteOutcome.REFUSED,
            missingBluetoothConnect = true,
        ) shouldBe NudgeAttemptResult.Rejected
    }

    @Test
    fun `devices connected for media only count as connected`() {
        BluetoothManager2.mergeProfileDevices(headset = emptySet(), a2dp = setOf(deviceA)) shouldContainExactly
            setOf(deviceA)
    }

    @Test
    fun `devices connected on both profiles are listed once`() {
        val deviceAOnA2dp = mockk<BluetoothDevice>().apply { every { address } returns ADDRESS_A }

        BluetoothManager2.mergeProfileDevices(
            headset = setOf(deviceA),
            a2dp = setOf(deviceAOnA2dp, deviceB),
        ).map { it.address } shouldContainExactly listOf(ADDRESS_A, ADDRESS_B)
    }

    @Test
    fun `merged devices are ordered by address whichever profile they are on`() {
        BluetoothManager2.mergeProfileDevices(headset = setOf(deviceB), a2dp = setOf(deviceA))
            .map { it.address } shouldContainExactly listOf(ADDRESS_A, ADDRESS_B)
    }

    @Test
    fun `an A2DP failure publishes no A2DP devices until the retry recovers`() = runTest {
        var subscriptions = 0
        val source = flow {
            if (subscriptions++ == 0) throw IllegalStateException("proxy query failed")
            emit(setOf(ADDRESS_A))
            awaitCancellation()
        }

        BluetoothManager2.retryA2dpFailures(source).take(2).toList() shouldBe listOf(emptySet(), setOf(ADDRESS_A))
        currentTime shouldBe 3_000
    }

    @Test
    fun `repeated A2DP failures keep publishing no devices with a growing delay`() = runTest {
        val source = flow<Set<String>> { throw IllegalStateException("proxy query failed") }

        BluetoothManager2.retryA2dpFailures(source).take(3).toList() shouldBe List(3) { emptySet() }
        currentTime shouldBe 9_000
    }

    @Test
    fun `a missing permission on A2DP is rethrown for the shared retry`() = runTest {
        shouldThrow<SecurityException> {
            BluetoothManager2.retryA2dpFailures(flow<Set<String>> { throw SecurityException("BLUETOOTH_CONNECT") })
                .toList()
        }
    }

    private fun combine(
        a2dp: NudgeRouteOutcome,
        headset: NudgeRouteOutcome,
        missingBluetoothConnect: Boolean = false,
    ) = BluetoothManager2.combineNudgeOutcomes(a2dp, headset, missingBluetoothConnect)

    companion object {
        private const val ADDRESS_A = "AA:BB:CC:DD:EE:F1"
        private const val ADDRESS_B = "AA:BB:CC:DD:EE:F2"
    }
}
