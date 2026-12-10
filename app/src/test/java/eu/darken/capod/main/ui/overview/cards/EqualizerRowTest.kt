package eu.darken.capod.main.ui.overview.cards

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.SystemTimeSource
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import io.kotest.matchers.shouldBe
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class EqualizerRowTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val equalizerLabel get() = context.getString(R.string.device_settings_equalizer_label)

    private var equalizerClicks = 0

    private fun setContent(eq: AapSetting.CustomEq, showWhileOff: Boolean = true) {
        val base = MockPodDataProvider.dualPodFullyLoaded()
        val device = base.copy(aap = base.aap!!.withSetting(AapSetting.CustomEq::class, eq))
        composeRule.setContent {
            PreviewWrapper {
                DualPodsCard(
                    device = device,
                    showDebug = false,
                    now = SystemTimeSource.now(),
                    onEqualizer = { equalizerClicks++ },
                    showEqualizerWhileOff = showWhileOff,
                )
            }
        }
    }

    private fun row(subline: String) = hasText(equalizerLabel) and hasText(subline) and hasClickAction()

    @Test
    fun `custom values read Custom and the row opens the equalizer`() {
        setContent(AapSetting.CustomEq(enabled = true, low = 70, mid = 45, high = 60))

        composeRule.onNode(row(context.getString(R.string.device_settings_equalizer_state_custom)))
            .performSemanticsAction(SemanticsActions.OnClick)

        equalizerClicks shouldBe 1
    }

    @Test
    fun `values matching a preset are labelled with the preset`() {
        setContent(AapSetting.CustomEq(enabled = true, low = 70, mid = 50, high = 50))

        composeRule.onNode(row(context.getString(R.string.device_settings_equalizer_preset_bass_boost)))
            .assertExists()
    }

    @Test
    fun `an equalizer that is off still shows by default`() {
        setContent(AapSetting.CustomEq(enabled = false, low = 70, mid = 50, high = 50))

        composeRule.onNode(row(context.getString(R.string.device_settings_equalizer_state_off)))
            .assertExists()
    }

    @Test
    fun `an equalizer that is off is hidden when the user asked for it`() {
        setContent(AapSetting.CustomEq(enabled = false, low = 70, mid = 50, high = 50), showWhileOff = false)

        composeRule.onNode(hasText(equalizerLabel)).assertDoesNotExist()
    }
}
