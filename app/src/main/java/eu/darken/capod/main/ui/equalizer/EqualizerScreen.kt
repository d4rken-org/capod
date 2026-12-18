package eu.darken.capod.main.ui.equalizer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.twotone.RestartAlt
import androidx.compose.material.icons.twotone.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.common.navigation.NavigationEventHandler
import eu.darken.capod.common.settings.InfoBoxType
import eu.darken.capod.common.settings.SettingsInfoBox
import eu.darken.capod.common.settings.SettingsSwitchItem
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting

@Composable
fun EqualizerScreenHost(
    profileId: String,
    vm: EqualizerViewModel = hiltViewModel(),
) {
    NavigationEventHandler(vm)

    LaunchedEffect(profileId) { vm.initialize(profileId) }

    val snackbarHostState = remember { SnackbarHostState() }
    val sendFailedTemplate = stringResource(R.string.device_settings_send_failed, "%1\$s")

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is EqualizerViewModel.Event.SendFailed -> {
                    snackbarHostState.showSnackbar(
                        sendFailedTemplate.format(event.message ?: ""),
                    )
                }
            }
        }
    }

    val state by vm.state.collectAsStateWithLifecycle(initialValue = null)
    val currentState = state ?: return

    val isAapConnected = currentState.device?.isAapConnected == true
    var hasSeenAapConnected by rememberSaveable(profileId) { mutableStateOf(false) }
    var didAutoNavigate by rememberSaveable(profileId) { mutableStateOf(false) }
    LaunchedEffect(profileId, isAapConnected) {
        if (isAapConnected) {
            hasSeenAapConnected = true
        } else if (hasSeenAapConnected && !didAutoNavigate) {
            didAutoNavigate = true
            vm.navUp()
        }
    }

    EqualizerScreen(
        state = currentState,
        snackbarHostState = snackbarHostState,
        onNavigateUp = { vm.navUp() },
        onEnabledChange = { vm.setEnabled(it) },
        onLowChange = { vm.setLow(it) },
        onMidChange = { vm.setMid(it) },
        onHighChange = { vm.setHigh(it) },
        onReset = { vm.resetToNeutral() },
        onPreset = { vm.applyPreset(it) },
        onUpgrade = { vm.upgrade() },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    state: EqualizerViewModel.State,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNavigateUp: () -> Unit,
    onEnabledChange: (Boolean) -> Unit = {},
    onLowChange: (Int) -> Unit = {},
    onMidChange: (Int) -> Unit = {},
    onHighChange: (Int) -> Unit = {},
    onReset: () -> Unit = {},
    onPreset: (EqPreset) -> Unit = {},
    onUpgrade: () -> Unit = {},
) {
    var showResetDialog by remember { mutableStateOf(false) }

    val draft = state.draft
    val locked = state.isUpgradeLocked
    val canEdit = state.isAapReady && !locked
    val bandsEnabled = canEdit && draft?.enabled == true

    LaunchedEffect(canEdit) {
        if (!canEdit) showResetDialog = false
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    onReset()
                    showResetDialog = false
                }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            text = { Text(stringResource(R.string.device_settings_equalizer_reset_confirm_message)) },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.device_settings_equalizer_label)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.TwoTone.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    if (draft != null) {
                        IconButton(
                            onClick = { showResetDialog = true },
                            enabled = canEdit,
                        ) {
                            Icon(
                                imageVector = Icons.TwoTone.RestartAlt,
                                contentDescription = stringResource(R.string.device_settings_equalizer_reset_label),
                            )
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = paddingValues,
        ) {
            if (draft == null) {
                item("unavailable") {
                    SettingsInfoBox(
                        text = stringResource(R.string.device_settings_equalizer_unavailable_description),
                    )
                }
            } else {
                val preset = draft.matchingPreset()
                item("state") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 2.dp,
                    ) {
                        SettingsSwitchItem(
                            icon = Icons.TwoTone.Tune,
                            title = stringResource(R.string.device_settings_equalizer_label),
                            subtitle = when {
                                !draft.enabled -> stringResource(R.string.device_settings_equalizer_caption_default)
                                preset != null -> stringResource(
                                    R.string.device_settings_equalizer_caption_preset,
                                    stringResource(preset.labelRes),
                                )
                                else -> stringResource(R.string.device_settings_equalizer_caption_custom)
                            },
                            checked = draft.enabled,
                            onCheckedChange = onEnabledChange,
                            enabled = state.isAapReady,
                            requiresUpgrade = locked,
                            onUpgrade = onUpgrade,
                        )
                    }
                }
                item("faders") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 2.dp,
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Box {
                                EqFaders(
                                    levels = listOf(draft.low, draft.mid, draft.high),
                                    names = listOf(
                                        stringResource(R.string.device_settings_equalizer_band_low),
                                        stringResource(R.string.device_settings_equalizer_band_mid),
                                        stringResource(R.string.device_settings_equalizer_band_high),
                                    ),
                                    enabled = bandsEnabled,
                                    active = draft.enabled,
                                    dimmed = locked,
                                    onLevelChange = { band, level ->
                                        when (band) {
                                            0 -> onLowChange(level)
                                            1 -> onMidChange(level)
                                            else -> onHighChange(level)
                                        }
                                    },
                                )
                                if (locked) {
                                    // Read-only for free users: a drag would move a knob that never lands.
                                    val upgradeLabel = stringResource(R.string.common_feature_requires_pro_msg)
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .semantics { contentDescription = upgradeLabel }
                                            .clickable(
                                                onClickLabel = stringResource(R.string.general_upgrade_action),
                                                role = Role.Button,
                                                onClick = onUpgrade,
                                            ),
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .alpha(if (locked) 0.6f else 1f),
                            ) {
                                EqPreset.entries.forEach { entry ->
                                    FilterChip(
                                        selected = draft.enabled && entry == preset,
                                        onClick = { onPreset(entry) },
                                        enabled = state.isAapReady,
                                        label = { Text(stringResource(entry.labelRes)) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (canEdit && state.hasPendingWrite) {
                    item("pending") {
                        SettingsInfoBox(
                            text = stringResource(R.string.device_settings_equalizer_pending_note),
                            type = InfoBoxType.WARNING,
                        )
                    }
                }
            }

            item("bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

internal fun previewEqualizerState(
    customEq: AapSetting.CustomEq?,
    isPro: Boolean = true,
    hasPendingWrite: Boolean = false,
) = EqualizerViewModel.State(
    device = PodDevice(
        profileId = "preview",
        label = "My AirPods Pro",
        ble = MockPodDataProvider.airPodsProWithKeys(),
        aap = AapPodState(
            connectionState = AapPodState.ConnectionState.READY,
            settings = buildMap {
                if (customEq != null) put(AapSetting.CustomEq::class, customEq)
            },
        ),
    ),
    isUpgradeLocked = !isPro,
    isAapReady = true,
    hasPendingWrite = hasPendingWrite,
    deviceState = customEq,
    draft = customEq,
)

@Preview2
@Composable
private fun EqualizerScreenUnavailablePreview() = PreviewWrapper {
    EqualizerScreen(
        state = previewEqualizerState(customEq = null),
        onNavigateUp = {},
    )
}

@Preview2
@Composable
private fun EqualizerScreenCustomPreview() = PreviewWrapper {
    EqualizerScreen(
        state = previewEqualizerState(
            customEq = AapSetting.CustomEq(enabled = true, low = 62, mid = 50, high = 42),
        ),
        onNavigateUp = {},
    )
}

@Preview2
@Composable
private fun EqualizerScreenOffPreview() = PreviewWrapper {
    EqualizerScreen(
        state = previewEqualizerState(
            customEq = AapSetting.CustomEq(enabled = false, low = 62, mid = 50, high = 42),
        ),
        onNavigateUp = {},
    )
}

@Preview2
@Composable
private fun EqualizerScreenPendingPreview() = PreviewWrapper {
    EqualizerScreen(
        state = previewEqualizerState(
            customEq = AapSetting.CustomEq(enabled = true, low = 70, mid = 50, high = 30),
            hasPendingWrite = true,
        ),
        onNavigateUp = {},
    )
}
