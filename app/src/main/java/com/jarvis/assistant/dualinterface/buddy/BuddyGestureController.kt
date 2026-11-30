package com.jarvis.assistant.dualinterface.buddy

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * ZARA AI Living Buddy 2.0 — Interactive Gesture & Physics Controller
 *
 * Implements precision touch handling:
 * - Single Tap: Jump & happy speech bubble
 * - Double Tap: Immediate ZARA voice conversation activation (zero mic duplication)
 * - Drag: Natural spring tracking & gaze redirection
 * - Fling: Kinetic momentum & boundary bouncing
 * - Shake: Direction reversal detector triggering Dizzy mode
 * - Rapid Tap: Triggers Angry pout
 * - Long Press: Quick Action Menu
 */
class BuddyGestureController(
    private val context: Context,
    private val simulation: BuddySimulation,
    private val stateMachine: BuddyStateMachine,
    private val particles: BuddyParticleEngine
) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())
    private var velocityTracker: VelocityTracker? = null

    // Touch tracking coordinates
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var isDragging = false
    private var longPressTriggered = false

    // Tap timing & gesture disambiguation
    private var lastTapTime = 0L
    private var tapCountInWindow = 0
    private var tapWindowStartTime = 0L

    // Shake Detection
    private var lastVelocitySignX = 0
    private var directionReversalCount = 0
    private var lastReversalTime = 0L

    // Callbacks
    var onSingleTapListener: (() -> Unit)? = null
    var onDoubleTapListener: (() -> Unit)? = null
    var onLongPressListener: (() -> Unit)? = null
    var onFlingListener: ((vx: Float, vy: Float) -> Unit)? = null
    var onHapticFeedbackRequested: ((type: Int) -> Unit)? = null

    private val longPressRunnable = Runnable {
        if (!isDragging) {
            longPressTriggered = true
            onHapticFeedbackRequested?.invoke(HapticFeedbackConstants.LONG_PRESS)
            onLongPressListener?.invoke()
        }
    }

    private val singleTapConfirmRunnable = Runnable {
        if (lastTapTime != 0L) {
            lastTapTime = 0L
            performSingleTapAction()
        }
    }

    fun onTouchEvent(event: MotionEvent, hostView: View): Boolean {
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain()
        }
        velocityTracker?.addMovement(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                lastTouchX = event.rawX
                lastTouchY = event.rawY

                isDragging = false
                longPressTriggered = false
                directionReversalCount = 0
                lastVelocitySignX = 0

                // Wake state machine to active
                stateMachine.setPowerMode(BuddyStateMachine.PowerMode.ACTIVE)

                // Cancel flinging on touch down
                simulation.isFlinging = false
                simulation.velX = 0f
                simulation.velY = 0f

                handler.postDelayed(longPressRunnable, 480L)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - lastTouchX
                val dy = event.rawY - lastTouchY
                val totalDist = sqrt((event.rawX - initialTouchX) * (event.rawX - initialTouchX) +
                        (event.rawY - initialTouchY) * (event.rawY - initialTouchY))

                if (!isDragging && totalDist > touchSlop) {
                    isDragging = true
                    simulation.isDragging = true
                    simulation.isHovering = false
                    handler.removeCallbacks(longPressRunnable)
                    handler.removeCallbacks(singleTapConfirmRunnable)
                    lastTapTime = 0L
                }

                if (isDragging) {
                    simulation.posX = (simulation.posX + dx).coerceIn(simulation.minX, simulation.maxX)
                    simulation.posY = (simulation.posY + dy).coerceIn(simulation.minY, simulation.maxY)

                    simulation.velX = dx * 40f
                    simulation.velY = dy * 40f

                    // Shake Detection (rapid reversals in dx)
                    detectShake(dx)
                }

                lastTouchX = event.rawX
                lastTouchY = event.rawY
                return true
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)

                if (longPressTriggered) {
                    return true
                }

                if (isDragging) {
                    isDragging = false
                    simulation.isDragging = false

                    // Compute release velocity
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.xVelocity ?: 0f
                    val vy = velocityTracker?.yVelocity ?: 0f
                    val speed = sqrt(vx * vx + vy * vy)

                    // If shaken vigorously -> trigger Dizzy state
                    if (directionReversalCount >= 3) {
                        triggerDizzyMode(hostView)
                    } else if (speed > 1100f) {
                        // Fling with kinetic momentum
                        simulation.applyImpulse(vx * 0.85f, vy * 0.85f)
                        onHapticFeedbackRequested?.invoke(HapticFeedbackConstants.KEYBOARD_TAP)
                        onFlingListener?.invoke(vx, vy)
                    } else {
                        // Gentle snap to nearest edge
                        simulation.snapToNearestEdge()
                    }

                    recycleVelocityTracker()
                    return true
                } else {
                    // Tap handling & Double-Tap disambiguation
                    val now = SystemClock.uptimeMillis()

                    // Rapid Tap Check (> 5 taps in 2.5s triggers Angry)
                    if (now - tapWindowStartTime > 2500L) {
                        tapWindowStartTime = now
                        tapCountInWindow = 1
                    } else {
                        tapCountInWindow++
                        if (tapCountInWindow >= 6) {
                            triggerAngryMode(hostView)
                            tapCountInWindow = 0
                            return true
                        }
                    }

                    if (now - lastTapTime < 320L) {
                        // Double Tap Confirmed!
                        handler.removeCallbacks(singleTapConfirmRunnable)
                        lastTapTime = 0L
                        performDoubleTapAction(hostView)
                    } else {
                        // Single Tap Candidate
                        lastTapTime = now
                        handler.postDelayed(singleTapConfirmRunnable, 330L)
                    }

                    recycleVelocityTracker()
                    return true
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                handler.removeCallbacks(singleTapConfirmRunnable)
                isDragging = false
                simulation.isDragging = false
                recycleVelocityTracker()
                return true
            }
        }
        return false
    }

    private fun detectShake(dx: Float) {
        if (abs(dx) > 16f) {
            val sign = if (dx > 0) 1 else -1
            if (lastVelocitySignX != 0 && sign != lastVelocitySignX) {
                val now = SystemClock.uptimeMillis()
                if (now - lastReversalTime < 450L) {
                    directionReversalCount++
                } else {
                    directionReversalCount = 1
                }
                lastReversalTime = now
            }
            lastVelocitySignX = sign
        }
    }

    private fun triggerDizzyMode(hostView: View) {
        directionReversalCount = 0
        stateMachine.transitionTo(BuddyStateMachine.State.DIZZY, durationMs = 3500L)
        simulation.springs.bodyTilt.perturb(35f)
        onHapticFeedbackRequested?.invoke(HapticFeedbackConstants.LONG_PRESS)
        particles.emitStars(simulation.posX + 40f, simulation.posY - 10f, count = 12)
    }

    private fun triggerAngryMode(hostView: View) {
        stateMachine.transitionTo(BuddyStateMachine.State.ANGRY, durationMs = 3000L)
        particles.emitAngerMark(simulation.posX + 30f, simulation.posY - 20f)
        onHapticFeedbackRequested?.invoke(HapticFeedbackConstants.REJECT)
    }

    private fun performSingleTapAction() {
        simulation.performJump()
        stateMachine.transitionTo(BuddyStateMachine.State.HAPPY, durationMs = 1800L)
        particles.emitStars(simulation.posX + 40f, simulation.posY, count = 7)
        onHapticFeedbackRequested?.invoke(HapticFeedbackConstants.KEYBOARD_TAP)
        onSingleTapListener?.invoke()
    }

    private fun performDoubleTapAction(hostView: View) {
        simulation.performJump()
        stateMachine.transitionTo(BuddyStateMachine.State.EXCITED, durationMs = 2400L)
        particles.emitStars(simulation.posX + 40f, simulation.posY - 20f, count = 14)
        onHapticFeedbackRequested?.invoke(HapticFeedbackConstants.CONFIRM)
        onDoubleTapListener?.invoke()
    }

    private fun recycleVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
