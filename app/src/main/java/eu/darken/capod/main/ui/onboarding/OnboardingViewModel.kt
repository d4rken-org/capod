package eu.darken.capod.main.ui.onboarding

import android.content.Context
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.R
import eu.darken.capod.common.PrivacyPolicy
import eu.darken.capod.common.WebpageTool
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.bluetooth.redactedForLogs
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.datastore.valueBlocking
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.SingleEventFlow
import eu.darken.capod.common.navigation.Nav
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.common.uix.ViewModel4
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import eu.darken.capod.main.core.GeneralSettings
import eu.darken.capod.main.core.PermissionTool
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.ConnectionStatus
import eu.darken.capod.main.ui.overview.PermissionCardItem
import eu.darken.capod.main.ui.overview.afterPermissionResults
import eu.darken.capod.main.ui.overview.toPermissionCards
import eu.darken.capod.monitor.core.ConnectionState
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.LinkRequest
import eu.darken.capod.monitor.core.companion.needsLink
import eu.darken.capod.monitor.core.companion.usesAudioControl
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.ui.creation.DeviceProfileCreationViewModel
import eu.darken.capod.profiles.ui.creation.DeviceProfileCreationViewModel.DeviceLinkStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    dispatcherProvider: DispatcherProvider,
    private val generalSettings: GeneralSettings,
    private val webpageTool: WebpageTool,
    private val permissionTool: PermissionTool,
    private val bluetoothManager: BluetoothManager2,
    private val deviceProfilesRepo: DeviceProfilesRepo,
    private val deviceMonitor: DeviceMonitor,
    private val companionLinkManager: CompanionLinkManager,
    private val upgradeRepo: UpgradeRepo,
) : ViewModel4(dispatcherProvider) {

    val requestPermissionEvent = SingleEventFlow<PermissionCardItem>()
    val requestCompanionLinkEvent = SingleEventFlow<LinkRequest.Consent>()
    val companionLinkFailedEvent = SingleEventFlow<Unit>()
    val companionUnlinkFailedEvent = SingleEventFlow<Unit>()

    private val permanentlyDenied = MutableStateFlow<Set<Permission>>(emptySet())
    @Volatile private var lastMissingPermissions: Set<Permission> = emptySet()

    /** What the user picked on the device step, until a device is saved. */
    private val choice = MutableStateFlow<String?>(null)
    private val isSaving = MutableStateFlow(false)

    private data class PendingLink(val requestId: Long, val address: String)

    @Volatile private var pendingLink: PendingLink? = null

    /** The setup profile's paired device, set right after saving so a consent can't arrive before it. */
    @Volatile private var committedAddress: String? = null

    private val missingPermissions = permissionTool.missingPermissions
        .map { it intersect SETUP_PERMISSIONS }
        .onEach { missing ->
            lastMissingPermissions = missing
            // A permission granted elsewhere (app settings) loses its refusal, so a later revoke starts fresh.
            permanentlyDenied.update { it intersect missing }
        }

    private val permissionCards = combine(missingPermissions, permanentlyDenied) { missing, denied ->
        missing.toPermissionCards(denied intersect missing)
    }

    /** The profile a fresh install starts with; the device step fills in its paired device. */
    private val setupProfile: Flow<AppleDeviceProfile?> = deviceProfilesRepo.profiles
        .map { profiles -> profiles.filterIsInstance<AppleDeviceProfile>().firstOrNull() }
        .distinctUntilChanged()

    private val bondedDeviceItems = DeviceProfileCreationViewModel.bondedDeviceItemsFlow(
        bluetoothManager = bluetoothManager,
        profiles = deviceProfilesRepo.profiles,
        currentProfileId = setupProfile.map { it?.id }.distinctUntilChanged(),
        // Granted on the access step right before the list is shown, so don't wait for the read's retry.
        refreshTrigger = permissionTool.missingPermissions
            .map { Permission.BLUETOOTH_CONNECT in it }
            .distinctUntilChanged(),
    )

    /** Once a device is saved it stays the selection: the picker is locked then. */
    private val selectedAddress: Flow<String?> = combine(choice, setupProfile) { choice, profile ->
        profile?.address ?: choice
    }.distinctUntilChanged()

    private val deviceLink: Flow<DeviceLinkStatus?> = if (!companionLinkManager.isSupported) {
        flowOf(null)
    } else {
        combine(
            setupProfile,
            selectedAddress,
            companionLinkManager.linkedAddresses,
            companionLinkManager.missingLinks,
        ) { profile, selected, linked, missing ->
            val savedAddress = profile?.address
            DeviceProfileCreationViewModel.deviceLinkStatus(
                isEditMode = true,
                savedAddress = savedAddress,
                selectedAddress = selected,
                isLinked = savedAddress != null && linked?.contains(savedAddress.uppercase()) == true,
                isMissing = missing.any { it.profile.id == profile?.id },
            )
        }
    }

    private data class Connection(
        val status: ConnectionStatus,
        val badge: ConnectionState?,
        val capability: Capability?,
        val hadAapSessionBefore: Boolean,
    )

    /** For the saved device only; null until a device is saved. */
    private val connection: Flow<Connection?> = setupProfile
        .distinctUntilChanged { old, new -> old?.id == new?.id && old?.address == new?.address }
        .flatMapLatest { profile ->
            val address = profile?.address ?: return@flatMapLatest flowOf(null)
            val device = deviceMonitor.devices.map { devices -> devices.firstOrNull { it.profileId == profile.id } }
            val systemConnected = bluetoothManager.connectedDevices
                .onStart { emit(emptyList()) }
                .map { connected -> connected.any { it.address.equals(address, ignoreCase = true) } }
                .distinctUntilChanged()
            val live = combine(device, systemConnected) { device, connected -> device to connected }
            val capability = live
                .map { (device, connected) -> setupConnectionStatus(device, connected) }
                .toCapability(CAPABILITY_WAIT)
            combine(live, capability) { (device, connected), capability ->
                val cached = device?.cached
                Connection(
                    status = setupConnectionStatus(device, connected),
                    badge = device?.connectionState,
                    capability = capability,
                    hadAapSessionBefore = cached?.deviceInfo != null && cached.address != null &&
                        cached.address == device?.address,
                )
            }
        }

    private val deviceState = combine(
        bluetoothManager.isBluetoothEnabled,
        bondedDeviceItems,
        selectedAddress,
        setupProfile,
        isSaving,
    ) { bluetoothEnabled, bonded, selected, profile, saving ->
        State(
            isBluetoothEnabled = bluetoothEnabled,
            bondedDeviceItems = bonded,
            selectedDevice = selected?.let { address ->
                bonded.find { it.device.address.equals(address, ignoreCase = true) }?.device
            },
            savedAddress = profile?.address,
            isSaving = saving,
        )
    }

    val state = combine(
        permissionCards,
        deviceState,
        deviceLink,
        connection,
        combine(setupProfile, upgradeRepo.proFeaturesEnabled) { profile, pro ->
            companionLinkManager.linkGrantsAudioControl && profile?.usesAudioControl(pro) == true
        },
    ) { cards, device, link, connection, unlinkStopsAudioControl ->
        device.copy(
            permissionCards = cards,
            // A saved device that is no longer bonded isn't listed; don't offer to link what the user can't see.
            deviceLink = link.takeIf { device.selectedDevice != null },
            unlinkStopsAudioControl = unlinkStopsAudioControl,
            connectionStatus = connection?.status,
            connectionBadge = connection?.badge,
            capability = connection?.capability,
            hadAapSessionBefore = connection?.hadAapSessionBefore ?: false,
        )
    }
        .asLiveState()

    init {
        setupProfile.onEach { committedAddress = it?.address }.launchInViewModel()
        launch {
            companionLinkManager.linkFailures.collect { failure ->
                if (failure.requestId == pendingLink?.requestId) companionLinkFailedEvent.tryEmit(Unit)
            }
        }
    }

    enum class Capability { WITH_AAP, WITHOUT_AAP }

    data class State(
        /** Missing permissions of the Bluetooth access step; granted ones have no card. */
        val permissionCards: List<PermissionCardItem> = emptyList(),
        val isBluetoothEnabled: Boolean = true,
        val bondedDeviceItems: List<DeviceProfileCreationViewModel.BondedDeviceItem> = emptyList(),
        val selectedDevice: BluetoothDevice2? = null,
        /** The setup profile's paired device. */
        val savedAddress: String? = null,
        /** Null hides the section: CDM unsupported, no paired device, or an unknown link state. */
        val deviceLink: DeviceLinkStatus? = null,
        val unlinkStopsAudioControl: Boolean = false,
        /** The selected device is being saved or the link is being requested. */
        val isSaving: Boolean = false,
        /** Null until the selected device is saved. */
        val connectionStatus: ConnectionStatus? = null,
        val connectionBadge: ConnectionState? = null,
        /** Null while CAPod is still waiting for the AirPods to connect. */
        val capability: Capability? = null,
        val hadAapSessionBefore: Boolean = false,
    ) {
        val canContinueFromAccess: Boolean get() = permissionCards.none { it.isScanBlocking }

        /** Only once Android stopped asking: until then the user can still grant it here. */
        val canSkipAccess: Boolean get() = permissionCards.any { it.isScanBlocking && it.isPermanentlyDenied }

        /** Also when the saved device is briefly missing from the paired list, e.g. while Bluetooth is off. */
        val isDeviceSaved: Boolean get() = savedAddress != null

        val canSaveDevice: Boolean get() = selectedDevice != null && !isDeviceSaved && !isSaving

        val canFinishDevice: Boolean get() = isDeviceSaved && !isSaving

        val canSkipDevice: Boolean get() = !isDeviceSaved && !isSaving
    }

    fun openPrivacyPolicy() {
        log(TAG, INFO) { "openPrivacyPolicy()" }
        webpageTool.open(PrivacyPolicy.URL)
    }

    fun openAapCompatibility() {
        webpageTool.open(DeviceSettingsViewModel.AAP_COMPATIBILITY_URL)
    }

    fun requestPermission(card: PermissionCardItem) {
        log(TAG, INFO) { "requestPermission(${card.permissions})" }
        requestPermissionEvent.tryEmit(card)
    }

    /** [results] of a runtime permission request; [shouldShowRationale] is asked only for denied ones. */
    fun onPermissionResult(results: Map<Permission, Boolean>, shouldShowRationale: (Permission) -> Boolean) {
        log(TAG, INFO) { "onPermissionResult($results)" }
        val missing = lastMissingPermissions
        permanentlyDenied.update { it.afterPermissionResults(results, shouldShowRationale, missing) }
        permissionTool.recheck()
    }

    /** Permissions granted in app settings and links made elsewhere show up on return. */
    fun onResume() {
        permissionTool.recheck()
        companionLinkManager.refresh()
    }

    fun selectDevice(device: BluetoothDevice2?) {
        if (isSaving.value) return
        if (committedAddress != null) return
        log(TAG, INFO) { "selectDevice(${device?.name} (${device?.address?.redactedForLogs()}))" }
        choice.value = device?.address
    }

    /** Saves the selected device to the setup profile and, if it isn't linked yet, asks Android to link it. */
    fun saveDevice() {
        if (isSaving.value) return
        isSaving.value = true
        launch {
            try {
                val profile = setupProfile.first()
                if (profile?.address != null) return@launch
                val address = choice.value ?: return@launch
                val deviceName = bondedDeviceItems.first()
                    .firstOrNull { it.device.address.equals(address, ignoreCase = true) }
                    ?.device?.name?.takeIf { it.isNotBlank() }
                val defaultName = context.getString(R.string.profiles_name_default)
                if (profile != null) {
                    deviceProfilesRepo.updateAppleProfile(profile.id) { existing ->
                        existing.copy(
                            address = address,
                            label = if (deviceName != null && existing.label == defaultName) deviceName else existing.label,
                        )
                    }
                    log(TAG, INFO) { "Saved the paired device to profile ${profile.id}" }
                } else {
                    val created = AppleDeviceProfile(label = deviceName ?: defaultName, address = address)
                    deviceProfilesRepo.addProfile(created)
                    log(TAG, INFO) { "No profile to fill in, created ${created.id}" }
                }
                committedAddress = address
                if (companionLinkManager.needsLink(address)) requestLink(address)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(TAG, WARN) { "Saving the paired device failed: $e" }
                errorEvents.emitBlocking(e)
            } finally {
                isSaving.value = false
            }
        }
    }

    private suspend fun requestLink(address: String) {
        when (val request = companionLinkManager.link(address)) {
            is LinkRequest.Consent -> {
                pendingLink = PendingLink(request.requestId, address)
                requestCompanionLinkEvent.tryEmit(request)
            }

            LinkRequest.Failed -> companionLinkFailedEvent.tryEmit(Unit)
            LinkRequest.Busy, LinkRequest.Cancelled -> Unit
        }
    }

    fun linkCompanion() = launch {
        val address = committedAddress ?: return@launch
        log(TAG, INFO) { "linkCompanion()" }
        requestLink(address)
    }

    fun unlinkCompanion() = launch {
        val address = committedAddress ?: return@launch
        log(TAG, INFO) { "unlinkCompanion()" }
        if (!companionLinkManager.unlink(address)) companionUnlinkFailedEvent.tryEmit(Unit)
    }

    /** False once the request expired, or the saved device changed while CDM prepared the consent screen. */
    fun isCompanionLinkCurrent(consent: LinkRequest.Consent): Boolean {
        if (!companionLinkManager.isLinkActive(consent.requestId)) return false
        val pending = pendingLink
        if (pending?.requestId == consent.requestId && pending.address.equals(committedAddress, ignoreCase = true)) {
            return true
        }
        log(TAG, INFO) { "Saved device changed, dropping consent for request ${consent.requestId}" }
        companionLinkManager.finishLink(consent.requestId)
        return false
    }

    fun onCompanionLinkResult(launchFailed: Boolean) {
        if (launchFailed) companionLinkFailedEvent.tryEmit(Unit)
        val requestId = pendingLink?.requestId
        if (requestId != null) companionLinkManager.finishLink(requestId) else companionLinkManager.refresh()
    }

    fun finishOnboarding() {
        // Finishing mid-save would cancel the link request before its consent screen shows.
        if (isSaving.value) return
        launch {
            log(TAG, INFO) { "finishOnboarding()" }
            generalSettings.isOnboardingDone.valueBlocking = true
            navTo(Nav.Main.Overview, popUpTo = Nav.Main.Onboarding, inclusive = true)
        }
    }

    companion object {
        private val TAG = logTag("Onboarding", "VM")

        /** How long a connection without the direct link may take to set it up before the result says it's missing. */
        internal val CAPABILITY_WAIT = 10.seconds

        /** The permissions the Bluetooth access step asks for; the dashboard asks for the rest. */
        internal val SETUP_PERMISSIONS = setOf(
            Permission.BLUETOOTH,
            Permission.BLUETOOTH_CONNECT,
            Permission.BLUETOOTH_SCAN,
            Permission.ACCESS_FINE_LOCATION,
            Permission.POST_NOTIFICATIONS,
        )

        // counterpart: DeviceSettingsViewModel.State.connectionStatus
        internal fun setupConnectionStatus(device: PodDevice?, isSystemConnected: Boolean): ConnectionStatus = when {
            device?.isAapReady == true -> ConnectionStatus.DIRECTLY_CONNECTED
            device?.aap?.connectionState == AapPodState.ConnectionState.HANDSHAKING -> ConnectionStatus.CONNECTING
            isSystemConnected -> ConnectionStatus.CONNECTED
            device?.ble != null -> ConnectionStatus.NEARBY
            else -> ConnectionStatus.NOT_NEARBY
        }

        /**
         * What this phone supports, once known. A connection without the direct link counts only after [wait], since
         * the link is set up after connecting. A result stays when the AirPods disconnect; a direct link replaces it.
         *
         * ```
         * NOT_NEARBY                      -> null
         * CONNECTED for [wait]            -> WITHOUT_AAP
         * DIRECTLY_CONNECTED (any time)   -> WITH_AAP, stays WITH_AAP
         * ```
         */
        internal fun Flow<ConnectionStatus>.toCapability(wait: Duration): Flow<Capability?> = this
            // A handshake attempt doesn't interrupt the connection, so it doesn't restart the wait.
            .map { if (it == ConnectionStatus.CONNECTING) ConnectionStatus.CONNECTED else it }
            .distinctUntilChanged()
            .transformLatest { status ->
                when (status) {
                    ConnectionStatus.DIRECTLY_CONNECTED -> emit(Capability.WITH_AAP)
                    ConnectionStatus.CONNECTED, ConnectionStatus.CONNECTING -> {
                        delay(wait)
                        emit(Capability.WITHOUT_AAP)
                    }

                    ConnectionStatus.NEARBY, ConnectionStatus.NOT_NEARBY -> Unit
                }
            }
            .runningFold(null as Capability?) { previous, next -> if (previous == Capability.WITH_AAP) previous else next }
            .distinctUntilChanged()
    }
}
