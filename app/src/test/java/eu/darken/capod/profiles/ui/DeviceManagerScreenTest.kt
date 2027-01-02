package eu.darken.capod.profiles.ui

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.profiles.core.AppleDeviceProfile
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class DeviceManagerScreenTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `a profile with model UNKNOWN shows the editor's auto label instead of Unknown`() {
        composeRule.setContent {
            PreviewWrapper {
                DeviceManagerScreen(
                    state = DeviceManagerViewModel.State(
                        profiles = listOf(
                            AppleDeviceProfile(id = "a", label = "My Headphones", model = PodModel.UNKNOWN),
                            AppleDeviceProfile(id = "b", label = "Work AirPods", model = PodModel.AIRPODS_PRO2),
                        ),
                    ),
                    onBack = {},
                    onAddDevice = {},
                    onEditProfile = {},
                )
            }
        }

        composeRule.onAllNodesWithText(context.getString(R.string.profiles_model_auto_label)).assertCountEquals(1)
        composeRule.onAllNodesWithText(PodModel.UNKNOWN.label).assertCountEquals(0)
        composeRule.onAllNodesWithText(PodModel.AIRPODS_PRO2.label).assertCountEquals(1)
    }
}
