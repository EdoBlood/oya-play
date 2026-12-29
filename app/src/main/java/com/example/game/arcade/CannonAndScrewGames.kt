package com.example.game.arcade

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.GameLaunchParams
import com.example.game.GameResult
import com.example.game.OyaGamePlugin
import com.example.game.TapEvent
import com.example.game.rememberOyaSoundEffects
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class CannonBlock(
    val id: Int,
    val col: Int,
    var yNorm: Float,
    var hp: Int,
    val color: Color
)

private data class CannonOrb(
    var xNorm: Float,
    var yNorm: Float,
    var vx: Float,
    var vy: Float
)

class CannonBlocksPlugin : OyaGamePlugin {
    override val gameId: String = "cannon_blocks"
    override val displayName: String = "Cannon Blocks"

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
        val textMeasurer: TextMeasurer = rememberTextMeasurer()

        var remainingMs by remember(params.matchId) { mutableLongStateOf(params.timeLimitMs) }
        var score by remember(params.matchId) { mutableIntStateOf(0) }
        var wave by remember(params.matchId) { mutableIntStateOf(1) }
        var isPaused by remember(params.matchId) { mutableStateOf(false) }
        var finished by remember(params.matchId) { mutableStateOf(false) }
        var elapsedPlayMs by remember(params.matchId) { mutableLongStateOf(0L) }
        var frameTick by remember(params.matchId) { mutableIntStateOf(0) }
        var aimAngleRad by remember(params.matchId) { mutableFloatStateOf(-Math.PI.toFloat() / 2f) }
        var fireAccumSec by remember(params.matchId) { mutableFloatStateOf(0f) }
        var nextBlockId by remember(params.matchId) { mutableIntStateOf(1) }

