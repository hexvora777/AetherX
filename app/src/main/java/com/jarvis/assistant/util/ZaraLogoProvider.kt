package com.jarvis.assistant.util

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.util.Log
import android.widget.ImageView
import androidx.annotation.DrawableRes
import com.jarvis.assistant.R

/**
 * Centralized provider for all official ZARA AI logo assets.
 */
object ZaraLogoProvider {
    private const val TAG = "ZaraLogoProvider"

    @get:DrawableRes
    val MASTER_LOGO_RES_ID: Int
        get() = R.drawable.zara_master_logo

    @get:DrawableRes
    val LAUNCHER_ICON_RES_ID: Int
        get() = R.drawable.zara_launcher_icon

    @get:DrawableRes
    val EMBLEM_LOGO_RES_ID: Int
        get() = R.drawable.zara_emblem_transparent

    @get:DrawableRes
    val LOGO_RES_ID: Int
        get() = R.drawable.zara_emblem_transparent

    @get:DrawableRes
    val APP_ICON_RES_ID: Int
        get() = R.drawable.zara_launcher_icon

    @get:DrawableRes
    val SPLASH_ICON_RES_ID: Int
        get() = R.drawable.ic_zara_splash

    @get:DrawableRes
    val MONOCHROME_ICON_RES_ID: Int
        get() = R.drawable.ic_zara_monochrome

    @Volatile
    private var cachedLargeIcon: Bitmap? = null

    /**
     * Binds the clean transparent ZARA AI emblem statically without distortion, cropping, tinting, or container background.
     */
    fun bindLogo(imageView: ImageView) {
        imageView.background = null
        imageView.imageTintList = null
        imageView.scaleType = ImageView.ScaleType.FIT_CENTER
        imageView.setImageResource(EMBLEM_LOGO_RES_ID)
    }

    /**
     * Returns a cached 256px transparent ZARA AI emblem Bitmap suitable for Notification.Builder.setLargeIcon().
     */
    fun getNotificationLargeIcon(context: Context): Bitmap? {
        cachedLargeIcon?.takeIf { !it.isRecycled }?.let { return it }
        return synchronized(this) {
            cachedLargeIcon?.takeIf { !it.isRecycled } ?: try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 2 // 512x512 -> 256x256
                }
                BitmapFactory.decodeResource(context.applicationContext.resources, EMBLEM_LOGO_RES_ID, opts)
                    ?.also { cachedLargeIcon = it }
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to decode notification large icon", t)
                null
            }
        }
    }

    /**
     * Configures Recent Apps task description icon & header color with the official ZARA AI launcher icon.
     */
    fun applyRecentAppsBranding(activity: Activity) {
        try {
            val label = activity.getString(R.string.app_name)
            val taskDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ActivityManager.TaskDescription.Builder()
                    .setLabel(label)
                    .setIcon(LAUNCHER_ICON_RES_ID)
                    .setPrimaryColor(Color.BLACK)
                    .build()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                ActivityManager.TaskDescription(label, LAUNCHER_ICON_RES_ID, Color.BLACK)
            } else {
                @Suppress("DEPRECATION")
                ActivityManager.TaskDescription(label, BitmapFactory.decodeResource(activity.resources, LAUNCHER_ICON_RES_ID), Color.BLACK)
            }
            activity.setTaskDescription(taskDesc)
        } catch (t: Throwable) {
            Log.w(TAG, "TaskDescription branding skipped: ${t.message}")
        }
    }
}
