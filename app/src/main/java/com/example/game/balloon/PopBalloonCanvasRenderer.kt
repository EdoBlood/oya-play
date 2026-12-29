package com.example.game.balloon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OyaBackground
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val BalloonOrange = Color(0xFFFF6B00)
internal val BalloonLime = Color(0xFFC8FF00)
internal val BalloonPurple = Color(0xFF8B5CF6)
internal val BalloonCoral = Color(0xFFFF4D6D)
internal val BalloonGold = Color(0xFFFFB830)
internal val BalloonCyan = Color(0xFF38BDF8)
internal val BalloonHazard = Color(0xFFFF2A55)

internal data class BalloonPopRing(
    val xNorm: Float,
    val yNorm: Float,
    val color: Color,
    var life: Float = 1f
)

internal data class BalloonConfetti(
    var xNorm: Float,
    var yNorm: Float,
    var vxNorm: Float,
    var vyNorm: Float,
    val radiusDp: Float,
    val color: Color,
    var remainingMs: Float,
    val totalMs: Float = 460f
)

internal data class BalloonScorePopup(
    val text: String,
    val xNorm: Float,
    val yNorm: Float,
    val color: Color,
    var remainingMs: Float,
    val totalMs: Float = 720f
)

internal fun BalloonType.primaryColor(): Color = when (this) {
    BalloonType.NEON_ORANGE -> BalloonOrange
    BalloonType.NEON_LIME -> BalloonLime
    BalloonType.NEON_PURPLE -> BalloonPurple
    BalloonType.NEON_CORAL -> BalloonCoral
    BalloonType.GOLD_STAR -> BalloonGold
    BalloonType.FREEZE_CLOCK -> BalloonCyan
    BalloonType.MEGA_BURST -> Color(0xFFFFD600)
    BalloonType.SPIKE_HAZARD -> BalloonHazard
}

internal fun DrawScope.drawBalloonArenaBackdrop(
    elapsedSec: Float,
    isFreezeActive: Boolean,
    isFeverActive: Boolean
) {
    val topColor = when {
        isFreezeActive -> Color(0xFF061B2E)
        isFeverActive -> Color(0xFF23110A)
        else -> Color(0xFF070C18)
    }
    val bottomColor = when {
        isFreezeActive -> Color(0xFF0B2F4A)
        isFeverActive -> Color(0xFF1D1022)
        else -> Color(0xFF131B36)
    }
    drawRect(
        brush = Brush.verticalGradient(listOf(topColor, OyaBackground, bottomColor))
    )

    // Subtle rising arena bokeh lights for depth
    val accentGlow = when {
        isFreezeActive -> BalloonCyan
        isFeverActive -> BalloonOrange
        else -> BalloonPurple
    }
    for (i in 0 until 12) {
        val bx = (((i * 89 + 17) % 100) / 100f) * size.width
        val by = (((size.height - (elapsedSec * (14f + (i % 4) * 5f) + i * 93f)) % size.height) + size.height) % size.height
        val radius = (12 + (i % 3) * 10).dp.toPx()
        drawCircle(
            color = accentGlow.copy(alpha = 0.045f),
            radius = radius,
            center = Offset(bx, by)
        )
    }

    // Soft neon stage horizon beam at bottom
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, accentGlow.copy(alpha = 0.14f)),
            startY = size.height * 0.72f,
            endY = size.height
        )
    )
}

