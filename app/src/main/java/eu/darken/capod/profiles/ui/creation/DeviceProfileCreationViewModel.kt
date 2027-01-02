package eu.darken.capod.profiles.ui.creation

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.R
import eu.darken.capod.common.WebpageTool
import eu.darken.capod.common.tryStartActivity
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.bluetooth.hasFeature
import eu.darken.capod.common.bluetooth.redactedForLogs
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.SingleEventFlow
import eu.darken.capod.common.fromHex
import eu.darken.capod.common.toHex
import eu.darken.capod.common.uix.ViewModel4
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import eu.darken.capod.monitor.core.companion.CompanionLinkManager
import eu.darken.capod.monitor.core.companion.LinkRequest
import eu.darken.capod.monitor.core.companion.needsLink
import eu.darken.capod.monitor.core.companion.usesAudioControl
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.protocol.ContinuityProtocol
import eu.darken.capod.pods.core.apple.ble.protocol.IdentityResolvingKey
import eu.darken.capod.pods.core.apple.ble.protocol.ProximityEncryptionKey
import eu.darken.capod.profiles.core.AddressAlreadyClaimedException
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.ProfileId
import eu.darken.capod.profiles.core.currentProfiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

internal data class ProfileEditorState(
    val name: String = "",
    val selectedModel: PodModel? = null,
    val identityKeyHex: String? = null,
    val encryptionKeyHex: String? = null,
    val selectedDeviceAddress: String? = null,
    val minimumSignalQuality: Float = DeviceProfile.DEFAULT_MINIMUM_SIGNAL_QUALITY,
)

