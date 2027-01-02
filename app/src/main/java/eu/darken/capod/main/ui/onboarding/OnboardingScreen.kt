package eu.darken.capod.main.ui.onboarding

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.OpenInNew
import androidx.compose.material.icons.twotone.BatteryStd
import androidx.compose.material.icons.twotone.Bluetooth
import androidx.compose.material.icons.twotone.Cancel
import androidx.compose.material.icons.twotone.CheckCircle
import androidx.compose.material.icons.twotone.Headphones
import androidx.compose.material.icons.twotone.PlayCircle
import androidx.compose.material.icons.twotone.Stars
import androidx.compose.material.icons.twotone.SurroundSound
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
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
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.common.tryStartActivity
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel
import eu.darken.capod.main.ui.devicesettings.cards.aapRequirementVersionHint
import eu.darken.capod.main.ui.devicesettings.cards.connectionStatusLabel
import eu.darken.capod.main.ui.overview.PermissionCardItem
import eu.darken.capod.main.ui.overview.cards.BluetoothDisabledCard
import eu.darken.capod.main.ui.overview.cards.PermissionCard
import eu.darken.capod.main.ui.overview.cards.components.DeviceConnectionBadge
import eu.darken.capod.main.ui.overview.cards.components.IconTitleCard
import eu.darken.capod.main.ui.overview.cards.rememberPermissionRequestLauncher
import eu.darken.capod.main.ui.overview.toPermissionCards
import eu.darken.capod.monitor.core.BleKeyState
import eu.darken.capod.monitor.core.ConnectionState
import eu.darken.capod.profiles.ui.creation.DeviceLinkCard
import eu.darken.capod.profiles.ui.creation.DeviceProfileCreationViewModel
import eu.darken.capod.profiles.ui.creation.PairedDeviceCard
import eu.darken.capod.profiles.ui.creation.ProfileSectionCard
import eu.darken.capod.profiles.ui.creation.ProfileStatusChip
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import kotlin.math.roundToInt

private const val PAGE_COUNT = 4
private const val PAGE_ACCESS = 2
private const val PAGE_DEVICE = 3

@Composable
fun OnboardingScreenHost(vm: OnboardingViewModel = hiltViewModel()) {
    ErrorEventHandler(vm)
    NavigationEventHandler(vm)

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val companionLinkFailedMessage = stringResource(R.string.overview_companion_link_failed_message)
    val companionUnlinkFailedMessage = stringResource(R.string.profiles_device_link_unlink_failed_message)

    val permissionLauncher = rememberPermissionRequestLauncher { results, shouldShowRationale ->
        vm.onPermissionResult(results = results, shouldShowRationale = shouldShowRationale)
    }
    LaunchedEffect(Unit) {
        vm.requestPermissionEvent.collect { card ->
            permissionLauncher.launch(card.permissions.map { it.permissionId }.toTypedArray())
        }
    }

    val companionLinkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val launchFailed = result.resultCode == Activity.RESULT_CANCELED &&
                result.data?.hasExtra(ActivityResultContracts.StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION) == true
        vm.onCompanionLinkResult(launchFailed)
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

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }

    val state by vm.state.collectAsStateWithLifecycle(initialValue = null)
    val currentState = state ?: return

    OnboardingScreen(
        state = currentState,
        snackbarHostState = snackbarHostState,
        onBluetoothSettings = { context.tryStartActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        onPrivacyPolicy = { vm.openPrivacyPolicy() },
        onRequestPermission = { vm.requestPermission(it) },
        onOpenAppSettings = {
            context.tryStartActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
            )
        },
        onDeviceChange = { vm.selectDevice(it) },
        onSaveDevice = { vm.saveDevice() },
        onLinkCompanion = { vm.linkCompanion() },
        onUnlinkCompanion = { vm.unlinkCompanion() },
        onAapCompatibility = { vm.openAapCompatibility() },
        onFinish = { vm.finishOnboarding() },
    )
}

