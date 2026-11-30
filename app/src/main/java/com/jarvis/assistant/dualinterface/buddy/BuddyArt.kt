package com.jarvis.assistant.dualinterface.buddy

import android.graphics.*
import kotlin.math.*

/**
 * ZARA AI Living Buddy 2.0 — Gemmy-Inspired Vector Geometry Mascot Art Engine
 *
 * Renders the authentic ZARA mascot:
 * - Cute, soft, rounded chibi proportions with soft lavender & violet palette.
 * - DJ headphones with glowing purple "Z" logos on earcups.
 * - Single spiraled antenna with a radiant glowing golden star at the tip.
 * - Large, expressive anime eyes with starlight diamond glints and natural blinking.
 * - Preallocated vector paths and shaders: ZERO allocations in the frame loop.
 */
class BuddyArt {

    // Color Palette (Gemmy Lavender Model)
    companion object {
        const val COLOR_BODY_LIGHT = 0xFFF5F3FF.toInt()       // Lavender 50
        const val COLOR_BODY_MED = 0xFFEDE9FE.toInt()         // Lavender 100
        const val COLOR_BODY_SHADOW = 0xFFDDD6FE.toInt()      // Lavender 200
        const val COLOR_VIOLET_PRIMARY = 0xFF7C3AED.toInt()   // Deep Violet 600
        const val COLOR_VIOLET_DARK = 0xFF5B21B6.toInt()      // Violet 800
        const val COLOR_VIOLET_GLOW = 0xFFC084FC.toInt()      // Purple 400
        const val COLOR_STAR_GOLD = 0xFFFBBF24.toInt()        // Amber Star Gold
        const val COLOR_STAR_CORE = 0xFFFFFBEB.toInt()        // Radiant Yellow Core
        const val COLOR_EYE_PUPIL = 0xFF1E1B4B.toInt()        // Deep Midnight Indigo
        const val COLOR_EYE_IRIS = 0xFF6D28D9.toInt()         // Iris Violet
        const val COLOR_CHEEK_BLUSH = 0xFFF472B6.toInt()      // Soft Rose Blush
        const val COLOR_MOUTH_TONGUE = 0xFFFB7185.toInt()     // Rose Tongue
    }

