package eu.darken.capod.main.ui.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.annotation.Keep
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import eu.darken.capod.R
import eu.darken.capod.common.debug.logging.Logging.Priority.ERROR
import eu.darken.capod.common.debug.logging.Logging.Priority.VERBOSE
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.upgrade.UpgradeRepo
import eu.darken.capod.common.upgrade.hasProAccess
import eu.darken.capod.common.upgrade.proFeaturesEnabled
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/** Two-page tile: pods with battery levels, swipe up for noise control. */
class PodsTileGlanceWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    @Keep
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface PodsTileEntryPoint {
        fun deviceMonitor(): DeviceMonitor
        fun upgradeRepo(): UpgradeRepo
        fun widgetSettings(): WidgetSettings
        fun deviceProfilesRepo(): DeviceProfilesRepo
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ep: PodsTileEntryPoint
        val appWidgetId: Int

        try {
            ep = EntryPointAccessors.fromApplication(context, PodsTileEntryPoint::class.java)
            appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
            log(TAG, VERBOSE) { "provideGlance(appWidgetId=$appWidgetId)" }
        } catch (e: Exception) {
            log(TAG, ERROR) { "provideGlance setup failed: ${e.asLog()}" }
            provideContent {
                GlancePodsTileContent(
                    state = PodsTileStateMapper.message(context, WidgetTheme.DEFAULT, R.string.widget_error_loading_label),
                    size = LocalSize.current,
                    context = context,
                    appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID,
                )
            }
            return
        }

        provideContent {
            val inputs = rememberWidgetInputs(
                configFlow = remember { ep.widgetSettings().widgetConfigFlow(appWidgetId) },
                initialConfig = {
                    runCatching { ep.widgetSettings().getWidgetConfig(appWidgetId) }
                        .onFailure { e -> log(TAG, ERROR) { "getWidgetConfig failed: ${e.asLog()}" } }
                        .getOrNull()
                },
                proFlow = remember { ep.upgradeRepo().proFeaturesEnabled },
                initialPro = {
                    runCatching { runBlocking { ep.upgradeRepo().hasProAccess() } }
                        .onFailure { e -> log(TAG, ERROR) { "isPro failed: ${e.asLog()}" } }
                        .getOrDefault(false)
                },
                labelFlow = { pid ->
                    ep.deviceProfilesRepo().profiles
                        .map { profiles -> profiles.firstOrNull { it.id == pid }?.label }
                        .distinctUntilChanged()
                },
                initialLabel = { pid ->
                    runCatching {
                        runBlocking { ep.deviceProfilesRepo().profiles.first().firstOrNull { it.id == pid }?.label }
                    }
                        .onFailure { e -> log(TAG, ERROR) { "profile label lookup failed: ${e.asLog()}" } }
                        .getOrNull()
                },
                deviceFlow = { pid -> ep.deviceMonitor().widgetDeviceFlow(pid) },
                initialDevice = { pid ->
                    runCatching { runBlocking { ep.deviceMonitor().getDeviceForProfile(pid) } }
                        .onFailure { e -> log(TAG, ERROR) { "initial device lookup failed: ${e.asLog()}" } }
                        .getOrNull()
                },
            )
            val config = inputs.config

            val state = if (config != null) {
                log(TAG, VERBOSE) { "render(appWidgetId=$appWidgetId, deviceKey=${inputs.device?.toWidgetKey()})" }
                PodsTileStateMapper.map(
                    context = context,
                    device = inputs.device,
                    theme = config.theme,
                    isPro = inputs.isPro,
                    hasConfiguredProfile = config.profileId != null,
                    profileLabel = inputs.profileLabel,
                    caseAnimation = CASE_TRACKER.update(
                        appWidgetId = appWidgetId,
                        case = inputs.device?.takeIf { it.isLive }?.podsTileCase,
                    ),
                )
            } else {
                PodsTileStateMapper.message(context, WidgetTheme.DEFAULT, R.string.widget_error_loading_label)
            }

            GlancePodsTileContent(
                state = state,
                size = LocalSize.current,
                context = context,
                appWidgetId = appWidgetId,
            )
        }
    }

    companion object {
        val TAG = logTag("Widget", "PodsTile", "Glance")

        // Outlives the short Glance sessions, but not the process.
        private val CASE_TRACKER = PodsTileCaseTracker()
    }
}
