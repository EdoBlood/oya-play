package com.example.game.arcade

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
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
import kotlin.random.Random

private data class ColorOption(
    val name: String,
    val color: Color
)

class ColorTapPlugin : OyaGamePlugin {
    override val gameId: String = "color_tap"
    override val displayName: String = "Color Tap"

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

        val options = remember(accents) {
            listOf(
                ColorOption("LIME", accents.lime),
                ColorOption("ORANGE", accents.orange),
                ColorOption("CORAL", accents.coral),
                ColorOption("GOLD", accents.gold),
                ColorOption("PURPLE", accents.purple),
                ColorOption("CYAN", Color(0xFF22D3EE))
            )
        }

        var remainingMs by remember(params.matchId) { mutableLongStateOf(params.timeLimitMs) }
        var score by remember(params.matchId) { mutableIntStateOf(0) }
        var streak by remember(params.matchId) { mutableIntStateOf(0) }
        var isPaused by remember(params.matchId) { mutableStateOf(false) }
        var finished by remember(params.matchId) { mutableStateOf(false) }
        var elapsedPlayMs by remember(params.matchId) { mutableLongStateOf(0L) }

        var targetIndex by remember(params.matchId) { mutableIntStateOf(rng.nextInt(options.size)) }
        var wordIndex by remember(params.matchId) { mutableIntStateOf(targetIndex) }
        var roundMsLeft by remember(params.matchId) { mutableLongStateOf(2400L) }
        var roundMaxMs by remember(params.matchId) { mutableLongStateOf(2400L) }
        var tileOrder by remember(params.matchId) { mutableStateOf(options.indices.shuffled(rng)) }
        val tapRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }

        fun nextRound() {
            targetIndex = rng.nextInt(options.size)
            val useStroopDecoy = streak >= 4 && rng.nextFloat() < 0.6f
            wordIndex = if (useStroopDecoy) rng.nextInt(options.size) else targetIndex
            val speedFactor = (2400L - (streak * 60L)).coerceIn(1150L, 2400L)
            roundMaxMs = speedFactor
            roundMsLeft = speedFactor
            tileOrder = options.indices.shuffled(rng)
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
                    extra = mapOf("game" to gameId)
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
                    val dtMs = ((nowNs - lastNs) / 1_000_000L).coerceIn(1L, 64L)
                    lastNs = nowNs
                    elapsedPlayMs += dtMs
                    remainingMs = (remainingMs - dtMs).coerceAtLeast(0L)
                    if (remainingMs <= 0L) {
                        finishNow()
                        return@withFrameNanos
                    }
                    roundMsLeft -= dtMs
                    if (roundMsLeft <= 0L) {
                        streak = 0
                        nextRound()
                    }
                }
            }
        }

        val target = options[targetIndex]
        val wordOption = options[wordIndex]

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ArcadeHudBar(
                score = score,
                streak = streak,
                remainingSec = ((remainingMs + 999L) / 1000L).toInt(),
                accent = accents.coral,
                isPaused = isPaused,
                onTogglePause = { isPaused = !isPaused }
            )

            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, target.color.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "MATCH THE RING COLOR",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = target.color,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.size(64.dp)
                    ) {}
                    Text(
                        text = wordOption.name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = target.color
                    )
                    LinearProgressIndicator(
                        progress = { (roundMsLeft.toFloat() / roundMaxMs.toFloat()).coerceIn(0f, 1f) },
                        color = target.color,
                        trackColor = Color(0xFF1F2840),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                tileOrder.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { optIdx ->
                            val opt = options[optIdx]
                            Surface(
                                color = opt.color.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .border(2.dp, opt.color, RoundedCornerShape(18.dp))
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable(enabled = !isPaused && !finished) {
                                        tapRecords.add(TapEvent(elapsedPlayMs, 0.5f, 0.5f, opt.name))
                                        if (optIdx == targetIndex) {
                                            streak += 1
                                            score += 20 + (streak.coerceAtMost(10) * 4)
                                            sfx.playLineClear(streak.coerceAtMost(5))
                                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else {
                                            streak = 0
                                            score = (score - 10).coerceAtLeast(0)
                                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        onLiveScoreChange(score)
                                        nextRound()
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = opt.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = opt.color
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ArcadeFinishBar(accent = accents.coral, onFinish = { finishNow() })
        }
    }
}
