package eu.darken.capod.common.settings

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class UpgradeBadgeTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val label get() = context.getString(R.string.upgrade_badge_chip_label)
    private val description
        get() = context.getString(R.string.common_upgrade_required_label) + ", " + label

    private fun setContent(fontScale: Float) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = fontScale)) {
                PreviewWrapper { UpgradeBadge() }
            }
        }
    }

    @Test
    fun `normal font shows the label`() {
        setContent(fontScale = 1f)

        composeRule.onNodeWithText(label, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription(description).assertExists()
    }

    @Test
    fun `just below the threshold still shows the label`() {
        setContent(fontScale = 1.49f)

        composeRule.onNodeWithText(label, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `large font drops the label but announces the same thing`() {
        setContent(fontScale = 1.5f)

        composeRule.onNodeWithText(label, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(description).assertExists()
    }
}
