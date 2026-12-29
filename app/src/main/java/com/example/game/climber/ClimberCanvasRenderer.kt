package com.example.game.climber

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OyaBackground
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal val NeonGreenBanana = Color(0xFF34FF7A)
internal val NeonRedPepper = Color(0xFFFF2E4C)
internal val NeonLime = Color(0xFFC8FF00)
internal val NeonOrange = Color(0xFFFF6B00)
internal val NeonCoral = Color(0xFFFF4D6D)
internal val NeonGold = Color(0xFFFFB830)
internal val NeonPurple = Color(0xFF8B5CF6)
internal val NeonCyan = Color(0xFF38BDF8)

internal data class ClimberParticle(
    var xNorm: Float,
    var yNorm: Float,
    var vxNorm: Float,
    var vyNorm: Float,
    val radiusDp: Float,
    val color: Color,
    var remainingMs: Float,
    val totalMs: Float = 440f
)

internal data class ClimberPopup(
    val text: String,
    val xNorm: Float,
    val yNorm: Float,
    val color: Color,
    var remainingMs: Float,
    val totalMs: Float = 800f
)

internal fun DrawScope.drawCitySkylineBackdrop(
    heightMeters: Float,
    elapsedSec: Float,
    pepperBoostActive: Boolean
) {
    // Layered atmospheric night sky gradient
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF050814),
                OyaBackground,
                Color(0xFF101933)
            )
        )
    )

    // Subtle distant stars drifting slowly downward
    val starDrift = (heightMeters * 0.45f)
    for (i in 0 until 18) {
        val sx = (((i * 73 + 19) % 100) / 100f) * size.width
        val sy = (((i * 137 + starDrift * 8f) % size.height) + size.height) % size.height
        val twinkle = 0.25f + 0.35f * (0.5f + 0.5f * sin(elapsedSec * 2.2f + i))
        drawCircle(
            color = Color(0xFF93C5FD).copy(alpha = twinkle),
            radius = if (i % 3 == 0) 1.8.dp.toPx() else 1.1.dp.toPx(),
            center = Offset(sx, sy)
        )
    }

    // Parallax darker-blue city silhouettes flanking the neon skyscraper
    val parallaxOffset = (heightMeters * 1.35f) % 64f
    val farColor = Color(0xFF0C1327)
    val nearColor = Color(0xFF121C38)
    val litWindowA = NeonCyan.copy(alpha = 0.16f)
    val litWindowB = NeonPurple.copy(alpha = 0.18f)

    val silhouettes = listOf(
        Triple(0.00f, 0.085f, 0.42f),
        Triple(0.055f, 0.065f, 0.28f),
        Triple(0.875f, 0.065f, 0.33f),
        Triple(0.915f, 0.085f, 0.48f)
    )
    silhouettes.forEachIndexed { idx, (xStart, wNorm, topNorm) ->
        val bx = xStart * size.width
        val bw = wNorm * size.width
        val topY = topNorm * size.height + parallaxOffset * 0.35f
        val bodyColor = if (idx % 2 == 0) farColor else nearColor
        drawRect(
            color = bodyColor,
            topLeft = Offset(bx, topY),
            size = Size(bw, size.height - topY)
        )
        // Neon roofline trim & antenna beacon
        drawLine(
            color = (if (idx % 2 == 0) NeonCyan else NeonPurple).copy(alpha = 0.35f),
            start = Offset(bx, topY),
            end = Offset(bx + bw, topY),
            strokeWidth = 1.5.dp.toPx()
        )
        if (idx == 1 || idx == 2) {
            val beaconX = bx + bw * 0.5f
            val antTop = topY - 18.dp.toPx()
            drawLine(
                color = Color(0xFF283760),
                start = Offset(beaconX, topY),
                end = Offset(beaconX, antTop),
                strokeWidth = 1.5.dp.toPx()
            )
            val pulse = 0.4f + 0.6f * (0.5f + 0.5f * sin(elapsedSec * 4.5f + idx))
            drawCircle(
                color = NeonCoral.copy(alpha = pulse),
                radius = 2.6.dp.toPx(),
                center = Offset(beaconX, antTop)
            )
        }
        // Subtle glowing window strips
        var wy = topY + 12.dp.toPx()
        var row = 0
        while (wy < size.height - 16.dp.toPx()) {
            if ((row + idx) % 3 != 0) {
                drawRect(
                    color = if ((row + idx) % 2 == 0) litWindowA else litWindowB,
                    topLeft = Offset(bx + bw * 0.24f, wy),
                    size = Size(bw * 0.52f, 3.5.dp.toPx())
                )
            }
            wy += 14.dp.toPx()
            row++
        }
    }

    // Pepper Boost overdrive ambient crimson edge glow
    if (pepperBoostActive) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(
                    NeonRedPepper.copy(alpha = 0.28f),
                    Color.Transparent,
                    NeonRedPepper.copy(alpha = 0.26f)
                )
            )
        )
    }
}

