package com.example.game.arcade

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.game.GameLaunchParams
import com.example.game.GameResult
import com.example.game.OyaGamePlugin
import com.example.game.TapEvent
import com.example.game.rememberOyaSoundEffects
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import kotlin.math.hypot
import kotlin.random.Random

private data class HoleLoot(
    val id: Int,
    val xNorm: Float,
    val yNorm: Float,
    val tier: Int, // 1 = small gem, 2 = medium block, 3 = big core
    val color: Color
)

class HoleRushPlugin : OyaGamePlugin {
    override val gameId: String = "hole_rush"
    override val displayName: String = "Hole Rush"

    @Composable
    override fun GameCanvas(
        params: GameLaunchParams,
        hapticsEnabled: Boolean,
        onLiveScoreChange: (Int) -> Unit,
        onGameComplete: (GameResult) -> Unit
    ) {
        val accents = LocalOyaColors.current
        val haptics = LocalHapticFeedback.current
        val sfx = rememberOyaSoundEffects(params.soundEnabled)
        val rng = remember(params.randomSeed) { Random(params.randomSeed) }

        var remainingMs by remember(params.matchId) { mutableLongStateOf(params.timeLimitMs) }
        var score by remember(params.matchId) { mutableIntStateOf(0) }
        var holeLevel by remember(params.matchId) { mutableIntStateOf(1) }
        var isPaused by remember(params.matchId) { mutableStateOf(false) }
        var finished by remember(params.matchId) { mutableStateOf(false) }
        var elapsedPlayMs by remember(params.matchId) { mutableLongStateOf(0L) }
        var frameTick by remember(params.matchId) { mutableIntStateOf(0) }

        var holeX by remember(params.matchId) { mutableFloatStateOf(0.5f) }
        var holeY by remember(params.matchId) { mutableFloatStateOf(0.5f) }
        var targetX by remember(params.matchId) { mutableFloatStateOf(0.5f) }
        var targetY by remember(params.matchId) { mutableFloatStateOf(0.5f) }
        var holeRadiusNorm by remember(params.matchId) { mutableFloatStateOf(0.068f) }
        var swallowedCount by remember(params.matchId) { mutableIntStateOf(0) }
        var nextLootId by remember(params.matchId) { mutableIntStateOf(1) }

        val lootItems = remember(params.matchId) { mutableStateListOf<HoleLoot>() }
        val tapRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }

        fun spawnBatch(count: Int) {
            repeat(count) {
                val roll = rng.nextFloat()
                val tier = when {
                    roll < 0.60f -> 1
                    roll < 0.88f -> 2
                    else -> 3
                }
                val color = when (tier) {
                    1 -> accents.lime
                    2 -> accents.orange
                    else -> accents.gold
                }
                lootItems.add(
                    HoleLoot(
                        id = nextLootId++,
                        xNorm = 0.08f + rng.nextFloat() * 0.84f,
                        yNorm = 0.08f + rng.nextFloat() * 0.84f,
                        tier = tier,
                        color = color
                    )
                )
            }
        }

        LaunchedEffect(params.matchId) {
            if (lootItems.isEmpty()) spawnBatch(18)
        }

        fun finishNow() {
            if (finished) return
            finished = true
            sfx.playGameOver()
            onGameComplete(
                GameResult(
                    score = score,
                    timePlayedMs = elapsedPlayMs.coerceAtLeast(1_000L),
                    tapRecord = tapRecords.toList(),
                    extra = mapOf("game" to gameId, "holeLevel" to holeLevel)
                )
            )
        }