        val blocks = remember(params.matchId) { mutableStateListOf<CannonBlock>() }
        val orbs = remember(params.matchId) { mutableStateListOf<CannonOrb>() }
        val tapRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }
        val palette = remember(accents) { listOf(accents.coral, accents.orange, accents.gold, accents.lime, accents.purple) }

        fun spawnWave(waveNum: Int) {
            val cols = 5
            val rows = 2
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if (rng.nextFloat() < 0.78f) {
                        val hp = (1 + rng.nextInt(3) + (waveNum / 2)).coerceAtMost(9)
                        blocks.add(
                            CannonBlock(
                                id = nextBlockId++,
                                col = c,
                                yNorm = 0.08f + r * 0.10f,
                                hp = hp,
                                color = palette[(c + waveNum) % palette.size]
                            )
                        )
                    }
                }
            }
        }

        LaunchedEffect(params.matchId) {
            if (blocks.isEmpty()) spawnWave(1)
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
                    extra = mapOf("game" to gameId, "wave" to wave)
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

                    // Auto-fire rapid neon cannon orbs
                    fireAccumSec += dtSec
                    if (fireAccumSec >= 0.22f && orbs.size < 18) {
                        fireAccumSec = 0f
                        val speed = 1.25f
                        orbs.add(
                            CannonOrb(
                                xNorm = 0.5f,
                                yNorm = 0.89f,
                                vx = cos(aimAngleRad) * speed,
                                vy = sin(aimAngleRad) * speed
                            )
                        )
                    }

                    // Slow descent of blocks
                    blocks.forEach { it.yNorm += 0.015f * dtSec }
                    if (blocks.any { it.yNorm > 0.80f }) {
                        // Push back cleanly on breach in practice so run continues
                        blocks.clear()
                        wave += 1
                        spawnWave(wave)
                    }

                    // Update orbs & collisions
                    val orbIt = orbs.listIterator()
                    val cols = 5
                    val blockW = 0.17f
                    val blockH = 0.075f
                    while (orbIt.hasNext()) {
                        val orb = orbIt.next()
                        orb.xNorm += orb.vx * dtSec
                        orb.yNorm += orb.vy * dtSec

                        if (orb.xNorm < 0.03f) {
                            orb.xNorm = 0.03f
                            orb.vx = -orb.vx
                        } else if (orb.xNorm > 0.97f) {
                            orb.xNorm = 0.97f
                            orb.vx = -orb.vx
                        }
                        if (orb.yNorm < 0.03f) {
                            orb.yNorm = 0.03f
                            orb.vy = -orb.vy
                        } else if (orb.yNorm > 1.02f) {
                            orbIt.remove()
                            continue
                        }

                        val hitBlock = blocks.firstOrNull { b ->
                            val bx = 0.06f + b.col * (0.88f / cols)
                            val by = b.yNorm
                            orb.xNorm in bx..(bx + blockW) && orb.yNorm in by..(by + blockH)
                        }
                        if (hitBlock != null) {
                            orb.vy = -orb.vy
                            hitBlock.hp -= 1
                            score += 10
                            if (hitBlock.hp <= 0) {
                                blocks.remove(hitBlock)
                                score += 25
                                sfx.playLineClear(1)
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else {
                                sfx.playBlockDrop()
                            }
                            onLiveScoreChange(score)
                            if (blocks.isEmpty()) {
                                wave += 1
                                score += 80
                                sfx.playPowerUp()
                                onLiveScoreChange(score)
                                spawnWave(wave)
                            }
                        }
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
                streak = wave,
                streakLabel = "WAVE",
                remainingSec = ((remainingMs + 999L) / 1000L).toInt(),
                accent = accents.coral,
                isPaused = isPaused,
                onTogglePause = { isPaused = !isPaused }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0E1424))
                    .border(1.dp, accents.coral.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(params.matchId, isPaused, finished) {
                            detectTapGestures { offset ->
                                if (isPaused || finished) return@detectTapGestures
                                val dx = offset.x - (size.width * 0.5f)
                                val dy = offset.y - (size.height * 0.90f)
                                aimAngleRad = atan2(dy, dx).coerceIn(-2.85f, -0.29f)
                                tapRecords.add(TapEvent(elapsedPlayMs, offset.x / size.width, offset.y / size.height, "aim"))
                            }
                        }
                        .pointerInput(params.matchId, isPaused, finished) {
                            detectDragGestures { change, _ ->
                                if (isPaused || finished) return@detectDragGestures
                                change.consume()
                                val dx = change.position.x - (size.width * 0.5f)
                                val dy = change.position.y - (size.height * 0.90f)
                                aimAngleRad = atan2(dy, dx).coerceIn(-2.85f, -0.29f)
                            }
                        }
                ) {
                    @Suppress("UNUSED_EXPRESSION")
                    frameTick

                    val cols = 5
                    val blockW = 0.17f * size.width
                    val blockH = 0.075f * size.height
                    blocks.forEach { b ->
                        val bx = (0.06f + b.col * (0.88f / cols)) * size.width
                        val by = b.yNorm * size.height
                        drawRoundRect(
                            color = b.color.copy(alpha = 0.85f),
                            topLeft = Offset(bx, by),
                            size = Size(blockW, blockH),
                            cornerRadius = CornerRadius(8.dp.toPx())
                        )
                        val label = b.hp.toString()
                        val layout = textMeasurer.measure(
                            text = label,
                            style = TextStyle(color = OyaBackground, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        )
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(bx + (blockW - layout.size.width) / 2f, by + (blockH - layout.size.height) / 2f)
                        )
                    }

                    // Aim line
                    val cannonCenter = Offset(size.width * 0.5f, size.height * 0.90f)
                    val barrelTip = Offset(
                        cannonCenter.x + cos(aimAngleRad) * 34.dp.toPx(),
                        cannonCenter.y + sin(aimAngleRad) * 34.dp.toPx()
                    )
                    drawLine(
                        color = accents.lime.copy(alpha = 0.3f),
                        start = cannonCenter,
                        end = Offset(
                            cannonCenter.x + cos(aimAngleRad) * 180.dp.toPx(),
                            cannonCenter.y + sin(aimAngleRad) * 180.dp.toPx()
                        ),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = accents.orange,
                        start = cannonCenter,
                        end = barrelTip,
                        strokeWidth = 10.dp.toPx()
                    )
                    drawCircle(color = accents.lime, radius = 16.dp.toPx(), center = cannonCenter)

                    orbs.forEach { orb ->
                        drawCircle(
                            color = accents.lime,
                            radius = 6.dp.toPx(),
                            center = Offset(orb.xNorm * size.width, orb.yNorm * size.height)
                        )
                    }
                }

                Text(
                    text = if (isPaused) "PAUSED" else "Drag or tap anywhere to aim cannon • Rapid-fire auto-shoots",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                )
            }

            ArcadeFinishBar(accent = accents.coral, onFinish = { finishNow() })
        }
    }
}

private data class ScrewBolt(
    val id: Int,
    val colorIndex: Int,
    val layer: Int,
    val label: String,
    var removed: Boolean = false
)

class ScrewPuzzlePlugin : OyaGamePlugin {
    override val gameId: String = "screw_puzzle"
    override val displayName: String = "Screw Puzzle"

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

        val boltColors = remember(accents) {
            listOf(accents.gold, accents.lime, accents.coral, accents.purple)
        }
        val boltNames = listOf("GOLD", "LIME", "CORAL", "PURPLE")

        fun buildPuzzle(boardNum: Int): List<ScrewBolt> {
            // 12 bolts across 4 colors (3 each) distributed over 3 stacked layers (4 bolts per layer)
            val colorPool = (0 until 4).flatMap { c -> List(3) { c } }.shuffled(rng)
            return colorPool.mapIndexed { idx, colorIdx ->
                ScrewBolt(
                    id = boardNum * 100 + idx,
                    colorIndex = colorIdx,
                    layer = idx / 4, // Layer 0 is on top, layer 2 at bottom
                    label = boltNames[colorIdx]
                )
            }
        }

