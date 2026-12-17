package eu.darken.capod.pods.core.apple.aap.engine

import eu.darken.capod.common.TimeSource
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting

internal data class VerificationState(
    val command: AapCommand,
    val attempt: Int = 0,
    /** Identifies one send of [command]; a re-send gets a new one. */
    val attemptId: Long = 0L,
    /** Listening mode before the write; a refusal echoes it back. Null unless [command] is SetAncMode. */
    val previousAncMode: AapSetting.AncMode.Value? = null,
    /** [TimeSource.elapsedRealtime] when the ANC send completed. Null until then: no report is attributed before it. */
    val sentAtMs: Long? = null,
    /** The first listening mode report since [sentAtMs], with how long it took to arrive. */
    val observedAncEcho: AncEcho? = null,
    /** True once another listening mode write or a stem press happened while this one was outstanding. */
    val superseded: Boolean = false,
)

/** A listening mode report attributed to an outstanding write. */
internal data class AncEcho(
    val mode: AapSetting.AncMode.Value,
    val latencyMs: Long,
)

internal data class OutboundRuntimeState(
    val pendingCommands: List<AapCommand> = emptyList(),
    val verification: VerificationState? = null,
)

internal data class OutboundDecision(
    val podState: AapPodState,
    val runtimeState: OutboundRuntimeState,
    val commandsToSend: List<AapCommand> = emptyList(),
    val timerActions: List<EngineTimerAction> = emptyList(),
    val logs: List<String> = emptyList(),
    val rejectedCommand: AapCommand? = null,
)

