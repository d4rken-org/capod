package eu.darken.capod.main.ui.devicesettings

import android.content.IntentSender
import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.bluetooth.NudgeAttemptResult
import eu.darken.capod.common.bluetooth.NudgeAvailability
import eu.darken.capod.common.bluetooth.NudgeCapabilityStore
import eu.darken.capod.common.navigation.Nav
import eu.darken.capod.common.navigation.NavEvent
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.MonitorModeResolver
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.battery.BatteryDrainStore
import eu.darken.capod.monitor.core.battery.BatteryEstimator
import eu.darken.capod.monitor.core.battery.BatteryHealth
import eu.darken.capod.monitor.core.battery.DrainProfile
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.CompanionLinkPrompt
import eu.darken.capod.monitor.core.companion.LinkRequest
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ProfileId
import eu.darken.capod.reaction.core.conversation.ConversationAction
import eu.darken.capod.reaction.core.stem.StemAction
import eu.darken.capod.reaction.core.stem.StemActionsConfig
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import testhelpers.BaseTest
import testhelpers.TestTimeSource
import testhelpers.coroutine.TestDispatcherProvider
import testhelpers.livedata.InstantExecutorExtension

@ExtendWith(InstantExecutorExtension::class)
class DeviceSettingsViewModelTest : BaseTest() {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val testAddress: BluetoothAddress = "AA:BB:CC:DD:EE:FF"

    private var vm: DeviceSettingsViewModel? = null

    private lateinit var deviceMonitor: DeviceMonitor
    private lateinit var aapManager: AapConnectionManager
    private lateinit var upgradeRepo: UpgradeRepo
    private lateinit var bluetoothManager: BluetoothManager2
    private lateinit var profilesRepo: DeviceProfilesRepo
    private lateinit var batteryEstimator: BatteryEstimator
    private lateinit var drainStore: BatteryDrainStore
    private lateinit var drainProfilesFlow: MutableStateFlow<Map<ProfileId, DrainProfile>>
    private lateinit var monitorModeResolver: MonitorModeResolver
    private lateinit var nudgeCapabilityStore: NudgeCapabilityStore
    private lateinit var nudgeAvailabilityFlow: MutableStateFlow<NudgeAvailability>
    private lateinit var effectiveModeFlow: MutableStateFlow<MonitorMode>
    private val timeSource: TimeSource = TestTimeSource()

    private lateinit var devicesFlow: MutableStateFlow<List<PodDevice>>
    private lateinit var upgradeInfoFlow: MutableStateFlow<UpgradeRepo.Info>
    private lateinit var connectedDevicesFlow: MutableStateFlow<List<BluetoothDevice2>>
    private lateinit var profilesFlow: MutableStateFlow<List<DeviceProfile>>
    private lateinit var missingAssociationFlow: MutableStateFlow<List<CompanionLinkPrompt>>
    private lateinit var linkedAddressesFlow: MutableStateFlow<Set<String>?>
    private lateinit var companionLinkManager: CompanionLinkManager
    private lateinit var offRejectedFlow: kotlinx.coroutines.flow.MutableSharedFlow<BluetoothAddress>

    private fun mockBondedDevice(address: BluetoothAddress): BluetoothDevice2 = mockk {
        every { this@mockk.address } returns address
    }

    @BeforeEach
    fun setupCompanion() {
        missingAssociationFlow = MutableStateFlow(emptyList())
        linkedAddressesFlow = MutableStateFlow(emptySet())
        companionLinkManager = mockk<CompanionLinkManager>(relaxed = true).also {
            every { it.missingLinks } returns missingAssociationFlow
            every { it.linkedAddresses } returns linkedAddressesFlow
            every { it.linkFailures } returns kotlinx.coroutines.flow.MutableSharedFlow()
        }
    }

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        devicesFlow = MutableStateFlow(emptyList())
        upgradeInfoFlow = MutableStateFlow(mockk<UpgradeRepo.Info>(relaxed = true).also {
            every { it.isPro } returns false
            // Hot flow + settled + no error: isProForUi resolves immediately. A finite flowOf or an
            // unsettled Info would send every gate through the fail-open timeout path instead.
            every { it.isSettled } returns true
            every { it.error } returns null
        })

