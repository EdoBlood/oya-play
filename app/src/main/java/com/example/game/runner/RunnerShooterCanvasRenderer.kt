package com.example.game.runner

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class RunnerParticle(
    var xNorm: Float,
    var zDepth: Float,
    var vxNorm: Float,
    var vzDepth: Float,
    var vyLift: Float,
    var lift: Float = 0f,
    val radiusDp: Float,
    val color: Color,
    var life: Float = 1f
)

data class RunnerBlastRing(
    val xNorm: Float,
    val zDepth: Float,
    val color: Color,
    val maxRadiusDp: Float = 42f,
    var life: Float = 1f
)

data class RunnerFloatingText(
    val text: String,
    val xNorm: Float,
    var zDepth: Float,
    var liftDp: Float = 0f,
    val color: Color,
    val isLarge: Boolean = false,
    var life: Float = 1f
)

/**
 * Reusable Paint & Path pool so 60 FPS rendering allocates zero Paint objects per frame.
 */
class RunnerCanvasPaints {
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val labelStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    val roadPath = Path()
    val shapePath = Path()

    // Pre-baked city skyline towers (xFrac, widthFrac, heightFrac, hasLitBand)
    val skyline = floatArrayOf(
        0.02f, 0.08f, 0.48f, 1f,
        0.11f, 0.06f, 0.72f, 0f,
        0.18f, 0.10f, 0.36f, 1f,
        0.29f, 0.07f, 0.58f, 1f,
        0.38f, 0.08f, 0.28f, 0f,
        0.54f, 0.07f, 0.32f, 1f,
        0.63f, 0.09f, 0.64f, 1f,
        0.73f, 0.07f, 0.44f, 0f,
        0.81f, 0.10f, 0.76f, 1f,
        0.92f, 0.09f, 0.46f, 1f
    )

    // Pre-baked star positions (xFrac, yFrac, radiusDp, phase)
    val stars = floatArrayOf(
        0.08f, 0.16f, 1.4f, 0.3f,
        0.17f, 0.32f, 1.1f, 1.2f,
        0.26f, 0.12f, 1.6f, 2.4f,
        0.35f, 0.44f, 1.0f, 3.1f,
        0.44f, 0.22f, 1.5f, 0.8f,
        0.57f, 0.18f, 1.2f, 4.0f,
        0.66f, 0.38f, 1.4f, 2.0f,
        0.74f, 0.14f, 1.0f, 5.1f,
        0.86f, 0.28f, 1.3f, 1.7f,
        0.94f, 0.48f, 1.5f, 3.6f,
        0.12f, 0.58f, 1.1f, 4.4f,
        0.49f, 0.54f, 1.2f, 2.9f
    )
}

private data class RoadPoint(val x: Float, val y: Float, val scale: Float)

/**
 * True hyperbolic 3D perspective projection toward a horizon vanishing point.
 * Objects accelerate and grow sharply as they approach the hero camera.
 */
private fun projectRoad(
    xNorm: Float,
    zDepth: Float,
    w: Float,
    horizonY: Float,
    roadBottomY: Float,
    roadHalfTop: Float,
    roadHalfBottom: Float,
    camShiftX: Float
): RoadPoint {
    val z = zDepth.coerceIn(-0.10f, 1.18f)
    val k = 2.45f
    val rawInv = 1f / (1f + z.coerceAtLeast(-0.08f) * k)
    val invNear = 1f / (1f + 0f * k) // 1.0
    val invFar = 1f / (1f + 1f * k)
    val t = ((rawInv - invFar) / (invNear - invFar)).coerceIn(-0.08f, 1.18f)

    val halfW = roadHalfTop + (roadHalfBottom - roadHalfTop) * t
    val y = horizonY + (roadBottomY - horizonY) * t
    val vanishX = w * 0.5f - camShiftX * (1f - t * 0.72f)
    val x = vanishX + xNorm * halfW
    val scale = (0.34f + 0.78f * t.coerceIn(0f, 1.12f))
    return RoadPoint(x, y, scale)
}

