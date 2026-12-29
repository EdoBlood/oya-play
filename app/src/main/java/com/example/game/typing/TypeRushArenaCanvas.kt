package com.example.game.typing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

data class TypeRushParticle(
    val xNorm: Float,
    val yNorm: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val radiusDp: Float,
    val lifeMs: Long,
    val maxLifeMs: Long
)

data class TypeRushFloatingText(
    val text: String,
    val xNorm: Float,
    val yNorm: Float,
    val color: Color,
    val lifeMs: Long,
    val maxLifeMs: Long
)

private data class StarDot(val x: Float, val y: Float, val sizeDp: Float, val alpha: Float, val speed: Float)
private data class SpeedStreak(val x: Float, val y: Float, val widthRatio: Float, val alpha: Float, val speed: Float)

@Composable
fun TypeRushArenaCanvas(
    words: List<FallingWord>,
    lockedWordId: Int?,
    speedTier: Int,
    speedMultiplier: Float,
    dangerLineFlash: Float,
    worldTimeSec: Float,
    particles: List<TypeRushParticle>,
    floatingTexts: List<TypeRushFloatingText>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    val stars = remember {
        val rng = Random(1337L)
        List(38) {
            StarDot(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                sizeDp = 1.1f + rng.nextFloat() * 1.9f,
                alpha = 0.18f + rng.nextFloat() * 0.45f,
                speed = 0.015f + rng.nextFloat() * 0.045f
            )
        }
    }

    val streaks = remember {
        val rng = Random(2026L)
        List(14) {
            SpeedStreak(
                x = rng.nextFloat(),
                y = 0.06f + rng.nextFloat() * 0.88f,
                widthRatio = 0.09f + rng.nextFloat() * 0.18f,
                alpha = 0.06f + rng.nextFloat() * 0.11f,
                speed = 0.14f + rng.nextFloat() * 0.24f
            )
        }
    }

    val lime = Color(0xFFC6FF00)
    val purple = Color(0xFF8B5CF6)
    val cyan = Color(0xFF38BDF8)
    val coral = Color(0xFFFF4D6D)
    val bgTop = Color(0xFF070B19)
    val bgMid = Color(0xFF0F1A3C)
    val bgBottom = Color(0xFF090F24)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val dangerY = h * TypeRushEngine.DANGER_LINE_Y

        // 1. Deep navy space gradient background
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to bgTop,
                    0.55f to bgMid,
                    1f to bgBottom
                )
            )
        )

        // Subtle accent glow at top/center depending on speed tier
        val auraColor = when (speedTier) {
            3 -> coral.copy(alpha = 0.12f)
            2 -> purple.copy(alpha = 0.14f)
            else -> Color(0xFF2563EB).copy(alpha = 0.13f)
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(auraColor, Color.Transparent),
                center = Offset(w * 0.5f, h * 0.35f),
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = Offset(w * 0.5f, h * 0.35f)
        )

        // 2. Twinkling stars + horizontal motion streaks (accelerate with speed tier!)
        val motionScale = 0.8f + (speedMultiplier - 1f) * 2.2f
        for (star in stars) {
            val twinkle = 0.65f + 0.35f * sin((worldTimeSec * 2.2f + star.x * 12f).toDouble()).toFloat()
            val sy = ((star.y + worldTimeSec * star.speed * motionScale) % 1f) * h
            val sx = star.x * w
            drawCircle(
                color = Color.White.copy(alpha = star.alpha * twinkle),
                radius = star.sizeDp.dp.toPx(),
                center = Offset(sx, sy)
            )
        }

        val streakTint = when (speedTier) {
            3 -> Color(0xFFFF8FA3)
            2 -> Color(0xFFD8B4FE)
            else -> Color(0xFF93C5FD)
        }
        for (streak in streaks) {
            val sw = w * streak.widthRatio * (0.9f + (speedMultiplier - 1f) * 0.65f)
            val startX = ((streak.x + worldTimeSec * streak.speed * motionScale) % 1.35f - 0.25f) * w
            val sy = streak.y * h
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        streakTint.copy(alpha = streak.alpha),
                        Color.Transparent
                    ),
                    startX = startX,
                    endX = startX + sw
                ),
                start = Offset(startX, sy),
                end = Offset(startX + sw, sy),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // 3. Danger zone subtle wash below the line
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    (if (dangerLineFlash > 0.05f) coral else purple).copy(alpha = 0.14f + dangerLineFlash * 0.28f),
                    Color(0xFF050814).copy(alpha = 0.6f)
                ),
                startY = dangerY,
                endY = h
            ),
            topLeft = Offset(0f, dangerY),
            size = Size(w, h - dangerY)
        )

        // Proximity pulse on the danger line when a word gets close
        val closestRatio = (words.maxOfOrNull { it.yNorm } ?: 0f) / TypeRushEngine.DANGER_LINE_Y
        val proximityHeat = ((closestRatio - 0.68f) / 0.32f).coerceIn(0f, 1f)
        val lineColor = when {
            dangerLineFlash > 0.08f -> coral
            proximityHeat > 0.2f -> Color(
                red = 0.49f + 0.51f * proximityHeat,
                green = 0.30f + 0.00f * proximityHeat,
                blue = 1.00f - 0.57f * proximityHeat,
                alpha = 1f
            )
            speedTier == 3 -> coral.copy(alpha = 0.9f)
            speedTier == 2 -> purple
            else -> cyan
        }

        // Soft glow band straddling the thin danger line
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    lineColor.copy(alpha = 0.22f + dangerLineFlash * 0.32f + proximityHeat * 0.18f),
                    Color.Transparent
                ),
                startY = dangerY - 14.dp.toPx(),
                endY = dangerY + 14.dp.toPx()
            ),
            topLeft = Offset(0f, dangerY - 14.dp.toPx()),
            size = Size(w, 28.dp.toPx())
        )

        // The crisp thin danger line itself
        drawLine(
            color = lineColor,
            start = Offset(0f, dangerY),
            end = Offset(w, dangerY),
            strokeWidth = (2.2f + dangerLineFlash * 2.2f).dp.toPx(),
            cap = StrokeCap.Round
        )

        // Subtle dashed echo right underneath for visual crispness
        drawLine(
            color = Color.White.copy(alpha = 0.22f + dangerLineFlash * 0.35f),
            start = Offset(0f, dangerY),
            end = Offset(w, dangerY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), worldTimeSec * 24f)
        )

        // 4. Falling words: hollow outlined letters -> solid neon lime fill as typed!
        val outlineStroke = Stroke(
            width = 2.dp.toPx(),
            join = StrokeJoin.Round,
            cap = StrokeCap.Round
        )
        val fillStyle = TextStyle(
            fontSize = 31.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 1.sp
        )

        for (word in words) {
            val isLocked = word.id == lockedWordId
            val isFlashingTypo = word.typoFlashMs > 0L
            val shakeX = if (isFlashingTypo) {
                sin((word.typoFlashMs.toFloat() / 22f) * PI).toFloat() * 7.dp.toPx()
            } else {
                0f
            }

            val fullMeasure = textMeasurer.measure(word.text, style = fillStyle)
            val wordW = fullMeasure.size.width.toFloat()
            val wordH = fullMeasure.size.height.toFloat()
            val rawCenterX = word.xNorm * w
            val margin = 14.dp.toPx()
            val drawLeft = (rawCenterX - wordW / 2f).coerceIn(margin, (w - wordW - margin).coerceAtLeast(margin)) + shakeX
            val drawTop = (word.yNorm * h - wordH).coerceAtLeast(6.dp.toPx())

            // Subtle target halo & underline for the currently locked word
            if (isLocked) {
                val glowColor = if (isFlashingTypo) coral else lime
                drawRoundRect(
                    color = glowColor.copy(alpha = if (isFlashingTypo) 0.22f else 0.10f),
                    topLeft = Offset(drawLeft - 10.dp.toPx(), drawTop - 4.dp.toPx()),
                    size = Size(wordW + 20.dp.toPx(), wordH + 10.dp.toPx()),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )
                val progressFrac = (word.matchedCount.toFloat() / word.text.length.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                drawLine(
                    color = glowColor.copy(alpha = 0.85f),
                    start = Offset(drawLeft, drawTop + wordH + 3.dp.toPx()),
                    end = Offset(drawLeft + wordW * progressFrac.coerceAtLeast(0.18f), drawTop + wordH + 3.dp.toPx()),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Draw character by character so typed prefix fills solid & remaining stays outlined
            var cursorX = drawLeft
            for (idx in word.text.indices) {
                val chText = word.text[idx].toString()
                val chMeasure = textMeasurer.measure(chText, style = fillStyle)
                val isTyped = idx < word.matchedCount
                val isNext = isLocked && idx == word.matchedCount

                when {
                    isFlashingTypo && isTyped -> {
                        drawText(
                            textLayoutResult = chMeasure,
                            color = coral,
                            topLeft = Offset(cursorX, drawTop)
                        )
                    }
                    isTyped -> {
                        // Solid glowing neon lime fill for matched letters
                        drawText(
                            textLayoutResult = chMeasure,
                            color = lime,
                            topLeft = Offset(cursorX, drawTop)
                        )
                    }
                    isFlashingTypo && isNext -> {
                        drawText(
                            textLayoutResult = chMeasure,
                            color = coral,
                            topLeft = Offset(cursorX, drawTop),
                            drawStyle = outlineStroke
                        )
                    }
                    else -> {
                        // Dark translucent backing keeps outlined word readable over streaks
                        drawText(
                            textLayoutResult = chMeasure,
                            color = bgTop.copy(alpha = 0.65f),
                            topLeft = Offset(cursorX, drawTop)
                        )
                        val strokeColor = when {
                            isNext -> Color.White
                            isLocked -> Color(0xFFE2E8F0)
                            word.yNorm > TypeRushEngine.DANGER_LINE_Y * 0.78f -> Color(0xFFFFB3C1)
                            else -> Color.White.copy(alpha = 0.90f)
                        }
                        drawText(
                            textLayoutResult = chMeasure,
                            color = strokeColor,
                            topLeft = Offset(cursorX, drawTop),
                            drawStyle = outlineStroke
                        )
                    }
                }
                cursorX += chMeasure.size.width.toFloat()
            }
        }

        // 5. Burst particles on word clear
        for (p in particles) {
            val alpha = (p.lifeMs.toFloat() / p.maxLifeMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            drawCircle(
                color = p.color.copy(alpha = alpha),
                radius = (p.radiusDp * (0.4f + 0.6f * alpha)).dp.toPx(),
                center = Offset(p.xNorm * w, p.yNorm * h)
            )
        }

        // 6. Floating score / combo popups
        val floatStyle = TextStyle(
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.SansSerif
        )
        for (ft in floatingTexts) {
            val alpha = (ft.lifeMs.toFloat() / ft.maxLifeMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val measured = textMeasurer.measure(ft.text, style = floatStyle)
            val fx = (ft.xNorm * w - measured.size.width / 2f).coerceIn(12.dp.toPx(), (w - measured.size.width - 12.dp.toPx()).coerceAtLeast(12.dp.toPx()))
            val fy = (ft.yNorm * h - measured.size.height / 2f).coerceAtLeast(12.dp.toPx())
            drawText(
                textLayoutResult = measured,
                color = ft.color.copy(alpha = alpha),
                topLeft = Offset(fx, fy)
            )
        }
    }
}
