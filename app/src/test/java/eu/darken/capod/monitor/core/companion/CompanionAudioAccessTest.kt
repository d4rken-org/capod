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
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class CompanionAudioAccessTest : BaseTest() {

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
        fun `mute toggle on any stem slot needs the association`() {
            profile(stemActions = StemActionsConfig(rightLong = StemAction.MuteToggle))
                .needsAudioControlAssociation() shouldBe true
            profile(stemActions = StemActionsConfig(leftDouble = StemAction.MuteToggle))
                .needsAudioControlAssociation() shouldBe true
        }

        @Test
        fun `lower volume on speech needs the association`() {
            needing().needsAudioControlAssociation() shouldBe true
        }

        @Test
        fun `volume up and down and pause on speech do not need it`() {
            profile(
                stemActions = StemActionsConfig(leftSingle = StemAction.VolumeUp, rightSingle = StemAction.VolumeDown),
                conversationAction = ConversationAction.PAUSE,
            ).needsAudioControlAssociation() shouldBe false
        }

        @Test
        fun `a profile without address never needs it`() {
            needing().copy(address = null).needsAudioControlAssociation() shouldBe false
            needing().copy(address = " ").needsAudioControlAssociation() shouldBe false
        }

        @Test
        fun `an associated profile is not reported as missing, matched case-insensitively`() {
            val associated = needing()
            val other = needing(address = OTHER_ADDRESS)

            profilesMissingAssociation(
                profiles = listOf(associated, other),
                associations = listOf(CompanionAssociation(id = 1, address = ADDRESS.lowercase())),
            ) shouldContainExactly listOf(other)

            profilesMissingAssociation(listOf(associated), emptyList()) shouldContainExactly listOf(associated)
        }
    }

    @Nested
    inner class Plan {

        @Test
        fun `observes associations whose profile needs audio control and removes stale ones`() {
            planCompanionSync(
                profiles = listOf(needing()),
                associations = listOf(
                    CompanionAssociation(id = 1, address = ADDRESS.lowercase()),
                    CompanionAssociation(id = 2, address = OTHER_ADDRESS),
                    CompanionAssociation(id = 3, address = null),
                ),
            ) shouldBe CompanionSyncPlan(observe = setOf(1), unobserve = emptySet(), remove = setOf(2, 3))
        }

        @Test
        fun `keeps but stops observing an association whose profile needs no audio control`() {
            planCompanionSync(
                profiles = listOf(profile()),
                associations = listOf(CompanionAssociation(id = 1, address = ADDRESS)),
            ) shouldBe CompanionSyncPlan(observe = emptySet(), unobserve = setOf(1), remove = emptySet())
        }

        @Test
        fun `a pending volume restore keeps its association observed`() {
            planCompanionSync(
                profiles = listOf(profile(address = OTHER_ADDRESS)),
                associations = listOf(
                    CompanionAssociation(id = 1, address = ADDRESS),
                    CompanionAssociation(id = 2, address = OTHER_ADDRESS),
                ),
                keepObserving = ADDRESS.lowercase(),
            ) shouldBe CompanionSyncPlan(observe = setOf(1), unobserve = setOf(2), remove = emptySet())
        }

        @Test
        fun `an empty profile list removes only when authoritative`() {
            planCompanionSync(
                profiles = emptyList(),
                associations = listOf(CompanionAssociation(id = 1, address = ADDRESS)),
                emptyProfilesAreAuthoritative = true,
            ) shouldBe CompanionSyncPlan(observe = emptySet(), unobserve = emptySet(), remove = setOf(1))
        }

        @Test
        fun `an empty profile list removes nothing`() {
            planCompanionSync(
                profiles = emptyList(),
                associations = listOf(CompanionAssociation(id = 1, address = ADDRESS)),
            ) shouldBe CompanionSyncPlan(observe = emptySet(), unobserve = emptySet(), remove = emptySet())
        }
    }

    @Nested
    inner class Sync {

        private val gateway = FakeGateway()
        private val profiles = MutableStateFlow<List<DeviceProfile>>(emptyList())
        private val profilesStored = MutableStateFlow(true)
        private val pendingRestore = MutableStateFlow<String?>(null)

        private fun TestScope.createAccess(scope: CoroutineScope = backgroundScope) = CompanionAudioAccess(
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
        )

        @Test
        fun `does nothing when unsupported`() = runTest {
            gateway.isSupported = false
            gateway.stored += CompanionAssociation(id = 1, address = OTHER_ADDRESS)
            profiles.value = listOf(needing())

            val access = createAccess()
            access.start()
            runCurrent()

            gateway.calls shouldBe emptyList()
            access.profilesMissingAssociation.first() shouldBe emptyList()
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
        fun `stops observing only after a pending volume restore finished`() = runTest {
            gateway.stored += CompanionAssociation(id = 1, address = ADDRESS)
            profiles.value = listOf(needing())
            createAccess().start()
            runCurrent()

            pendingRestore.value = ADDRESS.lowercase()
            profiles.value = listOf(profile())
            runCurrent()
            gateway.calls shouldBe listOf("observe 1")

            pendingRestore.value = null
            runCurrent()
            gateway.calls shouldBe listOf("observe 1", "unobserve 1")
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
            access.profilesMissingAssociation.first() shouldBe listOf(moved)
        }

        @Test
        fun `no link card, but an emission, before associations were read`() = runTest {
            gateway.failRead = true
            profiles.value = listOf(needing())

            val access = createAccess()
            access.start()
            val missing = mutableListOf<List<AppleDeviceProfile>>()
            backgroundScope.launch { access.profilesMissingAssociation.collect { missing.add(it) } }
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

        override fun startObserving(associationId: Int) {
            if (failObserve) {
                calls += "observe $associationId failed"
                throw IllegalStateException("observe failed")
            }
            calls += "observe $associationId"
        }

        override fun stopObserving(associationId: Int) {
            calls += "unobserve $associationId"
        }

        override fun disassociate(associationId: Int) {
            if (failDisassociate) {
                calls += "disassociate $associationId failed"
                throw IllegalStateException("disassociate failed")
            }
            calls += "disassociate $associationId"
            stored.removeAll { it.id == associationId }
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