fun DrawScope.drawRunnerShooterScene(
    engine: RunnerShooterEngine,
    particles: List<RunnerParticle>,
    blastRings: List<RunnerBlastRing>,
    floatingTexts: List<RunnerFloatingText>,
    paints: RunnerCanvasPaints,
    timeSec: Float,
    shakeOffset: Offset,
    muzzleFlash: Float,
    recoilPulse: Float,
    lime: Color,
    orange: Color,
    dangerRed: Color,
    rust: Color,
    gold: Color,
    cyan: Color
) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.215f
    val roadBottomY = h * 1.04f
    val heroZ = 0.055f
    val roadHalfTop = w * 0.115f
    val roadHalfBottom = w * 0.56f
    // Gentle camera tracking shift when hero steers left/right
    val camShiftX = engine.playerXNorm * w * 0.085f

    translate(left = shakeOffset.x, top = shakeOffset.y) {
        // 1. Deep OYA PLAY Night Sky + glowing horizon band
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color(0xFF050714),
                0.48f to Color(0xFF0B112B),
                0.82f to Color(0xFF1A1540),
                1f to Color(0xFF281D59)
            ),
            topLeft = Offset.Zero,
            size = Size(w, horizonY + 8.dp.toPx())
        )

        // Subtle twinkling stars
        val starArr = paints.stars
        var si = 0
        while (si < starArr.size) {
            val sx = starArr[si] * w
            val sy = starArr[si + 1] * horizonY
            val sr = starArr[si + 2].dp.toPx()
            val phase = starArr[si + 3]
            val twinkle = 0.35f + 0.65f * abs(sin(timeSec * 1.9f + phase))
            drawCircle(
                color = Color.White.copy(alpha = twinkle * 0.85f),
                radius = sr,
                center = Offset(sx, sy)
            )
            si += 4
        }

        // Glowing neon-rimmed full moon
        val moonCenter = Offset(w * 0.78f - camShiftX * 0.12f, horizonY * 0.44f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFC8FF78).copy(alpha = 0.24f), Color.Transparent),
                center = moonCenter,
                radius = 58.dp.toPx()
            ),
            radius = 58.dp.toPx(),
            center = moonCenter
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFF6FFE6), Color(0xFFD9E6FF)),
                center = Offset(moonCenter.x - 4.dp.toPx(), moonCenter.y - 4.dp.toPx()),
                radius = 22.dp.toPx()
            ),
            radius = 20.dp.toPx(),
            center = moonCenter
        )

        // Horizon atmospheric lime-purple glow
        drawOval(
            brush = Brush.radialGradient(
                listOf(lime.copy(alpha = 0.24f), Color(0xFF6D4AFF).copy(alpha = 0.14f), Color.Transparent),
                center = Offset(w * 0.5f - camShiftX * 0.3f, horizonY),
                radius = w * 0.52f
            ),
            topLeft = Offset(w * 0.5f - camShiftX * 0.3f - w * 0.52f, horizonY - 46.dp.toPx()),
            size = Size(w * 1.04f, 92.dp.toPx())
        )

        // Distant parallax city skyline silhouettes along the horizon
        val skyArr = paints.skyline
        var bi = 0
        while (bi < skyArr.size) {
            val bx = skyArr[bi] * w - camShiftX * 0.24f
            val bw = skyArr[bi + 1] * w
            val bh = skyArr[bi + 2] * horizonY * 0.62f
            val lit = skyArr[bi + 3] > 0.5f
            val bTop = horizonY - bh + 2.dp.toPx()
            drawRect(
                color = Color(0xFF0A0E22),
                topLeft = Offset(bx, bTop),
                size = Size(bw, bh + 4.dp.toPx())
            )
            if (lit) {
                // Subtle glowing neon roof trim + window dots
                drawLine(
                    color = lime.copy(alpha = 0.26f),
                    start = Offset(bx + 2.dp.toPx(), bTop + 1.dp.toPx()),
                    end = Offset(bx + bw - 2.dp.toPx(), bTop + 1.dp.toPx()),
                    strokeWidth = 1.6.dp.toPx()
                )
                drawRect(
                    color = gold.copy(alpha = 0.18f),
                    topLeft = Offset(bx + bw * 0.26f, bTop + bh * 0.30f),
                    size = Size(bw * 0.16f, 3.dp.toPx())
                )
                drawRect(
                    color = cyan.copy(alpha = 0.18f),
                    topLeft = Offset(bx + bw * 0.58f, bTop + bh * 0.52f),
                    size = Size(bw * 0.16f, 3.dp.toPx())
                )
            }
            bi += 4
        }

        // 2. Dark neon outer terrain ground below the horizon
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color(0xFF14112E),
                0.35f to Color(0xFF0E1024),
                1f to Color(0xFF070914)
            ),
            topLeft = Offset(0f, horizonY),
            size = Size(w, roadBottomY - horizonY)
        )

        // Perspective terrain grid lines flanking the road for strong 3D speed sensation
        val gridRows = 9
        for (g in 0 until gridRows) {
            val zGrid = (((g.toFloat() / gridRows) - engine.roadScroll * (1f / gridRows)) % 1f + 1f) % 1f
            val leftPt = projectRoad(-1f, zGrid, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val rightPt = projectRoad(1f, zGrid, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val alpha = ((1f - zGrid) * 0.28f).coerceIn(0.04f, 0.28f)
            val strokePx = (0.8f + (1f - zGrid) * 1.4f).dp.toPx()
            drawLine(
                color = Color(0xFF5B3CE6).copy(alpha = alpha),
                start = Offset(0f, leftPt.y),
                end = Offset(leftPt.x, leftPt.y),
                strokeWidth = strokePx
            )
            drawLine(
                color = Color(0xFF5B3CE6).copy(alpha = alpha),
                start = Offset(rightPt.x, rightPt.y),
                end = Offset(w, rightPt.y),
                strokeWidth = strokePx
            )
        }

        // Scrolling roadside glowing pylon beacons for crisp depth perception
        val pylonCount = 6
        for (i in 0 until pylonCount) {
            val z = (((i.toFloat() / pylonCount) - engine.roadScroll * (1f / pylonCount)) % 1f + 1f) % 1f
            val pL = projectRoad(-1.26f, z, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val pR = projectRoad(1.26f, z, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            drawRoadsidePylon(pL, lime, cyan, i % 2 == 0)
            drawRoadsidePylon(pR, lime, cyan, i % 2 == 1)
        }

        // 3. 3D Perspective Asphalt Road
        val vanishX = w * 0.5f - camShiftX * (1f - 0f)
        val roadTopL = Offset(vanishX - roadHalfTop, horizonY)
        val roadTopR = Offset(vanishX + roadHalfTop, horizonY)
        val roadBotL = Offset(w * 0.5f - camShiftX * 0.28f - roadHalfBottom, roadBottomY)
        val roadBotR = Offset(w * 0.5f - camShiftX * 0.28f + roadHalfBottom, roadBottomY)

        val roadPath = paints.roadPath
        roadPath.reset()
        roadPath.moveTo(roadTopL.x, roadTopL.y)
        roadPath.lineTo(roadTopR.x, roadTopR.y)
        roadPath.lineTo(roadBotR.x, roadBotR.y)
        roadPath.lineTo(roadBotL.x, roadBotL.y)
        roadPath.close()

        drawPath(
            path = roadPath,
            brush = Brush.verticalGradient(
                0f to Color(0xFF28214F),
                0.35f to Color(0xFF1A1C34),
                0.85f to Color(0xFF121526),
                1f to Color(0xFF0C0E1B),
                startY = horizonY,
                endY = roadBottomY
            )
        )

        // Subtle curved center asphalt light reflection
        drawPath(
            path = roadPath,
            brush = Brush.horizontalGradient(
                0f to lime.copy(alpha = 0.08f),
                0.15f to Color.Transparent,
                0.5f to Color.White.copy(alpha = 0.05f),
                0.85f to Color.Transparent,
                1f to lime.copy(alpha = 0.08f)
            )
        )

        // Inner lane guide dividers converging toward the vanishing point
        listOf(-0.34f, 0.34f).forEach { laneX ->
            val topP = projectRoad(laneX, 1f, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val botP = projectRoad(laneX, 0f, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            drawLine(
                color = Color(0xFF7B85B5).copy(alpha = 0.24f),
                start = Offset(topP.x, topP.y),
                end = Offset(botP.x, botP.y),
                strokeWidth = 2.dp.toPx()
            )
        }

        // Glowing neon lime edge rails (soft outer bloom + crisp bright inner core)
        drawLine(lime.copy(alpha = 0.28f), roadTopL, roadBotL, strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
        drawLine(lime.copy(alpha = 0.28f), roadTopR, roadBotR, strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
        drawLine(lime, roadTopL, roadBotL, strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(lime, roadTopR, roadBotR, strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)

        // Horizon neon seam line
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, lime.copy(alpha = 0.65f), Color.Transparent)
            ),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 2.dp.toPx()
        )

        // Growing perspective center dashes accelerating toward the bottom
        val dashCount = 12
        for (d in 0 until dashCount) {
            val raw = (((d.toFloat() / dashCount) + engine.roadScroll * (1f / dashCount) * 2.0f) % 1f)
            val zStart = (1f - raw).coerceIn(0f, 1f)
            val zEnd = (zStart - 0.048f * (0.65f + (1f - zStart) * 0.75f)).coerceAtLeast(-0.06f)
            val p0 = projectRoad(0f, zStart, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val p1 = projectRoad(0f, zEnd, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val alpha = (0.28f + (1f - zStart) * 0.65f).coerceIn(0f, 0.92f)
            drawLine(
                color = lime.copy(alpha = alpha),
                start = Offset(p0.x, p0.y),
                end = Offset(p1.x, p1.y),
                strokeWidth = (1.8f + (1f - zStart) * 5.2f).dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Rapid-fire peripheral speed streaks
        if (engine.isRapidFireActive) {
            for (s in 0..5) {
                val frac = (s / 6f + timeSec * 2.2f) % 1f
                val side = if (s % 2 == 0) 0.04f else 0.96f
                val sy = horizonY + frac * (h - horizonY)
                drawLine(
                    color = lime.copy(alpha = (1f - frac) * 0.45f),
                    start = Offset(w * side, sy),
                    end = Offset(w * side, sy + 28.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // 4. Blast Rings on the asphalt
        for (ring in blastRings) {
            val pt = projectRoad(ring.xNorm, ring.zDepth, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val rad = (1f - ring.life) * ring.maxRadiusDp.dp.toPx() * pt.scale
            drawOval(
                color = ring.color.copy(alpha = (ring.life * 0.9f).coerceIn(0f, 1f)),
                topLeft = Offset(pt.x - rad, pt.y - rad * 0.36f),
                size = Size(rad * 2f, rad * 0.72f),
                style = Stroke(width = (3.5f * ring.life * pt.scale + 1f).dp.toPx())
            )
        }

        // 5. Short tapered neon lime bullet tracers rushing into perspective
        for (b in engine.bullets) {
            val head = projectRoad(b.xNorm, b.zDepth + 0.068f, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val tail = projectRoad(b.xNorm, b.zDepth - 0.015f, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val liftH = 28.dp.toPx()
            val headY = head.y - liftH * head.scale
            val tailY = tail.y - liftH * tail.scale

            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(if (b.isPowered) gold else lime, Color.Transparent),
                    startY = headY,
                    endY = tailY
                ),
                start = Offset(head.x, headY),
                end = Offset(tail.x, tailY),
                strokeWidth = (if (b.isPowered) 10f else 7.2f).dp.toPx() * head.scale.coerceAtLeast(0.45f),
                cap = StrokeCap.Round
            )
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFF6FFE8), Color(0x22C6FF00)),
                    startY = headY,
                    endY = tailY
                ),
                start = Offset(head.x, headY),
                end = Offset(tail.x, tailY),
                strokeWidth = (if (b.isPowered) 4f else 2.8f).dp.toPx() * head.scale.coerceAtLeast(0.45f),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color.White,
                radius = (if (b.isPowered) 3.4f else 2.4f).dp.toPx() * head.scale.coerceAtLeast(0.45f),
                center = Offset(head.x, headY)
            )
        }

        // 6. Depth-sorted world entities (far -> near)
        val sorted = engine.entities.sortedByDescending { it.zDepth }
        for (e in sorted) {
            val pt = projectRoad(e.xNorm, e.zDepth, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            when (e.kind) {
                RunnerEntityKind.GATE_PANEL -> drawCashGate(e, pt, paints, gold, lime)
                RunnerEntityKind.BARREL -> drawArmoredBarrel(e, pt, paints, rust, gold)
                RunnerEntityKind.ENEMY_RUNNER -> drawEnemyRunner(e, pt, timeSec, dangerRed)
                RunnerEntityKind.CASH_PICKUP -> drawCashPickup(e, pt, timeSec, paints, gold, lime)
                RunnerEntityKind.POWER_RAPID,
                RunnerEntityKind.POWER_SHIELD,
                RunnerEntityKind.POWER_MAGNET -> drawPowerUpOrb(e, pt, timeSec, paints, lime, cyan, gold)
            }
        }

        // 7. Hero character seen from behind (warm orange jacket + lime glow + muzzle flash + HP bar)
        val heroPt = projectRoad(engine.playerXNorm, heroZ, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
        drawHeroBehind(
            engine = engine,
            pt = heroPt,
            muzzleFlash = muzzleFlash,
            recoilPulse = recoilPulse,
            lime = lime,
            orange = orange,
            cyan = cyan
        )

        // 8. Sparks & Particles
        for (p in particles) {
            val pt = projectRoad(p.xNorm, p.zDepth, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val rad = (p.radiusDp * pt.scale * p.life).dp.toPx().coerceAtLeast(1f)
            drawCircle(
                color = p.color.copy(alpha = p.life.coerceIn(0f, 1f)),
                radius = rad,
                center = Offset(pt.x, pt.y - p.lift.dp.toPx() * pt.scale)
            )
        }

        // 9. Small, crisp floating damage/reward numbers
        val canvas = drawContext.canvas.nativeCanvas
        for (ft in floatingTexts) {
            val pt = projectRoad(ft.xNorm, ft.zDepth, w, horizonY, roadBottomY, roadHalfTop, roadHalfBottom, camShiftX)
            val textSizePx = ((if (ft.isLarge) 16.5f else 14f) * (0.72f + 0.34f * pt.scale)).dp.toPx()
            val y = pt.y - (52f + ft.liftDp).dp.toPx() * pt.scale.coerceAtLeast(0.65f)

            paints.labelStrokePaint.textSize = textSizePx
            paints.labelStrokePaint.color = Color(0xFF0A0D18).copy(alpha = ft.life * 0.92f).toArgb()
            canvas.drawText(ft.text, pt.x, y, paints.labelStrokePaint)

            paints.labelPaint.textSize = textSizePx
            paints.labelPaint.color = ft.color.copy(alpha = ft.life.coerceIn(0f, 1f)).toArgb()
            canvas.drawText(ft.text, pt.x, y, paints.labelPaint)
        }

        // Red damage vignette flash when taking a hit
        if (engine.hitFlashAlpha > 0.01f) {
            drawRect(
                color = dangerRed.copy(alpha = engine.hitFlashAlpha * 0.30f),
                size = size
            )
        }
    }
}

private fun DrawScope.drawRoadsidePylon(
    pt: RoadPoint,
    lime: Color,
    cyan: Color,
    isLime: Boolean
) {
    val sc = pt.scale
    val col = if (isLime) lime else cyan
    val postH = (34f * sc).dp.toPx()
    val postW = (4.5f * sc).dp.toPx().coerceAtLeast(1.5f)
    drawLine(
        color = Color(0xFF282E4F),
        start = Offset(pt.x, pt.y),
        end = Offset(pt.x, pt.y - postH),
        strokeWidth = postW,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = col.copy(alpha = 0.25f),
        radius = (9f * sc).dp.toPx(),
        center = Offset(pt.x, pt.y - postH)
    )
    drawCircle(
        color = col,
        radius = (3.4f * sc).dp.toPx().coerceAtLeast(1.2f),
        center = Offset(pt.x, pt.y - postH)
    )
}

private fun DrawScope.drawCashGate(
    e: RunnerEntity,
    pt: RoadPoint,
    paints: RunnerCanvasPaints,
    gold: Color,
    lime: Color
) {
    val sc = pt.scale
    val pw = (48f * sc).dp.toPx()
    val ph = (60f * sc).dp.toPx()
    val hitPop = if (e.hitFlashMs > 0f) 1.06f else 1f
    val drawW = pw * hitPop
    val drawH = ph * hitPop
    val left = pt.x - drawW * 0.5f
    val top = pt.y - drawH
    val flash = e.hitFlashMs > 0f

    // Ground shadow + lime reflection
    drawOval(
        color = lime.copy(alpha = 0.16f),
        topLeft = Offset(left - drawW * 0.14f, pt.y - drawH * 0.14f),
        size = Size(drawW * 1.28f, drawH * 0.28f)
    )

    // Translucent neon gate panel with glowing lime/gold trim
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(
                if (flash) Color.White else Color(0xFF314D63),
                if (flash) Color(0xFFE6FFE8) else Color(0xFF1A2838)
            ),
            startY = top,
            endY = pt.y
        ),
        topLeft = Offset(left, top),
        size = Size(drawW, drawH),
        cornerRadius = CornerRadius(10.dp.toPx() * sc)
    )
    drawRoundRect(
        color = if (e.hp <= 2) gold else lime,
        topLeft = Offset(left, top),
        size = Size(drawW, drawH),
        cornerRadius = CornerRadius(10.dp.toPx() * sc),
        style = Stroke(width = (2.2f * sc).dp.toPx().coerceAtLeast(1.2f))
    )

    // Glowing gold cash stack perched on top of the gate
    val bw = drawW * 0.78f
    val bh = (14f * sc).dp.toPx()
    val cashLeft = pt.x - bw * 0.5f
    val cashTop = top - bh * 0.62f
    drawRoundRect(
        color = Color(0xFF8C6200),
        topLeft = Offset(cashLeft, cashTop + 3.dp.toPx() * sc),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(4.dp.toPx() * sc)
    )
    drawRoundRect(
        color = gold,
        topLeft = Offset(cashLeft, cashTop),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(4.dp.toPx() * sc)
    )
    drawRect(
        color = Color(0xFFFFF5C2),
        topLeft = Offset(pt.x - bw * 0.14f, cashTop),
        size = Size(bw * 0.28f, bh)
    )

    // Crack lines when damaged below 50%
    if (e.hp * 2 <= e.maxHp) {
        drawLine(
            color = Color(0xFF0A0D18).copy(alpha = 0.72f),
            start = Offset(pt.x - drawW * 0.18f, top + drawH * 0.22f),
            end = Offset(pt.x + drawW * 0.08f, top + drawH * 0.55f),
            strokeWidth = (1.6f * sc).dp.toPx()
        )
    }

    // Crisp hit counter
    val canvas = drawContext.canvas.nativeCanvas
    val txtSize = (18f * sc).dp.toPx().coerceAtLeast(9f)
    val txtY = pt.y - drawH * 0.24f + txtSize * 0.22f
    paints.labelStrokePaint.textSize = txtSize
    paints.labelStrokePaint.color = Color(0xFF0A0D18).toArgb()
    canvas.drawText("${e.hp}", pt.x, txtY, paints.labelStrokePaint)
    paints.labelPaint.textSize = txtSize
    paints.labelPaint.color = (if (e.hp <= 2) gold else Color.White).toArgb()
    canvas.drawText("${e.hp}", pt.x, txtY, paints.labelPaint)
}

private fun DrawScope.drawArmoredBarrel(
    e: RunnerEntity,
    pt: RoadPoint,
    paints: RunnerCanvasPaints,
    rust: Color,
    gold: Color
) {
    val sc = pt.scale
    val hitPop = if (e.hitFlashMs > 0f) 1.07f else 1f
    val bw = (62f * sc * hitPop).dp.toPx()
    val bh = (46f * sc * hitPop).dp.toPx()
    val left = pt.x - bw * 0.5f
    val top = pt.y - bh
    val flash = e.hitFlashMs > 0f

    // Ground contact shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(left - bw * 0.08f, pt.y - bh * 0.16f),
        size = Size(bw * 1.18f, bh * 0.32f)
    )

    // Left/right rounded barrel caps
    drawOval(
        color = if (flash) Color.White else Color(0xFF7D3618),
        topLeft = Offset(left - bw * 0.05f, top + bh * 0.06f),
        size = Size(bw * 0.20f, bh * 0.88f)
    )
    drawOval(
        color = if (flash) Color.White else Color(0xFF7D3618),
        topLeft = Offset(left + bw * 0.85f, top + bh * 0.06f),
        size = Size(bw * 0.20f, bh * 0.88f)
    )

    // Rust barrel body with 3D cylindrical highlight
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to if (flash) Color.White else Color(0xFFE07A4B),
            0.32f to if (flash) Color(0xFFFFF4DE) else rust,
            0.78f to if (flash) Color.White else Color(0xFF6B2D14),
            1f to if (flash) Color.White else Color(0xFF3E190A),
            startY = top,
            endY = pt.y
        ),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(14.dp.toPx() * sc)
    )

    // Gold rim hoops + outline (Red = danger, Gold = reward)
    drawRoundRect(
        color = gold.copy(alpha = 0.82f),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(14.dp.toPx() * sc),
        style = Stroke(width = (1.8f * sc).dp.toPx().coerceAtLeast(1f))
    )
    val hoopW = (3.8f * sc).dp.toPx().coerceAtLeast(1.2f)
    listOf(0.22f, 0.78f).forEach { frac ->
        val hx = left + bw * frac
        drawLine(
            color = if (flash) Color.White else gold,
            start = Offset(hx, top + 2.dp.toPx() * sc),
            end = Offset(hx, pt.y - 2.dp.toPx() * sc),
            strokeWidth = hoopW
        )
    }

    // Damage cracks when below 50% HP
    if (e.hp * 2 <= e.maxHp) {
        drawLine(
            color = Color(0xFF280D04),
            start = Offset(pt.x - bw * 0.14f, top + bh * 0.25f),
            end = Offset(pt.x + bw * 0.04f, top + bh * 0.56f),
            strokeWidth = (1.8f * sc).dp.toPx()
        )
    }

    // Hit counter
    val canvas = drawContext.canvas.nativeCanvas
    val txtSize = (18.5f * sc).dp.toPx().coerceAtLeast(9f)
    val txtY = pt.y - bh * 0.22f
    paints.labelStrokePaint.textSize = txtSize
    paints.labelStrokePaint.color = Color(0xFF1F0C04).toArgb()
    canvas.drawText("${e.hp}", pt.x, txtY, paints.labelStrokePaint)
    paints.labelPaint.textSize = txtSize
    paints.labelPaint.color = Color.White.toArgb()
    canvas.drawText("${e.hp}", pt.x, txtY, paints.labelPaint)
}

private fun DrawScope.drawEnemyRunner(
    e: RunnerEntity,
    pt: RoadPoint,
    timeSec: Float,
    dangerRed: Color
) {
    val sc = pt.scale
    val isHeavy = e.maxHp >= 4
    val bodyScale = if (isHeavy) 1.24f else 1.0f
    val hBody = (60f * sc * bodyScale).dp.toPx()
    val wBody = (34f * sc * bodyScale).dp.toPx()
    val stride = sin(timeSec * 12.5f + e.phaseSeed)
    val bob = abs(stride) * 4.dp.toPx() * sc
    val flash = e.hitFlashMs > 0f
    val baseY = pt.y - bob

    // Soft elliptical shadow + subtle red threat halo on road
    drawOval(
        color = dangerRed.copy(alpha = 0.24f),
        topLeft = Offset(pt.x - wBody * 0.65f, pt.y - 7.dp.toPx() * sc),
        size = Size(wBody * 1.30f, 14.dp.toPx() * sc)
    )

    // Legs
    val legW = (7.4f * sc * bodyScale).dp.toPx().coerceAtLeast(2.2f)
    drawLine(
        color = if (flash) Color.White else Color(0xFFD4283D),
        start = Offset(pt.x - wBody * 0.20f, baseY - hBody * 0.34f),
        end = Offset(pt.x - wBody * 0.22f + stride * 4.dp.toPx() * sc, baseY - stride.coerceAtLeast(0f) * 5.dp.toPx() * sc),
        strokeWidth = legW,
        cap = StrokeCap.Round
    )
    drawLine(
        color = if (flash) Color.White else Color(0xFFFF3A52),
        start = Offset(pt.x + wBody * 0.20f, baseY - hBody * 0.34f),
        end = Offset(pt.x + wBody * 0.22f - stride * 4.dp.toPx() * sc, baseY - (-stride).coerceAtLeast(0f) * 5.dp.toPx() * sc),
        strokeWidth = legW,
        cap = StrokeCap.Round
    )

    // Arms
    val armW = (5.8f * sc * bodyScale).dp.toPx().coerceAtLeast(1.8f)
    drawLine(
        color = if (flash) Color.White else dangerRed,
        start = Offset(pt.x - wBody * 0.44f, baseY - hBody * 0.66f),
        end = Offset(pt.x - wBody * 0.56f, baseY - hBody * 0.38f - stride * 3.dp.toPx() * sc),
        strokeWidth = armW,
        cap = StrokeCap.Round
    )
    drawLine(
        color = if (flash) Color.White else dangerRed,
        start = Offset(pt.x + wBody * 0.44f, baseY - hBody * 0.66f),
        end = Offset(pt.x + wBody * 0.56f, baseY - hBody * 0.38f + stride * 3.dp.toPx() * sc),
        strokeWidth = armW,
        cap = StrokeCap.Round
    )

    // Torso (dark crimson armor)
    drawRoundRect(
        color = if (flash) Color.White else if (isHeavy) Color(0xFF4A0D19) else Color(0xFF8F1829),
        topLeft = Offset(pt.x - wBody * 0.46f, baseY - hBody * 0.74f),
        size = Size(wBody * 0.92f, hBody * 0.42f),
        cornerRadius = CornerRadius(7.dp.toPx() * sc)
    )
    drawRoundRect(
        color = dangerRed,
        topLeft = Offset(pt.x - wBody * 0.46f, baseY - hBody * 0.74f),
        size = Size(wBody * 0.92f, hBody * 0.42f),
        cornerRadius = CornerRadius(7.dp.toPx() * sc),
        style = Stroke(width = (1.6f * sc).dp.toPx().coerceAtLeast(1f))
    )

    // Helmet + glowing visor slit
    val headR = (10.5f * sc * bodyScale).dp.toPx()
    val headCenter = Offset(pt.x, baseY - hBody * 0.86f)
    drawCircle(
        color = if (flash) Color.White else dangerRed,
        radius = headR,
        center = headCenter
    )
    drawRoundRect(
        color = if (flash) Color.White else Color(0xFFFFD6DC),
        topLeft = Offset(headCenter.x - headR * 0.62f, headCenter.y - headR * 0.16f),
        size = Size(headR * 1.24f, headR * 0.34f),
        cornerRadius = CornerRadius(3.dp.toPx() * sc)
    )

    // Floating red health bar
    val barW = (42f * sc).dp.toPx()
    val barH = (5.5f * sc).dp.toPx().coerceAtLeast(3f)
    val barLeft = pt.x - barW * 0.5f
    val barTop = headCenter.y - headR - barH - (7f * sc).dp.toPx()
    val hpRatio = (e.hp.toFloat() / e.maxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    drawRoundRect(
        color = Color(0xFF141824),
        topLeft = Offset(barLeft, barTop),
        size = Size(barW, barH),
        cornerRadius = CornerRadius(barH * 0.5f)
    )
    if (hpRatio > 0f) {
        drawRoundRect(
            color = dangerRed,
            topLeft = Offset(barLeft + 1f, barTop + 1f),
            size = Size((barW - 2f) * hpRatio, barH - 2f),
            cornerRadius = CornerRadius(barH * 0.5f)
        )
    }
}

private fun DrawScope.drawCashPickup(
    e: RunnerEntity,
    pt: RoadPoint,
    timeSec: Float,
    paints: RunnerCanvasPaints,
    gold: Color,
    lime: Color
) {
    val sc = pt.scale
    val bob = sin(timeSec * 6.5f + e.phaseSeed) * 3.5.dp.toPx() * sc
    val cw = (34f * sc).dp.toPx()
    val ch = (20f * sc).dp.toPx()
    val cy = pt.y - (20f * sc).dp.toPx() + bob

    drawCircle(
        brush = Brush.radialGradient(
            listOf(gold.copy(alpha = 0.50f), lime.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(pt.x, cy),
            radius = cw * 1.1f
        ),
        radius = cw * 1.1f,
        center = Offset(pt.x, cy)
    )

    drawRoundRect(
        color = Color(0xFF9C6D00),
        topLeft = Offset(pt.x - cw * 0.48f, cy - ch * 0.30f),
        size = Size(cw, ch),
        cornerRadius = CornerRadius(5.dp.toPx() * sc)
    )
    drawRoundRect(
        color = gold,
        topLeft = Offset(pt.x - cw * 0.50f, cy - ch * 0.52f),
        size = Size(cw, ch),
        cornerRadius = CornerRadius(5.dp.toPx() * sc)
    )
    drawRect(
        color = Color(0xFFFFF6C2),
        topLeft = Offset(pt.x - cw * 0.14f, cy - ch * 0.52f),
        size = Size(cw * 0.28f, ch)
    )

    val canvas = drawContext.canvas.nativeCanvas
    val txtSize = (12.5f * sc).dp.toPx().coerceAtLeast(8.5f)
    paints.labelStrokePaint.textSize = txtSize
    paints.labelStrokePaint.color = Color(0xFF1A1404).toArgb()
    canvas.drawText("$${e.cashValue}", pt.x, cy - ch * 0.72f, paints.labelStrokePaint)
    paints.labelPaint.textSize = txtSize
    paints.labelPaint.color = gold.toArgb()
    canvas.drawText("$${e.cashValue}", pt.x, cy - ch * 0.72f, paints.labelPaint)
}

private fun DrawScope.drawPowerUpOrb(
    e: RunnerEntity,
    pt: RoadPoint,
    timeSec: Float,
    paints: RunnerCanvasPaints,
    lime: Color,
    cyan: Color,
    gold: Color
) {
    val sc = pt.scale
    val color = when (e.kind) {
        RunnerEntityKind.POWER_RAPID -> lime
        RunnerEntityKind.POWER_SHIELD -> cyan
        else -> gold
    }
    val symbol = when (e.kind) {
        RunnerEntityKind.POWER_RAPID -> "x2"
        RunnerEntityKind.POWER_SHIELD -> "SH"
        else -> "MG"
    }
    val r = (18f * sc).dp.toPx()
    val bob = sin(timeSec * 5.2f + e.phaseSeed) * 4.dp.toPx() * sc
    val cy = pt.y - (26f * sc).dp.toPx() + bob

    drawCircle(
        brush = Brush.radialGradient(
            listOf(color.copy(alpha = 0.52f), Color.Transparent),
            center = Offset(pt.x, cy),
            radius = r * 2.1f
        ),
        radius = r * 2.1f,
        center = Offset(pt.x, cy)
    )
    drawCircle(color = Color(0xEE10142A), radius = r, center = Offset(pt.x, cy))
    drawCircle(color = color, radius = r, center = Offset(pt.x, cy), style = Stroke(width = (2.8f * sc).dp.toPx().coerceAtLeast(1.4f)))
    val canvas = drawContext.canvas.nativeCanvas
    val txtSize = (11.5f * sc).dp.toPx().coerceAtLeast(8f)
    paints.labelPaint.textSize = txtSize
    paints.labelPaint.color = color.toArgb()
    canvas.drawText(symbol, pt.x, cy + txtSize * 0.34f, paints.labelPaint)
}

/**
 * Third-person hero runner seen from behind in warm orange armor with glowing lime trim,
 * recoil animation, muzzle flash, and green/lime HP bar above.
 */
private fun DrawScope.drawHeroBehind(
    engine: RunnerShooterEngine,
    pt: RoadPoint,
    muzzleFlash: Float,
    recoilPulse: Float,
    lime: Color,
    orange: Color,
    cyan: Color
) {
    val blinkSkip = engine.invulnerableRemainingMs > 0L &&
        ((engine.invulnerableRemainingMs / 80L) % 2L == 0L)
    if (blinkSkip) return

    val stride = sin(engine.runPhase)
    val bob = abs(stride) * 4.5.dp.toPx()
    val leanPx = engine.playerTilt * 10.dp.toPx()
    val recoilY = recoilPulse * 3.5.dp.toPx()
    val baseY = pt.y - 10.dp.toPx() - bob

    // Lime underglow pool + grounded shadow on the asphalt
    drawOval(
        brush = Brush.radialGradient(
            listOf(lime.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(pt.x, pt.y - 8.dp.toPx()),
            radius = 38.dp.toPx()
        ),
        topLeft = Offset(pt.x - 38.dp.toPx(), pt.y - 24.dp.toPx()),
        size = Size(76.dp.toPx(), 30.dp.toPx())
    )
    drawOval(
        color = Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(pt.x - 24.dp.toPx(), pt.y - 16.dp.toPx()),
        size = Size(48.dp.toPx(), 16.dp.toPx())
    )

    // Running legs
    val legW = 9.5.dp.toPx()
    val leftFootY = baseY + stride.coerceAtMost(0f) * 9.dp.toPx()
    val rightFootY = baseY + (-stride).coerceAtMost(0f) * 9.dp.toPx()
    drawLine(
        color = Color(0xFF1F2A48),
        start = Offset(pt.x - 9.dp.toPx() + leanPx * 0.3f, baseY - 22.dp.toPx()),
        end = Offset(pt.x - 11.dp.toPx(), leftFootY),
        strokeWidth = legW,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(0xFF28375E),
        start = Offset(pt.x + 9.dp.toPx() + leanPx * 0.3f, baseY - 22.dp.toPx()),
        end = Offset(pt.x + 11.dp.toPx(), rightFootY),
        strokeWidth = legW,
        cap = StrokeCap.Round
    )
    drawCircle(color = lime, radius = 4.6.dp.toPx(), center = Offset(pt.x - 11.dp.toPx(), leftFootY + 1.dp.toPx()))
    drawCircle(color = lime, radius = 4.6.dp.toPx(), center = Offset(pt.x + 11.dp.toPx(), rightFootY + 1.dp.toPx()))

    val torsoW = 34.dp.toPx()
    val torsoH = 34.dp.toPx()
    val torsoTop = baseY - 52.dp.toPx() + recoilY
    val torsoLeft = pt.x - torsoW * 0.5f + leanPx * 0.5f

    // Left arm swinging
    drawLine(
        color = orange,
        start = Offset(torsoLeft + 2.dp.toPx(), torsoTop + 10.dp.toPx()),
        end = Offset(torsoLeft - 7.dp.toPx(), torsoTop + 26.dp.toPx()),
        strokeWidth = 7.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Right arm extended aiming forward
    val gunX = torsoLeft + torsoW + 1.dp.toPx()
    val gunTipY = torsoTop - 19.dp.toPx() + recoilY * 1.4f
    drawLine(
        color = orange,
        start = Offset(torsoLeft + torsoW - 2.dp.toPx(), torsoTop + 10.dp.toPx()),
        end = Offset(gunX, torsoTop - 6.dp.toPx() + recoilY),
        strokeWidth = 7.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Blaster barrel
    drawLine(
        color = Color(0xFFD6E4FF),
        start = Offset(gunX, torsoTop - 6.dp.toPx() + recoilY),
        end = Offset(gunX, gunTipY),
        strokeWidth = 5.2.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Crisp muzzle flash burst when shooting
    if (muzzleFlash > 0.05f || engine.isRapidFireActive) {
        val flashR = (if (engine.isRapidFireActive) 9.dp.toPx() else 7.dp.toPx()) * (0.65f + muzzleFlash * 0.8f)
        drawCircle(
            color = lime.copy(alpha = (0.35f + muzzleFlash * 0.6f).coerceIn(0f, 0.95f)),
            radius = flashR * 1.4f,
            center = Offset(gunX, gunTipY - 2.dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = muzzleFlash.coerceIn(0.2f, 1f)),
            radius = flashR * 0.6f,
            center = Offset(gunX, gunTipY - 2.dp.toPx())
        )
    }

    // Warm orange tactical jacket
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFFFFA94D), orange, Color(0xFFC45200)),
            startY = torsoTop,
            endY = torsoTop + torsoH
        ),
        topLeft = Offset(torsoLeft, torsoTop),
        size = Size(torsoW, torsoH),
        cornerRadius = CornerRadius(12.dp.toPx())
    )
    // Glowing lime back pack / thruster strip
    drawRoundRect(
        color = Color(0xFF171D33),
        topLeft = Offset(pt.x - 10.dp.toPx() + leanPx * 0.55f, torsoTop + 8.dp.toPx()),
        size = Size(20.dp.toPx(), 19.dp.toPx()),
        cornerRadius = CornerRadius(6.dp.toPx())
    )
    drawRoundRect(
        color = lime,
        topLeft = Offset(pt.x - 6.dp.toPx() + leanPx * 0.55f, torsoTop + 12.dp.toPx()),
        size = Size(12.dp.toPx(), 4.dp.toPx()),
        cornerRadius = CornerRadius(2.dp.toPx())
    )

    // Helmet seen from behind with lime glow rim
    val headCenter = Offset(pt.x + leanPx * 0.7f, torsoTop - 10.dp.toPx())
    drawCircle(color = Color(0xFF1B243D), radius = 14.5.dp.toPx(), center = headCenter)
    drawCircle(color = lime, radius = 14.5.dp.toPx(), center = headCenter, style = Stroke(width = 2.dp.toPx()))
    drawArc(
        color = orange,
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(headCenter.x - 10.dp.toPx(), headCenter.y - 10.dp.toPx()),
        size = Size(20.dp.toPx(), 20.dp.toPx()),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    )

    // Hero floating HP bar above helmet
    val hpBarW = 58.dp.toPx()
    val hpBarH = 7.dp.toPx()
    val hpBarLeft = pt.x - hpBarW * 0.5f + leanPx * 0.5f
    val hpBarTop = headCenter.y - 26.dp.toPx()
    val hpRatio = (engine.lives.toFloat() / engine.maxLives.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    drawRoundRect(
        color = Color(0xFF141824),
        topLeft = Offset(hpBarLeft, hpBarTop),
        size = Size(hpBarW, hpBarH),
        cornerRadius = CornerRadius(hpBarH * 0.5f)
    )
    if (hpRatio > 0f) {
        drawRoundRect(
            color = if (engine.lives > 1) lime else orange,
            topLeft = Offset(hpBarLeft + 1.5f, hpBarTop + 1.5f),
            size = Size((hpBarW - 3f) * hpRatio, hpBarH - 3f),
            cornerRadius = CornerRadius(hpBarH * 0.5f)
        )
    }

    // Shield dome
    if (engine.hasShield) {
        val shieldCenter = Offset(pt.x + leanPx * 0.45f, torsoTop + 10.dp.toPx())
        drawCircle(color = cyan.copy(alpha = 0.16f), radius = 44.dp.toPx(), center = shieldCenter)
        drawCircle(color = cyan.copy(alpha = 0.85f), radius = 44.dp.toPx(), center = shieldCenter, style = Stroke(width = 2.4.dp.toPx()))
    }

    // Magnet aura
    if (engine.isMagnetActive) {
        val rad = 38.dp.toPx() + sin(engine.runPhase * 1.4f) * 5.dp.toPx()
        drawOval(
            color = Color(0xFFFFC933).copy(alpha = 0.65f),
            topLeft = Offset(pt.x - rad, pt.y - 22.dp.toPx()),
            size = Size(rad * 2f, 20.dp.toPx()),
            style = Stroke(width = 2.2.dp.toPx())
        )
    }
}

fun randomFxVector(angle: Float, speed: Float): Pair<Float, Float> =
    (cos(angle) * speed) to (sin(angle) * speed)

const val TWO_PI_F: Float = (2.0 * PI).toFloat()
