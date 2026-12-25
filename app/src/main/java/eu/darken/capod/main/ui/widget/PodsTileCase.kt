package eu.darken.capod.main.ui.widget

import androidx.annotation.LayoutRes
import eu.darken.capod.R
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods.LidState
import java.util.concurrent.ConcurrentHashMap

/** What the charging case looks like, while the tile shows it instead of the pods. */
internal enum class PodsTileCase {
    OPEN_LEFT,
    OPEN_RIGHT,
    OPEN_BOTH,
    CLOSED,
    ;

    companion object {
        fun from(
            lid: LidState?,
            bothInCase: Boolean,
            leftCharging: Boolean,
            rightCharging: Boolean,
            anyInEar: Boolean,
        ): PodsTileCase? = when {
            // Listening with one pod while the other sits in the case: keep the normal pages.
            anyInEar -> null
            lid == LidState.CLOSED -> if (bothInCase) CLOSED else null
            lid != LidState.OPEN -> null
            bothInCase || leftCharging == rightCharging -> OPEN_BOTH
            leftCharging -> OPEN_LEFT
            else -> OPEN_RIGHT
        }
    }
}

internal enum class PodsTileCaseAnimation(@LayoutRes val layoutRes: Int) {
    LID_OPENS_LEFT(R.layout.pods_tile_case_open_left),
    LID_OPENS_RIGHT(R.layout.pods_tile_case_open_right),
    LID_OPENS_BOTH(R.layout.pods_tile_case_open_both),
    LEFT_DROPS_IN(R.layout.pods_tile_case_insert_left),
    RIGHT_DROPS_IN(R.layout.pods_tile_case_insert_right),
    LID_CLOSES(R.layout.pods_tile_case_close),
    ;

    companion object {
        fun between(previous: PodsTileCase?, current: PodsTileCase): PodsTileCaseAnimation = when (current) {
            PodsTileCase.CLOSED -> LID_CLOSES
            PodsTileCase.OPEN_LEFT -> LID_OPENS_LEFT
            PodsTileCase.OPEN_RIGHT -> LID_OPENS_RIGHT
            PodsTileCase.OPEN_BOTH -> when (previous) {
                PodsTileCase.OPEN_LEFT -> RIGHT_DROPS_IN
                PodsTileCase.OPEN_RIGHT -> LEFT_DROPS_IN
                else -> LID_OPENS_BOTH
            }
        }
    }
}

/**
 * Remembers what each widget showed last, to pick the animation that leads to the new state. The
 * same state keeps its animation, because a different layout would start playing again.
 */
internal class PodsTileCaseTracker {

    private data class Shown(val case: PodsTileCase, val animation: PodsTileCaseAnimation)

    private val shown = ConcurrentHashMap<Int, Shown>()

    fun update(appWidgetId: Int, case: PodsTileCase?): PodsTileCaseAnimation? {
        if (case == null) {
            shown.remove(appWidgetId)
            return null
        }
        return shown.compute(appWidgetId) { _, last ->
            if (last?.case == case) last else Shown(case, PodsTileCaseAnimation.between(last?.case, case))
        }!!.animation
    }
}

private val MODELS_WITH_ARTWORK = setOf(
    PodModel.AIRPODS_GEN4,
    PodModel.AIRPODS_GEN4_ANC,
    PodModel.AIRPODS_GEN5,
    PodModel.AIRPODS_GEN5_WIRELESS,
)

/** AirPods 4 and 5 share the same body. */
internal val PodDevice.hasPodsTileArtwork: Boolean
    get() = model in MODELS_WITH_ARTWORK

internal val PodDevice.podsTileCase: PodsTileCase?
    get() = if (hasPodsTileArtwork) {
        PodsTileCase.from(
            lid = caseLidState,
            bothInCase = (ble as? DualApplePods)?.areBothPodsInCase == true,
            // A pod only charges inside the case.
            leftCharging = isLeftPodCharging == true,
            rightCharging = isRightPodCharging == true,
            anyInEar = isLeftInEar == true || isRightInEar == true,
        )
    } else {
        null
    }
