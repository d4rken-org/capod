package eu.darken.capod.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionDeniedTest {

    private val app = CapodApp()

    @get:Rule
    val failureCapture = FailureCapture(app.device)

    @Before
    fun resetToFirstRunState() = app.resetToFirstRunState()

    @After
    fun clearDenials() = app.clearDenials(app.scanPermissions)

    @Test
    fun permanentlyDeniedPermissionLeadsToAppSettings() {
        app.launch()
        app.completeOnboarding()
        // Scan-blocking cards come first, so the first Grant button is the Nearby devices (or location) card's.
        val grant = app.text("general_grant_permission_action")
        if (app.denyPermanently(app.scanPermissions)) {
            app.click(grant)
        } else {
            // Without pm support, deny twice: Android stops asking after the second denial.
            repeat(2) {
                app.click(grant)
                app.denyPermissionDialog()
            }
        }
        app.await(app.text("permission_permanently_denied_description"))
        app.await(app.text("permission_try_again_action"))

        app.click(app.text("general_open_app_settings_action"))
        app.await(By.pkg(SETTINGS_PKG))

        // App info opens inside CAPod's task; leaving it there breaks the next test's relaunch.
        app.device.pressBack()
        app.await(By.pkg(CapodApp.PKG))
    }

    companion object {
        private const val SETTINGS_PKG = "com.android.settings"
    }
}
