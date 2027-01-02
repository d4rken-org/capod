package eu.darken.capod.main.ui.overview

import eu.darken.capod.common.compose.preview.MOCK_NOW
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.BlePodSnapshot
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class OverviewUnselectedMatchesTest : BaseTest() {

    private fun match(profileId: String, signal: Float, pairedAddress: String? = null): PodDevice {
        val matchedProfile = mockk<DeviceProfile> { every { address } returns pairedAddress }
        val bleMeta = mockk<BlePodSnapshot.Meta> { every { profile } returns matchedProfile }
        val ble = mockk<BlePodSnapshot>(relaxed = true) {
            every { signalQuality } returns signal
            every { model } returns PodModel.AIRPODS_PRO2
            every { meta } returns bleMeta
        }
        return PodDevice(profileId = profileId, ble = ble, aap = null)
    }

    private fun state(
        vararg devices: PodDevice,
        mode: MonitorMode = MonitorMode.MANUAL,
        profileAddress: String? = null,
    ) = OverviewViewModel.State(
        now = MOCK_NOW,
        permissions = emptySet(),
        devices = devices.toList(),
        isDebug = false,
        isBluetoothEnabled = true,
        effectiveMode = mode,
        profiles = devices.mapNotNull { it.profileId }.distinct().map { id ->
            AppleDeviceProfile(id = id, label = id, address = profileAddress)
        },
        upgradeInfo = MockPodDataProvider.fossInfo(isPro = true),
        showUnmatchedDevices = false,
    )

    @Test
    fun `several pods matching a profile without a paired device collapse into the strongest`() {
        val weak = match("default", 0.3f)
        val strong = match("default", 0.8f)
        val other = match("default", 0.5f)

        val state = state(weak, strong, other)

        state.profiledDevices shouldBe listOf(strong)
        state.nearbyCountFor(strong) shouldBe 3
    }

    @Test
    fun `matches of a profile with a paired device are all kept`() {
        val first = match("mine", 0.3f, pairedAddress = "AA:BB:CC:DD:EE:FF")
        val second = match("mine", 0.8f, pairedAddress = "AA:BB:CC:DD:EE:FF")

        val state = state(first, second, mode = MonitorMode.AUTOMATIC, profileAddress = "AA:BB:CC:DD:EE:FF")

        state.profiledDevices.toSet() shouldBe setOf(first, second)
        state.showsSelectAirPodsBanner shouldBe false
        state.hasHigherPriorityCard shouldBe false
    }

    @Test
    fun `a card without a paired device shows the select banner and outranks the review prompt`() {
        // AUTOMATIC keeps the off-card out of it, so only the banner can outrank the review prompt.
        val state = state(match("default", 0.6f), mode = MonitorMode.AUTOMATIC)

        state.showsSelectAirPodsBanner shouldBe true
        state.hasHigherPriorityCard shouldBe true
        state.nearbyCountFor(state.profiledDevices.single()) shouldBe 1
    }

    @Test
    fun `a cached-only card doesn't claim nearby pods, so the off-card stays`() {
        val cachedOnly = PodDevice(
            profileId = "default",
            ble = null,
            aap = null,
            profileModel = PodModel.AIRPODS_PRO2,
        )

        val state = state(cachedOnly)

        state.showsSelectAirPodsBanner shouldBe false
        state.monitoringStatus shouldBe OverviewViewModel.MonitoringStatus.BACKGROUND_OFF
    }

    @Test
    fun `no select banner while Bluetooth is off`() {
        state(match("default", 0.6f)).copy(isBluetoothEnabled = false).showsSelectAirPodsBanner shouldBe false
    }
}
