package eu.darken.capod.monitor.core.companion

import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import dagger.hilt.android.AndroidEntryPoint
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import javax.inject.Inject

/** Bound by the system while a linked device is present, see [CompanionLinkManager]. */
@AndroidEntryPoint
class CapodCompanionService : CompanionDeviceService() {

    @Inject lateinit var monitorStarter: CompanionMonitorStarter

    override fun onCreate() {
        super.onCreate()
        log(TAG) { "onCreate()" }
        monitorStarter.onCompanionBound()
    }

    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        log(TAG) { "onDevicePresenceEvent(association=${event.associationId}, event=${event.event})" }
    }

    companion object {
        private val TAG = logTag("Monitor", "Companion", "Service")
    }
}
