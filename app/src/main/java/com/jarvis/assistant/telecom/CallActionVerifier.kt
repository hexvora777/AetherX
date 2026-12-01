package com.jarvis.assistant.telecom

import android.annotation.SuppressLint
import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log

/**
 * Verifies whether telephony actions (answer/decline) actually took effect.
 */
class CallActionVerifier(private val context: Context) {

    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun safeCallState(): Int? {
        if (!CallPermissionManager.hasPhoneStatePermission(context)) {
            return null
        }
        return try {
            telephonyManager?.callState
        } catch (se: SecurityException) {
            Log.w(TAG, "READ_PHONE_STATE denied while querying call state", se)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query call state", e)
            null
        }
    }

    fun isCallStillRinging(): Boolean {
        return safeCallState() == TelephonyManager.CALL_STATE_RINGING
    }

    fun isCallActive(): Boolean {
        return safeCallState() == TelephonyManager.CALL_STATE_OFFHOOK
    }

    fun isCallEnded(): Boolean {
        val state = safeCallState() ?: return true
        return state == TelephonyManager.CALL_STATE_IDLE
    }

    companion object {
        private const val TAG = "CallActionVerifier"
    }
}
