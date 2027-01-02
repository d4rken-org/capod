package eu.darken.capod.profiles.ui.creation

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.twotone.Bluetooth
import androidx.compose.material.icons.twotone.Check
import androidx.compose.material.icons.twotone.Delete
import androidx.compose.material.icons.twotone.DevicesOther
import androidx.compose.material.icons.twotone.ExpandLess
import androidx.compose.material.icons.twotone.ExpandMore
import androidx.compose.material.icons.twotone.Headphones
import androidx.compose.material.icons.twotone.Key
import androidx.compose.material.icons.twotone.Link
import androidx.compose.material.icons.twotone.Save
import androidx.compose.material.icons.twotone.SettingsInputAntenna
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.darken.capod.R
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.error.ErrorEventHandler
import eu.darken.capod.common.navigation.NavigationEventHandler
import eu.darken.capod.common.toHex
import eu.darken.capod.main.ui.overview.cards.components.StatusChip
import eu.darken.capod.pods.core.apple.PodModel
import kotlinx.coroutines.launch

@Composable
fun DeviceProfileCreationScreenHost(
    profileId: String? = null,
    openPairedDevicePicker: Boolean = false,
    vm: DeviceProfileCreationViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { vm.initialize(profileId) }

    ErrorEventHandler(vm)
    NavigationEventHandler(vm)

    val state by vm.state.collectAsStateWithLifecycle(initialValue = null)

    var showUnsavedChangesDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(vm.showUnsavedChangesEvent) {
        vm.showUnsavedChangesEvent.collect { showUnsavedChangesDialog = true }
    }
    LaunchedEffect(vm.showDeleteConfirmationEvent) {
        vm.showDeleteConfirmationEvent.collect { showDeleteDialog = true }
    }

    BackHandler {
        vm.onBackPressed()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val companionLinkFailedMessage = stringResource(R.string.overview_companion_link_failed_message)
    val companionUnlinkFailedMessage = stringResource(R.string.profiles_device_link_unlink_failed_message)
    val companionLinkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val launchFailed = result.resultCode == Activity.RESULT_CANCELED &&
                result.data?.hasExtra(ActivityResultContracts.StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION) == true
        vm.onCompanionLinkResult(launchFailed)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshCompanionLinks()
    }

    LaunchedEffect(Unit) {
        vm.requestCompanionLinkEvent.collect { consent ->
            if (vm.isCompanionLinkCurrent(consent)) {
                companionLinkLauncher.launch(IntentSenderRequest.Builder(consent.intentSender).build())
            }
        }
    }

    LaunchedEffect(Unit) {
        vm.companionLinkFailedEvent.collect { snackbarHostState.showSnackbar(companionLinkFailedMessage) }
    }

    LaunchedEffect(Unit) {
        vm.companionUnlinkFailedEvent.collect { snackbarHostState.showSnackbar(companionUnlinkFailedMessage) }
    }

    state?.let {
        DeviceProfileCreationScreen(
            state = it,
            snackbarHostState = snackbarHostState,
            onLinkCompanion = { vm.linkCompanion() },
            onUnlinkCompanion = { vm.unlinkCompanion() },
            onBack = { vm.onBackPressed() },
            onSave = { vm.saveProfile() },
            onDelete = { vm.requestDeleteProfile() },
            onNameChange = { name -> vm.updateName(name) },
            onModelChange = { model -> vm.updateModel(model) },
            onDeviceChange = { device -> vm.updateSelectedDevice(device) },
            onIdentityKeyChange = { key -> vm.updateIdentityKey(key) },
            onEncryptionKeyChange = { key -> vm.updateEncryptionKey(key) },
            onSignalQualityChange = { quality -> vm.updateMinimumSignalQuality(quality) },
            onKeyGuide = { vm.openKeyGuide() },
            onOpenBluetoothSettings = { vm.openBluetoothSettings() },
            onKeyValidityChange = { field, isValid -> vm.updateKeyFieldValidity(field, isValid) },
            openPairedDevicePicker = openPairedDevicePicker,
        )
    }

    if (showUnsavedChangesDialog) {
        UnsavedChangesDialog(
            onSave = {
                showUnsavedChangesDialog = false
                vm.saveProfile()
            },
            onDiscard = {
                showUnsavedChangesDialog = false
                vm.discardChanges()
            },
            onKeepEditing = {
                showUnsavedChangesDialog = false
            },
        )
    }

    if (showDeleteDialog) {
        DeleteConfirmationDialog(
            onDelete = {
                showDeleteDialog = false
                vm.deleteProfile()
            },
            onCancel = {
                showDeleteDialog = false
            },
        )
    }
}

