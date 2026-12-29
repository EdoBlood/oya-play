package com.example.game.arcade

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.game.GameLaunchParams
import com.example.game.GameResult
import com.example.game.OyaGamePlugin
import com.example.game.TapEvent
import com.example.game.rememberOyaSoundEffects
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaCardElevated
import kotlinx.coroutines.delay
import kotlin.random.Random

private data class MemoryTile(
    val pairId: Int,
    val icon: ImageVector,
    val accent: Color,
    var revealed: Boolean = false,
    var matched: Boolean = false
)

class MemoryMatchPlugin : OyaGamePlugin {
    override val gameId: String = "memory_match"
    override val displayName: String = "Memory Match"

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

        val icons = remember(accents) {
            listOf(
                Icons.Rounded.EmojiEvents to accents.gold,
                Icons.Rounded.Bolt to accents.lime,
                Icons.Rounded.Diamond to Color(0xFF22D3EE),
                Icons.Rounded.LocalFireDepartment to accents.orange,
                Icons.Rounded.Favorite to accents.coral,
                Icons.Rounded.Shield to accents.purple,
                Icons.Rounded.MusicNote to accents.gold,
                Icons.Rounded.Star to accents.lime
            )
        }

        fun buildDeck(): List<MemoryTile> {
            val doubled = (0 until 8).flatMap { idx ->
                val (icon, color) = icons[idx]
                listOf(
                    MemoryTile(pairId = idx, icon = icon, accent = color),
                    MemoryTile(pairId = idx, icon = icon, accent = color)
                )
            }
            return doubled.shuffled(rng)
        }

        var remainingMs by remember(params.matchId) { mutableLongStateOf(params.timeLimitMs) }
        var score by remember(params.matchId) { mutableIntStateOf(0) }
        var streak by remember(params.matchId) { mutableIntStateOf(0) }
        var boardsCleared by remember(params.matchId) { mutableIntStateOf(0) }
        var isPaused by remember(params.matchId) { mutableStateOf(false) }
        var finished by remember(params.matchId) { mutableStateOf(false) }
        var elapsedPlayMs by remember(params.matchId) { mutableLongStateOf(0L) }
        var lockInput by remember(params.matchId) { mutableStateOf(false) }
        var firstIdx by remember(params.matchId) { mutableStateOf<Int?>(null) }
        var secondIdx by remember(params.matchId) { mutableStateOf<Int?>(null) }
        var tiles by remember(params.matchId) { mutableStateOf(buildDeck()) }
        val tapRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }

        fun finishNow() {
            if (finished) return
            finished = true
            sfx.playGameOver()
            onGameComplete(
                GameResult(
                    score = score,
                    timePlayedMs = elapsedPlayMs.coerceAtLeast(1_000L),
                    tapRecord = tapRecords.toList(),
                    extra = mapOf("game" to gameId, "boardsCleared" to boardsCleared)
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
                    if (remainingMs <= 0L) finishNow()
                }
            }
        }

        LaunchedEffect(firstIdx, secondIdx) {
            val a = firstIdx
            val b = secondIdx
            if (a != null && b != null) {
                lockInput = true
                delay(420L)
                val list = tiles.toMutableList()
                if (list[a].pairId == list[b].pairId) {
                    list[a] = list[a].copy(matched = true, revealed = true)
                    list[b] = list[b].copy(matched = true, revealed = true)
                    streak += 1
                    score += 40 + (streak.coerceAtMost(8) * 10)
                    sfx.playLineClear(streak.coerceAtMost(5))
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (list.all { it.matched }) {
                        boardsCleared += 1
                        score += 120
                        sfx.playPowerUp()
                        tiles = buildDeck()
                    } else {
                        tiles = list
                    }
                } else {
                    list[a] = list[a].copy(revealed = false)
                    list[b] = list[b].copy(revealed = false)
                    streak = 0
                    tiles = list
                }
                firstIdx = null
                secondIdx = null
                lockInput = false
                onLiveScoreChange(score)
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
                streak = streak,
                remainingSec = ((remainingMs + 999L) / 1000L).toInt(),
                accent = accents.purple,
                isPaused = isPaused,
                onTogglePause = { isPaused = !isPaused }
            )

            Text(
                text = "Boards Cleared: $boardsCleared • Pair all 8 Adinkra & arcade symbols",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0 until 4) {
                            val idx = row * 4 + col
                            val tile = tiles[idx]
                            val shown = tile.revealed || tile.matched
                            Surface(
                                color = if (shown) tile.accent.copy(alpha = 0.2f) else OyaCardElevated,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .border(
                                        1.5.dp,
                                        if (tile.matched) accents.lime else if (shown) tile.accent else accents.border,
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = !isPaused && !finished && !lockInput && !shown) {
                                        tapRecords.add(TapEvent(elapsedPlayMs, col / 4f, row / 4f, "flip"))
                                        val next = tiles.toMutableList()
                                        next[idx] = tile.copy(revealed = true)
                                        tiles = next
                                        sfx.playBlockDrop()
                                        if (firstIdx == null) {
                                            firstIdx = idx
                                        } else if (secondIdx == null && idx != firstIdx) {
                                            secondIdx = idx
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (shown) {
                                        Icon(
                                            imageVector = tile.icon,
                                            contentDescription = "Card symbol",
                                            tint = tile.accent,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = "Hidden card",
                                            tint = accents.purple.copy(alpha = 0.45f),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ArcadeFinishBar(accent = accents.purple, onFinish = { finishNow() })
        }
    }
}
