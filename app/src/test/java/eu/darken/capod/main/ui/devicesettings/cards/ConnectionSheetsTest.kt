package eu.darken.capod.main.ui.devicesettings.cards

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.ConnectionStatus
import org.junit.Assert.assertTrue
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class ConnectionSheetsTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun text(res: Int) = context.getString(res)

    private fun renderRequirement(hadAapSessionBefore: Boolean, sdkInt: Int) {
        composeRule.setContent {
            PreviewWrapper {
                AapRequirementContent(
                    hadAapSessionBefore = hadAapSessionBefore,
                    sdkInt = sdkInt,
                    onOpenTechnicalDetails = {},
                    onDismiss = {},
                )
            }
        }
    }

    private fun assertOnlyHint(expected: Int) {
        listOf(
            R.string.device_settings_aap_requirement_worked_before,
            R.string.device_settings_aap_requirement_android_old,
            R.string.device_settings_aap_requirement_android_16,
            R.string.device_settings_aap_requirement_android_new,
        ).forEach { res ->
            composeRule.onAllNodesWithText(text(res)).assertCountEquals(if (res == expected) 1 else 0)
        }
    }

    @Test
    fun `Android 15 and older get the Android 17 hint`() {
        renderRequirement(hadAapSessionBefore = false, sdkInt = 35)
        assertOnlyHint(R.string.device_settings_aap_requirement_android_old)
    }

    @Test
    fun `Android 16 gets the manufacturer update hint`() {
        renderRequirement(hadAapSessionBefore = false, sdkInt = 36)
        assertOnlyHint(R.string.device_settings_aap_requirement_android_16)
    }

    @Test
    fun `Android 17 and newer get the supported hint`() {
        renderRequirement(hadAapSessionBefore = false, sdkInt = 37)
        assertOnlyHint(R.string.device_settings_aap_requirement_android_new)
    }

    @Test
    fun `an earlier session replaces the version hint`() {
        renderRequirement(hadAapSessionBefore = true, sdkInt = 35)
        assertOnlyHint(R.string.device_settings_aap_requirement_worked_before)
    }

    @Test
    fun `technical details action invokes its callback`() {
        var opened = false
        composeRule.setContent {
            PreviewWrapper {
                AapRequirementContent(
                    hadAapSessionBefore = false,
                    sdkInt = 36,
                    onOpenTechnicalDetails = { opened = true },
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText(text(R.string.device_settings_aap_requirement_details_action)).performClick()
        composeRule.runOnIdle { assertTrue(opened) }
    }

    private val isSelected = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)

    @Test
    fun `exactly the current state's row is selected`() {
        composeRule.setContent { PreviewWrapper { ConnectionInfoContent(status = ConnectionStatus.NEARBY) } }
        composeRule.onAllNodes(isSelected).assertCountEquals(1)
        composeRule.onAllNodes(isSelected and hasText(text(R.string.device_settings_status_nearby)))
            .assertCountEquals(1)
    }

    @Test
    fun `while connecting the connected row is selected and explains it`() {
        composeRule.setContent { PreviewWrapper { ConnectionInfoContent(status = ConnectionStatus.CONNECTING) } }
        composeRule.onAllNodes(isSelected).assertCountEquals(1)
        composeRule.onAllNodes(
            isSelected and
                hasText(text(R.string.device_settings_status_connected)) and
                hasText(text(R.string.device_settings_connection_connecting_note)),
        ).assertCountEquals(1)
    }

    @Test
    fun `the connecting note only shows while connecting`() {
        composeRule.setContent { PreviewWrapper { ConnectionInfoContent(status = ConnectionStatus.CONNECTED) } }
        composeRule.onAllNodesWithText(text(R.string.device_settings_connection_connecting_note), useUnmergedTree = true)
            .assertCountEquals(0)
    }
}
