package eu.darken.capod.main.ui.devicesettings

import eu.darken.capod.common.compose.preview.MOCK_NOW
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.ConnectionStatus
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.cache.CachedDeviceState
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapPodState
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class DeviceSettingsConnectionStatusTest : BaseTest() {

    private val address = "AA:BB:CC:DD:EE:FF"

    private fun device(
        nearby: Boolean = false,
        aap: AapPodState.ConnectionState? = null,
        pairedDevice: Boolean = true,
        cachedDeviceName: String? = null,
    ) = PodDevice(
        profileId = "profile",
        label = "My AirPods Pro",
        ble = if (nearby) MockPodDataProvider.airPodsProFullCharge() else null,
        aap = aap?.let { AapPodState(connectionState = it) },
        profileAddress = if (pairedDevice) address else null,
        profileModel = PodModel.AIRPODS_PRO2,
        cached = cachedDeviceName?.let {
            CachedDeviceState(profileId = "profile", model = PodModel.AIRPODS_PRO2, address = address, deviceName = it, lastSeenAt = MOCK_NOW)
        },
    )

    private fun status(device: PodDevice?, classic: Boolean = false) = DeviceSettingsViewModel.State(
        device = device,
        isClassicallyConnected = classic,
    ).connectionStatus

    @Test
    fun `no device or no paired device has no status`() {
        status(null).shouldBeNull()
        status(device(pairedDevice = false), classic = true).shouldBeNull()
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
    }

    @Test
    fun `AAP socket still opening stays connected`() {
        status(device(aap = AapPodState.ConnectionState.CONNECTING), classic = true) shouldBe ConnectionStatus.CONNECTED
    }

    @Test
    fun `ready AAP session is directly connected`() {
        status(device(aap = AapPodState.ConnectionState.READY), classic = true) shouldBe
            ConnectionStatus.DIRECTLY_CONNECTED
    }

    @Test
    fun `cached AAP device info means AAP worked before`() {
        DeviceSettingsViewModel.State(device = device(cachedDeviceName = "AirPods Pro")).hadAapSessionBefore shouldBe true
        DeviceSettingsViewModel.State(
            device = device(aap = AapPodState.ConnectionState.CONNECTING, cachedDeviceName = "AirPods Pro"),
        ).hadAapSessionBefore shouldBe true
        DeviceSettingsViewModel.State(device = device()).hadAapSessionBefore shouldBe false
    }
}
