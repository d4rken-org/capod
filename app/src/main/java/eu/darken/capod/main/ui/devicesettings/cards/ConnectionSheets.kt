package eu.darken.capod.main.ui.devicesettings.cards

import android.os.Build
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.BluetoothAudio
import androidx.compose.material.icons.twotone.BluetoothConnected
import androidx.compose.material.icons.twotone.SettingsBluetooth
import androidx.compose.material.icons.twotone.Sensors
import androidx.compose.material.icons.twotone.SensorsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.ConnectionStatus

@Composable
internal fun connectionStatusLabel(status: ConnectionStatus): String = stringResource(
    when (status) {
        ConnectionStatus.NOT_NEARBY -> R.string.device_settings_status_not_nearby
        ConnectionStatus.NEARBY -> R.string.device_settings_status_nearby
        ConnectionStatus.CONNECTING -> R.string.device_settings_status_connecting
        ConnectionStatus.CONNECTED -> R.string.device_settings_status_connected
        ConnectionStatus.DIRECTLY_CONNECTED -> R.string.device_settings_status_directly_connected
    }
)

@Composable
internal fun ConnectionStatusIcon(
    status: ConnectionStatus,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    Icon(
        imageVector = when (status) {
            ConnectionStatus.NOT_NEARBY -> Icons.TwoTone.SensorsOff
            ConnectionStatus.NEARBY -> Icons.TwoTone.Sensors
            ConnectionStatus.CONNECTING -> Icons.TwoTone.SettingsBluetooth
            ConnectionStatus.CONNECTED -> Icons.TwoTone.BluetoothAudio
            ConnectionStatus.DIRECTLY_CONNECTED -> Icons.TwoTone.BluetoothConnected
        },
        contentDescription = contentDescription,
        tint = when (status) {
            ConnectionStatus.NOT_NEARBY, ConnectionStatus.NEARBY -> MaterialTheme.colorScheme.onSurfaceVariant
            ConnectionStatus.CONNECTING, ConnectionStatus.CONNECTED -> MaterialTheme.colorScheme.onSurface
            ConnectionStatus.DIRECTLY_CONNECTED -> MaterialTheme.colorScheme.primary
        },
        modifier = modifier,
    )
}

@Composable
internal fun ConnectionInfoBottomSheet(
    status: ConnectionStatus,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        ConnectionInfoContent(status)
    }
}

@VisibleForTesting
@Composable
internal fun ConnectionInfoContent(status: ConnectionStatus) {
    // While the direct link is being set up, the device already counts as connected.
    val current = if (status == ConnectionStatus.CONNECTING) ConnectionStatus.CONNECTED else status
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.device_settings_connection_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        listOf(
            ConnectionStatus.NOT_NEARBY to R.string.device_settings_connection_not_nearby_description,
            ConnectionStatus.NEARBY to R.string.device_settings_connection_nearby_description,
            ConnectionStatus.CONNECTED to R.string.device_settings_connection_connected_description,
            ConnectionStatus.DIRECTLY_CONNECTED to R.string.device_settings_connection_directly_connected_description,
        ).forEach { (rowStatus, descriptionRes) ->
            ConnectionInfoRow(
                status = rowStatus,
                description = stringResource(descriptionRes),
                isCurrent = rowStatus == current,
                note = if (rowStatus == ConnectionStatus.CONNECTED && status == ConnectionStatus.CONNECTING) {
                    stringResource(R.string.device_settings_connection_connecting_note)
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun ConnectionInfoRow(
    status: ConnectionStatus,
    description: String,
    isCurrent: Boolean,
    note: String? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { selected = isCurrent }
            .then(
                if (isCurrent) {
                    Modifier.background(MaterialTheme.colorScheme.surfaceVariant, shape)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ConnectionStatusIcon(
                status = status,
                contentDescription = null,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(18.dp),
            )
            Text(
                text = connectionStatusLabel(status),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isCurrent) FontWeight.Bold else null,
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (note != null) {
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun AapRequirementBottomSheet(
    hadAapSessionBefore: Boolean,
    onOpenTechnicalDetails: () -> Unit,
    onDismiss: () -> Unit,
    sdkInt: Int = Build.VERSION.SDK_INT,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        AapRequirementContent(
            hadAapSessionBefore = hadAapSessionBefore,
            sdkInt = sdkInt,
            onOpenTechnicalDetails = onOpenTechnicalDetails,
            onDismiss = onDismiss,
        )
    }
}

/** Why the direct connection may be missing on this phone. */
@StringRes
internal fun aapRequirementVersionHint(hadAapSessionBefore: Boolean, sdkInt: Int): Int = when {
    hadAapSessionBefore -> R.string.device_settings_aap_requirement_worked_before
    // Android 16 is API 36, Android 17 is API 37.
    sdkInt < 36 -> R.string.device_settings_aap_requirement_android_old
    sdkInt == 36 -> R.string.device_settings_aap_requirement_android_16
    else -> R.string.device_settings_aap_requirement_android_new
}

@VisibleForTesting
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AapRequirementContent(
    hadAapSessionBefore: Boolean,
    sdkInt: Int,
    onOpenTechnicalDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.device_settings_more_settings_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.device_settings_aap_requirement_intro),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(aapRequirementVersionHint(hadAapSessionBefore, sdkInt)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.device_settings_aap_requirement_one_app),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.device_settings_aap_requirement_reactions),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onOpenTechnicalDetails) {
                Text(stringResource(R.string.device_settings_aap_requirement_details_action))
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.device_settings_aap_requirement_dismiss_action))
            }
        }
    }
}

@Preview2
@Composable
private fun ConnectionInfoContentPreview() = PreviewWrapper {
    ConnectionInfoContent(status = ConnectionStatus.CONNECTED)
}

@Preview2
@Composable
private fun AapRequirementContentAndroid16Preview() = PreviewWrapper {
    AapRequirementContent(hadAapSessionBefore = false, sdkInt = 36, onOpenTechnicalDetails = {}, onDismiss = {})
}

@Preview2
@Composable
private fun AapRequirementContentWorkedBeforePreview() = PreviewWrapper {
    AapRequirementContent(hadAapSessionBefore = true, sdkInt = 37, onOpenTechnicalDetails = {}, onDismiss = {})
}
