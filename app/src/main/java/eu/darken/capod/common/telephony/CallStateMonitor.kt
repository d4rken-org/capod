package eu.darken.capod.common.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Cellular call state of the default subscription, via [TelephonyCallback.CallStateListener]. */
@Singleton
class CallStateMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    enum class CallState { IDLE, RINGING, OFFHOOK }

    /** Android 12+ on a phone that can make voice calls (not a data-only cellular tablet). */
    val isSupported: Boolean
        @Suppress("DEPRECATION") // isVoiceCapable is the pre-33 way, FEATURE_TELEPHONY_CALLING doesn't exist there
        get() = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> false
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_CALLING)

            else -> context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) &&
                context.getSystemService(TelephonyManager::class.java)?.isVoiceCapable == true
        }

    val hasPermission: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
                PackageManager.PERMISSION_GRANTED

    /**
     * Synchronous check that a call is ringing with no other call up, on any SIM or calling app:
     * the audio mode is MODE_IN_CALL / MODE_IN_COMMUNICATION while another call is active.
     */
    fun isLoneRing(): Boolean = context.getSystemService(AudioManager::class.java)?.mode == AudioManager.MODE_RINGTONE

    /**
     * Synchronous call state across all active SIMs: OFFHOOK if a call is up on any of them, else
     * RINGING if one rings. Null when unsupported or not permitted.
     */
    @SuppressLint("MissingPermission")
    fun currentCallState(): CallState? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !hasPermission) return null
        return try {
            val telephony = context.getSystemService(TelephonyManager::class.java) ?: return null
            val subscriptions = context.getSystemService(SubscriptionManager::class.java)
                ?.activeSubscriptionInfoList.orEmpty()
            val states = if (subscriptions.isEmpty()) {
                listOf(telephony.callStateForSubscription)
            } else {
                subscriptions.map { telephony.createForSubscriptionId(it.subscriptionId).callStateForSubscription }
            }
            when {
                TelephonyManager.CALL_STATE_OFFHOOK in states -> CallState.OFFHOOK
                TelephonyManager.CALL_STATE_RINGING in states -> CallState.RINGING
                else -> CallState.IDLE
            }
        } catch (e: SecurityException) {
            null
        }
    }

    /**
     * Emits the current state on registration, then every change. Empty when unsupported or
     * [hasPermission] is false. A failed registration fails the flow.
     */
    fun callStates(): Flow<CallState> {
        if (!isSupported || !hasPermission) return emptyFlow()
        return callStatesApi31()
    }

    @SuppressLint("MissingPermission")
    @RequiresApi(Build.VERSION_CODES.S)
    private fun callStatesApi31(): Flow<CallState> = callbackFlow {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                val mapped = when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> CallState.RINGING
                    TelephonyManager.CALL_STATE_OFFHOOK -> CallState.OFFHOOK
                    else -> CallState.IDLE
                }
                trySend(mapped)
            }
        }
        telephony.registerTelephonyCallback(context.mainExecutor, callback)
        awaitClose { telephony.unregisterTelephonyCallback(callback) }
    }
}
