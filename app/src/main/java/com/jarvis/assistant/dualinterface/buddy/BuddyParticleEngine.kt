package com.jarvis.assistant.dualinterface.buddy

import android.graphics.*
import kotlin.math.*

/**
 * ZARA AI Living Buddy 2.0 — Zero-Allocation Vector Particle Engine
 *
 * Simulates and renders vector stars, sparkles, floating hearts, sleepy Zzz, and voice waves.
 * Employs a preallocated static object pool so that ZERO heap allocations occur inside the render loop.
 */
class BuddyParticleEngine(private val maxParticles: Int = 40) {

    enum class ParticleType {
        STAR, SPARKLE, ORBIT_STAR, VOICE_WAVE, ZZZ, HEART, SWEAT_DROP, ANGER_MARK
    }

    class Particle {
        var active: Boolean = false
        var type: ParticleType = ParticleType.STAR
        var x: Float = 0f
        var y: Float = 0f
        var vx: Float = 0f
        var vy: Float = 0f
        var scale: Float = 1.0f
        var alpha: Float = 1.0f
        var rotation: Float = 0f
        var rotSpeed: Float = 0f
        var life: Float = 1.0f
        var maxLife: Float = 1.0f
        var color: Int = Color.YELLOW
        var size: Float = 12f
    }

    private val pool = Array(maxParticles) { Particle() }

    // Preallocated drawing helpers
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPath = Path()
    private val heartPath = Path()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    init {
        buildStarPath()
        buildHeartPath()
    }

