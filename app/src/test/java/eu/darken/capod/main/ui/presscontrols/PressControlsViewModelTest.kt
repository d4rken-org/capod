package eu.darken.capod.main.ui.presscontrols

import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.main.core.PermissionTool
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.reaction.core.stem.StemAction
import eu.darken.capod.reaction.core.stem.StemActionsConfig
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import testhelpers.BaseTest
import testhelpers.coroutine.TestDispatcherProvider
import testhelpers.livedata.InstantExecutorExtension

@ExtendWith(InstantExecutorExtension::class)
class PressControlsViewModelTest : BaseTest() {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val testProfileId: BluetoothAddress = "AA:BB:CC:DD:EE:FF"
    private var vm: PressControlsViewModel? = null

    private lateinit var deviceMonitor: DeviceMonitor
    private lateinit var aapManager: AapConnectionManager
    private lateinit var upgradeRepo: UpgradeRepo
    private lateinit var profilesRepo: DeviceProfilesRepo
    private lateinit var permissionTool: PermissionTool
    private lateinit var profilesFlow: MutableStateFlow<List<DeviceProfile>>
    private lateinit var devicesFlow: MutableStateFlow<List<PodDevice>>
    private lateinit var upgradeInfoFlow: MutableStateFlow<UpgradeRepo.Info>

