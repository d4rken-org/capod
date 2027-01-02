package eu.darken.capod.profiles.ui.creation

import android.content.Context
import android.content.IntentSender
import androidx.lifecycle.SavedStateHandle
import eu.darken.capod.R
import eu.darken.capod.common.WebpageTool
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.navigation.NavEvent
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.CompanionLinkPrompt
import eu.darken.capod.monitor.core.companion.LinkFailure
import eu.darken.capod.monitor.core.companion.LinkRequest
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ProfilesSnapshot
import eu.darken.capod.profiles.ui.creation.DeviceProfileCreationViewModel.Companion.bondedDeviceItems
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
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

class DeviceProfileCreationViewModelTest : BaseTest() {

    private fun bonded(address: String, name: String?): BluetoothDevice2 = mockk {
        every { this@mockk.address } returns address
        every { this@mockk.name } returns name
        every { internal } returns null
    }

    @Nested
    inner class PairedDeviceList {

        @Test
        fun `AirPods and Beats come first, devices used by another profile last within their group`() {
            val car = bonded("00:00:00:00:00:01", "Car")
            val pods = bonded("00:00:00:00:00:02", "Pods")
            val claimedPods = bonded("00:00:00:00:00:03", "Another")
            val apple = setOf(pods.address, claimedPods.address)

            bondedDeviceItems(
                bonded = listOf(car, claimedPods, pods),
                claimedAddresses = mapOf(claimedPods.address to "Gym"),
                isApple = { it.address in apple },
            ).map { it.device.name } shouldBe listOf("Pods", "Another", "Car")
        }

        @Test
        fun `the address is shown only where two devices share a name`() {
            val first = bonded("00:00:00:00:00:01", "AirPods")
            val second = bonded("00:00:00:00:00:02", "AirPods")
            val unique = bonded("00:00:00:00:00:03", "Car")

            bondedDeviceItems(listOf(first, second, unique), emptyMap()) { false }
                .associate { it.device.address to it.showAddress } shouldBe mapOf(
                first.address to true,
                second.address to true,
                unique.address to false,
            )
        }
    }

    @Nested
    inner class Editor {

        private val testDispatcher = UnconfinedTestDispatcher()
        private val address = "CC:22:FE:25:69:63"
        private val defaultName = "My Headphones"
        private val profile = AppleDeviceProfile(id = "profile-1", label = defaultName, model = PodModel.UNKNOWN)
        private val pods = bonded(address, "AirPods Pro")

        private lateinit var profilesFlow: MutableStateFlow<List<DeviceProfile>>
        private lateinit var linkedFlow: MutableStateFlow<Set<String>?>
        private lateinit var linkManager: CompanionLinkManager
        private lateinit var repo: DeviceProfilesRepo
        private lateinit var bondedAddresses: MutableStateFlow<Set<String>>
        private lateinit var bonded: MutableList<BluetoothDevice2>
        private var vm: DeviceProfileCreationViewModel? = null

        @BeforeEach
        fun setup() {
            Dispatchers.setMain(testDispatcher)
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
                every { profilesSnapshot } returns profilesFlow.map { ProfilesSnapshot(it, isStored = true) }
            }
            bonded = mutableListOf(pods)
            bondedAddresses = MutableStateFlow(setOf(pods.address))
        }

        @AfterEach
        fun teardown() {
            vm?.vmScope?.cancel()
            vm = null
            Dispatchers.resetMain()
        }

