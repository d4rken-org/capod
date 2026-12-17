package eu.darken.capod.main.ui.devicesettings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.compose.preview.MOCK_NOW
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.pods.core.apple.aap.AapPodState
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class DeviceSettingsScreenSheetTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun text(res: Int) = context.getString(res)

    private fun connected(aap: AapPodState? = null, classic: Boolean = true) = DeviceSettingsViewModel.State(
        device = MockPodDataProvider.dualPodMonitoredWithReactions().copy(aap = aap),
        now = MOCK_NOW,
        isPro = true,
        isClassicallyConnected = classic,
    )

    private fun openRequirementSheet(initial: DeviceSettingsViewModel.State): (DeviceSettingsViewModel.State) -> Unit {
        var state by mutableStateOf(initial)
        composeRule.setContent {
            PreviewWrapper { DeviceSettingsScreen(state = state, onNavigateUp = {}) }
        }
        val title = text(R.string.device_settings_more_settings_title)
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(title))
        composeRule.onNodeWithText(title).performClick()
        composeRule.onAllNodesWithText(text(R.string.device_settings_aap_requirement_intro)).assertCountEquals(1)
        return { state = it }
    }

    @Test
    fun `the explanation closes once the session is ready`() {
        val update = openRequirementSheet(connected())
        update(connected(aap = AapPodState(connectionState = AapPodState.ConnectionState.READY)))
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(text(R.string.device_settings_aap_requirement_intro)).assertCountEquals(0)
    }

    @Test
    fun `the explanation closes when the device disconnects`() {
        val update = openRequirementSheet(connected())
        update(connected(classic = false))
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(text(R.string.device_settings_aap_requirement_intro)).assertCountEquals(0)
    }

    @Test
    fun `the explanation stays open through a handshake`() {
        val update = openRequirementSheet(connected())
        update(connected(aap = AapPodState(connectionState = AapPodState.ConnectionState.HANDSHAKING)))
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(text(R.string.device_settings_aap_requirement_intro)).assertCountEquals(1)
    }
}
