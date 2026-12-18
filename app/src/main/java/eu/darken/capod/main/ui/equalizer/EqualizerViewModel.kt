package eu.darken.capod.main.ui.equalizer

import dagger.hilt.android.lifecycle.HiltViewModel
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.SingleEventFlow
import eu.darken.capod.common.navigation.Nav
import eu.darken.capod.common.uix.ViewModel4
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.isProForUi
import eu.darken.capod.main.ui.devicesettings.cards.CUSTOM_EQ_NEUTRAL
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.profiles.core.ProfileId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

@HiltViewModel
class EqualizerViewModel @Inject constructor(
    dispatcherProvider: DispatcherProvider,
    private val deviceMonitor: DeviceMonitor,
    private val aapManager: AapConnectionManager,
    private val upgradeRepo: UpgradeRepo,
) : ViewModel4(dispatcherProvider) {

    private val targetProfileId = MutableStateFlow<ProfileId?>(null)
    private var initialized = false

    fun initialize(profileId: ProfileId) {
        if (initialized && targetProfileId.value == profileId) return
        initialized = true
        targetProfileId.value = profileId
    }

    sealed interface Event {
        data class SendFailed(val command: AapCommand, val message: String?) : Event
    }

    val events = SingleEventFlow<Event>()

    /**
     * The equalizer the user is editing. Every `SetCustomEq` is built from this, never from the
     * device snapshot at callback time: a single write carries all four fields, so a command
     * assembled from a stale snapshot would revert the bands that were moved just before it.
     */
    private val draft = MutableStateFlow<AapSetting.CustomEq?>(null)

    private sealed interface DraftAction {
        data class Edit(val transform: (AapSetting.CustomEq) -> AapSetting.CustomEq) : DraftAction
        data class Observed(val eq: AapSetting.CustomEq?, val sessionId: Long?) : DraftAction
    }

    /**
     * Everything that touches [draft] goes through here, so edits and inbound equalizers apply in
     * the order they arrived and a send always finishes before the next transform is applied. Two
     * quick slider moves would otherwise race inside their device lookup and let the older of the
     * two tuples reach the pods last, reverting the newer bands.
     */
    private val draftActions = Channel<DraftAction>(Channel.UNLIMITED)

    /** False until an authorized edit was applied. Owned by the [draftActions] consumer. */
    private var draftEdited = false

    /** The AAP session [draft] came from. Owned by the [draftActions] consumer. */
    private var draftSessionId: Long? = null

    /**
     * The session and equalizer of the last write that didn't reach the pods, so repeating that
     * exact edit is a retry rather than a no-op. Owned by the [draftActions] consumer.
     */
    private var undelivered: Pair<Long?, AapSetting.CustomEq>? = null

    init {
        launch {
            for (action in draftActions) {
                try {
                    when (action) {
                        is DraftAction.Edit -> applyEdit(action.transform)
                        is DraftAction.Observed -> reconcile(action.eq, action.sessionId)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log(TAG, WARN) { "Failed to process $action: ${e.asLog()}" }
                    errorEvents.emit(e)
                }
            }
        }
    }

    val state = targetProfileId.flatMapLatest { profileId ->
        if (profileId == null) return@flatMapLatest flowOf(State())
        val devices = deviceForProfile(profileId).onEach { device ->
            draftActions.trySend(DraftAction.Observed(device?.customEq, device?.aapSessionId))
        }
        combine(
            devices,
            draft,
            upgradeRepo.upgradeInfo,
        ) { device, currentDraft, upgrade ->
            State(
                device = device,
                // Settled, error-free and no entitlement. During the cold-start seed a paying user
                // reads as non-Pro, which must not lock them out of their own equalizer.
                isUpgradeLocked = upgrade.error == null && upgrade.isSettled && !upgrade.isPro,
                isAapReady = device?.isAapReady == true,
                hasPendingWrite = device?.hasPendingSettings == true,
                deviceState = device?.customEq,
                draft = currentDraft,
            )
        }
    }.asLiveState()

    /**
     * An inbound equalizer is adopted as long as the user hasn't edited anything, including an
     * inbound null that clears the draft. Once edited, a differing inbound value belongs to
     * [State.deviceState] alone: adopting it would drop the in-progress edit on the floor.
     * An edit ends with its session: a different session, or none, is adopted regardless.
     */
    private fun reconcile(observed: AapSetting.CustomEq?, sessionId: Long?) {
        if (observed == null || sessionId != draftSessionId) {
            draftEdited = false
            undelivered = null
        }
        if (draftEdited) return
        draft.value = observed
        draftSessionId = sessionId
    }

    private fun deviceForProfile(profileId: ProfileId): Flow<PodDevice?> =
        deviceMonitor.devices.flatMapLatest { devices ->
            val live = devices.firstOrNull { it.profileId == profileId }
            flow<PodDevice?> { emit(live ?: deviceMonitor.getDeviceForProfile(profileId)) }
        }

    data class State(
        val device: PodDevice? = null,
        val isUpgradeLocked: Boolean = false,
        val isAapReady: Boolean = false,
        /** A write is queued behind the ear-detection gate and hasn't reached the device yet. */
        val hasPendingWrite: Boolean = false,
        /**
         * The current AAP state for this setting. Includes values this app wrote optimistically and
         * that the device may never have applied. Null while no value is known.
         */
        val deviceState: AapSetting.CustomEq? = null,
        /** What the user is editing. Null while there is nothing to show. */
        val draft: AapSetting.CustomEq? = null,
    )

    /**
     * Queues [transform] for the draft. Dropped while no equalizer is reported, otherwise
     * Pro-gated when it runs, except for turning the equalizer off.
     */
    private fun edit(transform: (AapSetting.CustomEq) -> AapSetting.CustomEq) {
        draftActions.trySend(DraftAction.Edit(transform))
    }

    private suspend fun applyEdit(transform: (AapSetting.CustomEq) -> AapSetting.CustomEq) {
        // Drop edits until this session has an EQ to edit.
        val current = draft.value ?: run {
            log(TAG, WARN) { "applyEdit(): no equalizer reported, ignoring edit" }
            return
        }
        val next = transform(current)
        // Turning the equalizer off is always allowed; everything else needs Pro.
        val onlyTurnsOff = current.enabled && next == current.copy(enabled = false)
        val isPro = upgradeRepo.isProForUi()
        if (!onlyTurnsOff && !isPro) {
            navTo(Nav.Main.Upgrade())
            return
        }
        if (next == current && undelivered != (draftSessionId to current)) {
            log(TAG) { "applyEdit(): $next is already applied" }
            return
        }
        draftEdited = true
        draft.value = next
        sendEq(next, draftSessionId)
        // A free user retries by turning it off again, which needs the switch back on.
        if (!isPro && undelivered == (draftSessionId to next)) draft.value = current
    }

    /** Disabling keeps the bands, so switching back restores the user's curve. */
    fun setEnabled(enabled: Boolean) {
        log(TAG, INFO) { "setEnabled($enabled)" }
        edit { it.copy(enabled = enabled) }
    }

    fun setLow(value: Int) = edit { it.copy(low = value.coerceIn(BAND_RANGE)) }

    fun setMid(value: Int) = edit { it.copy(mid = value.coerceIn(BAND_RANGE)) }

    fun setHigh(value: Int) = edit { it.copy(high = value.coerceIn(BAND_RANGE)) }

    fun upgrade() = launch {
        if (!upgradeRepo.isProForUi()) navTo(Nav.Main.Upgrade())
    }

    /** Writes the preset's bands and switches the equalizer on. */
    fun applyPreset(preset: EqPreset) {
        log(TAG, INFO) { "applyPreset($preset)" }
        edit { preset.toCustomEq() }
    }

    /** Flattens the bands while preserving whether the equalizer is on. */
    fun resetToNeutral() {
        log(TAG, INFO) { "resetToNeutral()" }
        edit { it.copy(low = CUSTOM_EQ_NEUTRAL, mid = CUSTOM_EQ_NEUTRAL, high = CUSTOM_EQ_NEUTRAL) }
    }

    private suspend fun sendEq(eq: AapSetting.CustomEq, sessionId: Long?) {
        val command = AapCommand.SetCustomEq(
            enabled = eq.enabled,
            low = eq.low,
            mid = eq.mid,
            high = eq.high,
        )
        try {
            val address = targetProfileId.value?.let { deviceMonitor.getDeviceForProfile(it)?.address }
            if (address == null) {
                log(TAG, WARN) { "No device to send $command to" }
                undelivered = sessionId to eq
                return
            }
            aapManager.sendCommand(address, command, expectedSessionId = sessionId)
            undelivered = null
            log(TAG, INFO) { "Dispatched $command to $address" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log(TAG, WARN) { "Failed to send $command: ${e.message}" }
            undelivered = sessionId to eq
            events.emit(Event.SendFailed(command, e.message))
        }
    }

    companion object {
        private val BAND_RANGE = 0..100
        private val TAG = logTag("Equalizer", "VM")
    }
}
