package com.jarvis.assistant.dualinterface.buddy

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jarvis.assistant.background.JarvisConversationService
import com.jarvis.assistant.data.model.ConversationState
import com.jarvis.assistant.dualinterface.InterfaceSettingsManager
import com.jarvis.assistant.ui.home.MainActivity
import com.jarvis.assistant.ui.settings.DualInterfaceSettingsActivity
import kotlin.math.min

/**
 * ZARA AI Living Buddy 2.0 — Master Floating Mascot Component
 *
 * Unifies:
 * - Native vector art rendering ([BuddyArt])
 * - Second-order damped spring physics ([BuddySpringSystem] & [BuddySimulation])
 * - Zero-allocation particle effects ([BuddyParticleEngine])
 * - 13-state reactive emotion state machine ([BuddyStateMachine])
 * - Multi-gesture touch engine ([BuddyGestureController])
 * - 3-tier battery optimizer ([BuddyLifecycleManager])
 * - Lightweight animated speech bubbles
 * - Jetpack Compose Canvas integration ([LivingBuddyCanvas])
 */
class LivingBuddyView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    val art = BuddyArt()
    val simulation = BuddySimulation()
    val particles = BuddyParticleEngine()
    val stateMachine = BuddyStateMachine()
    val gestureController = BuddyGestureController(context, simulation, stateMachine, particles)
    val lifecycleManager = BuddyLifecycleManager(context, stateMachine, simulation, art)

    private val settings = InterfaceSettingsManager(context)
    private val mainHandler = Handler(Looper.getMainLooper())

    var currentState: com.jarvis.assistant.dualinterface.BuddyState
        get() = when (stateMachine.currentState) {
            BuddyStateMachine.State.NORMAL -> com.jarvis.assistant.dualinterface.BuddyState.IDLE
            BuddyStateMachine.State.LISTENING -> com.jarvis.assistant.dualinterface.BuddyState.LISTENING
            BuddyStateMachine.State.THINKING -> com.jarvis.assistant.dualinterface.BuddyState.THINKING
            BuddyStateMachine.State.SPEAKING -> com.jarvis.assistant.dualinterface.BuddyState.SPEAKING
            BuddyStateMachine.State.HAPPY, BuddyStateMachine.State.EXCITED -> com.jarvis.assistant.dualinterface.BuddyState.HAPPY
            BuddyStateMachine.State.CURIOUS -> com.jarvis.assistant.dualinterface.BuddyState.CURIOUS
            BuddyStateMachine.State.ERROR -> com.jarvis.assistant.dualinterface.BuddyState.ERROR
            BuddyStateMachine.State.SLEEPY, BuddyStateMachine.State.SLEEPING -> com.jarvis.assistant.dualinterface.BuddyState.SLEEPING
            else -> com.jarvis.assistant.dualinterface.BuddyState.IDLE
        }
        set(value) {
            val buddyState = when (value) {
                com.jarvis.assistant.dualinterface.BuddyState.IDLE -> BuddyStateMachine.State.NORMAL
                com.jarvis.assistant.dualinterface.BuddyState.LISTENING -> BuddyStateMachine.State.LISTENING
                com.jarvis.assistant.dualinterface.BuddyState.THINKING -> BuddyStateMachine.State.THINKING
                com.jarvis.assistant.dualinterface.BuddyState.SPEAKING -> BuddyStateMachine.State.SPEAKING
                com.jarvis.assistant.dualinterface.BuddyState.HAPPY -> BuddyStateMachine.State.HAPPY
                com.jarvis.assistant.dualinterface.BuddyState.CURIOUS -> BuddyStateMachine.State.CURIOUS
                com.jarvis.assistant.dualinterface.BuddyState.ERROR -> BuddyStateMachine.State.ERROR
                com.jarvis.assistant.dualinterface.BuddyState.TASK_PROGRESS -> BuddyStateMachine.State.THINKING
                com.jarvis.assistant.dualinterface.BuddyState.SLEEPING -> BuddyStateMachine.State.SLEEPING
            }
            stateMachine.transitionTo(buddyState)
            startRenderLoop()
            invalidate()
        }

    var audioLevel: Float
        get() = art.audioLevel
        set(value) {
            art.audioLevel = value.coerceIn(0f, 1f)
            if (stateMachine.currentState == BuddyStateMachine.State.SPEAKING) {
                invalidate()
            }
        }

    var character: com.jarvis.assistant.dualinterface.BuddyCharacter = com.jarvis.assistant.dualinterface.BuddyCharacter.AETHERIA
        set(value) {
            field = value
            invalidate()
        }

    var isBatterySaverActive: Boolean = false
        set(value) {
            field = value
            if (value) {
                stateMachine.setPowerMode(BuddyStateMachine.PowerMode.IDLE)
            } else {
                stateMachine.setPowerMode(BuddyStateMachine.PowerMode.ACTIVE)
            }
        }

    var taskProgressPercent: Int = 0
    var animationIntensity: String = "full"

    // Speech Bubble properties
    var speechBubbleText: String? = null
        private set
    private var speechBubbleEndTime: Long = 0L
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5F3FF")
        style = Paint.Style.FILL
    }
    private val bubbleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7C3AED")
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val bubbleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E1B4B")
        textSize = 28f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val bubbleRect = RectF()
    private val bubblePath = Path()

    // Animation Loop
    private var lastFrameTime = SystemClock.uptimeMillis()
    private var isLoopRunning = false

    private val frameAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 16L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = SystemClock.uptimeMillis()
            val dt = (now - lastFrameTime) / 1000f
            lastFrameTime = now

            stepSimulation(dt)
            invalidate()
        }
    }

    init {
        setupListeners()
    }

    private fun setupListeners() {
        // Screen bounds & WindowManager synchronization
        simulation.onPositionChangedListener = { x, y ->
            updateOverlayPosition(x.toInt(), y.toInt())
        }

        simulation.onCollisionListener = { _ ->
            performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
        }

        gestureController.onHapticFeedbackRequested = { feedbackType ->
            performHapticFeedback(feedbackType)
        }

        gestureController.onSingleTapListener = {
            lifecycleManager.recordInteraction()
            // Random cute Tamil greeting speech bubble
            val greetings = listOf(
                "Hehe! என்னை கூப்பிட்டீங்களா? 💜",
                "Hi! நான் இங்கே இருக்கேன்!",
                "சூப்பர்! Let's go! ✨",
                "என்ன செய்யலாம்?"
            )
            showSpeechBubble(greetings.random(), durationMs = 3200L)
        }

        gestureController.onDoubleTapListener = {
            lifecycleManager.recordInteraction()
            showSpeechBubble("நான் கேட்கிறேன்... சொல்லுங்க! 🎙️", durationMs = 3000L)
            activateZaraVoiceConversation()
        }

        gestureController.onLongPressListener = {
            lifecycleManager.recordInteraction()
            showQuickActionMenu()
        }

        stateMachine.onPowerModeChangedListener = { mode ->
            when (mode) {
                BuddyStateMachine.PowerMode.DEEP_REST -> {
                    pauseRenderLoop()
                }
                BuddyStateMachine.PowerMode.ACTIVE, BuddyStateMachine.PowerMode.IDLE -> {
                    startRenderLoop()
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startRenderLoop()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pauseRenderLoop()
        lifecycleManager.cleanup()
    }

    fun startRenderLoop() {
        if (!isLoopRunning) {
            isLoopRunning = true
            lastFrameTime = SystemClock.uptimeMillis()
            frameAnimator.start()
        }
    }

    fun pauseRenderLoop() {
        if (isLoopRunning) {
            isLoopRunning = false
            frameAnimator.cancel()
        }
    }

    private fun stepSimulation(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0.001f, 0.033f)

        stateMachine.update()
        lifecycleManager.update(dt)
        simulation.update(dt)
        particles.update(dt)

        // Dismiss speech bubble if expired
        if (speechBubbleText != null && SystemClock.uptimeMillis() > speechBubbleEndTime) {
            speechBubbleText = null
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val cx = width / 2f
        val cy = height / 2f
        val baseSizePx = min(width, height) * 0.72f

        // 1. Draw Mascot Art with Springs & Expressions
        art.drawMascot(
            canvas = canvas,
            cx = cx,
            cy = cy,
            baseSizePx = baseSizePx,
            springs = simulation.springs,
            state = stateMachine.currentState
        )

        // 2. Draw Vector Particles (Stars, Sparkles, Hearts, Zzz, Anger marks)
        particles.draw(canvas)

        // 3. Draw Speech Bubble
        drawSpeechBubble(canvas, cx, cy - baseSizePx * 0.65f)
    }

    private fun drawSpeechBubble(canvas: Canvas, cx: Float, topY: Float) {
        val text = speechBubbleText ?: return

        val textWidth = bubbleTextPaint.measureText(text)
        val padX = 26f
        val padY = 16f
        val bW = textWidth + padX * 2f
        val bH = 50f
        val bY = topY - bH - 12f

        bubbleRect.set(cx - bW / 2f, bY - bH / 2f, cx + bW / 2f, bY + bH / 2f)

        // Draw bubble body
        canvas.drawRoundRect(bubbleRect, 22f, 22f, bubblePaint)
        canvas.drawRoundRect(bubbleRect, 22f, 22f, bubbleStrokePaint)

        // Draw bubble tail
        bubblePath.reset()
        bubblePath.moveTo(cx - 10f, bY + bH / 2f - 2f)
        bubblePath.lineTo(cx, bY + bH / 2f + 10f)
        bubblePath.lineTo(cx + 10f, bY + bH / 2f - 2f)
        bubblePath.close()
        canvas.drawPath(bubblePath, bubblePaint)
        canvas.drawPath(bubblePath, bubbleStrokePaint)

        // Draw text
        canvas.drawText(text, cx, bY + 9f, bubbleTextPaint)
    }

    fun showSpeechBubble(text: String, durationMs: Long = 3200L) {
        speechBubbleText = text
        speechBubbleEndTime = SystemClock.uptimeMillis() + durationMs
        startRenderLoop()
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        return gestureController.onTouchEvent(event, this)
    }

    private fun updateOverlayPosition(x: Int, y: Int) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val params = layoutParams as? WindowManager.LayoutParams ?: return
        params.x = x
        params.y = y
        try {
            wm.updateViewLayout(this, params)
        } catch (_: Exception) {}
    }

    private fun activateZaraVoiceConversation() {
        val intent = Intent(context, JarvisConversationService::class.java).apply {
            action = JarvisConversationService.ACTION_START_CONVERSATION
        }
        androidx.core.content.ContextCompat.startForegroundService(context, intent)
    }

    private fun showQuickActionMenu() {
        val items = arrayOf(
            "💃 Dance (Playful Animation)",
            "😴 Sleep (Take a Nap)",
            "🎙️ Talk to ZARA (Voice Chat)",
            "🙈 Hide Buddy (Temporary)",
            "⚙️ Dual Interface Settings",
            "🚀 Open ZARA App"
        )

        MaterialAlertDialogBuilder(context)
            .setTitle("ZARA Living Buddy")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        // Dance
                        stateMachine.transitionTo(BuddyStateMachine.State.EXCITED, durationMs = 4500L)
                        simulation.springs.bodyTilt.perturb(35f)
                        simulation.springs.hoverSpring.perturb(-240f)
                        particles.emitStars(simulation.posX + 40f, simulation.posY, count = 16)
                    }
                    1 -> {
                        // Sleep
                        stateMachine.transitionTo(BuddyStateMachine.State.SLEEPING)
                        stateMachine.setPowerMode(BuddyStateMachine.PowerMode.DEEP_REST)
                        showSpeechBubble("நான் கொஞ்சம் தூங்கட்டுமா? 💤", durationMs = 3000L)
                    }
                    2 -> {
                        activateZaraVoiceConversation()
                    }
                    3 -> {
                        // Hide Buddy
                        settings.buddyIsHiddenByUser = true
                        val controller = com.jarvis.assistant.dualinterface.LivingBuddyController.getInstance(context)
                        controller.hideBuddy()
                        Toast.makeText(context, "ZARA Buddy மறைக்கப்பட்டது.", Toast.LENGTH_SHORT).show()
                    }
                    4 -> {
                        val intent = Intent(context, DualInterfaceSettingsActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(intent)
                    }
                    5 -> {
                        val intent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        context.startActivity(intent)
                    }
                }
            }
            .show()
    }
}

/**
 * Jetpack Compose Canvas Composable for Living Buddy 2.0.
 *
 * Embeds the identical mathematical vector geometry mascot within Compose layouts.
 */
@Composable
fun LivingBuddyCanvas(
    modifier: Modifier = Modifier,
    state: BuddyStateMachine.State = BuddyStateMachine.State.NORMAL,
    audioLevel: Float = 0f
) {
    val art = rememberBuddyArt()
    val springs = rememberBuddySprings()

    Canvas(modifier = modifier) {
        art.audioLevel = audioLevel
        drawIntoCanvas { composeCanvas ->
            val nativeCanvas = composeCanvas.nativeCanvas
            art.drawMascot(
                canvas = nativeCanvas,
                cx = size.width / 2f,
                cy = size.height / 2f,
                baseSizePx = min(size.width, size.height) * 0.85f,
                springs = springs,
                state = state
            )
        }
    }
}

private val cachedArt = BuddyArt()
private val cachedSprings = BuddySpringSystem()

private fun rememberBuddyArt(): BuddyArt = cachedArt
private fun rememberBuddySprings(): BuddySpringSystem = cachedSprings
