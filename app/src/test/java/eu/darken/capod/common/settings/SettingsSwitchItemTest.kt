package eu.darken.capod.common.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Notifications
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import eu.darken.capod.common.compose.PreviewWrapper
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class SettingsSwitchItemTest : BaseComposeRobolectricTest() {

    private val changes = mutableListOf<Boolean>()

    private fun setContent(checked: Boolean, enabled: Boolean = true) {
        composeRule.setContent {
            PreviewWrapper {
                SettingsSwitchItem(
                    icon = Icons.TwoTone.Notifications,
                    title = "Extra notification",
                    subtitle = "Shows a second notification",
                    checked = checked,
                    onCheckedChange = { changes += it },
                    enabled = enabled,
                )
            }
        }
    }

    @Test
    fun `tapping an off row turns it on once`() {
        setContent(checked = false)

        composeRule.onNode(isToggleable()).assertIsOff().performClick()

        composeRule.runOnIdle {
            changes shouldBe listOf(true)
        }
    }

    @Test
    fun `tapping an on row turns it off once`() {
        setContent(checked = true)

        composeRule.onNode(isToggleable()).assertIsOn().performClick()

        composeRule.runOnIdle {
            changes shouldBe listOf(false)
        }
    }

    @Test
    fun `the whole row is the single switch target`() {
        setContent(checked = true)

        composeRule.onAllNodes(isToggleable()).assertCountEquals(1)

        val switchRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        val row = isToggleable() and switchRole and
            hasText("Extra notification") and
            hasText("Shows a second notification")
        composeRule.onNode(row).assertExists()
    }

    @Test
    fun `a disabled row ignores taps`() {
        setContent(checked = false, enabled = false)

        composeRule.onNode(isToggleable())
            .assertIsNotEnabled()
            .performTouchInput { click() }

        composeRule.runOnIdle {
            changes.shouldBeEmpty()
        }
    }
}
