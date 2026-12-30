package eu.darken.capod.main.ui.overview.cards

import eu.darken.capod.common.compose.preview.MOCK_NOW
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.main.ui.overview.cards.components.DeviceFreshness
import eu.darken.capod.main.ui.overview.cards.components.DeviceReach
import eu.darken.capod.main.ui.overview.cards.components.deviceFreshnessOf
import eu.darken.capod.main.ui.overview.cards.components.deviceReachOf
import eu.darken.capod.monitor.core.BleKeyState
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.cache.CachedDeviceState
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapPodState
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class DeviceStatusFooterTest : BaseTest() {

    private fun device(
        nearby: Boolean = false,
        aap: AapPodState.ConnectionState? = null,
        keyState: BleKeyState = BleKeyState.NONE,
        systemConnected: Boolean = false,
        cached: CachedDeviceState? = null,
    ) = PodDevice(
        profileId = "profile",
        ble = if (nearby) MockPodDataProvider.airPodsProFullCharge() else null,
        aap = aap?.let { AapPodState(connectionState = it) },
        cached = cached,
        profileAddress = "AA:BB:CC:DD:EE:FF",
        profileModel = PodModel.AIRPODS_PRO2,
        profileKeyState = keyState,
        isSystemConnected = systemConnected,
    )

    private fun cache(withBattery: Boolean = true) = CachedDeviceState(
        profileId = "profile",
        model = PodModel.AIRPODS_PRO2,
        address = "AA:BB:CC:DD:EE:FF",
        left = if (withBattery) CachedDeviceState.CachedBatterySlot(0.5f, MOCK_NOW.minusSeconds(720)) else null,
        lastSeenAt = MOCK_NOW.minusSeconds(720),
    )

    @Test
    fun `reach follows the device settings status order`() {
        deviceReachOf(device()) shouldBe DeviceReach.NOT_NEARBY
        deviceReachOf(device(nearby = true)) shouldBe DeviceReach.NEARBY
        deviceReachOf(device(nearby = true, systemConnected = true)) shouldBe DeviceReach.CONNECTED
        deviceReachOf(device(nearby = true, aap = AapPodState.ConnectionState.HANDSHAKING)) shouldBe DeviceReach.CONNECTING
        deviceReachOf(device(nearby = true, systemConnected = true, aap = AapPodState.ConnectionState.READY)) shouldBe
            DeviceReach.DIRECTLY_CONNECTED
    }

    @Test
    fun `a ready direct link counts without any BLE advertisement`() {
        deviceReachOf(device(aap = AapPodState.ConnectionState.READY)) shouldBe DeviceReach.DIRECTLY_CONNECTED
    }

    @Test
    fun `stored identity keys don't change the status`() {
        deviceReachOf(device(nearby = true, keyState = BleKeyState.IRK_AND_ENCRYPTED)) shouldBe DeviceReach.NEARBY
        deviceReachOf(device(aap = AapPodState.ConnectionState.HANDSHAKING, keyState = BleKeyState.IRK_ONLY)) shouldBe
            DeviceReach.CONNECTING
    }

    @Test
    fun `a phone-connected device without live data reads as connected, not absent`() {
        deviceReachOf(device(systemConnected = true, cached = cache())) shouldBe DeviceReach.CONNECTED
    }

    @Test
    fun `live battery from BLE reads as live even with an older cache behind it`() {
        deviceFreshnessOf(device(nearby = true)) shouldBe DeviceFreshness.LIVE
        deviceFreshnessOf(device(nearby = true, cached = cache())) shouldBe DeviceFreshness.LIVE
    }

    @Test
    fun `a cached value shown on a live device reads as last known`() {
        deviceFreshnessOf(device(aap = AapPodState.ConnectionState.READY, cached = cache())) shouldBe DeviceFreshness.LAST_KNOWN
    }

    @Test
    fun `no battery value means no freshness claim`() {
        deviceFreshnessOf(device(aap = AapPodState.ConnectionState.HANDSHAKING)) shouldBe DeviceFreshness.NONE
        deviceFreshnessOf(device()) shouldBe DeviceFreshness.NONE
        deviceFreshnessOf(device(cached = cache(withBattery = false))) shouldBe DeviceFreshness.NONE
    }

    @Test
    fun `an absent device with cached battery reads as last known`() {
        deviceFreshnessOf(device(cached = cache())) shouldBe DeviceFreshness.LAST_KNOWN
        deviceFreshnessOf(device(systemConnected = true, cached = cache())) shouldBe DeviceFreshness.LAST_KNOWN
    }

    @Test
    fun `live earbuds with the case value from cache read as last known`() {
        val device = PodDevice(
            profileId = "profile",
            ble = MockPodDataProvider.airPodsProLowBattery(),
            aap = null,
            cached = cache().copy(case = CachedDeviceState.CachedBatterySlot(0.4f, MOCK_NOW.minusSeconds(7200))),
            profileAddress = "AA:BB:CC:DD:EE:FF",
            profileModel = PodModel.AIRPODS_PRO2,
        )
        deviceFreshnessOf(device) shouldBe DeviceFreshness.LAST_KNOWN
    }

    @Test
    fun `battery pushed over the direct link reads as live`() {
        val device = PodDevice(
            profileId = "profile",
            ble = null,
            aap = AapPodState(
                connectionState = AapPodState.ConnectionState.READY,
                batteries = mapOf(
                    AapPodState.BatteryType.LEFT to battery(AapPodState.BatteryType.LEFT),
                    AapPodState.BatteryType.RIGHT to battery(AapPodState.BatteryType.RIGHT),
                    AapPodState.BatteryType.CASE to battery(AapPodState.BatteryType.CASE),
                ),
            ),
            profileAddress = "AA:BB:CC:DD:EE:FF",
            profileModel = PodModel.AIRPODS_PRO2,
        )
        deviceFreshnessOf(device) shouldBe DeviceFreshness.LIVE
    }

    @Test
    fun `cached slots the model doesn't have are ignored`() {
        // An earbud slot left over from before the profile was switched to a headset model.
        val device = PodDevice(
            profileId = "profile",
            ble = null,
            aap = AapPodState(
                connectionState = AapPodState.ConnectionState.READY,
                batteries = mapOf(AapPodState.BatteryType.SINGLE to battery(AapPodState.BatteryType.SINGLE)),
            ),
            cached = cache(),
            profileAddress = "AA:BB:CC:DD:EE:FF",
            profileModel = PodModel.AIRPODS_MAX,
        )
        deviceFreshnessOf(device) shouldBe DeviceFreshness.LIVE
    }

    private fun battery(type: AapPodState.BatteryType) =
        AapPodState.Battery(type = type, percent = 0.8f, charging = AapPodState.ChargingState.UNDEFINED)
}
