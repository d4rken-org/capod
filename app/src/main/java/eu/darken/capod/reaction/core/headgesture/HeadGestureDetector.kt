package eu.darken.capod.reaction.core.headgesture

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Nod/shake detection on the AirPods' horizontal and vertical rotation rates.
 *
 * Ported from LibrePods' GestureDetector (GPL-3.0, https://github.com/kavishdevar/librepods):
 * smoothed rates, direction changes with a variance-scaled threshold, then 3-4 extremes scored on
 * amplitude, rhythm and isolation from the other axis. Unlike LibrePods, the extremes must alternate,
 * fit in [MAX_EXTREME_SPAN_MS] and dominate the other axis. Extremes expire after
 * [EXTREME_WINDOW_MS] and a gap of [MAX_GAP_MS] between samples starts over.
 *
 * Not thread-safe; feed it from one coroutine.
 */
class HeadGestureDetector {

    enum class Gesture { NOD, SHAKE }

    private data class Extreme(val index: Long, val value: Double, val timeMs: Long)

    private val horizontal = Axis()
    private val vertical = Axis()
    private val peakIntervals = ArrayDeque<Double>()
    private val movementIntervals = ArrayDeque<Long>()
    private var lastPeakTimeMs = 0L
    private var lastSampleTimeMs: Long? = null
    private var index = 0L

    private class Axis {
        val window = ArrayDeque<Double>()
        val smoothing = ArrayDeque(listOf(0.0, 0.0, 0.0))
        val extremes = mutableListOf<Extreme>()
        var increasing: Boolean? = null
    }

    fun reset() {
        listOf(horizontal, vertical).forEach { axis ->
            axis.window.clear()
            axis.smoothing.clear()
            repeat(SMOOTHING_SIZE) { axis.smoothing.add(0.0) }
            axis.extremes.clear()
            axis.increasing = null
        }
        peakIntervals.clear()
        movementIntervals.clear()
        lastPeakTimeMs = 0L
        lastSampleTimeMs = null
        index = 0L
    }

    /** @return the first gesture recognised with this sample, or null. */
    fun process(horizontalRate: Int, verticalRate: Int, timeMs: Long): Gesture? {
        lastSampleTimeMs?.let { if (timeMs - it > MAX_GAP_MS) reset() }
        lastSampleTimeMs = timeMs
        if (abs(horizontalRate) > MAX_VALID_VALUE || abs(verticalRate) > MAX_VALID_VALUE) return null

        horizontal.add(horizontalRate.toDouble())
        vertical.add(verticalRate.toDouble())
        index++

        val cutoff = timeMs - EXTREME_WINDOW_MS
        horizontal.extremes.removeAll { it.timeMs < cutoff }
        vertical.extremes.removeAll { it.timeMs < cutoff }

        if (horizontal.window.size >= 4) {
            trackDirection(horizontal, timeMs)
            trackDirection(vertical, timeMs)
        }

        val required = requiredExtremes()
        if (vertical.extremes.size >= required && confidence(vertical, other = horizontal) >= MIN_CONFIDENCE) {
            return Gesture.NOD
        }
        if (horizontal.extremes.size >= required && confidence(horizontal, other = vertical) >= MIN_CONFIDENCE) {
            return Gesture.SHAKE
        }
        return null
    }

    private fun Axis.add(value: Double) {
        smoothing.addLast(value)
        if (smoothing.size > SMOOTHING_SIZE) smoothing.removeFirst()
        window.addLast(smoothing.average())
        if (window.size > WINDOW_SIZE) window.removeFirst()
    }

    private fun trackDirection(axis: Axis, timeMs: Long) {
        val current = axis.window.last()
        val previous = axis.window[axis.window.size - 2]
        var increasing = axis.increasing ?: (current > previous)
        val threshold = max(50.0, min(DIRECTION_CHANGE_SENSITIVITY, variance(axis.window.takeLast(4)) / 3))

        val changed = when {
            increasing && current < previous - threshold -> true.also { increasing = false }
            !increasing && current > previous + threshold -> true.also { increasing = true }
            else -> false
        }
        if (changed && abs(previous) > PEAK_THRESHOLD) {
            axis.extremes += Extreme(index - 1, previous, timeMs)
            if (lastPeakTimeMs > 0) {
                peakIntervals.addCapped((timeMs - lastPeakTimeMs) / 1000.0)
                movementIntervals.addCapped(timeMs - lastPeakTimeMs)
            }
            lastPeakTimeMs = timeMs
        }
        axis.increasing = increasing
    }

    private fun requiredExtremes(): Int {
        if (movementIntervals.isEmpty()) return MIN_REQUIRED_EXTREMES
        return if (movementIntervals.average() < FAST_MOVEMENT_MS) MAX_REQUIRED_EXTREMES else MIN_REQUIRED_EXTREMES
    }

    private fun rhythmConsistency(): Double {
        if (peakIntervals.size < 2) return 0.0
        val mean = peakIntervals.average()
        if (mean == 0.0) return 0.0
        val spread = peakIntervals.map { (it / mean - 1.0).pow(2) }.average()
        return max(0.0, 1.0 - min(1.0, spread / RHYTHM_CONSISTENCY_THRESHOLD))
    }

    private fun confidence(axis: Axis, other: Axis): Double {
        val required = requiredExtremes()
        if (axis.extremes.size < required) return 0.0
        val recent = axis.extremes.sortedBy { it.index }.takeLast(required)

        val amplitude = recent.map { abs(it.value) }.average()
        val amplitudeFactor = min(1.0, amplitude / 600)

        val signs = recent.map { if (it.value > 0) 1 else -1 }
        val alternating = (1 until signs.size).all { signs[it] != signs[it - 1] }

        val otherAmplitude = other.window.takeLast(recent.size * 2).map { abs(it) }.average()
        val isolation = amplitude / (otherAmplitude + 0.1)

        // Pinned by HeadGestureDetectorTest's CALL_ADJUSTING and CALL_NOD fixtures.
        if (!alternating) return 0.0
        if (recent.last().timeMs - recent.first().timeMs > MAX_EXTREME_SPAN_MS) return 0.0
        if (isolation < MIN_ISOLATION) return 0.0

        val isolationFactor = min(1.0, isolation * 1.2)
        return amplitudeFactor * 0.4 + rhythmConsistency() * 0.2 + 0.2 + isolationFactor * 0.2
    }

    private fun variance(values: List<Double>): Double {
        if (values.size <= 1) return 0.0
        val mean = values.average()
        return values.map { (it - mean) * (it - mean) }.average()
    }

    private fun <T> ArrayDeque<T>.addCapped(value: T) {
        addLast(value)
        if (size > INTERVAL_HISTORY) removeFirst()
    }

    companion object {
        private const val SMOOTHING_SIZE = 3
        private const val WINDOW_SIZE = 100
        private const val INTERVAL_HISTORY = 5
        private const val DIRECTION_CHANGE_SENSITIVITY = 150.0
        private const val PEAK_THRESHOLD = 400
        private const val FAST_MOVEMENT_MS = 300.0
        private const val MIN_REQUIRED_EXTREMES = 3
        private const val MAX_REQUIRED_EXTREMES = 4
        private const val MAX_VALID_VALUE = 6000
        private const val RHYTHM_CONSISTENCY_THRESHOLD = 0.5
        private const val MIN_CONFIDENCE = 0.7
        private const val EXTREME_WINDOW_MS = 2_000L
        private const val MAX_EXTREME_SPAN_MS = 1_300L
        private const val MIN_ISOLATION = 1.0
        private const val MAX_GAP_MS = 500L
    }
}
