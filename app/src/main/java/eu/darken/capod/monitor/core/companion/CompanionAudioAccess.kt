package eu.darken.capod.monitor.core.companion

import android.content.IntentSender
import eu.darken.capod.common.coroutine.AppScope
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.debug.logging.Logging.Priority.ERROR
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.setupCommonEventHandlers
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ProfilesSnapshot
import eu.darken.capod.reaction.core.conversation.ConversationAction
import eu.darken.capod.reaction.core.conversation.ConversationReaction
import eu.darken.capod.reaction.core.stem.StemAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * At targetSdk 37, Android 17's audio hardening (AOSP android17-release HardeningEnforcer) ignores mute
 * and volume writes from a foreground service without while-in-use, which a service started from the
 * background doesn't get. While an associated device is present the system binds
 * [CapodCompanionService], and that binding gives the process audio control (CAPOD-29).
 */
@Singleton
class CompanionAudioAccess @Inject constructor(
    @AppScope private val appScope: CoroutineScope,
    private val dispatcherProvider: DispatcherProvider,
    private val profilesRepo: DeviceProfilesRepo,
    private val gateway: CompanionDeviceGateway,
    private val conversationReaction: ConversationReaction,
) {

    val isSupported: Boolean get() = gateway.isSupported

    /** Null until the first successful read. */
    private val associationsState = MutableStateFlow<List<CompanionAssociation>?>(null)

    private val refreshRequests = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val _linkFailures = MutableSharedFlow<LinkFailure>(extraBufferCapacity = 4)

    /** Association failures reported after the consent screen was handed out. */
    val linkFailures: Flow<LinkFailure> = _linkFailures

    /** Presence observation as requested by this process; absent means unknown. */
    private val observing = mutableMapOf<Int, Boolean>()

    /** Addressed Apple profiles that use a mute or volume write but have no association yet. */
    val profilesMissingAssociation: Flow<List<AppleDeviceProfile>> =
        if (!isSupported) {
            flowOf(emptyList())
        } else {
            combine(profilesRepo.profiles, associationsState) { profiles, associations ->
                if (associations == null) emptyList() else profilesMissingAssociation(profiles, associations)
            }.distinctUntilChanged()
        }

    /** The platform (API 37) has no public association change listener, so callers request a re-read. */
    fun refresh() {
        refreshRequests.tryEmit(Unit)
    }

    fun start() {
        if (!isSupported) {
            log(TAG) { "start(): CDM not supported or not needed on this API level" }
            return
        }
        log(TAG) { "start()" }
        combine(
            profilesRepo.profilesSnapshot,
            conversationReaction.pendingVolumeRestore,
            refreshRequests.onStart { emit(Unit) },
        ) { snapshot, pendingRestore, _ -> snapshot to pendingRestore }
            .onEach { (snapshot, pendingRestore) -> sync(snapshot, pendingRestore) }
            .flowOn(dispatcherProvider.IO)
            .setupCommonEventHandlers(TAG) { "companionSync" }
            .launchIn(appScope)
    }

    private fun sync(snapshot: ProfilesSnapshot, pendingRestore: String?) {
        val profiles = snapshot.profiles
        val read = try {
            gateway.associations()
        } catch (e: Exception) {
            log(TAG, ERROR) { "Reading associations failed: ${e.asLog()}" }
            null
        }
        if (read != null) associationsState.value = read
        val associations = read ?: associationsState.value ?: return

        val plan = planCompanionSync(
            profiles = profiles,
            associations = associations,
            emptyProfilesAreAuthoritative = snapshot.isStored,
            keepObserving = pendingRestore,
        )
        // Without a fresh read nothing can be judged stale.
        val removed = apply(if (read != null) plan else plan.copy(remove = emptySet()))
        if (removed) refresh()
    }

    /** Returns whether an association was removed. */
    private fun apply(plan: CompanionSyncPlan): Boolean {
        var removed = false
        plan.remove.forEach { id ->
            log(TAG, INFO) { "Removing association $id, no profile uses its address anymore" }
            try {
                gateway.stopObserving(id)
                observing[id] = false
            } catch (e: Exception) {
                log(TAG, WARN) { "stopObserving($id) failed: ${e.asLog()}" }
            }
            try {
                gateway.disassociate(id)
                observing.remove(id)
                removed = true
            } catch (e: Exception) {
                log(TAG, ERROR) { "disassociate($id) failed: ${e.asLog()}" }
            }
        }
        plan.observe.filter { observing[it] != true }.forEach { id ->
            try {
                gateway.startObserving(id)
                observing[id] = true
                log(TAG, INFO) { "Observing presence of association $id" }
            } catch (e: Exception) {
                log(TAG, ERROR) { "startObserving($id) failed: ${e.asLog()}" }
            }
        }
        plan.unobserve.filter { observing[it] != false }.forEach { id ->
            try {
                gateway.stopObserving(id)
                observing[id] = false
                log(TAG, INFO) { "Stopped observing association $id, its profile needs no audio control" }
            } catch (e: Exception) {
                log(TAG, WARN) { "stopObserving($id) failed: ${e.asLog()}" }
            }
        }
        return removed
    }

    private val requestIds = AtomicLong()

    /** The request holding the consent flow, from asking CDM until the user answered; 0 when none. */
    private val activeLink = AtomicLong(0)

    /**
     * Asks the system for an association with the device at [address]. One request at a time across all
     * screens, until [finishLink] or a terminal CDM callback; later failures arrive through [linkFailures].
     */
    suspend fun link(address: String): LinkRequest {
        val requestId = requestIds.incrementAndGet()
        if (!activeLink.compareAndSet(0, requestId)) {
            log(TAG) { "link($address): a request is already pending" }
            return LinkRequest.Busy
        }
        var handedOut = false
        return try {
            val sender = withTimeoutOrNull(LINK_TIMEOUT) { requestAssociation(address, requestId) }
            if (sender != null) {
                handedOut = true
                appScope.launch {
                    delay(LINK_COMPLETION_TIMEOUT)
                    if (activeLink.compareAndSet(requestId, 0)) {
                        log(TAG, WARN) { "link($address): no answer within $LINK_COMPLETION_TIMEOUT, releasing" }
                    }
                }
                LinkRequest.Consent(requestId, sender)
            } else {
                log(TAG, WARN) { "link($address): no consent screen within $LINK_TIMEOUT" }
                LinkRequest.Failed
            }
        } catch (e: CompanionAssociationException) {
            if (e.cancelled) LinkRequest.Cancelled else LinkRequest.Failed
        } finally {
            if (!handedOut) activeLink.compareAndSet(requestId, 0)
        }
    }

    /** False once [requestId] finished or its reservation expired; its consent screen must not be shown then. */
    fun isLinkActive(requestId: Long): Boolean = activeLink.get() == requestId

    /** The consent screen of [requestId] returned. */
    fun finishLink(requestId: Long) {
        activeLink.compareAndSet(requestId, 0)
        refresh()
    }

    private suspend fun requestAssociation(address: String, requestId: Long): IntentSender {
        check(isSupported) { "CompanionDeviceManager not supported" }
        log(TAG) { "requestAssociation($address, request=$requestId)" }
        return suspendCancellableCoroutine { cont ->
            var delivered = false
            gateway.associate(address, object : CompanionDeviceGateway.Callback {
                override fun onPending(intentSender: IntentSender) {
                    if (!cont.isActive) return
                    delivered = true
                    cont.resume(intentSender)
                }

                override fun onCreated(associationId: Int) {
                    log(TAG, INFO) { "Association created: id=$associationId" }
                    finishLink(requestId)
                }

                override fun onFailure(cancelled: Boolean, reason: String?) {
                    log(TAG, WARN) { "Association request failed (cancelled=$cancelled): $reason" }
                    when {
                        cont.isActive -> cont.resumeWithException(CompanionAssociationException(reason, cancelled))
                        // Late callbacks of a request that timed out or was abandoned have no audience.
                        delivered -> {
                            finishLink(requestId)
                            if (!cancelled) _linkFailures.tryEmit(LinkFailure(requestId, reason))
                        }
                    }
                }
            })
        }
    }

    companion object {
        private val TAG = logTag("Monitor", "Companion", "AudioAccess")

        /** The consent screen waits for CDM to find the device, which can take a while. */
        private val LINK_TIMEOUT = 60.seconds

        /** Releases a request whose consent screen never reported back, e.g. after the host went away. */
        private val LINK_COMPLETION_TIMEOUT = 5.minutes
    }
}

