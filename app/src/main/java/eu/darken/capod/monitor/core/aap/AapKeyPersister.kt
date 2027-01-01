package eu.darken.capod.monitor.core.aap

import eu.darken.capod.common.debug.logging.Logging.Priority.VERBOSE
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.setupCommonEventHandlers
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists IRK/ENC keys from AAP key exchange to [AppleDeviceProfile],
 * enabling BLE encrypted battery decryption with 1% granularity.
 */
@Singleton
class AapKeyPersister @Inject constructor(
    private val aapManager: AapConnectionManager,
    private val profilesRepo: DeviceProfilesRepo,
) {
    fun monitor(): Flow<Unit> = aapManager.keysReceived
        .onEach { (address, keys) ->
            val profile = profilesRepo.profiles.first()
                .filterIsInstance<AppleDeviceProfile>()
                .firstOrNull { it.address == address }

            if (profile == null) {
                log(TAG) { "No profile found for $address, skipping key persistence" }
                return@onEach
            }

            // The profile's key fields are ByteArrays, so the generated equals() compares them by
            // reference — content comparison is what decides whether anything actually changed.
            val irkChanged = keys.irk != null && !keys.irk.contentEquals(profile.identityKey)
            val encChanged = keys.encKey != null && !keys.encKey.contentEquals(profile.encryptionKey)

            if (!irkChanged && !encChanged) {
                log(TAG, VERBOSE) { "Keys for $address are unchanged, skipping key persistence" }
                return@onEach
            }

            // Writes only the keys onto the stored profile; counterpart: AapAutoConnect's model correction.
            var written = false
            var irkWritten = false
            var encWritten = false
            profilesRepo.updateAppleProfile(profile.id) { current ->
                if (current.address != address) return@updateAppleProfile current
                // A key unchanged at the read stays untouched, even if the stored one changed since.
                val irkNew = irkChanged && !keys.irk.contentEquals(current.identityKey)
                val encNew = encChanged && !keys.encKey.contentEquals(current.encryptionKey)
                if (!irkNew && !encNew) return@updateAppleProfile current
                written = true
                irkWritten = irkNew
                encWritten = encNew
                current.copy(
                    identityKey = if (irkNew) keys.irk else current.identityKey,
                    encryptionKey = if (encNew) keys.encKey else current.encryptionKey,
                )
            }
            if (written) {
                log(TAG) { "Persisted keys for $address (IRK changed=$irkWritten, ENC changed=$encWritten)" }
            } else {
                log(TAG) { "Keys for $address not persisted, the stored profile changed meanwhile" }
            }
        }
        .map { }
        .setupCommonEventHandlers(TAG) { "keyPersister" }

    companion object {
        private val TAG = logTag("Monitor", "AapKeyPersister")
    }
}
