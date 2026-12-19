package eu.darken.capod.main.ui.presscontrols

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.reaction.core.stem.StemActionsConfig
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import org.junit.Test
import org.robolectric.annotation.GraphicsMode
import testhelpers.compose.BaseComposeRobolectricTest

class PressMappingsCardTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    // Legacy Robolectric graphics measures text without wrapping it.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun `a narrow card with large text keeps the whole upgrade chip`() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.4f)) {
                PreviewWrapper {
                    Box(Modifier.width(160.dp)) {
                        PressMappingsCard(stemActions = StemActionsConfig(), isPro = false)
                    }
                }
            }
        }

        val label = context.getString(R.string.upgrade_badge_chip_label)
        val badge = composeRule.onNodeWithContentDescription(label, substring = true, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        badge.right - badge.left shouldBeGreaterThanOrEqualTo 40.dp
        badge.right shouldBeLessThanOrEqualTo 160.dp
    }
}
