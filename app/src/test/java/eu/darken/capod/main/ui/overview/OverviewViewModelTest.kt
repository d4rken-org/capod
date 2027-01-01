package eu.darken.capod.main.ui.overview

import android.content.IntentSender
import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.debug.Bugs
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.common.review.ReviewTool
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.main.core.GeneralSettings
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.main.core.PermissionTool
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.MonitorModeResolver
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.battery.BatteryEstimate
import eu.darken.capod.monitor.core.battery.BatteryEstimator
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.CompanionLinkPrompt
import eu.darken.capod.monitor.core.companion.LinkFailure
import eu.darken.capod.monitor.core.companion.LinkRequest
import eu.darken.capod.monitor.core.worker.MonitorControl
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.BlePodSnapshot
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import testhelpers.BaseTest
import testhelpers.TestTimeSource
import testhelpers.coroutine.TestDispatcherProvider
import testhelpers.datastore.FakeDataStoreValue
import testhelpers.livedata.InstantExecutorExtension

@ExtendWith(InstantExecutorExtension::class)
class OverviewViewModelTest : BaseTest() {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var monitorControl: MonitorControl
    private lateinit var deviceMonitor: DeviceMonitor
    private lateinit var permissionTool: PermissionTool
    private lateinit var generalSettings: GeneralSettings
    private lateinit var upgradeRepo: UpgradeRepo
    private lateinit var bluetoothManager: BluetoothManager2
    private lateinit var profilesRepo: DeviceProfilesRepo
    private lateinit var monitorModeResolver: MonitorModeResolver
    private lateinit var batteryEstimator: BatteryEstimator
    private lateinit var reviewTool: ReviewTool
    private lateinit var companionLinkManager: CompanionLinkManager
    private val timeSource: TimeSource = TestTimeSource()
    private val linkProfile = AppleDeviceProfile(label = "Linked", address = LINK_ADDRESS)

    private lateinit var missingPermissionsFlow: MutableStateFlow<Set<Permission>>
    private lateinit var devicesFlow: MutableStateFlow<List<PodDevice>>
    private lateinit var connectedDevicesFlow: MutableStateFlow<List<BluetoothDevice2>>
    private lateinit var isBluetoothEnabledFlow: MutableStateFlow<Boolean>
    private lateinit var profilesFlow: MutableStateFlow<List<DeviceProfile>>
    private lateinit var hadLegacyReactionDataFlow: MutableStateFlow<Boolean>
    private lateinit var upgradeInfoFlow: MutableStateFlow<UpgradeRepo.Info>
    private lateinit var effectiveModeFlow: MutableStateFlow<MonitorMode>
    private lateinit var reviewStateFlow: MutableStateFlow<ReviewTool.State>
    private lateinit var missingAssociationFlow: MutableStateFlow<List<CompanionLinkPrompt>>
    private lateinit var linkedAddressesFlow: MutableStateFlow<Set<String>?>
    private lateinit var linkFailuresFlow: MutableSharedFlow<LinkFailure>
    private lateinit var fakeReactionsHintDismissed: FakeDataStoreValue<Boolean>
    private lateinit var fakeCompanionLinkDismissed: FakeDataStoreValue<Set<String>>
    private lateinit var fakeHideUnmatchedDevices: FakeDataStoreValue<Boolean>
    private lateinit var fakeHideEqualizerWhileOff: FakeDataStoreValue<Boolean>

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        missingPermissionsFlow = MutableStateFlow(emptySet())
        devicesFlow = MutableStateFlow(emptyList())
        connectedDevicesFlow = MutableStateFlow(emptyList())
        isBluetoothEnabledFlow = MutableStateFlow(true)
        profilesFlow = MutableStateFlow(emptyList())
        hadLegacyReactionDataFlow = MutableStateFlow(false)
        upgradeInfoFlow = MutableStateFlow(mockk<UpgradeRepo.Info>(relaxed = true).also {
            every { it.isSettled } returns true
            every { it.error } returns null
        })
        effectiveModeFlow = MutableStateFlow(MonitorMode.AUTOMATIC)
        reviewStateFlow = MutableStateFlow(ReviewTool.State())
        fakeReactionsHintDismissed = FakeDataStoreValue(false)
        fakeCompanionLinkDismissed = FakeDataStoreValue(emptySet())
        fakeHideUnmatchedDevices = FakeDataStoreValue(false)
        fakeHideEqualizerWhileOff = FakeDataStoreValue(false)
        Bugs.isDebug.value = false

        monitorControl = mockk(relaxed = true)

        deviceMonitor = mockk<DeviceMonitor>().also {
            every { it.devices } returns devicesFlow
        }

        permissionTool = mockk<PermissionTool>(relaxed = true).also {
            every { it.missingPermissions } returns missingPermissionsFlow
            every { it.missingScanPermissions } returns missingPermissionsFlow.map { perms ->
                perms.filter { it.isScanBlocking }.toSet()
            }
        }

        generalSettings = mockk<GeneralSettings>().also {
            every { it.reactionsHintDismissed } returns fakeReactionsHintDismissed.mock
            every { it.companionLinkDismissedProfiles } returns fakeCompanionLinkDismissed.mock
            every { it.hideUnmatchedDevices } returns fakeHideUnmatchedDevices.mock
            every { it.hideEqualizerWhileOff } returns fakeHideEqualizerWhileOff.mock
        }

        batteryEstimator = mockk<BatteryEstimator>().also {
            every { it.estimates } returns MutableStateFlow(emptyMap<String, BatteryEstimate>())
        }

        monitorModeResolver = mockk<MonitorModeResolver>().also {
            every { it.effectiveMode } returns effectiveModeFlow
        }

        upgradeRepo = mockk<UpgradeRepo>().also {
            every { it.upgradeInfo } returns upgradeInfoFlow
        }

        bluetoothManager = mockk<BluetoothManager2>().also {
            every { it.connectedDevices } returns connectedDevicesFlow
            every { it.isBluetoothEnabled } returns isBluetoothEnabledFlow
        }

        profilesRepo = mockk<DeviceProfilesRepo>().also {
            every { it.profiles } returns profilesFlow
            every { it.hadLegacyReactionData } returns hadLegacyReactionDataFlow
        }

