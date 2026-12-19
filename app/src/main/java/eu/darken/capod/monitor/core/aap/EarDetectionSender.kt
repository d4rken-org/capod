package eu.darken.capod.monitor.core.aap

import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.setupCommonEventHandlers
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import eu.darken.capod.profiles.core.inEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the device's ear detection on once per AAP session while auto-play or auto-pause is enabled,
 * unless the device already reported it on, so reactions toggled while disconnected take effect.
 * Turning both reactions off and on again re-arms it. Never turns it off, and never re-sends within
 * a session, so an "off" set elsewhere mid-session stands until the next connection.
 */
@Singleton
class EarDetectionSender @Inject constructor(
    private val aapManager: AapConnectionManager,
    private val profilesRepo: DeviceProfilesRepo,
    private val upgradeRepo: UpgradeRepo,
) {
    private data class Target(val address: BluetoothAddress, val sessionId: Long, val reportedOn: Boolean)

    fun monitor(): Flow<Unit> {
        val attempted = mutableSetOf<Pair<BluetoothAddress, Long>>()
        return combine(
            aapManager.allStates,
            profilesRepo.profiles,
            upgradeRepo.proFeaturesEnabled,
        ) { states, profiles, proFeatures ->
            profiles
                .filterIsInstance<AppleDeviceProfile>()
                .filter { profile -> profile.reactionConfig.inEffect(proFeatures).let { it.autoPlay || it.autoPause } }
                .mapNotNull { profile ->
                    val address = profile.address ?: return@mapNotNull null
                    val state = states[address] ?: return@mapNotNull null
                    if (state.connectionState != AapPodState.ConnectionState.READY) return@mapNotNull null
                    val sessionId = state.sessionId ?: return@mapNotNull null
                    val model = profile.model.takeUnless { it == PodModel.UNKNOWN }
                        ?: state.deviceInfo?.modelNumber?.let { PodModel.fromModelNumber(it) }
                    if (model?.features?.hasEarDetectionToggle != true) return@mapNotNull null
                    Target(
                        address = address,
                        sessionId = sessionId,
                        reportedOn = state.setting<AapSetting.EarDetectionEnabled>()?.enabled == true,
                    )
                }
        }
            .distinctUntilChanged()
            .onEach { targets ->
                attempted.retainAll(targets.map { it.address to it.sessionId }.toSet())
                for (target in targets) {
                    if (!attempted.add(target.address to target.sessionId)) continue
                    if (target.reportedOn) continue
                    try {
                        aapManager.sendCommand(
                            target.address,
                            AapCommand.SetEarDetectionEnabled(true),
                            expectedSessionId = target.sessionId,
                        )
                        log(TAG) { "Requested ear detection on for ${target.address}" }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log(TAG, WARN) { "Ear detection send failed for ${target.address}: $e" }
                    }
                }
            }
            .map { }
            .setupCommonEventHandlers(TAG) { "earDetection" }
    }

    companion object {
        private val TAG = logTag("Monitor", "EarDetectionSender")
    }
}
