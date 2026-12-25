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

    @Test fun `case shows when opened, or closed with both pods inside`() {
        PodsTileCase.from(LidState.OPEN, bothInCase = false, anyInEar = false) shouldBe PodsTileCase.OPEN
        PodsTileCase.from(LidState.CLOSED, bothInCase = true, anyInEar = false) shouldBe PodsTileCase.CLOSED
        PodsTileCase.from(LidState.CLOSED, bothInCase = false, anyInEar = false) shouldBe null
        PodsTileCase.from(LidState.NOT_IN_CASE, bothInCase = false, anyInEar = false) shouldBe null
        PodsTileCase.from(null, bothInCase = false, anyInEar = false) shouldBe null
    }

    @Test fun `case stays hidden while a pod is worn`() {
        PodsTileCase.from(LidState.OPEN, bothInCase = false, anyInEar = true) shouldBe null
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
