package eu.darken.capod.main.ui.onboarding

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import org.junit.Assert.assertEquals
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class OnboardingScreenTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun string(id: Int) = context.getString(id)

    private var finished = 0
    private var bluetoothSettings = 0
    private var privacyPolicy = 0
    private lateinit var backDispatcher: OnBackPressedDispatcher

    private fun show() {
        composeRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            PreviewWrapper {
                OnboardingScreen(
                    onBluetoothSettings = { bluetoothSettings++ },
                    onPrivacyPolicy = { privacyPolicy++ },
                    onFinish = { finished++ },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun tap(id: Int) {
        composeRule.onNodeWithText(string(id)).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
    }

    @Test
    fun `continue steps from welcome to privacy, and only the last continue finishes`() {
        show()
        composeRule.onNodeWithText(string(R.string.onboarding_welcome_title)).assertIsDisplayed()

        tap(R.string.general_continue_action)
        composeRule.onNodeWithText(string(R.string.onboarding_privacy_title)).assertIsDisplayed()
        assertEquals(0, finished)

        tap(R.string.general_continue_action)
        assertEquals(1, finished)
    }

    @Test
    fun `skip jumps to the privacy page and is gone there`() {
        show()

        tap(R.string.onboarding_skip_action)

        composeRule.onNodeWithText(string(R.string.onboarding_privacy_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText(string(R.string.onboarding_skip_action)).assertCountEquals(0)
        assertEquals(0, finished)
    }

    @Test
    fun `back on the privacy page returns to welcome`() {
        show()
        tap(R.string.general_continue_action)

        composeRule.runOnUiThread { backDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.onboarding_welcome_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.onboarding_skip_action)).assertIsDisplayed()
        assertEquals(0, finished)
    }

    @Test
    fun `the pairing card opens Bluetooth settings`() {
        show()

        tap(R.string.general_open_bluetooth_settings_action)

        assertEquals(1, bluetoothSettings)
    }

    @Test
    fun `the privacy page opens the privacy policy`() {
        show()
        tap(R.string.onboarding_skip_action)

        tap(R.string.onboarding_privacy_read_action)

        assertEquals(1, privacyPolicy)
    }
}
