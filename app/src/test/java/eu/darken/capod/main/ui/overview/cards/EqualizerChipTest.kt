package eu.darken.capod.main.ui.overview.cards

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithText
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

class EqualizerChipTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val chipLabel: String
        get() = context.getString(
            R.string.device_settings_equalizer_state_custom_summary,
            context.getString(R.string.device_settings_equalizer_label),
            context.getString(
                R.string.device_settings_equalizer_band_offset_positive,
                context.getString(R.string.device_settings_equalizer_band_low),
                20,
            ),
        )

    private var equalizerClicks = 0

    private fun setContent(eq: AapSetting.CustomEq) {
        val base = MockPodDataProvider.dualPodFullyLoaded()
        val device = base.copy(aap = base.aap!!.withSetting(AapSetting.CustomEq::class, eq))
        composeRule.setContent {
            PreviewWrapper {
                DualPodsCard(
                    device = device,
                    showDebug = false,
                    now = SystemTimeSource.now(),
                    onEqualizer = { equalizerClicks++ },
                )
            }
        }
    }

    @Test
    fun `an active equalizer shows on the card and opens the equalizer`() {
        setContent(AapSetting.CustomEq(enabled = true, low = 70, mid = 50, high = 50))

        composeRule.onNodeWithText(chipLabel).performSemanticsAction(SemanticsActions.OnClick)

        equalizerClicks shouldBe 1
    }

    @Test
    fun `an equalizer that is off is not shown`() {
        setContent(AapSetting.CustomEq(enabled = false, low = 70, mid = 50, high = 50))

        composeRule.onNodeWithText(chipLabel).assertDoesNotExist()
    }
}