@Composable
fun OnboardingScreen(
    onBluetoothSettings: () -> Unit,
    onPrivacyPolicy: () -> Unit,
    onFinish: () -> Unit,
    state: OnboardingViewModel.State = OnboardingViewModel.State(),
    onRequestPermission: (PermissionCardItem) -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onDeviceChange: (BluetoothDevice2?) -> Unit = {},
    onSaveDevice: () -> Unit = {},
    onLinkCompanion: () -> Unit = {},
    onUnlinkCompanion: () -> Unit = {},
    onAapCompatibility: () -> Unit = {},
    initialPage: Int = 0,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val lastPage = PAGE_COUNT - 1
    // Targets are fixed per page: a second tap during the slide must not skip the page sliding in.
    val goTo: (Int) -> Unit = { page -> scope.launch { pagerState.animateScrollToPage(page) } }
    val skipPage = pagerState.settledPage

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    val canSkip = !pagerState.isScrollInProgress && when (skipPage) {
        PAGE_ACCESS -> state.canSkipAccess
        PAGE_DEVICE -> state.canSkipDevice
        else -> true
    }

    Scaffold(snackbarHost = { SnackbarHost(hostState = snackbarHostState) }) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
        ) {
            OnboardingProgressBar(
                currentPage = pagerState.currentPage,
                pageCount = PAGE_COUNT,
                onSkip = when {
                    !canSkip -> null
                    skipPage < lastPage -> { { goTo(skipPage + 1) } }
                    else -> onFinish
                },
            )

            Spacer(modifier = Modifier.height(8.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                userScrollEnabled = false,
            ) { page ->
                when (page) {
                    0 -> WelcomePage(
                        onBluetoothSettings = onBluetoothSettings,
                        onContinue = { goTo(1) },
                    )

                    1 -> PrivacyPage(
                        onPrivacyPolicy = onPrivacyPolicy,
                        onContinue = { goTo(PAGE_ACCESS) },
                    )

                    PAGE_ACCESS -> AccessPage(
                        state = state,
                        onRequestPermission = onRequestPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        onContinue = { goTo(PAGE_DEVICE) },
                    )

                    else -> DevicePage(
                        state = state,
                        // The picker opens once the page has settled.
                        openPicker = pagerState.settledPage == PAGE_DEVICE && state.selectedDevice == null &&
                            !state.isDeviceSaved,
                        isCurrentPage = { pagerState.targetPage == PAGE_DEVICE },
                        onBluetoothSettings = onBluetoothSettings,
                        onRequestPermission = onRequestPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        onDeviceChange = onDeviceChange,
                        onLinkCompanion = onLinkCompanion,
                        onUnlinkCompanion = onUnlinkCompanion,
                        onAapCompatibility = onAapCompatibility,
                        onSave = onSaveDevice,
                        onFinish = onFinish,
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomePage(
    onBluetoothSettings: () -> Unit,
    onContinue: () -> Unit,
) = OnboardingPage(onContinue = onContinue) {
    OnboardingPageHeader(
        title = stringResource(R.string.onboarding_welcome_title),
        message = stringResource(R.string.onboarding_body1),
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = stringResource(R.string.onboarding_body2),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
    )

    Spacer(modifier = Modifier.height(24.dp))

    OnboardingInfoCard(
        icon = Icons.TwoTone.Bluetooth,
        title = stringResource(R.string.onboarding_pairing_title),
        description = stringResource(R.string.onboarding_pairing_description),
        action = stringResource(R.string.general_open_bluetooth_settings_action) to onBluetoothSettings,
    )

    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
private fun PrivacyPage(
    onPrivacyPolicy: () -> Unit,
    onContinue: () -> Unit,
) = OnboardingPage(onContinue = onContinue) {
    OnboardingPageHeader(
        title = stringResource(R.string.onboarding_privacy_title),
        message = stringResource(R.string.onboarding_body3),
        messageAlpha = 0.8f,
    )

    Spacer(modifier = Modifier.height(16.dp))

    OutlinedButton(
        onClick = onPrivacyPolicy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = stringResource(R.string.onboarding_privacy_read_action))
    }

    Spacer(modifier = Modifier.height(24.dp))

    OnboardingInfoCard(
        icon = Icons.TwoTone.Stars,
        title = stringResource(R.string.onboarding_pro_title),
        description = stringResource(R.string.onboarding_body4),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
    )

    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
private fun AccessPage(
    state: OnboardingViewModel.State,
    onRequestPermission: (PermissionCardItem) -> Unit,
    onOpenAppSettings: () -> Unit,
    onContinue: () -> Unit,
) = OnboardingPage(
    onContinue = onContinue,
    continueEnabled = state.canContinueFromAccess,
    topAligned = true,
) {
    OnboardingPageHeader(
        title = stringResource(R.string.onboarding_access_title),
        message = stringResource(R.string.onboarding_access_message),
        messageAlpha = 0.8f,
    )

    Spacer(modifier = Modifier.height(24.dp))

    if (state.permissionCards.isEmpty()) {
        OnboardingInfoCard(
            icon = Icons.TwoTone.CheckCircle,
            title = stringResource(R.string.onboarding_access_done_title),
            description = stringResource(R.string.onboarding_access_done_description),
        )
        Spacer(modifier = Modifier.height(16.dp))
    }

    state.permissionCards.forEach { card ->
        key(card.key) {
            PermissionCard(
                item = card,
                onRequest = onRequestPermission,
                onOpenAppSettings = onOpenAppSettings,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun DevicePage(
    state: OnboardingViewModel.State,
    openPicker: Boolean,
    isCurrentPage: () -> Boolean,
    onBluetoothSettings: () -> Unit,
    onRequestPermission: (PermissionCardItem) -> Unit,
    onOpenAppSettings: () -> Unit,
    onDeviceChange: (BluetoothDevice2?) -> Unit,
    onLinkCompanion: () -> Unit,
    onUnlinkCompanion: () -> Unit,
    onAapCompatibility: () -> Unit,
    onSave: () -> Unit,
    onFinish: () -> Unit,
) {
    // Android 12+ refuses to list paired devices without BLUETOOTH_CONNECT. The card still requests its whole group.
    val accessCard = state.permissionCards.firstOrNull { Permission.BLUETOOTH_CONNECT in it.permissions }
    val saved = state.isDeviceSaved
    val scrollState = rememberScrollState()
    OnboardingPage(
        onContinue = if (saved) onFinish else onSave,
        continueEnabled = if (saved) state.canFinishDevice else state.canSaveDevice && accessCard == null,
        continueLabelRes = if (saved) R.string.general_done_action else R.string.general_save_action,
        topAligned = true,
        scrollState = scrollState,
    ) {
        DevicePageContent(
            state = state,
            scrollState = scrollState,
            accessCard = accessCard,
            openPicker = openPicker,
            isCurrentPage = isCurrentPage,
            onBluetoothSettings = onBluetoothSettings,
            onRequestPermission = onRequestPermission,
            onOpenAppSettings = onOpenAppSettings,
            onDeviceChange = onDeviceChange,
            onLinkCompanion = onLinkCompanion,
            onUnlinkCompanion = onUnlinkCompanion,
            onAapCompatibility = onAapCompatibility,
        )
    }
}

@Composable
private fun ColumnScope.DevicePageContent(
    state: OnboardingViewModel.State,
    scrollState: ScrollState,
    accessCard: PermissionCardItem?,
    openPicker: Boolean,
    isCurrentPage: () -> Boolean,
    onBluetoothSettings: () -> Unit,
    onRequestPermission: (PermissionCardItem) -> Unit,
    onOpenAppSettings: () -> Unit,
    onDeviceChange: (BluetoothDevice2?) -> Unit,
    onLinkCompanion: () -> Unit,
    onUnlinkCompanion: () -> Unit,
    onAapCompatibility: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Clear of the top fade, with the field's floating label inside the fade-free area.
    val margin = with(LocalDensity.current) { (FadeHeight + 8.dp).roundToPx() }

    // The menu opens below the field when there is room. With the header above it there often isn't, and it would
    // open upward over the header with its last entries scrolled out, so the field is lifted to the top first.
    // The room for it isn't saved: it only makes sense together with the open menu.
    val picker = remember { PickerAnchor() }
    var roomForPicker by remember { mutableStateOf(false) }
    var scrollBeforePicker by remember { mutableIntStateOf(0) }
    var pickerGeneration by remember { mutableIntStateOf(0) }
    val liftPicker: suspend () -> Boolean = lift@{
        pickerGeneration++
        withFrameNanos { }
        val target = (picker.fieldTopInContent() ?: return@lift isCurrentPage()) - margin
        // Reopened while still lowering: return to where the page was before the first opening.
        if (!roomForPicker) scrollBeforePicker = scrollState.value
        roomForPicker = true
        withTimeoutOrNull(1_000) { snapshotFlow { scrollState.maxValue }.first { it >= target } }
        // Touches during the short lift would stop it halfway and open the menu from there.
        scrollState.animateExclusivelyTo(target)
        // Back during the lift slides to the previous step; the menu mustn't open on the way out.
        isCurrentPage()
    }
    val lowerPicker: () -> Unit = {
        if (roomForPicker) {
            val generation = ++pickerGeneration
            scope.launch {
                try {
                    // A drag cutting the lowering short would drop the room under the finger and snap the page.
                    scrollState.animateExclusivelyTo(scrollBeforePicker)
                } finally {
                    if (generation == pickerGeneration) roomForPicker = false
                }
            }
        }
    }

    // The connection result appears below the cards, so it is scrolled into view when it shows up or changes, and
    // when the link card above it changes. Once the user dragged the page after it appeared, it stays where they
    // put it.
    var resultTop by remember { mutableIntStateOf(0) }
    var resultBottom by remember { mutableIntStateOf(0) }
    var userScrolledSinceResult by remember { mutableStateOf(false) }
    val resultShown by rememberUpdatedState(state.connectionStatus != null)
    LaunchedEffect(scrollState) {
        scrollState.interactionSource.interactions.collect {
            if (it is DragInteraction.Start && resultShown) userScrolledSinceResult = true
        }
    }
    LaunchedEffect(state.connectionStatus != null, state.capability, state.deviceLink, roomForPicker) {
        // While the picker holds the page, its room would skew the target and its lift blocks other scrolling.
        if (state.connectionStatus == null || roomForPicker || userScrolledSinceResult) return@LaunchedEffect
        withFrameNanos { }
        withTimeoutOrNull(1_000) {
            snapshotFlow { resultBottom > 0 && scrollState.viewportSize > 0 }.first { it }
        } ?: return@LaunchedEffect
        val viewport = scrollState.viewportSize
        if (resultBottom + margin <= scrollState.value + viewport) return@LaunchedEffect
        val target = minOf(resultTop - margin, resultBottom + margin - viewport)
        scrollState.animateScrollTo(target.coerceIn(0, scrollState.maxValue))
    }

    OnboardingPageHeader(title = stringResource(R.string.onboarding_device_title))

    Spacer(modifier = Modifier.height(24.dp))

    // The permission comes first; Bluetooth settings only help once it is granted.
    if (!state.isBluetoothEnabled && accessCard == null) {
        BluetoothDisabledCard(onBluetoothSettings = onBluetoothSettings)
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (accessCard != null) {
        PermissionCard(
            item = accessCard,
            onRequest = onRequestPermission,
            onOpenAppSettings = onOpenAppSettings,
        )
    } else {
        // Locked once saved: a different device changes the profile's device in the profile editor.
        PairedDeviceCard(
            enabled = !state.isSaving && !state.isDeviceSaved,
            selectedDevice = state.selectedDevice,
            bondedDeviceItems = state.bondedDeviceItems,
            openPicker = openPicker,
            onDeviceChange = onDeviceChange,
            onOpenBluetoothSettings = onBluetoothSettings,
            modifier = Modifier.onPlaced { picker.card = it },
            beforeExpand = liftPicker,
            onCollapse = lowerPicker,
            onFieldPlaced = { picker.field = it },
        )
    }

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

    state.connectionStatus?.let { status ->
        Spacer(modifier = Modifier.height(16.dp))
        ConnectionCard(
            status = status,
            badge = state.connectionBadge,
            capability = state.capability,
            hadAapSessionBefore = state.hadAapSessionBefore,
            onAapCompatibility = onAapCompatibility,
            modifier = Modifier.onPlaced {
                resultTop = it.positionInParent().y.roundToInt()
                resultBottom = resultTop + it.size.height
            },
        )
    }

    Spacer(modifier = Modifier.height(24.dp))

    if (roomForPicker) {
        // Lets the page scroll the picker's field up to the top even when the content below it is short.
        Spacer(modifier = Modifier.height(with(LocalDensity.current) { scrollState.viewportSize.toDp() }))
    }
}

/** Animates to [target] without letting touches interrupt. */
private suspend fun ScrollState.animateExclusivelyTo(target: Int) {
    val delta = (target.coerceIn(0, maxValue) - value).toFloat()
    scroll(MutatePriority.PreventUserInput) {
        var consumed = 0f
        animate(0f, delta) { current, _ -> consumed += scrollBy(current - consumed) }
    }
}

/** Where the picker's field sits in the page's scroll content; the card is a direct child of that content. */
private class PickerAnchor {
    var card: LayoutCoordinates? = null
    var field: LayoutCoordinates? = null

    fun fieldTopInContent(): Int? {
        val card = card?.takeIf { it.isAttached } ?: return null
        val field = field?.takeIf { it.isAttached } ?: return null
        val fieldInCard = field.positionInRoot().y - card.positionInRoot().y
        return (card.positionInParent().y + fieldInCard).roundToInt()
    }
}

/** Waits for the AirPods to connect, then shows what works with them on this phone. */
@Composable
private fun ConnectionCard(
    status: DeviceSettingsViewModel.ConnectionStatus,
    badge: ConnectionState?,
    capability: OnboardingViewModel.Capability?,
    hadAapSessionBefore: Boolean,
    onAapCompatibility: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (capability == null) {
        ProfileSectionCard(
            icon = Icons.TwoTone.Headphones,
            title = stringResource(R.string.device_settings_connection_title),
            modifier = modifier,
            description = stringResource(R.string.onboarding_device_connection_waiting_description),
            leading = {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.5.dp,
                )
            },
            headerEnd = { ProfileStatusChip(label = connectionStatusLabel(status), isPositive = false) },
        )
        return
    }

    val withAap = capability == OnboardingViewModel.Capability.WITH_AAP
    ProfileSectionCard(
        icon = Icons.TwoTone.Headphones,
        title = stringResource(R.string.onboarding_device_capability_title),
        modifier = modifier,
        description = stringResource(
            if (withAap) R.string.device_settings_connection_directly_connected_description
            else R.string.device_settings_connection_connected_description
        ),
    ) {
        CapabilityRow(
            icon = Icons.TwoTone.BatteryStd,
            label = stringResource(R.string.onboarding_device_capability_battery_label),
            available = true,
        )
        CapabilityRow(
            icon = Icons.TwoTone.PlayCircle,
            label = stringResource(R.string.onboarding_device_capability_play_pause_label),
            available = true,
        )
        CapabilityRow(
            icon = Icons.TwoTone.SurroundSound,
            label = stringResource(R.string.onboarding_device_capability_settings_label),
            available = withAap,
            details = if (withAap) {
                emptyList()
            } else {
                listOf(
                    stringResource(R.string.onboarding_device_capability_settings_missing_description),
                    stringResource(aapRequirementVersionHint(hadAapSessionBefore, Build.VERSION.SDK_INT)),
                )
            },
        )
        if (!withAap) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAapCompatibility) {
                    Text(text = stringResource(R.string.onboarding_device_capability_phones_action))
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.TwoTone.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            badge?.let { DeviceConnectionBadge(state = it) }
            Text(
                text = connectionStatusLabel(status),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CapabilityRow(
    icon: ImageVector,
    label: String,
    available: Boolean,
    details: List<String> = emptyList(),
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Icon(
                imageVector = if (available) Icons.TwoTone.CheckCircle else Icons.TwoTone.Cancel,
                contentDescription = stringResource(
                    if (available) R.string.onboarding_device_capability_available_cd
                    else R.string.onboarding_device_capability_unavailable_cd
                ),
                tint = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp),
            )
        }
        details.forEach { detail ->
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/**
 * [topAligned] keeps the header in place while the cards below it change. Positions in [content] are offsets in
 * [scrollState]: the content scrolls up to the progress row, with no padding above it.
 */
@Composable
private fun OnboardingPage(
    onContinue: () -> Unit,
    continueEnabled: Boolean = true,
    @StringRes continueLabelRes: Int = R.string.general_continue_action,
    topAligned: Boolean = false,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    // Previews and screenshot tests render a single frame, so they start visible.
    val inPreview = LocalInspectionMode.current
    var isVisible by remember { mutableStateOf(inPreview) }
    LaunchedEffect(Unit) { isVisible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, bottom = 32.dp),
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(animationSpec = tween(400)) + slideInVertically(
                initialOffsetY = { 30 },
                animationSpec = tween(400),
            ),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .fadeTopWhenScrolled(scrollState),
                contentAlignment = if (topAligned) Alignment.TopCenter else Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.height(32.dp))
                    content()
                }
            }
        }

        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(animationSpec = tween(durationMillis = 400, delayMillis = 200)),
        ) {
            Button(
                onClick = onContinue,
                enabled = continueEnabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(continueLabelRes))
            }
        }
    }
}

private val FadeHeight = 24.dp

/** Content scrolled under the top edge fades out instead of being cut off. */
private fun Modifier.fadeTopWhenScrolled(scrollState: ScrollState): Modifier = this
    .graphicsLayer {
        // Offscreen only while scrolled: the layer clips the cards' side shadows, and the fade needs it only then.
        compositingStrategy = if (scrollState.value > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }
    .drawWithContent {
        drawContent()
        if (scrollState.value > 0) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    endY = FadeHeight.toPx(),
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }

@Composable
private fun OnboardingPageHeader(
    title: String,
    message: String? = null,
    messageAlpha: Float = 1f,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.splash_graphic2),
            contentDescription = null,
            modifier = Modifier.size(120.dp),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )

        if (message != null) {
            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = messageAlpha),
            )
        }
    }
}

@Composable
private fun OnboardingInfoCard(
    icon: ImageVector,
    title: String,
    description: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    action: Pair<String, () -> Unit>? = null,
) = IconTitleCard(
    icon = icon,
    title = title,
    colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
    iconTint = iconTint,
    actions = action?.let { (label, onClick) ->
        { TextButton(onClick = onClick) { Text(text = label) } }
    },
) {
    Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** "N of M", page dots and Skip. Keeps its height where Skip is gone. */
@Composable
private fun OnboardingProgressBar(
    currentPage: Int,
    pageCount: Int,
    onSkip: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.onboarding_progress_step, currentPage + 1, pageCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(pageCount) { index ->
                val isActive = index == currentPage
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(if (isActive) 20.dp else 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                            },
                        ),
                )
            }
        }

        if (onSkip != null) {
            TextButton(onClick = onSkip) {
                Text(text = stringResource(R.string.onboarding_skip_action))
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

@Preview2
@Composable
private fun OnboardingWelcomePreview() = PreviewWrapper {
    OnboardingScreen(onBluetoothSettings = {}, onPrivacyPolicy = {}, onFinish = {})
}

@Preview2
@Composable
private fun OnboardingPrivacyPreview() = PreviewWrapper {
    OnboardingScreen(onBluetoothSettings = {}, onPrivacyPolicy = {}, onFinish = {}, initialPage = 1)
}

private val previewAirPods = BluetoothDevice2(address = "AA:BB:CC:DD:EE:FF", name = "AirPods Pro", seenFirstAt = Instant.EPOCH)

private val previewDeviceState = OnboardingViewModel.State(
    bondedDeviceItems = listOf(
        DeviceProfileCreationViewModel.BondedDeviceItem(device = previewAirPods, claimedByProfile = null, isApple = true),
    ),
)

@Composable
private fun PreviewPage(state: OnboardingViewModel.State, page: Int) = OnboardingScreen(
    state = state,
    onBluetoothSettings = {},
    onPrivacyPolicy = {},
    onFinish = {},
    initialPage = page,
)

@Preview2
@Composable
private fun OnboardingAccessPreview() = PreviewWrapper {
    PreviewPage(
        state = OnboardingViewModel.State(
            permissionCards = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT, Permission.POST_NOTIFICATIONS)
                .toPermissionCards(emptySet()),
        ),
        page = PAGE_ACCESS,
    )
}

@Preview2
@Composable
private fun OnboardingAccessGrantedPreview() = PreviewWrapper {
    PreviewPage(state = OnboardingViewModel.State(), page = PAGE_ACCESS)
}

@Preview2
@Composable
private fun OnboardingDeviceSelectedPreview() = PreviewWrapper {
    PreviewPage(
        state = previewDeviceState.copy(
            selectedDevice = previewAirPods,
            deviceLink = DeviceProfileCreationViewModel.DeviceLinkStatus.LINK_ON_SAVE,
        ),
        page = PAGE_DEVICE,
    )
}

@Preview2
@Composable
private fun OnboardingDeviceAccessMissingPreview() = PreviewWrapper {
    PreviewPage(
        state = OnboardingViewModel.State(
            permissionCards = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT)
                .toPermissionCards(permanentlyDenied = setOf(Permission.BLUETOOTH_SCAN)),
        ),
        page = PAGE_DEVICE,
    )
}

@Preview2
@Composable
private fun OnboardingDeviceWaitingPreview() = PreviewWrapper {
    PreviewPage(
        state = previewDeviceState.copy(
            selectedDevice = previewAirPods,
            savedAddress = previewAirPods.address,
            deviceLink = DeviceProfileCreationViewModel.DeviceLinkStatus.LINKED,
            connectionStatus = DeviceSettingsViewModel.ConnectionStatus.NOT_NEARBY,
        ),
        page = PAGE_DEVICE,
    )
}

@Preview2
@Composable
private fun OnboardingDeviceWithoutAapPreview() = PreviewWrapper {
    PreviewPage(
        state = previewDeviceState.copy(
            selectedDevice = previewAirPods,
            savedAddress = previewAirPods.address,
            connectionStatus = DeviceSettingsViewModel.ConnectionStatus.CONNECTED,
            connectionBadge = ConnectionState(
                hasBleData = true,
                bleKeyState = BleKeyState.NONE,
                isAapReady = false,
                rssiQuality = 0.9f,
            ),
            capability = OnboardingViewModel.Capability.WITHOUT_AAP,
        ),
        page = PAGE_DEVICE,
    )
}
