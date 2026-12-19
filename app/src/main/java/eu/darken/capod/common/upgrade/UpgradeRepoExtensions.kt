package eu.darken.capod.common.upgrade

import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val TAG = logTag("Upgrade", "Repo", "Extensions")

/**
 * Whether Pro features run. Unknown status gets the benefit of the doubt: only a confirmed "not Pro" turns them
 * off. Billing that is still connecting, reports an error, or settled without the store answering counts as Pro,
 * so a paying user never loses a feature to a slow or failing store.
 */
val UpgradeRepo.Info.proFeaturesEnabled: Boolean
    get() = isPro || !isSettled || error != null || (this as? UpgradeRepo.StoreAnswer)?.isAnsweredByStore == false

/** [UpgradeRepo.Info.proFeaturesEnabled] as it changes, for runtime gates. */
val UpgradeRepo.proFeaturesEnabled: Flow<Boolean>
    get() = upgradeInfo
        .map { it.proFeaturesEnabled }
        .distinctUntilChanged()

/**
 * Pro check for UI gates: tap handlers that route between a gated action and the upgrade screen.
 * Same rule as [proFeaturesEnabled]; it never waits for the store, only for the repo's first (local) value.
 */
suspend fun UpgradeRepo.isProForUi(): Boolean = try {
    upgradeInfo.first().proFeaturesEnabled
} catch (e: CancellationException) {
    // A cancelled caller must not continue down the Pro path via the fail-open below.
    throw e
} catch (e: Exception) {
    log(TAG, WARN) { "isProForUi() failed, failing open (allowing): ${e.asLog()}" }
    true
}