        private fun createViewModel(
            supported: Boolean = true,
            editProfileId: String? = profile.id,
            savedState: SavedStateHandle = SavedStateHandle(),
        ) = DeviceProfileCreationViewModel(
            context = mockk<Context>(relaxed = true) {
                every { getString(R.string.profiles_name_default) } returns defaultName
            },
            dispatcherProvider = TestDispatcherProvider(testDispatcher),
            deviceProfilesRepo = repo,
            bluetoothManager = mockk<BluetoothManager2>(relaxed = true) {
                // One-shot like the real read: each call returns what is bonded at that moment.
                every { bondedDevices() } answers { flowOf(bonded.toSet()) }
                every { bondedDeviceAddresses } returns bondedAddresses
                every { isBluetoothEnabled } returns flowOf(true)
            },
            webpageTool = mockk<WebpageTool>(relaxed = true),
            companionLinkManager = linkManager.also { every { it.isSupported } returns supported },
            upgradeRepo = fakeUpgradeRepo(MutableStateFlow(true)),
            savedState = savedState,
        ).also {
            vm = it
            it.initialize(editProfileId)
        }

        private fun runVmTest(testBody: suspend TestScope.() -> Unit) = runTest(testDispatcher) { testBody() }

        @Test
        fun `saving keeps keys and a model the AirPods delivered while the editor was open`() = runVmTest {
            val transform = slot<(AppleDeviceProfile) -> AppleDeviceProfile>()
            coEvery { repo.updateAppleProfile(profile.id, capture(transform)) } returns Unit
            val vm = createViewModel(supported = false)
            vm.state.first()

            vm.updateName("Work AirPods")
            vm.saveProfile()
            advanceUntilIdle()

            val storedMeanwhile = profile.copy(
                model = PodModel.AIRPODS_PRO2,
                identityKey = ByteArray(16) { 1 },
                encryptionKey = ByteArray(16) { 2 },
                address = address,
            )
            val saved = transform.captured(storedMeanwhile)
            saved.label shouldBe "Work AirPods"
            saved.model shouldBe PodModel.AIRPODS_PRO2
            saved.identityKey.contentEquals(storedMeanwhile.identityKey) shouldBe true
            saved.encryptionKey.contentEquals(storedMeanwhile.encryptionKey) shouldBe true
            saved.address shouldBe address
        }

        @Test
        fun `selecting a device names the profile after it only while it has the default name`() = runVmTest {
            val vm = createViewModel()

            vm.updateSelectedDevice(pods)
            vm.state.first { it.name == "AirPods Pro" }

            vm.updateName("Mine")
            vm.updateSelectedDevice(null)
            vm.updateSelectedDevice(pods)
            vm.state.first().name shouldBe "Mine"
        }

        @Test
        fun `the first save with a paired device asks to link it, then leaves the editor`() = runVmTest {
            val sender = mockk<IntentSender>()
            coEvery { linkManager.link(address) } returns LinkRequest.Consent(3, sender)
            val vm = createViewModel()
            val consents = mutableListOf<LinkRequest.Consent>()
            val navEvents = mutableListOf<NavEvent>()
            backgroundScope.launch { vm.requestCompanionLinkEvent.collect { consents.add(it) } }
            backgroundScope.launch { vm.navEvents.collect { navEvents.add(it) } }

            vm.updateSelectedDevice(pods)
            vm.state.first { it.deviceLink == DeviceProfileCreationViewModel.DeviceLinkStatus.LINK_ON_SAVE }
            vm.saveProfile()
            advanceUntilIdle()

            consents shouldBe listOf(LinkRequest.Consent(3, sender))
            navEvents shouldBe emptyList()

            vm.onCompanionLinkResult(launchFailed = false)
            navEvents shouldBe listOf(NavEvent.Up)
        }

        @Test
        fun `saving leaves right away without companion links or when the device is already linked`() = runVmTest {
            val navEvents = mutableListOf<NavEvent>()
            val unsupported = createViewModel(supported = false)
            backgroundScope.launch { unsupported.navEvents.collect { navEvents.add(it) } }
            unsupported.updateSelectedDevice(pods)
            unsupported.saveProfile()
            advanceUntilIdle()
            navEvents shouldBe listOf(NavEvent.Up)

            linkedFlow.value = setOf(address)
            val linked = createViewModel()
            backgroundScope.launch { linked.navEvents.collect { navEvents.add(it) } }
            linked.updateSelectedDevice(pods)
            linked.saveProfile()
            advanceUntilIdle()
            navEvents shouldBe listOf(NavEvent.Up, NavEvent.Up)

            coVerify(exactly = 0) { linkManager.link(any()) }
        }

