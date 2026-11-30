package com.jarvis.assistant.dualinterface.buddy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import kotlin.math.sin

/**
 * ZARA AI Living Buddy 2.0 — Autonomous Behaviour & Battery Optimization Engine
 *
 * Coordinates:
 * - Natural autonomous behaviors (blinking, double-blinking, looking around, random hops, cute waving).
 * - 3-stage battery management: ACTIVE (0-15s) -> IDLE (15-50s) -> DEEP REST (50s+, 0 continuous rendering).
 * - Automatic suspension on Screen Off and immediate resume on Screen On / Touch.
 */
class BuddyLifecycleManager(
    private val context: Context,
    private val stateMachine: BuddyStateMachine,
    private val simulation: BuddySimulation,
    private val art: BuddyArt
) {

    var isAutonomousEnabled: Boolean = true
    var isBatterySaverMode: Boolean = false

    private var lastUserInteractionTime = SystemClock.uptimeMillis()

    // Blinking schedule
    private var nextBlinkTime = 0L
    private var isBlinking = false
    private var blinkProgress = 0f

    // Gaze wander schedule
    private var nextGazeWanderTime = 0L
    private var targetGazeX = 0f
    private var targetGazeY = 0f

    // Autonomous action schedule (small hop, wave, yawn)
    private var nextAutonomousActionTime = 0L

    // Screen State Receiver
    private var isScreenOn = true
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    stateMachine.setPowerMode(BuddyStateMachine.PowerMode.DEEP_REST)
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    recordInteraction()
                    stateMachine.setPowerMode(BuddyStateMachine.PowerMode.IDLE)
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        context.registerReceiver(screenReceiver, filter)

        val now = SystemClock.uptimeMillis()
        nextBlinkTime = now + 2500L
        nextGazeWanderTime = now + 4000L
        nextAutonomousActionTime = now + 12000L
    }

    fun recordInteraction() {
        lastUserInteractionTime = SystemClock.uptimeMillis()
        stateMachine.setPowerMode(BuddyStateMachine.PowerMode.ACTIVE)
    }

    /**
     * Updates autonomous behaviors and evaluates power management thresholds.
     */
    fun update(dtSeconds: Float) {
        if (!isScreenOn) return

        val now = SystemClock.uptimeMillis()
        val idleDuration = now - lastUserInteractionTime

        // 1. Power State Threshold Transitions
        if (!stateMachine.isInteractionActive()) {
            if (idleDuration > 50000L) { // 50 seconds idle -> DEEP REST
                if (stateMachine.powerMode != BuddyStateMachine.PowerMode.DEEP_REST) {
                    stateMachine.transitionTo(BuddyStateMachine.State.SLEEPING)
                    stateMachine.setPowerMode(BuddyStateMachine.PowerMode.DEEP_REST)
                }
            } else if (idleDuration > 15000L) { // 15 seconds idle -> IDLE
                if (stateMachine.powerMode == BuddyStateMachine.PowerMode.ACTIVE) {
                    stateMachine.setPowerMode(BuddyStateMachine.PowerMode.IDLE)
                }
            }
        }

        // 2. Natural Blinking Animation
        if (stateMachine.currentState != BuddyStateMachine.State.SLEEPING) {
            if (now >= nextBlinkTime && !isBlinking) {
                isBlinking = true
                blinkProgress = 0f
            }

            if (isBlinking) {
                blinkProgress += dtSeconds * 7.5f // Fast natural blink ~130ms
                if (blinkProgress >= 1f) {
                    isBlinking = false
                    blinkProgress = 0f
                    art.blinkPhase = 0f

                    // 20% chance of cute double blink
                    val isDoubleBlink = Math.random() < 0.20
                    nextBlinkTime = if (isDoubleBlink) {
                        now + 180L
                    } else {
                        now + (2200L + (Math.random() * 3200L).toLong())
                    }
                } else {
                    art.blinkPhase = sin(blinkProgress * Math.PI.toFloat())
                }
            }
        }

        // 3. Autonomous Gaze Wandering (Looking left, right, user)
        if (isAutonomousEnabled && stateMachine.powerMode != BuddyStateMachine.PowerMode.DEEP_REST) {
            if (now >= nextGazeWanderTime) {
                nextGazeWanderTime = now + (3500L + (Math.random() * 4500L).toLong())
                targetGazeX = (-5f + (Math.random() * 10f).toFloat())
                targetGazeY = (-3f + (Math.random() * 6f).toFloat())
            }

            // Smoothly interpolate gaze
            art.gazeOffsetX += (targetGazeX - art.gazeOffsetX) * 0.12f
            art.gazeOffsetY += (targetGazeY - art.gazeOffsetY) * 0.12f

            // 4. Autonomous Cute Actions (Small hop, yawn, curiosity tilt)
            if (now >= nextAutonomousActionTime && stateMachine.currentState == BuddyStateMachine.State.NORMAL) {
                nextAutonomousActionTime = now + (18000L + (Math.random() * 25000L).toLong())
                performRandomAutonomousAction()
            }
        }
    }

    private fun performRandomAutonomousAction() {
        val dice = Math.random()
        when {
            dice < 0.40 -> {
                // Gentle Small Hop
                simulation.springs.hoverSpring.perturb(-120f)
                simulation.springs.handsSpring.perturb(30f)
            }
            dice < 0.70 -> {
                // Cute Head Tilt
                simulation.springs.bodyTilt.perturb(-12f + (Math.random() * 24f).toFloat())
            }
            else -> {
                // Little Yawn if getting sleepy
                stateMachine.transitionTo(BuddyStateMachine.State.SLEEPY, durationMs = 2800L)
            }
        }
    }

    fun cleanup() {
        try {
            context.unregisterReceiver(screenReceiver)
        } catch (_: Exception) {}
    }
}
