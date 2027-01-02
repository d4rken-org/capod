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
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ProfilesSnapshot
import eu.darken.capod.profiles.core.inEffect
import eu.darken.capod.reaction.core.conversation.ConversationAction
import eu.darken.capod.reaction.core.conversation.ConversationReaction
import eu.darken.capod.reaction.core.stem.StemAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Links addressed Apple profiles' devices through CompanionDeviceManager and keeps presence observation in
 * sync with the profiles (CAPOD-29, CAPOD-30). Bound service: [CapodCompanionService].
 */
@Singleton
class CompanionLinkManager @Inject constructor(
    @AppScope private val appScope: CoroutineScope,
    private val dispatcherProvider: DispatcherProvider,
    private val profilesRepo: DeviceProfilesRepo,
    private val gateway: CompanionDeviceGateway,
    private val conversationReaction: ConversationReaction,
    private val notifications: CompanionLinkNotifications,
    private val upgradeRepo: UpgradeRepo,
) {

    val isSupported: Boolean get() = gateway.isSupported

    val linkGrantsAudioControl: Boolean get() = gateway.linkGrantsAudioControl

    /** Null until the first successful read. */
    private val associationsState = MutableStateFlow<List<CompanionAssociation>?>(null)

    private val readFailed = MutableStateFlow(false)

    /** Serializes [sync] and [unlink], which both touch the associations and [observing]. */
    private val syncLock = Mutex()

    private val refreshRequests = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val _linkFailures = MutableSharedFlow<LinkFailure>(extraBufferCapacity = 4)

    /** Association failures reported after the consent screen was handed out. */
    val linkFailures: Flow<LinkFailure> = _linkFailures

    /** Presence observation as requested by this process; absent means unknown. */
    private val observing = mutableMapOf<CompanionAssociation, Boolean>()

    /** Addressed Apple profiles without an association yet. */
    val missingLinks: Flow<List<CompanionLinkPrompt>> =
        if (!isSupported) {
            flowOf(emptyList())
        } else {
            combine(
                profilesRepo.profiles,
                associationsState,
                upgradeRepo.proFeaturesEnabled,
            ) { profiles, associations, proFeatures ->
                if (associations == null) {
                    emptyList()
                } else {
                    findMissingLinks(
                        profiles,
                        associations,
                        linkGrantsAudioControl = gateway.linkGrantsAudioControl,
                        proFeatures = proFeatures,
                    )
                }
            }.distinctUntilChanged()
        }

    /** Uppercased; null until the first read attempt, empty where CDM is not supported or unreadable. */
    val linkedAddresses: Flow<Set<String>?> =
        if (!isSupported) {
            flowOf(emptySet())
        } else {
            combine(associationsState, readFailed) { associations, failed ->
                associations?.mapNotNull { it.address?.uppercase() }?.toSet() ?: if (failed) emptySet() else null
            }.distinctUntilChanged()
        }

    /** The platform has no public association change listener, so callers request a re-read. */
    fun refresh() {
        refreshRequests.tryEmit(Unit)
    }

    fun start() {
        if (!isSupported) {
            log(TAG) { "start(): CDM not supported on this device" }
            return
        }
        log(TAG) { "start()" }
        combine(
            profilesRepo.profilesSnapshot,
            conversationReaction.pendingVolumeRestore,
            refreshRequests.onStart { emit(Unit) },
        ) { snapshot, pendingRestore, _ -> snapshot to pendingRestore }
            .onEach { (snapshot, pendingRestore) -> syncLock.withLock { sync(snapshot, pendingRestore) } }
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
        readFailed.value = read == null
        if (read != null) {
            associationsState.value = read
            if (gateway.linkGrantsAudioControl) cancelRemindersOfLinked(profiles, read)
        }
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

    private fun cancelRemindersOfLinked(profiles: List<DeviceProfile>, associations: List<CompanionAssociation>) {
        profiles
            .filter { profile -> profile.canLink() && associations.any { it.address.equals(profile.address, ignoreCase = true) } }
            .forEach { notifications.cancel(it.id) }
    }

    /** Returns whether an association was removed. */
    private fun apply(plan: CompanionSyncPlan): Boolean {
        var removed = false
        plan.remove.forEach { association ->
            log(TAG, INFO) { "Removing association ${association.id}, no profile uses its address anymore" }
            try {
                gateway.stopObserving(association)
                observing[association] = false
            } catch (e: Exception) {
                log(TAG, WARN) { "stopObserving(${association.id}) failed: ${e.asLog()}" }
            }
            try {
                gateway.disassociate(association)
                observing.remove(association)
                removed = true
            } catch (e: Exception) {
                log(TAG, ERROR) { "disassociate(${association.id}) failed: ${e.asLog()}" }
            }
        }
        plan.observe.filter { observing[it] != true }.forEach { association ->
            try {
                gateway.startObserving(association)
                observing[association] = true
                log(TAG, INFO) { "Observing presence of association ${association.id}" }
            } catch (e: Exception) {
                log(TAG, ERROR) { "startObserving(${association.id}) failed: ${e.asLog()}" }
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
            log(TAG) { "link(request=$requestId): a request is already pending" }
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
                        log(TAG, WARN) { "link(request=$requestId): no answer within $LINK_COMPLETION_TIMEOUT, releasing" }
                    }
                }
                LinkRequest.Consent(requestId, sender)
            } else {
                log(TAG, WARN) { "link(request=$requestId): no consent screen within $LINK_TIMEOUT" }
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

    /**
     * Removes every link of the device at [address]. Returns false when the links couldn't be read or removed,
     * or while a volume restore still needs the link (see planCompanionSync's keepObserving).
     */
    suspend fun unlink(address: String): Boolean = withContext(dispatcherProvider.IO) {
        if (conversationReaction.pendingVolumeRestore.value.equals(address, ignoreCase = true)) {
            log(TAG, WARN) { "unlink(): a volume restore still needs this link" }
            return@withContext false
        }
        val removed = syncLock.withLock {
            val associations = try {
                gateway.associations()
            } catch (e: Exception) {
                log(TAG, ERROR) { "unlink(): reading associations failed: ${e.asLog()}" }
                return@withLock false
            }
            val remaining = associations.toMutableList()
            var allRemoved = true
            associations.filter { it.address.equals(address, ignoreCase = true) }.forEach { association ->
                log(TAG, INFO) { "unlink(): removing association ${association.id}" }
                try {
                    gateway.stopObserving(association)
                    observing[association] = false
                } catch (e: Exception) {
                    log(TAG, WARN) { "unlink(): stopObserving(${association.id}) failed: ${e.asLog()}" }
                }
                try {
                    gateway.disassociate(association)
                    observing.remove(association)
                    remaining.remove(association)
                } catch (e: Exception) {
                    log(TAG, ERROR) { "unlink(): disassociate(${association.id}) failed: ${e.asLog()}" }
                    allRemoved = false
                }
            }
            associationsState.value = remaining
            readFailed.value = false
            allRemoved
        }
        // A kept association whose observation was stopped above is observed again by the next sync.
        refresh()
        removed
    }

    private suspend fun requestAssociation(address: String, requestId: Long): IntentSender {
        check(isSupported) { "CompanionDeviceManager not supported" }
        log(TAG) { "requestAssociation(request=$requestId)" }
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
        private val TAG = logTag("Monitor", "Companion", "Link")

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
    val observe: Set<CompanionAssociation>,
    val remove: Set<CompanionAssociation>,
)

/**
 * A profile whose device is not linked yet. [requiredForVolume]: on this Android version the profile's
 * mute or "Lower volume" only work while linked.
 */
data class CompanionLinkPrompt(
    val profile: AppleDeviceProfile,
    val requiredForVolume: Boolean,
)

/** Whether a profile that just got the paired device at [address] should link it: CDM is supported and [address] isn't known to be linked. */
suspend fun CompanionLinkManager.needsLink(address: String): Boolean {
    if (!isSupported) return false
    return linkedAddresses.first()?.contains(address.uppercase()) != true
}

internal fun DeviceProfile.canLink(): Boolean = this is AppleDeviceProfile && !address.isNullOrBlank()

/** Whether mute or "Lower volume" is in effect; without Pro neither runs, whatever the profile stores. */
internal fun AppleDeviceProfile.usesAudioControl(proFeatures: Boolean): Boolean =
    stemActions.inEffect(proFeatures).uses(StemAction.MuteToggle) ||
        reactionConfig.inEffect(proFeatures).conversationAction == ConversationAction.LOWER_VOLUME

internal fun findMissingLinks(
    profiles: List<DeviceProfile>,
    associations: List<CompanionAssociation>,
    linkGrantsAudioControl: Boolean,
    proFeatures: Boolean,
): List<CompanionLinkPrompt> = profiles
    .filter { it.canLink() }
    .filterIsInstance<AppleDeviceProfile>()
    .filter { profile -> associations.none { it.address.equals(profile.address, ignoreCase = true) } }
    .map { CompanionLinkPrompt(it, requiredForVolume = linkGrantsAudioControl && it.usesAudioControl(proFeatures)) }

/**
 * Associations matching a profile are kept and observed, the others removed. An empty profile list
 * removes associations only when [emptyProfilesAreAuthoritative], i.e. the empty list was actually
 * stored (the user deleted the last profile), not read back from an unreadable store. The association
 * of [keepObserving] stays observed regardless, until its pending volume restore is done.
 */
internal fun planCompanionSync(
    profiles: List<DeviceProfile>,
    associations: List<CompanionAssociation>,
    emptyProfilesAreAuthoritative: Boolean = false,
    keepObserving: String? = null,
): CompanionSyncPlan {
    val observe = mutableSetOf<CompanionAssociation>()
    val remove = mutableSetOf<CompanionAssociation>()
    associations.forEach { association ->
        val matched = profiles.any { it.canLink() && it.address.equals(association.address, ignoreCase = true) }
        when {
            keepObserving != null && keepObserving.equals(association.address, ignoreCase = true) ->
                observe.add(association)

            matched -> observe.add(association)
            profiles.isNotEmpty() || emptyProfilesAreAuthoritative -> remove.add(association)
        }
    }
    return CompanionSyncPlan(observe = observe, remove = remove)
}
