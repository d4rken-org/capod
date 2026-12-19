package eu.darken.capod.common.settings

import android.content.Context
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
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class SettingsSwitchItemTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val changes = mutableListOf<Boolean>()
    private var upgradeClicks = 0

    private val switchRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
    private val buttonRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    private fun setContent(
        checked: Boolean,
        enabled: Boolean = true,
        requiresUpgrade: Boolean = false,
        withUpgradeHandler: Boolean = true,
    ) {
        composeRule.setContent {
            PreviewWrapper {
                SettingsSwitchItem(
                    icon = Icons.TwoTone.Notifications,
                    title = "Extra notification",
                    subtitle = "Shows a second notification",
                    checked = checked,
                    onCheckedChange = { changes += it },
                    enabled = enabled,
                    requiresUpgrade = requiresUpgrade,
                    onUpgrade = if (withUpgradeHandler) ({ upgradeClicks++ }) else null,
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

    @Test
    fun `a locked row is a button that opens the upgrade`() {
        setContent(checked = false, requiresUpgrade = true)

        composeRule.onAllNodes(isToggleable()).assertCountEquals(0)
        composeRule.onNode(buttonRole and hasText("Extra notification")).performClick()

        composeRule.runOnIdle {
            upgradeClicks shouldBe 1
            changes.shouldBeEmpty()
        }
    }

    @Test
    fun `a locked row never toggles without an upgrade handler`() {
        setContent(checked = false, requiresUpgrade = true, withUpgradeHandler = false)

        composeRule.onNode(buttonRole and hasText("Extra notification")).performClick()

        composeRule.runOnIdle {
            changes.shouldBeEmpty()
        }
    }

    @Test
    fun `a locked row that shows on is still a button that opens the upgrade`() {
        setContent(checked = true, requiresUpgrade = true)

        composeRule.onAllNodes(isToggleable()).assertCountEquals(0)
        composeRule.onNode(buttonRole and hasText("Extra notification")).performClick()

        composeRule.runOnIdle {
            upgradeClicks shouldBe 1
            changes.shouldBeEmpty()
        }
    }

    @Test
    fun `TalkBack reads the title, then the upgrade badge, then the description`() {
        setContent(checked = false, requiresUpgrade = true)

        val row = composeRule.onNode(buttonRole, useUnmergedTree = true).fetchSemanticsNode()
        val spoken = row.children.flatMap { child ->
            child.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text } +
                child.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
        }
        val badge = spoken.single { it.contains(context.getString(R.string.upgrade_badge_chip_label)) }

        spoken shouldBe listOf("Extra notification", badge, "Shows a second notification")
    }

    @Test
    fun `TalkBack hears whether a locked row is in effect`() {
        setContent(checked = true, requiresUpgrade = true)
        composeRule.onNode(buttonRole and hasStateDescription(context.getString(R.string.general_state_on_label)))
            .assertExists()
    }

    @Test
    fun `TalkBack hears a locked row that is off`() {
        setContent(checked = false, requiresUpgrade = true)
        composeRule.onNode(buttonRole and hasStateDescription(context.getString(R.string.general_state_off_label)))
            .assertExists()
    }

    @Test
    fun `an unlocked row leaves the on and off announcement to the switch role`() {
        setContent(checked = true)
        composeRule.onNode(isToggleable() and SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            .assertExists()
    }
}