@Composable
fun DeviceProfileCreationScreen(
    state: DeviceProfileCreationViewModel.State,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onNameChange: (String) -> Unit,
    onModelChange: (PodModel) -> Unit,
    onDeviceChange: (BluetoothDevice2?) -> Unit,
    onIdentityKeyChange: (ByteArray?) -> Unit,
    onEncryptionKeyChange: (ByteArray?) -> Unit,
    onSignalQualityChange: (Float) -> Unit,
    onKeyGuide: () -> Unit,
    onLinkCompanion: () -> Unit = {},
    onUnlinkCompanion: () -> Unit = {},
    onOpenBluetoothSettings: () -> Unit = {},
    onKeyValidityChange: (field: String, isValid: Boolean) -> Unit = { _, _ -> },
    openPairedDevicePicker: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val title = if (state.isEditMode) {
        stringResource(R.string.settings_devices_label)
    } else {
        stringResource(R.string.profiles_create_title)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.TwoTone.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSave,
                        enabled = state.canSave,
                    ) {
                        Icon(
                            imageVector = Icons.TwoTone.Save,
                            contentDescription = stringResource(R.string.profiles_save_action),
                            tint = if (state.canSave) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            },
                        )
                    }
                    if (state.isEditMode) {
                        IconButton(onClick = onDelete, enabled = !state.isSaving) {
                            Icon(
                                imageVector = Icons.TwoTone.Delete,
                                contentDescription = stringResource(R.string.profiles_delete_action),
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState, modifier = Modifier.imePadding()) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(16.dp),
        ) {
            PairedDeviceCard(
                enabled = !state.isSaving,
                selectedDevice = state.selectedDevice,
                bondedDeviceItems = state.bondedDeviceItems,
                openPicker = openPairedDevicePicker,
                onDeviceChange = onDeviceChange,
                onOpenBluetoothSettings = onOpenBluetoothSettings,
            )

            state.deviceLink?.let { link ->
                Spacer(modifier = Modifier.height(16.dp))
                DeviceLinkCard(
                    enabled = !state.isSaving,
                    status = link,
                    unlinkStopsAudioControl = state.unlinkStopsAudioControl,
                    onLink = onLinkCompanion,
                    onUnlink = onUnlinkCompanion,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            DetailsCard(
                enabled = !state.isSaving,
                name = state.name,
                nameError = state.nameError,
                selectedModel = state.selectedModel,
                availableModels = state.availableModels,
                onNameChange = onNameChange,
                onModelChange = onModelChange,
            )

            Spacer(modifier = Modifier.height(16.dp))

            SignalQualityCard(
                minimumSignalQuality = state.minimumSignalQuality,
                onSignalQualityChange = onSignalQualityChange,
                enabled = !state.isSaving,
            )

            Spacer(modifier = Modifier.height(16.dp))

            KeysCard(
                identityKey = state.identityKey,
                encryptionKey = state.encryptionKey,
                onIdentityKeyChange = onIdentityKeyChange,
                onEncryptionKeyChange = onEncryptionKeyChange,
                onKeyValidityChange = onKeyValidityChange,
                onKeyGuide = onKeyGuide,
                enabled = !state.isSaving,
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onSave,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.TwoTone.Save,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(text = stringResource(R.string.profiles_save_action))
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/** [leading] replaces the icon, e.g. with a progress indicator. */
@Composable
internal fun ProfileSectionCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    headerEnd: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Column(
                modifier = if (onHeaderClick != null) Modifier.clickable(onClick = onHeaderClick) else Modifier,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (leading != null) {
                        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) { leading() }
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (headerEnd != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        headerEnd()
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (content != null) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                content()
            }
        }
    }
}

@Composable
private fun ExpandIndicator(expanded: Boolean) {
    Icon(
        imageVector = if (expanded) Icons.TwoTone.ExpandLess else Icons.TwoTone.ExpandMore,
        contentDescription = stringResource(if (expanded) R.string.general_hide_action else R.string.general_show_action),
    )
}

@Composable
internal fun DeviceLinkCard(
    enabled: Boolean,
    status: DeviceProfileCreationViewModel.DeviceLinkStatus,
    unlinkStopsAudioControl: Boolean,
    onLink: () -> Unit,
    onUnlink: () -> Unit,
) {
    val isLinked = status == DeviceProfileCreationViewModel.DeviceLinkStatus.LINKED
    var showUnlinkDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isLinked) { if (!isLinked) showUnlinkDialog = false }
    if (showUnlinkDialog && isLinked) {
        AlertDialog(
            onDismissRequest = { showUnlinkDialog = false },
            title = { Text(text = stringResource(R.string.profiles_device_link_unlink_title)) },
            text = {
                Text(
                    text = stringResource(
                        if (unlinkStopsAudioControl) R.string.profiles_device_link_unlink_message_volume
                        else R.string.profiles_device_link_unlink_message
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnlinkDialog = false
                        onUnlink()
                    },
                ) {
                    Text(text = stringResource(R.string.profiles_device_link_unlink_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkDialog = false }) {
                    Text(text = stringResource(R.string.general_cancel_action))
                }
            },
        )
    }
    val statusChip: @Composable () -> Unit = {
        ProfileStatusChip(
            label = stringResource(
                if (isLinked) R.string.profiles_device_link_status_linked
                else R.string.profiles_device_link_status_not_linked
            ),
            isPositive = isLinked,
        )
    }
    if (status == DeviceProfileCreationViewModel.DeviceLinkStatus.LINK_ON_SAVE) {
        ProfileSectionCard(
            icon = Icons.TwoTone.Link,
            title = stringResource(R.string.profiles_device_link_title),
            description = stringResource(R.string.profiles_device_link_on_save_description),
            headerEnd = statusChip,
        )
        return
    }
    ProfileSectionCard(
        icon = Icons.TwoTone.Link,
        title = stringResource(R.string.profiles_device_link_title),
        description = stringResource(
            if (isLinked) R.string.profiles_device_link_linked_description
            else R.string.profiles_device_link_unlinked_description
        ),
        headerEnd = statusChip,
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.weight(1f))
            if (isLinked) {
                OutlinedButton(onClick = { showUnlinkDialog = true }, enabled = enabled) {
                    Text(text = stringResource(R.string.profiles_device_link_unlink_action))
                }
            } else {
                FilledTonalButton(onClick = onLink, enabled = enabled) {
                    Text(text = stringResource(R.string.profiles_device_link_action))
                }
            }
        }
    }
}

@Composable
internal fun ProfileStatusChip(
    label: String,
    isPositive: Boolean,
) {
    StatusChip(
        icon = if (isPositive) Icons.TwoTone.Check else null,
        label = label,
        containerColor = if (isPositive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isPositive) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

/**
 * [openPicker] opens the picker once, the first time it is true. [beforeExpand] runs before the menu opens, e.g. to
 * make room for it, and returns whether to open; with it, an open menu isn't saved, so it can't come back without
 * [beforeExpand] having run. [onCollapse] runs when the menu closes, and also when [beforeExpand] ran but the menu
 * didn't open. [onFieldPlaced] reports the field the menu hangs from.
 */
@Composable
internal fun PairedDeviceCard(
    enabled: Boolean,
    selectedDevice: BluetoothDevice2?,
    bondedDeviceItems: List<DeviceProfileCreationViewModel.BondedDeviceItem>,
    openPicker: Boolean,
    onDeviceChange: (BluetoothDevice2?) -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    modifier: Modifier = Modifier,
    beforeExpand: (suspend () -> Boolean)? = null,
    onCollapse: (() -> Unit)? = null,
    onFieldPlaced: ((LayoutCoordinates) -> Unit)? = null,
) {
    ProfileSectionCard(
        icon = Icons.TwoTone.Headphones,
        title = stringResource(R.string.profiles_your_airpods_title),
        description = stringResource(R.string.profiles_your_airpods_description),
        modifier = modifier,
    ) {
        val expandedState = if (beforeExpand == null) {
            rememberSaveable { mutableStateOf(false) }
        } else {
            remember { mutableStateOf(false) }
        }
        var expanded by expandedState
        var autoOpened by rememberSaveable { mutableStateOf(false) }
        var opening by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val currentEnabled by rememberUpdatedState(enabled)
        suspend fun expand() {
            if (opening || expanded || !currentEnabled) return
            opening = true
            var opened = false
            try {
                val proceed = beforeExpand?.invoke() ?: true
                if (proceed && currentEnabled) {
                    expanded = true
                    opened = true
                }
            } finally {
                opening = false
                if (!opened && beforeExpand != null) onCollapse?.invoke()
            }
        }
        LaunchedEffect(openPicker) {
            if (openPicker && !autoOpened) {
                autoOpened = true
                expand()
            }
        }
        val focusManager = LocalFocusManager.current
        fun closePicker() {
            val wasExpanded = expanded
            expanded = false
            // The read-only field keeps its focused outline after the menu closes otherwise.
            focusManager.clearFocus()
            if (wasExpanded) onCollapse?.invoke()
        }
        // Disabling hides the menu; closing it too keeps the state and onCollapse in step.
        LaunchedEffect(enabled) { if (!enabled && expanded) closePicker() }
        val unknownLabel = stringResource(R.string.pods_unknown_label)
        val selectedItem = bondedDeviceItems.firstOrNull { it.device.address == selectedDevice?.address }
        val displayText = when {
            selectedDevice == null -> stringResource(R.string.profiles_paired_device_placeholder)
            selectedItem?.showAddress == true -> "${selectedDevice.name ?: unknownLabel} (${selectedDevice.address})"
            else -> selectedDevice.name ?: unknownLabel
        }

        ExposedDropdownMenuBox(
            expanded = expanded && enabled,
            onExpandedChange = {
                when {
                    !it || !enabled -> closePicker()
                    beforeExpand == null -> expanded = true
                    else -> scope.launch { expand() }
                }
            },
        ) {
            OutlinedTextField(
                value = displayText,
                onValueChange = {},
                readOnly = true,
                label = { Text(text = stringResource(R.string.profiles_paired_device_label)) },
                enabled = enabled,
                leadingIcon = if (selectedDevice != null) {
                    {
                        Icon(
                            imageVector = if (selectedItem?.isApple == false) Icons.TwoTone.DevicesOther else Icons.TwoTone.Headphones,
                            contentDescription = null,
                        )
                    }
                } else null,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                supportingText = if (selectedDevice == null) {
                    { Text(text = stringResource(R.string.profiles_paired_device_not_listed_hint)) }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .onPlaced { onFieldPlaced?.invoke(it) },
            )
            ExposedDropdownMenu(
                expanded = expanded && enabled,
                onDismissRequest = { closePicker() },
            ) {
                val apple = bondedDeviceItems.filter { it.isApple }
                val other = bondedDeviceItems.filter { !it.isApple }
                if (apple.isNotEmpty()) {
                    PickerGroupHeader(stringResource(R.string.profiles_paired_device_group_apple))
                    apple.forEach { item ->
                        BondedDeviceMenuItem(item = item) {
                            onDeviceChange(item.device)
                            closePicker()
                        }
                    }
                }
                if (other.isNotEmpty()) {
                    if (apple.isNotEmpty()) HorizontalDivider()
                    PickerGroupHeader(stringResource(R.string.profiles_paired_device_group_other))
                    other.forEach { item ->
                        BondedDeviceMenuItem(item = item) {
                            onDeviceChange(item.device)
                            closePicker()
                        }
                    }
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(text = stringResource(R.string.profiles_paired_device_none))
                            Text(
                                text = stringResource(R.string.profiles_paired_device_none_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    leadingIcon = { Spacer(modifier = Modifier.size(24.dp)) },
                    onClick = {
                        onDeviceChange(null)
                        closePicker()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(text = stringResource(R.string.profiles_paired_device_not_listed_title))
                            Text(
                                text = stringResource(R.string.profiles_paired_device_not_listed_action),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.TwoTone.Bluetooth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    onClick = {
                        closePicker()
                        onOpenBluetoothSettings()
                    },
                )
            }
        }
    }
}

@Composable
private fun PickerGroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun BondedDeviceMenuItem(
    item: DeviceProfileCreationViewModel.BondedDeviceItem,
    onClick: () -> Unit,
) {
    val isClaimed = item.claimedByProfile != null
    val unknownLabel = stringResource(R.string.pods_unknown_label)
    val secondary = when {
        isClaimed -> stringResource(R.string.profiles_paired_device_used_by, item.claimedByProfile!!)
        item.showAddress -> item.device.address
        else -> null
    }
    val primaryColor = when {
        isClaimed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        item.isApple -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    DropdownMenuItem(
        text = {
            Column {
                Text(text = item.device.name ?: unknownLabel, color = primaryColor)
                if (secondary != null) {
                    Text(
                        text = secondary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isClaimed) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        },
        leadingIcon = {
            Icon(
                imageVector = if (item.isApple) Icons.TwoTone.Headphones else Icons.TwoTone.DevicesOther,
                contentDescription = null,
                tint = when {
                    isClaimed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    item.isApple -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
        enabled = !isClaimed,
        onClick = onClick,
    )
}

@Composable
private fun DetailsCard(
    enabled: Boolean,
    name: String,
    nameError: String?,
    selectedModel: PodModel?,
    availableModels: List<PodModel>,
    onNameChange: (String) -> Unit,
    onModelChange: (PodModel) -> Unit,
) {
    val autoLabel = stringResource(R.string.profiles_model_auto_label)
    fun PodModel.editorLabel() = if (this == PodModel.UNKNOWN) autoLabel else label

    ProfileSectionCard(
        icon = Icons.TwoTone.DevicesOther,
        title = stringResource(R.string.profiles_details_title),
        description = stringResource(R.string.profiles_details_description),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text(text = stringResource(R.string.profiles_name_label)) },
            enabled = enabled,
            isError = nameError != null,
            supportingText = nameError?.let { { Text(text = it) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(12.dp))

        var modelExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = modelExpanded && enabled,
            onExpandedChange = { modelExpanded = it && enabled },
        ) {
            OutlinedTextField(
                value = selectedModel?.editorLabel() ?: "",
                onValueChange = {},
                readOnly = true,
                label = { Text(text = stringResource(R.string.profiles_model_label)) },
                enabled = enabled,
                leadingIcon = selectedModel?.takeIf { it != PodModel.UNKNOWN }?.let {
                    {
                        Icon(
                            painter = painterResource(it.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelExpanded) },
                supportingText = { Text(text = stringResource(R.string.profiles_model_auto_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = modelExpanded && enabled,
                onDismissRequest = { modelExpanded = false },
            ) {
                availableModels.forEach { model ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(model.iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(text = model.editorLabel())
                            }
                        },
                        onClick = {
                            onModelChange(model)
                            modelExpanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun KeysCard(
    identityKey: ByteArray?,
    encryptionKey: ByteArray?,
    onIdentityKeyChange: (ByteArray?) -> Unit,
    onEncryptionKeyChange: (ByteArray?) -> Unit,
    onKeyValidityChange: (field: String, isValid: Boolean) -> Unit,
    onKeyGuide: () -> Unit,
    enabled: Boolean,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val keyCount = listOfNotNull(identityKey, encryptionKey).size

    ProfileSectionCard(
        icon = Icons.TwoTone.Key,
        title = stringResource(R.string.profiles_advanced_title),
        description = stringResource(
            if (expanded) R.string.profiles_advanced_keys_description_expanded
            else R.string.profiles_advanced_keys_description
        ),
        headerEnd = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileStatusChip(
                    label = stringResource(
                        when (keyCount) {
                            2 -> R.string.profiles_keys_status_set
                            1 -> R.string.profiles_keys_status_partial
                            else -> R.string.profiles_keys_status_not_set
                        }
                    ),
                    isPositive = keyCount == 2,
                )
                Spacer(modifier = Modifier.width(4.dp))
                ExpandIndicator(expanded)
            }
        },
        onHeaderClick = { expanded = !expanded },
        content = if (expanded) {
            {
                KeyField(
                    label = stringResource(R.string.profiles_identity_key_label),
                    description = stringResource(R.string.profiles_identity_key_description),
                    keyValue = identityKey,
                    onKeyChange = onIdentityKeyChange,
                    onValidityChange = { onKeyValidityChange(KEY_FIELD_IDENTITY, it) },
                    enabled = enabled,
                )
                Spacer(modifier = Modifier.height(12.dp))
                KeyField(
                    label = stringResource(R.string.profiles_encryption_key_label),
                    description = stringResource(R.string.profiles_encryption_key_description),
                    keyValue = encryptionKey,
                    onKeyChange = onEncryptionKeyChange,
                    onValidityChange = { onKeyValidityChange(KEY_FIELD_ENCRYPTION, it) },
                    enabled = enabled,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onKeyGuide) {
                        Text(text = stringResource(R.string.general_guide_action))
                    }
                }
            }
        } else null,
    )
}

@Composable
private fun KeyField(
    label: String,
    description: String,
    keyValue: ByteArray?,
    onKeyChange: (ByteArray?) -> Unit,
    onValidityChange: (Boolean) -> Unit,
    enabled: Boolean,
) {
    val keyRegex = remember { Regex("^([0-9A-Fa-f]{2}[- ]?){15}[0-9A-Fa-f]{2}$") }
    val exampleKey = "FE-D0-1C-54-11-81-BC-BC-87-D2-C4-3F-31-64-5F-EE"

    var textFieldValue by rememberSaveable { mutableStateOf(keyValue?.toHex() ?: "") }
    var keyError by rememberSaveable { mutableStateOf<String?>(null) }

    // Sync from external state changes (e.g. profile load). Keyed by content: every state emission
    // carries a fresh ByteArray, and an identity key would reset a draft the user is still typing.
    val externalHex = keyValue?.toHex() ?: ""
    LaunchedEffect(externalHex) {
        if (textFieldValue.replace(" ", "").replace("-", "") !=
            externalHex.replace(" ", "").replace("-", "")
        ) {
            textFieldValue = externalHex
            keyError = null
            onValidityChange(true)
        }
    }
    // A draft that leaves the screen with a collapsed card no longer blocks saving.
    DisposableEffect(Unit) { onDispose { onValidityChange(true) } }

    val invalidFormatLabel = stringResource(R.string.profiles_key_invalid_format)
    val expectedFormatLabel = stringResource(R.string.profiles_key_expected_format, exampleKey)

    OutlinedTextField(
        value = textFieldValue,
        onValueChange = { text ->
            textFieldValue = text
            when {
                text.isEmpty() -> {
                    keyError = null
                    onValidityChange(true)
                    onKeyChange(null)
                }

                text.matches(keyRegex) -> {
                    keyError = null
                    try {
                        val normalized = text
                            .replace(" ", "")
                            .replace("-", "")
                            .chunked(2)
                            .map { it.toInt(16).toByte() }
                            .toByteArray()
                        onValidityChange(true)
                        onKeyChange(normalized)
                    } catch (_: Exception) {
                        keyError = invalidFormatLabel
                        onValidityChange(false)
                    }
                }

                // Leaves the stored key alone: a typo must not delete it, but it blocks saving.
                else -> {
                    keyError = expectedFormatLabel
                    onValidityChange(false)
                }
            }
        },
        label = { Text(text = label) },
        placeholder = {
            Text(
                text = stringResource(R.string.general_example_label, exampleKey),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        isError = keyError != null,
        enabled = enabled,
        supportingText = { Text(text = keyError ?: description) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SignalQualityCard(
    minimumSignalQuality: Float,
    onSignalQualityChange: (Float) -> Unit,
    enabled: Boolean,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val clamped = minimumSignalQuality.coerceIn(0f, 1f)
    val percentage = (clamped * 100).toInt()

    ProfileSectionCard(
        icon = Icons.TwoTone.SettingsInputAntenna,
        title = stringResource(R.string.profiles_min_signal_quality_title),
        description = stringResource(
            if (expanded) R.string.profiles_signal_quality_description
            else R.string.profiles_min_signal_quality_summary
        ),
        headerEnd = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileStatusChip(label = "$percentage%", isPositive = false)
                Spacer(modifier = Modifier.width(4.dp))
                ExpandIndicator(expanded)
            }
        },
        onHeaderClick = { expanded = !expanded },
        content = if (expanded) {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Slider(
                        value = clamped * 100f,
                        onValueChange = { onSignalQualityChange(it / 100f) },
                        valueRange = 0f..100f,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "$percentage%",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.profiles_signal_quality_min_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.profiles_signal_quality_max_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else null,
    )
}

@Composable
private fun UnsavedChangesDialog(
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(text = stringResource(R.string.general_unsaved_changes_title)) },
        text = { Text(text = stringResource(R.string.general_unsaved_changes_message)) },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text(text = stringResource(R.string.general_save_and_exit_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDiscard) {
                Text(text = stringResource(R.string.general_discard_action))
            }
        },
    )
}

private val previewBondedItems = listOf(
    DeviceProfileCreationViewModel.BondedDeviceItem(
        device = BluetoothDevice2(address = "AA:BB:CC:DD:EE:FF", name = "AirPods Pro", seenFirstAt = java.time.Instant.EPOCH),
        claimedByProfile = null,
        isApple = true,
    ),
    DeviceProfileCreationViewModel.BondedDeviceItem(
        device = BluetoothDevice2(address = "11:22:33:44:55:66", name = "Car Audio", seenFirstAt = java.time.Instant.EPOCH),
        claimedByProfile = null,
    ),
)

@Composable
private fun PreviewScreen(state: DeviceProfileCreationViewModel.State) = DeviceProfileCreationScreen(
    state = state,
    onBack = {},
    onSave = {},
    onDelete = {},
    onNameChange = {},
    onModelChange = {},
    onDeviceChange = {},
    onIdentityKeyChange = {},
    onEncryptionKeyChange = {},
    onSignalQualityChange = {},
    onKeyGuide = {},
)

@Preview2
@Composable
private fun DeviceProfileCreationScreenUnpairedPreview() = PreviewWrapper {
    PreviewScreen(
        DeviceProfileCreationViewModel.State(
            isEditMode = true,
            name = "My Headphones",
            nameError = null,
            selectedModel = PodModel.UNKNOWN,
            availableModels = PodModel.entries,
            identityKey = null,
            encryptionKey = null,
            selectedDevice = null,
            bondedDeviceItems = previewBondedItems,
            minimumSignalQuality = 0.15f,
            canSave = false,
        )
    )
}

@Preview2
@Composable
private fun DeviceProfileCreationScreenSelectedPreview() = PreviewWrapper {
    PreviewScreen(
        DeviceProfileCreationViewModel.State(
            isEditMode = true,
            name = "AirPods Pro",
            nameError = null,
            selectedModel = PodModel.UNKNOWN,
            availableModels = PodModel.entries,
            identityKey = null,
            encryptionKey = null,
            selectedDevice = previewBondedItems.first().device,
            bondedDeviceItems = previewBondedItems,
            minimumSignalQuality = 0.15f,
            canSave = true,
            deviceLink = DeviceProfileCreationViewModel.DeviceLinkStatus.LINK_ON_SAVE,
        )
    )
}

@Preview2
@Composable
private fun DeviceProfileCreationScreenLinkedPreview() = PreviewWrapper {
    PreviewScreen(
        DeviceProfileCreationViewModel.State(
            isEditMode = true,
            name = "AirPods Pro",
            nameError = null,
            selectedModel = PodModel.AIRPODS_PRO2,
            availableModels = PodModel.entries,
            identityKey = ByteArray(16) { it.toByte() },
            encryptionKey = ByteArray(16) { (15 - it).toByte() },
            selectedDevice = previewBondedItems.first().device,
            bondedDeviceItems = previewBondedItems,
            minimumSignalQuality = 0.35f,
            canSave = false,
            deviceLink = DeviceProfileCreationViewModel.DeviceLinkStatus.LINKED,
        )
    )
}

@Composable
private fun DeleteConfirmationDialog(
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(text = stringResource(R.string.profiles_delete_title)) },
        text = { Text(text = stringResource(R.string.profiles_delete_message)) },
        confirmButton = {
            TextButton(onClick = onDelete) {
                Text(text = stringResource(R.string.profiles_delete_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(text = stringResource(R.string.general_cancel_action))
            }
        },
    )
}

private const val KEY_FIELD_IDENTITY = "identity"
private const val KEY_FIELD_ENCRYPTION = "encryption"