internal fun DrawScope.drawNeonBalloon(
    balloon: BalloonEntity,
    elapsedSec: Float
) {
    val cx = balloon.currentXNorm(elapsedSec) * size.width
    val cy = balloon.yNorm * size.height
    val rx = balloon.radiusNorm * size.width
    val ry = if (balloon.isHazard) rx else rx * 1.16f
    val color = balloon.type.primaryColor()
    val pulse = 1f + 0.05f * sin(elapsedSec * 7f + balloon.id)

    if (balloon.isHazard) {
        drawSpikeHazardBalloon(Offset(cx, cy), rx * pulse, elapsedSec + balloon.id)
        return
    }

    // Curved swaying string beneath balloon
    val swayTipX = cx + sin(elapsedSec * 3.8f + balloon.swayPhase) * (rx * 0.35f)
    val stringPath = Path().apply {
        moveTo(cx, cy + ry)
        quadraticTo(
            cx - rx * 0.25f, cy + ry + rx * 0.55f,
            swayTipX, cy + ry + rx * 1.15f
        )
    }
    drawPath(
        path = stringPath,
        color = Color.White.copy(alpha = 0.34f),
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
    )

    // Outer ambient glow halo
    drawOval(
        color = color.copy(alpha = if (balloon.isGold || balloon.isPowerUp) 0.28f else 0.18f),
        topLeft = Offset(cx - rx * 1.24f, cy - ry * 1.20f),
        size = Size(rx * 2.48f, ry * 2.40f)
    )

    // Balloon body with subtle 3D radial highlight
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.55f), color, color.copy(alpha = 0.85f)),
            center = Offset(cx - rx * 0.28f, cy - ry * 0.32f),
            radius = ry * 1.25f
        ),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f)
    )

    // Crisp rim outline
    drawOval(
        color = if (balloon.isPowerUp) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = if (balloon.isPowerUp) 2.2.dp.toPx() else 1.2.dp.toPx())
    )

    // Glossy specular crescent
    drawOval(
        color = Color.White.copy(alpha = 0.52f),
        topLeft = Offset(cx - rx * 0.54f, cy - ry * 0.58f),
        size = Size(rx * 0.34f, ry * 0.42f)
    )

    // Balloon knot at bottom
    val knotPath = Path().apply {
        moveTo(cx - rx * 0.18f, cy + ry + 2.dp.toPx())
        lineTo(cx + rx * 0.18f, cy + ry + 2.dp.toPx())
        lineTo(cx, cy + ry - 3.dp.toPx())
        close()
    }
    drawPath(knotPath, color = color)

    // Center emblem for special balloons
    when (balloon.type) {
        BalloonType.GOLD_STAR -> {
            val outer = rx * 0.52f * pulse
            val inner = outer * 0.45f
            val star = Path()
            for (i in 0 until 10) {
                val angle = -PI / 2.0 + i * (PI / 5.0)
                val r = if (i % 2 == 0) outer else inner
                val px = cx + (cos(angle) * r).toFloat()
                val py = cy + (sin(angle) * r).toFloat()
                if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
            }
            star.close()
            drawPath(star, color = Color.White.copy(alpha = 0.92f))
        }
        BalloonType.FREEZE_CLOCK -> {
            val r = rx * 0.46f * pulse
            for (i in 0..2) {
                val a = i * (PI / 3.0)
                val dx = (cos(a) * r).toFloat()
                val dy = (sin(a) * r).toFloat()
                drawLine(
                    color = Color.White,
                    start = Offset(cx - dx, cy - dy),
                    end = Offset(cx + dx, cy + dy),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawCircle(color = BalloonCyan, radius = r * 0.25f, center = Offset(cx, cy))
        }
        BalloonType.MEGA_BURST -> {
            val s = rx * 0.52f * pulse
            val bolt = Path().apply {
                moveTo(cx + s * 0.12f, cy - s * 0.85f)
                lineTo(cx - s * 0.42f, cy + s * 0.08f)
                lineTo(cx + s * 0.04f, cy + s * 0.08f)
                lineTo(cx - s * 0.16f, cy + s * 0.88f)
                lineTo(cx + s * 0.44f, cy - s * 0.10f)
                lineTo(cx - s * 0.02f, cy - s * 0.10f)
                close()
            }
            drawPath(bolt, color = OyaBackground)
        }
        else -> Unit
    }
}

private fun DrawScope.drawSpikeHazardBalloon(
    center: Offset,
    radius: Float,
    animPhase: Float
) {
    val spikes = 8
    val outer = radius * 1.28f
    val inner = radius * 0.86f
    val spikePath = Path()
    for (i in 0 until spikes * 2) {
        val angle = animPhase * 0.9f + i * (PI / spikes)
        val r = if (i % 2 == 0) outer else inner
        val px = center.x + (cos(angle) * r).toFloat()
        val py = center.y + (sin(angle) * r).toFloat()
        if (i == 0) spikePath.moveTo(px, py) else spikePath.lineTo(px, py)
    }
    spikePath.close()

    drawCircle(BalloonHazard.copy(alpha = 0.26f), radius = outer * 1.08f, center = center)
    drawPath(spikePath, color = Color(0xFF280B16))
    drawPath(spikePath, color = BalloonHazard, style = Stroke(width = 2.6.dp.toPx()))

    // Warning "X" inside hazard core
    val xr = radius * 0.36f
    drawLine(
        color = BalloonHazard,
        start = Offset(center.x - xr, center.y - xr),
        end = Offset(center.x + xr, center.y + xr),
        strokeWidth = 3.2.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = BalloonHazard,
        start = Offset(center.x + xr, center.y - xr),
        end = Offset(center.x - xr, center.y + xr),
        strokeWidth = 3.2.dp.toPx(),
        cap = StrokeCap.Round
    )
}
