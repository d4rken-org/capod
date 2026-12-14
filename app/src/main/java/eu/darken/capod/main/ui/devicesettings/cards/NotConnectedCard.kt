package eu.darken.capod.main.ui.devicesettings.cards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.ConnectionStatus

@Composable
internal fun NotConnectedCard(
    isNearby: Boolean,
    isNudgeAvailable: Boolean,
    isForceConnecting: Boolean,
    onConnect: (() -> Unit)?,
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                .compositeOver(MaterialTheme.colorScheme.surface),
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ConnectionStatusIcon(
                    status = if (isNearby) ConnectionStatus.NEARBY else ConnectionStatus.NOT_NEARBY,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Text(
                    text = stringResource(
                        if (isNearby) R.string.device_settings_not_connected_label
                        else R.string.device_settings_status_not_nearby
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    if (isNearby) R.string.device_settings_not_connected_description
                    else R.string.device_settings_connection_not_nearby_description
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (onConnect != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onConnect,
                    enabled = !isForceConnecting,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        text = stringResource(
                            if (isNudgeAvailable) R.string.device_settings_not_connected_connect_action
                            else R.string.device_settings_not_connected_open_settings_action
                        ),
                    )
                }
            }
        }
    }
}

@Preview2
@Composable
private fun NotConnectedCardNudgeAvailablePreview() = PreviewWrapper {
    NotConnectedCard(
        isNearby = true,
        isNudgeAvailable = true,
        isForceConnecting = false,
        onConnect = {},
    )
}

@Preview2
@Composable
private fun NotConnectedCardNudgeUnavailablePreview() = PreviewWrapper {
    NotConnectedCard(
        isNearby = true,
        isNudgeAvailable = false,
        isForceConnecting = false,
        onConnect = {},
    )
}

@Preview2
@Composable
private fun NotConnectedCardForceConnectingPreview() = PreviewWrapper {
    NotConnectedCard(
        isNearby = true,
        isNudgeAvailable = true,
        isForceConnecting = true,
        onConnect = {},
    )
}

@Preview2
@Composable
private fun NotConnectedCardNotNearbyPreview() = PreviewWrapper {
    NotConnectedCard(
        isNearby = false,
        isNudgeAvailable = true,
        isForceConnecting = false,
        onConnect = null,
    )
}
