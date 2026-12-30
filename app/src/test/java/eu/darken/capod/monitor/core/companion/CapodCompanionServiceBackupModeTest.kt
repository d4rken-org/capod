package eu.darken.capod.monitor.core.companion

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
 * but the system may still bind the companion service there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class CapodCompanionServiceBackupModeTest : BaseTest() {

    @Test
    fun `companion service stays inert without Hilt instead of crashing`() {
        Robolectric.buildService(CapodCompanionService::class.java).create().destroy()

        ShadowLog.getLogsForTag("CAP:Monitor:Companion:Service").any { it.type == Log.WARN } shouldBe true
    }
}
