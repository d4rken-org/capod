package eu.darken.capod.main.ui.devicesettings

import eu.darken.capod.common.compose.preview.MOCK_NOW
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.AapSection
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.ConnectionStatus
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.cache.CachedDeviceState
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapPodState
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class DeviceSettingsConnectionStatusTest : BaseTest() {

    private val address = "AA:BB:CC:DD:EE:FF"

    private fun cache(
        cachedAddress: String? = address,
        deviceName: String? = "AirPods Pro",
    ) = CachedDeviceState(
        profileId = "profile",
        model = PodModel.AIRPODS_PRO2,
        address = cachedAddress,
        left = CachedDeviceState.CachedBatterySlot(0.5f, MOCK_NOW),
        deviceName = deviceName,
        lastSeenAt = MOCK_NOW,
    )

    private fun device(
        nearby: Boolean = false,
        aap: AapPodState.ConnectionState? = null,
        pairedDevice: Boolean = true,
        model: PodModel = PodModel.AIRPODS_PRO2,
        cached: CachedDeviceState? = null,
    ) = PodDevice(
        profileId = "profile",
        label = "My AirPods Pro",
        ble = if (nearby) MockPodDataProvider.airPodsProFullCharge() else null,
        aap = aap?.let { AapPodState(connectionState = it) },
        profileAddress = if (pairedDevice) address else null,
        profileModel = model,
        cached = cached,
    )

    private fun state(device: PodDevice?, classic: Boolean = false) = DeviceSettingsViewModel.State(
        device = device,
        isClassicallyConnected = classic,
    )

    private fun status(device: PodDevice?, classic: Boolean = false) = state(device, classic).connectionStatus

    @Test
    fun `no device or no paired device has no status`() {
        status(null).shouldBeNull()
        status(device(pairedDevice = false), classic = true).shouldBeNull()
        status(device(pairedDevice = false, cached = cache()), classic = true).shouldBeNull()
    }

    @Test
    fun `not seen and not connected is not nearby`() {
        status(device()) shouldBe ConnectionStatus.NOT_NEARBY
    }

    @Test
    fun `seen over BLE but not connected is nearby`() {
        status(device(nearby = true)) shouldBe ConnectionStatus.NEARBY
    }

    @Test
    fun `audio connection without AAP is connected`() {
        status(device(nearby = true), classic = true) shouldBe ConnectionStatus.CONNECTED
        status(device(), classic = true) shouldBe ConnectionStatus.CONNECTED
    }

    @Test
    fun `AAP handshake in progress is connecting`() {
        status(device(aap = AapPodState.ConnectionState.HANDSHAKING), classic = true) shouldBe ConnectionStatus.CONNECTING
        status(device(aap = AapPodState.ConnectionState.HANDSHAKING)) shouldBe ConnectionStatus.CONNECTING
    }

    @Test
    fun `a CONNECTING session is not shown as connecting`() {
        status(device(aap = AapPodState.ConnectionState.CONNECTING), classic = true) shouldBe ConnectionStatus.CONNECTED
        status(device(nearby = true, aap = AapPodState.ConnectionState.CONNECTING)) shouldBe ConnectionStatus.NEARBY
        status(device(aap = AapPodState.ConnectionState.CONNECTING)) shouldBe ConnectionStatus.NOT_NEARBY
    }

    @Test
    fun `ready AAP session is directly connected`() {
        status(device(aap = AapPodState.ConnectionState.READY), classic = true) shouldBe
            ConnectionStatus.DIRECTLY_CONNECTED
        status(device(aap = AapPodState.ConnectionState.READY)) shouldBe ConnectionStatus.DIRECTLY_CONNECTED
    }

    @Test
    fun `cached AAP device info for this address means AAP worked before`() {
        state(device(cached = cache())).hadAapSessionBefore shouldBe true
        state(device(aap = AapPodState.ConnectionState.HANDSHAKING, cached = cache())).hadAapSessionBefore shouldBe true
    }

    @Test
    fun `no or battery-only cache means AAP never worked`() {
        state(device()).hadAapSessionBefore shouldBe false
        state(device(cached = cache(deviceName = null))).hadAapSessionBefore shouldBe false
    }

    @Test
    fun `cached device info from another address does not count`() {
        state(device(cached = cache(cachedAddress = "11:22:33:44:55:66"))).hadAapSessionBefore shouldBe false
    }

    @Test
    fun `missing sections are listed while connected without a ready session`() {
        state(device(), classic = true).missingAapSections shouldContainExactly
            listOf(AapSection.NOISE_CONTROL, AapSection.SOUND, AapSection.CONTROLS)
        state(device(aap = AapPodState.ConnectionState.HANDSHAKING), classic = true).missingAapSections shouldContainExactly
            listOf(AapSection.NOISE_CONTROL, AapSection.SOUND, AapSection.CONTROLS)
    }

    @Test
    fun `no missing sections when not connected or directly connected`() {
        state(device()).missingAapSections.shouldBeEmpty()
        state(device(nearby = true)).missingAapSections.shouldBeEmpty()
        state(device(aap = AapPodState.ConnectionState.READY), classic = true).missingAapSections.shouldBeEmpty()
    }

    @Test
    fun `missing sections follow the model's features`() {
        state(device(model = PodModel.UNKNOWN), classic = true).missingAapSections.shouldBeEmpty()
        val ancOnly = PodModel.entries.first {
            val f = it.features
            f.hasAncControl && !f.hasPersonalizedVolume && !f.hasToneVolume && !f.hasMicrophoneMode &&
                !f.hasCustomEq && !f.hasStemConfig && !f.hasEndCallMuteMic && !f.hasPressSpeed &&
                !f.hasPressHoldDuration && !f.hasVolumeSwipe && !f.hasVolumeSwipeLength
        }
        state(device(model = ancOnly), classic = true).missingAapSections shouldContainExactly listOf(AapSection.NOISE_CONTROL)
    }
}
