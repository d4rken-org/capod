package eu.darken.capod.main.ui.devicesettings.cards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.pods.core.apple.PodModel

/** Names of the settings sections this model offers that need an AAP session, in screen order. */
@Composable
internal fun aapSectionNames(features: PodModel.Features): List<String> = buildList {
    if (features.hasAncControl) add(stringResource(R.string.device_settings_noise_control_label))
    if (
        features.hasPersonalizedVolume || features.hasToneVolume || features.hasMicrophoneMode || features.hasCustomEq
    ) {
        add(stringResource(R.string.device_settings_category_sound_label))
    }
    if (
        features.hasStemConfig || features.hasEndCallMuteMic || features.hasPressSpeed ||
        features.hasPressHoldDuration || features.hasVolumeSwipe || features.hasVolumeSwipeLength
    ) {
        add(stringResource(R.string.device_settings_category_controls_label))
    }
}

@Composable
internal fun MoreAirPodsSettingsCard(
    sectionNames: List<String>,
    onLearnMore: () -> Unit = {},
) {
    ElevatedCard(
        onClick = onLearnMore,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.device_settings_more_settings_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = sectionNames.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.device_settings_more_settings_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = onLearnMore,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.device_settings_more_settings_action))
            }
        }
    }
}

@Preview2
@Composable
private fun MoreAirPodsSettingsCardPreview() = PreviewWrapper {
    MoreAirPodsSettingsCard(sectionNames = listOf("Noise control", "Sound", "Controls"))
}