        @Test
        fun `a link that can't start after the save still leaves the editor`() = runVmTest {
            coEvery { linkManager.link(address) } returns LinkRequest.Failed
            val vm = createViewModel()
            val navEvents = mutableListOf<NavEvent>()
            backgroundScope.launch { vm.navEvents.collect { navEvents.add(it) } }

            vm.updateSelectedDevice(pods)
            vm.saveProfile()
            advanceUntilIdle()

            navEvents shouldBe listOf(NavEvent.Up)
        }

        @Test
        fun `edits are ignored while the save waits for the link consent`() = runVmTest {
            coEvery { linkManager.link(address) } returns LinkRequest.Consent(3, mockk())
            val vm = createViewModel()
            vm.updateSelectedDevice(pods)
            vm.saveProfile()
            advanceUntilIdle()

            vm.updateName("Changed meanwhile")
            vm.saveProfile()
            advanceUntilIdle()

            vm.state.first().name shouldBe "AirPods Pro"
            vm.state.first().canSave shouldBe false
            coVerify(exactly = 1) { repo.updateAppleProfile(profile.id, any()) }
        }

        @Test
        fun `a new profile is added once, then links and continues as the saved profile`() = runVmTest {
            val added = slot<DeviceProfile>()
            coEvery { repo.addProfile(capture(added), any()) } returns Unit
            coEvery { linkManager.link(address) } returns LinkRequest.Consent(5, mockk())
            val vm = createViewModel(editProfileId = null)
            vm.state.first().selectedModel shouldBe PodModel.UNKNOWN

            vm.updateSelectedDevice(pods)
            vm.saveProfile()
            vm.saveProfile()
            advanceUntilIdle()

            coVerify(exactly = 1) { repo.addProfile(any(), any()) }
            coVerify(exactly = 1) { linkManager.link(address) }
            vm.state.first().isEditMode shouldBe true
            (added.captured as AppleDeviceProfile).address shouldBe address
        }

        @Test
        fun `a malformed key blocks saving instead of deleting the stored key`() = runVmTest {
            val vm = createViewModel(supported = false)
            vm.updateName("Renamed")
            vm.state.first { it.canSave }

            vm.updateKeyFieldValidity("identity", isValid = false)
            vm.state.first { !it.canSave }

            vm.updateKeyFieldValidity("identity", isValid = true)
            vm.state.first { it.canSave }
        }

        @Test
        fun `clearing a key in the editor removes it from the profile`() = runVmTest {
            val stored = profile.copy(identityKey = ByteArray(16) { 1 })
            profilesFlow.value = listOf(stored)
            val transform = slot<(AppleDeviceProfile) -> AppleDeviceProfile>()
            coEvery { repo.updateAppleProfile(profile.id, capture(transform)) } returns Unit
            val vm = createViewModel(supported = false)
            vm.state.first { it.identityKey != null }

            vm.updateIdentityKey(null)
            vm.saveProfile()
            advanceUntilIdle()

            transform.captured(stored).identityKey shouldBe null
        }

        @Test
        fun `a device paired while the editor is open shows up in the list`() = runVmTest {
            val vm = createViewModel()
            vm.state.first().bondedDeviceItems.map { it.device.address } shouldBe listOf(address)

            val beats = bonded("11:22:33:44:55:66", "Powerbeats Pro")
            bonded.add(beats)
            bondedAddresses.value = setOf(address, beats.address)

            vm.state.first { it.bondedDeviceItems.size == 2 }
        }

        @Test
        fun `an invalid key also stops saving from the unsaved-changes dialog`() = runVmTest {
            val vm = createViewModel(supported = false)
            vm.updateName("Renamed")
            vm.updateKeyFieldValidity("identity", isValid = false)

            vm.saveProfile()
            advanceUntilIdle()

            coVerify(exactly = 0) { repo.updateAppleProfile(any(), any()) }
        }

