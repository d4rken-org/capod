package eu.darken.capod.main.ui.overview.cards.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.visibleAncModes
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting

/** Listening mode and equalizer, set off from the battery above by a divider; absent when neither applies. */
@Composable
fun DeviceControlsSection(
    device: PodDevice,
    onAncModeChange: ((AapSetting.AncMode.Value) -> Unit)?,
    onEqualizer: (() -> Unit)?,
    showEqualizerWhileOff: Boolean,
    modifier: Modifier = Modifier,
) {
    val ancMode = device.ancMode?.takeIf { device.isAapConnected && device.hasAncControl }
    val customEq = device.customEq?.takeIf { device.isAapConnected && (it.enabled || showEqualizerWhileOff) }
    if (ancMode == null && customEq == null) return

    Column(modifier = modifier) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
        if (ancMode != null) {
            AncModeSelector(
                currentMode = ancMode.current,
                supportedModes = device.visibleAncModes,
                onModeSelected = { onAncModeChange?.invoke(it) },
                pendingMode = device.pendingAncMode,
            )
        }
        if (customEq != null) {
            if (ancMode != null) Spacer(modifier = Modifier.height(8.dp))
            EqualizerRow(eq = customEq, onClick = onEqualizer)
        }
    }
}
