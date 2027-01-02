package eu.darken.capod.main.ui.overview.cards

import android.app.Activity
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.BluetoothSearching
import androidx.compose.material.icons.twotone.BatterySaver
import androidx.compose.material.icons.twotone.Bluetooth
import androidx.compose.material.icons.twotone.BluetoothConnected
import androidx.compose.material.icons.twotone.Layers
import androidx.compose.material.icons.twotone.MyLocation
import androidx.compose.material.icons.twotone.Notifications
import androidx.compose.material.icons.twotone.Phone
import androidx.compose.material.icons.twotone.PhoneInTalk
import androidx.compose.material.icons.twotone.Settings
import androidx.compose.material.icons.twotone.ShareLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.main.ui.overview.PermissionCardItem
import eu.darken.capod.main.ui.overview.PermissionGroup
import eu.darken.capod.main.ui.overview.afterPermissionResults
import eu.darken.capod.main.ui.overview.toPermissionCards

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionCard(
    item: PermissionCardItem,
    onRequest: (PermissionCardItem) -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = if (item.isScanBlocking) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    } else {
        CardDefaults.cardColors()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = colors,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = item.iconVector(),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Text(
                    text = stringResource(item.labelRes),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(item.descriptionRes),
                style = MaterialTheme.typography.bodyMedium,
            )

            if (item.isPermanentlyDenied) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.permission_permanently_denied_description),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (item.isPermanentlyDenied) {
                    TextButton(onClick = { onRequest(item) }) {
                        Text(text = stringResource(R.string.permission_try_again_action))
                    }
                    Button(onClick = onOpenAppSettings) {
                        Icon(
                            imageVector = Icons.TwoTone.Settings,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(text = stringResource(R.string.general_open_app_settings_action))
                    }
                } else {
                    Button(onClick = { onRequest(item) }) {
                        Text(text = stringResource(R.string.general_grant_permission_action))
                    }
                }
            }
        }
    }
}

/** Requests runtime permissions and reports the results in the shape [afterPermissionResults] takes. */
@Composable
fun rememberPermissionRequestLauncher(
    onResult: (results: Map<Permission, Boolean>, shouldShowRationale: (Permission) -> Boolean) -> Unit,
): ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val host = context as? Activity
        onResult(
            results.mapNotNull { (id, granted) ->
                Permission.entries.firstOrNull { it.permissionId == id }?.let { it to granted }
            }.toMap(),
            // Without an Activity to ask, treat the denial as one Android would still ask about again.
            { permission ->
                host?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission.permissionId) } ?: true
            },
        )
    }
}

@Preview2
@Composable
private fun PermissionCardNearbyPreview() = PreviewWrapper {
    PermissionCard(
        item = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT).toPermissionCards(emptySet()).single(),
        onRequest = {},
        onOpenAppSettings = {},
    )
}

@Preview2
@Composable
private fun PermissionCardDeniedPreview() = PreviewWrapper {
    PermissionCard(
        item = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT)
            .toPermissionCards(permanentlyDenied = setOf(Permission.BLUETOOTH_SCAN))
            .single(),
        onRequest = {},
        onOpenAppSettings = {},
    )
}

@Preview2
@Composable
private fun PermissionCardNormalPreview() = PreviewWrapper {
    PermissionCard(
        item = setOf(Permission.IGNORE_BATTERY_OPTIMIZATION).toPermissionCards(emptySet()).single(),
        onRequest = {},
        onOpenAppSettings = {},
    )
}

private fun PermissionCardItem.iconVector(): ImageVector = when (group) {
    PermissionGroup.NEARBY_DEVICES -> Icons.AutoMirrored.TwoTone.BluetoothSearching
    PermissionGroup.PHONE_CALLS -> Icons.TwoTone.PhoneInTalk
    null -> primary.iconVector()
}

private fun Permission.iconVector(): ImageVector = when (this) {
    Permission.BLUETOOTH -> Icons.TwoTone.Bluetooth
    Permission.BLUETOOTH_CONNECT -> Icons.TwoTone.BluetoothConnected
    Permission.BLUETOOTH_SCAN -> Icons.AutoMirrored.TwoTone.BluetoothSearching
    Permission.ACCESS_FINE_LOCATION -> Icons.TwoTone.MyLocation
    Permission.ACCESS_BACKGROUND_LOCATION -> Icons.TwoTone.ShareLocation
    Permission.IGNORE_BATTERY_OPTIMIZATION -> Icons.TwoTone.BatterySaver
    Permission.SYSTEM_ALERT_WINDOW -> Icons.TwoTone.Layers
    Permission.POST_NOTIFICATIONS -> Icons.TwoTone.Notifications
    Permission.READ_PHONE_STATE -> Icons.TwoTone.Phone
    Permission.ANSWER_PHONE_CALLS -> Icons.TwoTone.PhoneInTalk
}