        LaunchedEffect(params.matchId, isPaused, finished) {
            if (isPaused || finished) return@LaunchedEffect
            var lastNs = 0L
            while (!isPaused && !finished) {
                withFrameNanos { nowNs ->
                    if (lastNs == 0L) {
                        lastNs = nowNs
                        return@withFrameNanos
                    }
                    val dtMs = ((nowNs - lastNs) / 1_000_000L).coerceIn(1L, 48L)
                    lastNs = nowNs
                    val dtSec = dtMs / 1000f

                    elapsedPlayMs += dtMs
                    remainingMs = (remainingMs - dtMs).coerceAtLeast(0L)
                    if (remainingMs <= 0L) {
                        finishNow()
                        return@withFrameNanos
                    }

                    // Smooth follow toward drag/tap target
                    val follow = (dtSec * 8.5f).coerceAtMost(1f)
                    holeX += (targetX - holeX) * follow
                    holeY += (targetY - holeY) * follow

                    val it = lootItems.listIterator()
                    while (it.hasNext()) {
                        val item = it.next()
                        val reqRadius = when (item.tier) {
                            1 -> 0.025f
                            2 -> 0.078f
                            else -> 0.102f
                        }
                        val dist = hypot(holeX - item.xNorm, holeY - item.yNorm)
                        if (dist <= holeRadiusNorm && holeRadiusNorm >= reqRadius) {
                            it.remove()
                            swallowedCount += 1
                            val pts = when (item.tier) {
                                1 -> 15
                                2 -> 35
                                else -> 75
                            }
                            score += pts
                            holeRadiusNorm = (0.068f + (swallowedCount * 0.0024f)).coerceAtMost(0.155f)
                            val newLevel = 1 + (swallowedCount / 10)
                            if (newLevel > holeLevel) {
                                holeLevel = newLevel
                                sfx.playPowerUp()
                            } else {
                                sfx.playBlockDrop()
                            }
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onLiveScoreChange(score)
                        }
                    }

                    if (lootItems.size < 14) {
                        spawnBatch(8)
                    }
                    frameTick++
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ArcadeHudBar(
                score = score,
                streak = holeLevel,
                streakLabel = "SIZE LVL",
                remainingSec = ((remainingMs + 999L) / 1000L).toInt(),
                accent = accents.lime,
                isPaused = isPaused,
                onTogglePause = { isPaused = !isPaused }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0E1424))
                    .border(1.dp, accents.lime.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(params.matchId, isPaused, finished) {
                            detectTapGestures { offset ->
                                if (isPaused || finished) return@detectTapGestures
                                targetX = (offset.x / size.width).coerceIn(0.06f, 0.94f)
                                targetY = (offset.y / size.height).coerceIn(0.06f, 0.94f)
                                tapRecords.add(TapEvent(elapsedPlayMs, targetX, targetY, "move"))
                            }
                        }
                        .pointerInput(params.matchId, isPaused, finished) {
                            detectDragGestures { change, _ ->
                                if (isPaused || finished) return@detectDragGestures
                                change.consume()
                                targetX = (change.position.x / size.width).coerceIn(0.06f, 0.94f)
                                targetY = (change.position.y / size.height).coerceIn(0.06f, 0.94f)
                            }
                        }
                ) {
                    @Suppress("UNUSED_EXPRESSION")
                    frameTick

                    // Arena grid lines
                    for (i in 1..4) {
                        val x = size.width * (i / 5f)
                        val y = size.height * (i / 5f)
                        drawLine(Color(0xFF1A2238), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                        drawLine(Color(0xFF1A2238), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }

                    // Loot items
                    lootItems.forEach { item ->
                        val ix = item.xNorm * size.width
                        val iy = item.yNorm * size.height
                        val rad = when (item.tier) {
                            1 -> 8.dp.toPx()
                            2 -> 14.dp.toPx()
                            else -> 21.dp.toPx()
                        }
                        val reqRadius = when (item.tier) {
                            1 -> 0.025f
                            2 -> 0.078f
                            else -> 0.102f
                        }
                        val edible = holeRadiusNorm >= reqRadius
                        drawCircle(
                            color = item.color.copy(alpha = if (edible) 0.92f else 0.35f),
                            radius = rad,
                            center = Offset(ix, iy)
                        )
                    }

                    // Vortex Hole
                    val hx = holeX * size.width
                    val hy = holeY * size.height
                    val hRad = holeRadiusNorm * size.width
                    drawCircle(color = accents.lime.copy(alpha = 0.18f), radius = hRad * 1.24f, center = Offset(hx, hy))
                    drawCircle(color = OyaBackground, radius = hRad, center = Offset(hx, hy))
                    drawCircle(color = accents.lime, radius = hRad, center = Offset(hx, hy), style = Stroke(width = 3.5.dp.toPx()))
                }

                Text(
                    text = if (isPaused) "PAUSED" else "Drag or tap to sweep neon loot • Grow to swallow Gold Cores!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp)
                )
            }

            ArcadeFinishBar(accent = accents.lime, onFinish = { finishNow() })
        }
    }
}

