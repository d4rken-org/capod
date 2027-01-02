package eu.darken.capod.e2e

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/**
 * Drives the installed app the way a user does. Selectors resolve the app's own string resources,
 * so they follow the device locale.
 */
class CapodApp {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val device: UiDevice = UiDevice.getInstance(instrumentation)
    private val resources = instrumentation.context.packageManager.getResourcesForApplication(PKG)
    private val appLabel = instrumentation.context.packageManager.let {
        it.getApplicationLabel(it.getApplicationInfo(PKG, 0)).toString()
    }

    /** The permissions the dashboard's scan-blocking card asks for on this API level. */
    val scanPermissions: List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    // The runtime permissions setup and the dashboard ask a fresh install for. Counterpart: PermissionTool.
    private val dashboardPermissions = buildList {
        addAll(scanPermissions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    /**
     * Puts [permissions] into the state Android reaches after repeated denials: requests fail without a
     * dialog. Returns false where `pm` has no `set-permission-flags` (API 30).
     */
    fun denyPermanently(permissions: List<String>): Boolean = permissions.all { permission ->
        setPermissionFlags("set-permission-flags", permission)
    }

    fun clearDenials(permissions: List<String>) = permissions.forEach { permission ->
        setPermissionFlags("clear-permission-flags", permission)
    }

    private fun setPermissionFlags(command: String, permission: String): Boolean {
        val output = device.executeShellCommand("pm $command $PKG $permission user-set user-fixed").trim()
        if (output.startsWith("Unknown command")) return false
        if (output.isNotEmpty()) throw AssertionError("pm $command $permission failed: $output")
        return true
    }

    /** Taps Deny, or "Deny & don't ask again" where Android offers it, on the open permission dialog. */
    fun denyPermissionDialog() {
        val deny = await(PERMISSION_DENY, PERMISSION_SETTLE_MS)
        click(deny)
        if (!device.wait(Until.gone(PERMISSION_DENY), PERMISSION_SETTLE_MS)) {
            throw AssertionError("The permission dialog stayed open after tapping Deny")
        }
    }

    private fun missingDashboardPermissions() = dashboardPermissions.filter {
        instrumentation.context.packageManager.checkPermission(it, PKG) != PackageManager.PERMISSION_GRANTED
    }

    fun resetToFirstRunState() {
        val result = device.executeShellCommand("pm clear $PKG").trim()
        if (result != "Success") throw AssertionError("pm clear $PKG failed: $result")
        // A disabled adapter replaces the dashboard's monitoring cards with an enable-Bluetooth prompt.
        device.executeShellCommand("svc bluetooth enable")
    }

    /** Starts the app, or brings its existing task back to the front without restarting it. */
    fun launch() {
        val component = instrumentation.context.packageManager.getLaunchIntentForPackage(PKG)?.component
            ?: throw AssertionError("$PKG has no launcher activity")
        val result = device.executeShellCommand(
            "am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " +
                "-n ${component.flattenToShortString()}"
        )
        if (result.contains("Error")) throw AssertionError("Launching $PKG failed: $result")
    }

    fun forceStop() {
        device.executeShellCommand("am force-stop $PKG")
        awaitGone(By.pkg(PKG))
    }

    /**
     * Steps through onboarding until the dashboard shows, however many steps the installed build has: grants what a
     * step asks for, taps Continue while it is enabled, and Skip otherwise (an emulator has no AirPods to pick).
     */
    fun completeOnboarding() {
        val overview = desc("settings_devices_label")
        val grant = text("general_grant_permission_action")
        val next = text("general_continue_action")
        // Builds before the four-step setup have no Skip string.
        val skip = stringOrNull("onboarding_skip_action")?.let { By.text(it) }
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        var actions = 0
        var requests = 0
        while (actions == 0 || !device.hasObject(overview)) {
            if (actions == 0 && device.hasObject(overview)) throw AssertionError("The dashboard showed without onboarding")
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError("Timed out after ${TIMEOUT_MS}ms stepping through onboarding")
            }
            dismissOtherAppNotResponding()
            closePairedDevicePicker()
            // The pager slides the next page in, so a found button can be gone before the tap.
            try {
                val grantButton = device.findObject(grant)
                val nextButton = device.findObject(next)
                val skipButton = skip?.let { device.findObject(it) }
                // The dashboard can show up between the loop check and here; its Grant belongs to the caller.
                if (actions > 0 && device.hasObject(overview)) break
                when {
                    grantButton != null -> {
                        if (requests == MAX_PERMISSION_REQUESTS) {
                            throw AssertionError("Permission cards still shown after $MAX_PERMISSION_REQUESTS requests")
                        }
                        click(grantButton)
                        requests++
                        allowPermissionDialog()
                    }

                    nextButton != null && isButtonEnabled(nextButton) -> click(nextButton)
                    skipButton != null -> click(skipButton)
                    else -> null
                }?.let { actions++ }
            } catch (e: StaleObjectException) {
                continue
            }
            SystemClock.sleep(SETTLE_POLL_MS)
        }
    }

    /** Taps Continue until [selector] shows, e.g. to stop at an onboarding step. */
    fun continueUntil(selector: BySelector) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (!device.hasObject(selector)) {
            if (SystemClock.uptimeMillis() > deadline) throw AssertionError("Timed out after ${TIMEOUT_MS}ms waiting for $selector")
            dismissOtherAppNotResponding()
            try {
                val next = device.findObject(text("general_continue_action"))
                if (next != null && isButtonEnabled(next)) click(next)
            } catch (e: StaleObjectException) {
                continue
            }
            SystemClock.sleep(SETTLE_POLL_MS)
        }
    }

