package eu.darken.capod.monitor.core.companion

import android.annotation.SuppressLint
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.internal.GeneratedComponentManager
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import javax.inject.Inject

/** Bound by the system while a linked device is present, see [CompanionLinkManager]. */
@AndroidEntryPoint
class CapodCompanionService : CompanionDeviceService() {

    @Inject lateinit var monitorStarter: CompanionMonitorStarter

    @SuppressLint("MissingSuperCall")
    override fun onCreate() {
        // Outside our own Application (e.g. restricted backup mode) Hilt's super.onCreate() would throw.
        // CAPod's loggers are installed in App.onCreate(), so only the platform logger works here.
        if (application !is GeneratedComponentManager<*>) {
            Log.w(
                TAG,
                "onCreate(): Hilt unavailable, not running under CAPod's Application " +
                    "(e.g. a backup process), staying inert",
            )
            return
        }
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
