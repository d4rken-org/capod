package eu.darken.capod.main.ui.equalizer

import android.content.Context
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.common.navigation.Nav
import eu.darken.capod.common.navigation.NavEvent
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest
import testhelpers.coroutine.TestDispatcherProvider

/**
 * The screen is useless without an AAP session, so it pops itself when one drops. The latch exists
 * because "no session yet" and "session lost" look identical in the state — without it the screen
 * would pop while it is still loading, before a session was ever seen.
 */
class EqualizerScreenHostTest : BaseComposeRobolectricTest() {

    private val profileId = "AA:BB:CC:DD:EE:FF"
    private val devicesFlow = MutableStateFlow<List<PodDevice>>(emptyList())
    private val navEvents = mutableListOf<NavEvent>()
    private val collectorScope = CoroutineScope(Dispatchers.Unconfined + Job())

    private lateinit var vm: EqualizerViewModel
    private val upgradeInfo = MutableStateFlow<UpgradeRepo.Info>(mockk(relaxed = true))

    private fun device(aapConnected: Boolean, customEq: AapSetting.CustomEq? = null) = PodDevice(
        profileId = profileId,
        label = "Test AirPods",
        ble = MockPodDataProvider.airPodsProWithKeys(),
        aap = if (aapConnected) {
            AapPodState(
                connectionState = AapPodState.ConnectionState.READY,
                settings = buildMap { if (customEq != null) put(AapSetting.CustomEq::class, customEq) },
            )
        } else {
            null
        },
        profileAddress = profileId,
    )

    @Before
    fun setup() {
        val deviceMonitor = mockk<DeviceMonitor> {
            every { devices } returns devicesFlow
            coEvery { getDeviceForProfile(profileId) } answers { devicesFlow.value.firstOrNull() }
        }
        val upgradeRepo = mockk<UpgradeRepo> {
            every { upgradeInfo } returns this@EqualizerScreenHostTest.upgradeInfo
        }
        vm = EqualizerViewModel(
            dispatcherProvider = TestDispatcherProvider(),
            deviceMonitor = deviceMonitor,
            aapManager = mockk<AapConnectionManager>(relaxed = true),
            upgradeRepo = upgradeRepo,
        )
        collectorScope.launch { vm.navEvents.collect { navEvents.add(it) } }
    }

    @After
    fun teardown() {
        collectorScope.cancel()
        vm.vmScope.cancel()
    }

    private fun setContent() {
        composeRule.setContent {
            PreviewWrapper {
                EqualizerScreenHost(profileId = profileId, vm = vm)
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `a device that has not connected yet does not navigate up`() {
        devicesFlow.value = listOf(device(aapConnected = false))

        setContent()

        navEvents.shouldBeEmpty()
    }

    @Test
    fun `losing the AAP session navigates up`() {
        devicesFlow.value = listOf(device(aapConnected = true))
        setContent()
        navEvents.shouldBeEmpty()

        devicesFlow.value = listOf(device(aapConnected = false))
        composeRule.waitForIdle()

        navEvents shouldContain NavEvent.Up
    }

    @Test
    fun `a session without a reported equalizer shows the firmware hint instead of controls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        devicesFlow.value = listOf(device(aapConnected = true))

        setContent()

        composeRule
            .onNodeWithText(context.getString(R.string.device_settings_equalizer_unavailable_description))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.device_settings_equalizer_state_custom))
            .assertDoesNotExist()
    }

    @Test
    fun `billing that hasn't settled yet doesn't lock a user the repo reports as Pro out`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        upgradeInfo.value = mockk(relaxed = true) {
            every { isPro } returns true
            every { isSettled } returns false
            every { error } returns null
        }
        devicesFlow.value = listOf(
            device(aapConnected = true, customEq = AapSetting.CustomEq(enabled = true, low = 70, mid = 50, high = 50)),
        )

        setContent()

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.common_feature_requires_pro_msg))
            .assertDoesNotExist()
    }

    @Test
    fun `a free user sees the reported equalizer read-only, with a way to upgrade`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        upgradeInfo.value = mockk(relaxed = true) {
            every { isPro } returns false
            every { isSettled } returns true
            every { error } returns null
        }
        devicesFlow.value = listOf(
            device(aapConnected = true, customEq = AapSetting.CustomEq(enabled = true, low = 70, mid = 50, high = 50)),
        )

        setContent()

        composeRule
            .onNodeWithText(context.getString(R.string.device_settings_equalizer_unavailable_description))
            .assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.upgrade_badge_chip_label), substring = true)
            .assertExists()
        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.device_settings_equalizer_caption_preset,
                    context.getString(R.string.device_settings_equalizer_preset_bass_boost),
                ),
            )
            .assertExists()

        // Touching the faders goes to the upgrade screen instead of moving a knob that never lands.
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.common_feature_requires_pro_msg))
            .performClick()
        composeRule.waitForIdle()

        navEvents shouldContain NavEvent.GoTo(Nav.Main.Upgrade())
    }

    @Test
    fun `a free user tapping the switched-off equalizer reaches upgrade`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        upgradeInfo.value = mockk(relaxed = true) {
            every { isPro } returns false
            every { isSettled } returns true
            every { error } returns null
        }
        devicesFlow.value = listOf(
            device(aapConnected = true, customEq = AapSetting.CustomEq(enabled = false, low = 50, mid = 50, high = 50)),
        )

        setContent()

        composeRule
            .onNode(hasText(context.getString(R.string.device_settings_equalizer_label)) and hasClickAction())
            .performClick()
        composeRule.waitForIdle()

        navEvents shouldContain NavEvent.GoTo(Nav.Main.Upgrade())
    }
}