    /** Grants what the open onboarding step asks for through its cards, until no card asks anymore. */
    fun grantOnboardingPermissions() {
        val grant = text("general_grant_permission_action")
        repeat(MAX_PERMISSION_REQUESTS) {
            dismissOtherAppNotResponding()
            val card = device.wait(Until.findObject(grant), PERMISSION_SETTLE_MS) ?: return
            try {
                click(card)
            } catch (e: StaleObjectException) {
                return@repeat
            }
            allowPermissionDialog()
        }
        if (device.hasObject(grant)) {
            throw AssertionError("Permission cards still shown after $MAX_PERMISSION_REQUESTS requests")
        }
    }

    /** A button's label node reports itself enabled; the clickable node around it knows whether it is. */
    private fun isButtonEnabled(label: UiObject2): Boolean {
        var node: UiObject2? = label
        while (node != null && !node.isClickable) node = node.parent
        return (node ?: label).isEnabled
    }

    /** The device step opens its picker on arrival; back closes it without leaving the step. */
    private fun closePairedDevicePicker() {
        val notListed = stringOrNull("profiles_paired_device_not_listed_title") ?: return
        if (!device.hasObject(By.text(notListed))) return
        device.pressBack()
        device.wait(Until.gone(By.text(notListed)), PERMISSION_SETTLE_MS)
    }

    /** Revokes the runtime permissions setup granted, so the dashboard asks for them. Stops the app. */
    fun revokeDashboardPermissions() = dashboardPermissions.forEach { permission ->
        val output = device.executeShellCommand("pm revoke $PKG $permission").trim()
        if (output.isNotEmpty()) throw AssertionError("pm revoke $permission failed: $output")
    }

    fun awaitOverview(): UiObject2 = await(desc("settings_devices_label"))

