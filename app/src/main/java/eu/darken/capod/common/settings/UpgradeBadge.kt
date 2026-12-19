package eu.darken.capod.common.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Stars
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper

// From this font scale on, the chip collapses to a bare star so it doesn't crowd the row title.
private const val ICON_ONLY_FONT_SCALE = 1.5f

@Composable
fun UpgradeBadge(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.upgrade_badge_chip_label)
    val description = stringResource(R.string.common_upgrade_required_label) + ", " + label
    val density = LocalDensity.current
    val semantics = Modifier.clearAndSetSemantics { contentDescription = description }

    if (density.fontScale >= ICON_ONLY_FONT_SCALE) {
        Icon(
            imageVector = Icons.TwoTone.Stars,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier
                .then(semantics)
                .size(with(density) { 18.sp.toDp() }),
        )
        return
    }

    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    with(density) {
        Row(
            modifier = modifier
                .then(semantics)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                .padding(start = 3.sp.toDp(), top = 2.sp.toDp(), end = 7.sp.toDp(), bottom = 2.sp.toDp()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.sp.toDp()),
        ) {
            Icon(
                imageVector = Icons.TwoTone.Stars,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.sp.toDp()),
            )
            Text(
                text = label,
                color = contentColor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Preview2
@Composable
private fun UpgradeBadgePreview() = PreviewWrapper {
    UpgradeBadge()
}

@Preview(showBackground = true, name = "Font scale 1.3", fontScale = 1.3f)
@Preview(showBackground = true, name = "Font scale 1.5", fontScale = 1.5f)
@Preview(showBackground = true, name = "Font scale 2", fontScale = 2f)
@Composable
private fun UpgradeBadgeFontScalePreview() = PreviewWrapper {
    Column(modifier = Modifier.padding(8.dp)) {
        UpgradeBadge()
    }
}
