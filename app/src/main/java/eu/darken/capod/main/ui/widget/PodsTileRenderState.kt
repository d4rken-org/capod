package eu.darken.capod.main.ui.widget

import android.content.Context
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import eu.darken.capod.R
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.visibleAncModes
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.pods.core.apple.ble.isKnownBattery
import kotlin.math.roundToInt

internal sealed class PodsTileRenderState {
    @get:ColorInt abstract val bgColor: Int
    @get:ColorInt abstract val fgColor: Int

    /** Out of range: large, dimmed pods and nothing else. */
    data class Away(
        override val bgColor: Int,
        override val fgColor: Int,
        @DrawableRes val podsIcon: Int,
        val label: String,
    ) : PodsTileRenderState()

    data class Live(
        override val bgColor: Int,
        override val fgColor: Int,
        @DrawableRes val podsIcon: Int,
        val label: String,
        /** Left, case, right. A single entry for headphones. */
        val batteries: List<String>,
        /** `null` if the device has no noise control, which also removes the second page. */
        val noise: Noise?,
    ) : PodsTileRenderState()

    /** Pods are in the case and it was just opened or closed. */
    data class Case(
        override val bgColor: Int,
        override val fgColor: Int,
        val label: String,
        val pose: PodsTileCase,
        val battery: String,
        val leftInside: Boolean,
        val rightInside: Boolean,
    ) : PodsTileRenderState()

    data class Message(
        override val bgColor: Int,
        override val fgColor: Int,
        val text: String,
    ) : PodsTileRenderState()

    data class Noise(
        @DrawableRes val icon: Int,
        val label: String,
        /** Mode a tap switches to, `null` while switching isn't possible. */
        val next: AapSetting.AncMode.Value?,
    )
}

internal object PodsTileStateMapper {

    @ColorInt private val DEFAULT_BG = 0xFF1A1A1A.toInt()
    @ColorInt private val DEFAULT_FG = 0xFFF5F5F5.toInt()

    fun message(context: Context, theme: WidgetTheme, @StringRes textRes: Int) = PodsTileRenderState.Message(
        bgColor = bgColor(theme),
        fgColor = fgColor(theme),
        text = context.getString(textRes),
    )

    fun map(
        context: Context,
        device: PodDevice?,
        theme: WidgetTheme,
        isPro: Boolean,
        hasConfiguredProfile: Boolean,
        profileLabel: String?,
    ): PodsTileRenderState = when {
        !isPro -> message(context, theme, R.string.upgrade_capod_label)
        !hasConfiguredProfile -> message(context, theme, R.string.overview_nomaindevice_label)
        device == null -> message(context, theme, R.string.widget_no_data_label)
        !device.isLive -> PodsTileRenderState.Away(
            bgColor = bgColor(theme),
            fgColor = fgColor(theme),
            podsIcon = device.iconRes,
            label = profileLabel ?: device.getLabel(context),
        )
        device.podsTileCase != null -> PodsTileRenderState.Case(
            bgColor = bgColor(theme),
            fgColor = fgColor(theme),
            label = profileLabel ?: device.getLabel(context),
            pose = device.podsTileCase!!,
            battery = formatPercent(device.batteryCase),
            // A pod only charges inside the case.
            leftInside = device.isLeftPodCharging == true,
            rightInside = device.isRightPodCharging == true,
        )
        else -> PodsTileRenderState.Live(
            bgColor = bgColor(theme),
            fgColor = fgColor(theme),
            podsIcon = device.iconRes,
            label = profileLabel ?: device.getLabel(context),
            batteries = if (device.hasDualPods) {
                listOf(device.batteryLeft, device.batteryCase, device.batteryRight)
            } else {
                listOf(device.batteryHeadset)
            }.map(::formatPercent),
            noise = if (device.hasAncControl) noise(context, device) else null,
        )
    }

    private fun noise(context: Context, device: PodDevice): PodsTileRenderState.Noise {
        val current = device.pendingAncMode ?: device.ancMode?.current
        if (!device.isAapReady || current == null) {
            val labelRes = if (device.isAapConnected) {
                R.string.anc_widget_aap_connecting_label
            } else {
                R.string.anc_widget_aap_not_connected_label
            }
            return PodsTileRenderState.Noise(
                icon = R.drawable.ic_pods_tile_off,
                label = context.getString(labelRes),
                next = null,
            )
        }
        return PodsTileRenderState.Noise(
            icon = current.tileIcon(),
            label = context.getString(current.tileLabel()),
            next = nextMode(current, device.visibleAncModes),
        )
    }

    fun nextMode(
        current: AapSetting.AncMode.Value,
        available: List<AapSetting.AncMode.Value>,
    ): AapSetting.AncMode.Value? {
        if (available.isEmpty()) return null
        // indexOf is -1 if the current mode is hidden, which correctly starts at the first one.
        return available[(available.indexOf(current) + 1) % available.size].takeIf { it != current }
    }

    fun formatPercent(percent: Float): String =
        if (isKnownBattery(percent)) "${(percent * 100).roundToInt()}%" else "--"

    @ColorInt
    private fun bgColor(theme: WidgetTheme): Int =
        WidgetTheme.applyAlpha(theme.backgroundColor ?: DEFAULT_BG, theme.backgroundAlpha)

    @ColorInt
    private fun fgColor(theme: WidgetTheme): Int = theme.foregroundColor ?: DEFAULT_FG

    @DrawableRes
    private fun AapSetting.AncMode.Value.tileIcon(): Int = when (this) {
        AapSetting.AncMode.Value.OFF -> R.drawable.ic_pods_tile_off
        AapSetting.AncMode.Value.ON -> R.drawable.ic_pods_tile_on
        AapSetting.AncMode.Value.TRANSPARENCY -> R.drawable.ic_pods_tile_transparency
        AapSetting.AncMode.Value.ADAPTIVE -> R.drawable.ic_pods_tile_adaptive
    }

    @StringRes
    private fun AapSetting.AncMode.Value.tileLabel(): Int = when (this) {
        AapSetting.AncMode.Value.OFF -> R.string.anc_mode_off
        AapSetting.AncMode.Value.ON -> R.string.pods_tile_noise_cancellation_label
        AapSetting.AncMode.Value.TRANSPARENCY -> R.string.anc_mode_transparency
        AapSetting.AncMode.Value.ADAPTIVE -> R.string.anc_mode_adaptive
    }
}