    private fun buildStarPath() {
        val rOuter = 10f
        val rInner = 4.2f
        starPath.reset()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) rOuter else rInner
            val angle = (i * 36 - 90) * PI / 180f
            val px = (r * cos(angle)).toFloat()
            val py = (r * sin(angle)).toFloat()
            if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
    }

    private fun buildHeartPath() {
        heartPath.reset()
        heartPath.moveTo(0f, -4f)
        heartPath.cubicTo(-6f, -12f, -14f, -4f, 0f, 10f)
        heartPath.cubicTo(14f, -4f, 6f, -12f, 0f, -4f)
        heartPath.close()
    }

    fun emitStars(cx: Float, cy: Float, count: Int = 8, color: Int = Color.parseColor("#FBBF24")) {
        var spawned = 0
        for (p in pool) {
            if (!p.active) {
                p.active = true
                p.type = ParticleType.STAR
                p.x = cx
                p.y = cy
                val angle = (Math.random() * 2 * PI).toFloat()
                val speed = 80f + (Math.random() * 160f).toFloat()
                p.vx = cos(angle) * speed
                p.vy = sin(angle) * speed - 60f // Upward burst bias
                p.scale = 0.6f + (Math.random() * 0.7f).toFloat()
                p.alpha = 1.0f
                p.rotation = (Math.random() * 360f).toFloat()
                p.rotSpeed = -180f + (Math.random() * 360f).toFloat()
                p.life = 0f
                p.maxLife = 0.65f + (Math.random() * 0.45f).toFloat()
                p.color = color
                p.size = 12f

                spawned++
                if (spawned >= count) break
            }
        }
    }

    fun emitHeart(cx: Float, cy: Float) {
        for (p in pool) {
            if (!p.active) {
                p.active = true
                p.type = ParticleType.HEART
                p.x = cx + (-15f + (Math.random() * 30f).toFloat())
                p.y = cy - 20f
                p.vx = -10f + (Math.random() * 20f).toFloat()
                p.vy = -65f - (Math.random() * 30f).toFloat()
                p.scale = 0.9f
                p.alpha = 1.0f
                p.rotation = -15f + (Math.random() * 30f).toFloat()
                p.rotSpeed = 0f
                p.life = 0f
                p.maxLife = 1.2f
                p.color = Color.parseColor("#EC4899")
                p.size = 14f
                break
            }
        }
    }

    fun emitZzz(cx: Float, cy: Float) {
        for (p in pool) {
            if (!p.active) {
                p.active = true
                p.type = ParticleType.ZZZ
                p.x = cx + 22f
                p.y = cy - 15f
                p.vx = 14f + (Math.random() * 10f).toFloat()
                p.vy = -35f - (Math.random() * 15f).toFloat()
                p.scale = 0.7f
                p.alpha = 1.0f
                p.rotation = 0f
                p.rotSpeed = 0f
                p.life = 0f
                p.maxLife = 1.6f
                p.color = Color.parseColor("#C084FC")
                p.size = 15f
                break
            }
        }
    }

    fun emitVoiceWave(cx: Float, cy: Float, amplitude: Float = 0.5f) {
        for (p in pool) {
            if (!p.active) {
                p.active = true
                p.type = ParticleType.VOICE_WAVE
                p.x = cx
                p.y = cy
                p.vx = 0f
                p.vy = 0f
                p.scale = 0.4f
                p.alpha = 0.85f
                p.rotation = 0f
                p.rotSpeed = 0f
                p.life = 0f
                p.maxLife = 0.75f
                p.color = Color.parseColor("#A855F7")
                p.size = 65f * (0.8f + amplitude * 0.6f)
                break
            }
        }
    }

    fun emitAngerMark(cx: Float, cy: Float) {
        for (p in pool) {
            if (!p.active) {
                p.active = true
                p.type = ParticleType.ANGER_MARK
                p.x = cx + 30f
                p.y = cy - 28f
                p.vx = 0f
                p.vy = -10f
                p.scale = 1.0f
                p.alpha = 1.0f
                p.rotation = 0f
                p.rotSpeed = 0f
                p.life = 0f
                p.maxLife = 0.9f
                p.color = Color.parseColor("#EF4444")
                p.size = 16f
                break
            }
        }
    }

    fun update(dtSeconds: Float) {
        val dt = min(dtSeconds, 0.033f)

        for (p in pool) {
            if (p.active) {
                p.life += dt
                if (p.life >= p.maxLife) {
                    p.active = false
                    continue
                }

                val progress = p.life / p.maxLife
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.rotation += p.rotSpeed * dt

                when (p.type) {
                    ParticleType.STAR -> {
                        p.alpha = 1.0f - progress
                        p.vy += 120f * dt // Gravity
                    }
                    ParticleType.HEART, ParticleType.ZZZ -> {
                        p.alpha = (1.0f - progress).coerceIn(0f, 1f)
                        p.scale += 0.25f * dt
                    }
                    ParticleType.VOICE_WAVE -> {
                        p.alpha = (1.0f - progress) * 0.7f
                        p.scale += 1.4f * dt
                    }
                    ParticleType.ANGER_MARK -> {
                        p.scale = 1.0f + 0.18f * sin(progress * 16f)
                        p.alpha = 1.0f - progress * 0.6f
                    }
                    else -> {
                        p.alpha = 1.0f - progress
                    }
                }
            }
        }
    }

    fun draw(canvas: Canvas) {
        for (p in pool) {
            if (p.active && p.alpha > 0.01f) {
                canvas.save()
                canvas.translate(p.x, p.y)
                canvas.rotate(p.rotation)
                canvas.scale(p.scale, p.scale)

                particlePaint.color = p.color
                particlePaint.alpha = (p.alpha * 255).toInt().coerceIn(0, 255)

                when (p.type) {
                    ParticleType.STAR -> {
                        particlePaint.style = Paint.Style.FILL
                        canvas.drawPath(starPath, particlePaint)
                    }
                    ParticleType.HEART -> {
                        particlePaint.style = Paint.Style.FILL
                        canvas.drawPath(heartPath, particlePaint)
                    }
                    ParticleType.ZZZ -> {
                        textPaint.color = p.color
                        textPaint.alpha = particlePaint.alpha
                        textPaint.textSize = p.size
                        canvas.drawText("Z", 0f, 0f, textPaint)
                    }
                    ParticleType.VOICE_WAVE -> {
                        particlePaint.style = Paint.Style.STROKE
                        particlePaint.strokeWidth = 3f
                        canvas.drawCircle(0f, 0f, p.size, particlePaint)
                    }
                    ParticleType.ANGER_MARK -> {
                        particlePaint.style = Paint.Style.STROKE
                        particlePaint.strokeWidth = 3.5f
                        particlePaint.strokeCap = Paint.Cap.ROUND
                        val s = p.size * 0.5f
                        canvas.drawLine(-s, -s * 0.3f, s, -s * 0.3f, particlePaint)
                        canvas.drawLine(-s, s * 0.3f, s, s * 0.3f, particlePaint)
                        canvas.drawLine(-s * 0.3f, -s, -s * 0.3f, s, particlePaint)
                        canvas.drawLine(s * 0.3f, -s, s * 0.3f, s, particlePaint)
                    }
                    else -> {
                        particlePaint.style = Paint.Style.FILL
                        canvas.drawCircle(0f, 0f, p.size * 0.5f, particlePaint)
                    }
                }

                canvas.restore()
            }
        }
    }

    fun hasActiveParticles(): Boolean {
        for (p in pool) {
            if (p.active) return true
        }
        return false
    }

    fun clear() {
        for (p in pool) p.active = false
    }
}
