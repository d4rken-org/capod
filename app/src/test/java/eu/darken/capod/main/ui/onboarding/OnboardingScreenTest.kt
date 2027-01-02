package eu.darken.capod.main.ui.onboarding

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import eu.darken.capod.R
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.permissions.Permission
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsViewModel.ConnectionStatus
import eu.darken.capod.main.ui.overview.toPermissionCards
import eu.darken.capod.profiles.ui.creation.DeviceProfileCreationViewModel.BondedDeviceItem
import eu.darken.capod.profiles.ui.creation.DeviceProfileCreationViewModel.DeviceLinkStatus
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config
import testhelpers.compose.BaseComposeRobolectricTest
import java.time.Instant

class OnboardingScreenTest : BaseComposeRobolectricTest() {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun string(id: Int) = context.getString(id)

    private var finished = 0
    private var saved = 0
    private var permissionRequests = 0
    private var appSettings = 0
    private var bluetoothSettings = 0
    private var privacyPolicy = 0
    private lateinit var backDispatcher: OnBackPressedDispatcher

    private val pods = BluetoothDevice2(address = "AA:BB:CC:DD:EE:FF", name = "Pod Pro", seenFirstAt = Instant.EPOCH)
    private val bonded = listOf(BondedDeviceItem(device = pods, claimedByProfile = null, isApple = true))

    private val nearbyMissing = setOf(Permission.BLUETOOTH_SCAN, Permission.BLUETOOTH_CONNECT, Permission.POST_NOTIFICATIONS)

