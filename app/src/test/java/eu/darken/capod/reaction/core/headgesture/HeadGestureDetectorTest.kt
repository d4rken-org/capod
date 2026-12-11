package eu.darken.capod.reaction.core.headgesture

import eu.darken.capod.reaction.core.headgesture.HeadGestureDetector.Gesture
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class HeadGestureDetectorTest : BaseTest() {

    private fun HeadGestureDetector.firstGesture(
        samples: List<HeadGestureFixtures.Sample>,
        offsetMs: Long = 0,
    ): Gesture? = samples.firstNotNullOfOrNull { process(it.horizontal, it.vertical, it.timeMs + offsetMs) }

    @Test
    fun `captured nods are a nod`() {
        HeadGestureDetector().firstGesture(HeadGestureFixtures.NODS) shouldBe Gesture.NOD
    }

    @Test
    fun `captured shakes are a shake`() {
        HeadGestureDetector().firstGesture(HeadGestureFixtures.SHAKES) shouldBe Gesture.SHAKE
    }

    @Test
    fun `holding still is no gesture`() {
        HeadGestureDetector().firstGesture(HeadGestureFixtures.STILL).shouldBeNull()
    }

    @Test
    fun `natural nod during a call is a nod, not a shake`() {
        // The nod moves the horizontal axis too (isolation only ~1.5); a stricter gate turns it into a shake.
        HeadGestureDetector().firstGesture(HeadGestureFixtures.CALL_NOD) shouldBe Gesture.NOD
    }

    @Test
    fun `natural shake during a call is a shake`() {
        HeadGestureDetector().firstGesture(HeadGestureFixtures.CALL_SHAKE) shouldBe Gesture.SHAKE
    }

    @Test
    fun `turning the head and adjusting a bud is no gesture`() {
        // Three alternating vertical extremes, but spread over 1.7 s instead of a nod's ~1 s.
        HeadGestureDetector().firstGesture(HeadGestureFixtures.CALL_ADJUSTING).shouldBeNull()
    }

    @Test
    fun `after the scripted shakes, the trailing movement is still a shake`() {
        val detector = HeadGestureDetector()
        val gestures = HeadGestureFixtures.SHAKES.mapNotNull { s ->
            detector.process(s.horizontal, s.vertical, s.timeMs)?.also { detector.reset() }
        }
        gestures.toSet() shouldBe setOf(Gesture.SHAKE)
    }

    @Test
    fun `a gap between samples starts over`() {
        val detector = HeadGestureDetector()
        val nods = HeadGestureFixtures.NODS
        val firstHalf = nods.takeWhile { it.timeMs < 3_800 }
        val secondHalf = nods.dropWhile { it.timeMs < 3_800 }

        detector.firstGesture(firstHalf).shouldBeNull()
        // The same movement continues, but after a second without samples: earlier extremes are gone.
        detector.firstGesture(secondHalf.take(8), offsetMs = 1_000).shouldBeNull()
    }

    @Test
    fun `reset forgets partial movement`() {
        val detector = HeadGestureDetector()
        detector.firstGesture(HeadGestureFixtures.NODS.takeWhile { it.timeMs < 3_800 })
        detector.reset()
        detector.firstGesture(HeadGestureFixtures.STILL).shouldBeNull()
    }

    @Test
    fun `out of range values are ignored`() {
        val detector = HeadGestureDetector()
        (0 until 50).forEach { i ->
            val value = if (i % 2 == 0) 30_000 else -30_000
            detector.process(value, value, i * 40L).shouldBeNull()
        }
    }
}
