package eu.darken.capod.common

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag

open class VoiceAssistantActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var settled = false

    private val focusTimeout = Runnable {
        log(TAG, WARN) { "No window focus within ${FOCUS_TIMEOUT_MS}ms" }
        settle { VoiceAssistantLauncher.sendVoiceCommand(this) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        if (savedInstanceState != null) {
            settle {}
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        handler.postDelayed(focusTimeout, FOCUS_TIMEOUT_MS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        log(TAG) { "Ignoring new request, one is already pending" }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        settle {
            val shown = showAssist(null)
            log(TAG) { "showAssist() returned $shown" }
            if (!shown) VoiceAssistantLauncher.sendVoiceCommand(this)
        }
    }

    override fun onStop() {
        super.onStop()
        if (settled) settle {} else log(TAG, WARN) { "Stopped before window focus" }
    }

    override fun onDestroy() {
        handler.removeCallbacks(focusTimeout)
        super.onDestroy()
    }

    private fun settle(action: () -> Unit) {
        if (!settled) {
            settled = true
            handler.removeCallbacks(focusTimeout)
            action()
        }
        if (isFinishing) return
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        private val TAG = logTag("VoiceAssistant", "Activity")
        internal const val FOCUS_TIMEOUT_MS = 2000L
    }
}
