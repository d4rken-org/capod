package eu.darken.capod.main.ui.devicesettings.cards

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import org.junit.Assert.assertTrue
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class NotConnectedCardTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun text(res: Int) = context.getString(res)

    private fun render(
        isNearby: Boolean,
        isNudgeAvailable: Boolean = true,
        isForceConnecting: Boolean = false,
        onConnect: (() -> Unit)? = {},
    ) {
        composeRule.setContent {
            PreviewWrapper {
                NotConnectedCard(
                    isNearby = isNearby,
                    isNudgeAvailable = isNudgeAvailable,
                    isForceConnecting = isForceConnecting,
                    onConnect = onConnect,
                )
            }
        }
    }

    @Test
    fun `not nearby explains the state without a button`() {
        render(isNearby = false, onConnect = null)
        composeRule.onAllNodesWithText(text(R.string.device_settings_status_not_nearby)).assertCountEquals(1)
        composeRule.onAllNodesWithText(text(R.string.device_settings_not_connected_connect_action)).assertCountEquals(0)
        composeRule.onAllNodesWithText(text(R.string.device_settings_not_connected_open_settings_action))
            .assertCountEquals(0)
    }

    @Test
    fun `nearby offers connect and invokes the callback`() {
        var connected = false
        render(isNearby = true, onConnect = { connected = true })
        composeRule.onNodeWithText(text(R.string.device_settings_not_connected_connect_action)).performClick()
        composeRule.runOnIdle { assertTrue(connected) }
    }

    @Test
    fun `without a working nudge the button opens Bluetooth settings`() {
        render(isNearby = true, isNudgeAvailable = false)
        composeRule.onAllNodesWithText(text(R.string.device_settings_not_connected_open_settings_action))
            .assertCountEquals(1)
        composeRule.onAllNodesWithText(text(R.string.device_settings_not_connected_connect_action)).assertCountEquals(0)
    }

    @Test
    fun `the button is disabled while a connect is in progress`() {
        render(isNearby = true, isForceConnecting = true)
        composeRule.onNodeWithText(text(R.string.device_settings_not_connected_connect_action)).assertIsNotEnabled()
    }
}
