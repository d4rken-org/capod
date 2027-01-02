package eu.darken.capod.main.ui.overview

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.compose.preview.MOCK_NOW
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.main.ui.overview.cards.components.SelectAirPodsBanner
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.profiles.core.AppleDeviceProfile
import org.junit.Assert.assertTrue
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class SelectAirPodsBannerTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `one match asks whether these are yours, several name the count`() {
        composeRule.setContent {
            PreviewWrapper {
                Column {
                    SelectAirPodsBanner(nearbyCount = 1, onClick = {})
                    SelectAirPodsBanner(nearbyCount = 3, onClick = {})
                }
            }
        }

        composeRule.onAllNodesWithText(context.getString(R.string.overview_card_select_airpods_title))
            .assertCountEquals(1)
        composeRule.onAllNodesWithText(
            context.resources.getQuantityString(R.plurals.overview_card_select_airpods_several_title, 3, 3)
        ).assertCountEquals(1)
    }

    @Test
    fun `tapping the banner invokes the callback`() {
        var clicked = false

        composeRule.setContent {
            PreviewWrapper {
                SelectAirPodsBanner(nearbyCount = 1, onClick = { clicked = true })
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.overview_card_select_airpods_title))
            .performSemanticsAction(SemanticsActions.OnClick)

        composeRule.runOnIdle {
            assertTrue(clicked)
        }
    }

    private fun unselectedState(devices: List<PodDevice>) = OverviewViewModel.State(
        now = MOCK_NOW,
        permissions = emptySet(),
        devices = devices,
        isDebug = false,
        isBluetoothEnabled = true,
        effectiveMode = MonitorMode.MANUAL,
        profiles = listOf(AppleDeviceProfile(id = UNSELECTED_ID, label = "My Headphones")),
        upgradeInfo = MockPodDataProvider.fossInfo(isPro = true),
        showUnmatchedDevices = false,
    )

    @Test
    fun `without a nearby card the off-card asks for the paired device`() {
        composeRule.setContent {
            PreviewWrapper {
                OverviewScreen(
                    state = unselectedState(emptyList()),
                    onRequestPermission = {},
                    onBluetoothSettings = {},
                    onManageDevices = {},
                    onSettings = {},
                    onUpgrade = {},
                    onToggleUnmatched = {},
                )
            }
        }

        composeRule.onAllNodesWithText(context.getString(R.string.overview_monitoring_off_label))
            .assertCountEquals(1)
    }

    @Test
    fun `an unselected card names the model and replaces the off-card`() {
        val device = MockPodDataProvider.dualPodMissingPairedDevice().copy(profileId = UNSELECTED_ID)

        composeRule.setContent {
            PreviewWrapper {
                OverviewScreen(
                    state = unselectedState(listOf(device, device.copy())),
                    onRequestPermission = {},
                    onBluetoothSettings = {},
                    onManageDevices = {},
                    onSettings = {},
                    onUpgrade = {},
                    onToggleUnmatched = {},
                )
            }
        }

        composeRule.onAllNodesWithText(context.getString(R.string.overview_card_not_selected_label))
            .assertCountEquals(1)
        composeRule.onAllNodesWithText(PodModel.AIRPODS_PRO2.label).assertCountEquals(1)
        composeRule.onAllNodesWithText("My Headphones").assertCountEquals(0)
        composeRule.onAllNodesWithText(
            context.resources.getQuantityString(R.plurals.overview_card_select_airpods_several_title, 2, 2)
        ).assertCountEquals(1)
        composeRule.onAllNodesWithText(context.getString(R.string.overview_monitoring_off_label))
            .assertCountEquals(0)
    }

    companion object {
        private const val UNSELECTED_ID = "unselected-profile"
    }
}
