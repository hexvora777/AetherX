package com.jarvis.assistant.dualinterface.buddy

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * ZARA AI Living Buddy 2.0 — Damped Spring Physics System
 *
 * Implements second-order harmonic oscillator dynamics with configurable stiffness,
 * damping ratios, and numerical clamping to guarantee 100% stability.
 */
class DampedSpring(
    var stiffness: Float = 240f,
    var dampingRatio: Float = 0.72f,
    var mass: Float = 1.0f,
    var value: Float = 0f,
    var target: Float = 0f
) {
    var velocity: Float = 0f

    /**
     * Advances the spring simulation by [dtSeconds] using semi-implicit Euler integration.
     * Automatically clamps delta time to 33ms to prevent numerical explosion.
     */
    fun update(dtSeconds: Float): Float {
        val dt = min(dtSeconds, 0.033f)
        if (dt <= 0f) return value

        // Critical damping coefficient: c = 2 * dampingRatio * sqrt(k * m)
        val damping = 2f * dampingRatio * sqrt(stiffness * mass)
        val displacement = value - target
        val force = -stiffness * displacement - damping * velocity
        val acceleration = force / mass

        velocity += acceleration * dt
        value += velocity * dt

        // Settle near zero to avoid micro-jitter
        if (abs(displacement) < 0.001f && abs(velocity) < 0.001f) {
            value = target
            velocity = 0f
        }

        return value
    }

    fun snapTo(newTarget: Float) {
        target = newTarget
        value = newTarget
        velocity = 0f
    }

    fun perturb(deltaVelocity: Float) {
        velocity += deltaVelocity
    }

    fun isAtRest(threshold: Float = 0.005f): Boolean {
        return abs(value - target) < threshold && abs(velocity) < threshold
    }
}

/**
 * 2D vector spring for coordinates (e.g., antenna star displacement, body translation).
 */
class DampedSpring2D(
    stiffness: Float = 200f,
    dampingRatio: Float = 0.75f,
    mass: Float = 1.0f
) {
    val xSpring = DampedSpring(stiffness, dampingRatio, mass)
    val ySpring = DampedSpring(stiffness, dampingRatio, mass)

    var x: Float
        get() = xSpring.value
        set(v) { xSpring.value = v }

    var y: Float
        get() = ySpring.value
        set(v) { ySpring.value = v }

    var targetX: Float
        get() = xSpring.target
        set(v) { xSpring.target = v }

    var targetY: Float
        get() = ySpring.target
        set(v) { ySpring.target = v }

    fun update(dtSeconds: Float) {
        xSpring.update(dtSeconds)
        ySpring.update(dtSeconds)
    }

    fun snapTo(targetX: Float, targetY: Float) {
        xSpring.snapTo(targetX)
        ySpring.snapTo(targetY)
    }

    fun perturb(vx: Float, vy: Float) {
        xSpring.perturb(vx)
        ySpring.perturb(vy)
    }

    fun isAtRest(): Boolean = xSpring.isAtRest() && ySpring.isAtRest()
}

/**
 * Container holding all independent spring systems for the Living Buddy mascot.
 */
class BuddySpringSystem {
    // 1. Squash & Stretch on Y-axis (1.0 = resting, > 1.0 = stretched, < 1.0 = squashed)
    val squashStretch = DampedSpring(stiffness = 320f, dampingRatio = 0.68f, value = 1.0f, target = 1.0f)

    // 2. Body rotational tilt in degrees (-30° to +30° reacting to horizontal movement)
    val bodyTilt = DampedSpring(stiffness = 220f, dampingRatio = 0.74f, value = 0f, target = 0f)

    // 3. Antenna tip & Glowing Star lag (2D spring tracking head movement with secondary bounce)
    val antennaLag = DampedSpring2D(stiffness = 180f, dampingRatio = 0.62f)

    // 4. Hands oscillation & flapping spring
    val handsSpring = DampedSpring(stiffness = 260f, dampingRatio = 0.70f, value = 0f, target = 0f)

    // 5. Feet bounce spring
    val feetSpring = DampedSpring(stiffness = 280f, dampingRatio = 0.72f, value = 0f, target = 0f)

    // 6. Buoyancy hover offset
    val hoverSpring = DampedSpring(stiffness = 120f, dampingRatio = 0.85f, value = 0f, target = 0f)

    // 7. Head secondary bobbing
    val headBob = DampedSpring(stiffness = 250f, dampingRatio = 0.75f, value = 0f, target = 0f)

    fun updateAll(dtSeconds: Float) {
        squashStretch.update(dtSeconds)
        bodyTilt.update(dtSeconds)
        antennaLag.update(dtSeconds)
        handsSpring.update(dtSeconds)
        feetSpring.update(dtSeconds)
        hoverSpring.update(dtSeconds)
        headBob.update(dtSeconds)
    }

    fun isAllAtRest(): Boolean {
        return squashStretch.isAtRest() &&
                bodyTilt.isAtRest() &&
                antennaLag.isAtRest() &&
                handsSpring.isAtRest() &&
                feetSpring.isAtRest() &&
                hoverSpring.isAtRest() &&
                headBob.isAtRest()
    }
}
