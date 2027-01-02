package eu.darken.capod.main.ui.onboarding

import android.content.Context
import android.content.IntentSender
import eu.darken.capod.R
import eu.darken.capod.common.WebpageTool
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.main.core.GeneralSettings
import eu.darken.capod.main.core.PermissionTool
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.ConnectionStatus
import eu.darken.capod.main.ui.onboarding.OnboardingViewModel.Capability
import eu.darken.capod.main.ui.onboarding.OnboardingViewModel.Companion.setupConnectionStatus
import eu.darken.capod.main.ui.onboarding.OnboardingViewModel.Companion.toCapability
import eu.darken.capod.main.ui.overview.PermissionGroup
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.CompanionLinkPrompt
import eu.darken.capod.monitor.core.companion.LinkFailure
import eu.darken.capod.monitor.core.companion.LinkRequest
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
import testhelpers.BaseTest
import testhelpers.coroutine.TestDispatcherProvider
import testhelpers.upgrade.fakeUpgradeRepo
import kotlin.time.Duration.Companion.seconds

class OnboardingViewModelTest : BaseTest() {

    @Nested
    inner class CapabilityResult {

        private fun TestScope.collect(status: MutableStateFlow<ConnectionStatus>): List<Capability?> {
            val results = mutableListOf<Capability?>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                status.toCapability(10.seconds).toList(results)
            }
            return results
        }

        @Test
        fun `a connection without the direct link counts only after the wait`() = runTest {
            val status = MutableStateFlow(ConnectionStatus.NOT_NEARBY)
            val results = collect(status)

            status.value = ConnectionStatus.CONNECTED
            advanceTimeBy(9_000)
            results.last() shouldBe null

            advanceTimeBy(2_000)
            results.last() shouldBe Capability.WITHOUT_AAP
        }

        @Test
        fun `handshake attempts don't restart the wait`() = runTest {
            val status = MutableStateFlow(ConnectionStatus.CONNECTED)
            val results = collect(status)

            advanceTimeBy(4_000)
            status.value = ConnectionStatus.CONNECTING
            advanceTimeBy(4_000)
            status.value = ConnectionStatus.CONNECTED
            advanceTimeBy(3_000)

            results.last() shouldBe Capability.WITHOUT_AAP
        }

        @Test
        fun `a direct link replaces a missing one`() = runTest {
            val status = MutableStateFlow(ConnectionStatus.CONNECTED)
            val results = collect(status)
            advanceTimeBy(11_000)
            results.last() shouldBe Capability.WITHOUT_AAP

            status.value = ConnectionStatus.DIRECTLY_CONNECTED

            results shouldBe listOf(null, Capability.WITHOUT_AAP, Capability.WITH_AAP)
        }

        @Test
        fun `a direct link arriving during the wait wins`() = runTest {
            val status = MutableStateFlow(ConnectionStatus.CONNECTED)
            val results = collect(status)

            status.value = ConnectionStatus.CONNECTING
            advanceTimeBy(5_000)
            status.value = ConnectionStatus.DIRECTLY_CONNECTED
            results.last() shouldBe Capability.WITH_AAP

            advanceTimeBy(20_000)
            results shouldBe listOf(null, Capability.WITH_AAP)
        }

        @Test
        fun `the result stays when the AirPods disconnect`() = runTest {
            val status = MutableStateFlow(ConnectionStatus.DIRECTLY_CONNECTED)
            val results = collect(status)

            status.value = ConnectionStatus.NOT_NEARBY
            status.value = ConnectionStatus.CONNECTED
            advanceTimeBy(20_000)

            results.last() shouldBe Capability.WITH_AAP
        }

