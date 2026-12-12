package eu.darken.capod.reaction.core.autoconnect

import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.bluetooth.NudgeAttemptResult
import eu.darken.capod.common.bluetooth.NudgeAvailability
import eu.darken.capod.common.bluetooth.NudgeCapabilityStore
import eu.darken.capod.common.debug.logging.Logging.Priority.VERBOSE
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.setupCommonEventHandlers
import eu.darken.capod.main.core.GeneralSettings
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.primaryDevice
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

@Singleton
class AutoConnect @Inject constructor(
    private val bluetoothManager: BluetoothManager2,
    private val deviceMonitor: DeviceMonitor,
    private val nudgeCapabilityStore: NudgeCapabilityStore,
    private val timeSource: TimeSource,
) {

    fun monitor(): Flow<Unit> {
        val backoff = NudgeBackoff(timeSource)
        val hold = ReconnectHold(timeSource)
        return monitorWith(backoff, hold)
    }

    private fun monitorWith(backoff: NudgeBackoff, hold: ReconnectHold): Flow<Unit> = deviceMonitor.primaryDevice()
        .map { it?.reactions?.autoConnect == true }
        .distinctUntilChanged()
        .flatMapLatest { isAutoConnectEnabled ->
            if (isAutoConnectEnabled) {
                combine(
                    bluetoothManager.connectedDevices,
                    deviceMonitor.primaryDevice().filterNotNull().distinctUntilChangedBy {
                        // Include caseLidState: for the CASE_OPEN condition it is derived from history
                        // and can flip to OPEN while the selected frame's raw bytes are unchanged.
                        listOf(
                            it.address,
                            it.rawDataHex,
                            it.reactions.autoConnectCondition,
                            it.reactions.onePodMode,
                            it.caseLidState,
                        )
                    },
                ) { connectedDevices, mainDevice ->
                    connectedDevices to mainDevice
                }
            } else {
                backoff.onConditionUnmet()
                hold.reset()
                emptyFlow()
            }
        }
        .map { (connectedDevices, mainDevice) ->
            log(TAG, VERBOSE) { "mainPodDevice is $mainDevice" }

            val mainDeviceAddr = mainDevice.address
            if (mainDeviceAddr.isNullOrEmpty()) {
                log(TAG, WARN) { "mainDeviceAddress is null" }
                hold.reset()
                return@map
            }

            val bondedDevice = bluetoothManager.bondedDevices().first().firstOrNull { it.address == mainDeviceAddr }

            if (bondedDevice == null) {
                log(TAG, WARN) { "No bonded device matches $mainDeviceAddr" }
                hold.reset()
                return@map
            } else {
                log(TAG, VERBOSE) { "Found target device: $bondedDevice" }
            }

            val isAlreadyConnected = connectedDevices.any {
                it.address == bondedDevice.address
            }

            if (isAlreadyConnected) {
                log(TAG) { "We are already connected to the target device: $bondedDevice" }
                backoff.onConditionUnmet()
                hold.onConnected(bondedDevice.address)
                return@map
            }

            val reactions = mainDevice.reactions
            val condition = reactions.autoConnectCondition
            log(TAG) { "Checking condition $condition" }

            val lidState = mainDevice.caseLidState
            val isBeingWorn = mainDevice.isBeingWorn ?: false
            val isEitherPodInEar = mainDevice.isEitherPodInEar ?: false
            val onePodMode = reactions.onePodMode
            val hasBleSighting = mainDevice.ble != null

            val decision = evaluateAutoConnect(
                mainDeviceAddr = mainDeviceAddr,
                hasBondedDevice = true,
                isAlreadyConnected = false,
                condition = condition,
                lidState = lidState,
                isBeingWorn = isBeingWorn,
                isEitherPodInEar = isEitherPodInEar,
                onePodMode = onePodMode,
                supportsEarDetection = mainDevice.hasEarDetection,
                hasBleSighting = hasBleSighting,
            )

            if (!decision.shouldConnect) {
                log(TAG) { "Auto connect condition ($condition) is not fullfilled: ${decision.reason}" }
                backoff.onConditionUnmet()
                // Without a sighting the condition is not judged on live data (WHEN_SEEN needs one, IN_EAR has
                // no ear state), so it counts as out of sight rather than as unmet.
                if (hasBleSighting) hold.reset() else hold.onNotSeen(bondedDevice.address)
                return@map
            }

            if (!hasBleSighting) {
                if (hold.onNotSeen(bondedDevice.address)) {
                    log(TAG) { "Holding back, ${bondedDevice.address} was disconnected recently and is not in sight" }
                    return@map
                }
            } else if (hold.isHeld(bondedDevice.address)) {
                log(TAG) { "Holding back, ${bondedDevice.address} was disconnected while still in sight" }
                return@map
            }

            if (nudgeCapabilityStore.availability.value == NudgeAvailability.BROKEN) {
                log(TAG, WARN) { "nudgeConnection is known broken on this device, skipping" }
                return@map
            }

            if (!backoff.mayAttempt(bondedDevice.address)) {
                log(TAG, VERBOSE) { "Backing off, last nudge for ${bondedDevice.address} was too recent" }
                return@map
            }

            val result = bluetoothManager.nudgeConnection(bondedDevice)
            log(TAG) { "nudgeConnection($bondedDevice) returned $result" }
            nudgeCapabilityStore.record(result)
            backoff.onAttempt(bondedDevice.address, result)
        }
        .setupCommonEventHandlers(TAG) { "monitor" }

    internal fun evaluateAutoConnect(
        mainDeviceAddr: String?,
        hasBondedDevice: Boolean,
        isAlreadyConnected: Boolean,
        condition: AutoConnectCondition,
        lidState: DualApplePods.LidState?,
        isBeingWorn: Boolean,
        isEitherPodInEar: Boolean,
        onePodMode: Boolean,
        supportsEarDetection: Boolean,
        hasBleSighting: Boolean,
    ): AutoConnectDecision {
        if (mainDeviceAddr.isNullOrEmpty()) {
            return AutoConnectDecision(false, "No main device address")
        }
        if (!hasBondedDevice) {
            return AutoConnectDecision(false, "No bonded device")
        }
        if (isAlreadyConnected) {
            return AutoConnectDecision(false, "Already connected")
        }
        return when (condition) {
            AutoConnectCondition.WHEN_SEEN -> {
                if (hasBleSighting) {
                    AutoConnectDecision(true, "WHEN_SEEN: device visible")
                } else {
                    AutoConnectDecision(false, "WHEN_SEEN: not seen")
                }
            }
            AutoConnectCondition.CASE_OPEN -> {
                if (lidState == null) {
                    AutoConnectDecision(true, "CASE_OPEN: unsupported device, permissive fallback")
                } else when (lidState) {
                    DualApplePods.LidState.OPEN -> AutoConnectDecision(true, "CASE_OPEN: lid is open")
                    else -> AutoConnectDecision(false, "CASE_OPEN: lid is $lidState")
                }
            }
            AutoConnectCondition.IN_EAR -> {
                if (!supportsEarDetection) {
                    return AutoConnectDecision(true, "IN_EAR: unsupported device, permissive fallback")
                }
                val inEar = if (onePodMode) isEitherPodInEar else isBeingWorn
                AutoConnectDecision(inEar, if (inEar) "IN_EAR: pod in ear" else "IN_EAR: not in ear")
            }
        }
    }

    data class AutoConnectDecision(
        val shouldConnect: Boolean,
        val reason: String,
    )

    /**
     * Spaces out nudges to one address while the connect condition stays met. A condition that becomes
     * met again (lid reopened, pod back in ear) clears it, so each new trigger gets an immediate attempt.
     */
    internal class NudgeBackoff(private val timeSource: TimeSource) {
        private var isConditionMet = false
        private val nextAttemptAt = mutableMapOf<BluetoothAddress, Long>()

        @Synchronized
        fun onConditionUnmet() {
            isConditionMet = false
        }

        @Synchronized
        fun mayAttempt(address: BluetoothAddress): Boolean {
            if (!isConditionMet) {
                isConditionMet = true
                nextAttemptAt.clear()
            }
            val next = nextAttemptAt[address] ?: return true
            return timeSource.elapsedRealtime() >= next
        }

        @Synchronized
        fun onAttempt(address: BluetoothAddress, result: NudgeAttemptResult) {
            val delay = if (result == NudgeAttemptResult.Accepted) ACCEPTED_BACKOFF else REJECTED_BACKOFF
            nextAttemptAt[address] = timeSource.elapsedRealtime() + delay.inWholeMilliseconds
        }

        companion object {
            internal val ACCEPTED_BACKOFF = 15.seconds
            internal val REJECTED_BACKOFF = 60.seconds
        }
    }

    /**
     * Holds back nudges to an address the phone had connected and then lost while it stayed in sight, as
     * when the user moves the pods to another device. Losing the BLE sighting, the condition becoming
     * unmet or the phone connecting the address again ends it. Follows one address, the evaluated one.
     *
     * BLE advertisements are often not received while the pods are connected over classic Bluetooth, so
     * the disconnect may be observed before the first sighting: a sighting within
     * [DISCONNECT_SIGHTING_GRACE] of that still starts the hold. Conditions met without a sighting (the
     * permissive fallbacks) are held for that grace too.
     */
    internal class ReconnectHold(private val timeSource: TimeSource) {
        private var address: BluetoothAddress? = null
        private var state: State = State.None

        @Synchronized
        fun onConnected(address: BluetoothAddress) {
            follow(address)
            state = State.Connected
        }

        @Synchronized
        fun reset() {
            address = null
            state = State.None
        }

        /** The address is not connected and not in sight. Returns true while it was lost within the grace. */
        @Synchronized
        fun onNotSeen(address: BluetoothAddress): Boolean {
            follow(address)
            state = when (state) {
                State.Connected -> State.LostUnseen(timeSource.elapsedRealtime())
                State.Held -> State.None
                else -> state
            }
            return (state as? State.LostUnseen)?.isWithinGrace() == true
        }

        /** The address is not connected, in sight and its condition is met. */
        @Synchronized
        fun isHeld(address: BluetoothAddress): Boolean {
            follow(address)
            state = when (val current = state) {
                State.Connected -> State.Held
                is State.LostUnseen -> if (current.isWithinGrace()) State.Held else State.None
                else -> current
            }
            return state == State.Held
        }

        private fun State.LostUnseen.isWithinGrace(): Boolean =
            timeSource.elapsedRealtime() - at <= DISCONNECT_SIGHTING_GRACE.inWholeMilliseconds

        private fun follow(address: BluetoothAddress) {
            if (this.address == address) return
            this.address = address
            state = State.None
        }

        private sealed interface State {
            data object None : State
            data object Connected : State
            data class LostUnseen(val at: Long) : State
            data object Held : State
        }

        companion object {
            internal val DISCONNECT_SIGHTING_GRACE = 30.seconds
        }
    }

    companion object {
        private val TAG = logTag("Reaction", "AutoConnect")
    }
}
