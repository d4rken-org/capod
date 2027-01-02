package eu.darken.capod.profiles.ui.creation

import android.content.Context
import android.content.IntentSender
import androidx.lifecycle.SavedStateHandle
import eu.darken.capod.common.WebpageTool
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.CompanionLinkPrompt
import eu.darken.capod.monitor.core.companion.LinkFailure
import eu.darken.capod.monitor.core.companion.LinkRequest
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.ui.creation.DeviceProfileCreationViewModel.Companion.deviceLinkStatus
import eu.darken.capod.reaction.core.conversation.ConversationAction
import eu.darken.capod.profiles.ui.creation.DeviceProfileCreationViewModel.DeviceLinkStatus
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

class DeviceLinkStatusTest : BaseTest() {

    private val address = "CC:22:FE:25:69:63"

    @Nested
    inner class Status {

        @Test
        fun `a saved, unchanged paired device reports its link state, matched case-insensitively`() {
            deviceLinkStatus(true, address, address.lowercase(), isLinked = true, isMissing = false) shouldBe
                DeviceLinkStatus.LINKED
            deviceLinkStatus(true, address, address, isLinked = false, isMissing = true) shouldBe
                DeviceLinkStatus.NOT_LINKED
        }

        @Test
        fun `hidden without a paired device and while the saved device's link state is unknown`() {
            deviceLinkStatus(true, null, null, isLinked = false, isMissing = true) shouldBe null
            deviceLinkStatus(true, " ", " ", isLinked = false, isMissing = true) shouldBe null
            deviceLinkStatus(true, address, null, isLinked = false, isMissing = true) shouldBe null
            deviceLinkStatus(true, address, address, isLinked = false, isMissing = false) shouldBe null
        }

        @Test
        fun `a paired device that isn't saved yet is linked on save`() {
            deviceLinkStatus(false, null, address, isLinked = false, isMissing = false) shouldBe
                DeviceLinkStatus.LINK_ON_SAVE
            deviceLinkStatus(true, null, address, isLinked = false, isMissing = false) shouldBe
                DeviceLinkStatus.LINK_ON_SAVE
            deviceLinkStatus(true, address, "AA:BB:CC:DD:EE:FF", isLinked = true, isMissing = false) shouldBe
                DeviceLinkStatus.LINK_ON_SAVE
        }
    }