    private fun makeProfile(stemActions: StemActionsConfig = StemActionsConfig()) =
        AppleDeviceProfile(id = testProfileId, label = "Test", address = testProfileId, stemActions = stemActions)

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        devicesFlow = MutableStateFlow(emptyList())
        val syntheticDevice = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testProfileId
            every { it.address } returns testProfileId
            every { it.isAapReady } returns true
        }
        deviceMonitor = mockk {
            every { devices } returns devicesFlow
            coEvery { getDeviceForProfile(testProfileId) } returns syntheticDevice
        }
        aapManager = mockk(relaxed = true)
        upgradeInfoFlow = MutableStateFlow(mockk<UpgradeRepo.Info>(relaxed = true).also {
            every { it.isPro } returns false
            // Hot flow + settled + no error: isProForUi resolves immediately. A finite flowOf or an
            // unsettled Info would send every gate through the fail-open timeout path instead.
            every { it.isSettled } returns true
            every { it.error } returns null
        })
        upgradeRepo = mockk {
            every { upgradeInfo } returns upgradeInfoFlow
        }
        profilesFlow = MutableStateFlow(listOf(makeProfile()))
        profilesRepo = mockk(relaxed = true) {
            every { profiles } returns profilesFlow
            // Make updateAppleProfile actually mutate the in-memory profile flow.
            coEvery { updateAppleProfile(testProfileId, any()) } coAnswers {
                @Suppress("UNCHECKED_CAST")
                val transform = arg<(AppleDeviceProfile) -> AppleDeviceProfile>(1)
                val current = profilesFlow.value
                    .filterIsInstance<AppleDeviceProfile>()
                    .first { it.id == testProfileId }
                profilesFlow.value = profilesFlow.value.map {
                    if (it.id == testProfileId) transform(current) else it
                }
            }
        }
        permissionTool = mockk(relaxed = true) {
            every { missingPermissions } returns MutableStateFlow(emptySet<Permission>())
        }
    }

    @AfterEach
    fun teardown() {
        vm?.vmScope?.cancel()
        vm = null
        Dispatchers.resetMain()
    }

    private fun runVmTest(testBody: suspend TestScope.() -> Unit) = runTest(testDispatcher) {
        try {
            testBody()
        } finally {
            vm?.vmScope?.cancel()
            vm = null
        }
    }

    private fun createViewModel() = PressControlsViewModel(
        dispatcherProvider = TestDispatcherProvider(testDispatcher),
        deviceMonitor = deviceMonitor,
        aapManager = aapManager,
        upgradeRepo = upgradeRepo,
        profilesRepo = profilesRepo,
        permissionTool = permissionTool,
    ).also { vm = it }

    @Test
    fun `setLeftSingle as Pro persists action to profile`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.setLeftSingle(StemAction.PlayPause)

        coVerify { profilesRepo.updateAppleProfile(testProfileId, any()) }
        profilesFlow.value
            .filterIsInstance<AppleDeviceProfile>()
            .first().stemActions.leftSingle shouldBe StemAction.PlayPause
    }

    @Test
    fun `setLeftSingle to non-None as free user navigates to Upgrade and does not mutate`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.setLeftSingle(StemAction.PlayPause)

        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(testProfileId, any()) }
        profilesFlow.value
            .filterIsInstance<AppleDeviceProfile>()
            .first().stemActions.leftSingle shouldBe StemAction.None
    }

    @Test
    fun `setLeftSingle to None as free user keeps the stored mapping`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false
        profilesFlow.value = listOf(makeProfile(StemActionsConfig(leftSingle = StemAction.PlayPause)))

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.setLeftSingle(StemAction.None)

        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(testProfileId, any()) }
        profilesFlow.value
            .filterIsInstance<AppleDeviceProfile>()
            .first().stemActions.leftSingle shouldBe StemAction.PlayPause
    }

    @Test
    fun `a free user sees the mappings in effect, not the stored ones`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false
        profilesFlow.value = listOf(makeProfile(StemActionsConfig(leftSingle = StemAction.PlayPause)))

        val vm = createViewModel()
        vm.initialize(testProfileId)

        vm.state.first().stemActions shouldBe StemActionsConfig()
    }

    @Test
    fun `setLeftSingle to current value as free user is a no-op`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.setLeftSingle(StemAction.None) // already None

        coVerify(exactly = 0) { profilesRepo.updateAppleProfile(testProfileId, any()) }
    }

    @Test
    fun `setLeftSingle assigns NoAction to right side when right was None`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.setLeftSingle(StemAction.PlayPause)

        val updated = profilesFlow.value
            .filterIsInstance<AppleDeviceProfile>()
            .first().stemActions
        updated.leftSingle shouldBe StemAction.PlayPause
        updated.rightSingle shouldBe StemAction.NoAction
    }

    @Test
    fun `setLeftSingle to None clears the opposite side too`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        profilesFlow.value = listOf(
            makeProfile(StemActionsConfig(leftSingle = StemAction.PlayPause, rightSingle = StemAction.NoAction))
        )

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.setLeftSingle(StemAction.None)

        val updated = profilesFlow.value
            .filterIsInstance<AppleDeviceProfile>()
            .first().stemActions
        updated.leftSingle shouldBe StemAction.None
        updated.rightSingle shouldBe StemAction.None
    }

    @Test
    fun `resetAll wipes stemActions on the profile`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns true
        profilesFlow.value = listOf(
            makeProfile(StemActionsConfig(leftSingle = StemAction.PlayPause, rightLong = StemAction.VolumeUp))
        )

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.resetAll()

        profilesFlow.value
            .filterIsInstance<AppleDeviceProfile>()
            .first().stemActions shouldBe StemActionsConfig()
    }

    @Test
    fun `setPressSpeed sends AAP command and is not Pro-gated`() = runVmTest {
        every { upgradeInfoFlow.value.isPro } returns false

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.setPressSpeed(AapSetting.PressSpeed.Value.SLOWER)

        coVerify {
            aapManager.sendCommand(testProfileId, AapCommand.SetPressSpeed(AapSetting.PressSpeed.Value.SLOWER))
        }
    }

    @Test
    fun `setPressSpeed failure emits SendFailed event`() = runVmTest {
        coEvery {
            aapManager.sendCommand(testProfileId, AapCommand.SetPressSpeed(AapSetting.PressSpeed.Value.SLOWEST))
        } throws IllegalStateException("socket closed")

        val vm = createViewModel()
        vm.initialize(testProfileId)
        vm.state.first()

        vm.setPressSpeed(AapSetting.PressSpeed.Value.SLOWEST)

        val event = vm.events.first()
        val sendFailed = event.shouldBeInstanceOf<PressControlsViewModel.Event.SendFailed>()
        sendFailed.command shouldBe AapCommand.SetPressSpeed(AapSetting.PressSpeed.Value.SLOWEST)
        sendFailed.message shouldBe "socket closed"
    }

    @Test
    fun `state isAapReady reflects device readiness`() = runVmTest {
        val notReady = mockk<PodDevice>(relaxed = true).also {
            every { it.profileId } returns testProfileId
            every { it.address } returns testProfileId
            every { it.isAapReady } returns false
        }
        coEvery { deviceMonitor.getDeviceForProfile(testProfileId) } returns notReady

        val vm = createViewModel()
        vm.initialize(testProfileId)

        vm.state.first().isAapReady shouldBe false
    }
}
