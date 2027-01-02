package eu.darken.capod.e2e

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DashboardPermissionsTest {

    private val app = CapodApp()

    @get:Rule
    val failureCapture = FailureCapture(app.device)

    @Before
    fun resetToFirstRunState() = app.resetToFirstRunState()

    @Test
    fun permissionsRevokedAfterSetupAreGrantedFromTheDashboard() {
        app.launch()
        app.completeOnboarding()
        app.await(app.text("overview_monitoring_off_label"))

        app.revokeDashboardPermissions()
        app.launch()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) app.await(app.text("permission_nearby_devices_label"))
        app.grantDashboardPermissions()
        app.await(app.text("overview_monitoring_off_label"))
        app.assertAbsent(app.text("general_continue_action"))
    }
}
