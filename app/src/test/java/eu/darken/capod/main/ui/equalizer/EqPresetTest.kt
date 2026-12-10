package eu.darken.capod.main.ui.equalizer

import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class EqPresetTest : BaseTest() {

    @Test
    fun `every preset is recognised from its own bands`() {
        EqPreset.entries.forEach { preset ->
            preset.toCustomEq().matchingPreset() shouldBe preset
        }
    }

    @Test
    fun `a preset is recognised whether the equalizer is on or off`() {
        AapSetting.CustomEq(enabled = false, low = 70, mid = 50, high = 50).matchingPreset() shouldBe EqPreset.BASS_BOOST
    }

    @Test
    fun `bands one step away from a preset are custom`() {
        AapSetting.CustomEq(enabled = true, low = 71, mid = 50, high = 50).matchingPreset().shouldBeNull()
    }

    @Test
    fun `presets switch the equalizer on`() {
        EqPreset.entries.forEach { it.toCustomEq().enabled shouldBe true }
    }
}
