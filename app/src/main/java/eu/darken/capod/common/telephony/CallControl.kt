package eu.darken.capod.common.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import javax.inject.Inject
import javax.inject.Singleton

/** Answers or declines the ringing call through [TelecomManager], needs `ANSWER_PHONE_CALLS`. */
@Singleton
class CallControl @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    val hasPermission: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
                PackageManager.PERMISSION_GRANTED

    private val telecom: TelecomManager
        get() = context.getSystemService(TelecomManager::class.java)

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun acceptRingingCall(): Boolean = try {
        telecom.acceptRingingCall()
        true
    } catch (e: SecurityException) {
        log(TAG, WARN) { "acceptRingingCall failed: ${e.asLog()}" }
        false
    }

    /**
     * Rejects the call only when it is the single call and ringing; with another call present
     * [TelecomManager.endCall] ends the active one instead, so callers must rule that out first.
     */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun endRingingCall(): Boolean = try {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && telecom.endCall()
    } catch (e: SecurityException) {
        log(TAG, WARN) { "endCall failed: ${e.asLog()}" }
        false
    }

    companion object {
        private val TAG = logTag("Telephony", "CallControl")
    }
}
