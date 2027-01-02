package eu.darken.capod.main.ui.overview

import android.app.Activity
import dagger.hilt.android.lifecycle.HiltViewModel
import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.datastore.value
import eu.darken.capod.common.debug.Bugs
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.SingleEventFlow
import eu.darken.capod.common.flow.combine
import eu.darken.capod.common.flow.throttleLatest
import eu.darken.capod.common.navigation.Nav
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.common.review.ReviewTool
import eu.darken.capod.common.uix.ViewModel4
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.main.core.GeneralSettings
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.main.core.PermissionTool
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.MonitorModeResolver
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.battery.BatteryEstimate
import eu.darken.capod.monitor.core.battery.BatteryEstimator
import eu.darken.capod.monitor.core.battery.estimateFor
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.CompanionLinkPrompt
import eu.darken.capod.monitor.core.companion.LinkRequest
import eu.darken.capod.monitor.core.companion.canLink
import eu.darken.capod.monitor.core.podDeviceTierComparator
import eu.darken.capod.monitor.core.worker.MonitorControl
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ProfileId
import eu.darken.capod.profiles.core.toReactionConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine as combineFlows
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class OverviewViewModel @Inject constructor(
    dispatcherProvider: DispatcherProvider,
    private val monitorControl: MonitorControl,
    private val deviceMonitor: DeviceMonitor,
    private val permissionTool: PermissionTool,
    private val generalSettings: GeneralSettings,
    private val upgradeRepo: UpgradeRepo,
    private val bluetoothManager: BluetoothManager2,
    private val profilesRepo: DeviceProfilesRepo,
    private val aapManager: AapConnectionManager,
    private val monitorModeResolver: MonitorModeResolver,
    private val batteryEstimator: BatteryEstimator,
    private val timeSource: TimeSource,
    private val reviewTool: ReviewTool,
    private val companionLinkManager: CompanionLinkManager,
) : ViewModel4(dispatcherProvider) {

    val requestPermissionEvent = SingleEventFlow<PermissionCardItem>()
    val requestCompanionLinkEvent = SingleEventFlow<LinkRequest.Consent>()
    @Volatile private var pendingLinkRequestId: Long? = null

    sealed interface Event {
        data object OffModeRejectedByDevice : Event
        data object AncModeNotConfirmedByDevice : Event
        data object CompanionLinkFailed : Event
    }

    val events = SingleEventFlow<Event>()

    init {
        launch {
            companionLinkManager.linkFailures.collect { failure ->
                if (failure.requestId == pendingLinkRequestId) events.tryEmit(Event.CompanionLinkFailed)
            }
        }
        launch {
            aapManager.offRejectedEvents.collect {
                events.tryEmit(Event.OffModeRejectedByDevice)
            }
        }
        launch {
            // OFF has its own, more specific message via offRejectedEvents.
            aapManager.settingRejectedEvents.collect { (_, command) ->
                if (command is AapCommand.SetAncMode && command.mode != AapSetting.AncMode.Value.OFF) {
                    events.tryEmit(Event.AncModeNotConfirmedByDevice)
                }
            }
        }
    }

    private val permanentlyDenied = MutableStateFlow<Set<Permission>>(emptySet())
    @Volatile private var lastMissingPermissions: Set<Permission> = emptySet()
    private val showUnmatchedDevices = MutableStateFlow(false)
    private val userExpansionOverrides = MutableStateFlow<Set<String>>(emptySet())

    private data class OverviewUiSettings(
        val reactionsHintDismissed: Boolean,
        val hideUnmatchedDevices: Boolean,
        val hideEqualizerWhileOff: Boolean,
        val showTroubleshootSuggestion: Boolean,
        val batteryEstimates: Map<String, BatteryEstimate>,
        val effectiveMode: MonitorMode,
        val reviewState: ReviewTool.State,
        val companionLinkPrompts: List<CompanionLinkPrompt>,
    )

    /**
     * True when a profile is connected to the system (audio) but CAPod has *no* live data for any
     * device — the classic "broadcasts are being dropped by the ROM" symptom (e.g. some HyperOS
     * phones, see #603). Surfaced as a hint pointing at the Troubleshooter, which can probe and
     * persist a working compatibility combo. Debounced so it doesn't flash during the brief window
     * between an audio connection and the first BLE broadcast. Suppressed whenever any pod is live,
     * so it never claims "no data" while data is visibly arriving (incl. the #603 duplicate state).
     */
    private val troubleshootSuggestion = combineFlows(
        profilesRepo.profiles,
        bluetoothManager.connectedDevices.onStart { emit(emptyList()) },
        deviceMonitor.devices,
        permissionTool.missingScanPermissions,
    ) { profiles, connectedDevices, devices, missingScanPermissions ->
        val connectedAddresses = connectedDevices.mapTo(mutableSetOf()) { it.address }
        val anyProfileConnected = profiles.any { it.address != null && it.address in connectedAddresses }
        val anyLivePod = devices.any { it.isLive }
        missingScanPermissions.isEmpty() && anyProfileConnected && !anyLivePod
    }
        .distinctUntilChanged()
        .flatMapLatest { conditionMet ->
            if (conditionMet) flow {
                delay(TROUBLESHOOT_SUGGESTION_DELAY_MS)
                emit(true)
            } else flowOf(false)
        }
        .onStart { emit(false) }
        .distinctUntilChanged()

    /** A prompt the user dismissed stays hidden, unless the profile's volume features need the link. */
    private val companionLinkPrompts = combineFlows(
        companionLinkManager.missingLinks,
        generalSettings.companionLinkDismissedProfiles.flow,
    ) { prompts, dismissed ->
        prompts.filter { it.requiredForVolume || it.profile.id !in dismissed }
    }

    private val overviewUiSettings = combine(
        generalSettings.reactionsHintDismissed.flow,
        generalSettings.hideUnmatchedDevices.flow,
        generalSettings.hideEqualizerWhileOff.flow,
        troubleshootSuggestion,
        batteryEstimator.estimates,
        monitorModeResolver.effectiveMode,
        // The review prompt is a nice-to-have: a failing review backend must never take the whole
        // overview down with it, so it falls back to "don't ask".
        reviewTool.state.catch { emit(ReviewTool.State()) },
        companionLinkPrompts,
    ) { reactionsHintDismissed, hideUnmatched, hideEqualizerWhileOff, showTroubleshootSuggestion, batteryEstimates,
        effectiveMode, reviewState, companionLinkPrompts ->
        OverviewUiSettings(
            reactionsHintDismissed = reactionsHintDismissed,
            hideUnmatchedDevices = hideUnmatched,
            hideEqualizerWhileOff = hideEqualizerWhileOff,
            showTroubleshootSuggestion = showTroubleshootSuggestion,
            batteryEstimates = batteryEstimates,
            effectiveMode = effectiveMode,
            reviewState = reviewState,
            companionLinkPrompts = companionLinkPrompts,
        )
    }

    init {
        // When the persistent "hide unmatched" setting is enabled, reset the in-session expand
        // toggle so the section reappears collapsed if the user later disables the setting.
        launch {
            generalSettings.hideUnmatchedDevices.flow
                .filter { it }
                .collect { showUnmatchedDevices.value = false }
        }
    }

    val workerAutolaunch = combine(
        permissionTool.missingScanPermissions,
        monitorModeResolver.effectiveMode,
        // BluetoothManager2.connectedDevices is gated by slow Bluetooth profile lookups. Without
        // an onStart seed the combine wouldn't fire until those lookups produce a value, so ALWAYS mode
        // would silently delay autolaunch until the first connected-device emission.
        bluetoothManager.connectedDevices
            .onStart { emit(emptyList()) }
            .map { it.isNotEmpty() }
            .distinctUntilChanged(),
    ) { missing, mode, anyConnected -> Triple(missing, mode, anyConnected) }
        .distinctUntilChanged()
        .onEach { (missing, mode, anyConnected) ->
            if (missing.isNotEmpty()) {
                log(TAG) { "Missing scan permissions: $missing" }
                return@onEach
            }
            val shouldStart = when (mode) {
                MonitorMode.MANUAL -> false
                MonitorMode.AUTOMATIC -> anyConnected
                MonitorMode.ALWAYS -> true
            }
            if (shouldStart) {
                log(TAG) { "Starting monitor (mode=$mode)" }
                monitorControl.startMonitor()
            }
        }
        .asLiveState()

    private val updateTicker = channelFlow<Unit> {
        while (isActive) {
            trySend(Unit)
            delay(3000)
        }
    }

    private val pods = permissionTool.missingScanPermissions
        .flatMapLatest { permissions ->
            if (permissions.isNotEmpty()) {
                return@flatMapLatest flowOf(emptyList())
            }
            deviceMonitor.devices
        }
        .catch { errorEvents.emitBlocking(it) }
        .throttleLatest(1000)

    private val missingPermissions = combine(
        permissionTool.missingPermissions.onEach { missing ->
            lastMissingPermissions = missing
            // A permission granted elsewhere (app settings) loses its refusal, so a later revoke starts fresh.
            permanentlyDenied.update { it intersect missing }
        },
        profilesRepo.profiles,
        companionLinkManager.linkedAddresses,
        permanentlyDenied,
    ) { missing, profiles, linked, denied ->
        val shown = if (Permission.IGNORE_BATTERY_OPTIMIZATION in missing && isBatteryCardCoveredByLink(profiles, linked)) {
            missing - Permission.IGNORE_BATTERY_OPTIMIZATION
        } else {
            missing
        }
        shown to (denied intersect shown)
    }

    val state = combine(
        updateTicker,
        missingPermissions,
        pods,
        Bugs.isDebug,
        bluetoothManager.isBluetoothEnabled,
        profilesRepo.profiles,
        upgradeRepo.upgradeInfo,
        showUnmatchedDevices,
        userExpansionOverrides,
        overviewUiSettings,
        profilesRepo.hadLegacyReactionData,
    ) { _, (permissions, deniedPermissions), devices, isDebug, isBluetoothEnabled, profiles, upgradeInfo, showUnmatched, expandedIds, uiSettings, hadLegacyReactionData ->
        // Prune stale overrides (profiles that no longer exist)
        val currentProfileIds = profiles.map { it.id }.toSet()
        val prunedExpandedIds = expandedIds.filter { it in currentProfileIds }.toSet()

        val state = State(
            now = timeSource.now(),
            permissions = permissions,
            permanentlyDenied = deniedPermissions,
            devices = devices,
            isDebug = isDebug,
            isBluetoothEnabled = isBluetoothEnabled,
            effectiveMode = uiSettings.effectiveMode,
            profiles = profiles,
            upgradeInfo = upgradeInfo,
            showUnmatchedDevices = showUnmatched,
            userExpandedIds = prunedExpandedIds,
            showReactionsHint = hadLegacyReactionData && !uiSettings.reactionsHintDismissed,
            hideUnmatchedDevices = uiSettings.hideUnmatchedDevices,
            hideEqualizerWhileOff = uiSettings.hideEqualizerWhileOff,
            showTroubleshootSuggestion = uiSettings.showTroubleshootSuggestion,
            batteryEstimates = uiSettings.batteryEstimates,
            companionLinkPrompts = uiSettings.companionLinkPrompts,
        )

        // Asking for a review is the lowest priority thing the overview can say: it only appears on
        // an otherwise quiet screen, never stacked on top of something the user has to act on.
        val showReviewCard = uiSettings.reviewState.shouldAskForReview && !state.hasHigherPriorityCard
        if (uiSettings.reviewState.shouldAskForReview && !showReviewCard) {
            log(TAG) { "Could show review card but higher priority cards are currently being shown" }
        }

        state.copy(showReviewCard = showReviewCard)
    }.asLiveState()

    enum class BluetoothIconState { HIDDEN, DISABLED, NEARBY, CONNECTED }

    enum class MonitoringStatus { HIDDEN, SEARCHING, BACKGROUND_OFF }

    data class State(
        val now: Instant,
        val permissions: Set<Permission>,
        val devices: List<PodDevice>,
        val isDebug: Boolean,
        val isBluetoothEnabled: Boolean,
        val effectiveMode: MonitorMode,
        val profiles: List<DeviceProfile>,
        val upgradeInfo: UpgradeRepo.Info,
        val showUnmatchedDevices: Boolean,
        val userExpandedIds: Set<String> = emptySet(),
        val showReactionsHint: Boolean = false,
        val hideUnmatchedDevices: Boolean = false,
        val hideEqualizerWhileOff: Boolean = false,
        val showTroubleshootSuggestion: Boolean = false,
        val batteryEstimates: Map<String, BatteryEstimate> = emptyMap(),
        val showReviewCard: Boolean = false,
        val companionLinkPrompts: List<CompanionLinkPrompt> = emptyList(),
        val permanentlyDenied: Set<Permission> = emptySet(),
    ) {
        val isScanBlocked: Boolean get() = permissions.any { it.isScanBlocking }

        val permissionCards: List<PermissionCardItem> get() = permissions.toPermissionCards(permanentlyDenied)

        /**
         * Time-remaining estimate to show for [device], or null when the device has the estimate
         * disabled, isn't live (no estimate for cached/offline cards), or no rate is available yet.
         */
        fun estimateFor(device: PodDevice): BatteryEstimate? = batteryEstimates.estimateFor(device)

        /** Profile list order used as tiebreaker within each connection tier. */
        private val profileOrder: Map<String, Int> by lazy {
            profiles.mapIndexed { index, profile -> profile.id to index }.toMap()
        }

        val profiledDevices: List<PodDevice> by lazy {
            devices.filter { it.profileId != null }
                .collapseUnselectedMatches()
                .sortedWith(podDeviceTierComparator(profileOrder))
        }

        /** Live matches per profile without a paired device, before [collapseUnselectedMatches]. */
        private val unselectedMatchCounts: Map<String, Int> by lazy {
            devices.filter { it.profileId != null && it.isLive && !it.hasSelectedPairedDevice }
                .groupingBy { it.profileId!! }
                .eachCount()
        }

        /** How many nearby pods [device]'s profile matched, for the card's select banner. */
        fun nearbyCountFor(device: PodDevice): Int = device.profileId?.let { unselectedMatchCounts[it] } ?: 1

        /** An expanded, live card of a profile without a paired device asks the user to pick one. */
        val showsSelectAirPodsBanner: Boolean
            get() = !isScanBlocked && isBluetoothEnabled && visibleProfiledDevices.withIndex().any { (index, device) ->
                device.isLive &&
                    !device.hasSelectedPairedDevice &&
                    (device.hasDualPods || device.model != PodModel.UNKNOWN) &&
                    isExpanded(device, index)
            }

        /**
         * Truncate to the free limit of profiles without Pro. Every card of an allowed profile stays visible.
         */
        val visibleProfiledDevices: List<PodDevice>
            get() {
                if (upgradeInfo.isPro) return profiledDevices
                val allowedProfileIds = profiledDevices.map { it.profileId }
                    .distinct()
                    .take(FREE_DEVICE_LIMIT)
                    .toSet()
                return profiledDevices.filter { it.profileId in allowedProfileIds }
            }

        /** The profile to link from [device]'s card; only the dual and single pod cards show the banner. */
        fun companionLinkPromptFor(device: PodDevice): CompanionLinkPrompt? =
            companionLinkPrompts.firstOrNull { it.profile.id == device.profileId }
                ?.takeIf { device.hasDualPods || device.model != PodModel.UNKNOWN }

        val showsCompanionLinkBanner: Boolean
            get() = !isScanBlocked && isBluetoothEnabled && visibleProfiledDevices.any { companionLinkPromptFor(it) != null }

        /** Number of distinct profiles whose cards are hidden by the free limit. */
        val hiddenProfiledDeviceCount: Int
            get() {
                val visibleProfileIds = visibleProfiledDevices.map { it.profileId }.toSet()
                return profiledDevices.map { it.profileId }.distinct().count { it !in visibleProfileIds }
            }
        val unmatchedDevices: List<PodDevice> get() = devices.filter { it.profileId == null }

        /** Unmatched devices actually shown on the dashboard (empty when the hide setting is on). */
        val visibleUnmatchedDevices: List<PodDevice>
            get() = if (hideUnmatchedDevices) emptyList() else unmatchedDevices
        val shouldShowUnmatchedSection: Boolean get() = visibleUnmatchedDevices.isNotEmpty()

        val bluetoothIconState: BluetoothIconState
            get() = when {
                isScanBlocked -> BluetoothIconState.HIDDEN
                profiles.isEmpty() -> BluetoothIconState.HIDDEN
                !isBluetoothEnabled -> BluetoothIconState.DISABLED
                profiledDevices.any { it.isSystemConnected } -> BluetoothIconState.CONNECTED
                profiledDevices.any { it.isLive } -> BluetoothIconState.NEARBY
                else -> BluetoothIconState.HIDDEN
            }

        /**
         * [MonitoringStatus.BACKGROUND_OFF] is deliberately not conditioned on the absence of device
         * cards: an address-less wildcard profile can still match an unrecognised Apple payload, and
         * the resulting card carries neither the select banner nor an edit action.
         */
        val monitoringStatus: MonitoringStatus
            get() = when {
                isScanBlocked || !isBluetoothEnabled -> MonitoringStatus.HIDDEN
                profiles.isEmpty() -> MonitoringStatus.HIDDEN
                effectiveMode == MonitorMode.MANUAL -> MonitoringStatus.BACKGROUND_OFF
                profiledDevices.isEmpty() && !shouldShowUnmatchedSection -> MonitoringStatus.SEARCHING
                else -> MonitoringStatus.HIDDEN
            }

        /**
         * Whether the overview is currently showing a card that outranks the review prompt: a
         * missing permission, a companion link banner, a select banner, the troubleshooter hint, the
         * background-monitoring-off notice, the no-profiles setup card or the enable-Bluetooth prompt.
         * All of those ask the user to do something, so the review prompt stays hidden while any of
         * them is on screen.
         */
        val hasHigherPriorityCard: Boolean
            get() = permissions.isNotEmpty() ||
                    showsCompanionLinkBanner ||
                    showsSelectAirPodsBanner ||
                    showTroubleshootSuggestion ||
                    monitoringStatus == MonitoringStatus.BACKGROUND_OFF ||
                    !isBluetoothEnabled ||
                    (profiles.isEmpty() && !isScanBlocked && isBluetoothEnabled)

        val soleProfileId: ProfileId? get() = profiles.singleOrNull()?.id

        fun isPinned(device: PodDevice, index: Int): Boolean =
            device.isSystemConnected || index == 0

        fun isExpanded(device: PodDevice, index: Int): Boolean =
            isPinned(device, index) || device.profileId in userExpandedIds

        fun isToggleable(device: PodDevice, index: Int): Boolean =
            !isPinned(device, index)
    }

    /** [results] of a runtime permission request; [shouldShowRationale] is asked only for denied ones. */
    fun onPermissionResult(results: Map<Permission, Boolean>, shouldShowRationale: (Permission) -> Boolean) {
        log(TAG, INFO) { "onPermissionResult($results)" }
        val missing = lastMissingPermissions
        permanentlyDenied.update { it.afterPermissionResults(results, shouldShowRationale, missing) }
        permissionTool.recheck()
    }

    fun onResumeRecheck() {
        permissionTool.recheck()

        launch {
            delay(1000L)
            permissionTool.recheck()
        }
    }

    fun goToSettings() {
        log(TAG, INFO) { "goToSettings()" }
        navTo(Nav.Settings.Index)
    }

    fun goToTroubleShooter() {
        log(TAG, INFO) { "goToTroubleShooter()" }
        navTo(Nav.Main.TroubleShooter)
    }

    fun goToDeviceManager() {
        log(TAG, INFO) { "goToDeviceManager()" }
        navTo(Nav.Main.DeviceManager)
    }

    fun goToDeviceSettings(device: PodDevice) {
        val profileId = device.profileId ?: return
        log(TAG, INFO) { "goToDeviceSettings(profileId=$profileId)" }
        navTo(Nav.Main.DeviceSettings(profileId))
    }

    fun goToEqualizer(device: PodDevice) {
        val profileId = device.profileId ?: return
        log(TAG, INFO) { "goToEqualizer(profileId=$profileId)" }
        navTo(Nav.Main.Equalizer(profileId))
    }

    fun goToEditProfile(device: PodDevice) {
        val profileId = device.profileId ?: return
        goToEditProfile(profileId, openPairedDevicePicker = !device.hasSelectedPairedDevice)
    }

    fun goToEditProfile(profileId: ProfileId, openPairedDevicePicker: Boolean = false) {
        log(TAG, INFO) { "goToEditProfile(profileId=$profileId, picker=$openPairedDevicePicker)" }
        navTo(Nav.Main.DeviceProfileCreation(profileId = profileId, openPairedDevicePicker = openPairedDevicePicker))
    }

    fun onUpgrade() {
        log(TAG, INFO) { "onUpgrade()" }
        navTo(Nav.Main.Upgrade())
    }

    fun toggleUnmatchedDevices() {
        log(TAG, INFO) { "toggleUnmatchedDevices()" }
        showUnmatchedDevices.value = !showUnmatchedDevices.value
    }

    fun toggleDeviceExpansion(profileId: String) {
        log(TAG, INFO) { "toggleDeviceExpansion(profileId=$profileId)" }
        userExpansionOverrides.value = userExpansionOverrides.value.let { current ->
            if (profileId in current) current - profileId else current + profileId
        }
    }

    fun dismissReactionsHint() {
        log(TAG, INFO) { "dismissReactionsHint()" }
        launch {
            generalSettings.reactionsHintDismissed.value(true)
        }
    }

    fun reviewNow(activity: Activity) {
        log(TAG, INFO) { "reviewNow($activity)" }
        launch { reviewTool.reviewNow(activity) }
    }

    fun reviewDismiss() {
        log(TAG, INFO) { "reviewDismiss()" }
        launch { reviewTool.dismiss() }
    }

    fun requestPermission(card: PermissionCardItem) {
        log(TAG, INFO) { "requestPermission(${card.permissions})" }
        requestPermissionEvent.tryEmit(card)
    }

    fun linkCompanion(profile: DeviceProfile) {
        val address = profile.address ?: return
        log(TAG, INFO) { "linkCompanion(${profile.id})" }
        launch {
            when (val request = companionLinkManager.link(address)) {
                is LinkRequest.Consent -> {
                pendingLinkRequestId = request.requestId
                requestCompanionLinkEvent.tryEmit(request)
            }
                LinkRequest.Failed -> events.tryEmit(Event.CompanionLinkFailed)
                LinkRequest.Busy, LinkRequest.Cancelled -> Unit
            }
        }
    }

    fun dismissCompanionLink(profile: DeviceProfile) {
        log(TAG, INFO) { "dismissCompanionLink(${profile.id})" }
        launch {
            generalSettings.companionLinkDismissedProfiles.update { it + profile.id }
        }
    }

    fun isCompanionLinkCurrent(consent: LinkRequest.Consent): Boolean =
        companionLinkManager.isLinkActive(consent.requestId)

    fun onCompanionLinkResult(launchFailed: Boolean) {
        if (launchFailed) events.tryEmit(Event.CompanionLinkFailed)
        val requestId = pendingLinkRequestId
        if (requestId != null) companionLinkManager.finishLink(requestId) else companionLinkManager.refresh()
    }

    fun refreshCompanionLinks() {
        companionLinkManager.refresh()
    }

    fun setAncMode(device: PodDevice, mode: AapSetting.AncMode.Value) {
        val address = device.address ?: return
        launch {
            try {
                aapManager.sendCommand(address, AapCommand.SetAncMode(mode))
                log(TAG, INFO) { "ANC mode set to $mode for $address" }
            } catch (e: Exception) {
                log(TAG, WARN) { "Failed to set ANC mode: ${e.message}" }
            }
        }
    }

    companion object {
        private const val FREE_DEVICE_LIMIT = 1

        /**
         * How long the "connected but no live data" condition must hold before the troubleshooter
         * hint appears, so it doesn't flash during the gap between an audio connection and the first
         * BLE broadcast.
         */
        private const val TROUBLESHOOT_SUGGESTION_DELAY_MS = 15_000L

        private val TAG = logTag("Overview", "VM")

        /**
         * The battery card is for auto-connecting profiles without a link (Android 12 and older, a declined
         * link, no CDM). Unknown links ([linkedAddresses] null) count as covered so the card doesn't flash.
         */
        internal fun isBatteryCardCoveredByLink(profiles: List<DeviceProfile>, linkedAddresses: Set<String>?): Boolean {
            if (linkedAddresses == null) return true
            val autoConnecting = profiles.filter { it.canLink() && it.toReactionConfig().autoConnect }
            return autoConnecting.isNotEmpty() && autoConnecting.all { it.address.orEmpty().uppercase() in linkedAddresses }
        }
    }
}

/**
 * A profile without a paired device matches any nearby pods of its model, in a crowded place several
 * strangers' at once. Only the strongest of those stays, so the dashboard shows one card per profile.
 */
internal fun List<PodDevice>.collapseUnselectedMatches(): List<PodDevice> {
    val strongest = filter { !it.hasSelectedPairedDevice }
        .groupBy { it.profileId }
        .mapValues { (_, group) -> group.maxBy { it.signalQuality } }
    return filter { it.hasSelectedPairedDevice || strongest[it.profileId] === it }
}
