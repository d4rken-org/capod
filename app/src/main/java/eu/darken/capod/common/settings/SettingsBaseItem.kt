package eu.darken.capod.common.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.twotone.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import kotlin.math.roundToInt

internal object SettingsItemTags {
    const val VALUE_ARROW = "settings_item_value_arrow"
    const val TRAILING = "settings_item_trailing"
    const val ICON = "settings_item_icon"
}

@Composable
fun SettingsBaseItem(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconPainter: Painter? = null,
    iconTinted: Boolean = true,
    iconSize: Dp = 24.dp,
    subtitle: String? = null,
    value: String? = null,
    showValueArrow: Boolean = true,
    enabled: Boolean = true,
    requiresUpgrade: Boolean = false,
    checked: Boolean? = null,
    disabledReason: String? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    val interaction = when {
        checked != null -> Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { onClick?.invoke() },
        )

        onClick != null -> Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        else -> Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(interaction)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        val contentAlpha = if (enabled) 1f else DISABLED_ALPHA
        val hasIcon = icon != null || iconPainter != null
        val tint = if (iconTinted) {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
        } else {
            Color.Unspecified
        }

        // Icon, badge and trailing content center on the title's first rendered line, not on the whole wrapped title.
        val firstLineCenter = remember { IntArray(1) }
        Row {
            val centered = Modifier.alignBy { it.measuredHeight / 2 }
            val iconModifier = centered.testTag(SettingsItemTags.ICON).size(iconSize)
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = iconModifier,
                    tint = tint,
                )
            } else if (iconPainter != null) {
                Icon(
                    painter = iconPainter,
                    contentDescription = null,
                    modifier = iconModifier,
                    tint = tint,
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (hasIcon) 16.dp else 0.dp)
                    .alignBy(TitleFirstLineCenter),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                    onTextLayout = {
                        firstLineCenter[0] = ((it.getLineTop(0) + it.getLineBottom(0)) / 2).roundToInt()
                    },
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(
                                placeable.width,
                                placeable.height,
                                mapOf(TitleFirstLineCenter to firstLineCenter[0]),
                            ) { placeable.place(0, 0) }
                        }
                        .alignBy(TitleFirstLineCenter),
                )
                if (requiresUpgrade) {
                    UpgradeBadge(modifier = centered.padding(start = 6.dp))
                }
            }

            if (trailingContent != null) {
                Box(modifier = centered.testTag(SettingsItemTags.TRAILING)) { trailingContent() }
            }
        }

        if (disabledReason != null && !enabled) {
            Text(
                text = disabledReason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (value != null) {
            val valueColor = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = valueColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (showValueArrow && enabled && !requiresUpgrade) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = valueColor,
                        modifier = Modifier
                            .size(20.dp)
                            .testTag(SettingsItemTags.VALUE_ARROW),
                    )
                }
            }
        }
    }
}

private const val DISABLED_ALPHA = 0.38f

// The title writes this line from its own text layout; the rows align the title by it.
private val TitleFirstLineCenter = HorizontalAlignmentLine { first, _ -> first }

@Preview2
@Composable
private fun SettingsBaseItemPreview() = PreviewWrapper {
    SettingsBaseItem(
        title = "General Settings",
        subtitle = "Monitor mode, scanner, notifications",
        icon = Icons.TwoTone.Settings,
        onClick = {},
    )
}