        var remainingMs by remember(params.matchId) { mutableLongStateOf(params.timeLimitMs) }
        var score by remember(params.matchId) { mutableIntStateOf(0) }
        var boardsCleared by remember(params.matchId) { mutableIntStateOf(0) }
        var isPaused by remember(params.matchId) { mutableStateOf(false) }
        var finished by remember(params.matchId) { mutableStateOf(false) }
        var elapsedPlayMs by remember(params.matchId) { mutableLongStateOf(0L) }
        var bolts by remember(params.matchId) { mutableStateOf(buildPuzzle(1)) }
        var dock by remember(params.matchId) { mutableStateOf<List<Int>>(emptyList()) }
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
                    extra = mapOf("game" to gameId, "boards" to boardsCleared)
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

        val activeLayer = bolts.filter { !it.removed }.minOfOrNull { it.layer } ?: 0

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ArcadeHudBar(
                score = score,
                streak = boardsCleared,
                streakLabel = "BOARDS",
                remainingSec = ((remainingMs + 999L) / 1000L).toInt(),
                accent = accents.gold,
                isPaused = isPaused,
                onTogglePause = { isPaused = !isPaused }
            )

            // Match Dock (5 slots; 3 matching color bolts clear automatically)
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.gold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SCREW TRAY • Collect 3 matching bolts to clear",
                        style = MaterialTheme.typography.labelSmall,
                        color = accents.gold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (slot in 0 until 5) {
                            val colorIdx = dock.getOrNull(slot)
                            val slotColor = if (colorIdx != null) boltColors[colorIdx] else OyaCardElevated
                            Surface(
                                color = slotColor.copy(alpha = if (colorIdx != null) 0.25f else 1f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .border(
                                        1.5.dp,
                                        if (colorIdx != null) slotColor else accents.border,
                                        RoundedCornerShape(12.dp)
                                    )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (colorIdx != null) {
                                        Icon(
                                            imageVector = Icons.Rounded.Build,
                                            contentDescription = "Docked bolt",
                                            tint = slotColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Layered Plates
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (layer in 0..2) {
                    val layerBolts = bolts.filter { it.layer == layer }
                    val unlocked = layer <= activeLayer
                    val plateCleared = layerBolts.all { it.removed }
                    Surface(
                        color = if (plateCleared) Color(0xFF101626) else if (unlocked) OyaCard else Color(0xFF111625),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .border(
                                1.5.dp,
                                when {
                                    plateCleared -> accents.lime.copy(alpha = 0.2f)
                                    unlocked -> accents.gold.copy(alpha = 0.7f)
                                    else -> accents.border.copy(alpha = 0.5f)
                                },
                                RoundedCornerShape(18.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "PLATE ${layer + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (unlocked && !plateCleared) accents.gold else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = when {
                                        plateCleared -> "DROPPED ✓"
                                        unlocked -> "EXPOSED"
                                        else -> "PINNED BELOW"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (plateCleared) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                layerBolts.forEach { bolt ->
                                    val color = boltColors[bolt.colorIndex]
                                    Surface(
                                        color = if (bolt.removed) Color.Transparent else color.copy(alpha = 0.22f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .border(
                                                2.dp,
                                                if (bolt.removed) accents.border.copy(alpha = 0.25f)
                                                else if (unlocked) color else color.copy(alpha = 0.35f),
                                                CircleShape
                                            )
                                            .clip(CircleShape)
                                            .clickable(enabled = !isPaused && !finished && unlocked && !bolt.removed) {
                                                tapRecords.add(TapEvent(elapsedPlayMs, 0.5f, (layer + 1) / 3f, "unpin"))
                                                val updatedBolts = bolts.map {
                                                    if (it.id == bolt.id) it.copy(removed = true) else it
                                                }
                                                val newDock = (dock + bolt.colorIndex).toMutableList()
                                                val matchColor = newDock.groupingBy { it }.eachCount()
                                                    .entries.firstOrNull { it.value >= 3 }?.key

                                                if (matchColor != null) {
                                                    var removedCount = 0
                                                    newDock.removeAll {
                                                        if (it == matchColor && removedCount < 3) {
                                                            removedCount++
                                                            true
                                                        } else false
                                                    }
                                                    score += 65
                                                    sfx.playLineClear(2)
                                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                } else if (newDock.size >= 5) {
                                                    // Dock full fallback: reset dock with tiny penalty so player keeps practicing
                                                    newDock.clear()
                                                    score = (score - 15).coerceAtLeast(0)
                                                    sfx.playBlockDrop()
                                                } else {
                                                    score += 10
                                                    sfx.playBlockDrop()
                                                }

                                                if (updatedBolts.all { it.removed }) {
                                                    boardsCleared += 1
                                                    score += 120
                                                    sfx.playPowerUp()
                                                    bolts = buildPuzzle(boardsCleared + 1)
                                                    dock = emptyList()
                                                } else {
                                                    bolts = updatedBolts
                                                    dock = newDock
                                                }
                                                onLiveScoreChange(score)
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (!bolt.removed) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Build,
                                                    contentDescription = "${bolt.label} screw",
                                                    tint = if (unlocked) color else color.copy(alpha = 0.4f),
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ArcadeFinishBar(accent = accents.gold, onFinish = { finishNow() })
        }
    }
}