data class LinkFailure(
    val requestId: Long,
    val reason: String?,
)

sealed interface LinkRequest {
    data class Consent(val requestId: Long, val intentSender: IntentSender) : LinkRequest
    data object Busy : LinkRequest
    data object Cancelled : LinkRequest
    data object Failed : LinkRequest
}

class CompanionAssociationException(
    reason: String?,
    val cancelled: Boolean = false,
) : Exception("Companion association failed: $reason")

data class CompanionSyncPlan(
    val observe: Set<Int>,
    val unobserve: Set<Int>,
    val remove: Set<Int>,
)

internal fun DeviceProfile.needsAudioControlAssociation(): Boolean {
    if (this !is AppleDeviceProfile || address.isNullOrBlank()) return false
    return stemActions.uses(StemAction.MuteToggle) || conversationAction == ConversationAction.LOWER_VOLUME
}

internal fun profilesMissingAssociation(
    profiles: List<DeviceProfile>,
    associations: List<CompanionAssociation>,
): List<AppleDeviceProfile> = profiles
    .filterIsInstance<AppleDeviceProfile>()
    .filter { it.needsAudioControlAssociation() }
    .filter { profile -> associations.none { it.address.equals(profile.address, ignoreCase = true) } }

/**
 * Associations matching a profile are kept, observed only while that profile needs audio control.
 * An empty profile list removes associations only when [emptyProfilesAreAuthoritative], i.e. the empty
 * list was actually stored (the user deleted the last profile), not read back from an unreadable store.
 * The association of [keepObserving] stays observed regardless, until its pending volume restore is done.
 */
internal fun planCompanionSync(
    profiles: List<DeviceProfile>,
    associations: List<CompanionAssociation>,
    emptyProfilesAreAuthoritative: Boolean = false,
    keepObserving: String? = null,
): CompanionSyncPlan {
    val observe = mutableSetOf<Int>()
    val unobserve = mutableSetOf<Int>()
    val remove = mutableSetOf<Int>()
    associations.forEach { association ->
        val matching = profiles.filter { it.address?.equals(association.address, ignoreCase = true) == true }
        when {
            keepObserving != null && keepObserving.equals(association.address, ignoreCase = true) ->
                observe.add(association.id)

            matching.any { it.needsAudioControlAssociation() } -> observe.add(association.id)
            matching.isNotEmpty() -> unobserve.add(association.id)
            profiles.isNotEmpty() || emptyProfilesAreAuthoritative -> remove.add(association.id)
        }
    }
    return CompanionSyncPlan(observe = observe, unobserve = unobserve, remove = remove)
}
