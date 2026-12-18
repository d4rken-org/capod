package eu.darken.capod.monitor.core.companion

import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag

/** Bound by the system while an associated device is present, see [CompanionLinkManager]. */
class CapodCompanionService : CompanionDeviceService() {

    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        log(TAG) { "onDevicePresenceEvent(association=${event.associationId}, event=${event.event})" }
    }

    companion object {
        private val TAG = logTag("Monitor", "Companion", "Service")
    }
}
