package eu.darken.capod.common.settings

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import io.kotest.assertions.withClue
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.robolectric.annotation.GraphicsMode
import testhelpers.compose.BaseComposeRobolectricTest

class SettingsBaseItemTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun setValueRow(
        enabled: Boolean = true,
        requiresUpgrade: Boolean = false,
        showValueArrow: Boolean = true,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ) = setContent(layoutDirection = layoutDirection) {
        SettingsBaseItem(
            icon = Icons.TwoTone.Notifications,
            title = "Theme",
            subtitle = "How the app looks",
            value = "Dark",
            showValueArrow = showValueArrow,
            enabled = enabled,
            requiresUpgrade = requiresUpgrade,
            onClick = {},
        )
    }

    private fun setContent(
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDirection,
                LocalDensity provides Density(density = density.density, fontScale = fontScale),
            ) {
                PreviewWrapper { content() }
            }
        }
    }

    private fun arrow() = composeRule.onNodeWithTag(SettingsItemTags.VALUE_ARROW, useUnmergedTree = true)

    @Test
    fun `the value sits on its own line below the description, at the end edge`() {
        setValueRow()

        val description = composeRule.onNodeWithText("How the app looks", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val value = composeRule.onNodeWithText("Dark", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val arrow = arrow().getUnclippedBoundsInRoot()
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()

        value.top shouldBeGreaterThanOrEqualTo description.bottom
        value.right shouldBe arrow.left
        arrow.right shouldBe root.right - 16.dp
    }

    @Test
    fun `RTL puts the value at the start edge`() {
        setValueRow(layoutDirection = LayoutDirection.Rtl)

        val value = composeRule.onNodeWithText("Dark", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val arrow = arrow().getUnclippedBoundsInRoot()
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()

        arrow.left shouldBe root.left + 16.dp
        value.left shouldBe arrow.right
    }

    @Test
    fun `the arrow shows for an enabled picker row`() {
        setValueRow()
        arrow().assertExists()
    }

    @Test
    fun `a disabled row hides the arrow`() {
        setValueRow(enabled = false)
        arrow().assertDoesNotExist()
    }

    @Test
    fun `a Pro-locked row hides the arrow`() {
        setValueRow(requiresUpgrade = true)
        arrow().assertDoesNotExist()
    }

    @Test
    fun `a row that opens no picker hides the arrow`() {
        setValueRow(showValueArrow = false)
        arrow().assertDoesNotExist()
    }

    // Legacy Robolectric graphics measures text without wrapping it.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun `large text never truncates the title and shows the chip as a star`() {
        val title = "Wiedergabe automatisch unterbrechen beim Herausnehmen"
        setContent(fontScale = 2f) {
            SettingsSwitchItem(
                icon = Icons.TwoTone.Notifications,
                title = title,
                subtitle = null,
                checked = false,
                onCheckedChange = {},
                requiresUpgrade = true,
            )
        }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(title, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action!!
            .invoke(layouts)
        val layout = layouts.single()
        withClue("lines=${layout.lineCount} size=${layout.size} paragraphWidth=${layout.multiParagraph.width}") {
            layout.hasVisualOverflow shouldBe false
            layout.isLineEllipsized(layout.lineCount - 1) shouldBe false
            layout.lineCount shouldBeGreaterThan 2
        }

        val label = context.getString(R.string.upgrade_badge_chip_label)
        composeRule.onNodeWithText(label, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(label, substring = true).assertExists()
    }
}