    @Nested
    inner class Editor {

        private val testDispatcher = UnconfinedTestDispatcher()
        private val profile = AppleDeviceProfile(
            id = "profile-1",
            label = "My AirPods",
            model = PodModel.AIRPODS_PRO3,
            address = address,
        )
        private val otherDevice = bonded("AA:BB:CC:DD:EE:FF")

        private lateinit var profilesFlow: MutableStateFlow<List<DeviceProfile>>
        private lateinit var bondedFlow: MutableStateFlow<Set<BluetoothDevice2>>
        private lateinit var linkedFlow: MutableStateFlow<Set<String>?>
        private lateinit var missingFlow: MutableStateFlow<List<CompanionLinkPrompt>>
        private lateinit var failuresFlow: MutableSharedFlow<LinkFailure>
        private lateinit var linkManager: CompanionLinkManager
        private var vm: DeviceProfileCreationViewModel? = null
        private val proState = MutableStateFlow(true)

        private fun bonded(address: String): BluetoothDevice2 = mockk {
            every { this@mockk.address } returns address
            every { name } returns "AirPods"
            every { internal } returns null
        }

        @BeforeEach
        fun setup() {
            Dispatchers.setMain(testDispatcher)
            profilesFlow = MutableStateFlow(listOf(profile))
            bondedFlow = MutableStateFlow(setOf(bonded(address), otherDevice))
            linkedFlow = MutableStateFlow(null)
            missingFlow = MutableStateFlow(emptyList())
            failuresFlow = MutableSharedFlow(extraBufferCapacity = 4)
            linkManager = mockk(relaxed = true) {
                every { isSupported } returns true
                every { linkedAddresses } returns linkedFlow
                every { missingLinks } returns missingFlow
                every { linkFailures } returns failuresFlow
            }
        }

        @AfterEach
        fun teardown() {
            vm?.vmScope?.cancel()
            vm = null
            Dispatchers.resetMain()
        }

        private fun createViewModel(
            supported: Boolean = true,
            savedState: SavedStateHandle = SavedStateHandle(),
        ) = DeviceProfileCreationViewModel(
            context = mockk<Context>(relaxed = true),
            dispatcherProvider = TestDispatcherProvider(testDispatcher),
            deviceProfilesRepo = mockk<DeviceProfilesRepo>(relaxed = true) {
                every { profiles } returns profilesFlow
            },
            bluetoothManager = mockk<BluetoothManager2>(relaxed = true) {
                every { bondedDevices() } returns bondedFlow
                every { bondedDeviceAddresses } returns bondedFlow.map { set -> set.map { it.address }.toSet() }
                every { isBluetoothEnabled } returns flowOf(true)
            },
            webpageTool = mockk<WebpageTool>(relaxed = true),
            companionLinkManager = linkManager.also { every { it.isSupported } returns supported },
            upgradeRepo = fakeUpgradeRepo(proState),
            savedState = savedState,
        ).also {
            vm = it
            it.initialize(profile.id)
        }

        private fun runVmTest(testBody: suspend TestScope.() -> Unit) = runTest(testDispatcher) { testBody() }

        @Test
        fun `shows linked, not linked, or nothing until the first successful read`() = runVmTest {
            val vm = createViewModel()
            vm.state.first().deviceLink shouldBe null

            missingFlow.value = listOf(CompanionLinkPrompt(profile, requiredForVolume = false))
            linkedFlow.value = emptySet()
            vm.state.first { it.deviceLink == DeviceLinkStatus.NOT_LINKED }

            missingFlow.value = emptyList()
            linkedFlow.value = setOf(address)
            vm.state.first { it.deviceLink == DeviceLinkStatus.LINKED }
        }

        @Test
        fun `a failed read that empties the linked set doesn't offer linking`() = runVmTest {
            val vm = createViewModel()
            linkedFlow.value = emptySet()

            vm.state.first().deviceLink shouldBe null
        }

        @Test
        fun `link on save for another paired device, hidden for an unbonded device or without CDM`() = runVmTest {
            linkedFlow.value = setOf(address)
            val vm = createViewModel()
            vm.state.first { it.deviceLink == DeviceLinkStatus.LINKED }

            vm.updateSelectedDevice(otherDevice)
            vm.state.first { it.deviceLink == DeviceLinkStatus.LINK_ON_SAVE }
            vm.updateSelectedDevice(bonded(address))
            vm.state.first { it.deviceLink == DeviceLinkStatus.LINKED }

            bondedFlow.value = setOf(otherDevice)
            vm.state.first { it.deviceLink == null }

            createViewModel(supported = false).state.first().deviceLink shouldBe null
        }

        @Test
        fun `linking hands out consent, reports its own failures, and drops consent after a selection change`() =
            runVmTest {
                val sender = mockk<IntentSender>()
                val vm = createViewModel()
                val consents = mutableListOf<LinkRequest.Consent>()
                var failures = 0
                backgroundScope.launch { vm.requestCompanionLinkEvent.collect { consents.add(it) } }
                backgroundScope.launch { vm.companionLinkFailedEvent.collect { failures++ } }
                every { linkManager.isLinkActive(any()) } returns true

                coEvery { linkManager.link(address) } returns LinkRequest.Consent(7, sender)
                vm.linkCompanion()
                advanceUntilIdle()
                consents shouldBe listOf(LinkRequest.Consent(7, sender))
                vm.isCompanionLinkCurrent(consents.single()) shouldBe true

                failuresFlow.emit(LinkFailure(requestId = 8, reason = "other request"))
                failuresFlow.emit(LinkFailure(requestId = 7, reason = "denied"))
                advanceUntilIdle()
                failures shouldBe 1

                vm.updateSelectedDevice(otherDevice)
                vm.isCompanionLinkCurrent(consents.single()) shouldBe false
                verify { linkManager.finishLink(7) }

                vm.linkCompanion()
                advanceUntilIdle()
                consents.size shouldBe 1
            }

        @Test
        fun `the unlink dialog warns about mute and lower volume only where the link grants them`() = runVmTest {
            linkedFlow.value = setOf(address)
            every { linkManager.linkGrantsAudioControl } returns true
            createViewModel().state.first { it.deviceLink != null }.unlinkStopsAudioControl shouldBe false

            profilesFlow.value = listOf(profile.copy(conversationAction = ConversationAction.LOWER_VOLUME))
            createViewModel().state.first { it.deviceLink != null }.unlinkStopsAudioControl shouldBe true

            proState.value = false
            createViewModel().state.first { it.deviceLink != null }.unlinkStopsAudioControl shouldBe false

            proState.value = true
            every { linkManager.linkGrantsAudioControl } returns false
            createViewModel().state.first { it.deviceLink != null }.unlinkStopsAudioControl shouldBe false
        }

        @Test
        fun `unlinking removes the saved device's link and reports a failure`() = runVmTest {
            val vm = createViewModel()
            var failures = 0
            backgroundScope.launch { vm.companionUnlinkFailedEvent.collect { failures++ } }

            coEvery { linkManager.unlink(address) } returns true
            vm.unlinkCompanion()
            advanceUntilIdle()
            failures shouldBe 0

            coEvery { linkManager.unlink(address) } returns false
            vm.unlinkCompanion()
            advanceUntilIdle()
            failures shouldBe 1
            coVerify(exactly = 2) { linkManager.unlink(address) }
        }
    }
}
