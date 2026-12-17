package eu.darken.capod.common.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import kotlin.math.roundToInt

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
) {
    SettingsBaseItem(
        icon = icon,
        title = title,
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        subtitle = subtitle,
        enabled = enabled,
        requiresUpgrade = requiresUpgrade,
        checked = checked,
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                modifier = Modifier
                    .padding(start = 16.dp)
                    .scaledLayout(SWITCH_SCALE),
            )
        }
    )
}

private const val SWITCH_SCALE = 0.75f

// Modifier.scale() alone would keep the switch's full 52x32dp layout bounds.
private fun Modifier.scaledLayout(scale: Float) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val width = (placeable.width * scale).roundToInt()
    val height = (placeable.height * scale).roundToInt()
    layout(width, height) {
        placeable.placeWithLayer(
            x = (width - placeable.width) / 2,
            y = (height - placeable.height) / 2,
        ) {
            scaleX = scale
            scaleY = scale
        }
    }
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
