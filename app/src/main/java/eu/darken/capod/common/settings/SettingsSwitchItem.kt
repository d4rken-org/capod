package eu.darken.capod.common.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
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
    // A locked row is a button that opens the upgrade; its switch shows the state in effect, never toggled here.
    // As a button it has no toggle state for TalkBack, so it announces on/off itself.
    val lockedState = if (requiresUpgrade) {
        stringResource(if (checked) R.string.general_state_on_label else R.string.general_state_off_label)
    } else {
        null
    }
    SettingsBaseItem(
        icon = icon,
        title = title,
        onClick = {
            if (requiresUpgrade) onUpgrade?.invoke() else onCheckedChange(!checked)
        },
        modifier = if (lockedState != null) modifier.semantics { stateDescription = lockedState } else modifier,
        subtitle = subtitle,
        enabled = enabled,
        requiresUpgrade = requiresUpgrade,
        checked = if (requiresUpgrade) null else checked,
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
