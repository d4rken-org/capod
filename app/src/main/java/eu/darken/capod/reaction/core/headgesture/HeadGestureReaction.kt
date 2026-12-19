package eu.darken.capod.reaction.core.headgesture

import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.setupCommonEventHandlers
import eu.darken.capod.common.telephony.CallControl
import eu.darken.capod.common.telephony.CallStateMonitor
import eu.darken.capod.common.telephony.CallStateMonitor.CallState
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import eu.darken.capod.main.core.PermissionTool
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.devicesWithProfiles
import eu.darken.capod.monitor.core.primaryDevice
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Nod answers, shake declines a ringing call. The head-motion stream runs only while a lone call
 * rings; a ring that follows another call (call waiting) never arms.
 */
@Singleton
class HeadGestureReaction @Inject constructor(
    private val callStateMonitor: CallStateMonitor,
    private val callControl: CallControl,
    private val aapManager: AapConnectionManager,
    private val deviceMonitor: DeviceMonitor,
    private val upgradeRepo: UpgradeRepo,
    private val permissionTool: PermissionTool,
    private val timeSource: TimeSource,
) {

    private val sequence = AtomicInteger(0)

    @Volatile private var latestCallState: CallState? = null

    /** The stream an episode owns; motion from any other stream gets stopped. */
    @Volatile private var activeStream: StreamTarget? = null

    /** Last STOP per session, elapsed realtime ms. */
    private val lastStopAt = ConcurrentHashMap<Long, Long>()

    private data class StreamTarget(val address: BluetoothAddress, val sessionId: Long, val serviceId: Int)

    private sealed interface Outcome {
        data class Gesture(val gesture: HeadGestureDetector.Gesture) : Outcome
        data class Abort(val reason: String) : Outcome
    }

    fun monitor(): Flow<Unit> = merge(ringEpisodes(), strayStreamGuard())
        .setupCommonEventHandlers(TAG) { "headGestureReaction" }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun ringEpisodes(): Flow<Unit> = combine(
        deviceMonitor.devicesWithProfiles(),
        // Re-evaluates on every permission recheck, e.g. right after READ_PHONE_STATE was granted.
        permissionTool.missingPermissions,
    ) { devices, _ ->
        callStateMonitor.isSupported && callStateMonitor.hasPermission && callControl.hasPermission &&
                devices.any { it.reactions.headGestures && it.model.features.hasHeadGestures }
    }
        .distinctUntilChanged()
        .flatMapLatest { enabled ->
            log(TAG) { "Call state observation enabled=$enabled" }
            latestCallState = null
            if (!enabled) return@flatMapLatest emptyFlow()
            // The episode lives in here, so losing eligibility cancels it. A fresh `previous` per
            // registration means the first state after (re)registering never arms.
            callStateMonitor.callStates()
                .retry(REGISTRATION_RETRIES) { e ->
                    log(TAG, WARN) { "Call state observation failed, retrying: ${e.asLog()}" }
                    delay(REGISTRATION_RETRY_DELAY_MS)
                    true
                }
                .catch { log(TAG, WARN) { "Call state observation gave up: ${it.asLog()}" } }
                .scan(null as CallState? to null as CallState?) { (_, previous), current -> previous to current }
                .filter { it.second != null }
                .onEach { (_, current) -> latestCallState = current }
                .mapLatest { (previous, current) ->
                    if (previous == CallState.IDLE && current == CallState.RINGING) runEpisode()
                }
        }

    /** Runs until a gesture, an abort, the timeout, or cancellation by the next call state. */
    private suspend fun runEpisode() {
        var target: StreamTarget? = null
        try {
            val armed = arm() ?: return
            // Owned before the write: a START cancelled mid-write may still have reached the pods.
            target = armed
            activeStream = armed
            aapManager.sendCommand(
                armed.address,
                AapCommand.MotionStream(armed.serviceId, nextSequence(), start = true),
                expectedSessionId = armed.sessionId,
            )
            log(TAG, INFO) { "Ringing, motion stream started on ${armed.address} (service=${armed.serviceId})" }

            when (val outcome = awaitOutcome(armed)) {
                null -> log(TAG) { "No gesture within ${EPISODE_TIMEOUT_MS}ms" }
                is Outcome.Abort -> log(TAG) { "Gestures aborted: ${outcome.reason}" }
                is Outcome.Gesture -> act(outcome.gesture)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log(TAG, WARN) { "Head gesture episode failed: ${e.asLog()}" }
        } finally {
            target?.let { withContext(NonCancellable) { stopStream(it) } }
            activeStream = null
        }
    }

    private suspend fun arm(): StreamTarget? {
        fun skip(reason: String): StreamTarget? = null.also { log(TAG) { "Ringing, gestures skipped: $reason" } }

        if (!callControl.hasPermission) return skip("no ANSWER_PHONE_CALLS")
        // The audio mode can switch to ringtone slightly after the RINGING callback.
        val loneRing = withTimeoutOrNull(LONE_RING_WAIT_MS) {
            while (!isLoneRingNow()) delay(LONE_RING_POLL_MS)
            true
        }
        if (loneRing != true) return skip("another call is active (${ringCheck()})")
        // Never waits for billing: a slow Play answer must not cost the user the call.
        if (!upgradeRepo.proFeaturesEnabled.first()) return skip("not pro")

        val device = deviceMonitor.primaryDevice().first() ?: return skip("no primary device")
        if (!device.reactions.headGestures) return skip("toggle off")
        if (!device.model.features.hasHeadGestures) return skip("unsupported model ${device.model}")
        val address = device.address ?: return skip("primary device has no address")
        // One snapshot: the session id and the state it carries belong to the same connection.
        val state = aapManager.allStates.value[address] ?: return skip("no AAP session")
        val sessionId = state.sessionId ?: return skip("AAP session has no id")
        if (state.connectionState != AapPodState.ConnectionState.READY) return skip("AAP session not ready")
        if (state.isEitherPodInEar != true) return skip("not worn")
        val serviceId = state.motionServiceId ?: return skip("no motion service in this session")
        return StreamTarget(address, sessionId, serviceId)
    }

    private suspend fun awaitOutcome(target: StreamTarget): Outcome? = withTimeoutOrNull(EPISODE_TIMEOUT_MS) {
        val detector = HeadGestureDetector()
        var lastSequence: Int? = null
        merge(
            aapManager.motionSamples
                .filter { it.address == target.address && it.sessionId == target.sessionId }
                .mapNotNull { event ->
                    val seq = event.sample.sequence
                    val last = lastSequence
                    if (seq >= 0) {
                        if (last != null && (seq <= last || seq - last > MAX_SEQUENCE_GAP)) detector.reset()
                        lastSequence = seq
                    }
                    detector.process(event.sample.rate2, event.sample.rate3, event.receivedAtMs)
                        ?.let { Outcome.Gesture(it) }
                },
            deviceMonitor.primaryDevice().mapNotNull { abortReason(it, target)?.let(Outcome::Abort) },
        ).first()
    }

    private fun abortReason(device: PodDevice?, target: StreamTarget): String? {
        val aap = device?.aap
        return when {
            device?.address != target.address -> "primary device changed"
            device?.reactions?.headGestures != true -> "toggle off"
            aap?.connectionState != AapPodState.ConnectionState.READY -> "AAP session lost"
            aap?.isEitherPodInEar != true -> "no longer worn"
            aap?.motionServiceId != target.serviceId -> "motion service changed"
            else -> null
        }
    }

    private fun act(gesture: HeadGestureDetector.Gesture) {
        // The episode is cancelled by the next call state, but that state may still be in flight.
        if (latestCallState != CallState.RINGING || !isLoneRingNow()) {
            log(TAG) { "$gesture recognised, but the call is no longer a lone ringing call (${ringCheck()})" }
            return
        }
        if (!callControl.hasPermission) {
            log(TAG, WARN) { "$gesture recognised, but ANSWER_PHONE_CALLS was revoked" }
            return
        }
        when (gesture) {
            HeadGestureDetector.Gesture.NOD -> {
                val requested = callControl.acceptRingingCall()
                log(TAG, INFO) { "NOD recognised, answer requested: $requested" }
            }

            HeadGestureDetector.Gesture.SHAKE -> {
                val rejected = callControl.endRingingCall()
                log(TAG, INFO) { "SHAKE recognised, call declined: $rejected" }
            }
        }
    }

    /** Ringing on some SIM, no call up on any SIM, and the audio mode of a ring without another call. */
    private fun isLoneRingNow(): Boolean =
        callStateMonitor.currentCallState() == CallState.RINGING && callStateMonitor.isLoneRing()

    private fun ringCheck(): String =
        "callback=$latestCallState, sims=${callStateMonitor.currentCallState()}, ringtoneMode=${callStateMonitor.isLoneRing()}"

    private suspend fun stopStream(target: StreamTarget) {
        lastStopAt[target.sessionId] = timeSource.elapsedRealtime()
        val state = aapManager.allStates.value[target.address]
        if (state?.sessionId != target.sessionId) {
            log(TAG) { "Motion stream stop on ${target.address}: session gone" }
            return
        }
        if (state?.motionServiceId != target.serviceId) {
            log(TAG) { "Motion stream stop on ${target.address}: service ${target.serviceId} was reassigned" }
            return
        }
        val stopped = withTimeoutOrNull(STOP_TIMEOUT_MS) {
            try {
                aapManager.sendCommand(
                    target.address,
                    AapCommand.MotionStream(target.serviceId, nextSequence(), start = false),
                    expectedSessionId = target.sessionId,
                )
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(TAG, WARN) { "Motion stream STOP failed: ${e.asLog()}" }
                false
            }
        }
        log(TAG) { "Motion stream stop on ${target.address}: ${stopped ?: "timed out"}" }
    }

    /** Stops a motion stream no episode owns, e.g. after a STOP that never reached the pods. */
    private fun strayStreamGuard(): Flow<Unit> = aapManager.motionSamples
        .filter { sample -> activeStream.let { it == null || it.address != sample.address || it.sessionId != sample.sessionId } }
        .onEach { stray ->
            val sessionId = stray.sessionId ?: return@onEach
            val now = timeSource.elapsedRealtime()
            val last = lastStopAt[sessionId]
            if (last != null && now - last < STRAY_STOP_INTERVAL_MS) return@onEach
            lastStopAt[sessionId] = now
            val serviceId = aapManager.allStates.value[stray.address]
                ?.takeIf { it.sessionId == sessionId }
                ?.motionServiceId ?: return@onEach
            log(TAG, WARN) { "Motion stream without a ring on ${stray.address}, sending STOP" }
            try {
                aapManager.sendCommand(
                    stray.address,
                    AapCommand.MotionStream(serviceId, nextSequence(), start = false),
                    expectedSessionId = sessionId,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(TAG, WARN) { "Stray motion stream STOP failed: ${e.asLog()}" }
            }
        }
        .map { }

    private fun nextSequence(): Int = sequence.updateAndGet { if (it >= MAX_SEQUENCE) 1 else it + 1 }

    companion object {
        private val TAG = logTag("Reaction", "HeadGesture")
        private const val EPISODE_TIMEOUT_MS = 30_000L
        private const val LONE_RING_WAIT_MS = 1_500L
        private const val LONE_RING_POLL_MS = 100L
        private const val STOP_TIMEOUT_MS = 2_000L
        private const val STRAY_STOP_INTERVAL_MS = 2_000L
        private const val REGISTRATION_RETRIES = 3L
        private const val REGISTRATION_RETRY_DELAY_MS = 5_000L
        private const val MAX_SEQUENCE_GAP = 3
        private const val MAX_SEQUENCE = 1_000_000
    }
}
