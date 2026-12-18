package eu.darken.capod.monitor.core.companion

import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.coroutine.AppScope
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.monitor.core.MonitorModeResolver
import eu.darken.capod.monitor.core.worker.MonitorControl
import eu.darken.capod.monitor.core.worker.buildMonitorModeState
import eu.darken.capod.monitor.core.worker.wantsSession
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** Starts the monitor when [CapodCompanionService] is bound and [wantsSession] holds. */
@Singleton
class CompanionMonitorStarter @Inject constructor(
    @AppScope private val appScope: CoroutineScope,
    private val dispatcherProvider: DispatcherProvider,
    private val monitorModeResolver: MonitorModeResolver,
    private val profilesRepo: DeviceProfilesRepo,
    private val bluetoothManager: BluetoothManager2,
    private val aapConnectionManager: AapConnectionManager,
    private val monitorControl: MonitorControl,
) {

    fun onCompanionBound() {
        appScope.launch(dispatcherProvider.IO) {
            val state = try {
                withTimeoutOrNull(STATE_TIMEOUT) {
                    val mode = monitorModeResolver.effectiveMode.first()
                    buildMonitorModeState(
                        mode = mode,
                        profiles = profilesRepo.profiles.first(),
                        // Only AUTOMATIC depends on connections; don't let an unreadable state block the others.
                        devices = if (mode == MonitorMode.AUTOMATIC) bluetoothManager.connectedDevices.first() else emptyList(),
                        aapStates = aapConnectionManager.allStates.value,
                    )
                }
            } catch (e: Exception) {
                log(TAG, WARN) { "Reading the monitor state failed: ${e.asLog()}" }
                return@launch
            }
            when {
                state == null -> log(TAG, WARN) { "Monitor state not available within $STATE_TIMEOUT" }
                state.wantsSession() -> {
                    log(TAG, INFO) { "Companion bound, starting monitor (${state.mode})" }
                    monitorControl.startMonitor(forceStart = false)
                }

                else -> log(TAG) {
                    "Companion bound, no monitor session wanted " +
                            "(mode=${state.mode}, known=${state.knownAddresses.size}, " +
                            "connected=${state.connectedAddresses.size}, aap=${state.hasAapSession})"
                }
            }
        }
    }

    companion object {
        private val TAG = logTag("Monitor", "Companion", "Starter")
        private val STATE_TIMEOUT = 10.seconds
    }
}