        val syntheticDevice = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testAddress
            every { it.address } returns testAddress
        }
        deviceMonitor = mockk<DeviceMonitor>().also {
            every { it.devices } returns devicesFlow
            coEvery { it.getDeviceForProfile(testAddress) } returns syntheticDevice
        }
        offRejectedFlow = kotlinx.coroutines.flow.MutableSharedFlow(extraBufferCapacity = 16)
        aapManager = mockk(relaxed = true) {
            every { offRejectedEvents } returns offRejectedFlow
        }
        upgradeRepo = mockk<UpgradeRepo>().also {
            every { it.upgradeInfo } returns upgradeInfoFlow
        }
        connectedDevicesFlow = MutableStateFlow(emptyList())
        bluetoothManager = mockk(relaxed = true) {
            every { bondedDevices() } returns flowOf(emptySet())
            every { connectedDevices } returns connectedDevicesFlow
            coEvery { nudgeConnection(any()) } returns NudgeAttemptResult.Rejected
        }
        profilesFlow = MutableStateFlow(
            listOf(
                AppleDeviceProfile(id = testAddress, label = "Test", address = testAddress)
            )
        )
        profilesRepo = mockk(relaxed = true) {
            every { profiles } returns profilesFlow
        }
        batteryEstimator = mockk(relaxed = true)
        drainProfilesFlow = MutableStateFlow(emptyMap())
        drainStore = mockk<BatteryDrainStore>().also {
            every { it.profiles } returns drainProfilesFlow
        }
        effectiveModeFlow = MutableStateFlow(MonitorMode.AUTOMATIC)
        monitorModeResolver = mockk<MonitorModeResolver>().also {
            every { it.effectiveMode } returns effectiveModeFlow
        }
        nudgeAvailabilityFlow = MutableStateFlow(NudgeAvailability.UNKNOWN)
        nudgeCapabilityStore = mockk<NudgeCapabilityStore>(relaxed = true).also {
            every { it.availability } returns nudgeAvailabilityFlow
        }
    }

    @AfterEach
    fun teardown() {
        vm?.vmScope?.cancel()
        vm = null
        Dispatchers.resetMain()
    }

    private fun createViewModel() = DeviceSettingsViewModel(
        dispatcherProvider = TestDispatcherProvider(testDispatcher),
        deviceMonitor = deviceMonitor,
        aapManager = aapManager,
        upgradeRepo = upgradeRepo,
        bluetoothManager = bluetoothManager,
        profilesRepo = profilesRepo,
        batteryEstimator = batteryEstimator,
        drainStore = drainStore,
        monitorModeResolver = monitorModeResolver,
        nudgeCapabilityStore = nudgeCapabilityStore,
        timeSource = timeSource,
        webpageTool = mockk(relaxed = true),
        callStateMonitor = mockk(relaxed = true),
        companionLinkManager = companionLinkManager,
    ).also { vm = it }

    private fun runVmTest(testBody: suspend TestScope.() -> Unit) = runTest(testDispatcher) {
        try {
            testBody()
        } finally {
            vm?.vmScope?.cancel()
            vm = null
        }
    }

    @Test
    fun `forceConnect happy path - bonded exists, nudge accepted, no event emitted`() = runVmTest {
        val bonded = mockBondedDevice(testAddress)
        every { bluetoothManager.bondedDevices() } returns flowOf(setOf(bonded))
        coEvery { bluetoothManager.nudgeConnection(bonded) } returns NudgeAttemptResult.Accepted

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.forceConnect()

        coVerify { bluetoothManager.nudgeConnection(bonded) }
        vm.state.first().isForceConnecting shouldBe false
    }

    @Test
    fun `forceConnect when nudge not accepted - emits OpenBluetoothSettings`() = runVmTest {
        val bonded = mockBondedDevice(testAddress)
        every { bluetoothManager.bondedDevices() } returns flowOf(setOf(bonded))
        coEvery { bluetoothManager.nudgeConnection(bonded) } returns NudgeAttemptResult.Rejected

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.forceConnect()

        val event = vm.events.first()
        event shouldBe DeviceSettingsViewModel.Event.OpenBluetoothSettings
        vm.state.first().isForceConnecting shouldBe false
    }

    @Test
    fun `forceConnect when nudge unavailable - emits OpenBluetoothSettings without calling nudge`() = runVmTest {
        val bonded = mockBondedDevice(testAddress)
        every { bluetoothManager.bondedDevices() } returns flowOf(setOf(bonded))
        nudgeAvailabilityFlow.value = NudgeAvailability.BROKEN

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.forceConnect()

        val event = vm.events.first()
        event shouldBe DeviceSettingsViewModel.Event.OpenBluetoothSettings
        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }
        vm.state.first().isForceConnecting shouldBe false
    }

    @Test
    fun `forceConnect when no bonded device - emits OpenBluetoothSettings`() = runVmTest {
        every { bluetoothManager.bondedDevices() } returns flowOf(emptySet())

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.forceConnect()

        val event = vm.events.first()
        event shouldBe DeviceSettingsViewModel.Event.OpenBluetoothSettings
        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }
        vm.state.first().isForceConnecting shouldBe false
    }

    @Test
    fun `forceConnect when bondedDevices throws SecurityException - emits OpenBluetoothSettings`() = runVmTest {
        every { bluetoothManager.bondedDevices() } throws SecurityException("BLUETOOTH_CONNECT denied")

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.forceConnect()

        val event = vm.events.first()
        event shouldBe DeviceSettingsViewModel.Event.OpenBluetoothSettings
        coVerify(exactly = 0) { bluetoothManager.nudgeConnection(any()) }
        vm.state.first().isForceConnecting shouldBe false
    }

    @Test
    fun `forceConnect when nudgeConnection throws - emits OpenBluetoothSettings and resets in-flight`() = runVmTest {
        val bonded = mockBondedDevice(testAddress)
        every { bluetoothManager.bondedDevices() } returns flowOf(setOf(bonded))
        coEvery { bluetoothManager.nudgeConnection(bonded) } throws RuntimeException("oops")

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.forceConnect()

        val event = vm.events.first()
        event shouldBe DeviceSettingsViewModel.Event.OpenBluetoothSettings
        vm.state.first().isForceConnecting shouldBe false
    }

    @Test
    fun `forceConnect concurrent calls - second call is a no-op while first in flight`() = runVmTest {
        val bonded = mockBondedDevice(testAddress)
        every { bluetoothManager.bondedDevices() } returns flowOf(setOf(bonded))

        val gate = CompletableDeferred<NudgeAttemptResult>()
        coEvery { bluetoothManager.nudgeConnection(bonded) } coAnswers { gate.await() }

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.forceConnect()
        vm.forceConnect()

        gate.complete(NudgeAttemptResult.Accepted)

        coVerify(exactly = 1) { bluetoothManager.nudgeConnection(bonded) }
        vm.state.first().isForceConnecting shouldBe false
    }

    @Test
    fun `setDeviceName forwards SetDeviceName command to aapManager`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setDeviceName("NewName")

        coVerify { aapManager.sendCommand(testAddress, AapCommand.SetDeviceName("NewName")) }
    }

    @Test
    fun `setDeviceName when no target address is a no-op`() = runVmTest {
        val vm = createViewModel()

        vm.setDeviceName("NewName")

        coVerify(exactly = 0) { aapManager.sendCommand(any(), AapCommand.SetDeviceName("NewName")) }
    }

    @Test
    fun `setDeviceName failure emits SendFailed event`() = runVmTest {
        val failure = IllegalStateException("socket closed")
        coEvery {
            aapManager.sendCommand(testAddress, AapCommand.SetDeviceName("NewName"))
        } throws failure

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setDeviceName("NewName")

        val event = vm.events.first()
        val sendFailed = event.shouldBeInstanceOf<DeviceSettingsViewModel.Event.SendFailed>()
        sendFailed.command shouldBe AapCommand.SetDeviceName("NewName")
        sendFailed.message shouldBe "socket closed"
    }

    @Test
    fun `isClassicallyConnected is true when device address is in connected devices`() = runVmTest {
        connectedDevicesFlow.value = listOf(mockBondedDevice(testAddress))

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().isClassicallyConnected shouldBe true
    }

    @Test
    fun `isClassicallyConnected is false when device address is not in connected devices`() = runVmTest {
        connectedDevicesFlow.value = listOf(mockBondedDevice("XX:XX:XX:XX:XX:XX"))

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().isClassicallyConnected shouldBe false
    }

    @Test
    fun `state emits even when connected devices flow has not emitted yet`() = runVmTest {
        every { bluetoothManager.connectedDevices } returns flow { awaitCancellation() }

        val vm = createViewModel()
        vm.initialize(testAddress)

        val state = withTimeout(1_000) { vm.state.first() }

        state.device?.address shouldBe testAddress
        state.isClassicallyConnected shouldBe false
    }

    @Test
    fun `hasCustomLongPressStemAction is true when either long-press action is assigned`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        profilesFlow.value = listOf(
            AppleDeviceProfile(
                id = testAddress,
                label = "Test",
                address = testAddress,
                stemActions = StemActionsConfig(leftLong = StemAction.PlayPause),
            )
        )

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().hasCustomLongPressStemAction shouldBe true
    }

    @Test
    fun `hasCustomLongPressStemAction ignores a stored mapping without Pro`() = runVmTest {
        profilesFlow.value = listOf(
            AppleDeviceProfile(
                id = testAddress,
                label = "Test",
                address = testAddress,
                stemActions = StemActionsConfig(leftLong = StemAction.PlayPause),
            )
        )

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().hasCustomLongPressStemAction shouldBe false
    }

    @Test
    fun `setOnePodMode updates profile and does not send SetNcWithOneAirPod`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setOnePodMode(true)

        coVerify { profilesRepo.updateAppleProfile(testAddress, any()) }
        coVerify(exactly = 0) {
            aapManager.sendCommand(any(), any<AapCommand.SetNcWithOneAirPod>())
        }
    }

    @Test
    fun `setNcWithOneAirPod sends command and does not touch profile`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setNcWithOneAirPod(true)

        coVerify { aapManager.sendCommand(testAddress, AapCommand.SetNcWithOneAirPod(true)) }
        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(any(), any()) }
    }

    @Test
    fun `setNcWithOneAirPod failure emits SendFailed event`() = runVmTest {
        val failure = IllegalStateException("socket closed")
        coEvery {
            aapManager.sendCommand(testAddress, AapCommand.SetNcWithOneAirPod(true))
        } throws failure

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setNcWithOneAirPod(true)

        val event = vm.events.first()
        val sendFailed = event.shouldBeInstanceOf<DeviceSettingsViewModel.Event.SendFailed>()
        sendFailed.command shouldBe AapCommand.SetNcWithOneAirPod(true)
        sendFailed.message shouldBe "socket closed"
    }

    @Test
    fun `offRejectedEvents for current address emits OffModeRejectedByDevice`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        offRejectedFlow.emit(testAddress)

        val event = vm.events.first()
        event shouldBe DeviceSettingsViewModel.Event.OffModeRejectedByDevice
    }

    @Test
    fun `offRejectedEvents for other address is ignored`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        offRejectedFlow.emit("11:22:33:44:55:66")
        // No event should have been emitted — send another recognized event afterward
        // so we can assert that the first emission from vm.events is the later one.
        coEvery {
            aapManager.sendCommand(testAddress, AapCommand.SetNcWithOneAirPod(true))
        } throws IllegalStateException("socket closed")
        vm.setNcWithOneAirPod(true)

        val event = vm.events.first()
        event.shouldBeInstanceOf<DeviceSettingsViewModel.Event.SendFailed>()
    }

    @Test
    fun `setAllowOffOption(true) as Pro sends only SetAllowOffOption`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setAllowOffOption(true)

        coVerify(exactly = 1) { aapManager.sendCommand(testAddress, AapCommand.SetAllowOffOption(true)) }
        coVerify(exactly = 0) { aapManager.sendCommand(any(), AapCommand.SetListeningModeCycle(0x0E)) }
    }

    @Test
    fun `setAllowOffOption(false) as Pro always sends SetListeningModeCycle + SetAllowOffOption(false) in order`() =
        runVmTest {
            every { upgradeInfoFlow.value.isPro } returns true

            val vm = createViewModel()
            vm.initialize(testAddress)
            vm.state.first()

            vm.setAllowOffOption(false)

            // Fallback cycle mask (0x0F) with OFF bit stripped = 0x0E.
            coVerify(ordering = io.mockk.Ordering.ORDERED) {
                aapManager.sendCommand(testAddress, AapCommand.SetListeningModeCycle(0x0E))
                aapManager.sendCommand(testAddress, AapCommand.SetAllowOffOption(false))
            }
        }

    @Test
    fun `setAllowOffOption as non-Pro sends no commands`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setAllowOffOption(true)
        vm.setAllowOffOption(false)

        coVerify(exactly = 0) { aapManager.sendCommand(any(), AapCommand.SetAllowOffOption(true)) }
        coVerify(exactly = 0) { aapManager.sendCommand(any(), AapCommand.SetAllowOffOption(false)) }
        coVerify(exactly = 0) { aapManager.sendCommand(any(), AapCommand.SetListeningModeCycle(0x0E)) }
    }

    @Test
    fun `setAllowOffOption(false) never leaves a single-mode listening cycle`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        coEvery { deviceMonitor.getDeviceForProfile(testAddress) } returns aapReadyEarDetectionDevice().also {
            every { it.listeningModeCycle } returns AapSetting.ListeningModeCycle(modeMask = 0x03)
        }

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setAllowOffOption(false)

        // Off + noise cancellation loses Off and gains transparency.
        coVerify(ordering = io.mockk.Ordering.ORDERED) {
            aapManager.sendCommand(testAddress, AapCommand.SetListeningModeCycle(0x06))
            aapManager.sendCommand(testAddress, AapCommand.SetAllowOffOption(false))
        }
    }

    @Test
    fun `launchUpgrade opens the upgrade for a free user only`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.launchUpgrade()
        withTimeoutOrNull(1_000) { vm.navEvents.first() }.shouldBeNull()

        every { upgradeInfoFlow.value.isPro } returns false
        vm.launchUpgrade()
        vm.navEvents.first().shouldBeInstanceOf<NavEvent.GoTo>().destination shouldBe Nav.Main.Upgrade()
    }

    @Test
    fun `setSleepDetection(true) as Pro sends command`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setSleepDetection(true)

        coVerify(exactly = 1) { aapManager.sendCommand(testAddress, AapCommand.SetSleepDetection(true)) }
    }

    private fun aapReadyEarDetectionDevice(): PodDevice = mockk<PodDevice>(relaxed = true).also {
        every { it.profileId } returns testAddress
        every { it.address } returns testAddress
        every { it.model } returns PodModel.AIRPODS_PRO2
        every { it.isAapReady } returns true
    }

    @Test
    fun `setAutoPlay(true) leaves enabling ear detection to the sender`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        coEvery { deviceMonitor.getDeviceForProfile(testAddress) } returns aapReadyEarDetectionDevice()

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setAutoPlay(true)

        coVerify(exactly = 0) { aapManager.sendCommand(any(), any<AapCommand.SetEarDetectionEnabled>(), any()) }
    }

    @Test
    fun `turning off the last of auto-play and auto-pause disables ear detection`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        coEvery { deviceMonitor.getDeviceForProfile(testAddress) } returns aapReadyEarDetectionDevice()

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setAutoPause(false)

        coVerify(exactly = 1) {
            aapManager.sendCommand(testAddress, AapCommand.SetEarDetectionEnabled(false), any())
        }
    }

    @Test
    fun `turning off auto-pause keeps ear detection while the saved profile still has auto-play`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        profilesFlow.value = listOf(
            AppleDeviceProfile(id = testAddress, label = "Test", address = testAddress, autoPlay = true),
        )
        coEvery { deviceMonitor.getDeviceForProfile(testAddress) } returns aapReadyEarDetectionDevice()

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setAutoPause(false)

        coVerify(exactly = 0) { aapManager.sendCommand(any(), any<AapCommand.SetEarDetectionEnabled>(), any()) }
    }

    @Test
    fun `setSleepDetection(true) as non-Pro sends no command`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setSleepDetection(true)

        coVerify(exactly = 0) { aapManager.sendCommand(any(), any<AapCommand.SetSleepDetection>()) }
    }

    @Test
    fun `state reflects the profile's batteryEstimateEnabled`() = runVmTest {
        profilesFlow.value = listOf(
            AppleDeviceProfile(
                id = testAddress,
                label = "Test",
                address = testAddress,
                batteryEstimateEnabled = false,
            )
        )

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().batteryEstimateEnabled shouldBe false
    }

    @Test
    fun `state derives battery health from learned rates`() = runVmTest {
        val device = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testAddress
            every { it.model } returns PodModel.AIRPODS_PRO2
        }
        devicesFlow.value = listOf(device)
        // Rated 6h, learned 3h of runtime (0.333/hr) -> ~50% health.
        drainProfilesFlow.value = mapOf(
            testAddress to DrainProfile(
                model = PodModel.AIRPODS_PRO2.name,
                listeningRates = mapOf(
                    "UNKNOWN/LEFT" to DrainProfile.LearnedRate(
                        fractionPerHour = 1f / 3f,
                        sampleCount = 10,
                        updateCount = 3,
                        updatedAt = java.time.Instant.EPOCH,
                    )
                ),
            )
        )

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().batteryHealth shouldBe BatteryHealth.PerPod(
            left = BatteryHealth.Reading(percent = 50, isPromotable = false),
        )
    }

    @Test
    fun `low runtime on recent evidence raises a warning`() = runVmTest {
        val device = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testAddress
            every { it.model } returns PodModel.AIRPODS_PRO2
        }
        devicesFlow.value = listOf(device)
        drainProfilesFlow.value = mapOf(
            testAddress to DrainProfile(
                model = PodModel.AIRPODS_PRO2.name,
                listeningRates = mapOf(
                    "UNKNOWN/LEFT" to DrainProfile.LearnedRate(
                        fractionPerHour = 1f / 3f,
                        sampleCount = 10,
                        updateCount = BatteryHealth.MIN_PROMOTE_UPDATE_COUNT,
                        updatedAt = timeSource.now(),
                    )
                ),
            )
        )

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().batteryRuntimeWarning shouldBe BatteryHealth.SlotReading(
            slot = BatteryHealth.Slot.LEFT,
            reading = BatteryHealth.Reading(percent = 50, isPromotable = true),
        )
    }

    @Test
    fun `low runtime on thin evidence raises no warning`() = runVmTest {
        val device = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testAddress
            every { it.model } returns PodModel.AIRPODS_PRO2
        }
        devicesFlow.value = listOf(device)
        drainProfilesFlow.value = mapOf(
            testAddress to DrainProfile(
                model = PodModel.AIRPODS_PRO2.name,
                listeningRates = mapOf(
                    "UNKNOWN/LEFT" to DrainProfile.LearnedRate(
                        fractionPerHour = 1f / 3f,
                        sampleCount = 10,
                        updateCount = BatteryHealth.MIN_PROMOTE_UPDATE_COUNT - 1,
                        updatedAt = timeSource.now(),
                    )
                ),
            )
        )

        val vm = createViewModel()
        vm.initialize(testAddress)

        val state = vm.state.first()
        state.batteryHealth?.left?.percent shouldBe 50
        state.batteryRuntimeWarning shouldBe null
    }

    @Test
    fun `the warning follows the per-device estimate toggle`() = runVmTest {
        val device = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testAddress
            every { it.model } returns PodModel.AIRPODS_PRO2
        }
        devicesFlow.value = listOf(device)
        drainProfilesFlow.value = mapOf(
            testAddress to DrainProfile(
                model = PodModel.AIRPODS_PRO2.name,
                listeningRates = mapOf(
                    "UNKNOWN/LEFT" to DrainProfile.LearnedRate(
                        fractionPerHour = 1f / 3f,
                        sampleCount = 10,
                        updateCount = BatteryHealth.MIN_PROMOTE_UPDATE_COUNT,
                        updatedAt = timeSource.now(),
                    )
                ),
            )
        )
        profilesFlow.value = listOf(
            AppleDeviceProfile(
                id = testAddress,
                label = "Test",
                address = testAddress,
                batteryEstimateEnabled = false,
            )
        )

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().batteryRuntimeWarning shouldBe null
    }

    @Test
    fun `battery health pending flag is set for rated models without data`() = runVmTest {
        val device = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testAddress
            every { it.model } returns PodModel.AIRPODS_PRO2
            every { it.hasSelectedPairedDevice } returns true
        }
        devicesFlow.value = listOf(device)

        val vm = createViewModel()
        vm.initialize(testAddress)

        val state = vm.state.first()
        state.batteryHealth shouldBe null
        state.batteryHealthPending shouldBe true
    }

    @Test
    fun `battery health pending flag stays off without a paired device`() = runVmTest {
        // No paired address -> the listening gate can never open -> "check back later" would lie.
        val device = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testAddress
            every { it.model } returns PodModel.AIRPODS_PRO2
            every { it.hasSelectedPairedDevice } returns false
        }
        devicesFlow.value = listOf(device)

        val vm = createViewModel()
        vm.initialize(testAddress)

        vm.state.first().batteryHealthPending shouldBe false
    }

    @Test
    fun `battery health hides when the estimate is disabled for the device`() = runVmTest {
        val device = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testAddress
            every { it.model } returns PodModel.AIRPODS_PRO2
        }
        devicesFlow.value = listOf(device)
        drainProfilesFlow.value = mapOf(
            testAddress to DrainProfile(
                model = PodModel.AIRPODS_PRO2.name,
                listeningRates = mapOf(
                    "UNKNOWN/LEFT" to DrainProfile.LearnedRate(
                        fractionPerHour = 1f / 3f,
                        sampleCount = 10,
                        updateCount = 3,
                        updatedAt = java.time.Instant.EPOCH,
                    )
                ),
            )
        )
        profilesFlow.value = listOf(
            AppleDeviceProfile(
                id = testAddress,
                label = "Test",
                address = testAddress,
                batteryEstimateEnabled = false,
            )
        )

        val vm = createViewModel()
        vm.initialize(testAddress)

        val state = vm.state.first()
        state.batteryHealth shouldBe null
        state.batteryHealthPending shouldBe false
    }

    @Test
    fun `setBatteryEstimateEnabled updates the profile`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setBatteryEstimateEnabled(false)

        coVerify { profilesRepo.updateAppleProfile(testAddress, any()) }
    }

    @Test
    fun `resetBatteryEstimate resets the estimator for the profile`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.resetBatteryEstimate()

        coVerify { batteryEstimator.reset(testAddress) }
    }

    @Test
    fun `setSleepDetection(false) as non-Pro opens upgrade and sends no command`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setSleepDetection(false)

        vm.navEvents.first().shouldBeInstanceOf<NavEvent.GoTo>().destination shouldBe Nav.Main.Upgrade()
        coVerify(exactly = 0) { aapManager.sendCommand(any(), any<AapCommand.SetSleepDetection>()) }
    }

    private fun capturedProfileUpdates(base: AppleDeviceProfile): List<AppleDeviceProfile> {
        val transforms = mutableListOf<(AppleDeviceProfile) -> AppleDeviceProfile>()
        coVerify { profilesRepo.updateAppleProfile(testAddress, capture(transforms)) }
        return transforms.map { it(base) }
    }

    private val baseProfile = AppleDeviceProfile(id = testAddress, label = "Test", address = testAddress)

    @Test
    fun `setNotifyWhenCaseLow(true) as non-Pro opens upgrade and keeps the profile`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setNotifyWhenCaseLow(true)

        vm.navEvents.first().shouldBeInstanceOf<NavEvent.GoTo>().destination shouldBe Nav.Main.Upgrade()
        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(any(), any()) }
    }

    @Test
    fun `setNotifyWhenCaseLow(true) as Pro enables the reminder`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setNotifyWhenCaseLow(true)

        capturedProfileUpdates(baseProfile).single().notifyWhenCaseLow shouldBe true
    }

    @Test
    fun `setNotifyWhenCaseLow(false) as non-Pro opens upgrade and keeps the stored reminder`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setNotifyWhenCaseLow(false)

        vm.navEvents.first().shouldBeInstanceOf<NavEvent.GoTo>().destination shouldBe Nav.Main.Upgrade()
        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(any(), any()) }
    }

    @Test
    fun `setAutoPlay(false) as non-Pro opens upgrade and keeps the stored value`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setAutoPlay(false)

        vm.navEvents.first().shouldBeInstanceOf<NavEvent.GoTo>().destination shouldBe Nav.Main.Upgrade()
        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(any(), any()) }
    }

    @Test
    fun `setConversationAction(NOTHING) as non-Pro keeps the stored action`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setConversationAction(ConversationAction.NOTHING)

        vm.navEvents.first().shouldBeInstanceOf<NavEvent.GoTo>().destination shouldBe Nav.Main.Upgrade()
        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(any(), any()) }
    }

    @Test
    fun `setChargedThreshold as non-Pro opens upgrade and keeps the stored threshold`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setChargedThreshold(80)

        vm.navEvents.first().shouldBeInstanceOf<NavEvent.GoTo>().destination shouldBe Nav.Main.Upgrade()
        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(any(), any()) }
    }

    @Test
    fun `setCaseLowThreshold snaps to the step and clamps to the range`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first()

        vm.setCaseLowThreshold(24)
        vm.setCaseLowThreshold(26)
        vm.setCaseLowThreshold(5)
        vm.setCaseLowThreshold(90)

        capturedProfileUpdates(baseProfile).map { it.caseLowThreshold } shouldBe listOf(20, 30, 10, 50)
    }

    @Test
    fun `the banner shows while this profile lacks a companion link`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first().needsCompanionLink shouldBe false

        val profile = AppleDeviceProfile(id = testAddress, label = "Test", address = testAddress)
        missingAssociationFlow.value = listOf(CompanionLinkPrompt(profile, requiredForVolume = false))

        vm.state.first().needsCompanionLink shouldBe true
        vm.state.first().companionLinkRequiredForVolume shouldBe false

        missingAssociationFlow.value = listOf(CompanionLinkPrompt(profile, requiredForVolume = true))

        vm.state.first().companionLinkRequiredForVolume shouldBe true
    }

    @Test
    fun `the info card shows the device link once this profile's address is linked`() = runVmTest {
        val vm = createViewModel()
        vm.initialize(testAddress)
        vm.state.first().isCompanionLinked shouldBe false

        linkedAddressesFlow.value = setOf("00:00:00:00:00:01")
        vm.state.first().isCompanionLinked shouldBe false

        linkedAddressesFlow.value = setOf(testAddress.uppercase())
        vm.state.first { it.isCompanionLinked }

        linkedAddressesFlow.value = null
        vm.state.first { !it.isCompanionLinked }
    }

    @Test
    fun `linking hands out the consent screen and reports a failure`() = runVmTest {
        val sender = mockk<IntentSender>()
        val vm = createViewModel()
        vm.initialize(testAddress)
        val consents = mutableListOf<LinkRequest.Consent>()
        val events = mutableListOf<DeviceSettingsViewModel.Event>()
        backgroundScope.launch { vm.requestCompanionLinkEvent.collect { consents.add(it) } }
        backgroundScope.launch { vm.events.collect { events.add(it) } }

        coEvery { companionLinkManager.link(testAddress) } returns LinkRequest.Consent(1, sender)
        vm.linkCompanion()
        coEvery { companionLinkManager.link(testAddress) } returns LinkRequest.Failed
        vm.linkCompanion()
        advanceUntilIdle()

        consents shouldBe listOf(LinkRequest.Consent(1, sender))
        events shouldBe listOf(DeviceSettingsViewModel.Event.CompanionLinkFailed)
    }
}
