package eu.darken.capod.main.ui.overview

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.main.ui.overview.cards.components.DeviceConnectionBadge
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapPodState
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class DeviceConnectionBadgeTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun render(aap: AapPodState.ConnectionState) {
        val device = PodDevice(
            profileId = "profile",
            ble = null,
            aap = AapPodState(connectionState = aap),
            profileAddress = "AA:BB:CC:DD:EE:FF",
            profileModel = PodModel.AIRPODS_PRO2,
        )
        composeRule.setContent { PreviewWrapper { DeviceConnectionBadge(state = device.connectionState) } }
    }

    private fun directLinkIcons() =
        composeRule.onAllNodesWithContentDescription(context.getString(R.string.signal_badge_aap_cd))

    @Test
    fun `a handshake in progress shows no direct-link icon`() {
        render(AapPodState.ConnectionState.HANDSHAKING)
        directLinkIcons().assertCountEquals(0)
    }

    @Test
    fun `a ready session shows the direct-link icon`() {
        render(AapPodState.ConnectionState.READY)
        directLinkIcons().assertCountEquals(1)
    }
}
