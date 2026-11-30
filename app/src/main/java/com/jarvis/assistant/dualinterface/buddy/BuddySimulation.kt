package com.jarvis.assistant.dualinterface.buddy

import kotlin.math.*

/**
 * ZARA AI Living Buddy 2.0 — Physical Simulation World
 *
 * Coordinates kinematic positioning, inertia, screen collisions, squash-and-stretch impacts,
 * and secondary spring physics across screen coordinate space.
 */
class BuddySimulation {

    // World screen bounds
    var minX: Float = 0f
    var maxX: Float = 1080f
    var minY: Float = 100f
    var maxY: Float = 2200f

    // Mascot position & velocity in pixels
    var posX: Float = 800f
    var posY: Float = 1000f
    var velX: Float = 0f
    var velY: Float = 0f

    // Spring subsystem
    val springs = BuddySpringSystem()

    // Simulation states
    var isDragging: Boolean = false
    var isFlinging: Boolean = false
    var isHovering: Boolean = true

    // Hover time driver
    private var hoverPhase: Float = 0f

    // Physics tuning
    var restitution: Float = 0.58f // Elastic bounce off screen edges
    var airFriction: Float = 0.94f // Air damping per frame during fling

    // Callbacks
    var onCollisionListener: ((edge: ScreenEdge) -> Unit)? = null
    var onPositionChangedListener: ((x: Float, y: Float) -> Unit)? = null

    enum class ScreenEdge { LEFT, RIGHT, TOP, BOTTOM }

    fun setScreenBounds(width: Int, height: Int, mascotSizePx: Int, statusBarHeight: Int = 120, navBarHeight: Int = 160) {
        minX = 16f
        maxX = (width - mascotSizePx - 16).coerceAtLeast(minX.toInt()).toFloat()
        minY = statusBarHeight.toFloat() + 20f
        maxY = (height - mascotSizePx - navBarHeight).coerceAtLeast(minY.toInt()).toFloat()

        posX = posX.coerceIn(minX, maxX)
        posY = posY.coerceIn(minY, maxY)
    }

    /**
     * Advances the physical world by [dtSeconds].
     */
    fun update(dtSeconds: Float) {
        val dt = min(dtSeconds, 0.033f)

        if (isFlinging) {
            // Apply inertial momentum & friction
            posX += velX * dt
            posY += velY * dt

            velX *= airFriction
            velY *= airFriction

            // Boundary collisions
            checkEdgeCollisions()

            // Directional tilt reacting to velocity
            springs.bodyTilt.target = (-velX * 0.022f).coerceIn(-28f, 28f)

            // Antenna lag reacting to acceleration/velocity
            springs.antennaLag.targetX = (-velX * 0.015f).coerceIn(-35f, 35f)
            springs.antennaLag.targetY = (-velY * 0.012f).coerceIn(-25f, 25f)

            // Fling settlement threshold
            if (abs(velX) < 40f && abs(velY) < 40f) {
                isFlinging = false
                velX = 0f
                velY = 0f
                isHovering = true
                springs.bodyTilt.target = 0f
                springs.antennaLag.snapTo(0f, 0f)
                springs.squashStretch.perturb(0.2f) // Gentle settle bounce
            }
        } else if (isDragging) {
            // Tilts towards movement
            springs.bodyTilt.target = (-velX * 0.028f).coerceIn(-32f, 32f)
            springs.antennaLag.targetX = (-velX * 0.020f).coerceIn(-40f, 40f)
            springs.antennaLag.targetY = (-velY * 0.016f).coerceIn(-30f, 30f)
            springs.feetSpring.target = 1.0f // Tuck feet during drag
        } else if (isHovering) {
            // Gentle sinusoidal hover buoyancy
            hoverPhase = (hoverPhase + dt * 2.2f) % (2f * PI.toFloat())
            val hoverY = sin(hoverPhase) * 7.5f
            springs.hoverSpring.target = hoverY
            springs.feetSpring.target = 0f
            springs.bodyTilt.target = 0f
            springs.antennaLag.targetX = sin(hoverPhase * 1.5f) * 4f
        }

        // Update all independent spring equations
        springs.updateAll(dt)
        onPositionChangedListener?.invoke(posX, posY)
    }

    private fun checkEdgeCollisions() {
        // Left Edge Collision
        if (posX <= minX) {
            posX = minX
            velX = -velX * restitution
            springs.squashStretch.perturb(-0.38f) // Horizontal impact squash
            springs.bodyTilt.perturb(14f)
            onCollisionListener?.invoke(ScreenEdge.LEFT)
        }
        // Right Edge Collision
        else if (posX >= maxX) {
            posX = maxX
            velX = -velX * restitution
            springs.squashStretch.perturb(-0.38f) // Horizontal impact squash
            springs.bodyTilt.perturb(-14f)
            onCollisionListener?.invoke(ScreenEdge.RIGHT)
        }

        // Top Edge Collision
        if (posY <= minY) {
            posY = minY
            velY = -velY * restitution
            springs.squashStretch.perturb(-0.42f)
            onCollisionListener?.invoke(ScreenEdge.TOP)
        }
        // Bottom Edge Collision
        else if (posY >= maxY) {
            posY = maxY
            velY = -velY * restitution
            springs.squashStretch.perturb(-0.45f) // Vertical landing squash
            onCollisionListener?.invoke(ScreenEdge.BOTTOM)
        }
    }

    fun applyImpulse(vx: Float, vy: Float) {
        velX += vx
        velY += vy
        isFlinging = true
        isHovering = false
    }

    fun performJump() {
        springs.squashStretch.value = 0.72f // Squash before launch
        springs.squashStretch.perturb(0.85f) // Spring up into stretch
        springs.hoverSpring.perturb(-320f)
        springs.handsSpring.perturb(45f)
        springs.antennaLag.perturb(0f, -60f)
    }

    fun snapToNearestEdge(): Float {
        val midX = (minX + maxX) / 2f
        val targetX = if (posX < midX) minX else maxX
        posX = targetX
        velX = 0f
        velY = 0f
        isFlinging = false
        isHovering = true
        springs.squashStretch.perturb(0.18f)
        return targetX
    }

    /**
     * Dynamic ground shadow scaling: expands and darkens when near ground/hover low point.
     */
    fun calculateShadowScale(): Float {
        val hoverOffset = springs.hoverSpring.value
        return (1.0f - (hoverOffset / 28f)).coerceIn(0.65f, 1.25f)
    }

    fun calculateShadowAlpha(): Float {
        val hoverOffset = springs.hoverSpring.value
        return (0.35f - (hoverOffset / 60f)).coerceIn(0.15f, 0.45f)
    }
}
