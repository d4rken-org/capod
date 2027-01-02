package eu.darken.capod.e2e

import android.os.Build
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
        app.continueUntil(app.text("onboarding_access_title"))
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
        // Setup can't continue without the permission, so it offers Skip instead.
        app.await(app.text("permission_permanently_denied_description"))
        app.click(app.text("onboarding_skip_action"))

        // The access step's own denied card must be gone, or the checks below would find that one.
        app.awaitGone(app.text("onboarding_access_title"))
        // Below API 31 the scan permission is location, which keeps the picker (OnboardingScreenTest). The picker opens
        // on arrival and scrolls the step's title away, so its menu marks the step there.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            app.await(app.text("profiles_paired_device_not_listed_title"))
        } else {
            app.await(app.text("onboarding_device_title"))
            app.await(app.text("permission_permanently_denied_description"))
            app.assertAbsent(app.text("profiles_paired_device_placeholder"))
        }
        app.completeOnboarding()

        // The dashboard keeps asking, and finds out again that Android won't. Its scan-blocking card comes first too.
        app.click(grant)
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
