package eu.darken.capod.common.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import kotlin.math.roundToInt

/**
 * A [Switch] drawn at 75% (39x24dp) so it fits a 24dp title line.
 *
 * With [onCheckedChange] = null it is passive and the parent row must be the toggleable.
 * Otherwise it is its own toggle target and keeps the 48dp minimum touch size.
 */
@Composable
fun CompactSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val switch = @Composable {
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier.scaledLayout(SWITCH_SCALE),
        )
    }
    if (onCheckedChange == null) {
        Box(modifier = modifier) { switch() }
    } else {
        Box(
            modifier = modifier
                .toggleable(
                    value = checked,
                    interactionSource = null,
                    indication = ripple(bounded = false),
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            // The visible switch, not its touch area, ends at the container's end padding
            contentAlignment = Alignment.CenterEnd,
        ) { switch() }
    }
}

private const val SWITCH_SCALE = 0.75f

// scale() only affects drawing; this also shrinks the measured size.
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
private fun CompactSwitchPreview() {
    PreviewWrapper {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CompactSwitch(checked = true, onCheckedChange = {})
            CompactSwitch(checked = false, onCheckedChange = {})
            CompactSwitch(checked = true, onCheckedChange = null, enabled = false)
        }
    }
}
