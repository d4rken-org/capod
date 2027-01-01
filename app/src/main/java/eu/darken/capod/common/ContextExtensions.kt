package eu.darken.capod.common

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag

private val TAG = logTag("ContextExtensions")

@SuppressLint("NewApi")
fun Context.startServiceCompat(intent: Intent): ComponentName? {
    return if (hasApiLevel(26)) startForegroundService(intent) else startService(intent)
}

/** Starts [intent], or returns false when no activity handles it or the caller may not start it. */
fun Context.tryStartActivity(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    log(TAG, WARN) { "No activity for $intent: $e" }
    false
} catch (e: SecurityException) {
    log(TAG, WARN) { "Not allowed to start $intent: $e" }
    false
}
