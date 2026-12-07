package com.jarvis.assistant.util

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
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

    @get:DrawableRes
    val NOTIFICATION_SMALL_ICON_RES_ID: Int
        get() = R.drawable.ic_zara_notification

    @get:DrawableRes
    val ISLAND_CONTROL_ICON_RES_ID: Int
        get() = R.drawable.ic_origin_island_control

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
     * Returns a cached 256px circular obsidian+purple badge containing the ZARA AI emblem
     * so Notification.Builder.setLargeIcon() and Vivo Origin Island stay crisp in light & dark mode.
     */
    fun getNotificationLargeIcon(context: Context): Bitmap? {
        cachedLargeIcon?.takeIf { !it.isRecycled }?.let { return it }
        return synchronized(this) {
            cachedLargeIcon?.takeIf { !it.isRecycled } ?: try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 2 // 512x512 -> 256x256
                }
                val emblem = BitmapFactory.decodeResource(
                    context.applicationContext.resources,
                    EMBLEM_LOGO_RES_ID,
                    opts
                ) ?: return@synchronized null

                val size = 256
                val badge = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(badge)
                val center = size / 2f
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(9, 5, 20)
                    style = Paint.Style.FILL
                }
                canvas.drawCircle(center, center, center - 2f, bgPaint)

                val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(185, 139, 92, 246)
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                }
                canvas.drawCircle(center, center, center - 4f, rimPaint)

                val pad = (size * 0.09f).toInt()
                val dst = Rect(pad, pad, size - pad, size - pad)
                val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(emblem, null, dst, bmpPaint)
                if (emblem !== badge && !emblem.isRecycled) {
                    emblem.recycle()
                }
                badge.also { cachedLargeIcon = it }
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to compose notification large icon", t)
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
