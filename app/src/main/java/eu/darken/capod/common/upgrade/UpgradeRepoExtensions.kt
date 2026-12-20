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
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

private val TAG = logTag("Upgrade", "Repo", "Extensions")

internal val FIRST_ANSWER_TIMEOUT = 2.seconds

/**
 * The Pro check for every runtime gate. [UpgradeRepo.Info.isPro] already carries the whole rule,
 * grace for an install with recent Pro history included, so this only bounds the wait for a repo
 * that hasn't answered at all: no answer, like a failed read, is free.
 */
suspend fun UpgradeRepo.hasProAccess(): Boolean = try {
    withTimeoutOrNull(FIRST_ANSWER_TIMEOUT) { upgradeInfo.first() }?.isPro ?: false
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log(TAG, WARN) { "hasProAccess() failed, denying: ${e.asLog()}" }
    false
}

/** [UpgradeRepo.Info.isPro] as it changes, for gates that follow the Pro state reactively. */
val UpgradeRepo.proFeaturesEnabled: Flow<Boolean>
    get() = upgradeInfo
        .map { it.isPro }
        .distinctUntilChanged()
