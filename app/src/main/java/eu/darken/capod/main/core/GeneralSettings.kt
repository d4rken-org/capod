package eu.darken.capod.main.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.common.BuildConfigWrap
import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.bluetooth.NudgeAvailability
import eu.darken.capod.common.datastore.createValue
import eu.darken.capod.common.serialization.ByteArrayBase64Serializer
import eu.darken.capod.common.serialization.SerializationCapod
import eu.darken.capod.common.theming.ThemeColor
import eu.darken.capod.common.theming.ThemeMode
import eu.darken.capod.common.theming.ThemeStyle
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.protocol.IdentityResolvingKey
import eu.darken.capod.pods.core.apple.ble.protocol.ProximityEncryptionKey
import eu.darken.capod.profiles.core.ProfileId
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeneralSettings @Inject constructor(
    @ApplicationContext private val context: Context,
    @SerializationCapod json: Json,
) {

    private val Context.dataStore by preferencesDataStore(
        name = "settings_general",
        produceMigrations = { ctx -> listOf(SharedPreferencesMigration(ctx, "settings_general")) }
    )

    private val dataStore: DataStore<Preferences> get() = context.dataStore

    val useExtraMonitorNotification = dataStore.createValue("core.monitor.notification.connected", false)

    val keepConnectedNotificationAfterDisconnect =
        dataStore.createValue("core.monitor.notification.connected.keepafterdisconnected", false)

    val showBatteryInStatusBar = dataStore.createValue("core.monitor.notification.statusbar.battery", false)

    val oldMinimumSignalQuality = dataStore.createValue("core.signal.minimum", 0.20f)

    val oldMainDeviceAddress = dataStore.createValue<BluetoothAddress?>(
        key = stringPreferencesKey("core.maindevice.address"),
        reader = { raw -> raw as? String },
        writer = { value -> value },
    )

    val oldMainDeviceModel =
        dataStore.createValue("core.maindevice.model", PodModel.UNKNOWN, json, onErrorFallbackToDefault = true)

    val oldMainDeviceIdentityKey = dataStore.createValue<IdentityResolvingKey?>(
        key = "core.maindevice.identitykey",
        defaultValue = null,
        json = json,
        serializer = ByteArrayBase64Serializer.nullable,
        onErrorFallbackToDefault = true,
    )

    val oldMainDeviceEncryptionKey = dataStore.createValue<ProximityEncryptionKey?>(
        key = "core.maindevice.encryptionkey",
        defaultValue = null,
        json = json,
        serializer = ByteArrayBase64Serializer.nullable,
        onErrorFallbackToDefault = true,
    )

    val isOffloadedFilteringDisabled = dataStore.createValue("core.compat.offloaded.filtering.disabled", false)
    val isOffloadedBatchingDisabled = dataStore.createValue("core.compat.offloaded.batching.disabled", false)
    val useIndirectScanResultCallback = dataStore.createValue("core.compat.indirectcallback.enabled", false)

    /** Runtime-detected verdict for whether the connect request works on this device, via A2DP or HEADSET. */
    val nudgeAvailability = dataStore.createValue(
        "core.bluetooth.nudge.availability.v2", NudgeAvailability.UNKNOWN, json,
        onErrorFallbackToDefault = true,
    )

    val isOnboardingDone = dataStore.createValue("core.onboarding.done", false)

    val reactionsHintDismissed = dataStore.createValue("ui.hint.reactions_per_device.dismissed", false)

    /** Profiles whose dashboard link banner was dismissed, see CompanionLinkManager. */
    val companionLinkDismissedProfiles = dataStore.createValue(
        "ui.overview.companion_link.dismissed", emptySet<ProfileId>(), json,
        onErrorFallbackToDefault = true,
    )

    /** Profiles that got the one-time notification about a needed link, see CompanionLinkReminder. */
    val companionLinkRemindedProfiles = dataStore.createValue(
        "core.companion_link.reminded", emptySet<ProfileId>(), json,
        onErrorFallbackToDefault = true,
    )

    val hideUnmatchedDevices = dataStore.createValue("ui.overview.unmatched.hidden", false)

    val hideEqualizerWhileOff = dataStore.createValue("ui.overview.equalizer.off.hidden", false)

    val themeMode = dataStore.createValue(
        "core.ui.theme.mode", ThemeMode.SYSTEM, json,
        onErrorFallbackToDefault = BuildConfigWrap.BUILD_TYPE != BuildConfigWrap.BuildType.DEV,
    )
    val themeStyle = dataStore.createValue(
        "core.ui.theme.style", ThemeStyle.DEFAULT, json,
        onErrorFallbackToDefault = BuildConfigWrap.BUILD_TYPE != BuildConfigWrap.BuildType.DEV,
    )
    val themeColor = dataStore.createValue(
        "core.ui.theme.color", ThemeColor.BLUE, json,
        onErrorFallbackToDefault = BuildConfigWrap.BUILD_TYPE != BuildConfigWrap.BuildType.DEV,
    )
}
