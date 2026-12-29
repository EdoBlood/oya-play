package com.example.game.balloon

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.game.GameLaunchParams
import com.example.game.GameResult
import com.example.game.OyaGamePlugin
import com.example.game.TapEvent
import com.example.game.rememberOyaSoundEffects
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class PopTheBalloonPlugin : OyaGamePlugin {
    override val gameId: String = "pop_the_balloon"
    override val displayName: String = "Pop the Balloon"

    @Composable
    override fun GameCanvas(
        params: GameLaunchParams,
        hapticsEnabled: Boolean,
        onLiveScoreChange: (Int) -> Unit,
        onGameComplete: (GameResult) -> Unit
    ) {
        PopBalloonScreen(
            params = params,
            hapticsEnabled = hapticsEnabled,
            onLiveScoreChange = onLiveScoreChange,
            onGameComplete = onGameComplete
        )
    }
}

@Composable
fun PopBalloonScreen(
    params: GameLaunchParams,
    hapticsEnabled: Boolean,
    onLiveScoreChange: (Int) -> Unit,
    onGameComplete: (GameResult) -> Unit
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    val sfx = rememberOyaSoundEffects(enabled = params.soundEnabled)

    val engine = remember(params.matchId, params.randomSeed, params.timeLimitMs) {
        PopBalloonEngine(randomSeed = params.randomSeed, timeLimitMs = params.timeLimitMs)
    }
    val fxRng = remember(params.randomSeed) { Random(params.randomSeed xor 0xBADC0FEL) }

    val tapRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }
    val rings = remember(params.matchId) { mutableStateListOf<BalloonPopRing>() }
    val confetti = remember(params.matchId) { mutableStateListOf<BalloonConfetti>() }
    val popups = remember(params.matchId) { mutableStateListOf<BalloonScorePopup>() }

    var isPaused by remember(params.matchId) { mutableStateOf(false) }
    var submitted by remember(params.matchId) { mutableStateOf(false) }
    var frameTick by remember(params.matchId) { mutableIntStateOf(0) }
    var lastReportedScore by remember(params.matchId) { mutableIntStateOf(0) }
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val currentOnLiveScoreChange by rememberUpdatedState(onLiveScoreChange)
    val currentOnGameComplete by rememberUpdatedState(onGameComplete)

    fun emitConfetti(xNorm: Float, yNorm: Float, color: Color, count: Int) {
        repeat(count) {
            val angle = fxRng.nextFloat() * (2f * PI.toFloat())
            val speed = 0.16f + fxRng.nextFloat() * 0.34f
            confetti.add(
                BalloonConfetti(
                    xNorm = xNorm,
                    yNorm = yNorm,
                    vxNorm = cos(angle) * speed,
                    vyNorm = sin(angle) * speed + 0.14f,
                    radiusDp = 2.5f + fxRng.nextFloat() * 3f,
                    color = color,
                    remainingMs = 460f
                )
            )
        }
    }

    fun finishMatchNow() {
        if (submitted) return
        submitted = true
        engine.forceEndManual()
        sfx.playGameOver()
        currentOnGameComplete(
            GameResult(
                score = engine.score,
                timePlayedMs = engine.activePlayTimeMs.coerceAtLeast(1_000L),
                tapRecord = tapRecords.toList(),
                extra = mapOf(
                    "game" to "pop_the_balloon",
                    "poppedCount" to engine.poppedCount,
                    "goldPopped" to engine.goldPoppedCount,
                    "bestCombo" to engine.bestCombo,
                    "accuracyPct" to engine.accuracyPercent,
                    "powerUpsUsed" to engine.powerUpsUsed,
                    "livesRemaining" to engine.lives
                )
            )
        )
    }

    LaunchedEffect(params.matchId, isPaused, submitted) {
        if (isPaused || submitted) return@LaunchedEffect
        var lastNs = 0L
        while (!isPaused && !submitted && !engine.isGameOver) {
            withFrameNanos { nowNs ->
                if (lastNs == 0L) {
                    lastNs = nowNs
                    return@withFrameNanos
                }
                val dtMs = ((nowNs - lastNs) / 1_000_000L).coerceIn(1L, 64L)
                lastNs = nowNs
                val dtSec = dtMs / 1000f

                val ended = engine.step(dtMs)

                val ringIt = rings.listIterator()
                while (ringIt.hasNext()) {
                    val r = ringIt.next()
                    r.life -= dtSec * 3.1f
                    if (r.life <= 0f) ringIt.remove()
                }

                val cIt = confetti.listIterator()
                while (cIt.hasNext()) {
                    val c = cIt.next()
                    c.remainingMs -= dtMs
                    if (c.remainingMs <= 0f) {
                        cIt.remove()
                    } else {
                        c.xNorm += c.vxNorm * dtSec
                        c.yNorm += c.vyNorm * dtSec
                    }
                }

                val pIt = popups.listIterator()
                while (pIt.hasNext()) {
                    val pop = pIt.next()
                    pop.remainingMs -= dtMs
                    if (pop.remainingMs <= 0f) pIt.remove()
                }

                if (engine.score != lastReportedScore) {
                    lastReportedScore = engine.score
                    onLiveScoreChange(engine.score)
                }

                frameTick++

                if (ended || engine.isGameOver) {
                    finishMatchNow()
                }
            }
        }
    }

    val remainingSec = ((engine.remainingTimeMs + 999L) / 1000L).toInt()
    val mins = remainingSec / 60
    val secs = remainingSec % 60
    val showHint = engine.activePlayTimeMs < 3_000L && !isPaused

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Cockpit Top HUD
        Surface(
            color = OyaCard,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.2.dp,
                    when {
                        engine.isFreezeActive -> BalloonCyan
                        engine.isFeverActive -> BalloonOrange
                        else -> accents.orange.copy(alpha = 0.55f)
                    },
                    RoundedCornerShape(18.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF151C32),
                                when {
                                    engine.isFreezeActive -> BalloonCyan.copy(alpha = 0.14f)
                                    engine.isFeverActive -> BalloonOrange.copy(alpha = 0.14f)
                                    else -> OyaCard
                                }
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("SCORE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = engine.score.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = accents.lime
                        )
                    }
                    if (engine.isFreezeActive || engine.isFeverActive) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = (if (engine.isFreezeActive) BalloonCyan else BalloonOrange).copy(alpha = 0.2f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (engine.isFreezeActive) "FREEZE" else "FEVER",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (engine.isFreezeActive) BalloonCyan else BalloonOrange,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("COMBO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "${engine.combo}x",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (engine.isFeverActive) BalloonOrange else accents.gold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (i in 1..BALLOON_MAX_LIVES) {
                        Icon(
                            imageVector = if (i <= engine.lives) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Life $i",
                            tint = if (i <= engine.lives) accents.coral else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("TIME", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = String.format("%d:%02d", mins, secs),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (remainingSec <= 15) accents.coral else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = OyaCardElevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.border(1.dp, accents.border, RoundedCornerShape(12.dp))
                    ) {
                        IconButton(
                            onClick = { if (!submitted) isPaused = !isPaused },
                            modifier = Modifier.testTag("balloon_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (isPaused) "Resume" else "Pause",
                                tint = accents.orange
                            )
                        }
                    }
                }
            }
        }

        // 2. Pure Touch Balloon Arena Canvas
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .border(
                    width = if (engine.isFreezeActive || engine.isFeverActive) 2.2.dp else 1.4.dp,
                    color = when {
                        engine.damageFlashMs > 0L -> BalloonHazard
                        engine.isFreezeActive -> BalloonCyan
                        engine.isFeverActive -> BalloonOrange
                        else -> accents.orange.copy(alpha = 0.45f)
                    },
                    shape = RoundedCornerShape(24.dp)
                )
        ) {
            val arenaWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val arenaHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val aspectHOverW = arenaHeightPx / arenaWidthPx

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(params.matchId) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (isPaused || submitted || engine.isGameOver) continue
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val liveAspect = h / w
                                for (change in event.changes) {
                                    if (!change.changedToDownIgnoreConsumed()) continue
                                    change.consume()
                                    val offset = change.position
                                    val xNorm = (offset.x / w).coerceIn(0f, 1f)
                                    val yNorm = (offset.y / h).coerceIn(0f, 1f)
                                    val res = engine.onTap(xNorm, yNorm, liveAspect)
                                    tapRecords.add(
                                        TapEvent(
                                            timestampOffsetMs = engine.activePlayTimeMs,
                                            xNorm = xNorm,
                                            yNorm = yNorm,
                                            action = when {
                                                !res.hit -> "miss"
                                                res.tookDamage -> "hazard"
                                                res.triggeredMegaBurst -> "mega"
                                                res.triggeredFreeze -> "freeze"
                                                else -> "pop"
                                            }
                                        )
                                    )

                                    if (res.hit && res.poppedBalloon != null) {
                                        val elapsedSec = engine.activePlayTimeMs / 1000f
                                        val bx = res.poppedBalloon.currentXNorm(elapsedSec)
                                        val by = res.poppedBalloon.yNorm
                                        val bColor = res.poppedBalloon.type.primaryColor()
                                        rings.add(BalloonPopRing(bx, by, bColor))

                                        if (res.tookDamage) {
                                            emitConfetti(bx, by, BalloonHazard, 12)
                                            popups.add(BalloonScorePopup("-1 LIFE • ${res.pointsDelta}", bx, by, BalloonHazard, 800f))
                                            if (currentHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        } else {
                                            emitConfetti(bx, by, bColor, if (res.poppedBalloon.isPowerUp) 14 else 8)
                                            res.chainPopped.forEach { cp ->
                                                val cx = cp.currentXNorm(elapsedSec)
                                                rings.add(BalloonPopRing(cx, cp.yNorm, cp.type.primaryColor()))
                                                emitConfetti(cx, cp.yNorm, cp.type.primaryColor(), 5)
                                            }
                                            val popupText = when {
                                                res.triggeredMegaBurst -> "MEGA +${res.pointsDelta}!"
                                                res.triggeredFreeze -> "FREEZE 3s!"
                                                res.poppedBalloon.isGold -> "GOLD +${res.pointsDelta}!"
                                                else -> "+${res.pointsDelta}"
                                            }
                                            popups.add(BalloonScorePopup(popupText, bx, by, bColor, 680f))

                                            if (res.poppedBalloon.isGold || res.poppedBalloon.isPowerUp) {
                                                sfx.playPowerUp()
                                                if (currentHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            } else {
                                                sfx.playLineClear(res.comboAfter.coerceAtMost(5))
                                                if (currentHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }

                                        if (engine.score != lastReportedScore) {
                                            lastReportedScore = engine.score
                                            currentOnLiveScoreChange(engine.score)
                                        }
                                        if (res.gameEnded || engine.isGameOver) {
                                            finishMatchNow()
                                        }
                                    } else {
                                        rings.add(BalloonPopRing(xNorm, yNorm, Color.White.copy(alpha = 0.35f), life = 0.6f))
                                    }
                                    // Trigger immediate visual update on finger-down
                                    frameTick++
                                }
                            }
                        }
                    }
            ) {
                @Suppress("UNUSED_EXPRESSION")
                frameTick

                val elapsedSec = engine.activePlayTimeMs / 1000f
                drawBalloonArenaBackdrop(
                    elapsedSec = elapsedSec,
                    isFreezeActive = engine.isFreezeActive,
                    isFeverActive = engine.isFeverActive
                )

                engine.balloons.forEach { b ->
                    drawNeonBalloon(balloon = b, elapsedSec = elapsedSec)
                }

                rings.forEach { r ->
                    val center = Offset(r.xNorm * size.width, r.yNorm * size.height)
                    val radius = (1f - r.life) * size.width * 0.14f + 8.dp.toPx()
                    drawCircle(
                        color = r.color.copy(alpha = r.life.coerceIn(0f, 1f)),
                        radius = radius,
                        center = center,
                        style = Stroke(width = (3f * r.life).coerceAtLeast(1f).dp.toPx())
                    )
                }

                confetti.forEach { c ->
                    val alpha = (c.remainingMs / c.totalMs).coerceIn(0f, 1f)
                    drawCircle(
                        color = c.color.copy(alpha = alpha),
                        radius = c.radiusDp.dp.toPx(),
                        center = Offset(c.xNorm * size.width, c.yNorm * size.height)
                    )
                }

                if (engine.damageFlashMs > 0L) {
                    val alpha = (engine.damageFlashMs / 460f).coerceIn(0f, 1f) * 0.32f
                    drawRect(color = BalloonHazard.copy(alpha = alpha))
                }
                if (engine.megaFlashMs > 0L) {
                    val alpha = (engine.megaFlashMs / 380f).coerceIn(0f, 1f) * 0.25f
                    drawRect(color = BalloonGold.copy(alpha = alpha))
                }
            }

            // Floating score popups
            popups.forEach { pop ->
                val progress = 1f - (pop.remainingMs / pop.totalMs).coerceIn(0f, 1f)
                val yPx = (pop.yNorm * arenaHeightPx - progress * 52f).roundToInt().coerceIn(10, (arenaHeightPx - 32f).roundToInt().coerceAtLeast(10))
                val xPx = (pop.xNorm * arenaWidthPx - 54f).roundToInt().coerceIn(8, (arenaWidthPx - 116f).roundToInt().coerceAtLeast(8))
                Text(
                    text = pop.text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = pop.color.copy(alpha = (1f - progress * 0.65f).coerceIn(0f, 1f)),
                    modifier = Modifier.offset { IntOffset(xPx, yPx) }
                )
            }

            // Subtle auto-fading gameplay tip
            androidx.compose.animation.AnimatedVisibility(
                visible = showHint,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                Surface(
                    color = OyaBackground.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(1.dp, accents.orange.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = accents.orange, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Pop Gold & Power Balloons • Avoid Red Spikes!",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            // Local Pause Overlay
            if (isPaused) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OyaBackground.copy(alpha = 0.95f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = OyaCard,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .padding(20.dp)
                            .border(1.dp, accents.orange.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("ARENA PAUSED", style = MaterialTheme.typography.headlineMedium, color = accents.orange)
                            Text(
                                text = "Your local timer is paused. Tap Resume to keep popping.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { isPaused = false },
                                colors = ButtonDefaults.buttonColors(containerColor = accents.orange, contentColor = OyaBackground),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("RESUME POPPING", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    isPaused = false
                                    finishMatchNow()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Finish & Submit Score", color = accents.lime)
                            }
                        }
                    }
                }
            }
        }

        // 3. Bottom Auto Power-Up + Match Telemetry Dock
        Surface(
            color = OyaCard,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accents.border, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (engine.isFreezeActive) BalloonCyan.copy(alpha = 0.16f) else OyaCardElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .border(1.dp, if (engine.isFreezeActive) BalloonCyan else Color(0xFF27324F), RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AcUnit,
                                    contentDescription = "Freeze Clock",
                                    tint = if (engine.isFreezeActive) BalloonCyan else BalloonCyan.copy(alpha = 0.55f),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "FREEZE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (engine.isFreezeActive) BalloonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (engine.isFreezeActive) String.format("%.1fs", engine.freezeRemainingMs / 1000f) else "AUTO",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (engine.isFreezeActive) BalloonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = {
                                if (engine.isFreezeActive) (engine.freezeRemainingMs.toFloat() / FREEZE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                                else 0f
                            },
                            color = BalloonCyan,
                            trackColor = Color(0xFF1A2238),
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                        )
                    }
                }

                BalloonDockChip(
                    icon = Icons.Rounded.Bolt,
                    label = "POPPED",
                    value = engine.poppedCount.toString(),
                    accent = accents.lime,
                    modifier = Modifier.weight(0.9f)
                )
                BalloonDockChip(
                    icon = Icons.Rounded.LocalFireDepartment,
                    label = "ACC",
                    value = "${engine.accuracyPercent}%",
                    accent = if (engine.accuracyPercent >= 85) accents.gold else accents.orange,
                    modifier = Modifier.weight(0.9f)
                )
            }
        }
    }
}

@Composable
private fun BalloonDockChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = OyaCardElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, Color(0xFF27324F), RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Column(horizontalAlignment = Alignment.Start) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent)
            }
        }
    }
}