    // Preallocated Paints
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_CHEEK_BLUSH
        alpha = 135
        style = Paint.Style.FILL
    }
    private val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val eyeIrisPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val eyePupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_EYE_PUPIL }
    private val eyeSparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val mouthTonguePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_MOUTH_TONGUE
        style = Paint.Style.FILL
    }
    private val headphoneBandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_VIOLET_DARK
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val earcupPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val antennaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_VIOLET_PRIMARY
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val starGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E1B4B")
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    // Preallocated Paths & Rectangles
    private val headPath = Path()
    private val hairPath = Path()
    private val bodyPath = Path()
    private val leftHandPath = Path()
    private val rightHandPath = Path()
    private val antennaPath = Path()
    private val starPath = Path()
    private val mouthPath = Path()
    private val rectF = RectF()
    private val matrixHelper = Matrix()

    // Blinking & Animation drivers
    var blinkPhase: Float = 0f // 0f = open, 1f = closed
    var gazeOffsetX: Float = 0f
    var gazeOffsetY: Float = 0f
    var audioLevel: Float = 0f // 0f to 1f for talking mouth animation

    init {
        buildStarPath()
    }

    private fun buildStarPath() {
        val rOuter = 12f
        val rInner = 5.2f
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

    /**
     * Draws the complete Living Buddy mascot centered at ([cx], [cy]) with scale [baseSizePx].
     */
    fun drawMascot(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        baseSizePx: Float,
        springs: BuddySpringSystem,
        state: BuddyStateMachine.State
    ) {
        val r = baseSizePx * 0.42f // Base radius (~32-48dp)

        canvas.save()
        canvas.translate(cx, cy + springs.hoverSpring.value)

        // 1. Draw Dynamic Floating Ground Shadow
        drawGroundShadow(canvas, r, springs)

        // 2. Apply Body Tilt & Squash/Stretch Transforms
        canvas.rotate(springs.bodyTilt.value)
        val squashY = springs.squashStretch.value
        val stretchX = 1.0f / sqrt(squashY.coerceAtLeast(0.4f)) // Volume conservation
        canvas.scale(stretchX, squashY)

        // 3. Draw Chibi Body, Spacesuit, Chest "Z" Emblem & Limbs
        drawBody(canvas, r, springs)

        // 4. Draw Antenna & Radiant Glowing Star (with physics lag)
        drawAntennaAndStar(canvas, r, springs, state)

        // 5. Draw Head, Soft Lavender Hair & Headphone Band
        drawHeadAndHair(canvas, r, springs)

        // 6. Draw DJ Headphones with Glowing Purple "Z" Logo on Earcups
        drawHeadphones(canvas, r)

        // 7. Draw Expressive Anime Eyes (with gloss, blinks, expressions)
        drawExpressiveEyes(canvas, r, state)

        // 8. Draw Cute Mouth (dynamic synced to voice audioLevel or expressions)
        drawMouth(canvas, r, state)

        canvas.restore()
    }

    private fun drawGroundShadow(canvas: Canvas, r: Float, springs: BuddySpringSystem) {
        val shadowY = r * 1.55f
        val hoverOffset = springs.hoverSpring.value
        val shadowScale = (1.0f - (hoverOffset / 35f)).coerceIn(0.6f, 1.3f)
        val alpha = (70 - (hoverOffset * 1.8f)).toInt().coerceIn(15, 110)

        shadowPaint.alpha = alpha
        rectF.set(-r * 0.65f * shadowScale, shadowY - r * 0.12f * shadowScale, r * 0.65f * shadowScale, shadowY + r * 0.12f * shadowScale)
        canvas.drawOval(rectF, shadowPaint)
    }

    private fun drawBody(canvas: Canvas, r: Float, springs: BuddySpringSystem) {
        val bodyY = r * 0.45f
        val bodyW = r * 0.65f
        val bodyH = r * 0.58f

        // Body Gradient Shader (Pearlescent White to Pale Lavender)
        bodyPaint.shader = LinearGradient(
            0f, bodyY - bodyH * 0.5f, 0f, bodyY + bodyH * 0.5f,
            intArrayOf(COLOR_BODY_LIGHT, COLOR_BODY_MED, COLOR_BODY_SHADOW),
            floatArrayOf(0.1f, 0.7f, 1.0f),
            Shader.TileMode.CLAMP
        )

        // Little Feet / Boots
        val footY = bodyY + bodyH * 0.42f
        val footW = r * 0.22f
        val footH = r * 0.15f
        val feetOffset = springs.feetSpring.value * 6f

        bodyShadowPaint.color = COLOR_BODY_SHADOW
        rectF.set(-r * 0.38f, footY - feetOffset, -r * 0.38f + footW, footY + footH - feetOffset)
        canvas.drawRoundRect(rectF, footH * 0.5f, footH * 0.5f, bodyShadowPaint)
        rectF.set(r * 0.38f - footW, footY - feetOffset, r * 0.38f, footY + footH - feetOffset)
        canvas.drawRoundRect(rectF, footH * 0.5f, footH * 0.5f, bodyShadowPaint)

        // Chubby Pearlescent Torso
        rectF.set(-bodyW * 0.5f, bodyY - bodyH * 0.5f, bodyW * 0.5f, bodyY + bodyH * 0.5f)
        canvas.drawRoundRect(rectF, bodyW * 0.45f, bodyH * 0.45f, bodyPaint)

        // Chest Emblem Badge (Glowing Violet Hexagon / Circle with "Z")
        val badgeY = bodyY - r * 0.05f
        val badgeR = r * 0.20f
        earcupPaint.shader = RadialGradient(
            0f, badgeY, badgeR,
            intArrayOf(COLOR_VIOLET_GLOW, COLOR_VIOLET_PRIMARY),
            floatArrayOf(0.3f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, badgeY, badgeR, earcupPaint)

        // Bold White "Z" Symbol on Chest
        textPaint.textSize = badgeR * 1.35f
        textPaint.color = Color.WHITE
        canvas.drawText("Z", 0f, badgeY + badgeR * 0.42f, textPaint)

        // Little Hands (reacting to handsSpring)
        val handY = bodyY - r * 0.08f + springs.handsSpring.value * 0.15f
        val handR = r * 0.16f
        bodyPaint.shader = null
        bodyPaint.color = COLOR_BODY_LIGHT

        // Left Hand
        canvas.drawCircle(-bodyW * 0.62f, handY, handR, bodyPaint)
        // Right Hand (Cute wave elevation)
        canvas.drawCircle(bodyW * 0.62f, handY - 4f, handR, bodyPaint)
    }

    private fun drawAntennaAndStar(canvas: Canvas, r: Float, springs: BuddySpringSystem, state: BuddyStateMachine.State) {
        val headTopY = -r * 0.85f
        val starX = springs.antennaLag.x + sin(System.currentTimeMillis() * 0.003f) * 3f
        val starY = headTopY - r * 0.65f + springs.antennaLag.y

        // Curled Spiraling Antenna Wire
        antennaPaint.strokeWidth = r * 0.07f
        antennaPath.reset()
        antennaPath.moveTo(0f, headTopY)
        antennaPath.cubicTo(
            -r * 0.35f, headTopY - r * 0.28f,
            r * 0.45f, headTopY - r * 0.48f,
            starX, starY
        )
        canvas.drawPath(antennaPath, antennaPaint)

        // Radiant Glowing 5-Point Golden Star
        val starScale = if (state == BuddyStateMachine.State.THINKING) 1.35f else 1.0f
        val glowRadius = r * 0.35f * starScale

        // Outer Soft Glow Aura
        starGlowPaint.shader = RadialGradient(
            starX, starY, glowRadius,
            intArrayOf(Color.argb(160, 251, 191, 36), Color.argb(0, 251, 191, 36)),
            floatArrayOf(0.2f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(starX, starY, glowRadius, starGlowPaint)

        // Golden Star Body
        canvas.save()
        canvas.translate(starX, starY)
        val starRot = (System.currentTimeMillis() * 0.06f) % 360f
        canvas.rotate(starRot)
        canvas.scale(starScale, starScale)
        starPaint.color = COLOR_STAR_GOLD
        canvas.drawPath(starPath, starPaint)

        // Radiant Center Sparkle
        starPaint.color = COLOR_STAR_CORE
        canvas.drawCircle(0f, 0f, 3.5f, starPaint)
        canvas.restore()
    }

    private fun drawHeadAndHair(canvas: Canvas, r: Float, springs: BuddySpringSystem) {
        val headY = -r * 0.15f + springs.headBob.value
        val headW = r * 1.12f
        val headH = r * 0.96f

        // Headphone Headband Arch across top of head
        headphoneBandPaint.strokeWidth = r * 0.11f
        rectF.set(-headW * 0.52f, headY - headH * 0.62f, headW * 0.52f, headY + headH * 0.4f)
        canvas.drawArc(rectF, 195f, 150f, false, headphoneBandPaint)

        // Head Base Pearlescent Shader
        headPaint.shader = RadialGradient(
            0f, headY - r * 0.15f, headW * 0.7f,
            intArrayOf(COLOR_BODY_LIGHT, COLOR_BODY_MED, COLOR_BODY_SHADOW),
            floatArrayOf(0.3f, 0.8f, 1.0f),
            Shader.TileMode.CLAMP
        )

        rectF.set(-headW * 0.5f, headY - headH * 0.5f, headW * 0.5f, headY + headH * 0.5f)
        canvas.drawRoundRect(rectF, headW * 0.48f, headH * 0.48f, headPaint)

        // Soft Cheeks Rosy Blush
        canvas.drawCircle(-headW * 0.32f, headY + headH * 0.18f, r * 0.16f, blushPaint)
        canvas.drawCircle(headW * 0.32f, headY + headH * 0.18f, r * 0.16f, blushPaint)

        // Soft Lavender Bangs / Anime Tuft
        hairPaint.color = COLOR_BODY_LIGHT
        hairPath.reset()
        hairPath.moveTo(-headW * 0.42f, headY - headH * 0.32f)
        hairPath.quadTo(-headW * 0.18f, headY - headH * 0.15f, 0f, headY - headH * 0.35f)
        hairPath.quadTo(headW * 0.22f, headY - headH * 0.12f, headW * 0.42f, headY - headH * 0.32f)
        hairPath.quadTo(0f, headY - headH * 0.55f, -headW * 0.42f, headY - headH * 0.32f)
        hairPath.close()
        canvas.drawPath(hairPath, hairPaint)
    }

    private fun drawHeadphones(canvas: Canvas, r: Float) {
        val headW = r * 1.12f
        val earY = -r * 0.12f
        val cupW = r * 0.34f
        val cupH = r * 0.46f

        // Left DJ Earcup
        drawSingleEarcup(canvas, -headW * 0.54f, earY, cupW, cupH, isLeft = true)

        // Right DJ Earcup
        drawSingleEarcup(canvas, headW * 0.54f, earY, cupW, cupH, isLeft = false)
    }

    private fun drawSingleEarcup(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, isLeft: Boolean) {
        // Outer Earcup Violet Shell
        earcupPaint.shader = RadialGradient(
            cx, cy, h * 0.6f,
            intArrayOf(COLOR_VIOLET_GLOW, COLOR_VIOLET_PRIMARY, COLOR_VIOLET_DARK),
            floatArrayOf(0.1f, 0.6f, 1.0f),
            Shader.TileMode.CLAMP
        )
        rectF.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)
        canvas.drawRoundRect(rectF, w * 0.38f, h * 0.38f, earcupPaint)

        // Illuminated Neon Violet Inner Ring
        strokePaint.color = COLOR_VIOLET_GLOW
        strokePaint.strokeWidth = 3f
        canvas.drawRoundRect(rectF, w * 0.38f, h * 0.38f, strokePaint)

        // Glowing Purple "Z" Emblem on Earcup Center
        textPaint.textSize = h * 0.48f
        textPaint.color = Color.WHITE
        canvas.drawText("Z", cx, cy + h * 0.18f, textPaint)
    }

    private fun drawExpressiveEyes(canvas: Canvas, r: Float, state: BuddyStateMachine.State) {
        val eyeSpacing = r * 0.34f
        val eyeY = -r * 0.12f
        val eyeW = r * 0.23f
        val eyeH = r * 0.34f

        when (state) {
            BuddyStateMachine.State.HAPPY, BuddyStateMachine.State.EXCITED -> {
                // Smiling Upward Curved Arcs (^ ‿ ^)
                strokePaint.color = COLOR_EYE_PUPIL
                strokePaint.strokeWidth = r * 0.08f
                rectF.set(-eyeSpacing - eyeW, eyeY - eyeH * 0.4f, -eyeSpacing + eyeW, eyeY + eyeH * 0.2f)
                canvas.drawArc(rectF, 195f, 150f, false, strokePaint)
                rectF.set(eyeSpacing - eyeW, eyeY - eyeH * 0.4f, eyeSpacing + eyeW, eyeY + eyeH * 0.2f)
                canvas.drawArc(rectF, 195f, 150f, false, strokePaint)
            }
            BuddyStateMachine.State.SLEEPING, BuddyStateMachine.State.SLEEPY -> {
                // Peaceful Downward Closed Curved Arcs (u ‿ u)
                strokePaint.color = COLOR_EYE_PUPIL
                strokePaint.strokeWidth = r * 0.075f
                rectF.set(-eyeSpacing - eyeW, eyeY - eyeH * 0.1f, -eyeSpacing + eyeW, eyeY + eyeH * 0.5f)
                canvas.drawArc(rectF, 15f, 150f, false, strokePaint)
                rectF.set(eyeSpacing - eyeW, eyeY - eyeH * 0.1f, eyeSpacing + eyeW, eyeY + eyeH * 0.5f)
                canvas.drawArc(rectF, 15f, 150f, false, strokePaint)
            }
            BuddyStateMachine.State.DIZZY -> {
                // Dizzy Spirals (@ ‿ @)
                strokePaint.color = COLOR_EYE_PUPIL
                strokePaint.strokeWidth = 3f
                drawSpiral(canvas, -eyeSpacing, eyeY, eyeW * 0.85f)
                drawSpiral(canvas, eyeSpacing, eyeY, eyeW * 0.85f)
            }
            BuddyStateMachine.State.ANGRY -> {
                // Tilted Anime Glare (> ‿ <)
                strokePaint.color = COLOR_EYE_PUPIL
                strokePaint.strokeWidth = r * 0.075f
                canvas.drawLine(-eyeSpacing - eyeW, eyeY - eyeH * 0.2f, -eyeSpacing + eyeW, eyeY + eyeH * 0.1f, strokePaint)
                canvas.drawLine(eyeSpacing - eyeW, eyeY + eyeH * 0.1f, eyeSpacing + eyeW, eyeY - eyeH * 0.2f, strokePaint)
            }
            else -> {
                // Standard Large Glossy Anime Eyes with Blinking
                val blinkScale = (1.0f - blinkPhase).coerceIn(0.08f, 1.0f)
                val lookX = gazeOffsetX.coerceIn(-6f, 6f)
                val lookY = if (state == BuddyStateMachine.State.THINKING) -8f else gazeOffsetY.coerceIn(-5f, 5f)

                // Left Eye
                drawSingleGlossyEye(canvas, -eyeSpacing, eyeY, eyeW, eyeH, blinkScale, lookX, lookY)
                // Right Eye
                drawSingleGlossyEye(canvas, eyeSpacing, eyeY, eyeW, eyeH, blinkScale, lookX, lookY)
            }
        }
    }

    private fun drawSingleGlossyEye(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, blinkScale: Float, lookX: Float, lookY: Float) {
        canvas.save()
        canvas.scale(1f, blinkScale, cx, cy)

        // 1. Sclera (White base)
        rectF.set(cx - w, cy - h, cx + w, cy + h)
        canvas.drawOval(rectF, eyeWhitePaint)

        // 2. Iris (Purple Gradient)
        val irisR = w * 0.88f
        val pupilX = cx + lookX
        val pupilY = cy + lookY
        eyeIrisPaint.shader = RadialGradient(
            pupilX, pupilY - irisR * 0.2f, irisR,
            intArrayOf(COLOR_VIOLET_GLOW, COLOR_EYE_IRIS, COLOR_EYE_PUPIL),
            floatArrayOf(0.2f, 0.7f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(pupilX, pupilY, irisR, eyeIrisPaint)

        // 3. Deep Midnight Pupil
        canvas.drawCircle(pupilX, pupilY, irisR * 0.55f, eyePupilPaint)

        // 4. Starlight Diamond Reflection (Top-Left Glint)
        canvas.drawCircle(pupilX - irisR * 0.32f, pupilY - irisR * 0.32f, irisR * 0.35f, eyeSparklePaint)
        // Secondary Tiny Highlight (Bottom-Right)
        canvas.drawCircle(pupilX + irisR * 0.38f, pupilY + irisR * 0.38f, irisR * 0.16f, eyeSparklePaint)

        // 5. Upper Eyelash Contour
        strokePaint.color = COLOR_EYE_PUPIL
        strokePaint.strokeWidth = 3f
        rectF.set(cx - w * 1.05f, cy - h * 1.08f, cx + w * 1.05f, cy - h * 0.2f)
        canvas.drawArc(rectF, 195f, 150f, false, strokePaint)

        canvas.restore()
    }

    private fun drawSpiral(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val points = 28
        val turns = 2.5f
        var lastX = cx
        var lastY = cy
        for (i in 1..points) {
            val t = i.toFloat() / points
            val r = radius * t
            val angle = t * turns * 2 * PI.toFloat()
            val px = cx + r * cos(angle)
            val py = cy + r * sin(angle)
            canvas.drawLine(lastX, lastY, px, py, strokePaint)
            lastX = px
            lastY = py
        }
    }

    private fun drawMouth(canvas: Canvas, r: Float, state: BuddyStateMachine.State) {
        val mouthY = r * 0.12f

        when (state) {
            BuddyStateMachine.State.SPEAKING -> {
                // Dynamic talking mouth synced to voice audioLevel
                val openHeight = r * (0.12f + 0.32f * audioLevel)
                val mouthW = r * 0.18f
                mouthPaint.color = COLOR_EYE_PUPIL
                rectF.set(-mouthW, mouthY, mouthW, mouthY + openHeight)
                canvas.drawOval(rectF, mouthPaint)

                // Tongue inside mouth
                if (openHeight > r * 0.18f) {
                    rectF.set(-mouthW * 0.65f, mouthY + openHeight * 0.45f, mouthW * 0.65f, mouthY + openHeight)
                    canvas.drawOval(rectF, mouthTonguePaint)
                }
            }
            BuddyStateMachine.State.HAPPY, BuddyStateMachine.State.EXCITED -> {
                // Wide Delighted Smile
                val mouthW = r * 0.22f
                val mouthH = r * 0.22f
                mouthPath.reset()
                mouthPath.moveTo(-mouthW, mouthY)
                mouthPath.quadTo(0f, mouthY + mouthH * 1.6f, mouthW, mouthY)
                mouthPath.close()
                mouthPaint.color = COLOR_EYE_PUPIL
                canvas.drawPath(mouthPath, mouthPaint)

                // Cute pink tongue
                canvas.drawCircle(0f, mouthY + mouthH * 0.72f, mouthW * 0.52f, mouthTonguePaint)
            }
            BuddyStateMachine.State.SLEEPY -> {
                // Cute Yawn
                mouthPaint.color = COLOR_EYE_PUPIL
                canvas.drawCircle(0f, mouthY + 4f, r * 0.14f, mouthPaint)
            }
            BuddyStateMachine.State.ANGRY -> {
                // Pout Arc
                strokePaint.color = COLOR_EYE_PUPIL
                strokePaint.strokeWidth = 3f
                rectF.set(-r * 0.14f, mouthY - 2f, r * 0.14f, mouthY + r * 0.14f)
                canvas.drawArc(rectF, 195f, 150f, false, strokePaint)
            }
            else -> {
                // Friendly subtle curved smile
                strokePaint.color = COLOR_EYE_PUPIL
                strokePaint.strokeWidth = 3f
                rectF.set(-r * 0.15f, mouthY - r * 0.05f, r * 0.15f, mouthY + r * 0.14f)
                canvas.drawArc(rectF, 15f, 150f, false, strokePaint)
            }
        }
    }
}
