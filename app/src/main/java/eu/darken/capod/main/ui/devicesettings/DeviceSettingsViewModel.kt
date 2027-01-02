package eu.darken.capod.main.ui.devicesettings

import dagger.hilt.android.lifecycle.HiltViewModel
import eu.darken.capod.common.SystemTimeSource
import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.WebpageTool
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.bluetooth.NudgeAttemptResult
import eu.darken.capod.common.bluetooth.NudgeAvailability
import eu.darken.capod.common.bluetooth.NudgeCapabilityStore
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.SingleEventFlow
import eu.darken.capod.common.navigation.Nav
import eu.darken.capod.common.telephony.CallStateMonitor
import eu.darken.capod.common.uix.ViewModel4
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.hasProAccess
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.MonitorModeResolver
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.battery.BatteryDrainStore
import eu.darken.capod.monitor.core.battery.BatteryEstimator
import eu.darken.capod.monitor.core.battery.BatteryHealth
import eu.darken.capod.monitor.core.battery.DrainProfile
import eu.darken.capod.monitor.core.resolvedAncCycleMask
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ProfileId
import eu.darken.capod.profiles.core.ReactionConfig
import eu.darken.capod.profiles.core.currentProfiles
import eu.darken.capod.reaction.core.autoconnect.AutoConnectCondition
import eu.darken.capod.reaction.core.charged.ChargedSlotScope
import eu.darken.capod.reaction.core.conversation.ConversationAction
import eu.darken.capod.reaction.core.stem.StemAction
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.LinkRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class DeviceSettingsViewModel @Inject constructor(
    dispatcherProvider: DispatcherProvider,
    private val deviceMonitor: DeviceMonitor,
    private val aapManager: AapConnectionManager,
    private val upgradeRepo: UpgradeRepo,
    private val bluetoothManager: BluetoothManager2,
    private val profilesRepo: DeviceProfilesRepo,
    private val batteryEstimator: BatteryEstimator,
    private val drainStore: BatteryDrainStore,
    private val monitorModeResolver: MonitorModeResolver,
    private val nudgeCapabilityStore: NudgeCapabilityStore,
    private val timeSource: TimeSource,
    private val webpageTool: WebpageTool,
    private val callStateMonitor: CallStateMonitor,
    private val companionLinkManager: CompanionLinkManager,
) : ViewModel4(dispatcherProvider) {

    private val targetProfileId = MutableStateFlow<ProfileId?>(null)
    private var initialized = false

    fun initialize(profileId: ProfileId) {
        if (initialized && targetProfileId.value == profileId) return
        initialized = true
        targetProfileId.value = profileId
    }

    private val updateTicker = channelFlow<Unit> {
        while (isActive) {
            trySend(Unit)
            delay(3000)
        }
    }

    private val isForceConnecting = MutableStateFlow(false)

    sealed interface Event {
        data object OpenBluetoothSettings : Event
        data class SendFailed(val command: AapCommand, val message: String?) : Event
        data object SystemRenameUnavailable : Event
        data object OffModeRejectedByDevice : Event
        data object AncModeNotConfirmedByDevice : Event
        data object DynamicEndOfChargeRejectedByDevice : Event
        data object CompanionLinkFailed : Event
    }

    val events = SingleEventFlow<Event>()
    val requestCompanionLinkEvent = SingleEventFlow<LinkRequest.Consent>()
    @Volatile private var pendingLinkRequestId: Long? = null

    init {
        launch {
            companionLinkManager.linkFailures.collect { failure ->
                if (failure.requestId == pendingLinkRequestId) events.tryEmit(Event.CompanionLinkFailed)
            }
        }
        launch {
            aapManager.offRejectedEvents.collect { address ->
                if (address == currentAddress()) {
                    events.tryEmit(Event.OffModeRejectedByDevice)
                }
            }
        }
        launch {
            aapManager.settingRejectedEvents.collect { (address, command) ->
                if (address != currentAddress()) return@collect
                when (command) {
                    is AapCommand.SetDynamicEndOfCharge ->
                        events.tryEmit(Event.DynamicEndOfChargeRejectedByDevice)
                    // OFF has its own, more specific message via offRejectedEvents.
                    is AapCommand.SetAncMode -> if (command.mode != AapSetting.AncMode.Value.OFF) {
                        events.tryEmit(Event.AncModeNotConfirmedByDevice)
                    }
                    else -> Unit
                }
            }
        }
    }

    val state = targetProfileId.flatMapLatest { profileId ->
        if (profileId == null) return@flatMapLatest flowOf(State(device = null))
        combine(
            updateTicker,
            deviceForProfile(profileId),
            upgradeRepo.upgradeInfo,
            isForceConnecting,
            // The Bluetooth profile lookups can be slow to produce their first value.
            // Seed this branch so the screen can render immediately after navigation.
            bluetoothManager.connectedDevices.onStart { emit(emptyList()) },
            monitorModeResolver.effectiveMode,
            profilesRepo.profiles,
            nudgeCapabilityStore.availability,
            drainStore.profiles,
        ) { args ->
            val device = args[1] as PodDevice?
            val upgrade = args[2] as UpgradeRepo.Info
            val forcing = args[3] as Boolean

            @Suppress("UNCHECKED_CAST")
            val connectedDevices = args[4] as Collection<eu.darken.capod.common.bluetooth.BluetoothDevice2>
            val monitorMode = args[5] as MonitorMode

            @Suppress("UNCHECKED_CAST")
            val profiles = args[6] as List<eu.darken.capod.profiles.core.DeviceProfile>
            val nudgeAvailability = args[7] as NudgeAvailability

            @Suppress("UNCHECKED_CAST")
            val drainProfiles = args[8] as Map<ProfileId, DrainProfile>
            val appleProfile = profiles.filterIsInstance<AppleDeviceProfile>()
                .firstOrNull { it.id == profileId }
            // What's locked matches what runs.
            val proFeatures = upgrade.isPro
            val stemActions = appleProfile?.stemActions?.inEffect(proFeatures)
            val connectedAddresses = connectedDevices.map { it.address }.toSet()
            val systemBtName = device?.address?.let { addr ->
                try {
                    bluetoothManager.bondedDevices().first().firstOrNull { it.address == addr }?.name
                } catch (_: Exception) {
                    null
                }
            }
            val now = timeSource.now()
            // The runtime figure rides on the same learned data as the estimate — the per-device
            // toggle governs both.
            val batteryHealth = device
                ?.takeIf { appleProfile?.batteryEstimateEnabled ?: true }
                ?.let { BatteryHealth.estimate(drainProfiles[profileId], it.model, now) }
            State(
                device = device,
                now = now,
                isPro = proFeatures,
                isNudgeAvailable = nudgeAvailability != NudgeAvailability.BROKEN,
                isForceConnecting = forcing,
                isClassicallyConnected = device?.address?.let { it in connectedAddresses } == true,
                monitorMode = monitorMode,
                systemBluetoothName = systemBtName,
                hasCustomLongPressStemAction = stemActions?.let {
                    (it.leftLong !is StemAction.None && it.leftLong !is StemAction.CycleAnc) ||
                        (it.rightLong !is StemAction.None && it.rightLong !is StemAction.CycleAnc)
                } == true,
                batteryEstimateEnabled = appleProfile?.batteryEstimateEnabled ?: true,
                isHeadGesturesSupported = callStateMonitor.isSupported &&
                    device?.model?.features?.hasHeadGestures == true,
                batteryHealth = batteryHealth,
                batteryRuntimeWarning = batteryHealth?.lowestPromotable
                    ?.takeIf { it.reading.percent <= BatteryHealth.LOW_RUNTIME_PERCENT },
                // A model with a rating WILL eventually produce a runtime figure — surface the
                // feature as "still determining" until the listening sessions accumulate. Without
                // a paired device the listening gate can never open, so no promise is made.
                batteryHealthPending = device != null &&
                    (appleProfile?.batteryEstimateEnabled ?: true) &&
                    device.model.batterySpec != null &&
                    device.hasSelectedPairedDevice,
            )
        }.combine(
            combine(
                companionLinkManager.missingLinks,
                companionLinkManager.linkedAddresses,
                profilesRepo.profiles,
            ) { missing, linked, profiles -> Triple(missing, linked, profiles) }
        ) { state, (missing, linked, profiles) ->
            val prompt = missing.firstOrNull { it.profile.id == profileId }
            val address = profiles.firstOrNull { it.id == profileId }?.address
            state.copy(
                needsCompanionLink = prompt != null,
                companionLinkRequiredForVolume = prompt?.requiredForVolume == true,
                isCompanionLinked = address != null && linked?.contains(address.uppercase()) == true,
            )
        }
    }.asLiveState()

    /**
     * Returns the [PodDevice] for [profileId] reactively. Falls back to a synthesized bare
     * device when the profile exists but isn't currently visible (no BLE / cache / AAP),
     * so the Reactions section can still be edited for pristine profiles.
     */
    private fun deviceForProfile(profileId: ProfileId): kotlinx.coroutines.flow.Flow<PodDevice?> =
        deviceMonitor.devices.flatMapLatest { devices ->
            val live = devices.firstOrNull { it.profileId == profileId }
            flow<PodDevice?> { emit(live ?: deviceMonitor.getDeviceForProfile(profileId)) }
        }

    data class State(
        val device: PodDevice?,
        val now: Instant = SystemTimeSource.now(),
        val isPro: Boolean = false,
        val isNudgeAvailable: Boolean = true,
        val isForceConnecting: Boolean = false,
        val isClassicallyConnected: Boolean = false,
        val monitorMode: MonitorMode = MonitorMode.AUTOMATIC,
        val systemBluetoothName: String? = null,
        val hasCustomLongPressStemAction: Boolean = false,
        val batteryEstimateEnabled: Boolean = true,
        /** Model is on the head-gesture list and the phone can observe and answer calls. */
        val isHeadGesturesSupported: Boolean = false,
        /** Derived per-pod share of the rated listening time (1..100 each), or null when there
         * isn't enough learned data. */
        val batteryHealth: BatteryHealth.PerPod? = null,
        /** The worst pod whose runtime has dropped to [BatteryHealth.LOW_RUNTIME_PERCENT] or below
         * on enough recent evidence to warn about — drives the warning banner. */
        val batteryRuntimeWarning: BatteryHealth.SlotReading? = null,
        /** True when a runtime figure CAN be derived for this device (rated model, feature on) —
         * shows the "still determining" placeholder while [batteryHealth] is null. */
        val batteryHealthPending: Boolean = false,
        /** The profile's device is not linked through CompanionDeviceManager yet. */
        val needsCompanionLink: Boolean = false,
        /** On this Android version, the profile's mute or "Lower volume" only work while linked. */
        val companionLinkRequiredForVolume: Boolean = false,
        val isCompanionLinked: Boolean = false,
    ) {
        val reactions: ReactionConfig get() = device?.reactions ?: ReactionConfig()

        /** Null when there is no device or the profile has no paired device to connect to. */
        val connectionStatus: ConnectionStatus?
            get() {
                val device = device?.takeIf { it.hasSelectedPairedDevice } ?: return null
                return when {
                    device.isAapReady -> ConnectionStatus.DIRECTLY_CONNECTED
                    // HANDSHAKING is the earliest session state that reaches the UI.
                    device.aap?.connectionState == AapPodState.ConnectionState.HANDSHAKING -> ConnectionStatus.CONNECTING
                    isClassicallyConnected -> ConnectionStatus.CONNECTED
                    device.ble != null -> ConnectionStatus.NEARBY
                    else -> ConnectionStatus.NOT_NEARBY
                }
            }

        /** Device info is only cached from an AAP session, so cached info for this address means one worked before. */
        val hadAapSessionBefore: Boolean
            get() {
                val cached = device?.cached ?: return false
                return cached.deviceInfo != null && cached.address != null && cached.address == device.address
            }

        /** Sections this model offers that stay hidden until the AAP session is ready, while connected without it. */
        val missingAapSections: List<AapSection>
            get() {
                val status = connectionStatus
                if (status != ConnectionStatus.CONNECTED && status != ConnectionStatus.CONNECTING) return emptyList()
                val features = device?.model?.features ?: return emptyList()
                return buildList {
                    if (features.hasAncControl) add(AapSection.NOISE_CONTROL)
                    if (features.hasPersonalizedVolume || features.hasToneVolume || features.hasMicrophoneMode ||
                        features.hasCustomEq
                    ) {
                        add(AapSection.SOUND)
                    }
                    if (features.hasStemConfig || features.hasEndCallMuteMic || features.hasPressSpeed ||
                        features.hasPressHoldDuration || features.hasVolumeSwipe || features.hasVolumeSwipeLength
                    ) {
                        add(AapSection.CONTROLS)
                    }
                }
            }
    }

    enum class ConnectionStatus { NOT_NEARBY, NEARBY, CONNECTING, CONNECTED, DIRECTLY_CONNECTED }

    enum class AapSection { NOISE_CONTROL, SOUND, CONTROLS }

    fun linkCompanion() = launch {
        val profileId = targetProfileId.value ?: return@launch
        val address = profilesRepo.profiles.first().firstOrNull { it.id == profileId }?.address ?: return@launch
        log(TAG, INFO) { "linkCompanion($profileId)" }
        when (val request = companionLinkManager.link(address)) {
            is LinkRequest.Consent -> {
                pendingLinkRequestId = request.requestId
                requestCompanionLinkEvent.tryEmit(request)
            }
            LinkRequest.Failed -> events.tryEmit(Event.CompanionLinkFailed)
            LinkRequest.Busy, LinkRequest.Cancelled -> Unit
        }
    }

    fun refreshCompanionLinks() {
        companionLinkManager.refresh()
    }

    fun isCompanionLinkCurrent(consent: LinkRequest.Consent): Boolean =
        companionLinkManager.isLinkActive(consent.requestId)

    fun onCompanionLinkResult(launchFailed: Boolean) {
        if (launchFailed) events.tryEmit(Event.CompanionLinkFailed)
        val requestId = pendingLinkRequestId
        if (requestId != null) companionLinkManager.finishLink(requestId) else companionLinkManager.refresh()
    }

    private suspend fun currentAddress(): String? {
        val profileId = targetProfileId.value ?: return null
        return deviceMonitor.getDeviceForProfile(profileId)?.address
    }

    fun forceConnect() = launch {
        if (!isForceConnecting.compareAndSet(expect = false, update = true)) {
            log(TAG) { "forceConnect already in progress" }
            return@launch
        }
        try {
            val address = currentAddress() ?: run {
                events.tryEmit(Event.OpenBluetoothSettings)
                return@launch
            }
            val bonded = try {
                bluetoothManager.bondedDevices().first().firstOrNull { it.address == address }
            } catch (e: Exception) {
                log(TAG, WARN) { "bondedDevices() failed: ${e.message}" }
                null
            }
            if (bonded == null) {
                log(TAG, WARN) { "No bonded device for $address — opening Bluetooth settings" }
                events.tryEmit(Event.OpenBluetoothSettings)
                return@launch
            }
            if (nudgeCapabilityStore.availability.value == NudgeAvailability.BROKEN) {
                events.tryEmit(Event.OpenBluetoothSettings)
                return@launch
            }
            val result = try {
                bluetoothManager.nudgeConnection(bonded)
            } catch (e: Exception) {
                log(TAG, WARN) { "nudgeConnection threw: ${e.message}" }
                NudgeAttemptResult.Rejected
            }
            log(TAG, INFO) { "nudgeConnection($bonded) result=$result" }
            nudgeCapabilityStore.record(result)
            if (result != NudgeAttemptResult.Accepted) {
                events.tryEmit(Event.OpenBluetoothSettings)
            }
        } finally {
            isForceConnecting.value = false
        }
    }

    private suspend fun sendInternal(command: AapCommand): Boolean {
        val address = currentAddress() ?: return false
        return try {
            aapManager.sendCommand(address, command)
            log(TAG, INFO) { "Sent $command to $address" }
            true
        } catch (e: Exception) {
            log(TAG, WARN) { "Failed to send $command: ${e.message}" }
            events.emit(Event.SendFailed(command, e.message))
            false
        }
    }

    private fun send(command: AapCommand) {
        launch { sendInternal(command) }
    }

    private fun sendProGated(command: AapCommand) = launch {
        if (upgradeRepo.hasProAccess()) {
            sendInternal(command)
        } else {
            navTo(Nav.Main.Upgrade())
        }
    }

    fun setAncMode(mode: AapSetting.AncMode.Value) = send(AapCommand.SetAncMode(mode))

    fun setConversationalAwareness(enabled: Boolean) = send(AapCommand.SetConversationalAwareness(enabled))

    fun setNcWithOneAirPod(enabled: Boolean) = send(AapCommand.SetNcWithOneAirPod(enabled))

    fun setPersonalizedVolume(enabled: Boolean) = send(AapCommand.SetPersonalizedVolume(enabled))

    fun setToneVolume(level: Int) = sendProGated(AapCommand.SetToneVolume(level))

    fun setAdaptiveAudioNoise(level: Int) = send(AapCommand.SetAdaptiveAudioNoise(level))

    fun setVolumeSwipe(enabled: Boolean) = send(AapCommand.SetVolumeSwipe(enabled))

    fun setVolumeSwipeLength(value: AapSetting.VolumeSwipeLength.Value) = send(AapCommand.SetVolumeSwipeLength(value))

    fun setMicrophoneMode(mode: AapSetting.MicrophoneMode.Mode) = sendProGated(AapCommand.SetMicrophoneMode(mode))

    fun setEarDetectionEnabled(enabled: Boolean) = send(AapCommand.SetEarDetectionEnabled(enabled))

    fun setListeningModeCycle(modeMask: Int) = sendProGated(AapCommand.SetListeningModeCycle(modeMask))

    fun setAllowOffOption(enabled: Boolean) = launch {
        if (!upgradeRepo.hasProAccess()) {
            navTo(Nav.Main.Upgrade())
            return@launch
        }
        if (enabled) {
            sendInternal(AapCommand.SetAllowOffOption(enabled = true))
        } else {
            val profileId = targetProfileId.value
            val currentMask = profileId
                ?.let { deviceMonitor.getDeviceForProfile(it) }
                ?.resolvedAncCycleMask
                ?: DEFAULT_CYCLE_MASK_WITH_OFF
            // Always send the cycle-mask update first — local state can diverge from the
            // device's actual mask since 0x1A is never echoed. Stripping OFF unconditionally
            // keeps the stem cycle consistent with the disabled capability.
            val withoutOff = currentMask and OFF_BIT.inv()
            // The cycle needs two modes; noise cancellation and transparency are what the AirPods fall back to.
            val newMask = if (Integer.bitCount(withoutOff) < 2) withoutOff or NC_BIT or TRANSPARENCY_BIT else withoutOff
            sendInternal(AapCommand.SetListeningModeCycle(newMask))
            sendInternal(AapCommand.SetAllowOffOption(enabled = false))
        }
    }

    fun setSleepDetection(enabled: Boolean) = launch {
        log(TAG, INFO) { "setSleepDetection($enabled)" }
        if (!upgradeRepo.hasProAccess()) {
            navTo(Nav.Main.Upgrade())
            return@launch
        }
        sendInternal(AapCommand.SetSleepDetection(enabled))
    }

    fun setDynamicEndOfCharge(enabled: Boolean) = send(AapCommand.SetDynamicEndOfCharge(enabled))

    fun setDeviceName(name: String) = launch {
        val address = currentAddress() ?: return@launch
        try {
            aapManager.sendCommand(address, AapCommand.SetDeviceName(name))
            log(TAG, INFO) { "Sent SetDeviceName to $address" }
        } catch (e: Exception) {
            log(TAG, WARN) { "Failed to send SetDeviceName: ${e.message}" }
            events.emit(Event.SendFailed(AapCommand.SetDeviceName(name), e.message))
        }

        val bonded = try {
            bluetoothManager.bondedDevices().first().firstOrNull { it.address == address }
        } catch (e: Exception) {
            log(TAG, WARN) { "bondedDevices() failed while renaming: ${e.message}" }
            null
        }
        val aliasOk = bonded?.let { bluetoothManager.setDeviceAlias(it, name) } ?: false
        if (!aliasOk) {
            log(
                TAG,
                WARN
            ) { "System bond alias rename failed for $address — user must rename in system settings or re-pair" }
            events.emit(Event.SystemRenameUnavailable)
        }
    }

    // ── Reaction toggles (per-profile) ───────────────────────────────────────

    private suspend fun updateProfileNow(transform: (AppleDeviceProfile) -> AppleDeviceProfile) {
        val profileId = targetProfileId.value ?: return
        try {
            profilesRepo.updateAppleProfile(profileId, transform)
        } catch (e: Exception) {
            log(TAG, WARN) { "Failed to update profile $profileId: ${e.message}" }
            errorEvents.emit(e)
        }
    }

    /** Opens the upgrade and returns false without Pro, so a stale control can't change a stored Pro setting. */
    private suspend fun requirePro(): Boolean {
        if (upgradeRepo.hasProAccess()) return true
        navTo(Nav.Main.Upgrade())
        return false
    }

    private fun proGatedReaction(transform: (AppleDeviceProfile) -> AppleDeviceProfile) = launch {
        // Pro in both directions: without it the stored value stays as it is.
        if (!upgradeRepo.hasProAccess()) {
            navTo(Nav.Main.Upgrade())
            return@launch
        }
        updateProfileNow(transform)
    }

    fun setOnePodMode(enabled: Boolean) {
        log(TAG, INFO) { "setOnePodMode($enabled)" }
        launch {
            updateProfileNow { it.copy(onePodMode = enabled) }
        }
    }

    fun setAutoPlay(enabled: Boolean) = launch {
        log(TAG, INFO) { "setAutoPlay($enabled)" }
        if (!upgradeRepo.hasProAccess()) {
            navTo(Nav.Main.Upgrade())
            return@launch
        }
        updateProfileNow { it.copy(autoPlay = enabled) }
        syncEarDetection(autoPlay = enabled)
    }

    fun setAutoPause(enabled: Boolean) = launch {
        log(TAG, INFO) { "setAutoPause($enabled)" }
        if (!upgradeRepo.hasProAccess()) {
            navTo(Nav.Main.Upgrade())
            return@launch
        }
        updateProfileNow { it.copy(autoPause = enabled) }
        syncEarDetection(autoPause = enabled)
    }

    fun setStartMusicOnWear(enabled: Boolean) = launch {
        log(TAG, INFO) { "setStartMusicOnWear($enabled)" }
        if (!upgradeRepo.hasProAccess()) {
            navTo(Nav.Main.Upgrade())
            return@launch
        }
        updateProfileNow { it.copy(startMusicOnWear = enabled) }
    }

    /**
     * Disables the device-side Automatic Ear Detection setting when the user turns off the last of
     * auto-play / auto-pause while AAP is ready. Turning it on is
     * [eu.darken.capod.monitor.core.aap.EarDetectionSender]'s job.
     */
    private suspend fun syncEarDetection(autoPlay: Boolean? = null, autoPause: Boolean? = null) {
        if (autoPlay == true || autoPause == true) return
        val profileId = targetProfileId.value ?: return
        val device = deviceMonitor.getDeviceForProfile(profileId) ?: return
        if (device.model?.features?.hasEarDetectionToggle != true) return
        if (!device.isAapReady) return
        val profile = profilesRepo.currentProfiles()
            .filterIsInstance<AppleDeviceProfile>()
            .firstOrNull { it.id == profileId } ?: return
        if (profile.autoPlay || profile.autoPause) return
        sendInternal(AapCommand.SetEarDetectionEnabled(false))
    }

    fun setAutoConnect(enabled: Boolean) = launch {
        log(TAG, INFO) { "setAutoConnect($enabled)" }
        updateProfileNow { it.copy(autoConnect = enabled) }
    }

    fun setAutoConnectCondition(condition: AutoConnectCondition) = launch {
        log(TAG, INFO) { "setAutoConnectCondition($condition)" }
        updateProfileNow { it.copy(autoConnectCondition = condition) }
    }

    fun setShowPopUpOnCaseOpen(enabled: Boolean) {
        log(TAG, INFO) { "setShowPopUpOnCaseOpen($enabled)" }
        proGatedReaction { it.copy(showPopUpOnCaseOpen = enabled) }
    }

    fun setShowPopUpOnConnection(enabled: Boolean) {
        log(TAG, INFO) { "setShowPopUpOnConnection($enabled)" }
        proGatedReaction { it.copy(showPopUpOnConnection = enabled) }
    }

    fun setHeadGestures(enabled: Boolean) {
        log(TAG, INFO) { "setHeadGestures($enabled)" }
        proGatedReaction { it.copy(headGestures = enabled) }
    }

    fun setNotifyWhenCharged(enabled: Boolean) {
        log(TAG, INFO) { "setNotifyWhenCharged($enabled)" }
        proGatedReaction { it.copy(notifyWhenCharged = enabled) }
    }

    fun setChargedSlotScope(scope: ChargedSlotScope) = launch {
        log(TAG, INFO) { "setChargedSlotScope($scope)" }
        if (!requirePro()) return@launch
        updateProfileNow { it.copy(chargedSlotScope = scope) }
    }

    fun setChargedThreshold(percent: Int) = launch {
        log(TAG, INFO) { "setChargedThreshold($percent)" }
        if (!requirePro()) return@launch
        val snapped = (percent.toFloat() / ReactionConfig.CHARGED_THRESHOLD_STEP)
            .let { Math.round(it) * ReactionConfig.CHARGED_THRESHOLD_STEP }
            .coerceIn(ReactionConfig.MIN_CHARGED_THRESHOLD, ReactionConfig.MAX_CHARGED_THRESHOLD)
        updateProfileNow { it.copy(chargedThreshold = snapped) }
    }

    fun setNotifyWhenCaseLow(enabled: Boolean) {
        log(TAG, INFO) { "setNotifyWhenCaseLow($enabled)" }
        proGatedReaction { it.copy(notifyWhenCaseLow = enabled) }
    }

    fun setCaseLowThreshold(percent: Int) = launch {
        log(TAG, INFO) { "setCaseLowThreshold($percent)" }
        if (!requirePro()) return@launch
        val snapped = (percent.toFloat() / ReactionConfig.CASE_LOW_THRESHOLD_STEP)
            .let { Math.round(it) * ReactionConfig.CASE_LOW_THRESHOLD_STEP }
            .coerceIn(ReactionConfig.MIN_CASE_LOW_THRESHOLD, ReactionConfig.MAX_CASE_LOW_THRESHOLD)
        updateProfileNow { it.copy(caseLowThreshold = snapped) }
    }

    fun setConversationAction(action: ConversationAction) = launch {
        log(TAG, INFO) { "setConversationAction($action)" }
        // The action picker is only shown while Conversation Awareness is already enabled (the pod
        // emits no speaking frames otherwise), so no need to auto-enable it here.
        if (!upgradeRepo.hasProAccess()) {
            navTo(Nav.Main.Upgrade())
            return@launch
        }
        updateProfileNow { it.copy(conversationAction = action) }
    }

    fun setConversationVolumeReduction(percent: Int) = launch {
        log(TAG, INFO) { "setConversationVolumeReduction($percent)" }
        if (!requirePro()) return@launch
        updateProfileNow { it.copy(conversationVolumeReduction = percent) }
    }

    // ── Battery estimate (per-profile) ───────────────────────────────────────

    fun setBatteryEstimateEnabled(enabled: Boolean) = launch {
        log(TAG, INFO) { "setBatteryEstimateEnabled($enabled)" }
        updateProfileNow { it.copy(batteryEstimateEnabled = enabled) }
    }

    fun resetBatteryEstimate() = launch {
        val profileId = targetProfileId.value ?: return@launch
        log(TAG, INFO) { "resetBatteryEstimate($profileId)" }
        batteryEstimator.reset(profileId)
    }


    fun navToPressControls() = launch {
        log(TAG, INFO) { "navToPressControls()" }
        val profileId = targetProfileId.value ?: return@launch
        val device = deviceMonitor.getDeviceForProfile(profileId)
        if (device?.isAapReady != true) {
            log(TAG, INFO) { "navToPressControls(): aborted, device not AAP-ready" }
            return@launch
        }
        navTo(Nav.Main.PressControls(profileId = profileId))
    }

    fun navToEqualizer() = launch {
        log(TAG, INFO) { "navToEqualizer()" }
        val profileId = targetProfileId.value ?: return@launch
        val device = deviceMonitor.getDeviceForProfile(profileId)
        if (device?.isAapReady != true) {
            log(TAG, INFO) { "navToEqualizer(): aborted, device not AAP-ready" }
            return@launch
        }
        navTo(Nav.Main.Equalizer(profileId = profileId))
    }

    fun navToEditProfile() = launch {
        log(TAG, INFO) { "navToEditProfile()" }
        val profileId = targetProfileId.value ?: return@launch
        navTo(Nav.Main.DeviceProfileCreation(profileId = profileId))
    }

    fun launchUpgrade() = launch {
        log(TAG, INFO) { "launchUpgrade()" }
        if (!upgradeRepo.hasProAccess()) navTo(Nav.Main.Upgrade())
    }

    fun openIssueTracker() {
        webpageTool.open("https://github.com/d4rken-org/capod/issues")
    }

    fun openAapCompatibilityTracker() {
        webpageTool.open(AAP_COMPATIBILITY_URL)
    }

    companion object {
        /** Which phones support the direct connection. */
        const val AAP_COMPATIBILITY_URL = "https://github.com/d4rken-org/capod/issues/538"

        private val TAG = logTag("DeviceSettings", "VM")
        private const val OFF_BIT = 0x01
        private const val NC_BIT = 0x02
        private const val TRANSPARENCY_BIT = 0x04

        // Apple's factory-default listening-mode cycle mask: ON | TRANSPARENCY | ADAPTIVE.
        // Used as a conservative fallback when disabling Allow Off and we don't have a
        // live/persisted mask to mutate.
        private const val DEFAULT_CYCLE_MASK_WITH_OFF = 0x0F
    }
}
