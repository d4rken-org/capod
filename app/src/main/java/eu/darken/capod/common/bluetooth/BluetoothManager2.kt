package eu.darken.capod.common.bluetooth

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.coroutine.AppScope
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.debug.Bugs
import eu.darken.capod.common.debug.logging.Logging.Priority.ERROR
import eu.darken.capod.common.debug.logging.Logging.Priority.VERBOSE
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.setupCommonEventHandlers
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.pods.core.apple.ble.protocol.ContinuityProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

@Singleton
class BluetoothManager2 @Inject constructor(
    @AppScope private val appScope: CoroutineScope,
    private val dispatcherProvider: DispatcherProvider,
    @ApplicationContext private val context: Context,
    private val manager: BluetoothManager,
    private val timeSource: TimeSource,
) {

    val adapter: BluetoothAdapter?
        get() = manager.adapter

    val scanner: BluetoothLeScanner?
        get() = adapter?.bluetoothLeScanner

    val isBluetoothEnabled: Flow<Boolean> = callbackFlow {
        send(manager.adapter?.isEnabled ?: false)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (BluetoothAdapter.ACTION_STATE_CHANGED != intent.action) {
                    log(TAG) { "Unknown BluetoothAdapter action: $intent" }
                    return
                }

                val value = when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                    BluetoothAdapter.STATE_OFF -> false
                    BluetoothAdapter.STATE_ON -> true
                    else -> false
                }

                trySend(value)
            }
        }
        context.registerReceiver(receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        awaitClose { context.unregisterReceiver(receiver) }
    }

    fun getBluetoothProfile(profile: Int = BluetoothProfile.HEADSET): Flow<BluetoothProfile2> = callbackFlow {
        log(TAG, VERBOSE) { "getBluetoothProfile(profile=$profile)" }

        val proxyLock = Any()
        var isClosed = false
        var profileProxy: BluetoothProfile2? = null
        manager.adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                log(TAG, VERBOSE) { "onServiceConnected(profile=$profile, proxy=$proxy)" }

                val wrapped = BluetoothProfile2(
                    profileType = profile,
                    profileProxy = proxy,
                )
                val isOwned = synchronized(proxyLock) {
                    if (!isClosed) profileProxy = wrapped
                    !isClosed
                }
                if (!isOwned) {
                    log(TAG, WARN) { "Profile proxy for $profile arrived after close, releasing it" }
                    manager.adapter.closeProfileProxy(profile, proxy)
                    return
                }
                trySend(wrapped)
            }

            override fun onServiceDisconnected(profile: Int) {
                log(TAG, WARN) { "onServiceDisconnected(profile=$profile)" }
                close()  // Close gracefully without exception to prevent crash
            }

        }, profile)

        awaitClose {
            val ownedProxy = synchronized(proxyLock) {
                isClosed = true
                profileProxy
            }
            log(TAG) { "Closing BluetoothProfile: $ownedProxy" }
            ownedProxy?.let {
                manager.adapter.closeProfileProxy(it.profileType, it.proxy)
            }
        }
    }


    private fun monitorProfile(
        profile: Int,
        stateChangedAction: String,
    ): Flow<Set<BluetoothDevice>> = getBluetoothProfile(profile).flatMapLatest { bluetoothProfile ->
        callbackFlow {
            log(TAG, VERBOSE) { "monitorProfile(): for profile=$profile starting" }

            try {
                trySend(bluetoothProfile.connectedDevices)
            } catch (e: Exception) {
                log(TAG, ERROR) { "monitorProfile(): Error querying initial connected devices: $e" }
                close(e)
                return@callbackFlow
            }

            val filter = IntentFilter().apply {
                addAction(stateChangedAction)
            }

            val handlerThread = HandlerThread("BluetoothEventReceiver").apply { start() }
            val handler = Handler(handlerThread.looper)

            val receiver: BroadcastReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    log(TAG, VERBOSE) { "monitorProfile(): Bluetooth event (intent=$intent, extras=${intent.extras})" }

                    if (intent.action == null) {
                        log(TAG, ERROR) { "monitorProfile(): Bluetooth event without action?" }
                        return
                    }
                    val device = intent.getParcelableExtra<BluetoothDevice?>(BluetoothDevice.EXTRA_DEVICE)
                    if (device == null) {
                        log(TAG, ERROR) { "monitorProfile(): Event is missing EXTRA_DEVICE" }
                        return
                    }

                    this@callbackFlow.launch {
                        if (intent.action != stateChangedAction) {
                            log(TAG, WARN) { "Unknown action: ${intent.action}" }
                            return@launch
                        }

                        // Profile connection changed - query actual state from proxy
                        val statePrevious = intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, -1)
                        log(TAG) { "monitorProfile(): profile=$profile state changed for $device - previous: $statePrevious" }

                        val stateNow = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
                        log(TAG) { "monitorProfile(): profile=$profile state changed for $device - now: $stateNow" }

                        val currentDevices = try {
                            bluetoothProfile.connectedDevices
                        } catch (e: Exception) {
                            log(TAG, ERROR) { "monitorProfile(): Error handling profile event: $e" }
                            // Log but continue - don't kill the whole Flow for one bad event
                            emptySet()
                        }.toMutableSet()
                        log(TAG) { "monitorProfile(): profile=$profile currentDevices: $currentDevices" }

                        when (stateNow) {
                            BluetoothProfile.STATE_CONNECTING -> {
                                log(TAG) { "monitorProfile(): Currently connecting $device" }
                            }

                            BluetoothProfile.STATE_CONNECTED -> {
                                log(TAG) { "monitorProfile(): Device has connected $device" }
                                if (!currentDevices.contains(device)) {
                                    log(
                                        TAG,
                                        VERBOSE
                                    ) { "monitorProfile(): $device not in proxy yet, adding manually" }
                                    currentDevices.add(device)
                                }
                                trySend(currentDevices)
                            }

                            BluetoothProfile.STATE_DISCONNECTING -> {
                                log(TAG) { "monitorProfile(): Currently DISconnecting $device" }
                            }

                            BluetoothProfile.STATE_DISCONNECTED -> {
                                log(TAG) { "monitorProfile(): Device has disconnected $device" }
                                if (currentDevices.contains(device)) {
                                    log(
                                        TAG,
                                        VERBOSE
                                    ) { "monitorProfile(): $device still in proxy, removing manually" }
                                    currentDevices.remove(device)
                                }
                                trySend(currentDevices)
                            }
                        }
                    }
                }
            }

            try {
                context.registerReceiver(receiver, filter, null, handler)
            } catch (e: Exception) {
                log(TAG, ERROR) { "monitorProfile(): Failed to register receiver: $e" }
                handlerThread.quitSafely()
                close(e)
                return@callbackFlow
            }

            awaitClose {
                log(TAG, VERBOSE) { "monitorProfile(): profile=$profile closed." }
                try {
                    context.unregisterReceiver(receiver)
                } catch (e: Exception) {
                    log(TAG, ERROR) { "monitorProfile(): Error unregistering receiver: $e" }
                } finally {
                    handlerThread.quitSafely()
                }
            }
        }
    }

    private val seenDevicesLock = Mutex()
    private val seenDevicesCache = mutableMapOf<String, Instant>()

    /**
     * Stamps the connect time from the ACL broadcast, which reaches a manifest-registered receiver
     * whether or not [connectedDevices] is being collected. An existing stamp wins: the earlier one
     * is the real connect time.
     */
    fun markDeviceConnected(address: BluetoothAddress) {
        appScope.launch {
            seenDevicesLock.withLock {
                if (seenDevicesCache.containsKey(address)) return@withLock
                seenDevicesCache[address] = timeSource.now()
            }
        }
    }

    fun markDeviceDisconnected(address: BluetoothAddress) {
        appScope.launch {
            seenDevicesLock.withLock { seenDevicesCache.remove(address) }
        }
    }

    val connectedDevices: Flow<List<BluetoothDevice2>> = isBluetoothEnabled
        .flatMapLatest { enabled ->
            if (enabled) {
                combine(
                    monitorProfile(BluetoothProfile.HEADSET, BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED),
                    retryA2dpFailures(
                        monitorProfile(BluetoothProfile.A2DP, BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                    ),
                ) { headset, a2dp -> mergeProfileDevices(headset, a2dp) }
            } else {
                flowOf(emptySet())  // Return empty when Bluetooth is off
            }
        }
        .map { devices ->
            val currentAddresses = devices.map { it.address }

            seenDevicesLock.withLock {
                val cleanedCache = seenDevicesCache.filterKeys { currentAddresses.contains(it) }
                seenDevicesCache.clear()
                seenDevicesCache.putAll(cleanedCache)
            }

            devices
                .filter { device ->
                    ContinuityProtocol.BLE_FEATURE_UUIDS.any { feature -> device.hasFeature(feature) }
                }
                .map { device ->
                    BluetoothDevice2(
                        address = device.address,
                        name = device.name,
                        internal = device,
                        seenFirstAt = seenDevicesLock.withLock {
                            seenDevicesCache[device.address] ?: run {
                                val now = timeSource.now()
                                seenDevicesCache[device.address] = now
                                now
                            }
                        }
                    )
                }
        }
        .retryWhen { cause, attempt ->
            log(TAG, WARN) { "connectedDevices Flow failed (attempt ${attempt + 1}): $cause" }
            when {
                // BLUETOOTH_CONNECT not granted (or revoked). Keep retrying — the next
                // attempt will succeed as soon as the user grants it. Terminating here
                // would leave the stateIn StateFlow serving a stale emptyList() forever.
                cause is SecurityException -> {
                    delay(3_000L)
                    true
                }
                attempt < 3 -> {
                    delay(1000 * (attempt + 1))
                    true
                }
                else -> false
            }
        }
        .catch { e ->
            log(TAG, ERROR) { "connectedDevices Flow failed after retries: $e" }
            emit(emptyList())  // Emit empty list and complete gracefully
        }
        .distinctUntilChanged()
        .setupCommonEventHandlers(TAG) { "connectedDevices" }
        .stateIn(
            scope = appScope + dispatcherProvider.IO,
            started = SharingStarted.WhileSubscribed(
                stopTimeoutMillis = 5_000L,
                replayExpirationMillis = 0L,
            ),
            initialValue = null
        )
        .filterNotNull()

    fun bondedDevices(): Flow<Set<BluetoothDevice2>> = flow {
        val rawDevices = adapter?.bondedDevices ?: throw IllegalStateException("Bluetooth adapter unavailable")
        val wrappedDevices = rawDevices.map { device ->

            BluetoothDevice2(
                address = device.address,
                name = device.name,
                internal = device,
                // Read-only: a bonded device is not necessarily connected, and writing here would
                // re-stamp entries that [connectedDevices] just pruned.
                seenFirstAt = seenDevicesLock.withLock {
                    seenDevicesCache[device.address] ?: timeSource.now()
                }
            )

        }.toSet()
        emit(wrappedDevices)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun queryBondedAddresses(): Set<BluetoothAddress> =
        adapter?.bondedDevices?.map { it.address }?.toSet() ?: emptySet()

    val bondedDeviceAddresses: Flow<Set<BluetoothAddress>> = callbackFlow {
        fun sendBondedAddresses(): Boolean = try {
            trySend(queryBondedAddresses())
            true
        } catch (e: Exception) {
            log(TAG, WARN) { "Error querying bonded device addresses: $e" }
            trySend(emptySet())
            close(e)
            false
        }

        if (!sendBondedAddresses()) return@callbackFlow

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                sendBondedAddresses()
            }
        }
        try {
            context.registerReceiver(receiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED))
        } catch (e: Exception) {
            log(TAG, ERROR) { "Failed to register bond-state receiver: $e" }
            close(e)
            return@callbackFlow
        }

        awaitClose {
            try {
                context.unregisterReceiver(receiver)
            } catch (e: Exception) {
                log(TAG, WARN) { "Error unregistering bond-state receiver: $e" }
            }
        }
    }
        .retryWhen { cause, attempt ->
            log(TAG, WARN) { "bondedDeviceAddresses Flow failed (attempt ${attempt + 1}): $cause" }
            when {
                cause is SecurityException -> {
                    delay(3_000L)
                    true
                }
                attempt < 3 -> {
                    delay(1000 * (attempt + 1))
                    true
                }
                else -> false
            }
        }
        .catch { e ->
            log(TAG, ERROR) { "bondedDeviceAddresses Flow failed after retries: $e" }
            emit(emptySet())
        }
        .distinctUntilChanged()
        .setupCommonEventHandlers(TAG) { "bondedDeviceAddresses" }
        .stateIn(
            scope = appScope + dispatcherProvider.IO,
            started = SharingStarted.WhileSubscribed(
                stopTimeoutMillis = 5_000L,
                replayExpirationMillis = 0L,
            ),
            initialValue = emptySet(),
        )

    /**
     * Set the Android-local alias for a bonded [device]. Updates what Android's system Bluetooth
     * settings display without touching the AirPods firmware itself. Uses reflection on the hidden
     * `setAlias(String)` method because the public API 30+ variant requires `BLUETOOTH_PRIVILEGED`,
     * which third-party apps cannot hold.
     *
     * Returns `true` on success, `false` if the call threw, was rejected, or returned `false`.
     *
     * Known failure mode on Android 12+: `SecurityException: does not have a CDM association with
     * the Bluetooth Device`. The hidden method was moved behind a Companion Device Manager (CDM)
     * permission check at the service layer — only apps that have explicitly requested and been
     * granted a CDM association for this specific device can rename it. CAPod does not currently
     * pursue a CDM association (that's a user-visible pairing flow), so setAlias is effectively
     * unavailable on modern Android and callers should be prepared to surface a user-facing
     * fallback when it returns false. See DeviceSettingsViewModel.setDeviceName.
     */
    @android.annotation.SuppressLint("MissingPermission")
    fun setDeviceAlias(device: BluetoothDevice2, alias: String): Boolean {
        return try {
            val target = device.internal ?: return false
            val method = BluetoothDevice::class.java.getDeclaredMethod("setAlias", String::class.java)
                .apply { isAccessible = true }
            val result = method.invoke(target, alias) as? Boolean ?: false
            log(TAG) { "setDeviceAlias(${device.address}, $alias) -> $result" }
            result
        } catch (e: Exception) {
            val cause = (e as? java.lang.reflect.InvocationTargetException)?.cause ?: e
            log(TAG, WARN) { "setDeviceAlias(${device.address}, $alias) failed: $cause" }
            false
        }
    }

    /**
     * Asks Android to connect [device]'s audio profiles, A2DP first and HEADSET as the fallback.
     * AOSP android-17.0.0_r1: `A2dpServiceBinder.connect` only enforces `BLUETOOTH_CONNECT`,
     * `HeadsetServiceBinder.connect` enforces `MODIFY_PHONE_STATE`, and `PhonePolicy` requests HFP
     * itself once A2DP is connected.
     */
    suspend fun nudgeConnection(device: BluetoothDevice2): NudgeAttemptResult {
        log(TAG) { "Nudging Android connection to $device" }
        val target = device.internal ?: return NudgeAttemptResult.Rejected

        val a2dp = requestA2dpConnection(device, target)
        if (a2dp.outcome == NudgeRouteOutcome.ACCEPTED) return NudgeAttemptResult.Accepted

        val headset = requestHeadsetConnection(device, target)

        // BLUETOOTH_CONNECT is only a runtime permission on Android 12+. On older
        // versions a SecurityException can't be a missing-permission failure for that
        // permission — it's hidden-API enforcement (e.g. MODIFY_PHONE_STATE) and we
        // should persist BROKEN.
        val missingBtConnect = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !Permission.BLUETOOTH_CONNECT.isGranted(context)

        return combineNudgeOutcomes(a2dp.outcome, headset.outcome, missingBtConnect).also { result ->
            when (result) {
                NudgeAttemptResult.UnavailableMissingPermission -> {
                    log(TAG, WARN) { "nudgeConnection failed because BLUETOOTH_CONNECT is not granted" }
                }

                NudgeAttemptResult.UnavailableHiddenApi -> {
                    log(TAG, ERROR) {
                        "nudgeConnection is permanently unavailable on this device: A2DP=${a2dp.error}, HEADSET=${headset.error}"
                    }
                    val error = headset.error ?: a2dp.error
                    if (error != null) {
                        a2dp.error?.takeIf { it !== error }?.let { error.addSuppressed(it) }
                        Bugs.report(tag = TAG, "BluetoothA2dp/BluetoothHeadset.connect(device) is unavailable", exception = error)
                    }
                }

                else -> {}
            }
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private suspend fun requestA2dpConnection(device: BluetoothDevice2, target: BluetoothDevice): RouteAttempt = try {
        getBluetoothProfile(BluetoothProfile.A2DP)
            .timeout(A2DP_PROXY_TIMEOUT)
            .map { bluetoothProfile ->
                when (val state = bluetoothProfile.proxy.getConnectionState(target)) {
                    BluetoothProfile.STATE_CONNECTING -> {
                        log(TAG) { "A2DP to $device is already connecting" }
                        RouteAttempt(NudgeRouteOutcome.ACCEPTED)
                    }

                    BluetoothProfile.STATE_CONNECTED -> {
                        log(TAG) { "A2DP to $device is already connected, requesting HEADSET only" }
                        RouteAttempt(NudgeRouteOutcome.SKIPPED)
                    }

                    else -> {
                        log(TAG) { "Requesting A2DP connection to $device (state=$state)" }
                        val connectMethod = BluetoothA2dp::class.java.getDeclaredMethod(
                            "connect", BluetoothDevice::class.java
                        ).apply { isAccessible = true }

                        val accepted = connectMethod.invoke(bluetoothProfile.proxy, target) as? Boolean ?: false
                        log(TAG) { "Requested A2DP connection to $device — accepted=$accepted" }
                        RouteAttempt(if (accepted) NudgeRouteOutcome.ACCEPTED else NudgeRouteOutcome.REFUSED)
                    }
                }
            }
            .first()
    } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        log(TAG, WARN) { "A2DP profile proxy for $device did not connect within $A2DP_PROXY_TIMEOUT" }
        RouteAttempt(NudgeRouteOutcome.FAILED, e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log(TAG, WARN) { "A2DP connection request to $device failed: $e" }
        val outcome = when {
            e.isSecurityException() -> NudgeRouteOutcome.SECURITY_EXCEPTION
            e is NoSuchMethodException -> NudgeRouteOutcome.METHOD_MISSING
            else -> NudgeRouteOutcome.FAILED
        }
        RouteAttempt(outcome, e)
    }

    private class RouteAttempt(val outcome: NudgeRouteOutcome, val error: Exception? = null)

    private suspend fun requestHeadsetConnection(device: BluetoothDevice2, target: BluetoothDevice): RouteAttempt =
        getBluetoothProfile().map { bluetoothProfile ->
            try {
                val connectMethod = BluetoothHeadset::class.java.getDeclaredMethod(
                    "connect", BluetoothDevice::class.java
                ).apply { isAccessible = true }

                val accepted = connectMethod.invoke(bluetoothProfile.proxy, target) as? Boolean ?: false
                log(TAG) { "Nudged connection to $device — accepted=$accepted" }
                RouteAttempt(if (accepted) NudgeRouteOutcome.ACCEPTED else NudgeRouteOutcome.REFUSED)
            } catch (e: Exception) {
                if (!e.isSecurityException()) {
                    Bugs.report(tag = TAG, "BluetoothHeadset.connect(device) is unavailable", exception = e)
                    return@map RouteAttempt(NudgeRouteOutcome.FAILED, e)
                }
                log(TAG, WARN) { "HEADSET connection request to $device was refused: $e" }
                RouteAttempt(NudgeRouteOutcome.SECURITY_EXCEPTION, e)
            }
        }.first()

    private fun Exception.isSecurityException(): Boolean = this is SecurityException ||
        (this is java.lang.reflect.InvocationTargetException && cause is SecurityException)

    companion object {
        private val TAG = logTag("Bluetooth", "Manager2")
        private val A2DP_PROXY_TIMEOUT = 3.seconds

        private val A2DP_RETRY_DELAY = 3.seconds
        private const val A2DP_RETRY_MAX_STEPS = 10

        /** Sorted by address, so a device moving between profiles doesn't re-emit an unchanged set. */
        internal fun mergeProfileDevices(
            headset: Set<BluetoothDevice>,
            a2dp: Set<BluetoothDevice>,
        ): Set<BluetoothDevice> = (headset + a2dp).distinctBy { it.address }.sortedBy { it.address }.toSet()

        /**
         * With "Phone calls" turned off for the AirPods, A2DP may be their only connected audio profile.
         * When the A2DP flow throws, this publishes no A2DP devices and resubscribes with a growing delay,
         * instead of failing the HEADSET side too. A missing permission is rethrown for [connectedDevices]'
         * own retry.
         */
        internal fun <T> retryA2dpFailures(source: Flow<Set<T>>): Flow<Set<T>> = source.retryWhen { cause, attempt ->
            if (cause !is Exception || cause is SecurityException) return@retryWhen false
            val wait = A2DP_RETRY_DELAY * (attempt + 1).coerceAtMost(A2DP_RETRY_MAX_STEPS.toLong()).toInt()
            log(TAG, WARN) { "A2DP monitoring failed, retrying in $wait with HEADSET only: $cause" }
            emit(emptySet())
            delay(wait)
            true
        }

        /**
         * Folds the A2DP and HEADSET connect attempts into one result. Only a security refusal on
         * both routes (or a missing A2DP method plus a HEADSET refusal) counts as permanently
         * unavailable; an A2DP `false` keeps the A2DP route open for the next attempt.
         */
        internal fun combineNudgeOutcomes(
            a2dp: NudgeRouteOutcome,
            headset: NudgeRouteOutcome,
            missingBluetoothConnect: Boolean,
        ): NudgeAttemptResult {
            if (a2dp == NudgeRouteOutcome.ACCEPTED || headset == NudgeRouteOutcome.ACCEPTED) {
                return NudgeAttemptResult.Accepted
            }
            val anySecurityException = a2dp == NudgeRouteOutcome.SECURITY_EXCEPTION ||
                headset == NudgeRouteOutcome.SECURITY_EXCEPTION
            if (anySecurityException && missingBluetoothConnect) {
                return NudgeAttemptResult.UnavailableMissingPermission
            }
            val a2dpUnavailable = a2dp == NudgeRouteOutcome.SECURITY_EXCEPTION ||
                a2dp == NudgeRouteOutcome.METHOD_MISSING
            if (a2dpUnavailable && headset == NudgeRouteOutcome.SECURITY_EXCEPTION) {
                return NudgeAttemptResult.UnavailableHiddenApi
            }
            return NudgeAttemptResult.Rejected
        }
    }
}
