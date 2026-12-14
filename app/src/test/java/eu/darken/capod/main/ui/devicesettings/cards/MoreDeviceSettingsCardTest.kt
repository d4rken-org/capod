package eu.darken.capod.main.ui.devicesettings.cards

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import org.junit.Assert.assertTrue
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class MoreDeviceSettingsCardTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `lists the sections and opens the explanation on tap`() {
        var opened = false
        composeRule.setContent {
            PreviewWrapper {
                MoreDeviceSettingsCard(sectionNames = listOf("Noise", "Sound"), onLearnMore = { opened = true })
            }
        }
        val separator = context.getString(R.string.device_settings_more_settings_separator)
        composeRule.onAllNodesWithText("Noise${separator}Sound").assertCountEquals(1)

        composeRule.onNodeWithText(context.getString(R.string.device_settings_more_settings_title)).performClick()
        composeRule.runOnIdle { assertTrue(opened) }
    }
}
