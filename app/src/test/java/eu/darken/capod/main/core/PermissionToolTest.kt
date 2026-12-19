package eu.darken.capod.main.core

import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.reaction.core.stem.StemAction
import eu.darken.capod.reaction.core.stem.StemActionsConfig
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class PermissionToolTest : BaseTest() {

    private fun profile(
        popUpOnCaseOpen: Boolean = false,
        stemActions: StemActionsConfig = StemActionsConfig(),
    ) = AppleDeviceProfile(
        label = "Test",
        showPopUpOnCaseOpen = popUpOnCaseOpen,
        stemActions = stemActions,
    )

    @Test
    fun `IGNORE_BATTERY_OPTIMIZATION is applicable only in ALWAYS mode`() {
        PermissionTool.isApplicable(
            Permission.IGNORE_BATTERY_OPTIMIZATION,
            MonitorMode.ALWAYS,
            overlayNeeded = false,
            headGesturesNeeded = false,
        ) shouldBe true
        PermissionTool.isApplicable(
            Permission.IGNORE_BATTERY_OPTIMIZATION,
            MonitorMode.AUTOMATIC,
            overlayNeeded = false,
            headGesturesNeeded = false,
        ) shouldBe false
        PermissionTool.isApplicable(
            Permission.IGNORE_BATTERY_OPTIMIZATION,
            MonitorMode.MANUAL,
            overlayNeeded = false,
            headGesturesNeeded = false,
        ) shouldBe false
    }

    @Test
    fun `ACCESS_BACKGROUND_LOCATION is applicable only in ALWAYS mode`() {
        PermissionTool.isApplicable(
            Permission.ACCESS_BACKGROUND_LOCATION,
            MonitorMode.ALWAYS,
            overlayNeeded = false,
            headGesturesNeeded = false,
        ) shouldBe true
        PermissionTool.isApplicable(
            Permission.ACCESS_BACKGROUND_LOCATION,
            MonitorMode.AUTOMATIC,
            overlayNeeded = false,
            headGesturesNeeded = false,
        ) shouldBe false
        PermissionTool.isApplicable(
            Permission.ACCESS_BACKGROUND_LOCATION,
            MonitorMode.MANUAL,
            overlayNeeded = false,
            headGesturesNeeded = false,
        ) shouldBe false
    }

    @Test
    fun `SYSTEM_ALERT_WINDOW is applicable only when an overlay is needed`() {
        PermissionTool.isApplicable(
            Permission.SYSTEM_ALERT_WINDOW,
            MonitorMode.AUTOMATIC,
            overlayNeeded = true,
            headGesturesNeeded = false,
        ) shouldBe true
        PermissionTool.isApplicable(
            Permission.SYSTEM_ALERT_WINDOW,
            MonitorMode.ALWAYS,
            overlayNeeded = false,
            headGesturesNeeded = false,
        ) shouldBe false
    }

    @Test
    fun `popup permission gating is independent of monitor mode`() {
        // SYSTEM_ALERT_WINDOW gating depends on overlay need, not on mode.
        for (mode in MonitorMode.entries) {
            PermissionTool.isApplicable(
                Permission.SYSTEM_ALERT_WINDOW,
                mode,
                overlayNeeded = true,
                headGesturesNeeded = false,
            ) shouldBe true
        }
    }

    @Test
    fun `mode-gated permissions don't depend on popup state`() {
        // IGNORE_BATTERY_OPTIMIZATION and ACCESS_BACKGROUND_LOCATION gate on mode only.
        listOf(Permission.IGNORE_BATTERY_OPTIMIZATION, Permission.ACCESS_BACKGROUND_LOCATION).forEach { perm ->
            PermissionTool.isApplicable(perm, MonitorMode.ALWAYS, overlayNeeded = true, headGesturesNeeded = false) shouldBe true
            PermissionTool.isApplicable(perm, MonitorMode.ALWAYS, overlayNeeded = false, headGesturesNeeded = false) shouldBe true
            PermissionTool.isApplicable(perm, MonitorMode.AUTOMATIC, overlayNeeded = true, headGesturesNeeded = false) shouldBe false
            PermissionTool.isApplicable(perm, MonitorMode.AUTOMATIC, overlayNeeded = false, headGesturesNeeded = false) shouldBe false
        }
    }

    @Test
    fun `unconditional permissions are always applicable`() {
        // BLUETOOTH_SCAN, BLUETOOTH_CONNECT, ACCESS_FINE_LOCATION, POST_NOTIFICATIONS, etc.
        // are not mode/popup-gated.
        val unconditional = Permission.entries.filter {
            it != Permission.IGNORE_BATTERY_OPTIMIZATION &&
                it != Permission.ACCESS_BACKGROUND_LOCATION &&
                it != Permission.SYSTEM_ALERT_WINDOW &&
                it != Permission.READ_PHONE_STATE &&
                it != Permission.ANSWER_PHONE_CALLS
        }
        for (perm in unconditional) {
            for (mode in MonitorMode.entries) {
                for (popups in listOf(true, false)) {
                    PermissionTool.isApplicable(perm, mode, popups, headGesturesNeeded = false) shouldBe true
                }
            }
        }
    }

    @Test
    fun `phone permissions are applicable only with head gestures enabled`() {
        listOf(Permission.READ_PHONE_STATE, Permission.ANSWER_PHONE_CALLS).forEach { perm ->
            for (mode in MonitorMode.entries) {
                PermissionTool.isApplicable(perm, mode, overlayNeeded = false, headGesturesNeeded = true) shouldBe true
                PermissionTool.isApplicable(perm, mode, overlayNeeded = true, headGesturesNeeded = false) shouldBe false
            }
        }
    }

    @Test
    fun `head gesture permissions are needed when a profile enables them`() {
        PermissionTool.needsHeadGesturePermissions(listOf(AppleDeviceProfile(label = "Test")), proFeatures = true) shouldBe false
        PermissionTool.needsHeadGesturePermissions(
            listOf(
                AppleDeviceProfile(label = "A"),
                AppleDeviceProfile(label = "B", model = PodModel.AIRPODS_PRO2_USBC, headGestures = true),
            ),
            proFeatures = true,
        ) shouldBe true
    }

    @Test
    fun `head gesture permissions follow the toggle even when the stored model is unknown`() {
        // The auto-created default profile has no model; the live pod still decides the switch.
        PermissionTool.needsHeadGesturePermissions(
            listOf(AppleDeviceProfile(label = "A", model = PodModel.UNKNOWN, headGestures = true)),
            proFeatures = true,
        ) shouldBe true
    }

    @Test
    fun `overlay is needed when a popup is enabled`() {
        PermissionTool.needsOverlay(listOf(profile(popUpOnCaseOpen = true)), proFeatures = true) shouldBe true
        PermissionTool.needsOverlay(listOf(AppleDeviceProfile(label = "Test", showPopUpOnConnection = true)), proFeatures = true) shouldBe true
    }

    @Test
    fun `overlay is needed when a press is mapped to the voice assistant`() {
        PermissionTool.needsOverlay(
            listOf(profile(stemActions = StemActionsConfig(leftDouble = StemAction.VoiceAssistant))),
            proFeatures = true,
        ) shouldBe true
    }

    @Test
    fun `overlay is not needed without popups or voice assistant`() {
        PermissionTool.needsOverlay(
            listOf(profile(stemActions = StemActionsConfig(leftSingle = StemAction.PlayPause))),
            proFeatures = true,
        ) shouldBe false
    }

    @Test
    fun `overlay is needed if any profile maps the voice assistant`() {
        PermissionTool.needsOverlay(
            listOf(
                profile(stemActions = StemActionsConfig(leftSingle = StemAction.PlayPause)),
                profile(stemActions = StemActionsConfig(rightLong = StemAction.VoiceAssistant)),
            ),
            proFeatures = true,
        ) shouldBe true
    }

    @Test
    fun `overlay is not needed without profiles`() {
        PermissionTool.needsOverlay(emptyList(), proFeatures = true) shouldBe false
    }

    @Test
    fun `without Pro, stored popups, head gestures and voice assistant mappings need no permissions`() {
        val profiles = listOf(
            profile(popUpOnCaseOpen = true, stemActions = StemActionsConfig(leftDouble = StemAction.VoiceAssistant)),
            AppleDeviceProfile(label = "B", model = PodModel.AIRPODS_PRO2_USBC, headGestures = true),
        )

        PermissionTool.needsOverlay(profiles, proFeatures = false) shouldBe false
        PermissionTool.needsHeadGesturePermissions(profiles, proFeatures = false) shouldBe false
    }
}
