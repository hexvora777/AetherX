package com.jarvis.assistant.dualinterface

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import com.jarvis.assistant.data.model.ConversationState
import kotlin.math.*

/**
 * ZARA AI — Living Buddy Interactive Floating View
 *
 * Canvas-based mascot engine rendering 5 original characters across 9 expressive states.
 * Fully hardware-accelerated, lightweight, battery-optimized, with smooth edge snapping physics.
 */
class LivingBuddyOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var character: BuddyCharacter = BuddyCharacter.AETHERIA
        set(value) {
            field = value
            updatePaints()
            invalidate()
        }

    var currentState: BuddyState = BuddyState.IDLE
        set(value) {
            if (field != value) {
                field = value
                stateStartTime = SystemClock.uptimeMillis()
                invalidate()
            }
        }

    var audioLevel: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            if (currentState == BuddyState.SPEAKING) {
                invalidate()
            }
        }

    var taskProgressPercent: Int = 0
        set(value) {
            field = value.coerceIn(0, 100)
            if (currentState == BuddyState.TASK_PROGRESS) {
                invalidate()
            }
        }

    var animationIntensity: String = "full" // "full", "minimal", "off"
    var isBatterySaverActive: Boolean = false

    var onSingleTapListener: (() -> Unit)? = null
    var onDoubleTapListener: (() -> Unit)? = null
    var onLongPressListener: (() -> Unit)? = null
    var onPositionChangedListener: ((x: Int, y: Int) -> Unit)? = null
    var onDismissListener: (() -> Unit)? = null

    // Rendering Paints
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyeHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val detailStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    // Animation drivers
    private var breathPhase = 0f
    private var blinkPhase = 0f
    private var orbitAngle = 0f
    private var isBlinking = false
    private var nextBlinkTime = 0L
    private var stateStartTime = SystemClock.uptimeMillis()

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 16L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = SystemClock.uptimeMillis()
            val dt = 0.035f

            // Sinusoidal breathing
            breathPhase = (breathPhase + dt) % (2 * PI.toFloat())

            // Orbiting particles / thinking ring
            orbitAngle = (orbitAngle + 3f) % 360f

            // Blink logic
            if (now > nextBlinkTime) {
                isBlinking = true
                blinkPhase += 0.25f
                if (blinkPhase >= 1f) {
                    isBlinking = false
                    blinkPhase = 0f
                    nextBlinkTime = now + (2500L + (Math.random() * 3000L).toLong())
                }
            }

            if (animationIntensity != "off") {
                invalidate()
            }
        }
    }

    // Touch & Drag Handling
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())
    private var lastTapTime = 0L
    private var longPressTriggered = false

    private val longPressRunnable = Runnable {
        if (!isDragging) {
            longPressTriggered = true
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            onLongPressListener?.invoke()
        }
    }

    init {
        updatePaints()
        nextBlinkTime = SystemClock.uptimeMillis() + 2000L
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animationIntensity != "off") {
            animator.start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator.cancel()
        handler.removeCallbacks(longPressRunnable)
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        if (enabled && animationIntensity != "off") {
            if (!animator.isRunning) animator.start()
        } else {
            animator.cancel()
        }
        invalidate()
    }

    private fun updatePaints() {
        bodyPaint.shader = RadialGradient(
            0f, 0f, 60f,
            intArrayOf(character.secondaryColor, character.primaryColor),
            floatArrayOf(0.2f, 1.0f),
            Shader.TileMode.CLAMP
        )
        auraPaint.color = character.primaryColor
        eyePaint.color = Color.parseColor("#0F172A") // Deep slate eye pupil
        accentPaint.color = character.accentColor
        detailStrokePaint.color = character.accentColor
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val cx = width / 2f
        val cy = height / 2f
        val baseRadius = min(width, height) * 0.34f

        canvas.save()

        // 1. Calculate breathing scale
        val breathScale = if (animationIntensity == "off" || isBatterySaverActive) {
            1.0f
        } else {
            1.0f + 0.04f * sin(breathPhase)
        }

        // Apply scale & slight tilt for listening / curious states
        canvas.translate(cx, cy)
        when (currentState) {
            BuddyState.LISTENING -> canvas.rotate(-5f)
            BuddyState.CURIOUS -> canvas.rotate(8f)
            BuddyState.HAPPY -> canvas.translate(0f, -4f * abs(sin(breathPhase * 2)))
            else -> {}
        }
        canvas.scale(breathScale, breathScale)

        // 2. Draw Mascot Background Aura / Glow
        drawAura(canvas, baseRadius)

        // 3. Draw Character Silhouette & Distinct Mascot Features
        when (character) {
            BuddyCharacter.AETHERIA -> drawAetheria(canvas, baseRadius)
            BuddyCharacter.NOVA -> drawNova(canvas, baseRadius)
            BuddyCharacter.COSMO -> drawCosmo(canvas, baseRadius)
            BuddyCharacter.LUMI -> drawLumi(canvas, baseRadius)
            BuddyCharacter.SPARK -> drawSpark(canvas, baseRadius)
        }

        // 4. Draw Expressive Face (Eyes, Mouth, Expressions)
        drawExpression(canvas, baseRadius)

        // 5. Draw State-Specific Overlays (Thinking stars, Zzz, Progress ring)
        drawStateOverlays(canvas, baseRadius)

        canvas.restore()
    }

    private fun drawAura(canvas: Canvas, r: Float) {
        val auraRadius = when (currentState) {
            BuddyState.LISTENING -> r * 1.35f + 4f * sin(breathPhase * 2)
            BuddyState.SPEAKING -> r * (1.25f + 0.35f * audioLevel)
            BuddyState.SLEEPING -> r * 1.08f
            else -> r * 1.18f
        }

        auraPaint.strokeWidth = 3f
        auraPaint.alpha = when (currentState) {
            BuddyState.SPEAKING -> (140 + (115 * audioLevel).toInt()).coerceIn(0, 255)
            BuddyState.LISTENING -> 220
            BuddyState.SLEEPING -> 50
            else -> 120
        }
        canvas.drawCircle(0f, 0f, auraRadius, auraPaint)
    }

    // --- CHARACTER 1: AETHERIA ---
    private fun drawAetheria(canvas: Canvas, r: Float) {
        // Floating Halo
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = character.primaryColor
            alpha = 230
        }
        val haloRect = RectF(-r * 0.7f, -r * 1.35f, r * 0.7f, -r * 1.05f)
        canvas.drawOval(haloRect, haloPaint)

        // Cute antenna wings
        val wingPath = Path().apply {
            moveTo(-r * 0.8f, -r * 0.4f)
            quadTo(-r * 1.4f, -r * 0.8f, -r * 1.1f, -r * 0.1f)
            close()
            moveTo(r * 0.8f, -r * 0.4f)
            quadTo(r * 1.4f, -r * 0.8f, r * 1.1f, -r * 0.1f)
            close()
        }
        accentPaint.alpha = 200
        canvas.drawPath(wingPath, accentPaint)

        // Main spirit sphere
        bodyPaint.shader = RadialGradient(
            -r * 0.2f, -r * 0.2f, r,
            intArrayOf(character.secondaryColor, character.primaryColor),
            floatArrayOf(0.1f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, r, bodyPaint)
    }

    // --- CHARACTER 2: NOVA ---
    private fun drawNova(canvas: Canvas, r: Float) {
        // Starlight Cat Ears
        val earPath = Path().apply {
            moveTo(-r * 0.75f, -r * 0.4f)
            lineTo(-r * 0.85f, -r * 1.25f)
            lineTo(-r * 0.25f, -r * 0.85f)
            close()
            moveTo(r * 0.75f, -r * 0.4f)
            lineTo(r * 0.85f, -r * 1.25f)
            lineTo(r * 0.25f, -r * 0.85f)
            close()
        }
        accentPaint.color = character.accentColor
        accentPaint.alpha = 255
        canvas.drawPath(earPath, accentPaint)

        // Main head
        bodyPaint.shader = RadialGradient(
            -r * 0.2f, -r * 0.2f, r,
            intArrayOf(character.secondaryColor, character.primaryColor),
            floatArrayOf(0.2f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, r, bodyPaint)

        // Cheeks
        val cheekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF80AB")
            alpha = 160
        }
        canvas.drawCircle(-r * 0.55f, r * 0.22f, r * 0.16f, cheekPaint)
        canvas.drawCircle(r * 0.55f, r * 0.22f, r * 0.16f, cheekPaint)
    }

    // --- CHARACTER 3: COSMO ---
    private fun drawCosmo(canvas: Canvas, r: Float) {
        // Floating Antenna
        val antennaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = character.accentColor
            strokeWidth = 4f
            style = Paint.Style.STROKE
        }
        canvas.drawLine(0f, -r, 0f, -r * 1.35f, antennaPaint)
        canvas.drawCircle(0f, -r * 1.35f, r * 0.14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = character.accentColor
        })

        // Bot head with rounded rect
        val headRect = RectF(-r, -r * 0.95f, r, r * 0.95f)
        bodyPaint.shader = RadialGradient(
            0f, -r * 0.2f, r * 1.2f,
            intArrayOf(character.secondaryColor, character.primaryColor),
            floatArrayOf(0.2f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(headRect, r * 0.45f, r * 0.45f, bodyPaint)

        // Visor Plate
        val visorRect = RectF(-r * 0.78f, -r * 0.35f, r * 0.78f, r * 0.35f)
        val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
        }
        canvas.drawRoundRect(visorRect, r * 0.25f, r * 0.25f, visorPaint)
    }

    // --- CHARACTER 4: LUMI ---
    private fun drawLumi(canvas: Canvas, r: Float) {
        // Cloud silhouette
        bodyPaint.shader = RadialGradient(
            0f, -r * 0.2f, r,
            intArrayOf(character.secondaryColor, character.primaryColor),
            floatArrayOf(0.2f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, r, bodyPaint)
        canvas.drawCircle(-r * 0.6f, r * 0.2f, r * 0.5f, bodyPaint)
        canvas.drawCircle(r * 0.6f, r * 0.2f, r * 0.5f, bodyPaint)

        // Floating bubbles
        val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = character.secondaryColor
            alpha = 180
        }
        canvas.drawCircle(-r * 0.9f, -r * 0.7f, r * 0.15f, bubblePaint)
        canvas.drawCircle(r * 0.85f, -r * 0.85f, r * 0.12f, bubblePaint)
    }

    // --- CHARACTER 5: SPARK ---
    private fun drawSpark(canvas: Canvas, r: Float) {
        // Lightning Tufts
        val tuftPath = Path().apply {
            moveTo(-r * 0.7f, -r * 0.5f)
            lineTo(-r * 1.15f, -r * 0.95f)
            lineTo(-r * 0.6f, -r * 0.85f)
            lineTo(-r * 0.95f, -r * 1.35f)
            lineTo(-r * 0.3f, -r * 0.9f)
            close()
            moveTo(r * 0.7f, -r * 0.5f)
            lineTo(r * 1.15f, -r * 0.95f)
            lineTo(r * 0.6f, -r * 0.85f)
            lineTo(r * 0.95f, -r * 1.35f)
            lineTo(r * 0.3f, -r * 0.9f)
            close()
        }
        accentPaint.color = character.accentColor
        canvas.drawPath(tuftPath, accentPaint)

        bodyPaint.shader = RadialGradient(
            0f, -r * 0.2f, r,
            intArrayOf(character.secondaryColor, character.primaryColor),
            floatArrayOf(0.2f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, r, bodyPaint)
    }

    // --- EXPRESSIONS ---
    private fun drawExpression(canvas: Canvas, r: Float) {
        val eyeSpacing = r * 0.38f
        val eyeY = -r * 0.05f

        when (currentState) {
            BuddyState.SLEEPING -> {
                // Peaceful closed arcs (u ‿ u)
                detailStrokePaint.strokeWidth = 3.5f
                detailStrokePaint.color = eyePaint.color
                canvas.drawArc(RectF(-eyeSpacing - r * 0.16f, eyeY - r * 0.1f, -eyeSpacing + r * 0.16f, eyeY + r * 0.1f), 0f, 180f, false, detailStrokePaint)
                canvas.drawArc(RectF(eyeSpacing - r * 0.16f, eyeY - r * 0.1f, eyeSpacing + r * 0.16f, eyeY + r * 0.1f), 0f, 180f, false, detailStrokePaint)

                // Cute smile
                canvas.drawArc(RectF(-r * 0.12f, eyeY + r * 0.18f, r * 0.12f, eyeY + r * 0.32f), 0f, 180f, false, detailStrokePaint)
            }
            BuddyState.HAPPY -> {
                // Happy squinting eyes (^ ‿ ^)
                detailStrokePaint.strokeWidth = 4f
                detailStrokePaint.color = eyePaint.color
                canvas.drawArc(RectF(-eyeSpacing - r * 0.18f, eyeY - r * 0.15f, -eyeSpacing + r * 0.18f, eyeY + r * 0.1f), 180f, 180f, false, detailStrokePaint)
                canvas.drawArc(RectF(eyeSpacing - r * 0.18f, eyeY - r * 0.15f, eyeSpacing + r * 0.18f, eyeY + r * 0.1f), 180f, 180f, false, detailStrokePaint)

                // Open smiling mouth
                val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E11D48") }
                val mouthRect = RectF(-r * 0.18f, eyeY + r * 0.14f, r * 0.18f, eyeY + r * 0.42f)
                canvas.drawArc(mouthRect, 0f, 180f, true, mouthPaint)
            }
            BuddyState.ERROR -> {
                // Sad drooped eyes and mouth
                detailStrokePaint.strokeWidth = 3.5f
                detailStrokePaint.color = eyePaint.color
                canvas.drawLine(-eyeSpacing - r * 0.15f, eyeY - r * 0.05f, -eyeSpacing + r * 0.15f, eyeY + r * 0.05f, detailStrokePaint)
                canvas.drawLine(eyeSpacing + r * 0.15f, eyeY - r * 0.05f, eyeSpacing - r * 0.15f, eyeY + r * 0.05f, detailStrokePaint)
                canvas.drawArc(RectF(-r * 0.16f, eyeY + r * 0.25f, r * 0.16f, eyeY + r * 0.45f), 180f, 180f, false, detailStrokePaint)
            }
            else -> {
                // Open eyes with blinking logic
                val blinkScaleY = if (isBlinking) max(0.1f, 1f - sin(blinkPhase * PI.toFloat())) else 1.0f
                val eyeWidth = r * 0.16f
                val eyeHeight = r * 0.25f * blinkScaleY

                canvas.save()
                canvas.scale(1f, blinkScaleY, -eyeSpacing, eyeY)
                canvas.drawOval(RectF(-eyeSpacing - eyeWidth, eyeY - eyeHeight, -eyeSpacing + eyeWidth, eyeY + eyeHeight), eyePaint)
                if (blinkScaleY > 0.4f) {
                    canvas.drawCircle(-eyeSpacing - eyeWidth * 0.25f, eyeY - eyeHeight * 0.35f, eyeWidth * 0.35f, eyeHighlightPaint)
                }
                canvas.restore()

                canvas.save()
                canvas.scale(1f, blinkScaleY, eyeSpacing, eyeY)
                canvas.drawOval(RectF(eyeSpacing - eyeWidth, eyeY - eyeHeight, eyeSpacing + eyeWidth, eyeY + eyeHeight), eyePaint)
                if (blinkScaleY > 0.4f) {
                    canvas.drawCircle(eyeSpacing - eyeWidth * 0.25f, eyeY - eyeHeight * 0.35f, eyeWidth * 0.35f, eyeHighlightPaint)
                }
                canvas.restore()

                // Mouth
                if (currentState == BuddyState.SPEAKING) {
                    // Reactive mouth synced with audioLevel
                    val openH = r * (0.08f + 0.25f * audioLevel)
                    val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
                    canvas.drawOval(RectF(-r * 0.14f, eyeY + r * 0.2f, r * 0.14f, eyeY + r * 0.2f + openH), mouthPaint)
                } else {
                    // Small friendly dot smile
                    detailStrokePaint.strokeWidth = 3f
                    detailStrokePaint.color = eyePaint.color
                    canvas.drawArc(RectF(-r * 0.1f, eyeY + r * 0.18f, r * 0.1f, eyeY + r * 0.32f), 0f, 180f, false, detailStrokePaint)
                }
            }
        }
    }

    // --- STATE OVERLAYS ---
    private fun drawStateOverlays(canvas: Canvas, r: Float) {
        when (currentState) {
            BuddyState.THINKING -> {
                // Orbiting sparkle stars
                val rad = Math.toRadians(orbitAngle.toDouble())
                val orbitR = r * 0.9f
                val sx = (orbitR * cos(rad)).toFloat()
                val sy = (-r * 1.15f + orbitR * 0.35f * sin(rad)).toFloat()

                val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = character.accentColor }
                canvas.drawCircle(sx, sy, 5f, starPaint)
                canvas.drawCircle(-sx, -sy - r * 1.15f * 2, 4f, starPaint)
            }
            BuddyState.SLEEPING -> {
                // Floating Zzz
                val zPhase = (SystemClock.uptimeMillis() % 2000L) / 2000f
                textPaint.textSize = r * 0.32f
                textPaint.alpha = ((1f - zPhase) * 220).toInt()
                canvas.drawText("Z", r * 0.7f + zPhase * 15f, -r * 0.6f - zPhase * 35f, textPaint)
            }
            BuddyState.TASK_PROGRESS -> {
                // Circular progress ring around body
                val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 5f
                    color = character.accentColor
                    strokeCap = Paint.Cap.ROUND
                }
                val sweep = (taskProgressPercent / 100f) * 360f
                canvas.drawArc(RectF(-r * 1.15f, -r * 1.15f, r * 1.15f, r * 1.15f), -90f, sweep, false, progressPaint)
            }
            BuddyState.CURIOUS -> {
                textPaint.textSize = r * 0.45f
                textPaint.color = character.accentColor
                textPaint.alpha = 240
                canvas.drawText("?", r * 0.85f, -r * 0.75f, textPaint)
            }
            else -> {}
        }
    }

    // -------------------------------------------------------------------------
    // Touch, Drag & Gestures
    // -------------------------------------------------------------------------
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return super.onTouchEvent(event)
        val params = layoutParams as? WindowManager.LayoutParams ?: return super.onTouchEvent(event)

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                initialX = params.x
                initialY = params.y
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                isDragging = false
                longPressTriggered = false

                handler.postDelayed(longPressRunnable, 500L)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - initialTouchX
                val dy = event.rawY - initialTouchY

                if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    isDragging = true
                    handler.removeCallbacks(longPressRunnable)
                }

                if (isDragging) {
                    params.x = (initialX + dx).toInt()
                    params.y = (initialY + dy).toInt()
                    try {
                        wm.updateViewLayout(this, params)
                    } catch (_: Exception) {}
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)

                if (longPressTriggered) {
                    return true
                }

                if (isDragging) {
                    isDragging = false
                    // Swipe away check: if dragged down aggressively
                    val dy = event.rawY - initialTouchY
                    val displayH = context.resources.displayMetrics.heightPixels
                    if (event.rawY > displayH - 120 && dy > 180) {
                        onDismissListener?.invoke()
                        return true
                    }

                    // Edge snapping physics: snap smoothly to left or right margin
                    snapToEdge(wm, params)
                    return true
                } else {
                    // Tap or Double Tap
                    val now = SystemClock.uptimeMillis()
                    if (now - lastTapTime < 320L) {
                        // Double Tap
                        lastTapTime = 0L
                        performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                        onDoubleTapListener?.invoke()
                    } else {
                        // Single Tap
                        lastTapTime = now
                        handler.postDelayed({
                            if (lastTapTime != 0L) {
                                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                onSingleTapListener?.invoke()
                                lastTapTime = 0L
                            }
                        }, 330L)
                    }
                    return true
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                isDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun snapToEdge(wm: WindowManager, params: WindowManager.LayoutParams) {
        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val viewW = width
        val targetX = if (params.x + viewW / 2 < screenW / 2) {
            16 // Snap to Left
        } else {
            screenW - viewW - 16 // Snap to Right
        }

        val startX = params.x
        val snapAnim = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 200L
            addUpdateListener { va ->
                params.x = va.animatedValue as Int
                try {
                    wm.updateViewLayout(this@LivingBuddyOverlayView, params)
                } catch (_: Exception) {}
            }
        }
        snapAnim.start()
        onPositionChangedListener?.invoke(targetX, params.y)
    }
}
