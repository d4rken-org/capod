package eu.darken.capod.monitor.core.companion

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.R
import eu.darken.capod.common.BuildConfigWrap
import eu.darken.capod.common.notifications.PendingIntentCompat
import eu.darken.capod.main.ui.MainActivity
import eu.darken.capod.profiles.core.ProfileId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CompanionLinkNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notificationManager: NotificationManager,
) {

    /** Creates the channel on first use, so it only exists where a reminder was ever due. */
    val isEnabled: Boolean
        get() {
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_device_link_label),
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            )
            return notificationManager.areNotificationsEnabled() &&
                    notificationManager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
        }

    fun show(profileId: ProfileId, deviceLabel: String) {
        val openPi = PendingIntent.getActivity(
            context,
            PENDING_INTENT_REQUEST_CODE,
            Intent(context, MainActivity::class.java),
            PendingIntentCompat.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.device_link_notification_text, deviceLabel)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.device_earbuds_generic_both)
            .setContentTitle(context.getString(R.string.device_link_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        notificationManager.notify("$TAG_PREFIX$profileId", NOTIFICATION_ID, notification)
    }

    fun cancel(profileId: ProfileId) {
        notificationManager.cancel("$TAG_PREFIX$profileId", NOTIFICATION_ID)
    }

    companion object {
        internal val CHANNEL_ID = "${BuildConfigWrap.APPLICATION_ID}.notification.channel.device.link"
        private const val NOTIFICATION_ID = 7
        private const val TAG_PREFIX = "devicelink:"
        private const val PENDING_INTENT_REQUEST_CODE = 4
    }
}