    /**
     * Grants every permission the dashboard asks for through its own cards and the system dialog,
     * until they are granted and the dashboard shows that monitoring is off with no card left.
     */
    fun grantDashboardPermissions() {
        val grant = text("general_grant_permission_action")
        val settled = text("overview_monitoring_off_label")
        val deadline = SystemClock.uptimeMillis() + PERMISSIONS_TIMEOUT_MS
        var requests = 0
        var settledSince = 0L
        while (true) {
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError(
                    "Timed out after ${PERMISSIONS_TIMEOUT_MS}ms granting the dashboard's permissions, " +
                        "missing: ${missingDashboardPermissions()}"
                )
            }
            dismissOtherAppNotResponding()
            val card = device.findObject(grant)
            when {
                card != null -> {
                    settledSince = 0L
                    if (requests == MAX_PERMISSION_REQUESTS) {
                        throw AssertionError("Permission cards still shown after $MAX_PERMISSION_REQUESTS requests")
                    }
                    // Cards recompose after each answer, so the button can vanish under the tap.
                    try {
                        click(card)
                    } catch (e: StaleObjectException) {
                        continue
                    }
                    requests++
                    // A permission whose group was just granted closes its dialog by itself.
                    allowPermissionDialog()
                }
                // A busy emulator can hand out a partial window with the cards missing, so a missing
                // card only counts once the permissions are granted and the dashboard has settled.
                missingDashboardPermissions().isEmpty() && device.hasObject(settled) -> {
                    val seenAt = SystemClock.uptimeMillis()
                    if (settledSince == 0L) {
                        settledSince = seenAt
                    } else if (seenAt - settledSince >= PERMISSIONS_SETTLED_MS) {
                        return
                    }
                }

                else -> settledSince = 0L
            }
            SystemClock.sleep(SETTLE_POLL_MS)
        }
    }

    // A tap while the dialog is still animating in gets dropped, so tap again until it closes.
    private fun allowPermissionDialog() {
        repeat(MAX_ALLOW_TAPS) {
            val allow = device.wait(Until.findObject(PERMISSION_ALLOW), PERMISSION_SETTLE_MS) ?: return
            // The dialog can close or redraw between finding the button and tapping it.
            try {
                click(allow)
            } catch (e: StaleObjectException) {
                return@repeat
            }
            if (device.wait(Until.gone(PERMISSION_ALLOW), PERMISSION_SETTLE_MS)) return
        }
        throw AssertionError("The permission dialog stayed open after $MAX_ALLOW_TAPS taps on Allow")
    }

    fun openSettings() = click(desc("settings_general_label"))

    fun text(name: String): BySelector = By.text(string(name))

    /** Matches a format string resource with any argument, e.g. "Supporter since %s". */
    fun formattedText(name: String): BySelector = By.text(
        Pattern.compile(string(name).split(FORMAT_ARG).joinToString(".*") { Pattern.quote(it) }, Pattern.DOTALL)
    )

    fun desc(name: String): BySelector = By.desc(string(name))

    fun await(selector: BySelector, timeoutMs: Long = TIMEOUT_MS): UiObject2 {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            dismissOtherAppNotResponding()
            device.wait(Until.findObject(selector), AWAIT_POLL_MS)?.let { return it }
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError("Timed out after ${timeoutMs}ms waiting for $selector")
            }
        }
    }

    /**
     * Slow CI emulators can show another app's "isn't responding" dialog over the app. Waits it out,
     * unless the app that stopped responding is CAPod itself.
     */
    private fun dismissOtherAppNotResponding() {
        val wait = device.findObject(ANR_WAIT) ?: return
        val title = device.findObject(By.res("android:id/alertTitle"))?.text.orEmpty()
        if (title.contains(appLabel)) throw AssertionError("The app stopped responding: $title")
        wait.click()
    }

    fun awaitGone(selector: BySelector) {
        if (!device.wait(Until.gone(selector), TIMEOUT_MS)) {
            throw AssertionError("Timed out after ${TIMEOUT_MS}ms waiting for $selector to disappear")
        }
    }

    fun assertAbsent(selector: BySelector) {
        if (device.hasObject(selector)) throw AssertionError("Unexpectedly found $selector")
    }

    /** Scrolls down until [selector] is on screen, waiting for content that is still loading. */
    fun scrollTo(selector: BySelector, timeoutMs: Long = TIMEOUT_MS): UiObject2 {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            dismissOtherAppNotResponding()
            // Waiting first keeps a screen that is still sliding in from being swiped past its target.
            device.wait(Until.findObject(selector), SCROLL_POLL_MS)?.let { return it }
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError("Timed out after ${timeoutMs}ms scrolling to $selector")
            }
            // API 30 marks no Compose list as scrollable, so swipe the screen instead of the list.
            val x = device.displayWidth / 2
            device.swipe(x, device.displayHeight * 2 / 3, x, device.displayHeight / 3, SWIPE_STEPS)
        }
    }

    fun click(selector: BySelector) = click(await(selector))

    // Screens slide in, and a click at a moving node lands where it was a frame earlier.
    fun click(node: UiObject2) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        var bounds = node.visibleBounds
        while (true) {
            if (SystemClock.uptimeMillis() > deadline) throw AssertionError("$node never stopped moving")
            SystemClock.sleep(SETTLE_POLL_MS)
            val current = node.visibleBounds
            if (current == bounds && !current.isEmpty) break
            bounds = current
        }
        node.click()
    }

    fun string(name: String): String {
        val id = resources.getIdentifier(name, "string", PKG)
        if (id == 0) throw AssertionError("$PKG has no string resource '$name'")
        return resources.getString(id)
    }

    /** For a string that only some of the builds under test have. */
    fun stringOrNull(name: String): String? {
        val id = resources.getIdentifier(name, "string", PKG)
        return if (id == 0) null else resources.getString(id)
    }

    companion object {
        const val PKG = "eu.darken.capod"
        private const val TIMEOUT_MS = 30_000L
        private const val SETTLE_POLL_MS = 150L
        private const val SCROLL_POLL_MS = 1_000L
        private const val AWAIT_POLL_MS = 1_000L
        private val ANR_WAIT = By.res("android:id/aerr_wait")
        private const val SWIPE_STEPS = 20
        private const val PERMISSION_SETTLE_MS = 5_000L
        private const val PERMISSIONS_SETTLED_MS = 3_000L
        private const val PERMISSIONS_TIMEOUT_MS = 90_000L
        private const val MAX_PERMISSION_REQUESTS = 5
        private const val MAX_ALLOW_TAPS = 3
        private val FORMAT_ARG = Regex("%(\\d+\\$)?[sd]")

        private val PERMISSION_DENY = By.res(
            Pattern.compile("com.android.permissioncontroller:id/permission_deny(_and_dont_ask_again)?_button")
        )

        // Location asks "While using the app" (API 30), everything else plainly "Allow".
        private val PERMISSION_ALLOW = By.res(
            Pattern.compile("com.android.permissioncontroller:id/permission_allow(_foreground_only)?_button")
        )
    }
}
