package com.jarvis.assistant.dualinterface

import android.content.Context
import android.util.Log
import com.jarvis.assistant.JarvisApp
import com.jarvis.assistant.data.model.ConversationState
import com.jarvis.assistant.island.OriginIslandController
import com.jarvis.assistant.island.ZaraIslandManager

/**
 * ZARA AI — Dual Interface State Manager
 *
 * Coordinates atomic, synchronized state propagation between Living Buddy and Vivo Origin Island.
 * Enforces:
 * - One source of truth (`ZaraSessionManager`).
 * - Independent enable/disable settings (`InterfaceSettingsManager`).
 * - Synchronized transitions: Listening, Thinking, Speaking, Task Progress, Happy, Error, Sleeping.
 * - Disabling one interface never disables or interrupts the other.
 */
object ZaraInterfaceStateManager {
    private const val TAG = "InterfaceStateManager"

    private fun getAppContext(): Context {
        return JarvisApp.instance.applicationContext
    }

    private fun getSettings(): InterfaceSettingsManager {
        return InterfaceSettingsManager(getAppContext())
    }

    /**
     * Propagates state updates to both interfaces simultaneously based on their independent settings.
     */
    fun onStateChanged(state: BuddyState, detail: String? = null) {
        val context = getAppContext()
        val settings = getSettings()

        // 1. Living Buddy update
        if (settings.isLivingBuddyEnabled && !settings.buddyIsHiddenByUser) {
            val buddy = LivingBuddyController.getInstance(context)
            if (!buddy.isAttached()) {
                buddy.showBuddy()
            }
            buddy.updateState(state, detail)
        }

        // 2. Vivo Origin Island update
        if (settings.isOriginIslandEnabled) {
            val convState = when (state) {
                BuddyState.IDLE, BuddyState.SLEEPING -> ConversationState.IDLE
                BuddyState.LISTENING, BuddyState.CURIOUS -> ConversationState.LISTENING
                BuddyState.THINKING, BuddyState.TASK_PROGRESS -> ConversationState.THINKING
                BuddyState.SPEAKING, BuddyState.HAPPY -> ConversationState.SPEAKING
                BuddyState.ERROR -> ConversationState.IDLE
            }

            OriginIslandController.updateVoiceState(
                context = context,
                state = convState,
                detail = detail
            )
        }
    }

    /**
     * Synchronizes real-time microphone audio levels for speech mouth/aura animation.
     */
    fun onAudioLevelChanged(level: Float) {
        val context = getAppContext()
        val settings = getSettings()

        if (settings.isLivingBuddyEnabled && !settings.buddyIsHiddenByUser) {
            LivingBuddyController.getInstance(context).updateAudioLevel(level)
        }
    }

    /**
     * Re-evaluates settings and adjusts both interfaces accordingly.
     * Table of expected behavior:
     * | Living Buddy | Origin Island | Result |
     * | ON           | ON            | Both operate simultaneously |
     * | ON           | OFF           | Only Living Buddy operates |
     * | OFF          | ON            | Only Origin Island operates |
     * | OFF          | OFF           | Both interfaces disabled |
     */
    fun syncInterfaces(context: Context) {
        val settings = InterfaceSettingsManager(context)
        val buddy = LivingBuddyController.getInstance(context)
        val island = ZaraIslandManager.getInstance(context)

        Log.i(TAG, "Syncing interfaces: Buddy=${settings.isLivingBuddyEnabled}, Island=${settings.isOriginIslandEnabled}")

        // 1. Living Buddy synchronization
        if (settings.isLivingBuddyEnabled && !settings.buddyIsHiddenByUser) {
            if (settings.hasOverlayPermission()) {
                buddy.showBuddy()
            } else {
                Log.w(TAG, "Buddy enabled but overlay permission missing.")
                buddy.hideBuddy()
            }
        } else {
            buddy.hideBuddy()
        }

        // 2. Origin Island synchronization
        if (settings.isOriginIslandEnabled) {
            island.showIsland()
        } else {
            island.hideIsland()
        }
    }
}