        @Test
        fun `deleting is ignored while the save waits for the link consent`() = runVmTest {
            coEvery { linkManager.link(address) } returns LinkRequest.Consent(3, mockk())
            val vm = createViewModel()
            val deleteRequests = mutableListOf<Unit>()
            backgroundScope.launch { vm.showDeleteConfirmationEvent.collect { deleteRequests.add(it) } }
            vm.updateSelectedDevice(pods)
            vm.saveProfile()
            advanceUntilIdle()

            vm.requestDeleteProfile()
            vm.state.first().isSaving shouldBe true
            deleteRequests shouldBe emptyList()
        }

        @Test
        fun `after process death during the link dialog a new saved profile reopens as itself`() = runVmTest {
            val added = slot<DeviceProfile>()
            coEvery { repo.addProfile(capture(added), any()) } coAnswers {
                profilesFlow.value = profilesFlow.value + added.captured
            }
            coEvery { linkManager.link(address) } returns LinkRequest.Consent(5, mockk())
            val savedState = SavedStateHandle()
            val before = createViewModel(editProfileId = null, savedState = savedState)
            before.updateSelectedDevice(pods)
            before.saveProfile()
            advanceUntilIdle()

            // The process dies while the consent screen is in front; the same nav entry is restored.
            before.vmScope.cancel()
            val restored = createViewModel(editProfileId = null, savedState = savedState)
            val navEvents = mutableListOf<NavEvent>()
            backgroundScope.launch { restored.navEvents.collect { navEvents.add(it) } }

            restored.state.first { it.isEditMode && it.name == "AirPods Pro" }.selectedDevice?.address shouldBe address

            restored.onCompanionLinkResult(launchFailed = false)
            navEvents shouldBe listOf(NavEvent.Up)
            coVerify(exactly = 1) { repo.addProfile(any(), any()) }
        }

        @Test
        fun `a restored saved profile is updated on a later save, not added again`() = runVmTest {
            val saved = profile.copy(id = "created-before", label = "AirPods Pro", address = address)
            profilesFlow.value = listOf(saved)
            val restored = createViewModel(
                supported = false,
                editProfileId = null,
                savedState = SavedStateHandle(mapOf("saved_profile_id" to saved.id)),
            )
            restored.state.first { it.isEditMode && it.name == "AirPods Pro" }

            restored.updateName("Renamed")
            restored.saveProfile()
            advanceUntilIdle()

            coVerify(exactly = 1) { repo.updateAppleProfile(saved.id, any()) }
            coVerify(exactly = 0) { repo.addProfile(any(), any()) }
        }

        @Test
        fun `a manual link in a restored editor doesn't close it`() = runVmTest {
            val saved = profile.copy(id = "created-before", label = "AirPods Pro", address = address)
            profilesFlow.value = listOf(saved)
            every { linkManager.isLinkActive(any()) } returns true
            coEvery { linkManager.link(address) } returns LinkRequest.Consent(9, mockk())
            val restored = createViewModel(
                editProfileId = null,
                savedState = SavedStateHandle(mapOf("saved_profile_id" to saved.id, "exit_after_link" to true)),
            )
            val navEvents = mutableListOf<NavEvent>()
            backgroundScope.launch { restored.navEvents.collect { navEvents.add(it) } }
            restored.state.first { it.isEditMode }

            restored.linkCompanion()
            advanceUntilIdle()
            restored.onCompanionLinkResult(launchFailed = false)

            navEvents shouldBe emptyList()
        }

        @Test
        fun `a restored id whose profile is gone starts a new profile`() = runVmTest {
            val restored = createViewModel(
                editProfileId = null,
                savedState = SavedStateHandle(mapOf("saved_profile_id" to "deleted-meanwhile")),
            )

            val state = restored.state.first { !it.isEditMode }
            state.name shouldBe defaultName
            state.selectedModel shouldBe PodModel.UNKNOWN
        }
    }
}
