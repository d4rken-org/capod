package eu.darken.capod.monitor.core.companion

import eu.darken.capod.common.coroutine.AppScope
import eu.darken.capod.common.coroutine.DispatcherProvider
import eu.darken.capod.common.datastore.value
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import eu.darken.capod.main.core.GeneralSettings
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Notifies once per profile when its mute or volume write was ignored and only a link would fix it (CAPOD-30). */
@Singleton
class CompanionLinkReminder @Inject constructor(
    @AppScope private val appScope: CoroutineScope,
    private val dispatcherProvider: DispatcherProvider,
    private val gateway: CompanionDeviceGateway,
    private val profilesRepo: DeviceProfilesRepo,
    private val generalSettings: GeneralSettings,
    private val notifications: CompanionLinkNotifications,
    private val upgradeRepo: UpgradeRepo,
) {

    /** [stillIgnored] runs once a reminder is due and can withdraw the report, e.g. when a late write landed. */
    fun onAudioControlIgnored(address: String, stillIgnored: suspend () -> Boolean = { true }) {
        appScope.launch(dispatcherProvider.IO) {
            try {
                remindIfNeeded(address, stillIgnored)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(TAG, WARN) { "Link reminder failed: ${e.asLog()}" }
            }
        }
    }

    private suspend fun remindIfNeeded(address: String, stillIgnored: suspend () -> Boolean) {
        if (!gateway.isSupported || !gateway.linkGrantsAudioControl) return
        val profiles = profilesRepo.profiles.first()
        val reminded = generalSettings.companionLinkRemindedProfiles.value()
        if (profiles.any { it.id in reminded && it.address.equals(address, ignoreCase = true) }) return
        val proFeatures = upgradeRepo.proFeaturesEnabled.first()
        val profile = linkReminderCandidate(profiles, gateway.associations(), address, proFeatures) ?: return
        if (!stillIgnored()) {
            log(TAG) { "Write for ${profile.id} landed after all, no link reminder" }
            return
        }
        if (!upgradeRepo.proFeaturesEnabled.first()) return
        if (!notifications.isEnabled) {
            log(TAG) { "Notifications disabled, no link reminder for ${profile.id}" }
            return
        }
        var first = false
        generalSettings.companionLinkRemindedProfiles.update { current ->
            first = profile.id !in current
            current + profile.id
        }
        if (!first) return
        log(TAG, INFO) { "Mute or volume write ignored for ${profile.id}, showing link reminder" }
        try {
            notifications.show(profile.id, profile.label)
        } catch (e: Exception) {
            generalSettings.companionLinkRemindedProfiles.update { it - profile.id }
            throw e
        }
    }

    companion object {
        private val TAG = logTag("Monitor", "Companion", "Reminder")
    }
}

/** The unlinked profile at [address] whose mute or "Lower volume" needs the link, if any. */
internal fun linkReminderCandidate(
    profiles: List<DeviceProfile>,
    associations: List<CompanionAssociation>,
    address: String,
    proFeatures: Boolean,
): AppleDeviceProfile? = profiles
    .filterIsInstance<AppleDeviceProfile>()
    .firstOrNull { it.canLink() && it.address.equals(address, ignoreCase = true) }
    ?.takeIf { it.usesAudioControl(proFeatures) }
    ?.takeIf { profile -> associations.none { it.address.equals(profile.address, ignoreCase = true) } }