        // Explicitly stubbed, never relaxed: a relaxed mock hands back a flow that never emits,
        // which would starve the combine backing `state` and hang every test in this class.
        reviewTool = mockk<ReviewTool>().also {
            every { it.state } returns reviewStateFlow
        }

        missingAssociationFlow = MutableStateFlow(emptyList())
        linkedAddressesFlow = MutableStateFlow(emptySet())
        linkFailuresFlow = MutableSharedFlow(extraBufferCapacity = 4)
        companionLinkManager = mockk<CompanionLinkManager>(relaxed = true).also {
            every { it.missingLinks } returns missingAssociationFlow
            every { it.linkedAddresses } returns linkedAddressesFlow
            every { it.linkFailures } returns linkFailuresFlow
        }
    }

    @AfterEach
    fun teardown() {
        Dispatchers.resetMain()
        Bugs.isDebug.value = false
    }

    private fun createViewModel() = OverviewViewModel(
        dispatcherProvider = TestDispatcherProvider(testDispatcher),
        monitorControl = monitorControl,
        deviceMonitor = deviceMonitor,
        permissionTool = permissionTool,
        generalSettings = generalSettings,
        upgradeRepo = upgradeRepo,
        bluetoothManager = bluetoothManager,
        profilesRepo = profilesRepo,
        aapManager = mockk(relaxed = true),
        monitorModeResolver = monitorModeResolver,
        batteryEstimator = batteryEstimator,
        timeSource = timeSource,
        reviewTool = reviewTool,
        companionLinkManager = companionLinkManager,
    )

    @Nested
    inner class StateTests {

        @Test
        fun `state emits with correct initial values`() = runTest(testDispatcher) {
            val vm = createViewModel()
            val state = vm.state.first()

            state.permissions shouldBe emptySet()
            state.devices shouldBe emptyList()
            state.isDebug shouldBe false
            state.isBluetoothEnabled shouldBe true
            state.showUnmatchedDevices shouldBe false
        }

        @Test
        fun `devices empty when permissions missing`() = runTest(testDispatcher) {
            missingPermissionsFlow.value = setOf(Permission.BLUETOOTH)

            val vm = createViewModel()
            val state = vm.state.first()

            state.devices shouldBe emptyList()
        }

        @Test
        fun `devices passed through when permissions granted`() = runTest(testDispatcher) {
            val device = PodDevice(profileId = null, ble = mockk(relaxed = true), aap = null)
            devicesFlow.value = listOf(device)

            val vm = createViewModel()
            val state = vm.state.first()

            state.devices shouldBe listOf(device)
        }

        @Test
        fun `profiledDevices returns only devices with non-null profile`() {
            val profiled = PodDevice(
                profileId = "test-id",
                ble = mockk(relaxed = true),
                aap = null,
            )
            val unmatched = PodDevice(
                profileId = null,
                ble = mockk(relaxed = true),
                aap = null,
            )

            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(profiled, unmatched),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = mockk(relaxed = true),
                showUnmatchedDevices = false,
            )

            state.profiledDevices shouldBe listOf(profiled)
        }

        @Test
        fun `unmatchedDevices returns only devices with null profile`() {
            val profiled = PodDevice(
                profileId = "test-id",
                ble = mockk(relaxed = true),
                aap = null,
            )
            val unmatched = PodDevice(
                profileId = null,
                ble = mockk(relaxed = true),
                aap = null,
            )

            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(profiled, unmatched),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = mockk(relaxed = true),
                showUnmatchedDevices = false,
            )

            state.unmatchedDevices shouldBe listOf(unmatched)
        }

        @Test
        fun `free user with no profiled devices - visible empty, hidden 0`() {
            val upgradeInfo = mockk<UpgradeRepo.Info> {
                every { isPro } returns false
                every { isSettled } returns true
                every { error } returns null
                every { type } returns UpgradeRepo.Type.GPLAY
            }
            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = emptyList(),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = upgradeInfo,
                showUnmatchedDevices = false,
            )

            state.visibleProfiledDevices shouldBe emptyList()
            state.hiddenProfiledDeviceCount shouldBe 0
        }

        @Test
        fun `free user with 1 profiled device - visible 1, hidden 0`() {
            val upgradeInfo = mockk<UpgradeRepo.Info> {
                every { isPro } returns false
                every { isSettled } returns true
                every { error } returns null
                every { type } returns UpgradeRepo.Type.GPLAY
            }
            val profiled = PodDevice(profileId = "id-1", ble = mockk(relaxed = true), aap = null)
            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(profiled),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = upgradeInfo,
                showUnmatchedDevices = false,
            )

            state.visibleProfiledDevices shouldBe listOf(profiled)
            state.hiddenProfiledDeviceCount shouldBe 0
        }

        @Test
        fun `free user with 3 profiled devices - visible 1, hidden 2`() {
            val upgradeInfo = mockk<UpgradeRepo.Info> {
                every { isPro } returns false
                every { isSettled } returns true
                every { error } returns null
                every { type } returns UpgradeRepo.Type.GPLAY
            }
            val device1 = PodDevice(profileId = "id-1", ble = mockk(relaxed = true), aap = null)
            val device2 = PodDevice(profileId = "id-2", ble = mockk(relaxed = true), aap = null)
            val device3 = PodDevice(profileId = "id-3", ble = mockk(relaxed = true), aap = null)
            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(device1, device2, device3),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = upgradeInfo,
                showUnmatchedDevices = false,
            )

            state.visibleProfiledDevices shouldBe listOf(device1)
            state.hiddenProfiledDeviceCount shouldBe 2
        }

        @Test
        fun `pro user with multiple profiled devices - all visible, hidden 0`() {
            val upgradeInfo = mockk<UpgradeRepo.Info> {
                every { isPro } returns true
                every { isSettled } returns true
                every { error } returns null
                every { type } returns UpgradeRepo.Type.GPLAY
            }
            val device1 = PodDevice(profileId = "id-1", ble = mockk(relaxed = true), aap = null)
            val device2 = PodDevice(profileId = "id-2", ble = mockk(relaxed = true), aap = null)
            val device3 = PodDevice(profileId = "id-3", ble = mockk(relaxed = true), aap = null)
            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(device1, device2, device3),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = upgradeInfo,
                showUnmatchedDevices = false,
            )

            state.visibleProfiledDevices shouldBe listOf(device1, device2, device3)
            state.hiddenProfiledDeviceCount shouldBe 0
        }

        @Test
        fun `an unsettled state the repo reports as not Pro truncates the device list`() {
            // The repo already keeps an install with recent Pro history Pro; without it, unknown is free.
            val upgradeInfo = mockk<UpgradeRepo.Info> {
                every { isPro } returns false
                every { isSettled } returns false
                every { error } returns null
                every { type } returns UpgradeRepo.Type.GPLAY
            }
            val device1 = PodDevice(profileId = "id-1", ble = mockk(relaxed = true), aap = null)
            val device2 = PodDevice(profileId = "id-2", ble = mockk(relaxed = true), aap = null)
            val device3 = PodDevice(profileId = "id-3", ble = mockk(relaxed = true), aap = null)
            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(device1, device2, device3),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = upgradeInfo,
                showUnmatchedDevices = false,
            )

            state.visibleProfiledDevices shouldBe listOf(device1)
            state.hiddenProfiledDeviceCount shouldBe 2
        }

        @Test
        fun `a settled error state the repo reports as not Pro truncates the device list`() {
            val upgradeInfo = mockk<UpgradeRepo.Info> {
                every { isPro } returns false
                every { isSettled } returns true
                every { error } returns IllegalStateException("billing broke")
                every { type } returns UpgradeRepo.Type.GPLAY
            }
            val device1 = PodDevice(profileId = "id-1", ble = mockk(relaxed = true), aap = null)
            val device2 = PodDevice(profileId = "id-2", ble = mockk(relaxed = true), aap = null)
            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(device1, device2),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = upgradeInfo,
                showUnmatchedDevices = false,
            )

            state.visibleProfiledDevices shouldBe listOf(device1)
            state.hiddenProfiledDeviceCount shouldBe 1
        }

        private fun limitInfo(pro: Boolean, settled: Boolean, failure: Throwable?) = mockk<UpgradeRepo.Info> {
            every { isPro } returns pro
            every { isSettled } returns settled
            every { error } returns failure
            every { type } returns UpgradeRepo.Type.GPLAY
        }

        private fun limitState(
            devices: List<PodDevice>,
            upgradeInfo: UpgradeRepo.Info,
            profiles: List<DeviceProfile> = emptyList(),
        ) = OverviewViewModel.State(
            now = java.time.Instant.now(),
            permissions = emptySet(),
            devices = devices,
            isDebug = false,
            isBluetoothEnabled = true,
            effectiveMode = MonitorMode.AUTOMATIC,
            profiles = profiles,
            upgradeInfo = upgradeInfo,
            showUnmatchedDevices = false,
        )

        @Test
        fun `free user with 2 devices on one profile - both visible, hidden 0`() {
            val a1 = PodDevice(profileId = "profile-a", ble = mockk(relaxed = true), aap = null)
            val a2 = PodDevice(profileId = "profile-a", ble = mockk(relaxed = true), aap = null)
            val state = limitState(
                devices = listOf(a1, a2),
                upgradeInfo = limitInfo(pro = false, settled = true, failure = null),
            )

            state.visibleProfiledDevices shouldBe listOf(a1, a2)
            state.hiddenProfiledDeviceCount shouldBe 0
        }

        @Test
        fun `free user with 2 devices each on 2 profiles - first profile visible, hidden 1`() {
            val a1 = PodDevice(profileId = "profile-a", ble = mockk(relaxed = true), aap = null)
            val a2 = PodDevice(profileId = "profile-a", ble = mockk(relaxed = true), aap = null)
            val b1 = PodDevice(profileId = "profile-b", ble = mockk(relaxed = true), aap = null)
            val b2 = PodDevice(profileId = "profile-b", ble = mockk(relaxed = true), aap = null)
            val state = limitState(
                devices = listOf(a1, a2, b1, b2),
                upgradeInfo = limitInfo(pro = false, settled = true, failure = null),
            )

            state.visibleProfiledDevices shouldBe listOf(a1, a2)
            state.hiddenProfiledDeviceCount shouldBe 1
        }

        @Test
        fun `free user with tier-interleaved profiles - first profile cards visible in order, hidden 1`() {
            val profileA = AppleDeviceProfile(id = "profile-a", label = "A")
            val profileB = AppleDeviceProfile(id = "profile-b", label = "B")
            val a1 = PodDevice(
                profileId = "profile-a",
                ble = mockk(relaxed = true),
                aap = null,
                isSystemConnected = true,
            )
            val b1 = PodDevice(
                profileId = "profile-b",
                ble = mockk(relaxed = true),
                aap = null,
                isSystemConnected = true,
            )
            val a2 = PodDevice(profileId = "profile-a", ble = mockk(relaxed = true), aap = null)
            val b2 = PodDevice(profileId = "profile-b", ble = mockk(relaxed = true), aap = null)
            val state = limitState(
                devices = listOf(b2, a2, b1, a1),
                upgradeInfo = limitInfo(pro = false, settled = true, failure = null),
                profiles = listOf(profileA, profileB),
            )

            state.profiledDevices shouldBe listOf(a1, b1, a2, b2)
            state.visibleProfiledDevices shouldBe listOf(a1, a2)
            state.hiddenProfiledDeviceCount shouldBe 1
        }

        @Test
        fun `duplicate-profile devices are all visible with Pro`() {
            val a1 = PodDevice(profileId = "profile-a", ble = mockk(relaxed = true), aap = null)
            val a2 = PodDevice(profileId = "profile-a", ble = mockk(relaxed = true), aap = null)
            val b1 = PodDevice(profileId = "profile-b", ble = mockk(relaxed = true), aap = null)
            val state = limitState(
                devices = listOf(a1, a2, b1),
                upgradeInfo = limitInfo(pro = true, settled = true, failure = null),
            )

            state.visibleProfiledDevices shouldBe listOf(a1, a2, b1)
            state.hiddenProfiledDeviceCount shouldBe 0
        }

        @Test
        fun `unmatched devices unchanged regardless of pro status`() {
            val upgradeInfo = mockk<UpgradeRepo.Info> {
                every { isPro } returns false
                every { isSettled } returns true
                every { error } returns null
                every { type } returns UpgradeRepo.Type.GPLAY
            }
            val profiled1 = PodDevice(profileId = "id-1", ble = mockk(relaxed = true), aap = null)
            val profiled2 = PodDevice(profileId = "id-2", ble = mockk(relaxed = true), aap = null)
            val unmatched = PodDevice(profileId = null, ble = mockk(relaxed = true), aap = null)
            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(profiled1, profiled2, unmatched),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = upgradeInfo,
                showUnmatchedDevices = false,
            )

            state.unmatchedDevices shouldBe listOf(unmatched)
            state.visibleProfiledDevices shouldBe listOf(profiled1)
            state.hiddenProfiledDeviceCount shouldBe 1
        }

        @Test
        fun `hideUnmatchedDevices defaults to false`() = runTest(testDispatcher) {
            val vm = createViewModel()
            val state = vm.state.first()

            state.hideUnmatchedDevices shouldBe false
        }

        @Test
        fun `enabling hideUnmatchedDevices setting propagates to state`() = runTest(testDispatcher) {
            fakeHideUnmatchedDevices.value = true

            val vm = createViewModel()
            val state = vm.state.first()

            state.hideUnmatchedDevices shouldBe true
        }

        @Test
        fun `enabling hideEqualizerWhileOff setting propagates to state`() = runTest(testDispatcher) {
            fakeHideEqualizerWhileOff.value = true

            val vm = createViewModel()
            val state = vm.state.first()

            state.hideEqualizerWhileOff shouldBe true
        }

        @Test
        fun `hideUnmatchedDevices true hides the unmatched section`() {
            val unmatched = PodDevice(profileId = null, ble = mockk(relaxed = true), aap = null)
            val shown = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(unmatched),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = mockk(relaxed = true),
                showUnmatchedDevices = false,
                hideUnmatchedDevices = false,
            )
            shown.visibleUnmatchedDevices shouldBe listOf(unmatched)
            shown.shouldShowUnmatchedSection shouldBe true

            val hidden = shown.copy(hideUnmatchedDevices = true)
            hidden.visibleUnmatchedDevices shouldBe emptyList()
            hidden.shouldShowUnmatchedSection shouldBe false
        }

        @Test
        fun `only hidden unmatched devices present - no visible content`() {
            // Guards the dashboard blank-state: when only hidden unmatched devices are nearby there
            // are no profiled devices AND no visible unmatched section, so the screen shows the
            // "monitoring active" card instead of an empty list.
            val unmatched = PodDevice(profileId = null, ble = mockk(relaxed = true), aap = null)
            val state = OverviewViewModel.State(
                now = java.time.Instant.now(),
                permissions = emptySet(),
                devices = listOf(unmatched),
                isDebug = false,
                isBluetoothEnabled = true,
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = emptyList(),
                upgradeInfo = mockk(relaxed = true),
                showUnmatchedDevices = false,
                hideUnmatchedDevices = true,
            )

            state.profiledDevices shouldBe emptyList()
            state.shouldShowUnmatchedSection shouldBe false
        }
    }

    @Nested
    inner class MonitoringStatusTests {

        private fun addressLessProfile(): DeviceProfile = AppleDeviceProfile(
            label = "My Headphones",
            model = PodModel.UNKNOWN,
        )

        private fun addressedProfile(): DeviceProfile = AppleDeviceProfile(
            label = "My AirPods",
            model = PodModel.AIRPODS_PRO2,
            address = "AA:BB:CC:DD:EE:FF",
        )

        private fun monitoringState(
            effectiveMode: MonitorMode,
            profiles: List<DeviceProfile>,
            devices: List<PodDevice> = emptyList(),
            permissions: Set<Permission> = emptySet(),
            isBluetoothEnabled: Boolean = true,
        ) = OverviewViewModel.State(
            now = java.time.Instant.now(),
            permissions = permissions,
            devices = devices,
            isDebug = false,
            isBluetoothEnabled = isBluetoothEnabled,
            effectiveMode = effectiveMode,
            profiles = profiles,
            upgradeInfo = mockk(relaxed = true),
            showUnmatchedDevices = false,
        )

        @Test
        fun `MANUAL with an address-less profile reports background monitoring off`() {
            val state = monitoringState(
                effectiveMode = MonitorMode.MANUAL,
                profiles = listOf(addressLessProfile()),
            )

            state.monitoringStatus shouldBe OverviewViewModel.MonitoringStatus.BACKGROUND_OFF
        }

        @Test
        fun `MANUAL still reports background monitoring off while an unknown device card shows`() {
            // The auto-created wildcard profile can match an unrecognised Apple payload, and that
            // card carries neither the missing-paired-device banner nor an edit action.
            val unknownDevice = PodDevice(
                profileId = "auto-created",
                ble = mockk<BlePodSnapshot>(relaxed = true) {
                    every { model } returns PodModel.UNKNOWN
                },
                aap = null,
            )
            val state = monitoringState(
                effectiveMode = MonitorMode.MANUAL,
                profiles = listOf(addressLessProfile()),
                devices = listOf(unknownDevice),
            )

            state.monitoringStatus shouldBe OverviewViewModel.MonitoringStatus.BACKGROUND_OFF
        }

        @Test
        fun `AUTOMATIC without devices reports searching`() {
            val state = monitoringState(
                effectiveMode = MonitorMode.AUTOMATIC,
                profiles = listOf(addressedProfile()),
            )

            state.monitoringStatus shouldBe OverviewViewModel.MonitoringStatus.SEARCHING
        }

        @Test
        fun `hidden while a scan-blocking permission is missing`() {
            val state = monitoringState(
                effectiveMode = MonitorMode.MANUAL,
                profiles = listOf(addressLessProfile()),
                permissions = setOf(Permission.BLUETOOTH_SCAN),
            )

            state.monitoringStatus shouldBe OverviewViewModel.MonitoringStatus.HIDDEN
        }

        @Test
        fun `hidden while bluetooth is disabled`() {
            val state = monitoringState(
                effectiveMode = MonitorMode.MANUAL,
                profiles = listOf(addressLessProfile()),
                isBluetoothEnabled = false,
            )

            state.monitoringStatus shouldBe OverviewViewModel.MonitoringStatus.HIDDEN
        }

        @Test
        fun `hidden when there are no profiles at all`() {
            val state = monitoringState(
                effectiveMode = MonitorMode.MANUAL,
                profiles = emptyList(),
            )

            state.monitoringStatus shouldBe OverviewViewModel.MonitoringStatus.HIDDEN
        }

        @Test
        fun `effectiveMode tracks the resolver`() = runTest(testDispatcher) {
            effectiveModeFlow.value = MonitorMode.MANUAL
            val vm = createViewModel()
            var latest: OverviewViewModel.State? = null
            backgroundScope.launch { vm.state.collect { latest = it } }

            advanceTimeBy(1_000)
            latest!!.effectiveMode shouldBe MonitorMode.MANUAL

            effectiveModeFlow.value = MonitorMode.ALWAYS

            advanceTimeBy(1_000)
            latest!!.effectiveMode shouldBe MonitorMode.ALWAYS
        }
    }

    @Nested
    inner class WorkerAutolaunchTests {

        @Test
        fun `MANUAL mode - never starts monitor`() = runTest(testDispatcher) {
            effectiveModeFlow.value = MonitorMode.MANUAL
            val vm = createViewModel()

            // Collect workerAutolaunch to trigger the side effect
            vm.workerAutolaunch.first()

            verify(exactly = 0) { monitorControl.startMonitor(any()) }
        }

        @Test
        fun `ALWAYS mode - starts monitor when permissions OK`() = runTest(testDispatcher) {
            effectiveModeFlow.value = MonitorMode.ALWAYS
            val vm = createViewModel()

            vm.workerAutolaunch.first()

            verify(exactly = 1) { monitorControl.startMonitor(any()) }
        }

        @Test
        fun `ALWAYS mode - does NOT start monitor when permissions missing`() = runTest(testDispatcher) {
            effectiveModeFlow.value = MonitorMode.ALWAYS
            missingPermissionsFlow.value = setOf(Permission.BLUETOOTH)
            val vm = createViewModel()

            vm.workerAutolaunch.first()

            verify(exactly = 0) { monitorControl.startMonitor(any()) }
        }

        @Test
        fun `AUTOMATIC mode - starts monitor when connected devices exist`() = runTest(testDispatcher) {
            effectiveModeFlow.value = MonitorMode.AUTOMATIC
            connectedDevicesFlow.value = listOf(mockk(relaxed = true))
            val vm = createViewModel()

            vm.workerAutolaunch.first()

            verify(exactly = 1) { monitorControl.startMonitor(any()) }
        }

        @Test
        fun `AUTOMATIC mode - does NOT start monitor when no connected devices`() = runTest(testDispatcher) {
            effectiveModeFlow.value = MonitorMode.AUTOMATIC
            connectedDevicesFlow.value = emptyList()
            val vm = createViewModel()

            vm.workerAutolaunch.first()

            verify(exactly = 0) { monitorControl.startMonitor(any()) }
        }

        @Test
        fun `mode transition AUTOMATIC to ALWAYS triggers startMonitor`() = runTest(testDispatcher) {
            // Regression guard: the old impl only re-evaluated on missingScanPermissions emissions,
            // so toggling auto-connect (which flips effective mode AUTOMATIC -> ALWAYS) wouldn't
            // actually start the monitor. The combine() over effectiveMode must keep it reactive.
            effectiveModeFlow.value = MonitorMode.AUTOMATIC
            connectedDevicesFlow.value = emptyList()
            val vm = createViewModel()

            // Subscribe so the workerAutolaunch onEach actually runs.
            val collectJob = launch { vm.workerAutolaunch.collect {} }
            advanceUntilIdle()

            verify(exactly = 0) { monitorControl.startMonitor(any()) }

            // Flip to ALWAYS — should start the monitor without any other input changing.
            effectiveModeFlow.value = MonitorMode.ALWAYS
            advanceUntilIdle()

            verify(exactly = 1) { monitorControl.startMonitor(any()) }

            collectJob.cancel()
        }

        @Test
        fun `connected device appearing in AUTOMATIC triggers startMonitor`() = runTest(testDispatcher) {
            // Symmetric to the mode-transition test: flipping connectedDevices from empty
            // to non-empty under AUTOMATIC must also trigger autolaunch.
            effectiveModeFlow.value = MonitorMode.AUTOMATIC
            connectedDevicesFlow.value = emptyList()
            val vm = createViewModel()

            val collectJob = launch { vm.workerAutolaunch.collect {} }
            advanceUntilIdle()

            verify(exactly = 0) { monitorControl.startMonitor(any()) }

            connectedDevicesFlow.value = listOf(mockk(relaxed = true))
            advanceUntilIdle()

            verify(exactly = 1) { monitorControl.startMonitor(any()) }

            collectJob.cancel()
        }
    }

    @Nested
    inner class ActionTests {

        @Test
        fun `toggleUnmatchedDevices flips state`() = runTest(testDispatcher) {
            val vm = createViewModel()
            val initial = vm.state.first()
            initial.showUnmatchedDevices shouldBe false

            vm.toggleUnmatchedDevices()

            val updated = vm.state.first()
            updated.showUnmatchedDevices shouldBe true
        }

        @Test
        fun `onPermissionResult calls permissionTool recheck`() = runTest(testDispatcher) {
            val vm = createViewModel()

            vm.onPermissionResult(mapOf(Permission.POST_NOTIFICATIONS to true), shouldShowRationale = { true })

            verify(exactly = 1) { permissionTool.recheck() }
        }

        @Test
        fun `denial without rationale marks the card permanently denied`() = runTest(testDispatcher) {
            missingPermissionsFlow.value = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT)
            val vm = createViewModel()

            vm.onPermissionResult(
                mapOf(Permission.BLUETOOTH_SCAN to false, Permission.BLUETOOTH_CONNECT to false),
                shouldShowRationale = { false },
            )

            val card = vm.state.first().permissionCards.single()
            card.group shouldBe PermissionGroup.NEARBY_DEVICES
            card.isPermanentlyDenied shouldBe true
        }

        @Test
        fun `first denial keeps the card requestable`() = runTest(testDispatcher) {
            missingPermissionsFlow.value = setOf(Permission.POST_NOTIFICATIONS)
            val vm = createViewModel()

            vm.onPermissionResult(mapOf(Permission.POST_NOTIFICATIONS to false), shouldShowRationale = { true })

            vm.state.first().permissionCards.single().isPermanentlyDenied shouldBe false
        }

        @Test
        fun `a permission that is no longer missing drops its denied state`() = runTest(testDispatcher) {
            missingPermissionsFlow.value = setOf(Permission.POST_NOTIFICATIONS)
            val vm = createViewModel()
            vm.onPermissionResult(mapOf(Permission.POST_NOTIFICATIONS to false), shouldShowRationale = { false })
            vm.state.first().permanentlyDenied shouldBe setOf(Permission.POST_NOTIFICATIONS)

            missingPermissionsFlow.value = emptySet()
            vm.state.first { it.permissions.isEmpty() }.permanentlyDenied shouldBe emptySet()

            // Revoked again later: Android asks again, so the card starts as a plain request.
            missingPermissionsFlow.value = setOf(Permission.POST_NOTIFICATIONS)
            vm.state.first { Permission.POST_NOTIFICATIONS in it.permissions }
                .permissionCards.single().isPermanentlyDenied shouldBe false
        }

        @Test
        fun `resume rechecks permissions now and once more shortly after`() = runTest(testDispatcher) {
            val vm = createViewModel()

            vm.onResumeRecheck()
            advanceUntilIdle()

            verify(exactly = 2) { permissionTool.recheck() }
        }

        @Test
        fun `requestPermission emits event`() = runTest(testDispatcher) {
            val vm = createViewModel()
            val card = setOf(Permission.POST_NOTIFICATIONS).toPermissionCards(emptySet()).single()
            vm.requestPermission(card)

            val event = vm.requestPermissionEvent.first()
            event shouldBe card
        }
    }

    @Nested
    inner class TroubleshootSuggestionTests {

        private val connectedAddress = "AA:BB:CC:DD:EE:FF"

        private fun connectedProfile(): DeviceProfile = AppleDeviceProfile(
            label = "Test",
            model = PodModel.AIRPODS_PRO2,
            address = connectedAddress,
        )

        private fun connectedBtDevice() = mockk<BluetoothDevice2>(relaxed = true) {
            every { address } returns connectedAddress
        }

        private fun setConnectedButNoLiveData() {
            profilesFlow.value = listOf(connectedProfile())
            connectedDevicesFlow.value = listOf(connectedBtDevice())
            devicesFlow.value = emptyList()
        }

        @Test
        fun `appears only after the debounce delay`() = runTest(testDispatcher) {
            setConnectedButNoLiveData()
            val vm = createViewModel()
            var latest: OverviewViewModel.State? = null
            backgroundScope.launch { vm.state.collect { latest = it } }

            advanceTimeBy(14_000)
            latest!!.showTroubleshootSuggestion shouldBe false

            advanceTimeBy(2_000)
            latest!!.showTroubleshootSuggestion shouldBe true
        }

        @Test
        fun `suppressed while any pod is live even after the delay`() = runTest(testDispatcher) {
            // #603 duplicate state: broadcasts ARE arriving (a live pod exists), so the card must
            // not claim "no data" even though a profiled card may momentarily read as non-live.
            profilesFlow.value = listOf(connectedProfile())
            connectedDevicesFlow.value = listOf(connectedBtDevice())
            devicesFlow.value = listOf(PodDevice(profileId = null, ble = mockk(relaxed = true), aap = null))

            val vm = createViewModel()
            var latest: OverviewViewModel.State? = null
            backgroundScope.launch { vm.state.collect { latest = it } }

            advanceTimeBy(20_000)
            latest!!.showTroubleshootSuggestion shouldBe false
        }

        @Test
        fun `not shown when no profile is system-connected`() = runTest(testDispatcher) {
            profilesFlow.value = listOf(connectedProfile())
            connectedDevicesFlow.value = emptyList()
            devicesFlow.value = emptyList()

            val vm = createViewModel()
            var latest: OverviewViewModel.State? = null
            backgroundScope.launch { vm.state.collect { latest = it } }

            advanceTimeBy(20_000)
            latest!!.showTroubleshootSuggestion shouldBe false
        }

        @Test
        fun `hides immediately when live data returns before the delay`() = runTest(testDispatcher) {
            setConnectedButNoLiveData()
            val vm = createViewModel()
            var latest: OverviewViewModel.State? = null
            backgroundScope.launch { vm.state.collect { latest = it } }

            advanceTimeBy(10_000)
            latest!!.showTroubleshootSuggestion shouldBe false

            // A broadcast arrives before the 15s window elapses — the pending suggestion is cancelled.
            devicesFlow.value = listOf(PodDevice(profileId = null, ble = mockk(relaxed = true), aap = null))
            advanceTimeBy(10_000)
            latest!!.showTroubleshootSuggestion shouldBe false
        }
    }

    @Nested
    inner class ReviewCardTests {

        private val connectedAddress = "AA:BB:CC:DD:EE:FF"

        private fun profile(): DeviceProfile = AppleDeviceProfile(
            label = "Test",
            model = PodModel.AIRPODS_PRO2,
            address = connectedAddress,
        )

        /** Quiet overview: a set up profile, no missing permissions, nothing else to act on. */
        private fun quietOverview() {
            profilesFlow.value = listOf(profile())
            missingPermissionsFlow.value = emptySet()
            effectiveModeFlow.value = MonitorMode.AUTOMATIC
            reviewStateFlow.value = ReviewTool.State(shouldAskForReview = true)
        }

        @Test
        fun `shown on a quiet overview when the tool asks for it`() = runTest(testDispatcher) {
            quietOverview()

            val vm = createViewModel()

            vm.state.first().showReviewCard shouldBe true
        }

        @Test
        fun `not shown while the tool does not ask for it`() = runTest(testDispatcher) {
            quietOverview()
            reviewStateFlow.value = ReviewTool.State(shouldAskForReview = false)

            val vm = createViewModel()

            vm.state.first().showReviewCard shouldBe false
        }

        @Test
        fun `suppressed by a visible companion link banner`() = runTest(testDispatcher) {
            quietOverview()
            val profile = profile() as AppleDeviceProfile
            missingAssociationFlow.value = listOf(CompanionLinkPrompt(profile, requiredForVolume = false))
            val ble = mockk<BlePodSnapshot>(relaxed = true) { every { model } returns PodModel.AIRPODS_PRO3 }
            devicesFlow.value = listOf(PodDevice(profileId = profile.id, ble = ble, aap = null))

            val vm = createViewModel()

            vm.state.first().showReviewCard shouldBe false
        }

        @Test
        fun `not suppressed by a missing link of a profile without a card`() = runTest(testDispatcher) {
            quietOverview()
            missingAssociationFlow.value = listOf(CompanionLinkPrompt(linkProfile, requiredForVolume = false))

            val vm = createViewModel()

            vm.state.first().showReviewCard shouldBe true
        }

        @Test
        fun `suppressed by a missing permission`() = runTest(testDispatcher) {
            quietOverview()
            missingPermissionsFlow.value = setOf(Permission.BLUETOOTH_SCAN)

            val vm = createViewModel()

            vm.state.first().showReviewCard shouldBe false
        }

        @Test
        fun `suppressed by the no-profiles setup card`() = runTest(testDispatcher) {
            quietOverview()
            profilesFlow.value = emptyList()

            val vm = createViewModel()

            vm.state.first().showReviewCard shouldBe false
        }

        @Test
        fun `suppressed by the background-monitoring-off card`() = runTest(testDispatcher) {
            quietOverview()
            effectiveModeFlow.value = MonitorMode.MANUAL

            val vm = createViewModel()

            vm.state.first().showReviewCard shouldBe false
        }

        @Test
        fun `suppressed by the enable-Bluetooth prompt`() = runTest(testDispatcher) {
            quietOverview()
            isBluetoothEnabledFlow.value = false

            val vm = createViewModel()

            vm.state.first().showReviewCard shouldBe false
        }

        @Test
        fun `suppressed by the troubleshooter suggestion`() = runTest(testDispatcher) {
            quietOverview()
            // Connected via audio but no live data: the hint appears after its debounce window.
            connectedDevicesFlow.value = listOf(
                mockk<BluetoothDevice2>(relaxed = true) { every { address } returns connectedAddress }
            )
            devicesFlow.value = emptyList()

            val vm = createViewModel()
            var latest: OverviewViewModel.State? = null
            backgroundScope.launch { vm.state.collect { latest = it } }

            advanceTimeBy(20_000)

            latest!!.showTroubleshootSuggestion shouldBe true
            latest!!.showReviewCard shouldBe false
        }
    }

    @Nested
    inner class CompanionLinkTests {

        @Test
        fun `the battery card shows only while an auto-connecting profile is unlinked`() = runTest(testDispatcher) {
            profilesFlow.value = listOf(linkProfile.copy(autoConnect = true))
            missingPermissionsFlow.value = setOf(Permission.IGNORE_BATTERY_OPTIMIZATION, Permission.BLUETOOTH_SCAN)
            val vm = createViewModel()

            vm.state.first().permissions shouldBe setOf(Permission.IGNORE_BATTERY_OPTIMIZATION, Permission.BLUETOOTH_SCAN)

            linkedAddressesFlow.value = setOf(LINK_ADDRESS.uppercase())
            vm.state.first { Permission.IGNORE_BATTERY_OPTIMIZATION !in it.permissions }
                .permissions shouldBe setOf(Permission.BLUETOOTH_SCAN)

            linkedAddressesFlow.value = emptySet()
            vm.state.first { Permission.IGNORE_BATTERY_OPTIMIZATION in it.permissions }
        }

        @Test
        fun `the battery card covers a profile only when it auto-connects and is linked`() {
            val autoConnecting = linkProfile.copy(address = LINK_ADDRESS.lowercase(), autoConnect = true)
            val linked = setOf(LINK_ADDRESS.uppercase())

            OverviewViewModel.isBatteryCardCoveredByLink(listOf(autoConnecting), linked) shouldBe true
            OverviewViewModel.isBatteryCardCoveredByLink(listOf(autoConnecting), emptySet()) shouldBe false
            OverviewViewModel.isBatteryCardCoveredByLink(listOf(linkProfile), linked) shouldBe false
            OverviewViewModel.isBatteryCardCoveredByLink(
                listOf(autoConnecting, linkProfile.copy(address = "AA:BB:CC:DD:EE:FF", autoConnect = true)),
                linked,
            ) shouldBe false
        }

        @Test
        fun `the battery card stays hidden while links are unknown and appears once none are found`() = runTest(testDispatcher) {
            profilesFlow.value = listOf(linkProfile.copy(autoConnect = true))
            missingPermissionsFlow.value = setOf(Permission.IGNORE_BATTERY_OPTIMIZATION, Permission.BLUETOOTH_SCAN)
            linkedAddressesFlow.value = null
            val vm = createViewModel()

            vm.state.first().permissions shouldBe setOf(Permission.BLUETOOTH_SCAN)

            linkedAddressesFlow.value = emptySet()
            vm.state.first { Permission.IGNORE_BATTERY_OPTIMIZATION in it.permissions }
        }

        @Test
        fun `profiles missing an association reach the state`() = runTest(testDispatcher) {
            missingAssociationFlow.value = listOf(CompanionLinkPrompt(linkProfile, requiredForVolume = false))

            val vm = createViewModel()

            vm.state.first().companionLinkPrompts shouldBe listOf(CompanionLinkPrompt(linkProfile, requiredForVolume = false))
        }

        @Test
        fun `a dismissed prompt is hidden unless the link is required for volume`() = runTest(testDispatcher) {
            val volumeProfile = AppleDeviceProfile(label = "Volume", address = "AA:BB:CC:DD:EE:FF")
            val volumePrompt = CompanionLinkPrompt(volumeProfile, requiredForVolume = true)
            missingAssociationFlow.value = listOf(CompanionLinkPrompt(linkProfile, requiredForVolume = false), volumePrompt)
            fakeCompanionLinkDismissed.value = setOf(linkProfile.id, volumeProfile.id)

            val vm = createViewModel()

            vm.state.first().companionLinkPrompts shouldBe listOf(volumePrompt)
        }

        @Test
        fun `dismissing stores the profile and hides its prompt`() = runTest(testDispatcher) {
            missingAssociationFlow.value = listOf(CompanionLinkPrompt(linkProfile, requiredForVolume = false))
            val vm = createViewModel()

            vm.dismissCompanionLink(linkProfile)

            fakeCompanionLinkDismissed.value shouldBe setOf(linkProfile.id)
            vm.state.first().companionLinkPrompts shouldBe emptyList()
        }

        @Test
        fun `linking hands the consent screen to the host`() = runTest(testDispatcher) {
            val sender = mockk<IntentSender>()
            coEvery { companionLinkManager.link(LINK_ADDRESS) } returns LinkRequest.Consent(1, sender)
            val vm = createViewModel()
            val consents = mutableListOf<LinkRequest.Consent>()
            backgroundScope.launch { vm.requestCompanionLinkEvent.collect { consents.add(it) } }

            vm.linkCompanion(linkProfile)
            advanceUntilIdle()

            consents shouldBe listOf(LinkRequest.Consent(1, sender))
        }

        @Test
        fun `a profile without address requests nothing`() = runTest(testDispatcher) {
            val vm = createViewModel()

            vm.linkCompanion(AppleDeviceProfile(label = "No address"))
            advanceUntilIdle()

            coVerify(exactly = 0) { companionLinkManager.link(any()) }
        }

        @Test
        fun `a failed link reports the failure, busy and cancelled stay silent`() = runTest(testDispatcher) {
            val vm = createViewModel()
            val events = mutableListOf<OverviewViewModel.Event>()
            backgroundScope.launch { vm.events.collect { events.add(it) } }

            coEvery { companionLinkManager.link(LINK_ADDRESS) } returns LinkRequest.Failed
            vm.linkCompanion(linkProfile)
            coEvery { companionLinkManager.link(LINK_ADDRESS) } returns LinkRequest.Busy
            vm.linkCompanion(linkProfile)
            coEvery { companionLinkManager.link(LINK_ADDRESS) } returns LinkRequest.Cancelled
            vm.linkCompanion(linkProfile)
            advanceUntilIdle()

            events shouldBe listOf(OverviewViewModel.Event.CompanionLinkFailed)
        }

        @Test
        fun `only a failure of this screen's own request is reported`() = runTest(testDispatcher) {
            coEvery { companionLinkManager.link(LINK_ADDRESS) } returns LinkRequest.Consent(7, mockk())
            val vm = createViewModel()
            val events = mutableListOf<OverviewViewModel.Event>()
            backgroundScope.launch { vm.events.collect { events.add(it) } }

            linkFailuresFlow.emit(LinkFailure(7, "before this screen asked"))
            vm.linkCompanion(linkProfile)
            advanceUntilIdle()
            linkFailuresFlow.emit(LinkFailure(8, "another screen's request"))
            linkFailuresFlow.emit(LinkFailure(7, "discovery timed out"))
            advanceUntilIdle()

            events shouldBe listOf(OverviewViewModel.Event.CompanionLinkFailed)
        }

        @Test
        fun `the consent result refreshes associations and reports a failed launch`() = runTest(testDispatcher) {
            val vm = createViewModel()
            val events = mutableListOf<OverviewViewModel.Event>()
            backgroundScope.launch { vm.events.collect { events.add(it) } }

            vm.onCompanionLinkResult(launchFailed = false)
            coEvery { companionLinkManager.link(LINK_ADDRESS) } returns LinkRequest.Consent(3, mockk())
            vm.linkCompanion(linkProfile)
            advanceUntilIdle()
            vm.onCompanionLinkResult(launchFailed = true)
            advanceUntilIdle()

            events shouldBe listOf(OverviewViewModel.Event.CompanionLinkFailed)
            verify(exactly = 1) { companionLinkManager.refresh() }
            verify(exactly = 1) { companionLinkManager.finishLink(3) }
        }
    }

    @Test
    fun `estimateFor is null when the device has the estimate disabled`() {
        val device = mockk<PodDevice> {
            every { batteryEstimateEnabled } returns false
            every { isLive } returns true
            every { profileId } returns "p1"
        }
        val state = estimateState(device, mapOf("p1" to sampleEstimate()))

        state.estimateFor(device) shouldBe null
    }

    @Test
    fun `estimateFor returns the estimate when enabled and live`() {
        val device = mockk<PodDevice> {
            every { batteryEstimateEnabled } returns true
            every { isLive } returns true
            every { profileId } returns "p1"
        }
        val estimate = sampleEstimate()
        val state = estimateState(device, mapOf("p1" to estimate))

        state.estimateFor(device) shouldBe estimate
    }

    private fun sampleEstimate() = BatteryEstimate(
        left = BatteryEstimate.Pod(minutesRemaining = 120, fractionPerHour = 0.2f, source = BatteryEstimate.Source.LIVE),
    )

    private fun estimateState(device: PodDevice, estimates: Map<String, BatteryEstimate>) =
        OverviewViewModel.State(
            now = java.time.Instant.EPOCH,
            permissions = emptySet(),
            devices = listOf(device),
            isDebug = false,
            isBluetoothEnabled = true,
            effectiveMode = MonitorMode.AUTOMATIC,
            profiles = emptyList(),
            upgradeInfo = mockk(relaxed = true),
            showUnmatchedDevices = false,
            batteryEstimates = estimates,
        )

    companion object {
        private const val LINK_ADDRESS = "CC:22:FE:25:69:63"
    }
}
