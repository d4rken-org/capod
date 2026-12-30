package eu.darken.capod.main.ui.tile

import android.util.Log
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import testhelpers.BaseTest
import testhelpers.TestApplication

/**
 * In restricted backup mode the process runs the base Application, so Hilt cannot inject,
 * but the system may still create and bind the tile service there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class AncTileServiceBackupModeTest : BaseTest() {

    @Test
    fun `tile stays inert without Hilt instead of crashing`() {
        val service = Robolectric.buildService(AncTileService::class.java).create().get()

        service.onTileAdded()
        repeat(2) {
            service.onStartListening()
            service.onStopListening()
        }
        service.onClick()
        // No destroy(): Robolectric 4.15's ShadowTileService breaks Service.onDestroy, and onDestroy touches no injected field.

        ShadowLog.getLogsForTag("CAP:Tile:Anc").any { it.type == Log.WARN } shouldBe true
    }
}
