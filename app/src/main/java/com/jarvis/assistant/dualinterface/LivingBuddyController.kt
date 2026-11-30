package com.jarvis.assistant.dualinterface

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jarvis.assistant.background.JarvisConversationService
import com.jarvis.assistant.ui.home.MainActivity
import com.jarvis.assistant.ui.settings.DualInterfaceSettingsActivity

/**
 * ZARA AI — Living Buddy Floating Overlay Controller
 *
 * Manages the lifecycle, overlay window parameters, gestures, and persistence
 * for the Living Buddy companion.
 */
class LivingBuddyController private constructor(private val appContext: Context) {

    companion object {
        private const val TAG = "LivingBuddyController"

        @Volatile
        private var instance: LivingBuddyController? = null

        fun getInstance(context: Context): LivingBuddyController {
            return instance ?: synchronized(this) {
                instance ?: LivingBuddyController(context.applicationContext).also { instance = it }
            }
        }
    }

    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val settingsManager = InterfaceSettingsManager(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var buddyView: com.jarvis.assistant.dualinterface.buddy.LivingBuddyView? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var isAttached = false

    private fun dp(v: Int): Int = (v * appContext.resources.displayMetrics.density).toInt()

    fun isAttached(): Boolean = isAttached

    fun showBuddy(): Boolean {
        if (!settingsManager.isLivingBuddyEnabled) {
            Log.d(TAG, "Living Buddy is disabled in settings.")
            hideBuddy()
            return false
        }

        if (settingsManager.buddyIsHiddenByUser) {
            Log.d(TAG, "Living Buddy is temporarily hidden by user.")
            return false
        }

        if (!settingsManager.hasOverlayPermission()) {
            Log.w(TAG, "Overlay permission (SYSTEM_ALERT_WINDOW) not granted.")
            return false
        }

        mainHandler.post {
            attachBuddyView()
        }
        return true
    }

    @SuppressLint("RtlHardcoded")
    private fun attachBuddyView() {
        if (isAttached && buddyView != null) {
            return
        }

        val sizeDp = when (settingsManager.buddySize.lowercase()) {
            "small" -> 64
            "large" -> 104
            else -> 84 // medium
        }
        val sizePx = dp(sizeDp)

        val dm = appContext.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels

        val posX = if (settingsManager.buddyRememberPosition && settingsManager.buddyPosX >= 0) {
            settingsManager.buddyPosX
        } else {
            screenW - sizePx - dp(16)
        }

        val posY = if (settingsManager.buddyRememberPosition && settingsManager.buddyPosY >= 0) {
            settingsManager.buddyPosY
        } else {
            screenH / 2 - sizePx / 2
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = posX.coerceIn(0, screenW - sizePx)
            y = posY.coerceIn(dp(30), screenH - sizePx - dp(30))
        }

        val view = com.jarvis.assistant.dualinterface.buddy.LivingBuddyView(appContext).apply {
            simulation.setScreenBounds(screenW, screenH, sizePx)
            simulation.posX = posX.toFloat()
            simulation.posY = posY.toFloat()

            simulation.onPositionChangedListener = { newX, newY ->
                if (settingsManager.buddyRememberPosition) {
                    settingsManager.buddyPosX = newX.toInt()
                    settingsManager.buddyPosY = newY.toInt()
                }
            }

            gestureController.onSingleTapListener = {
                handleSingleTap()
            }

            gestureController.onDoubleTapListener = {
                handleDoubleTap()
            }

            gestureController.onLongPressListener = {
                handleLongPress()
            }
        }

        try {
            windowManager.addView(view, params)
            buddyView = view
            windowParams = params
            isAttached = true
            Log.i(TAG, "Living Buddy 2.0 attached successfully at ($posX, $posY)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach Living Buddy overlay: ${e.message}", e)
        }
    }

    fun hideBuddy() {
        mainHandler.post {
            if (isAttached && buddyView != null) {
                try {
                    windowManager.removeView(buddyView)
                } catch (e: Exception) {
                    Log.w(TAG, "Error removing buddy view: ${e.message}")
                } finally {
                    buddyView = null
                    windowParams = null
                    isAttached = false
                    Log.i(TAG, "Living Buddy detached cleanly.")
                }
            }
        }
    }

    fun tempHideBuddy() {
        settingsManager.buddyIsHiddenByUser = true
        hideBuddy()
        Toast.makeText(appContext, "ZARA Buddy மறைக்கப்பட்டது. மீட்டமைக்க Settings செல்லவும்.", Toast.LENGTH_SHORT).show()
    }

    fun restoreBuddy() {
        settingsManager.buddyIsHiddenByUser = false
        showBuddy()
        Toast.makeText(appContext, "ZARA Buddy மீண்டும் செயல்படுத்தப்பட்டது!", Toast.LENGTH_SHORT).show()
    }

    fun updateState(state: BuddyState, detail: String? = null) {
        mainHandler.post {
            val buddyState = when (state) {
                BuddyState.IDLE -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.NORMAL
                BuddyState.LISTENING -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.LISTENING
                BuddyState.THINKING -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.THINKING
                BuddyState.SPEAKING -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.SPEAKING
                BuddyState.HAPPY -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.HAPPY
                BuddyState.CURIOUS -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.CURIOUS
                BuddyState.ERROR -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.ERROR
                BuddyState.TASK_PROGRESS -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.THINKING
                BuddyState.SLEEPING -> com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine.State.SLEEPING
            }
            buddyView?.stateMachine?.transitionTo(buddyState)
            if (!detail.isNullOrBlank()) {
                buddyView?.showSpeechBubble(detail)
            }
        }
    }

    fun updateAudioLevel(level: Float) {
        mainHandler.post {
            buddyView?.art?.audioLevel = level
        }
    }

    fun updateCharacter(character: BuddyCharacter) {
        settingsManager.buddyCharacter = character
    }

    fun updateSize(size: String) {
        settingsManager.buddySize = size
        mainHandler.post {
            if (isAttached && buddyView != null && windowParams != null) {
                val sizeDp = when (size.lowercase()) {
                    "small" -> 64
                    "large" -> 104
                    else -> 84
                }
                val sizePx = dp(sizeDp)
                windowParams?.width = sizePx
                windowParams?.height = sizePx
                val dm = appContext.resources.displayMetrics
                buddyView?.simulation?.setScreenBounds(dm.widthPixels, dm.heightPixels, sizePx)
                try {
                    windowManager.updateViewLayout(buddyView, windowParams)
                } catch (e: Exception) {
                    Log.w(TAG, "Error updating size layout: ${e.message}")
                }
            }
        }
    }

    fun updateAnimationIntensity(intensity: String) {
        settingsManager.buddyAnimationIntensity = intensity
    }

    // -------------------------------------------------------------------------
    // Gesture Handlers
    // -------------------------------------------------------------------------
    private fun handleSingleTap() {
        when (settingsManager.buddyGestureTap) {
            "start_voice" -> startVoiceConversation()
            else -> openMainActivity() // "open_zara"
        }
    }

    private fun handleDoubleTap() {
        when (settingsManager.buddyGestureDoubleTap) {
            "open_zara" -> openMainActivity()
            else -> startVoiceConversation() // "start_voice"
        }
    }

    private fun handleLongPress() {
        openQuickActions()
    }

    private fun openMainActivity() {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        appContext.startActivity(intent)
    }

    private fun startVoiceConversation() {
        val intent = Intent(appContext, JarvisConversationService::class.java).apply {
            action = JarvisConversationService.ACTION_START_CONVERSATION
        }
        androidx.core.content.ContextCompat.startForegroundService(appContext, intent)
    }

    private fun openQuickActions() {
        val intent = Intent(appContext, DualInterfaceSettingsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        appContext.startActivity(intent)
    }

    fun requestOverlayPermission(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}
