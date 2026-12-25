package eu.darken.capod.main.ui.widget

import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value.ADAPTIVE
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value.OFF
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value.ON
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value.TRANSPARENCY
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods.LidState
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class PodsTileTest : BaseTest() {

    @Test fun `tapping walks through the modes and wraps around`() {
        val modes = listOf(OFF, ON, TRANSPARENCY, ADAPTIVE)
        PodsTileStateMapper.nextMode(OFF, modes) shouldBe ON
        PodsTileStateMapper.nextMode(ADAPTIVE, modes) shouldBe OFF
    }

    @Test fun `a hidden current mode continues with the first available one`() {
        PodsTileStateMapper.nextMode(OFF, listOf(ON, TRANSPARENCY)) shouldBe ON
    }

    @Test fun `no other mode means nothing to switch to`() {
        PodsTileStateMapper.nextMode(ON, emptyList()) shouldBe null
        PodsTileStateMapper.nextMode(ON, listOf(ON)) shouldBe null
    }

    private fun case(
        lid: LidState?,
        both: Boolean = false,
        left: Boolean = false,
        right: Boolean = false,
        inEar: Boolean = false,
    ) = PodsTileCase.from(lid, bothInCase = both, leftCharging = left, rightCharging = right, anyInEar = inEar)

    @Test fun `open case shows the pods that are inside`() {
        case(LidState.OPEN, left = true) shouldBe PodsTileCase.OPEN_LEFT
        case(LidState.OPEN, right = true) shouldBe PodsTileCase.OPEN_RIGHT
        case(LidState.OPEN, both = true, left = true) shouldBe PodsTileCase.OPEN_BOTH
    }

    @Test fun `case is hidden when a pod is worn or it is closed without both pods`() {
        case(LidState.OPEN, left = true, inEar = true) shouldBe null
        case(LidState.CLOSED, left = true) shouldBe null
        case(LidState.CLOSED, both = true) shouldBe PodsTileCase.CLOSED
        case(LidState.NOT_IN_CASE) shouldBe null
        case(null) shouldBe null
    }

    @Test fun `adding a pod drops it in, updates keep the animation`() {
        val tracker = PodsTileCaseTracker()
        tracker.update(1, PodsTileCase.OPEN_LEFT) shouldBe PodsTileCaseAnimation.LID_OPENS_LEFT
        tracker.update(1, PodsTileCase.OPEN_BOTH) shouldBe PodsTileCaseAnimation.RIGHT_DROPS_IN
        tracker.update(1, PodsTileCase.OPEN_BOTH) shouldBe PodsTileCaseAnimation.RIGHT_DROPS_IN
        tracker.update(1, PodsTileCase.CLOSED) shouldBe PodsTileCaseAnimation.LID_CLOSES
        tracker.update(1, PodsTileCase.OPEN_BOTH) shouldBe PodsTileCaseAnimation.LID_OPENS_BOTH
        tracker.update(1, null) shouldBe null
        tracker.update(2, PodsTileCase.OPEN_BOTH) shouldBe PodsTileCaseAnimation.LID_OPENS_BOTH
    }

    @Test fun `battery text`() {
        PodsTileStateMapper.formatPercent(0.8f) shouldBe "80%"
        PodsTileStateMapper.formatPercent(1f) shouldBe "100%"
        PodsTileStateMapper.formatPercent(-1f) shouldBe "--"
    }

    @Test fun `dot columns include the gaps between glyphs`() {
        DotMatrixText.columns("80%") shouldBe 17
        DotMatrixText.columns("") shouldBe 0
    }
}
