package eu.darken.capod.monitor.core.companion

import eu.darken.capod.main.core.GeneralSettings
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.reaction.core.conversation.ConversationAction
import eu.darken.capod.reaction.core.stem.StemAction
import eu.darken.capod.reaction.core.stem.StemActionsConfig
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.coroutine.TestDispatcherProvider
import testhelpers.datastore.FakeDataStoreValue
import testhelpers.upgrade.fakeUpgradeRepo

class CompanionLinkReminderTest : BaseTest() {

    private val muting = AppleDeviceProfile(
        label = "Muting",
        address = ADDRESS,
        stemActions = StemActionsConfig(rightLong = StemAction.MuteToggle),
    )
    private val lowering = AppleDeviceProfile(
        label = "Lowering",
        address = OTHER_ADDRESS,
        conversationAction = ConversationAction.LOWER_VOLUME,
    )
    private val plain = AppleDeviceProfile(label = "Plain", address = ADDRESS)

    @Nested
    inner class Candidate {

        @Test
        fun `an unlinked profile using mute or lower volume is a candidate, matched case-insensitively`() {
            linkReminderCandidate(listOf(muting, lowering), emptyList(), ADDRESS.lowercase(), proFeatures = true) shouldBe muting
            linkReminderCandidate(listOf(muting, lowering), emptyList(), OTHER_ADDRESS, proFeatures = true) shouldBe lowering
        }

        @Test
        fun `a linked profile is no candidate`() {
            linkReminderCandidate(
                profiles = listOf(muting),
                associations = listOf(CompanionAssociation(id = 1, address = ADDRESS.lowercase())),
                address = ADDRESS,
                proFeatures = true,
            ) shouldBe null
        }

        @Test
        fun `a profile without audio control or another address is no candidate`() {
            linkReminderCandidate(listOf(plain), emptyList(), ADDRESS, proFeatures = true) shouldBe null
            linkReminderCandidate(listOf(muting), emptyList(), OTHER_ADDRESS, proFeatures = true) shouldBe null
        }
    }

    @Nested
    inner class Reminder {

        private val profiles = MutableStateFlow<List<DeviceProfile>>(listOf(muting))
        private val reminded = FakeDataStoreValue(emptySet<String>())
        private val associations = mutableListOf<CompanionAssociation>()
        private var supported = true
        private var grantsAudioControl = true
        private var notificationsEnabled = true
        private val notifications = mockk<CompanionLinkNotifications>(relaxed = true) {
            every { isEnabled } answers { notificationsEnabled }
        }
        private val gateway = mockk<CompanionDeviceGateway> {
            every { isSupported } answers { supported }
            every { linkGrantsAudioControl } answers { grantsAudioControl }
            every { associations() } answers { associations.toList() }
        }

        private fun TestScope.createReminder() = CompanionLinkReminder(
            appScope = backgroundScope,
            dispatcherProvider = TestDispatcherProvider(UnconfinedTestDispatcher(testScheduler)),
            gateway = gateway,
            profilesRepo = mockk<DeviceProfilesRepo> { every { profiles } returns this@Reminder.profiles },
            generalSettings = mockk<GeneralSettings> { every { companionLinkRemindedProfiles } returns reminded.mock },
            notifications = notifications,
            upgradeRepo = fakeUpgradeRepo(),
        )

        @Test
        fun `notifies once per profile`() = runTest {
            val reminder = createReminder()

            reminder.onAudioControlIgnored(ADDRESS)
            reminder.onAudioControlIgnored(ADDRESS)
            runCurrent()

            verify(exactly = 1) { notifications.show(muting.id, "Muting") }
            reminded.value shouldBe setOf(muting.id)
        }

        @Test
        fun `an already reminded profile costs no association lookup`() = runTest {
            reminded.value = setOf(muting.id)

            createReminder().onAudioControlIgnored(ADDRESS)
            runCurrent()

            verify(exactly = 0) { gateway.associations() }
            verify(exactly = 0) { notifications.show(any(), any()) }
        }

        @Test
        fun `a withdrawn report neither notifies nor uses up the reminder`() = runTest {
            createReminder().onAudioControlIgnored(ADDRESS) { false }
            runCurrent()

            verify(exactly = 0) { notifications.show(any(), any()) }
            reminded.value shouldBe emptySet()
        }

        @Test
        fun `a failed post doesn't use up the reminder`() = runTest {
            every { notifications.show(any(), any()) } throws IllegalStateException("no channel") andThen Unit
            val reminder = createReminder()

            reminder.onAudioControlIgnored(ADDRESS)
            runCurrent()
            reminded.value shouldBe emptySet()

            reminder.onAudioControlIgnored(ADDRESS)
            runCurrent()

            verify(exactly = 2) { notifications.show(muting.id, "Muting") }
            reminded.value shouldBe setOf(muting.id)
        }

        @Test
        fun `stays quiet where the link doesn't grant audio control`() = runTest {
            grantsAudioControl = false

            createReminder().onAudioControlIgnored(ADDRESS)
            runCurrent()

            verify(exactly = 0) { notifications.show(any(), any()) }
        }

        @Test
        fun `stays quiet for a linked profile`() = runTest {
            associations += CompanionAssociation(id = 1, address = ADDRESS)

            createReminder().onAudioControlIgnored(ADDRESS)
            runCurrent()

            verify(exactly = 0) { notifications.show(any(), any()) }
        }

        @Test
        fun `disabled notifications don't use up the reminder`() = runTest {
            notificationsEnabled = false
            val reminder = createReminder()
            reminder.onAudioControlIgnored(ADDRESS)
            runCurrent()
            reminded.value shouldBe emptySet()

            notificationsEnabled = true
            reminder.onAudioControlIgnored(ADDRESS)
            runCurrent()

            verify(exactly = 1) { notifications.show(muting.id, "Muting") }
        }
    }

    companion object {
        private const val ADDRESS = "CC:22:FE:25:69:63"
        private const val OTHER_ADDRESS = "AA:BB:CC:DD:EE:FF"
    }
}
