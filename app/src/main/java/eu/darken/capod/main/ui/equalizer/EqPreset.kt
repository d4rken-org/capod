package eu.darken.capod.main.ui.equalizer

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import eu.darken.capod.R
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting

/**
 * CAPod's own shortcuts; the pods have no preset concept. Nothing records which one was picked: a
 * curve whose bands equal a preset's *is* that preset, whoever set it.
 */
enum class EqPreset(
    @StringRes val labelRes: Int,
    val low: Int,
    val mid: Int,
    val high: Int,
) {
    BASS_BOOST(R.string.device_settings_equalizer_preset_bass_boost, low = 70, mid = 50, high = 50),
    BASS_REDUCER(R.string.device_settings_equalizer_preset_bass_reducer, low = 35, mid = 50, high = 50),
    TREBLE_BOOST(R.string.device_settings_equalizer_preset_treble_boost, low = 50, mid = 50, high = 70),
    TREBLE_REDUCER(R.string.device_settings_equalizer_preset_treble_reducer, low = 50, mid = 50, high = 35),
    VOCAL(R.string.device_settings_equalizer_preset_vocal, low = 40, mid = 65, high = 50),
    LOUDNESS(R.string.device_settings_equalizer_preset_loudness, low = 65, mid = 45, high = 60),
    ;

    fun toCustomEq(): AapSetting.CustomEq = AapSetting.CustomEq(enabled = true, low = low, mid = mid, high = high)
}

/** The preset these bands match, regardless of whether the equalizer is switched on. */
fun AapSetting.CustomEq.matchingPreset(): EqPreset? =
    EqPreset.entries.firstOrNull { it.low == low && it.mid == mid && it.high == high }

/** "Off", the matching preset's name, or "Custom". */
@Composable
fun customEqStateLabel(eq: AapSetting.CustomEq): String = when {
    !eq.enabled -> stringResource(R.string.device_settings_equalizer_state_off)
    else -> stringResource(eq.matchingPreset()?.labelRes ?: R.string.device_settings_equalizer_state_custom)
}