    private fun show(state: OnboardingViewModel.State = OnboardingViewModel.State(), page: Int = 0) {
        composeRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            PreviewWrapper {
                OnboardingScreen(
                    state = state,
                    onBluetoothSettings = { bluetoothSettings++ },
                    onPrivacyPolicy = { privacyPolicy++ },
                    onSaveDevice = { saved++ },
                    onRequestPermission = { permissionRequests++ },
                    onOpenAppSettings = { appSettings++ },
                    onFinish = { finished++ },
                    initialPage = page,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun tap(id: Int) {
        composeRule.onNodeWithText(string(id)).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
    }

    private fun assertShown(id: Int) = composeRule.onNodeWithText(string(id)).assertIsDisplayed()

    /** For cards further down, which can sit below the test screen's fold. */
    private fun assertPresent(id: Int) = composeRule.onNodeWithText(string(id)).assertExists()

    private fun assertNoPicker() {
        composeRule.onAllNodesWithText(string(R.string.profiles_paired_device_placeholder)).assertCountEquals(0)
        composeRule.onAllNodesWithText(string(R.string.profiles_paired_device_not_listed_hint)).assertCountEquals(0)
    }

    /** The device step for a state the test changes while it is shown. */
    private fun showMutable(state: () -> OnboardingViewModel.State) {
        composeRule.setContent {
            PreviewWrapper {
                OnboardingScreen(
                    state = state(),
                    onBluetoothSettings = {},
                    onPrivacyPolicy = {},
                    onFinish = { finished++ },
                    initialPage = 3,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertNoSkip() =
        composeRule.onAllNodesWithText(string(R.string.onboarding_skip_action)).assertCountEquals(0)

    @Test
    fun `continue steps through all four steps and the device step waits for a device`() {
        show()
        assertShown(R.string.onboarding_welcome_title)

        tap(R.string.general_continue_action)
        assertShown(R.string.onboarding_privacy_title)

        tap(R.string.general_continue_action)
        assertShown(R.string.onboarding_access_title)
        assertPresent(R.string.onboarding_access_done_title)

        tap(R.string.general_continue_action)
        // The picker opens on arrival and lifts its field, so the title is scrolled away.
        assertPresent(R.string.onboarding_device_title)
        assertPresent(R.string.profiles_paired_device_not_listed_title)
        composeRule.onNodeWithText(string(R.string.general_save_action)).assertIsNotEnabled()
        assertEquals(0, finished)
    }

    @Test
    fun `skip moves to the next step, and on the device step it finishes`() {
        show()

        tap(R.string.onboarding_skip_action)
        assertShown(R.string.onboarding_privacy_title)
        assertEquals(0, finished)

        tap(R.string.onboarding_skip_action)
        assertShown(R.string.onboarding_access_title)

        // Nothing is missing here, so Continue leads on; Skip only appears after a permanent refusal.
        assertNoSkip()
        tap(R.string.general_continue_action)

        tap(R.string.onboarding_skip_action)
        assertEquals(1, finished)
        assertEquals(0, saved)
    }

    @Test
    fun `the access step holds Continue until Nearby devices is granted and offers no Skip`() {
        show(OnboardingViewModel.State(permissionCards = nearbyMissing.toPermissionCards(emptySet())), page = 2)

        assertPresent(R.string.permission_nearby_devices_label)
        assertPresent(R.string.permission_post_notifications_label)
        composeRule.onNodeWithText(string(R.string.general_continue_action)).assertIsNotEnabled()
        assertNoSkip()
    }

    @Test
    fun `only notifications missing lets the access step continue`() {
        show(
            OnboardingViewModel.State(permissionCards = setOf(Permission.POST_NOTIFICATIONS).toPermissionCards(emptySet())),
            page = 2,
        )

        composeRule.onNodeWithText(string(R.string.general_continue_action)).assertIsEnabled()
    }

    @Test
    fun `once Android stops asking for Nearby devices, Skip leads to the device step`() {
        val cards = nearbyMissing.toPermissionCards(permanentlyDenied = setOf(Permission.BLUETOOTH_SCAN))
        show(OnboardingViewModel.State(permissionCards = cards), page = 2)
        assertPresent(R.string.permission_permanently_denied_description)

        tap(R.string.onboarding_skip_action)

        assertShown(R.string.onboarding_device_title)
        assertEquals(0, finished)
    }

    @Test
    fun `Save on the device step saves the selected device`() {
        show(OnboardingViewModel.State(bondedDeviceItems = bonded, selectedDevice = pods), page = 3)

        tap(R.string.general_save_action)

        assertEquals(1, saved)
        assertEquals(0, finished)
    }

    @Test
    fun `after saving, the device step shows the connection, drops Skip and Done finishes`() {
        show(
            OnboardingViewModel.State(
                bondedDeviceItems = bonded,
                selectedDevice = pods,
                savedAddress = pods.address,
                connectionStatus = ConnectionStatus.NOT_NEARBY,
            ),
            page = 3,
        )
        assertPresent(R.string.onboarding_device_connection_waiting_description)
        assertPresent(R.string.device_settings_status_not_nearby)
        assertNoSkip()

        tap(R.string.general_done_action)

        assertEquals(1, finished)
        assertEquals(0, saved)
    }

    @Test
    fun `while the link request after saving runs, setup can't be finished or skipped`() {
        show(
            OnboardingViewModel.State(
                bondedDeviceItems = bonded,
                selectedDevice = pods,
                savedAddress = pods.address,
                isSaving = true,
                connectionStatus = ConnectionStatus.NOT_NEARBY,
            ),
            page = 3,
        )

        composeRule.onNodeWithText(string(R.string.general_done_action)).assertIsNotEnabled()
        assertNoSkip()
    }

    @Test
    fun `without Nearby devices the device step names that instead of showing an empty picker`() {
        val cards = nearbyMissing.toPermissionCards(permanentlyDenied = setOf(Permission.BLUETOOTH_SCAN))
        show(OnboardingViewModel.State(permissionCards = cards), page = 3)

        assertPresent(R.string.permission_nearby_devices_label)
        assertPresent(R.string.permission_permanently_denied_description)
        assertNoPicker()
        // Notifications don't keep the picker from working, so their card stays on the access step.
        composeRule.onAllNodesWithText(string(R.string.permission_post_notifications_label)).assertCountEquals(0)
        composeRule.onNodeWithText(string(R.string.general_save_action)).assertIsNotEnabled()
        assertPresent(R.string.onboarding_skip_action)

        tap(R.string.permission_try_again_action)
        assertEquals(1, permissionRequests)
        tap(R.string.general_open_app_settings_action)
        assertEquals(1, appSettings)
    }

    @Test
    fun `before Android stops asking, the device step's card offers Grant`() {
        show(OnboardingViewModel.State(permissionCards = nearbyMissing.toPermissionCards(emptySet())), page = 3)

        assertNoPicker()
        tap(R.string.general_grant_permission_action)
        assertEquals(1, permissionRequests)
    }

    @Test
    fun `a missing CONNECT shows the card, a missing SCAN alone keeps the picker`() {
        var state by mutableStateOf(
            OnboardingViewModel.State(
                permissionCards = setOf(Permission.BLUETOOTH_CONNECT).toPermissionCards(emptySet()),
                bondedDeviceItems = bonded,
            ),
        )
        showMutable { state }
        assertPresent(R.string.permission_nearby_devices_label)
        assertNoPicker()

        state = state.copy(permissionCards = setOf(Permission.BLUETOOTH_SCAN).toPermissionCards(emptySet()))
        composeRule.waitForIdle()

        assertPresent(R.string.profiles_paired_device_placeholder)
        composeRule.onAllNodesWithText(string(R.string.permission_nearby_devices_label)).assertCountEquals(0)
    }

    @Test
    fun `before Android 12 a denied location leaves the picker, which doesn't need it`() {
        show(
            OnboardingViewModel.State(
                permissionCards = setOf(Permission.ACCESS_FINE_LOCATION)
                    .toPermissionCards(permanentlyDenied = setOf(Permission.ACCESS_FINE_LOCATION)),
                bondedDeviceItems = bonded,
            ),
            page = 3,
        )

        assertPresent(R.string.profiles_paired_device_placeholder)
        composeRule.onAllNodesWithText(string(R.string.permission_access_fine_location_label)).assertCountEquals(0)
    }

    @Test
    fun `an earlier pick can't be saved while the card hides the picker`() {
        show(
            OnboardingViewModel.State(
                permissionCards = nearbyMissing.toPermissionCards(emptySet()),
                bondedDeviceItems = bonded,
                selectedDevice = pods,
            ),
            page = 3,
        )

        composeRule.onNodeWithText(string(R.string.general_save_action)).assertIsNotEnabled()
    }

    @Test
    fun `with Bluetooth off, the missing permission is asked for first`() {
        show(
            OnboardingViewModel.State(
                permissionCards = nearbyMissing.toPermissionCards(emptySet()),
                isBluetoothEnabled = false,
            ),
            page = 3,
        )

        assertPresent(R.string.permission_nearby_devices_label)
        composeRule.onAllNodesWithText(string(R.string.overview_bluetooth_disabled_label)).assertCountEquals(0)
    }

    @Test
    fun `granting Nearby devices on the device step brings the picker in`() {
        var state by mutableStateOf(OnboardingViewModel.State(permissionCards = nearbyMissing.toPermissionCards(emptySet())))
        showMutable { state }
        assertNoPicker()

        state = state.copy(
            permissionCards = setOf(Permission.POST_NOTIFICATIONS).toPermissionCards(emptySet()),
            bondedDeviceItems = bonded,
        )
        composeRule.waitForIdle()

        assertPresent(R.string.profiles_paired_device_placeholder)
        composeRule.onAllNodesWithText(string(R.string.permission_nearby_devices_label)).assertCountEquals(0)
    }

    @Test
    fun `once saved, the picker is locked`() {
        show(OnboardingViewModel.State(bondedDeviceItems = bonded, selectedDevice = pods, savedAddress = pods.address), page = 3)

        composeRule.onNodeWithText("Pod Pro").assertIsNotEnabled()
    }

    @Test
    fun `a saved device missing from the paired list still counts as saved`() {
        show(OnboardingViewModel.State(savedAddress = pods.address), page = 3)

        composeRule.onNodeWithText(string(R.string.profiles_paired_device_placeholder)).assertIsNotEnabled()
        assertNoSkip()
        tap(R.string.general_done_action)
        assertEquals(1, finished)
    }

    @Test
    fun `without the direct connection, the result names what is missing`() {
        show(
            OnboardingViewModel.State(
                bondedDeviceItems = bonded,
                selectedDevice = pods,
                savedAddress = pods.address,
                connectionStatus = ConnectionStatus.CONNECTED,
                capability = OnboardingViewModel.Capability.WITHOUT_AAP,
            ),
            page = 3,
        )

        assertPresent(R.string.onboarding_device_capability_title)
        assertPresent(R.string.onboarding_device_capability_phones_action)
        composeRule.onAllNodesWithContentDescription(string(R.string.onboarding_device_capability_unavailable_cd))
            .assertCountEquals(1)
        assertPresent(R.string.device_settings_status_connected)
    }

    private fun bounds(id: Int) = composeRule.onNodeWithText(string(id)).getUnclippedBoundsInRoot()

    /** The description sits below the title and starts left of it, where the icon is, so it spans the card. */
    private fun assertTitleRowLayout(titleId: Int, descriptionId: Int) {
        val title = bounds(titleId)
        val description = bounds(descriptionId)
        description.left shouldBeLessThan title.left
        description.top shouldBeGreaterThanOrEqualTo title.bottom
    }

    @Test
    fun `the pairing card puts the icon next to the title and the description at full width below`() {
        show()
        assertTitleRowLayout(R.string.onboarding_pairing_title, R.string.onboarding_pairing_description)
    }

    @Test
    fun `the Pro card uses the same layout`() {
        show(page = 1)
        assertTitleRowLayout(R.string.onboarding_pro_title, R.string.onboarding_body4)
    }

    @Test
    fun `the access-done card uses the same layout`() {
        show(page = 2)
        assertTitleRowLayout(R.string.onboarding_access_done_title, R.string.onboarding_access_done_description)
    }

    @Test
    fun `on arrival the picker lifts its field to the top and opens, and closing lowers it again`() {
        show(OnboardingViewModel.State(bondedDeviceItems = bonded), page = 3)
        composeRule.onNodeWithText("Pod Pro").assertExists()
        composeRule.onNodeWithText(string(R.string.onboarding_device_title)).assertIsNotDisplayed()

        composeRule.onNodeWithText(string(R.string.profiles_paired_device_none)).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.onboarding_device_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText("Pod Pro").assertCountEquals(0)
    }

    private fun bondedDevice(address: String, name: String, apple: Boolean, showAddress: Boolean = false) =
        BondedDeviceItem(
            device = BluetoothDevice2(address = address, name = name, seenFirstAt = Instant.EPOCH),
            claimedByProfile = null,
            isApple = apple,
            showAddress = showAddress,
        )

    // The demo phone's list: two AirPods and Beats, three other devices.
    private val sixBonded = listOf(
        bondedDevice("F4:AF:E7:10:00:01", "AirPods Pro", apple = true, showAddress = true),
        bondedDevice("F4:AF:E7:10:00:02", "AirPods Pro", apple = true, showAddress = true),
        bondedDevice("F4:AF:E7:10:00:03", "Beats Studio Buds", apple = true),
        bondedDevice("00:11:22:33:44:01", "Galaxy Watch6 (A1B2)", apple = false),
        bondedDevice("00:11:22:33:44:02", "JBL Flip 6", apple = false),
        bondedDevice("00:11:22:33:44:03", "VW BT 4521", apple = false),
    )

    @Test
    @Config(qualifiers = "w411dp-h914dp")
    fun `with six paired devices on a phone, the menu shows every entry down to Not listed`() {
        show(OnboardingViewModel.State(bondedDeviceItems = sixBonded), page = 3)

        composeRule.onNodeWithText("Beats Studio Buds").assertIsDisplayed()
        val notListed = composeRule.onNodeWithText(string(R.string.profiles_paired_device_not_listed_title))
        notListed.assertIsDisplayed()
        // Fully on screen, not cut off at the menu's edge.
        notListed.getBoundsInRoot().height shouldBe notListed.getUnclippedBoundsInRoot().height
        composeRule.onNodeWithText(string(R.string.onboarding_device_title)).assertIsNotDisplayed()
        // The field itself, not its card, sits near the top: progress row, fade and margin above it.
        bounds(R.string.profiles_paired_device_placeholder).top shouldBeLessThan 160.dp
    }

    private val savedDevice = OnboardingViewModel.State(
        bondedDeviceItems = bonded,
        selectedDevice = pods,
        savedAddress = pods.address,
        deviceLink = DeviceLinkStatus.LINKED,
    )

    @Test
    fun `the connection result scrolls into view when it appears`() {
        var state by mutableStateOf(savedDevice)
        showMutable { state }
        composeRule.onNodeWithText(string(R.string.onboarding_device_title)).assertIsDisplayed()

        state = savedDevice.copy(
            connectionStatus = ConnectionStatus.CONNECTED,
            capability = OnboardingViewModel.Capability.WITHOUT_AAP,
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.onboarding_device_capability_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.onboarding_device_title)).assertIsNotDisplayed()
    }

    @Test
    fun `after the user scrolled back up, a link change doesn't pull the page down again`() {
        var state by mutableStateOf(savedDevice)
        showMutable { state }
        state = savedDevice.copy(connectionStatus = ConnectionStatus.CONNECTED, capability = OnboardingViewModel.Capability.WITHOUT_AAP)
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.onboarding_device_capability_title)).performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        // The picker card sits above everything that changes, so its position shows whether the page moved.
        val scrolledTo = bounds(R.string.profiles_your_airpods_title).top

        state = state.copy(deviceLink = DeviceLinkStatus.NOT_LINKED)
        composeRule.waitForIdle()

        bounds(R.string.profiles_your_airpods_title).top shouldBe scrolledTo
    }

    @Test
    fun `the connection card stays in view when the link card above it appears`() {
        var state by mutableStateOf(savedDevice.copy(deviceLink = null, connectionStatus = ConnectionStatus.NOT_NEARBY))
        showMutable { state }

        state = state.copy(deviceLink = DeviceLinkStatus.NOT_LINKED)
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.onboarding_device_connection_waiting_description)).assertIsDisplayed()
    }

    @Test
    fun `back on the privacy page returns to welcome`() {
        show()
        tap(R.string.general_continue_action)

        composeRule.runOnUiThread { backDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        assertShown(R.string.onboarding_welcome_title)
        assertShown(R.string.onboarding_skip_action)
        assertEquals(0, finished)
    }

    @Test
    fun `the pairing card opens Bluetooth settings`() {
        show()

        tap(R.string.general_open_bluetooth_settings_action)

        assertEquals(1, bluetoothSettings)
    }

    @Test
    fun `the privacy page opens the privacy policy`() {
        show(page = 1)

        tap(R.string.onboarding_privacy_read_action)

        assertEquals(1, privacyPolicy)
    }
}