        @Test
        fun `connection status follows the device settings order`() {
            val handshaking = mockk<PodDevice>(relaxed = true) {
                every { isAapReady } returns false
                every { aap } returns mockk { every { connectionState } returns AapPodState.ConnectionState.HANDSHAKING }
            }
            val nearby = mockk<PodDevice>(relaxed = true) {
                every { isAapReady } returns false
                every { aap } returns null
                every { ble } returns mockk()
            }

            setupConnectionStatus(device = null, isSystemConnected = false) shouldBe ConnectionStatus.NOT_NEARBY
            setupConnectionStatus(device = null, isSystemConnected = true) shouldBe ConnectionStatus.CONNECTED
            setupConnectionStatus(device = nearby, isSystemConnected = false) shouldBe ConnectionStatus.NEARBY
            setupConnectionStatus(device = handshaking, isSystemConnected = true) shouldBe ConnectionStatus.CONNECTING
        }
    }

    @Nested
    inner class Setup {

        private val testDispatcher = UnconfinedTestDispatcher()
        private val address = "CC:22:FE:25:69:63"
        private val defaultName = "My Headphones"
        private val profile = AppleDeviceProfile(id = "profile-1", label = defaultName)
        private val pods: BluetoothDevice2 = mockk {
            every { this@mockk.address } returns this@Setup.address
            every { name } returns "AirPods Pro"
            every { internal } returns null
        }

        private lateinit var missing: MutableStateFlow<Set<Permission>>
        private lateinit var profilesFlow: MutableStateFlow<List<DeviceProfile>>
        private lateinit var linkedFlow: MutableStateFlow<Set<String>?>
        private lateinit var linkManager: CompanionLinkManager
        private lateinit var repo: DeviceProfilesRepo
        private lateinit var bluetoothEnabled: MutableStateFlow<Boolean>
        private lateinit var bonded: MutableSet<BluetoothDevice2>
        private var connectedDevices: Flow<List<BluetoothDevice2>> = flowOf(emptyList())
        private var vm: OnboardingViewModel? = null

        @BeforeEach
        fun setup() {
            Dispatchers.setMain(testDispatcher)
            missing = MutableStateFlow(emptySet())
            profilesFlow = MutableStateFlow(listOf(profile))
            linkedFlow = MutableStateFlow(emptySet())
            linkManager = mockk(relaxed = true) {
                every { isSupported } returns true
                every { linkedAddresses } returns linkedFlow
                every { missingLinks } returns MutableStateFlow<List<CompanionLinkPrompt>>(emptyList())
                every { linkFailures } returns MutableSharedFlow<LinkFailure>()
            }
            repo = mockk(relaxed = true) {
                every { profiles } returns profilesFlow
            }
            bluetoothEnabled = MutableStateFlow(true)
            bonded = mutableSetOf(pods)
        }

        @AfterEach
        fun teardown() {
            vm?.vmScope?.cancel()
            vm = null
            Dispatchers.resetMain()
        }

        private fun createViewModel() = OnboardingViewModel(
            context = mockk<Context>(relaxed = true) {
                every { getString(R.string.profiles_name_default) } returns defaultName
            },
            dispatcherProvider = TestDispatcherProvider(testDispatcher),
            generalSettings = mockk<GeneralSettings>(relaxed = true),
            webpageTool = mockk<WebpageTool>(relaxed = true),
            permissionTool = mockk<PermissionTool>(relaxed = true) {
                every { missingPermissions } returns missing
            },
            bluetoothManager = mockk<BluetoothManager2>(relaxed = true) {
                every { isBluetoothEnabled } returns bluetoothEnabled
                every { bondedDeviceAddresses } returns MutableStateFlow(setOf(address))
                // One-shot like the real read, which finds nothing while Bluetooth is off.
                every { bondedDevices() } answers { flowOf(if (bluetoothEnabled.value) bonded.toSet() else emptySet()) }
                every { connectedDevices } answers { this@Setup.connectedDevices }
            },
            deviceProfilesRepo = repo,
            deviceMonitor = mockk<DeviceMonitor>(relaxed = true) {
                every { devices } returns flowOf(emptyList())
            },
            companionLinkManager = linkManager,
            upgradeRepo = fakeUpgradeRepo(),
        ).also { vm = it }

        private fun runVmTest(testBody: suspend TestScope.() -> Unit) = runTest(testDispatcher) { testBody() }

        @Test
        fun `the access step asks only for Bluetooth access and notifications`() = runVmTest {
            missing.value = setOf(
                Permission.BLUETOOTH_SCAN,
                Permission.BLUETOOTH_CONNECT,
                Permission.POST_NOTIFICATIONS,
                Permission.IGNORE_BATTERY_OPTIMIZATION,
                Permission.SYSTEM_ALERT_WINDOW,
            )
            val state = createViewModel().state.first()

            state.permissionCards.map { it.group ?: it.primary } shouldBe listOf(
                PermissionGroup.NEARBY_DEVICES,
                Permission.POST_NOTIFICATIONS,
            )
            state.canContinueFromAccess shouldBe false
            state.canSkipAccess shouldBe false
        }

        @Test
        fun `Skip appears once Android stops asking for Nearby devices`() = runVmTest {
            missing.value = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT)
            val vm = createViewModel()
            vm.state.first()

            vm.onPermissionResult(
                results = mapOf(Permission.BLUETOOTH_SCAN to false, Permission.BLUETOOTH_CONNECT to false),
                shouldShowRationale = { false },
            )

            vm.state.first().canSkipAccess shouldBe true
        }

        @Test
        fun `saving fills in the default profile, names it after the AirPods and links them`() = runVmTest {
            val transform = slot<(AppleDeviceProfile) -> AppleDeviceProfile>()
            coEvery { repo.updateAppleProfile(profile.id, capture(transform)) } answers {
                profilesFlow.value = listOf(transform.captured(profile))
            }
            val consent = LinkRequest.Consent(requestId = 7, intentSender = mockk<IntentSender>())
            coEvery { linkManager.link(address) } returns consent
            val vm = createViewModel()
            val requested = mutableListOf<LinkRequest.Consent>()
            backgroundScope.launch { vm.requestCompanionLinkEvent.collect { requested += it } }
            vm.state.first().canSaveDevice shouldBe false

            vm.selectDevice(pods)
            vm.state.first().canSaveDevice shouldBe true
            vm.saveDevice()
            advanceUntilIdle()

            transform.captured(profile).address shouldBe address
            transform.captured(profile).label shouldBe "AirPods Pro"
            requested shouldBe listOf(consent)
            val state = vm.state.first()
            state.isDeviceSaved shouldBe true
            state.canSkipDevice shouldBe false
            state.connectionStatus shouldBe ConnectionStatus.NOT_NEARBY
        }

        @Test
        fun `the saved device's consent is accepted even before the profile update arrives`() = runVmTest {
            // The write lands, but the profile flow hasn't caught up when the consent comes back.
            coEvery { repo.updateAppleProfile(profile.id, any()) } returns Unit
            val consent = LinkRequest.Consent(requestId = 7, intentSender = mockk<IntentSender>())
            coEvery { linkManager.link(address) } returns consent
            every { linkManager.isLinkActive(7) } returns true
            every { linkManager.isLinkActive(8) } returns true
            val vm = createViewModel()
            vm.state.first()

            vm.selectDevice(pods)
            vm.saveDevice()
            advanceUntilIdle()

            vm.isCompanionLinkCurrent(consent) shouldBe true
            vm.isCompanionLinkCurrent(LinkRequest.Consent(requestId = 8, intentSender = mockk())) shouldBe false
        }

        @Test
        fun `once saved, the device can't be changed in setup`() = runVmTest {
            profilesFlow.value = listOf(profile.copy(address = address))
            val vm = createViewModel()
            vm.state.first()

            vm.selectDevice(null)
            vm.saveDevice()
            advanceUntilIdle()

            vm.state.first().selectedDevice shouldBe pods
            coVerify(exactly = 0) { repo.updateAppleProfile(any(), any()) }
        }

        @Test
        fun `a connection that never reports doesn't hold back setup`() = runVmTest {
            profilesFlow.value = listOf(profile.copy(address = address))
            connectedDevices = MutableSharedFlow()

            val state = createViewModel().state.first()

            state.connectionStatus shouldBe ConnectionStatus.NOT_NEARBY
            state.capability shouldBe null
        }

        @Test
        fun `turning Bluetooth on lists the paired devices again`() = runVmTest {
            bluetoothEnabled.value = false
            val vm = createViewModel()
            vm.state.first().bondedDeviceItems shouldBe emptyList()

            bluetoothEnabled.value = true

            vm.state.first().bondedDeviceItems.map { it.device } shouldBe listOf(pods)
        }

        @Test
        fun `a name the user gave the profile stays`() = runVmTest {
            val transform = slot<(AppleDeviceProfile) -> AppleDeviceProfile>()
            coEvery { repo.updateAppleProfile(profile.id, capture(transform)) } returns Unit
            val named = profile.copy(label = "Work")
            profilesFlow.value = listOf(named)
            val vm = createViewModel()
            vm.state.first()

            vm.selectDevice(pods)
            vm.saveDevice()
            advanceUntilIdle()

            transform.captured(named).label shouldBe "Work"
        }

        @Test
        fun `a device that is already linked isn't linked again`() = runVmTest {
            linkedFlow.value = setOf(address)
            val vm = createViewModel()
            vm.state.first()

            vm.selectDevice(pods)
            vm.saveDevice()
            advanceUntilIdle()

            coVerify(exactly = 0) { linkManager.link(any()) }
        }

        @Test
        fun `a link Android can't start shows the failure message`() = runVmTest {
            coEvery { linkManager.link(address) } returns LinkRequest.Failed
            val vm = createViewModel()
            val failures = mutableListOf<Unit>()
            backgroundScope.launch { vm.companionLinkFailedEvent.collect { failures += it } }
            vm.state.first()

            vm.selectDevice(pods)
            vm.saveDevice()
            advanceUntilIdle()

            failures.size shouldBe 1
        }
    }
}
