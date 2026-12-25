package eu.darken.capod.main.ui.widget

import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods.LidState

/** When the tile shows the charging case instead of the pods. */
internal enum class PodsTileCase {
    OPEN,
    CLOSED,
    ;

    companion object {
        fun from(lid: LidState?, bothInCase: Boolean, anyInEar: Boolean): PodsTileCase? = when {
            // Listening with one pod while the other sits in the case: keep the normal pages.
            anyInEar -> null
            lid == LidState.OPEN -> OPEN
            lid == LidState.CLOSED && bothInCase -> CLOSED
            else -> null
        }
    }
}

internal val PodDevice.podsTileCase: PodsTileCase?
    get() = PodsTileCase.from(
        lid = caseLidState,
        bothInCase = (ble as? DualApplePods)?.areBothPodsInCase == true,
        anyInEar = isLeftInEar == true || isRightInEar == true,
    )
