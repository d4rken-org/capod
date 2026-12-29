package eu.darken.capod.main.ui.overview.cards.components

import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import eu.darken.capod.common.SystemTimeSource
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.cachedBatteryFormatted
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.ble.isKnownBattery
import java.time.Instant

@VisibleForTesting
internal enum class DeviceReach { DIRECTLY_CONNECTED, CONNECTING, CONNECTED, NEARBY, NOT_NEARBY }

// counterpart: DeviceSettingsViewModel.State.connectionStatus
@VisibleForTesting
internal fun deviceReachOf(device: PodDevice): DeviceReach = when {
    device.isAapReady -> DeviceReach.DIRECTLY_CONNECTED
    device.aap?.connectionState == AapPodState.ConnectionState.HANDSHAKING -> DeviceReach.CONNECTING
    device.isSystemConnected -> DeviceReach.CONNECTED
    device.ble != null -> DeviceReach.NEARBY
    else -> DeviceReach.NOT_NEARBY
}

@VisibleForTesting
internal enum class DeviceFreshness { LIVE, LAST_KNOWN, NONE }

@VisibleForTesting
internal fun deviceFreshnessOf(device: PodDevice): DeviceFreshness {
    val displayed = buildList {
        if (device.hasDualPods) addAll(listOf(device.batteryLeft, device.batteryRight)) else add(device.batteryHeadset)
        if (device.hasCase) add(device.batteryCase)
    }
    val hasBattery = displayed.any { isKnownBattery(it) }
    return when {
        device.cachedBatteryAt != null -> DeviceFreshness.LAST_KNOWN
        device.isLive && hasBattery -> DeviceFreshness.LIVE
        else -> DeviceFreshness.NONE
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceStatusFooter(
    device: PodDevice,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val reach = when (deviceReachOf(device)) {
        DeviceReach.DIRECTLY_CONNECTED -> stringResource(R.string.device_settings_status_directly_connected)
        DeviceReach.CONNECTING -> stringResource(R.string.device_settings_status_connecting)
        DeviceReach.CONNECTED -> stringResource(R.string.device_settings_status_connected)
        DeviceReach.NEARBY -> stringResource(R.string.device_settings_status_nearby)
        DeviceReach.NOT_NEARBY -> stringResource(R.string.device_settings_status_not_nearby)
    }
    val freshness = when (deviceFreshnessOf(device)) {
        DeviceFreshness.LIVE -> stringResource(R.string.overview_device_status_live_label)
        DeviceFreshness.LAST_KNOWN -> stringResource(R.string.battery_cached_label, device.cachedBatteryFormatted(now))
        DeviceFreshness.NONE -> null
    }

    // Wraps the freshness onto its own line rather than squeezing the status in long locales.
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterVertically),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DeviceConnectionBadge(state = device.connectionState)
            Text(
                text = reach,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (freshness != null) {
            Text(
                text = freshness,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
    }
}

@Preview2
@Composable
private fun DeviceStatusFooterLivePreview() = PreviewWrapper {
    DeviceStatusFooter(
        device = MockPodDataProvider.dualPodFullyLoaded(),
        now = SystemTimeSource.now(),
    )
}

@Preview2
@Composable
private fun DeviceStatusFooterCachedPreview() = PreviewWrapper {
    DeviceStatusFooter(
        device = MockPodDataProvider.dualPodCachedOnly(),
        now = SystemTimeSource.now(),
    )
}
