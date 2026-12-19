package eu.darken.capod.main.ui.widget

import android.content.Context
import androidx.annotation.Keep
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import eu.darken.capod.common.debug.logging.Logging.Priority.ERROR
import eu.darken.capod.common.debug.logging.Logging.Priority.VERBOSE
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import kotlinx.coroutines.flow.first

@Keep
class AncModeActionCallback : ActionCallback {

    @Keep
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface AncModeCallbackEntryPoint {
        fun aapConnectionManager(): AapConnectionManager
        fun widgetSettings(): WidgetSettings
        fun deviceMonitor(): DeviceMonitor
        fun widgetManager(): WidgetManager
        fun upgradeRepo(): UpgradeRepo
    }

    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val modeName = parameters[ANC_MODE_KEY] ?: run {
            log(TAG, ERROR) { "onAction: missing ANC_MODE_KEY" }
            return
        }
        val widgetId = parameters[WIDGET_ID_KEY] ?: run {
            log(TAG, ERROR) { "onAction: missing WIDGET_ID_KEY" }
            return
        }

        log(TAG, VERBOSE) { "onAction(mode=$modeName, widgetId=$widgetId)" }

        val mode = try {
            enumValueOf<AapSetting.AncMode.Value>(modeName)
        } catch (e: IllegalArgumentException) {
            log(TAG, ERROR) { "onAction: invalid mode name: $modeName" }
            return
        }

        val ep = EntryPointAccessors.fromApplication(context, AncModeCallbackEntryPoint::class.java)

        // A widget drawn while Pro can still be tapped after Pro ended; redraw it instead.
        if (!ep.upgradeRepo().proFeaturesEnabled.first()) {
            log(TAG) { "onAction: not pro, refreshing widgets" }
            ep.widgetManager().refreshWidgets()
            return
        }

        val profileId = ep.widgetSettings().getWidgetConfig(widgetId).profileId
        if (profileId == null) {
            log(TAG, ERROR) { "onAction: no profile for widgetId=$widgetId" }
            return
        }

        val device = ep.deviceMonitor().getDeviceForProfile(profileId)
        if (device == null) {
            log(TAG, ERROR) { "onAction: no device for profileId=$profileId" }
            ep.widgetManager().refreshWidgets()
            return
        }

        val address = device.address
        if (address == null) {
            log(TAG, ERROR) { "onAction: device has no address" }
            ep.widgetManager().refreshWidgets()
            return
        }

        try {
            ep.aapConnectionManager().sendCommand(address, AapCommand.SetAncMode(mode))
            log(TAG, VERBOSE) { "onAction: sent SetAncMode($mode) to $address" }
        } catch (e: Exception) {
            log(TAG, ERROR) { "onAction: sendCommand failed: ${e.asLog()}" }
        }

        ep.widgetManager().refreshWidgets()
    }

    companion object {
        val ANC_MODE_KEY = ActionParameters.Key<String>("anc_mode")
        val WIDGET_ID_KEY = ActionParameters.Key<Int>("widget_id")
        private val TAG = logTag("Widget", "ANC", "Callback")
    }
}