internal class AapOutboundController(
    timeSource: TimeSource,
) {

    private val coordinator = AapSettingsCoordinator(timeSource)
    private var lastAttemptId = 0L

    companion object {
        /**
         * How long to wait for the device to confirm a setting write before treating it as diverged.
         *
         * AirPods Pro 3 answer a listening mode write in roughly 0.8-1.1s (measured: 833ms, 887ms,
         * 956ms, 1008ms). A 1000ms deadline sits inside that spread, so a perfectly healthy reply
         * could land just after the timer and trigger a bogus "Divergence detected" plus a
         * redundant re-send. The deadline is only a backstop now: [onStateObserved] resolves the
         * verification as soon as a matching report arrives, so raising this does not slow the
         * success path, only how long a genuinely unanswered write waits.
         *
         * Kept at roughly 2x the worst measured reply rather than higher, because a real rejection
         * still costs two full deadlines before the user is told about it.
         */
        const val VERIFICATION_TIMEOUT_MS = 2000L

        /**
         * Below this, a listening mode report is a refusal rather than the result of a change.
         * Captured refusals answer in 25-267ms, real mode changes in 815-1010ms.
         */
        const val ANC_CHANGE_LATENCY_MIN_MS = 500L
    }

    fun onCommandRequested(
        podState: AapPodState,
        runtimeState: OutboundRuntimeState,
        command: AapCommand,
    ): OutboundDecision {
        // Firmware without Custom EQ never reports 0x63 and ignores the write
        // (AirPods Pro 3 fw 8B30, Pro 2 USB-C fw 6814; Pro 3 fw 9B47 reports it).
        if (command is AapCommand.SetCustomEq && podState.setting<AapSetting.CustomEq>() == null) {
            return OutboundDecision(
                podState = podState,
                runtimeState = runtimeState,
                rejectedCommand = command,
                logs = listOf("Rejecting SetCustomEq: device never reported an equalizer"),
            )
        }
        // These bypass ear-gating:
        //  - Rename is a user-initiated metadata change, independent of wear state.
        //  - Charge cap (setting 0x3B) is toggled while pods sit in the closed case; queueing
        //    it until worn would make the toggle look broken for its main use case.
        //  - Heart-rate monitor enable (0x30) and heart-rate/motion stream START/STOP are stream
        //    setup and teardown, not settings: a STOP must not wait for the next wear, and the
        //    queue's per-class dedupe would merge a START with a later STOP.
        val bypassesEarGating = command is AapCommand.SetDeviceName ||
            command is AapCommand.SetDynamicEndOfCharge ||
            command is AapCommand.SetHeartRateMonitor ||
            command is AapCommand.HeartRateStream ||
            command is AapCommand.MotionStream
        if (!bypassesEarGating) {
            val earDetection = podState.setting<AapSetting.EarDetection>()
            if (earDetection != null && !earDetection.isEitherPodInEar) {
                val result = coordinator.enqueue(runtimeState.pendingCommands, command, podState)
                return OutboundDecision(
                    podState = applyPendingSnapshot(
                        result.optimisticState ?: podState,
                        result.snapshot,
                        if (command is AapCommand.SetAncMode) command.mode else result.snapshot.pendingAncMode,
                    ),
                    runtimeState = runtimeState.copy(pendingCommands = result.pendingCommands),
                    logs = listOf("No pod in ear, queuing: ${command::class.simpleName}"),
                )
            }
        }

        var updatedPodState = podState
        var updatedRuntimeState = runtimeState
        if (command is AapCommand.SetAncMode) {
            val result = coordinator.removeFromQueue(runtimeState.pendingCommands, AapCommand.SetAncMode::class)
            updatedPodState = applyPendingSnapshot(updatedPodState, result.snapshot, command.mode)
            updatedRuntimeState = updatedRuntimeState.copy(pendingCommands = result.pendingCommands)
        }

        coordinator.optimisticUpdate(updatedPodState, command)?.let { updatedPodState = it }

        val verificationCheck = coordinator.verificationFor(command)
        return OutboundDecision(
            podState = updatedPodState,
            runtimeState = updatedRuntimeState.copy(
                verification = verificationCheck?.let {
                    newVerification(
                        command = command,
                        podState = podState,
                        // A second listening mode write while one is outstanding makes the echoes
                        // ambiguous: we can no longer say which write any given report answers.
                        superseded = command is AapCommand.SetAncMode &&
                                updatedRuntimeState.verification?.command is AapCommand.SetAncMode,
                    )
                }
                    ?: updatedRuntimeState.verification,
            ),
            commandsToSend = listOf(command),
            timerActions = if (verificationCheck != null) {
                listOf(EngineTimerAction.Start(EngineTimerKey.Verification, VERIFICATION_TIMEOUT_MS))
            } else {
                emptyList()
            },
        )
    }

    fun onEarDetectionInEar(
        podState: AapPodState,
        runtimeState: OutboundRuntimeState,
    ): OutboundDecision {
        val result = coordinator.flush(runtimeState.pendingCommands)
        if (result.commands.isEmpty()) return OutboundDecision(podState, runtimeState.copy(pendingCommands = result.pendingCommands))

        val ancCommand = result.commands.firstOrNull { it is AapCommand.SetAncMode } as? AapCommand.SetAncMode
        val updatedPodState = applyPendingSnapshot(
            podState,
            result.snapshot,
            ancCommand?.mode ?: podState.pendingAncMode,
        )
        val toVerify = result.commands.firstOrNull { it is AapCommand.SetAncMode } ?: result.commands.lastOrNull()
        val verificationCheck = toVerify?.let { coordinator.verificationFor(it) }
        return OutboundDecision(
            podState = updatedPodState,
            runtimeState = runtimeState.copy(
                pendingCommands = result.pendingCommands,
                verification = if (verificationCheck != null) {
                    newVerification(
                        command = checkNotNull(toVerify),
                        podState = podState,
                        superseded = toVerify is AapCommand.SetAncMode &&
                                runtimeState.verification?.command is AapCommand.SetAncMode,
                    )
                } else {
                    runtimeState.verification
                },
            ),
            commandsToSend = result.commands,
            timerActions = if (verificationCheck != null) {
                listOf(EngineTimerAction.Start(EngineTimerKey.Verification, VERIFICATION_TIMEOUT_MS))
            } else {
                emptyList()
            },
            logs = listOf("Pod in ear, flushing ${result.commands.size} queued commands"),
        )
    }

    /**
     * Arm echo attribution for the ANC send [attemptId] once its write has completed. Reports seen
     * before this point cannot be answers to it.
     */
    fun onAncWriteSent(
        runtimeState: OutboundRuntimeState,
        attemptId: Long,
        nowMs: Long,
    ): OutboundRuntimeState {
        val verification = runtimeState.verification ?: return runtimeState
        if (verification.attemptId != attemptId || verification.sentAtMs != null) return runtimeState
        return runtimeState.copy(verification = verification.copy(sentAtMs = nowMs, observedAncEcho = null))
    }

    /** Record the first listening mode report after the armed write, with how long it took to arrive. */
    fun onAncReportObserved(
        runtimeState: OutboundRuntimeState,
        mode: AapSetting.AncMode.Value,
        nowMs: Long,
    ): OutboundRuntimeState {
        val verification = runtimeState.verification ?: return runtimeState
        if (verification.command !is AapCommand.SetAncMode) return runtimeState
        val sentAtMs = verification.sentAtMs ?: return runtimeState
        if (verification.observedAncEcho != null) return runtimeState
        return runtimeState.copy(
            verification = verification.copy(
                observedAncEcho = AncEcho(mode = mode, latencyMs = nowMs - sentAtMs),
            ),
        )
    }

    /**
     * Mark an outstanding listening mode write ambiguous because of a stem press seen while it was
     * outstanding: a report arriving now could answer either.
     */
    fun onExternalAncChange(runtimeState: OutboundRuntimeState): OutboundRuntimeState {
        val verification = runtimeState.verification ?: return runtimeState
        if (verification.command !is AapCommand.SetAncMode) return runtimeState
        if (verification.superseded) return runtimeState
        return runtimeState.copy(verification = verification.copy(superseded = true))
    }

    /**
     * Re-check the outstanding verification against freshly applied device state, so a confirmation
     * is honoured the moment it arrives instead of waiting out [VERIFICATION_TIMEOUT_MS] and racing
     * it.
     *
     * Deliberately limited to [AapCommand.SetAncMode]. Every other verified command gets an
     * optimistic write into state when it is queued (see AapSettingsCoordinator.optimisticUpdate),
     * which satisfies its own verification predicate straight away - only the device's contradicting
     * echo later makes it fail. Reconciling those on arbitrary inbound frames would cancel the
     * verification before that echo lands and silently swallow the rejection. SetAncMode is exempt
     * from the optimistic write, so its predicate only becomes true once the device really confirms.
     */
    fun onStateObserved(
        podState: AapPodState,
        runtimeState: OutboundRuntimeState,
    ): OutboundDecision {
        val verification = runtimeState.verification ?: return OutboundDecision(podState, runtimeState)
        if (verification.command !is AapCommand.SetAncMode) return OutboundDecision(podState, runtimeState)
        val check = coordinator.verificationFor(verification.command)
            ?: return OutboundDecision(podState, runtimeState)
        if (!check(podState)) return OutboundDecision(podState, runtimeState)
        return OutboundDecision(
            podState = clearPendingForCommand(podState, verification.command),
            runtimeState = runtimeState.copy(verification = null),
            timerActions = listOf(EngineTimerAction.Cancel(EngineTimerKey.Verification)),
        )
    }

    fun onVerificationTimerFired(
        podState: AapPodState,
        runtimeState: OutboundRuntimeState,
    ): OutboundDecision {
        val verification = runtimeState.verification ?: return OutboundDecision(podState, runtimeState)
        val check = coordinator.verificationFor(verification.command)
            ?: return OutboundDecision(
                podState = podState,
                runtimeState = runtimeState.copy(verification = null),
            )

        if (check(podState)) {
            return OutboundDecision(
                podState = clearPendingForCommand(podState, verification.command),
                runtimeState = runtimeState.copy(verification = null),
            )
        }

        offReportForAdaptive(podState, runtimeState, verification)?.let { return it }

        val ear = podState.setting<AapSetting.EarDetection>()
        if (ear != null && !ear.isEitherPodInEar) {
            // Drop the pending mode too: nothing is going to confirm it now, and leaving it set
            // would keep the UI showing a mode the device never reached.
            return OutboundDecision(
                podState = clearPendingForCommand(podState, verification.command),
                runtimeState = runtimeState.copy(verification = null),
                logs = listOf("Verification aborted for ${verification.command::class.simpleName}: no pod in ear"),
            )
        }

        if (verification.attempt == 0) {
            return OutboundDecision(
                podState = podState,
                runtimeState = runtimeState.copy(
                    // A re-send is a fresh question: the retry must not be judged on the previous
                    // attempt's echo, send time or starting mode.
                    verification = newVerification(
                        command = verification.command,
                        podState = podState,
                        superseded = verification.superseded,
                    ).copy(attempt = 1),
                ),
                commandsToSend = listOf(verification.command),
                timerActions = listOf(EngineTimerAction.Start(EngineTimerKey.Verification, VERIFICATION_TIMEOUT_MS)),
                logs = listOf("Divergence detected for ${verification.command::class.simpleName}, re-sending"),
            )
        }

        return OutboundDecision(
            podState = clearPendingForCommand(podState, verification.command),
            runtimeState = runtimeState.copy(verification = null),
            logs = listOf("Rejected after retry: ${verification.command::class.simpleName}"),
            rejectedCommand = verification.command,
        )
    }

    private fun newVerification(
        command: AapCommand,
        podState: AapPodState,
        superseded: Boolean,
    ): VerificationState = VerificationState(
        command = command,
        attemptId = ++lastAttemptId,
        previousAncMode = if (command is AapCommand.SetAncMode) podState.setting<AapSetting.AncMode>()?.current else null,
        superseded = superseded,
    )

    /**
     * AirPods Pro 3 can answer an ADAPTIVE write with OFF at change latency while switching to
     * Adaptive (CAPOD-31, GitHub #594). That answer is neither a refusal nor a confirmation, so the
     * requested mode is kept and the write is neither re-sent nor reported as rejected.
     *
     * If the device has reported another mode since, the OFF echo no longer describes it: the
     * verification ends without touching state, a re-send or a rejection.
     */
    private fun offReportForAdaptive(
        podState: AapPodState,
        runtimeState: OutboundRuntimeState,
        verification: VerificationState,
    ): OutboundDecision? {
        val command = verification.command as? AapCommand.SetAncMode ?: return null
        if (command.mode != AapSetting.AncMode.Value.ADAPTIVE) return null
        if (verification.superseded) return null
        val previous = verification.previousAncMode ?: return null
        if (previous == AapSetting.AncMode.Value.OFF) return null
        val echo = verification.observedAncEcho ?: return null
        if (echo.mode != AapSetting.AncMode.Value.OFF) return null
        if (echo.latencyMs < ANC_CHANGE_LATENCY_MIN_MS) return null
        val ancMode = podState.setting<AapSetting.AncMode>() ?: return null

        if (ancMode.current != echo.mode) {
            return OutboundDecision(
                podState = clearPendingForCommand(podState, command),
                runtimeState = runtimeState.copy(verification = null),
                logs = listOf(
                    "OFF echo for ADAPTIVE (was=$previous, after ${echo.latencyMs}ms) displaced by " +
                            "${ancMode.current}: ending verification",
                ),
            )
        }

        return OutboundDecision(
            podState = clearPendingForCommand(
                podState.withSetting(AapSetting.AncMode::class, ancMode.copy(current = command.mode)),
                command,
            ),
            runtimeState = runtimeState.copy(verification = null),
            logs = listOf(
                "OFF echo for ADAPTIVE (was=$previous, after ${echo.latencyMs}ms), not a refusal: keeping ADAPTIVE",
            ),
        )
    }

    private fun clearPendingForCommand(
        podState: AapPodState,
        command: AapCommand,
    ): AapPodState = if (command is AapCommand.SetAncMode && podState.pendingAncMode == command.mode) {
        podState.copy(pendingAncMode = null)
    } else {
        podState
    }

    private fun applyPendingSnapshot(
        podState: AapPodState,
        snapshot: AapSettingsCoordinator.PendingSnapshot,
        ancPendingMode: AapSetting.AncMode.Value?,
    ): AapPodState = podState.copy(
        pendingAncMode = ancPendingMode,
        pendingSettingsCount = snapshot.count,
    )
}