@HiltViewModel
class DeviceProfileCreationViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatcherProvider: DispatcherProvider,
    private val deviceProfilesRepo: DeviceProfilesRepo,
    private val bluetoothManager: BluetoothManager2,
    private val webpageTool: WebpageTool,
    private val companionLinkManager: CompanionLinkManager,
    private val upgradeRepo: UpgradeRepo,
    private val savedState: SavedStateHandle,
) : ViewModel4(dispatcherProvider) {

    private var profileId: ProfileId? = null
    private var requestedProfileId: ProfileId? = null
    private var isEditMode: Boolean = false
    private var initialized = false

    private val _currentState = MutableStateFlow(ProfileEditorState())
    private val _initialState = MutableStateFlow(ProfileEditorState())
    private val _nameError = MutableStateFlow<String?>(null)
    private val _profileIdFlow = MutableStateFlow<ProfileId?>(null)

    val showUnsavedChangesEvent = SingleEventFlow<Unit>()
    val showDeleteConfirmationEvent = SingleEventFlow<Unit>()
    val requestCompanionLinkEvent = SingleEventFlow<LinkRequest.Consent>()
    val companionLinkFailedEvent = SingleEventFlow<Unit>()
    val companionUnlinkFailedEvent = SingleEventFlow<Unit>()
    @Volatile private var pendingLinkRequestId: Long? = null
    // Mirrored into saved state, so after process death during the link dialog the result still
    // closes the editor. SavedStateHandle is main-thread only; this flag is also set from vmScope.
    @Volatile private var exitAfterLink: Boolean = savedState[KEY_EXIT_AFTER_LINK] ?: false
        set(value) {
            field = value
            saveState(KEY_EXIT_AFTER_LINK, value)
        }
    /** Set from the first Save until the editor closes; edits made meanwhile would be lost. */
    private val _isSaving = MutableStateFlow(false)
    /** Key fields holding text that isn't a valid key; saving would keep the stored key instead. */
    private val _invalidKeyFields = MutableStateFlow(emptySet<String>())

    init {
        launch {
            companionLinkManager.linkFailures.collect { failure ->
                if (failure.requestId == pendingLinkRequestId) companionLinkFailedEvent.tryEmit(Unit)
            }
        }
    }

    fun initialize(profileId: String?) {
        // Compared with the requested id: after creating a profile, this.profileId is the new one.
        if (initialized && requestedProfileId == profileId) return
        initialized = true
        requestedProfileId = profileId

        // A new profile saved before process death reopens as that profile, not as a blank one.
        val restoredId = if (profileId == null) savedState.get<String>(KEY_SAVED_PROFILE_ID) else null
        val effectiveId = profileId ?: restoredId
        this.profileId = effectiveId
        this._profileIdFlow.value = effectiveId
        this.isEditMode = effectiveId != null

        if (effectiveId != null) {
            loadProfile(effectiveId, startNewIfMissing = restoredId != null)
        } else {
            startNewProfile()
        }
    }

    private fun startNewProfile() {
        profileId = null
        _profileIdFlow.value = null
        isEditMode = false
        val defaultName = context.getString(R.string.profiles_name_default)
        val defaultState = ProfileEditorState(name = defaultName, selectedModel = PodModel.UNKNOWN)
        _initialState.value = defaultState
        _currentState.value = defaultState
    }

    private fun saveState(key: String, value: Any?) {
        vmScope.launch(dispatcherProvider.Main) {
            if (value == null) savedState.remove<Any>(key) else savedState[key] = value
        }
    }

    data class BondedDeviceItem(
        val device: BluetoothDevice2,
        val claimedByProfile: String?,
        /** Advertises the AAP service, i.e. AirPods or Beats. */
        val isApple: Boolean = false,
        /** Another bonded device has the same name, so the address is needed to tell them apart. */
        val showAddress: Boolean = false,
    )

    private val bondedDeviceItemsFlow = bondedDeviceItemsFlow(bluetoothManager, deviceProfilesRepo.profiles, _profileIdFlow)

    private val hasUnsavedChangesFlow = combine(
        _currentState, _initialState
    ) { current, initial ->
        current != initial
    }

    private val isFormValid = combine(
        _currentState,
        _nameError,
        _invalidKeyFields,
        _isSaving,
    ) { editorState, nameErr, invalidKeys, saving ->
        editorState.name.isNotBlank() &&
            editorState.selectedModel != null &&
            nameErr == null &&
            invalidKeys.isEmpty() &&
            !saving
    }

    private val deviceLinkFlow = if (!companionLinkManager.isSupported) {
        flowOf(null)
    } else {
        combine(
            _initialState,
            _currentState,
            companionLinkManager.linkedAddresses,
            companionLinkManager.missingLinks,
        ) { initial, current, linked, missing ->
            val savedAddress = initial.selectedDeviceAddress
            deviceLinkStatus(
                isEditMode = isEditMode,
                savedAddress = savedAddress,
                selectedAddress = current.selectedDeviceAddress,
                isLinked = savedAddress != null && linked?.contains(savedAddress.uppercase()) == true,
                isMissing = missing.any { it.profile.id == profileId },
            )
        }
    }

    val state = combine(
        _currentState,
        _nameError,
        bondedDeviceItemsFlow,
        hasUnsavedChangesFlow,
        isFormValid,
    ) { editorState, nameErr, bondedItems, hasChanges, formValid ->
        val selectedDevice = editorState.selectedDeviceAddress?.let { address ->
            bondedItems.find { it.device.address.equals(address, ignoreCase = true) }?.device
        }
        State(
            isEditMode = isEditMode,
            name = editorState.name,
            nameError = nameErr,
            selectedModel = editorState.selectedModel,
            availableModels = listOf(PodModel.UNKNOWN) + PodModel.entries.filter { it != PodModel.UNKNOWN },
            identityKey = editorState.identityKeyHex?.fromHex(),
            encryptionKey = editorState.encryptionKeyHex?.fromHex(),
            selectedDevice = selectedDevice,
            bondedDeviceItems = bondedItems,
            minimumSignalQuality = editorState.minimumSignalQuality,
            canSave = formValid && hasChanges,
        )
    }.combine(_isSaving) { state, saving ->
        state.copy(isSaving = saving)
    }.combine(deviceLinkFlow) { state, link ->
        // A saved device that is no longer bonded isn't listed; don't offer to link what the user can't see.
        state.copy(deviceLink = link.takeIf { state.selectedDevice != null })
    }.combine(
        combine(deviceProfilesRepo.profiles, upgradeRepo.proFeaturesEnabled) { profiles, pro -> profiles to pro }
    ) { state, (profiles, proFeatures) ->
        val saved = profiles.firstOrNull { it.id == profileId } as? AppleDeviceProfile
        state.copy(
            unlinkStopsAudioControl = companionLinkManager.linkGrantsAudioControl &&
                saved?.usesAudioControl(proFeatures) == true,
        )
    }.asLiveState()

    enum class DeviceLinkStatus { LINKED, NOT_LINKED, LINK_ON_SAVE }

    data class State(
        val isEditMode: Boolean,
        val name: String,
        val nameError: String?,
        val selectedModel: PodModel?,
        val availableModels: List<PodModel>,
        val identityKey: IdentityResolvingKey?,
        val encryptionKey: ProximityEncryptionKey?,
        val selectedDevice: BluetoothDevice2?,
        val bondedDeviceItems: List<BondedDeviceItem>,
        val minimumSignalQuality: Float,
        val canSave: Boolean,
        /** Null hides the section: CDM unsupported, no paired device, or an unknown link state. */
        val deviceLink: DeviceLinkStatus? = null,
        /** The profile is being saved or linked; further edits would be lost. */
        val isSaving: Boolean = false,
        /** On this Android version the saved profile's mute or "Lower volume" only work while linked. */
        val unlinkStopsAudioControl: Boolean = false,
    )

    fun updateName(name: String) {
        if (_isSaving.value) return
        _currentState.value = _currentState.value.copy(name = name)
        _nameError.value = if (name.isBlank()) context.getString(R.string.profiles_name_empty_error) else null
    }

    fun updateModel(model: PodModel) {
        if (_isSaving.value) return
        _currentState.value = _currentState.value.copy(selectedModel = model)
        log(TAG, INFO) { "Selected model: $model" }
    }

    fun updateIdentityKey(key: IdentityResolvingKey?) {
        if (_isSaving.value) return
        _currentState.value = _currentState.value.copy(identityKeyHex = key?.toHex())
        log(TAG, INFO) { "Identity key updated: ${key != null}" }
    }

    fun updateEncryptionKey(key: ProximityEncryptionKey?) {
        if (_isSaving.value) return
        _currentState.value = _currentState.value.copy(encryptionKeyHex = key?.toHex())
        log(TAG, INFO) { "Encryption key updated: ${key != null}" }
    }

    fun updateSelectedDevice(device: BluetoothDevice2?) {
        if (_isSaving.value) return
        val current = _currentState.value
        val defaultName = context.getString(R.string.profiles_name_default)
        val deviceName = device?.name?.takeIf { it.isNotBlank() }
        _currentState.value = current.copy(
            selectedDeviceAddress = device?.address,
            name = if (deviceName != null && current.name == defaultName) deviceName else current.name,
        )
        if (deviceName != null && current.name == defaultName) _nameError.value = null
        log(TAG, INFO) { "Selected device updated: ${device?.name} (${device?.address?.redactedForLogs()})" }
    }

    fun updateMinimumSignalQuality(quality: Float) {
        if (_isSaving.value) return
        _currentState.value = _currentState.value.copy(minimumSignalQuality = quality)
        log(TAG, INFO) { "Minimum signal quality updated: $quality" }
    }

    fun updateKeyFieldValidity(field: String, isValid: Boolean) {
        _invalidKeyFields.value = if (isValid) _invalidKeyFields.value - field else _invalidKeyFields.value + field
    }

    fun hasUnsavedChanges(): Boolean = _currentState.value != _initialState.value

    private fun exitScreen() {
        exitAfterLink = false
        saveState(KEY_SAVED_PROFILE_ID, null)
        _isSaving.value = false
        initialized = false
        navUp()
    }

    fun onBackPressed() {
        log(TAG, INFO) { "onBackPressed()" }
        if (hasUnsavedChanges()) {
            showUnsavedChangesEvent.tryEmit(Unit)
        } else {
            exitScreen()
        }
    }

    fun saveProfile() {
        log(TAG, INFO) { "saveProfile()" }
        val editorState = _currentState.value
        val name = editorState.name.trim()

        if (name.isBlank()) {
            _nameError.value = context.getString(R.string.profiles_name_empty_error)
            return
        }

        if (editorState.selectedModel == null) {
            log(TAG, INFO) { "No model selected" }
            return
        }

        if (_isSaving.value) return
        if (_invalidKeyFields.value.isNotEmpty()) {
            log(TAG, INFO) { "Not saving, a key field holds an invalid key" }
            return
        }
        _isSaving.value = true
        val initialState = _initialState.value
        val wasEditMode = isEditMode
        launch {
            try {
                if (isEditMode) {
                    // Read-modify-write so reaction toggles (and any other fields this editor
                    // doesn't know about) survive a rename or key-refresh. Only fields changed here are
                    // written: AAP may have stored keys or corrected the model while the editor was open.
                    deviceProfilesRepo.updateAppleProfile(profileId!!) { existing ->
                        applyEdits(existing, initialState, editorState.copy(name = name))
                    }
                    log(TAG, INFO) { "Profile updated: $profileId" }
                } else {
                    val profile = AppleDeviceProfile(
                        id = UUID.randomUUID().toString(),
                        label = name,
                        model = editorState.selectedModel,
                        minimumSignalQuality = editorState.minimumSignalQuality,
                        identityKey = editorState.identityKeyHex?.fromHex(),
                        encryptionKey = editorState.encryptionKeyHex?.fromHex(),
                        address = editorState.selectedDeviceAddress,
                    )
                    deviceProfilesRepo.addProfile(profile)
                    log(TAG, INFO) { "Profile created: $profile" }
                    // From here on this editor shows the saved profile, so a later Save updates it.
                    isEditMode = true
                    profileId = profile.id
                    _profileIdFlow.value = profile.id
                    saveState(KEY_SAVED_PROFILE_ID, profile.id)
                }
                _initialState.value = editorState
            } catch (e: Exception) {
                log(TAG, WARN) { "Failed to save profile: $e" }
                _isSaving.value = false
                errorEvents.emitBlocking(e)
                return@launch
            }

            val linkAddress = editorState.selectedDeviceAddress
                ?.takeIf { !wasEditMode || !it.equals(initialState.selectedDeviceAddress, ignoreCase = true) }
            try {
                if (linkAddress != null && companionLinkManager.needsLink(linkAddress)) {
                    linkAfterSave(linkAddress)
                } else {
                    exitScreen()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(TAG, WARN) { "Linking after save failed: $e" }
                exitScreen()
            }
        }
    }

    fun requestDeleteProfile() {
        if (_isSaving.value) return
        log(TAG, INFO) { "requestDeleteProfile()" }
        showDeleteConfirmationEvent.tryEmit(Unit)
    }

    fun deleteProfile() {
        val id = profileId
        if (isEditMode && id != null) {
            launch {
                try {
                    deviceProfilesRepo.removeProfile(id)
                    log(TAG, INFO) { "Profile deleted: $id" }
                    exitScreen()
                } catch (e: Exception) {
                    log(TAG, WARN) { "Failed to delete profile: $e" }
                    errorEvents.emitBlocking(e)
                }
            }
        }
    }

    fun discardChanges() {
        log(TAG, INFO) { "discardChanges()" }
        exitScreen()
    }

    fun openKeyGuide() {
        webpageTool.open("https://capod.darken.eu/airpod-keys")
    }

    private fun loadProfile(profileId: String, startNewIfMissing: Boolean = false) {
        launch {
            try {
                val profiles = deviceProfilesRepo.currentProfiles()
                val profile = profiles.find { it.id == profileId }
                if (profile != null) {
                    val loadedState = ProfileEditorState(
                        name = profile.label,
                        selectedModel = profile.model,
                        identityKeyHex = (profile as? AppleDeviceProfile)?.identityKey?.toHex(),
                        encryptionKeyHex = (profile as? AppleDeviceProfile)?.encryptionKey?.toHex(),
                        selectedDeviceAddress = (profile as? AppleDeviceProfile)?.address,
                        minimumSignalQuality = profile.minimumSignalQuality ?: DeviceProfile.DEFAULT_MINIMUM_SIGNAL_QUALITY,
                    )
                    _initialState.value = loadedState
                    _currentState.value = loadedState
                    log(TAG, INFO) { "Profile loaded: ${profile.label}" }
                } else if (startNewIfMissing && deviceProfilesRepo.profilesSnapshot.first().isStored) {
                    // Only on a readable store: an unreadable one also looks empty, and saving over it loses data.
                    log(TAG, WARN) { "Restored profile $profileId is gone, starting a new one" }
                    saveState(KEY_SAVED_PROFILE_ID, null)
                    startNewProfile()
                } else {
                    log(TAG, WARN) { "Profile not found: $profileId" }
                    errorEvents.emitBlocking(IllegalArgumentException("Profile not found"))
                }
            } catch (e: Exception) {
                log(TAG, WARN) { "Failed to load profile: $e" }
                errorEvents.emitBlocking(e)
            }
        }
    }

    private suspend fun linkAfterSave(address: String) {
        log(TAG, INFO) { "Linking the newly saved paired device" }
        when (val request = companionLinkManager.link(address)) {
            is LinkRequest.Consent -> {
                // Set only once the consent screen is handed out: a restore must not exit without one.
                exitAfterLink = true
                pendingLinkRequestId = request.requestId
                requestCompanionLinkEvent.tryEmit(request)
            }
            LinkRequest.Failed, LinkRequest.Busy, LinkRequest.Cancelled -> exitScreen()
        }
    }

    private fun linkTargetAddress(): String? {
        val saved = _initialState.value.selectedDeviceAddress ?: return null
        return saved.takeIf { it.equals(_currentState.value.selectedDeviceAddress, ignoreCase = true) }
    }

    fun linkCompanion() = launch {
        // A manual link must not close the editor, even if a restored post-save flag is still set.
        exitAfterLink = false
        val address = linkTargetAddress() ?: return@launch
        log(TAG, INFO) { "linkCompanion($profileId)" }
        when (val request = companionLinkManager.link(address)) {
            is LinkRequest.Consent -> {
                pendingLinkRequestId = request.requestId
                requestCompanionLinkEvent.tryEmit(request)
            }
            LinkRequest.Failed -> companionLinkFailedEvent.tryEmit(Unit)
            LinkRequest.Busy, LinkRequest.Cancelled -> Unit
        }
    }

    fun unlinkCompanion() = launch {
        val address = linkTargetAddress() ?: return@launch
        log(TAG, INFO) { "unlinkCompanion($profileId)" }
        if (!companionLinkManager.unlink(address)) companionUnlinkFailedEvent.tryEmit(Unit)
    }

    fun refreshCompanionLinks() {
        companionLinkManager.refresh()
    }

    /** False once the request expired, or the paired device changed while CDM prepared the consent screen. */
    fun isCompanionLinkCurrent(consent: LinkRequest.Consent): Boolean {
        if (!companionLinkManager.isLinkActive(consent.requestId)) {
            if (exitAfterLink) exitScreen()
            return false
        }
        if (linkTargetAddress() != null) return true
        log(TAG, INFO) { "Paired device changed, dropping consent for request ${consent.requestId}" }
        companionLinkManager.finishLink(consent.requestId)
        if (exitAfterLink) exitScreen()
        return false
    }

    fun onCompanionLinkResult(launchFailed: Boolean) {
        if (launchFailed) companionLinkFailedEvent.tryEmit(Unit)
        val requestId = pendingLinkRequestId
        if (requestId != null) companionLinkManager.finishLink(requestId) else companionLinkManager.refresh()
        if (exitAfterLink) exitScreen()
    }

    fun openBluetoothSettings() {
        context.tryStartActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        private val TAG = logTag("DeviceProfileCreation", "ViewModel")
        private const val KEY_SAVED_PROFILE_ID = "saved_profile_id"
        private const val KEY_EXIT_AFTER_LINK = "exit_after_link"

        /**
         * Links are kept only for addresses a stored profile uses, so a paired device that isn't saved yet
         * is linked right after saving ([DeviceLinkStatus.LINK_ON_SAVE]). For the saved, unchanged device
         * the status is null while neither [isLinked] nor [isMissing] is established.
         */
        internal fun deviceLinkStatus(
            isEditMode: Boolean,
            savedAddress: String?,
            selectedAddress: String?,
            isLinked: Boolean,
            isMissing: Boolean,
        ): DeviceLinkStatus? = when {
            selectedAddress.isNullOrBlank() -> null
            !isEditMode || !selectedAddress.equals(savedAddress, ignoreCase = true) -> DeviceLinkStatus.LINK_ON_SAVE
            isLinked -> DeviceLinkStatus.LINKED
            isMissing -> DeviceLinkStatus.NOT_LINKED
            else -> null
        }

        private fun isAppleDevice(device: BluetoothDevice2): Boolean = try {
            val internal = device.internal
            internal != null && ContinuityProtocol.BLE_FEATURE_UUIDS.any { internal.hasFeature(it) }
        } catch (e: Exception) {
            log(TAG, WARN) { "Can't read features of ${device.address.redactedForLogs()}: $e" }
            false
        }

        /**
         * The paired devices to pick from for the profile [currentProfileId]. Re-read on bond changes, so AirPods
         * paired from the Bluetooth settings shortcut show up on return, when Bluetooth turns on (the list is empty
         * while it is off), and on every [refreshTrigger] value.
         */
        internal fun bondedDeviceItemsFlow(
            bluetoothManager: BluetoothManager2,
            profiles: Flow<List<DeviceProfile>>,
            currentProfileId: Flow<ProfileId?>,
            refreshTrigger: Flow<Any> = flowOf(Unit),
        ): Flow<List<BondedDeviceItem>> = combine(
            combine(
                bluetoothManager.bondedDeviceAddresses,
                bluetoothManager.isBluetoothEnabled,
                refreshTrigger,
            ) { addresses, enabled, trigger -> Triple(addresses, enabled, trigger) }
                .distinctUntilChanged()
                .flatMapLatest { bluetoothManager.bondedDevices().catch { emit(emptySet()) } }
                .catch { emit(emptySet()) },
            profiles,
            currentProfileId,
        ) { bonded, profiles, profileId ->
            val claimedAddresses = profiles
                .filter { it.id != profileId }
                .mapNotNull { profile -> profile.address?.let { it.uppercase() to profile.label } }
                .toMap()

            bondedDeviceItems(bonded, claimedAddresses, ::isAppleDevice)
        }

        /** Apple/Beats first, devices already used by another profile last, then by name. */
        internal fun bondedDeviceItems(
            bonded: Collection<BluetoothDevice2>,
            claimedAddresses: Map<String, String>,
            isApple: (BluetoothDevice2) -> Boolean,
        ): List<BondedDeviceItem> {
            val nameCounts = bonded.groupingBy { it.name ?: "" }.eachCount()
            return bonded
                .map { device ->
                    BondedDeviceItem(
                        device = device,
                        claimedByProfile = claimedAddresses[device.address.uppercase()],
                        isApple = isApple(device),
                        showAddress = (nameCounts[device.name ?: ""] ?: 0) > 1,
                    )
                }
                .sortedWith(
                    compareBy(
                        { !it.isApple },
                        { it.claimedByProfile != null },
                        { it.device.name ?: "" },
                        { it.device.address },
                    )
                )
        }

        /** Writes only the fields edited in this session onto the stored profile. */
        internal fun applyEdits(
            existing: AppleDeviceProfile,
            initial: ProfileEditorState,
            edited: ProfileEditorState,
        ): AppleDeviceProfile = existing.copy(
            label = if (edited.name != initial.name) edited.name else existing.label,
            model = if (edited.selectedModel != initial.selectedModel) edited.selectedModel!! else existing.model,
            minimumSignalQuality = if (edited.minimumSignalQuality != initial.minimumSignalQuality) {
                edited.minimumSignalQuality
            } else {
                existing.minimumSignalQuality
            },
            identityKey = if (edited.identityKeyHex != initial.identityKeyHex) {
                edited.identityKeyHex?.fromHex()
            } else {
                existing.identityKey
            },
            encryptionKey = if (edited.encryptionKeyHex != initial.encryptionKeyHex) {
                edited.encryptionKeyHex?.fromHex()
            } else {
                existing.encryptionKey
            },
            address = if (edited.selectedDeviceAddress != initial.selectedDeviceAddress) {
                edited.selectedDeviceAddress
            } else {
                existing.address
            },
        )
    }
}
