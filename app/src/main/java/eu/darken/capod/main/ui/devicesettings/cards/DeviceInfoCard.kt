package eu.darken.capod.main.ui.devicesettings.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.CheckCircle
import androidx.compose.material.icons.twotone.Edit
import androidx.compose.material.icons.twotone.Info
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.main.ui.devicesettings.dialogs.RenameDialog
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.protocol.AapDeviceInfo

internal fun buildModelLabel(device: PodDevice): String? {
    if (device.model == PodModel.UNKNOWN) return null
    val modelNumber = device.deviceInfo?.modelNumber?.takeIf { it.isNotBlank() }
    return if (modelNumber != null) "${device.model.label} ($modelNumber)" else device.model.label
}

@Composable
internal fun DeviceInfoCard(
    deviceInfo: AapDeviceInfo?,
    modelLabel: String?,
    systemBluetoothName: String?,
    connectionStateLabel: String?,
    lastSeen: String?,
    firstSeen: String?,
    detailItems: List<DeviceDetailItem> = emptyList(),
    isLinked: Boolean = false,
    canRename: Boolean = false,
    onRename: (String) -> Unit = {},
    onShowDetails: () -> Unit = {},
) {
    var showRenameDialog by remember { mutableStateOf(false) }

    if (showRenameDialog && deviceInfo != null) {
        RenameDialog(
            currentName = deviceInfo.name,
            onConfirm = { newName ->
                onRename(newName)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false },
        )
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
    ) {
        val hasName = deviceInfo != null && deviceInfo.name.isNotBlank()
        val showInfoIconInModelRow = modelLabel != null && detailItems.isNotEmpty()
        val showInfoIconInNameRow = modelLabel == null && detailItems.isNotEmpty() && hasName
        val showInfoIconStandalone = modelLabel == null && detailItems.isNotEmpty() && !hasName

        Column(modifier = Modifier.padding(16.dp)) {
            if (modelLabel != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    InfoRow(
                        label = stringResource(R.string.device_settings_info_model_label),
                        value = modelLabel,
                        modifier = Modifier.weight(1f),
                    )
                    if (showInfoIconInModelRow) {
                        IconButton(onClick = onShowDetails) {
                            Icon(
                                imageVector = Icons.TwoTone.Info,
                                contentDescription = stringResource(R.string.device_settings_info_details_action),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (hasName) {
                val nameMismatch = systemBluetoothName != null && systemBluetoothName != deviceInfo!!.name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    InfoRow(
                        label = stringResource(R.string.device_settings_info_bt_name_label),
                        value = deviceInfo.name,
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (canRename) Modifier.clickable { showRenameDialog = true }
                                else Modifier
                            ),
                        valueFontStyle = if (nameMismatch) FontStyle.Italic else null,
                        trailingIcon = if (canRename) {
                            {
                                Icon(
                                    imageVector = Icons.TwoTone.Edit,
                                    contentDescription = stringResource(R.string.device_settings_rename_label),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(start = 4.dp)
                                        .size(16.dp),
                                )
                            }
                        } else null,
                    )
                    if (showInfoIconInNameRow) {
                        IconButton(onClick = onShowDetails) {
                            Icon(
                                imageVector = Icons.TwoTone.Info,
                                contentDescription = stringResource(R.string.device_settings_info_details_action),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (showInfoIconStandalone) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(onClick = onShowDetails) {
                        Icon(
                            imageVector = Icons.TwoTone.Info,
                            contentDescription = stringResource(R.string.device_settings_info_details_action),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (connectionStateLabel != null) {
                InfoRow(
                    label = stringResource(R.string.device_settings_info_status_label),
                    value = connectionStateLabel,
                )
            }
            if (lastSeen != null && firstSeen != null) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    InfoRow(
                        label = stringResource(R.string.device_settings_info_last_seen_label),
                        value = lastSeen,
                        modifier = Modifier.weight(1f),
                    )
                    InfoRow(
                        label = stringResource(R.string.device_settings_info_first_seen_label),
                        value = firstSeen,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                }
            } else if (lastSeen != null) {
                InfoRow(
                    label = stringResource(R.string.device_settings_info_last_seen_label),
                    value = lastSeen,
                )
            }
            if (isLinked) {
                InfoRow(
                    label = stringResource(R.string.device_settings_info_link_label),
                    value = stringResource(R.string.device_settings_info_link_linked),
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.TwoTone.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(16.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
    valueFontStyle: FontStyle? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth(),
        )
        if (trailingIcon != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = valueFontStyle,
                )
                trailingIcon()
            }
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = textAlign,
                fontStyle = valueFontStyle,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview2
@Composable
private fun DeviceInfoCardFullPreview() = PreviewWrapper {
    DeviceInfoCard(
        deviceInfo = AapDeviceInfo(
            name = "AirPods Pro",
            modelNumber = "A2699",
            manufacturer = "Apple Inc.",
            serialNumber = "W5J7KV0N04",
            firmwareVersion = "7A305",
            leftEarbudSerial = "H3KL7HR926JY",
            rightEarbudSerial = "H3KL2AYL26K0",
            marketingVersion = "8454624",
        ),
        modelLabel = "AirPods Pro 2 (A2699)",
        systemBluetoothName = "AirPods Pro",
        connectionStateLabel = "Connected",
        lastSeen = "Just now",
        firstSeen = "5 minutes ago",
        detailItems = listOf(
            DeviceDetailItem.Single("Serial Number", "W5J7KV0N04"),
            DeviceDetailItem.Paired(
                start = DeviceDetailItem.Single("Firmware", "7A305"),
                end = DeviceDetailItem.Single("Build", "8454624"),
            ),
        ),
        canRename = true,
    )
}

@Composable
@Preview2
private fun DeviceInfoCardMismatchPreview() = PreviewWrapper {
    DeviceInfoCard(
        deviceInfo = AapDeviceInfo(
            name = "My AirPods Pro",
            modelNumber = "A2699",
            manufacturer = "Apple Inc.",
            serialNumber = "W5J7KV0N04",
            firmwareVersion = "7A305",
        ),
        modelLabel = "AirPods Pro 2 (A2699)",
        systemBluetoothName = "AirPods Pro",
        connectionStateLabel = "Connected",
        lastSeen = "Just now",
        firstSeen = "5 minutes ago",
        detailItems = listOf(
            DeviceDetailItem.Single("Serial Number", "W5J7KV0N04"),
            DeviceDetailItem.Paired(
                start = DeviceDetailItem.Single("Firmware", "7A305"),
                end = DeviceDetailItem.Single("Build", "8454624"),
            ),
        ),
        canRename = true,
    )
}

@Composable
@Preview2
private fun DeviceInfoCardSparsePreview() = PreviewWrapper {
    DeviceInfoCard(
        deviceInfo = null,
        modelLabel = "AirPods Pro 2",
        systemBluetoothName = null,
        connectionStateLabel = "Disconnected",
        lastSeen = "Just now",
        firstSeen = null,
    )
}
