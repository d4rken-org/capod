package eu.darken.capod.main.core

import eu.darken.capod.common.datastore.valueBlocking
import eu.darken.capod.common.theming.ThemeState
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

val GeneralSettings.themeState: Flow<ThemeState>
    get() = combine(themeMode.flow, themeStyle.flow, themeColor.flow) { mode, style, color ->
        ThemeState(mode, style, color)
    }

fun GeneralSettings.themeStateInEffect(upgradeRepo: UpgradeRepo): Flow<ThemeState> =
    combine(themeState, upgradeRepo.proFeaturesEnabled) { theme, proFeatures -> theme.inEffect(proFeatures) }

val GeneralSettings.currentThemeState: ThemeState
    get() = ThemeState(themeMode.valueBlocking, themeStyle.valueBlocking, themeColor.valueBlocking)
