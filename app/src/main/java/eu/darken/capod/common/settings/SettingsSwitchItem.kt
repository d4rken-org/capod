package eu.darken.capod.common.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper

@Composable
fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    requiresUpgrade: Boolean = false,
    onUpgrade: (() -> Unit)? = null,
) {
    // Locked and off: a button that opens the upgrade and never turns the feature on.
    // Locked and on: still a switch, so the user can turn off a feature they don't pay for.
    val lockedOff = requiresUpgrade && !checked
    SettingsBaseItem(
        icon = icon,
        title = title,
        onClick = {
            if (lockedOff) onUpgrade?.invoke() else onCheckedChange(!checked)
        },
        modifier = modifier,
        subtitle = subtitle,
        enabled = enabled,
        requiresUpgrade = requiresUpgrade,
        checked = if (lockedOff) null else checked,
        trailingContent = {
            CompactSwitch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled && !requiresUpgrade,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    )
}

@Preview2
@Composable
private fun SettingsSwitchItemOnPreview() = PreviewWrapper {
    SettingsSwitchItem(
        icon = Icons.TwoTone.Notifications,
        title = "Show notifications",
        subtitle = "Display connection notifications",
        checked = true,
        onCheckedChange = {},
    )
}

@Preview2
@Composable
private fun SettingsSwitchItemOffPreview() = PreviewWrapper {
    SettingsSwitchItem(
        icon = Icons.TwoTone.Notifications,
        title = "Show notifications",
        subtitle = "Display connection notifications",
        checked = false,
        onCheckedChange = {},
    )
}
