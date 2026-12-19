package eu.darken.capod.monitor.core.companion

import android.content.IntentSender
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ProfilesSnapshot
import eu.darken.capod.reaction.core.conversation.ConversationAction
import eu.darken.capod.reaction.core.conversation.ConversationReaction
import eu.darken.capod.reaction.core.stem.StemAction
import eu.darken.capod.reaction.core.stem.StemActionsConfig
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import testhelpers.BaseTest
import testhelpers.coroutine.TestDispatcherProvider
import testhelpers.upgrade.fakeUpgradeRepo
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class CompanionLinkManagerTest : BaseTest() {

    private fun profile(
        address: String? = ADDRESS,
        stemActions: StemActionsConfig = StemActionsConfig(),
        conversationAction: ConversationAction = ConversationAction.NOTHING,
    ) = AppleDeviceProfile(
        label = "Test",
        address = address,
        stemActions = stemActions,
        conversationAction = conversationAction,
    )

    private fun needing(address: String = ADDRESS) =
        profile(address = address, conversationAction = ConversationAction.LOWER_VOLUME)

    @Nested
    inner class Requirement {

        @Test
        fun `mute toggle on any stem slot uses audio control`() {
            profile(stemActions = StemActionsConfig(rightLong = StemAction.MuteToggle))
                .usesAudioControl(proFeatures = true) shouldBe true
            profile(stemActions = StemActionsConfig(leftDouble = StemAction.MuteToggle))
                .usesAudioControl(proFeatures = true) shouldBe true
        }

        @Test
        fun `lower volume on speech uses audio control`() {
            needing().usesAudioControl(proFeatures = true) shouldBe true
        }

        @Test
        fun `volume up and down and pause on speech do not use audio control`() {
            profile(
                stemActions = StemActionsConfig(leftSingle = StemAction.VolumeUp, rightSingle = StemAction.VolumeDown),
                conversationAction = ConversationAction.PAUSE,
            ).usesAudioControl(proFeatures = true) shouldBe false
        }

        @Test
        fun `every addressed profile can link, one without address cannot`() {
            profile().canLink() shouldBe true
            profile(address = null).canLink() shouldBe false
            profile(address = " ").canLink() shouldBe false
        }

        @Test
        fun `an associated profile is not reported as missing, matched case-insensitively`() {
            val associated = profile()
            val other = profile(address = OTHER_ADDRESS)

            findMissingLinks(
                profiles = listOf(associated, other, profile(address = null)),
                associations = listOf(CompanionAssociation(id = 1, address = ADDRESS.lowercase())),
                linkGrantsAudioControl = false,
                proFeatures = true,
            ) shouldContainExactly listOf(CompanionLinkPrompt(other, requiredForVolume = false))
        }

        @Test
        fun `the link is required for volume only where it grants audio control and the profile uses it`() {
            val plain = profile()
            val volume = needing(address = OTHER_ADDRESS)

            findMissingLinks(listOf(plain, volume), emptyList(), linkGrantsAudioControl = true, proFeatures = true) shouldContainExactly listOf(
                CompanionLinkPrompt(plain, requiredForVolume = false),
                CompanionLinkPrompt(volume, requiredForVolume = true),
            )
            findMissingLinks(listOf(volume), emptyList(), linkGrantsAudioControl = false, proFeatures = true) shouldContainExactly listOf(
                CompanionLinkPrompt(volume, requiredForVolume = false),
            )
        }

        @Test
        fun `without Pro a stored mute or lower volume doesn't make the link required`() {
            val volume = needing(address = OTHER_ADDRESS)
            val muting = profile(stemActions = StemActionsConfig(rightLong = StemAction.MuteToggle))

            muting.usesAudioControl(proFeatures = false) shouldBe false
            findMissingLinks(listOf(volume), emptyList(), linkGrantsAudioControl = true, proFeatures = false) shouldContainExactly
                listOf(CompanionLinkPrompt(volume, requiredForVolume = false))
        }
    }

    @Nested
    inner class Plan {

        private val first = CompanionAssociation(id = 1, address = ADDRESS.lowercase())
        private val second = CompanionAssociation(id = 2, address = OTHER_ADDRESS)
        private val addressless = CompanionAssociation(id = 3, address = null)

        @Test
        fun `observes associations matching a profile and removes stale ones`() {
            planCompanionSync(
                profiles = listOf(profile()),
                associations = listOf(first, second, addressless),
            ) shouldBe CompanionSyncPlan(observe = setOf(first), remove = setOf(second, addressless))
        }

        @Test
        fun `a pending volume restore keeps its association observed without a profile`() {
            planCompanionSync(
                profiles = listOf(profile(address = OTHER_ADDRESS)),
                associations = listOf(first, second),
                keepObserving = ADDRESS.lowercase(),
            ) shouldBe CompanionSyncPlan(observe = setOf(first, second), remove = emptySet())
        }

        @Test
        fun `an empty profile list removes only when authoritative`() {
            planCompanionSync(
                profiles = emptyList(),
                associations = listOf(first),
                emptyProfilesAreAuthoritative = true,
            ) shouldBe CompanionSyncPlan(observe = emptySet(), remove = setOf(first))
        }

        @Test
        fun `an empty profile list removes nothing`() {
            planCompanionSync(
                profiles = emptyList(),
                associations = listOf(first),
            ) shouldBe CompanionSyncPlan(observe = emptySet(), remove = emptySet())
        }
    }

    @Nested
    inner class Sync {

        private val gateway = FakeGateway()
        private val profiles = MutableStateFlow<List<DeviceProfile>>(emptyList())
        private val profilesStored = MutableStateFlow(true)
        private val pendingRestore = MutableStateFlow<String?>(null)
        private val notifications = mockk<CompanionLinkNotifications>(relaxed = true)

        private fun TestScope.createAccess(scope: CoroutineScope = backgroundScope) = CompanionLinkManager(
            appScope = scope,
            dispatcherProvider = TestDispatcherProvider(UnconfinedTestDispatcher(testScheduler)),
            profilesRepo = mockk<DeviceProfilesRepo>().also {
                every { it.profiles } returns profiles
                every { it.profilesSnapshot } returns combine(profiles, profilesStored) { list, stored ->
                    ProfilesSnapshot(list, isStored = stored)
                }
            },
            gateway = gateway,
            conversationReaction = mockk<ConversationReaction>().also {
                every { it.pendingVolumeRestore } returns pendingRestore
            },
            notifications = notifications,
            upgradeRepo = fakeUpgradeRepo(),
        )

        @Test
        fun `cancels the link reminder of a linked profile where the link grants audio control`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            val linked = needing()
            profiles.value = listOf(linked, needing(address = OTHER_ADDRESS))

            gateway.linkGrantsAudioControl = false
            createAccess().start()
            runCurrent()
            verify(exactly = 0) { notifications.cancel(any()) }

            gateway.linkGrantsAudioControl = true
            createAccess().start()
            runCurrent()
            verify(exactly = 1) { notifications.cancel(linked.id) }
        }

        @Test
        fun `unlinking removes the device's association, matched case-insensitively`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            gateway.stored += CompanionAssociation(id = 2, address = OTHER_ADDRESS)
            val access = createAccess()

            access.unlink(ADDRESS.lowercase()) shouldBe true

            gateway.calls shouldContainExactly listOf("unobserve 1", "disassociate 1")
            gateway.stored shouldContainExactly listOf(CompanionAssociation(id = 2, address = OTHER_ADDRESS))
        }

        @Test
        fun `unlinking reports a failed removal and treats a missing association as done`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            gateway.failDisassociate = true
            val access = createAccess()

            access.unlink(ADDRESS) shouldBe false
            access.unlink(OTHER_ADDRESS) shouldBe true

            gateway.failRead = true
            access.unlink(ADDRESS) shouldBe false
        }

        @Test
        fun `unlinking removes every association of the device`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            gateway.stored += CompanionAssociation(id = 3, address = ADDRESS.lowercase())
            val access = createAccess()

            access.unlink(ADDRESS) shouldBe true

            gateway.stored shouldBe emptyList()
        }

        @Test
        fun `unlinking is refused while a volume restore needs the link`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            pendingRestore.value = ADDRESS.lowercase()
            val access = createAccess()

            access.unlink(ADDRESS) shouldBe false

            gateway.calls shouldBe emptyList()
        }

        @Test
        fun `a failed unlink observes the kept association again`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(profile())
            val access = createAccess()
            access.start()
            runCurrent()

            gateway.failDisassociate = true
            access.unlink(ADDRESS) shouldBe false
            runCurrent()

            gateway.calls shouldBe listOf("observe 1", "unobserve 1", "disassociate 1 failed", "observe 1")
            access.linkedAddresses.first() shouldBe setOf(ADDRESS.uppercase())
        }

        @Test
        fun `a successful unlink shows as unlinked even if the next read fails`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(profile())
            val access = createAccess()
            access.start()
            runCurrent()
            access.linkedAddresses.first() shouldBe setOf(ADDRESS.uppercase())

            gateway.failRead = false
            access.unlink(ADDRESS) shouldBe true
            gateway.failRead = true
            runCurrent()

            access.linkedAddresses.first() shouldBe emptySet()
            access.missingLinks.first().map { it.profile.address } shouldBe listOf(ADDRESS)
        }

        @Test
        fun `does nothing when unsupported`() = runTest {
            gateway.isSupported = false
            gateway.stored += CompanionAssociation(id = 1, address = OTHER_ADDRESS)
            profiles.value = listOf(needing())

            val access = createAccess()
            access.start()
            runCurrent()

            gateway.calls shouldBe emptyList()
            access.missingLinks.first() shouldBe emptyList()
            access.linkedAddresses.first() shouldBe emptySet()
        }

        @Test
        fun `linked addresses count as empty after a failed read and recover with the next one`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            gateway.failRead = true
            profiles.value = listOf(profile())
            val access = createAccess()
            access.start()
            runCurrent()

            access.linkedAddresses.first() shouldBe emptySet()

            gateway.failRead = false
            access.refresh()
            runCurrent()
            access.linkedAddresses.first() shouldBe setOf(ADDRESS.uppercase())
        }

        @Test
        fun `linked addresses are unknown before the first read and uppercased after it`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS.lowercase())
            profiles.value = listOf(profile())
            val access = createAccess()

            access.linkedAddresses.first() shouldBe null

            access.start()
            runCurrent()
            access.linkedAddresses.first() shouldBe setOf(ADDRESS.uppercase())
        }

        @Test
        fun `observes a needed association once across refreshes`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(needing())

            val access = createAccess()
            access.start()
            runCurrent()
            access.refresh()
            runCurrent()

            gateway.calls shouldBe listOf("observe 1")
        }

        @Test
        fun `retries a failed observation on the next refresh`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            gateway.failObserve = true
            profiles.value = listOf(needing())

            val access = createAccess()
            access.start()
            runCurrent()
            gateway.failObserve = false
            access.refresh()
            runCurrent()

            gateway.calls shouldBe listOf("observe 1 failed", "observe 1")
        }

        @Test
        fun `removes a stale association and stops observing it`() = runTest {
            gateway.stored += CompanionAssociation(id = 2, address = OTHER_ADDRESS)
            profiles.value = listOf(needing())

            createAccess().start()
            runCurrent()

            gateway.calls shouldBe listOf("unobserve 2", "disassociate 2")
            gateway.stored shouldBe emptyList()
        }

        @Test
        fun `removes a deleted profile's association only after its pending volume restore finished`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(needing())
            createAccess().start()
            runCurrent()

            pendingRestore.value = ADDRESS.lowercase()
            profiles.value = listOf(profile(address = OTHER_ADDRESS))
            runCurrent()
            gateway.calls shouldBe listOf("observe 1")

            pendingRestore.value = null
            runCurrent()
            gateway.calls shouldBe listOf("observe 1", "unobserve 1", "disassociate 1")
        }

        @Test
        fun `observes an association of a profile without volume features`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(profile())

            createAccess().start()
            runCurrent()

            gateway.calls shouldBe listOf("observe 1")
        }


        @Test
        fun `an unreadable profile store keeps every association`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = emptyList()
            profilesStored.value = false

            createAccess().start()
            runCurrent()

            gateway.calls shouldBe emptyList()
        }

        @Test
        fun `a failed read keeps the last known associations and removes nothing`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(needing())
            val access = createAccess()
            access.start()
            runCurrent()

            gateway.failRead = true
            val moved = needing(address = OTHER_ADDRESS)
            profiles.value = listOf(moved)
            runCurrent()

            gateway.calls shouldBe listOf("observe 1")
            access.missingLinks.first() shouldBe listOf(CompanionLinkPrompt(moved, requiredForVolume = false))
        }

        @Test
        fun `no link card, but an emission, before associations were read`() = runTest {
            gateway.failRead = true
            profiles.value = listOf(needing())

            val access = createAccess()
            access.start()
            val missing = mutableListOf<List<AppleDeviceProfile>>()
            backgroundScope.launch { access.missingLinks.collect { prompts -> missing.add(prompts.map { it.profile }) } }
            runCurrent()

            missing shouldBe listOf(emptyList())

            gateway.failRead = false
            access.refresh()
            runCurrent()

            missing shouldBe listOf(emptyList(), profiles.value.filterIsInstance<AppleDeviceProfile>())
        }

        @Test
        fun `a decode failure after profiles were loaded keeps the association`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(needing())
            createAccess().start()
            runCurrent()

            profilesStored.value = false
            profiles.value = emptyList()
            runCurrent()

            gateway.calls shouldBe listOf("observe 1")
        }

        @Test
        fun `deleting the last profile removes its association`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(needing())
            createAccess().start()
            runCurrent()

            profiles.value = emptyList()
            runCurrent()

            gateway.calls shouldBe listOf("observe 1", "unobserve 1", "disassociate 1")
        }

        @Test
        fun `a failed disassociate after a successful stop re-observes once the profile is back`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(needing())
            createAccess().start()
            runCurrent()

            gateway.failDisassociate = true
            profiles.value = listOf(needing(address = OTHER_ADDRESS))
            runCurrent()
            gateway.failDisassociate = false
            profiles.value = listOf(needing())
            runCurrent()

            gateway.calls shouldBe listOf("observe 1", "unobserve 1", "disassociate 1 failed", "observe 1")
        }

        @Test
        fun `link hands out the consent screen`() = runTest {
            val sender = mockk<IntentSender>()
            val access = createAccess()

            val result = async { access.link(ADDRESS) }
            runCurrent()
            gateway.lastCallback!!.onPending(sender)

            result.await().shouldBeInstanceOf<LinkRequest.Consent>().intentSender shouldBe sender
        }

        @Test
        fun `link fails before the consent screen`() = runTest {
            val access = createAccess()

            val result = async { access.link(ADDRESS) }
            runCurrent()
            gateway.lastCallback!!.onFailure(cancelled = false, reason = "no device")

            result.await() shouldBe LinkRequest.Failed
        }

        @Test
        fun `link cancelled before the consent screen reports cancelled`() = runTest {
            val access = createAccess()

            val result = async { access.link(ADDRESS) }
            runCurrent()
            gateway.lastCallback!!.onFailure(cancelled = true, reason = "user rejected")

            result.await() shouldBe LinkRequest.Cancelled
        }

        @Test
        fun `a second link is busy until the consent screen returned`() = runTest {
            val access = createAccess()

            val first = async { access.link(ADDRESS) }
            runCurrent()
            access.link(ADDRESS) shouldBe LinkRequest.Busy
            gateway.lastCallback!!.onPending(mockk())
            val consent = first.await().shouldBeInstanceOf<LinkRequest.Consent>()
            access.link(ADDRESS) shouldBe LinkRequest.Busy

            access.finishLink(consent.requestId)
            val again = async { access.link(ADDRESS) }
            runCurrent()
            gateway.associateCalls shouldBe 2
            again.cancel()
        }

        @Test
        fun `an unanswered consent screen releases the guard after a while`() = runTest {
            val access = createAccess()

            val first = async { access.link(ADDRESS) }
            runCurrent()
            gateway.lastCallback!!.onPending(mockk())
            val consent = first.await().shouldBeInstanceOf<LinkRequest.Consent>()
            access.isLinkActive(consent.requestId) shouldBe true
            advanceTimeBy(6.minutes)
            runCurrent()
            access.isLinkActive(consent.requestId) shouldBe false

            val again = async { access.link(ADDRESS) }
            runCurrent()
            gateway.associateCalls shouldBe 2
            again.cancel()
        }

        @Test
        fun `link times out without a consent screen and ignores a late failure`() = runTest {
            val access = createAccess()
            val failures = mutableListOf<LinkFailure>()
            backgroundScope.launch { access.linkFailures.collect { failures.add(it) } }

            val result = async { access.link(ADDRESS) }
            runCurrent()
            advanceTimeBy(61.seconds)

            result.await() shouldBe LinkRequest.Failed
            gateway.lastCallback!!.onFailure(cancelled = false, reason = "discovery timed out")
            runCurrent()
            failures shouldBe emptyList()
        }

        @Test
        fun `a cancellation after the consent screen is not reported`() = runTest {
            val access = createAccess()
            val failures = mutableListOf<LinkFailure>()
            backgroundScope.launch { access.linkFailures.collect { failures.add(it) } }

            val result = async { access.link(ADDRESS) }
            runCurrent()
            gateway.lastCallback!!.onPending(mockk())
            result.await()
            gateway.lastCallback!!.onFailure(cancelled = true, reason = "user rejected")
            runCurrent()

            failures shouldBe emptyList()
        }

        @Test
        fun `a failure after the consent screen is reported as link failure`() = runTest {
            val access = createAccess()
            val failures = mutableListOf<LinkFailure>()
            backgroundScope.launch { access.linkFailures.collect { failures.add(it) } }

            val result = async { access.link(ADDRESS) }
            runCurrent()
            gateway.lastCallback!!.onPending(mockk())
            val consent = result.await().shouldBeInstanceOf<LinkRequest.Consent>()
            gateway.lastCallback!!.onFailure(cancelled = false, reason = "discovery timed out")
            runCurrent()

            failures shouldBe listOf(LinkFailure(consent.requestId, "discovery timed out"))
            val again = async { access.link(ADDRESS) }
            runCurrent()
            gateway.associateCalls shouldBe 2
            again.cancel()
        }
    }

    private class FakeGateway : CompanionDeviceGateway {
        override var isSupported = true
        override var linkGrantsAudioControl = false
        val stored = mutableListOf<CompanionAssociation>()
        val calls = mutableListOf<String>()
        var failRead = false
        var failObserve = false
        var failDisassociate = false
        var lastCallback: CompanionDeviceGateway.Callback? = null

        override fun associations(): List<CompanionAssociation> {
            if (failRead) throw IllegalStateException("binder died")
            return stored.toList()
        }

        override fun startObserving(association: CompanionAssociation) {
            if (failObserve) {
                calls += "observe ${association.id} failed"
                throw IllegalStateException("observe failed")
            }
            calls += "observe ${association.id}"
        }

        override fun stopObserving(association: CompanionAssociation) {
            calls += "unobserve ${association.id}"
        }

        override fun disassociate(association: CompanionAssociation) {
            if (failDisassociate) {
                calls += "disassociate ${association.id} failed"
                throw IllegalStateException("disassociate failed")
            }
            calls += "disassociate ${association.id}"
            stored.remove(association)
        }

        var associateCalls = 0

        override fun associate(address: String, callback: CompanionDeviceGateway.Callback) {
            associateCalls++
            lastCallback = callback
        }
    }

    companion object {
        private const val ADDRESS = "CC:22:FE:25:69:63"
        private const val OTHER_ADDRESS = "AA:BB:CC:DD:EE:FF"
    }
}