internal fun DrawScope.drawSkyscraperTower(
    heightMeters: Float,
    visualLanePos: Float,
    laneFlashStrength: Float,
    textMeasurer: TextMeasurer,
    pepperBoostActive: Boolean,
    shieldActive: Boolean
) {
    val towerLeft = size.width * 0.12f
    val towerWidth = size.width * 0.76f
    val towerRight = towerLeft + towerWidth
    val laneWidth = towerWidth / CLIMBER_LANES.toFloat()

    // Architectural dark glass tower body
    drawRect(
        brush = Brush.horizontalGradient(
            listOf(Color(0xFF0B1122), Color(0xFF131D38), Color(0xFF192646), Color(0xFF0B1122)),
            startX = towerLeft,
            endX = towerRight
        ),
        topLeft = Offset(towerLeft, 0f),
        size = Size(towerWidth, size.height)
    )

    // Subtle glass sheen diagonal streak across curtain wall
    drawLine(
        brush = Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.045f), Color.Transparent)
        ),
        start = Offset(towerLeft + towerWidth * 0.15f, 0f),
        end = Offset(towerLeft + towerWidth * 0.85f, size.height),
        strokeWidth = 36.dp.toPx()
    )

    // Subtle spotlight beam on the active runner lane
    val activeLaneLeft = towerLeft + visualLanePos.coerceIn(0f, (CLIMBER_LANES - 1).toFloat()) * laneWidth
    val laneHighlightAlpha = (0.06f + laneFlashStrength * 0.12f).coerceIn(0f, 0.22f)
    val laneHighlightColor = when {
        pepperBoostActive -> NeonRedPepper
        shieldActive -> NeonGreenBanana
        else -> NeonLime
    }
    drawRect(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, laneHighlightColor.copy(alpha = laneHighlightAlpha), Color.Transparent),
            startX = activeLaneLeft,
            endX = activeLaneLeft + laneWidth
        ),
        topLeft = Offset(activeLaneLeft, 0f),
        size = Size(laneWidth, size.height)
    )

    // Scrolling structural floor seams every 5m & altitude milestone tags every 10m
    val metersVisible = 26f
    val pxPerMeter = size.height / metersVisible
    val playerScreenY = size.height * 0.78f
    val bottomVisibleM = heightMeters - (size.height - playerScreenY) / pxPerMeter
    val topVisibleM = heightMeters + playerScreenY / pxPerMeter

    val firstFloorM = ((bottomVisibleM / 5f).toInt() * 5).coerceAtLeast(0)
    var m = firstFloorM
    while (m <= topVisibleM + 5f) {
        val y = playerScreenY - (m - heightMeters) * pxPerMeter
        if (y in -24f..(size.height + 24f)) {
            val isTenM = m % 10 == 0
            drawLine(
                color = if (isTenM) NeonLime.copy(alpha = 0.28f) else Color(0xFF1D2A4A),
                start = Offset(towerLeft, y),
                end = Offset(towerRight, y),
                strokeWidth = if (isTenM) 1.6.dp.toPx() else 1.dp.toPx()
            )
            if (isTenM && m > 0) {
                val label = textMeasurer.measure(
                    text = "${m}m",
                    style = TextStyle(
                        color = NeonLime.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
                val pillW = label.size.width + 10.dp.toPx()
                val pillH = label.size.height + 4.dp.toPx()
                val pillTop = y - pillH - 3.dp.toPx()
                drawRoundRect(
                    color = Color(0xCC0A0E1A),
                    topLeft = Offset(towerLeft + 6.dp.toPx(), pillTop),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                drawRoundRect(
                    color = NeonLime.copy(alpha = 0.45f),
                    topLeft = Offset(towerLeft + 6.dp.toPx(), pillTop),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawText(label, topLeft = Offset(towerLeft + 11.dp.toPx(), pillTop + 2.dp.toPx()))
            }
        }
        m += 5
    }

    // Lane dividers (crisp dashed vertical neon tracks)
    for (i in 1 until CLIMBER_LANES) {
        val lx = towerLeft + laneWidth * i
        drawLine(
            color = Color(0xFF26365E),
            start = Offset(lx, 0f),
            end = Offset(lx, size.height),
            strokeWidth = 1.5.dp.toPx()
        )
    }

    // Neon Skyscraper Edge Rails (Electric Lime left, OYA Orange right) + scrolling chevrons
    val leftRailColor = if (pepperBoostActive) NeonRedPepper else NeonLime
    val rightRailColor = if (pepperBoostActive) NeonRedPepper else NeonOrange
    drawLine(leftRailColor.copy(alpha = 0.22f), Offset(towerLeft, 0f), Offset(towerLeft, size.height), strokeWidth = 11.dp.toPx())
    drawLine(leftRailColor, Offset(towerLeft, 0f), Offset(towerLeft, size.height), strokeWidth = 3.5.dp.toPx())

    drawLine(rightRailColor.copy(alpha = 0.22f), Offset(towerRight, 0f), Offset(towerRight, size.height), strokeWidth = 11.dp.toPx())
    drawLine(rightRailColor, Offset(towerRight, 0f), Offset(towerRight, size.height), strokeWidth = 3.5.dp.toPx())

    val rungSpacingM = 2.5f
    val firstRung = ((bottomVisibleM / rungSpacingM).toInt() * rungSpacingM)
    var rm = firstRung
    while (rm <= topVisibleM + rungSpacingM) {
        val ry = playerScreenY - (rm - heightMeters) * pxPerMeter
        if (ry in 0f..size.height) {
            drawLine(
                color = leftRailColor.copy(alpha = 0.65f),
                start = Offset(towerLeft - 5.dp.toPx(), ry),
                end = Offset(towerLeft + 4.dp.toPx(), ry),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = rightRailColor.copy(alpha = 0.65f),
                start = Offset(towerRight - 4.dp.toPx(), ry),
                end = Offset(towerRight + 5.dp.toPx(), ry),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        rm += rungSpacingM
    }

    // Fast upward motion blur streaks during Pepper Boost Overdrive
    if (pepperBoostActive) {
        val streakPhase = (heightMeters * 16f) % 80f
        for (i in 0..9) {
            val sx = towerLeft + ((i + 0.5f) / 10f) * towerWidth
            val sy = ((i * 97f + streakPhase * 8f) % size.height)
            drawLine(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, NeonRedPepper.copy(alpha = 0.65f), Color.White.copy(alpha = 0.35f)),
                    startY = sy,
                    endY = sy + 64.dp.toPx()
                ),
                start = Offset(sx, sy),
                end = Offset(sx, sy + 64.dp.toPx()),
                strokeWidth = 2.8.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

internal fun DrawScope.drawClimberCollectible(
    item: ClimberItem,
    center: Offset,
    elapsedSec: Float
) {
    val pulse = 1f + 0.09f * sin(elapsedSec * 7.5f + item.id)
    when (item.type) {
        ClimberItemType.NEON_ORB -> {
            val r = 10.5.dp.toPx() * pulse
            drawCircle(NeonLime.copy(alpha = 0.2f), radius = r * 1.65f, center = center)
            drawCircle(NeonLime, radius = r, center = center)
            drawCircle(
                color = NeonLime.copy(alpha = 0.7f),
                radius = r * 1.3f,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawCircle(Color.White.copy(alpha = 0.75f), radius = r * 0.34f, center = center - Offset(r * 0.28f, r * 0.28f))
        }
        ClimberItemType.GOLD_STAR -> {
            val outer = 15.dp.toPx() * pulse
            val inner = outer * 0.46f
            drawCircle(NeonGold.copy(alpha = 0.26f), radius = outer * 1.45f, center = center)
            val starPath = Path()
            for (i in 0 until 10) {
                val angle = -PI / 2.0 + i * (PI / 5.0)
                val r = if (i % 2 == 0) outer else inner
                val px = center.x + (cos(angle) * r).toFloat()
                val py = center.y + (sin(angle) * r).toFloat()
                if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
            }
            starPath.close()
            drawPath(starPath, color = NeonGold)
            drawPath(starPath, color = Color.White.copy(alpha = 0.55f), style = Stroke(width = 1.4.dp.toPx()))
        }
        ClimberItemType.BANANA_SHIELD -> {
            val r = 16.dp.toPx() * pulse
            drawCircle(NeonGreenBanana.copy(alpha = 0.22f), radius = r * 1.5f, center = center)
            drawCircle(
                color = NeonGreenBanana.copy(alpha = 0.65f),
                radius = r * 1.22f,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
            val path = Path().apply {
                moveTo(center.x - r * 0.52f, center.y + r * 0.52f)
                quadraticTo(
                    center.x + r * 0.92f, center.y + r * 0.14f,
                    center.x + r * 0.34f, center.y - r * 0.82f
                )
                quadraticTo(
                    center.x + r * 0.32f, center.y + r * 0.04f,
                    center.x - r * 0.52f, center.y + r * 0.52f
                )
                close()
            }
            drawPath(path, color = NeonGreenBanana)
            drawPath(path, color = Color.White.copy(alpha = 0.65f), style = Stroke(width = 1.4.dp.toPx()))
        }
        ClimberItemType.PEPPER_BOOST -> {
            val r = 16.dp.toPx() * pulse
            drawCircle(NeonRedPepper.copy(alpha = 0.30f), radius = r * 1.6f, center = center)
            drawCircle(NeonGold.copy(alpha = 0.25f), radius = r * 1.1f, center = center)
            val pepperBody = Path().apply {
                moveTo(center.x - r * 0.22f, center.y - r * 0.5f)
                quadraticTo(
                    center.x + r * 0.68f, center.y - r * 0.22f,
                    center.x + r * 0.16f, center.y + r * 0.86f
                )
                quadraticTo(
                    center.x - r * 0.56f, center.y + r * 0.14f,
                    center.x - r * 0.22f, center.y - r * 0.5f
                )
                close()
            }
            drawPath(pepperBody, color = NeonRedPepper)
            drawPath(pepperBody, color = Color.White.copy(alpha = 0.45f), style = Stroke(width = 1.3.dp.toPx()))
            drawLine(
                color = NeonLime,
                start = Offset(center.x - r * 0.15f, center.y - r * 0.52f),
                end = Offset(center.x + r * 0.14f, center.y - r * 0.88f),
                strokeWidth = 3.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

internal fun DrawScope.drawClimberObstacle(
    obs: ClimberObstacle,
    towerLeft: Float,
    laneWidth: Float,
    y: Float,
    elapsedSec: Float
) {
    when (obs.type) {
        ClimberObstacleType.MOVING_PLATFORM -> {
            val centerLane = obs.currentLaneCenter(elapsedSec)
            val cx = towerLeft + (centerLane + 0.5f) * laneWidth
            val pw = laneWidth * 0.88f
            val ph = 16.dp.toPx()
            // Outer hazard glow
            drawRoundRect(
                color = NeonOrange.copy(alpha = 0.26f),
                topLeft = Offset(cx - pw / 2f - 4.dp.toPx(), y - ph / 2f - 4.dp.toPx()),
                size = Size(pw + 8.dp.toPx(), ph + 8.dp.toPx()),
                cornerRadius = CornerRadius(9.dp.toPx())
            )
            // Brushed titanium platform body with Neon Orange border
            drawRoundRect(
                color = Color(0xFF1F2437),
                topLeft = Offset(cx - pw / 2f, y - ph / 2f),
                size = Size(pw, ph),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
            drawRoundRect(
                color = NeonOrange,
                topLeft = Offset(cx - pw / 2f, y - ph / 2f),
                size = Size(pw, ph),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = Stroke(width = 2.4.dp.toPx())
            )
            // Center warning stripe
            drawLine(
                color = NeonGold,
                start = Offset(cx - pw * 0.28f, y),
                end = Offset(cx + pw * 0.28f, y),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        ClimberObstacleType.LASER_BEAM -> {
            val startX = towerLeft + obs.baseLane * laneWidth + 6.dp.toPx()
            val beamW = obs.spanLanes * laneWidth - 12.dp.toPx()
            val pulse = 0.72f + 0.28f * sin(elapsedSec * 13f + obs.phaseOffset)
            drawRoundRect(
                color = NeonCoral.copy(alpha = 0.34f * pulse),
                topLeft = Offset(startX, y - 10.dp.toPx()),
                size = Size(beamW, 20.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx())
            )
            drawRoundRect(
                color = NeonCoral,
                topLeft = Offset(startX, y - 4.dp.toPx()),
                size = Size(beamW, 8.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawLine(
                color = Color.White.copy(alpha = 0.85f * pulse),
                start = Offset(startX + 4.dp.toPx(), y),
                end = Offset(startX + beamW - 4.dp.toPx(), y),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Emitter caps
            drawCircle(Color(0xFF28324E), radius = 6.dp.toPx(), center = Offset(startX, y))
            drawCircle(NeonCoral, radius = 3.2.dp.toPx(), center = Offset(startX, y))
            drawCircle(Color(0xFF28324E), radius = 6.dp.toPx(), center = Offset(startX + beamW, y))
            drawCircle(NeonCoral, radius = 3.2.dp.toPx(), center = Offset(startX + beamW, y))
        }
        ClimberObstacleType.FALLING_DEBRIS -> {
            val cx = towerLeft + (obs.baseLane + 0.5f) * laneWidth
            val sz = 16.dp.toPx()
            // Downward kinetic trail above debris so player spots it early
            drawLine(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, NeonCoral.copy(alpha = 0.6f))
                ),
                start = Offset(cx, y - sz * 2.6f),
                end = Offset(cx, y - sz * 0.6f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            val diamond = Path().apply {
                moveTo(cx, y - sz)
                lineTo(cx + sz * 0.78f, y)
                lineTo(cx, y + sz)
                lineTo(cx - sz * 0.78f, y)
                close()
            }
            drawPath(diamond, color = NeonCoral.copy(alpha = 0.34f))
            drawPath(diamond, color = Color(0xFFFF3864), style = Stroke(width = 3.dp.toPx()))
            drawCircle(color = NeonGold, radius = 4.2.dp.toPx(), center = Offset(cx, y))
        }
    }
}

internal fun DrawScope.drawAthleticParkourClimber(
    center: Offset,
    elapsedSec: Float,
    leanRatio: Float,
    isFast: Boolean,
    shieldActive: Boolean,
    pepperActive: Boolean,
    isInvulnerable: Boolean
) {
    if (isInvulnerable && ((elapsedSec * 18f).toInt() % 2 == 0) && !pepperActive) return

    val strideSpeed = if (pepperActive) 24f else if (isFast) 17f else 11f
    val stride = sin(elapsedSec * strideSpeed)
    val tiltDeg = (leanRatio.coerceIn(-1f, 1f)) * 18f

    // Pepper Boost overdrive plasma trail
    if (pepperActive) {
        for (ghost in 1..2) {
            drawCircle(
                color = NeonRedPepper.copy(alpha = 0.22f / ghost),
                radius = (20 - ghost * 3).dp.toPx(),
                center = Offset(center.x, center.y + ghost * 22.dp.toPx())
            )
        }
    }

    withTransform({
        rotate(degrees = tiltDeg, pivot = center)
    }) {
        // Thruster plume during fast climb or Pepper Boost
        if (pepperActive || isFast) {
            val flameColor = if (pepperActive) NeonRedPepper else NeonLime
            val flameLen = if (pepperActive) 44.dp.toPx() else 22.dp.toPx()
            drawOval(
                color = flameColor.copy(alpha = 0.55f),
                topLeft = Offset(center.x - (if (pepperActive) 15.dp.toPx() else 9.dp.toPx()), center.y + 12.dp.toPx()),
                size = Size(if (pepperActive) 30.dp.toPx() else 18.dp.toPx(), flameLen)
            )
            drawOval(
                color = NeonGold.copy(alpha = 0.85f),
                topLeft = Offset(center.x - 6.dp.toPx(), center.y + 14.dp.toPx()),
                size = Size(12.dp.toPx(), flameLen * 0.6f)
            )
        }

        // Flowing headband / scarf
        val scarfColor = if (pepperActive) NeonRedPepper else NeonOrange
        drawLine(
            color = scarfColor,
            start = Offset(center.x + 4.dp.toPx(), center.y - 16.dp.toPx()),
            end = Offset(center.x + 17.dp.toPx() + stride * 4.dp.toPx(), center.y - 5.dp.toPx()),
            strokeWidth = 4.2.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Articulated arms
        val limbAccent = if (pepperActive) NeonGold else NeonLime
        drawLine(
            color = limbAccent,
            start = Offset(center.x - 8.dp.toPx(), center.y - 6.dp.toPx()),
            end = Offset(center.x - 14.dp.toPx(), center.y - 19.dp.toPx() + stride * 6.dp.toPx()),
            strokeWidth = 4.6.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = limbAccent,
            start = Offset(center.x + 8.dp.toPx(), center.y - 6.dp.toPx()),
            end = Offset(center.x + 14.dp.toPx(), center.y - 19.dp.toPx() - stride * 6.dp.toPx()),
            strokeWidth = 4.6.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Articulated runner legs
        drawLine(
            color = Color(0xFFE2E8F0),
            start = Offset(center.x - 5.dp.toPx(), center.y + 8.dp.toPx()),
            end = Offset(center.x - 10.dp.toPx(), center.y + 22.dp.toPx() - stride * 5.dp.toPx()),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFE2E8F0),
            start = Offset(center.x + 5.dp.toPx(), center.y + 8.dp.toPx()),
            end = Offset(center.x + 10.dp.toPx(), center.y + 22.dp.toPx() + stride * 5.dp.toPx()),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Athletic cyber-parkour suit torso + OYA neon chest stripe
        drawRoundRect(
            color = Color(0xFF192544),
            topLeft = Offset(center.x - 9.5.dp.toPx(), center.y - 10.dp.toPx()),
            size = Size(19.dp.toPx(), 21.dp.toPx()),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
        drawRoundRect(
            color = if (pepperActive) NeonRedPepper else NeonLime,
            topLeft = Offset(center.x - 3.dp.toPx(), center.y - 8.dp.toPx()),
            size = Size(6.dp.toPx(), 15.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx())
        )

        // Stylized athlete head + glowing visor
        drawCircle(
            color = Color(0xFF4A2B18),
            radius = 8.8.dp.toPx(),
            center = Offset(center.x, center.y - 18.5.dp.toPx())
        )
        drawRoundRect(
            color = if (pepperActive) NeonRedPepper else NeonLime,
            topLeft = Offset(center.x - 7.dp.toPx(), center.y - 21.5.dp.toPx()),
            size = Size(14.dp.toPx(), 5.dp.toPx()),
            cornerRadius = CornerRadius(2.5.dp.toPx())
        )
    }

    // Rotating Banana Shield dome
    if (shieldActive) {
        val shieldRadius = 31.dp.toPx()
        drawCircle(
            color = NeonGreenBanana.copy(alpha = 0.14f),
            radius = shieldRadius,
            center = center
        )
        drawCircle(
            color = NeonGreenBanana.copy(alpha = 0.85f),
            radius = shieldRadius,
            center = center,
            style = Stroke(width = 2.4.dp.toPx())
        )
        val rotAngle = (elapsedSec * 140f) % 360f
        drawArc(
            color = Color.White.copy(alpha = 0.85f),
            startAngle = rotAngle,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(center.x - shieldRadius - 3.dp.toPx(), center.y - shieldRadius - 3.dp.toPx()),
            size = Size((shieldRadius + 3.dp.toPx()) * 2f, (shieldRadius + 3.dp.toPx()) * 2f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = NeonGreenBanana,
            startAngle = rotAngle + 180f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(center.x - shieldRadius - 3.dp.toPx(), center.y - shieldRadius - 3.dp.toPx()),
            size = Size((shieldRadius + 3.dp.toPx()) * 2f, (shieldRadius + 3.dp.toPx()) * 2f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }

    // Avoid unused warning for abs if future effects need it
    abs(tiltDeg)
}
