package com.jarvis.assistant.dualinterface

import android.content.Context
import android.provider.Settings
import com.jarvis.assistant.JarvisApp
import com.jarvis.assistant.data.preferences.AppPreferences

/**
 * ZARA AI — Interface Settings Manager
 *
 * Coordinates independent settings for Living Buddy and Vivo Origin Island.
 * Enforces strict isolation: modifying or disabling one interface never affects the other.
 */
class InterfaceSettingsManager(private val context: Context) {

    private val preferences: AppPreferences
        get() = (context.applicationContext as? JarvisApp)?.preferences
            ?: JarvisApp.instance.preferences

    // -------------------------------------------------------------------------
    // Living Buddy Settings
    // -------------------------------------------------------------------------
    var isLivingBuddyEnabled: Boolean
        get() = preferences.isBuddyEnabled
        set(value) {
            preferences.isBuddyEnabled = value
        }

    var buddyCharacter: BuddyCharacter
        get() = BuddyCharacter.fromId(preferences.buddyCharacter)
        set(value) {
            preferences.buddyCharacter = value.id
        }

    var buddySize: String
        get() = preferences.buddySize
        set(value) {
            preferences.buddySize = value
        }

    var buddyAnimationIntensity: String
        get() = preferences.buddyAnimationIntensity
        set(value) {
            preferences.buddyAnimationIntensity = value
        }

    var buddyGestureTap: String
        get() = preferences.buddyGestureTap
        set(value) {
            preferences.buddyGestureTap = value
        }

    var buddyGestureDoubleTap: String
        get() = preferences.buddyGestureDoubleTap
        set(value) {
            preferences.buddyGestureDoubleTap = value
        }

    var buddyGestureLongPress: String
        get() = preferences.buddyGestureLongPress
        set(value) {
            preferences.buddyGestureLongPress = value
        }

    var buddyAutoHide: Boolean
        get() = preferences.buddyAutoHide
        set(value) {
            preferences.buddyAutoHide = value
        }

    var buddyAutoHideDelaySec: Int
        get() = preferences.buddyAutoHideDelaySec
        set(value) {
            preferences.buddyAutoHideDelaySec = value
        }

    var buddyRememberPosition: Boolean
        get() = preferences.buddyRememberPosition
        set(value) {
            preferences.buddyRememberPosition = value
        }

    var buddyPosX: Int
        get() = preferences.buddyPosX
        set(value) {
            preferences.buddyPosX = value
        }

    var buddyPosY: Int
        get() = preferences.buddyPosY
        set(value) {
            preferences.buddyPosY = value
        }

    var buddyBatterySaver: Boolean
        get() = preferences.buddyBatterySaver
        set(value) {
            preferences.buddyBatterySaver = value
        }

    var buddyIsHiddenByUser: Boolean
        get() = preferences.buddyIsHiddenByUser
        set(value) {
            preferences.buddyIsHiddenByUser = value
        }

    fun hasOverlayPermission(): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun resetBuddySettings() {
        preferences.isBuddyEnabled = false
        preferences.buddyCharacter = BuddyCharacter.AETHERIA.id
        preferences.buddySize = "medium"
        preferences.buddyAnimationIntensity = "full"
        preferences.buddyGestureTap = "open_zara"
        preferences.buddyGestureDoubleTap = "start_voice"
        preferences.buddyGestureLongPress = "quick_menu"
        preferences.buddyAutoHide = false
        preferences.buddyAutoHideDelaySec = 30
        preferences.buddyRememberPosition = true
        preferences.buddyPosX = -1
        preferences.buddyPosY = -1
        preferences.buddyBatterySaver = true
        preferences.buddyIsHiddenByUser = false
    }

    // -------------------------------------------------------------------------
    // Vivo Origin Island Settings
    // -------------------------------------------------------------------------
    var isOriginIslandEnabled: Boolean
        get() = preferences.isIslandEnabled
        set(value) {
            preferences.isIslandEnabled = value
        }

    var isIslandShowTaskProgress: Boolean
        get() = preferences.isIslandShowTaskProgress
        set(value) {
            preferences.isIslandShowTaskProgress = value
        }

    var isIslandMusicEnabled: Boolean
        get() = preferences.isIslandMusicEnabled
        set(value) {
            preferences.isIslandMusicEnabled = value
        }

    var isIslandNotificationsEnabled: Boolean
        get() = preferences.isIslandNotificationsEnabled
        set(value) {
            preferences.isIslandNotificationsEnabled = value
        }

    fun resetIslandSettings() {
        preferences.isIslandEnabled = true
        preferences.isIslandShowTaskProgress = true
        preferences.isIslandMusicEnabled = true
        preferences.isIslandNotificationsEnabled = true
    }
}
