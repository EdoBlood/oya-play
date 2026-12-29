package com.example.game.climber

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowUp
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class ClimberPlugin : OyaGamePlugin {
    override val gameId: String = "sky_climber"
    override val displayName: String = "Climber"

    @Composable
    override fun GameCanvas(
        params: GameLaunchParams,
        hapticsEnabled: Boolean,
        onLiveScoreChange: (Int) -> Unit,
        onGameComplete: (GameResult) -> Unit
    ) {
        ClimberScreen(
            params = params,
            hapticsEnabled = hapticsEnabled,
            onLiveScoreChange = onLiveScoreChange,
            onGameComplete = onGameComplete
        )
    }
}

@Composable
fun ClimberScreen(
    params: GameLaunchParams,
    hapticsEnabled: Boolean,
    onLiveScoreChange: (Int) -> Unit,
    onGameComplete: (GameResult) -> Unit
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val soundEffects = rememberOyaSoundEffects(enabled = params.soundEnabled)
    val textMeasurer: TextMeasurer = rememberTextMeasurer()

    val engine = remember(params.matchId, params.randomSeed, params.timeLimitMs) {
        ClimberEngine(randomSeed = params.randomSeed, timeLimitMs = params.timeLimitMs)
    }
    val fxRng = remember(params.randomSeed) { Random(params.randomSeed xor 0x654321L) }

    val tapRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }
    val particles = remember(params.matchId) { mutableStateListOf<ClimberParticle>() }
    val popups = remember(params.matchId) { mutableStateListOf<ClimberPopup>() }

    var isPaused by remember(params.matchId) { mutableStateOf(false) }
    var submitted by remember(params.matchId) { mutableStateOf(false) }
    var frameTick by remember(params.matchId) { mutableIntStateOf(0) }
    var visualLanePos by remember(params.matchId) { mutableFloatStateOf(1f) }
    var laneFlashStrength by remember(params.matchId) { mutableFloatStateOf(0f) }
    var lastReportedScore by remember(params.matchId) { mutableIntStateOf(0) }

    fun recordTap(xNorm: Float, yNorm: Float, action: String) {
        tapRecords.add(
            TapEvent(
                timestampOffsetMs = engine.activePlayTimeMs,
                xNorm = xNorm.coerceIn(0f, 1f),
                yNorm = yNorm.coerceIn(0f, 1f),
                action = action
            )
        )
    }

    fun emitParticles(xNorm: Float, yNorm: Float, color: Color, count: Int) {
        repeat(count) {
            val angle = fxRng.nextFloat() * (2f * Math.PI.toFloat())
            val speed = 0.22f + fxRng.nextFloat() * 0.35f
            particles.add(
                ClimberParticle(
                    xNorm = xNorm,
                    yNorm = yNorm,
                    vxNorm = cos(angle) * speed,
                    vyNorm = sin(angle) * speed + 0.18f,
                    radiusDp = 2.5f + fxRng.nextFloat() * 2.5f,
                    color = color,
                    remainingMs = 440f
                )
            )
        }
    }

    fun finishMatchNow() {
        if (submitted) return
        submitted = true
        soundEffects.playGameOver()
        onGameComplete(
            GameResult(
                score = engine.score,
                timePlayedMs = engine.activePlayTimeMs.coerceAtLeast(1_000L),
                tapRecord = tapRecords.toList(),
                extra = mapOf(
                    "game" to "sky_climber",
                    "heightReached" to engine.maxHeightMeters.toInt(),
                    "itemsCollected" to engine.itemsCollected,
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
                val dtMs = ((nowNs - lastNs) / 1_000_000L).coerceIn(1L, 48L)
                lastNs = nowNs
                val dtSec = dtMs / 1000f

                val event = engine.step(dtMs)

                val targetLane = engine.playerLane.toFloat()
                visualLanePos += (targetLane - visualLanePos) * (dtSec * 15f).coerceAtMost(1f)
                laneFlashStrength = (laneFlashStrength - dtSec * 3.5f).coerceAtLeast(0f)

                event.collectedItems.forEach { item ->
                    val xNorm = 0.12f + ((item.lane + 0.5f) / CLIMBER_LANES.toFloat()) * 0.76f
                    val yNorm = 0.74f
                    when (item.type) {
                        ClimberItemType.NEON_ORB -> {
                            soundEffects.playBlockDrop()
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            emitParticles(xNorm, yNorm, NeonLime, 6)
                            popups.add(ClimberPopup("+10", xNorm, yNorm, NeonLime, 650f))
                        }
                        ClimberItemType.GOLD_STAR -> {
                            soundEffects.playLineClear(2)
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            emitParticles(xNorm, yNorm, NeonGold, 10)
                            popups.add(ClimberPopup("+50", xNorm, yNorm, NeonGold, 800f))
                        }
                        ClimberItemType.BANANA_SHIELD -> {
                            soundEffects.playPowerUp()
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            emitParticles(xNorm, yNorm, NeonGreenBanana, 12)
                            popups.add(ClimberPopup("SHIELD 6s!", 0.5f, 0.65f, NeonGreenBanana, 900f))
                        }
                        ClimberItemType.PEPPER_BOOST -> {
                            soundEffects.playPowerUp()
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            emitParticles(xNorm, yNorm, NeonRedPepper, 14)
                            popups.add(ClimberPopup("PEPPER BOOST!", 0.5f, 0.62f, NeonRedPepper, 950f))
                        }
                    }
                }

                if (event.pepperBoostEndedBonusAwarded) {
                    soundEffects.playLineClear(4)
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    popups.add(ClimberPopup("+150 BOOST!", 0.5f, 0.56f, NeonGold, 1000f))
                }

                if (event.shieldAbsorbedHit) {
                    soundEffects.playBlockDrop()
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    val xNorm = 0.12f + ((visualLanePos + 0.5f) / CLIMBER_LANES.toFloat()) * 0.76f
                    emitParticles(xNorm, 0.76f, NeonGreenBanana, 12)
                    popups.add(ClimberPopup("SHIELD SAVED!", 0.5f, 0.70f, NeonGreenBanana, 850f))
                }

                if (event.tookDamage) {
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    val xNorm = 0.12f + ((visualLanePos + 0.5f) / CLIMBER_LANES.toFloat()) * 0.76f
                    emitParticles(xNorm, 0.78f, NeonCoral, 10)
                    popups.add(ClimberPopup("-1 LIFE", 0.5f, 0.72f, NeonCoral, 850f))
                }

                val pIt = particles.listIterator()
                while (pIt.hasNext()) {
                    val p = pIt.next()
                    p.remainingMs -= dtMs
                    if (p.remainingMs <= 0f) {
                        pIt.remove()
                    } else {
                        p.xNorm += p.vxNorm * dtSec
                        p.yNorm += p.vyNorm * dtSec
                    }
                }

                val popIt = popups.listIterator()
                while (popIt.hasNext()) {
                    val pop = popIt.next()
                    pop.remainingMs -= dtMs
                    if (pop.remainingMs <= 0f) popIt.remove()
                }

                if (engine.score != lastReportedScore) {
                    lastReportedScore = engine.score
                    onLiveScoreChange(engine.score)
                }

                frameTick++

                if (engine.isGameOver) {
                    finishMatchNow()
                }
            }
        }
    }

    val remainingSec = ((engine.remainingTimeMs + 999L) / 1000L).toInt()
    val mins = remainingSec / 60
    val secs = remainingSec % 60
    val swipeThresholdPx = with(density) { 28.dp.toPx() }
    val showTouchHint = engine.activePlayTimeMs < 2_800L && !isPaused

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Upgraded Cockpit Top HUD
        Surface(
            color = OyaCard,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.2.dp,
                    when {
                        engine.isPepperBoostActive -> NeonRedPepper
                        engine.isBananaShieldActive -> NeonGreenBanana
                        else -> accents.lime.copy(alpha = 0.5f)
                    },
                    RoundedCornerShape(18.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF141C32),
                                if (engine.isPepperBoostActive) NeonRedPepper.copy(alpha = 0.14f) else OyaCard
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Score & active overdrive pill
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(
                                text = "SCORE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = engine.score.toString(),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = accents.lime
                            )
                        }
                        if (engine.isPepperBoostActive || engine.isClimbingFast) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = (if (engine.isPepperBoostActive) NeonRedPepper else accents.lime).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = if (engine.isPepperBoostActive) "OVERDRIVE" else "TURBO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (engine.isPepperBoostActive) NeonRedPepper else accents.lime,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    // Elevation meter
                    Surface(
                        color = OyaCardElevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.border(1.dp, accents.orange.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardDoubleArrowUp,
                                contentDescription = "Height",
                                tint = accents.orange,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "${engine.maxHeightMeters.toInt()}m",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = accents.orange
                            )
                        }
                    }

                    // 3 Lives with Shield Halo indicator
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (engine.isBananaShieldActive) NeonGreenBanana.copy(alpha = 0.14f)
                                else Color.Transparent
                            )
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        for (i in 1..CLIMBER_MAX_LIVES) {
                            Icon(
                                imageVector = if (i <= engine.lives) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Life $i",
                                tint = when {
                                    i <= engine.lives && engine.isBananaShieldActive -> NeonGreenBanana
                                    i <= engine.lives -> accents.coral
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Timer + Pause button
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "TIME",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                modifier = Modifier.testTag("climber_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (isPaused) "Resume" else "Pause",
                                    tint = accents.lime
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pure Touch Skyscraper Play Canvas (No on-screen directional buttons)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .border(
                    width = if (engine.isPepperBoostActive) 2.5.dp else 1.5.dp,
                    color = when {
                        engine.damageFlashMs > 0L -> NeonCoral
                        engine.isPepperBoostActive -> NeonRedPepper
                        engine.isBananaShieldActive -> NeonGreenBanana
                        else -> accents.border
                    },
                    shape = RoundedCornerShape(24.dp)
                )
        ) {
            val arenaWidthPx = constraints.maxWidth.toFloat()
            val arenaHeightPx = constraints.maxHeight.toFloat()

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(params.matchId, isPaused, submitted) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (isPaused || submitted || engine.isGameOver) return@awaitEachGesture

                            val startPos = down.position
                            var swipedHorizontal = false
                            engine.isClimbingFast = true

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) {
                                    engine.isClimbingFast = false
                                    if (!swipedHorizontal) {
                                        val isLeftHalf = startPos.x < size.width / 2f
                                        val moved = if (isLeftHalf) engine.moveLeft() else engine.moveRight()
                                        if (moved) laneFlashStrength = 1f
                                        recordTap(
                                            startPos.x / size.width,
                                            startPos.y / size.height,
                                            if (isLeftHalf) "tap_left" else "tap_right"
                                        )
                                    }
                                    break
                                }

                                if (change.positionChanged()) {
                                    val dx = change.position.x - startPos.x
                                    val dy = change.position.y - startPos.y
                                    if (!swipedHorizontal && abs(dx) >= swipeThresholdPx && abs(dx) > abs(dy)) {
                                        swipedHorizontal = true
                                        val moved = if (dx < 0f) engine.moveLeft() else engine.moveRight()
                                        if (moved) laneFlashStrength = 1f
                                        recordTap(
                                            change.position.x / size.width,
                                            change.position.y / size.height,
                                            if (dx < 0f) "swipe_left" else "swipe_right"
                                        )
                                    } else if (dy <= -swipeThresholdPx) {
                                        engine.isClimbingFast = true
                                    }
                                    change.consume()
                                }
                            }
                        }
                    }
            ) {
                @Suppress("UNUSED_EXPRESSION")
                frameTick

                val elapsedSec = engine.activePlayTimeMs / 1000f
                val towerLeft = size.width * 0.12f
                val towerWidth = size.width * 0.76f
                val laneWidth = towerWidth / CLIMBER_LANES.toFloat()
                val metersVisible = 26f
                val pxPerMeter = size.height / metersVisible
                val playerScreenY = size.height * 0.78f

                drawCitySkylineBackdrop(
                    heightMeters = engine.heightMeters,
                    elapsedSec = elapsedSec,
                    pepperBoostActive = engine.isPepperBoostActive
                )
                drawSkyscraperTower(
                    heightMeters = engine.heightMeters,
                    visualLanePos = visualLanePos,
                    laneFlashStrength = laneFlashStrength,
                    textMeasurer = textMeasurer,
                    pepperBoostActive = engine.isPepperBoostActive,
                    shieldActive = engine.isBananaShieldActive
                )

                engine.items.forEach { item ->
                    if (!item.collected) {
                        val y = playerScreenY - (item.heightM - engine.heightMeters) * pxPerMeter
                        if (y in -40f..(size.height + 40f)) {
                            val cx = towerLeft + (item.lane + 0.5f) * laneWidth
                            drawClimberCollectible(item = item, center = Offset(cx, y), elapsedSec = elapsedSec)
                        }
                    }
                }

                engine.obstacles.forEach { obs ->
                    if (!obs.consumed) {
                        val y = playerScreenY - (obs.heightM - engine.heightMeters) * pxPerMeter
                        if (y in -40f..(size.height + 40f)) {
                            drawClimberObstacle(
                                obs = obs,
                                towerLeft = towerLeft,
                                laneWidth = laneWidth,
                                y = y,
                                elapsedSec = elapsedSec
                            )
                        }
                    }
                }

                val playerCenterX = towerLeft + (visualLanePos + 0.5f) * laneWidth
                val leanRatio = (engine.playerLane.toFloat() - visualLanePos).coerceIn(-1f, 1f)
                drawAthleticParkourClimber(
                    center = Offset(playerCenterX, playerScreenY),
                    elapsedSec = elapsedSec,
                    leanRatio = leanRatio,
                    isFast = engine.isClimbingFast,
                    shieldActive = engine.isBananaShieldActive,
                    pepperActive = engine.isPepperBoostActive,
                    isInvulnerable = engine.invulnerableMs > 0L
                )

                particles.forEach { p ->
                    val alpha = (p.remainingMs / p.totalMs).coerceIn(0f, 1f)
                    drawCircle(
                        color = p.color.copy(alpha = alpha),
                        radius = p.radiusDp.dp.toPx(),
                        center = Offset(p.xNorm * size.width, p.yNorm * size.height)
                    )
                }

                if (engine.damageFlashMs > 0L) {
                    val alpha = (engine.damageFlashMs / 420f).coerceIn(0f, 1f) * 0.30f
                    drawRect(color = NeonCoral.copy(alpha = alpha))
                }
            }

            // Floating score / power-up popups
            popups.forEach { pop ->
                val progress = 1f - (pop.remainingMs / pop.totalMs).coerceIn(0f, 1f)
                val yPx = (pop.yNorm * arenaHeightPx - progress * 54f).roundToInt().coerceAtLeast(12)
                val xPx = (pop.xNorm * arenaWidthPx - 60f).roundToInt().coerceIn(8, (arenaWidthPx - 120f).roundToInt().coerceAtLeast(8))
                Text(
                    text = pop.text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = pop.color.copy(alpha = (1f - progress * 0.7f).coerceIn(0f, 1f)),
                    modifier = Modifier.offset { IntOffset(xPx, yPx) }
                )
            }

            // Subtle auto-fading touch gesture hint during opening moments
            androidx.compose.animation.AnimatedVisibility(
                visible = showTouchHint,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                Surface(
                    color = OyaBackground.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(1.dp, accents.lime.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = accents.lime, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Tap or Swipe Left/Right • Hold to Turbo Climb",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            // Solid Local Pause Overlay
            if (isPaused) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OyaBackground.copy(alpha = 0.94f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = OyaCard,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .padding(20.dp)
                            .border(1.dp, accents.lime.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("LOCAL PAUSE", style = MaterialTheme.typography.headlineMedium, color = accents.lime)
                            Text(
                                text = "Your local timer is paused. Tap Resume to keep climbing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { isPaused = false },
                                colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("RESUME CLIMB", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = {
                                    isPaused = false
                                    engine.forceEndManual()
                                    finishMatchNow()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Finish & Submit Score", color = accents.orange)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Auto Power-Up + Touch Boost Status Dock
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
                AutoPowerUpStatusPill(
                    title = "BANANA",
                    active = engine.isBananaShieldActive,
                    remainingMs = engine.bananaShieldRemainingMs,
                    totalMs = BANANA_SHIELD_DURATION_MS,
                    accent = NeonGreenBanana,
                    icon = Icons.Rounded.Shield,
                    modifier = Modifier.weight(1f)
                )
                AutoPowerUpStatusPill(
                    title = "PEPPER",
                    active = engine.isPepperBoostActive,
                    remainingMs = engine.pepperBoostRemainingMs,
                    totalMs = PEPPER_BOOST_DURATION_MS,
                    accent = NeonRedPepper,
                    icon = Icons.Rounded.LocalFireDepartment,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (engine.isClimbingFast) accents.lime.copy(alpha = 0.18f) else OyaCardElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .width(84.dp)
                        .border(
                            1.dp,
                            if (engine.isClimbingFast) accents.lime else Color(0xFF27324F),
                            RoundedCornerShape(12.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(
                                    if (engine.isClimbingFast) accents.lime else Color(0xFF1F2A46)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Turbo boost",
                                tint = if (engine.isClimbingFast) OyaBackground else accents.lime,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = if (engine.isClimbingFast) "TURBO ON" else "HOLD UP",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (engine.isClimbingFast) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoPowerUpStatusPill(
    title: String,
    active: Boolean,
    remainingMs: Long,
    totalMs: Long,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.16f) else OyaCardElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(
            1.dp,
            if (active) accent else Color(0xFF27324F),
            RoundedCornerShape(12.dp)
        )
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
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (active) accent else accent.copy(alpha = 0.5f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Text(
                    text = if (active) String.format("%.1fs", remainingMs / 1000f) else "AUTO",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LinearProgressIndicator(
                progress = { if (active) (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f },
                color = accent,
                trackColor = Color(0xFF1A2238),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
            )
        }
    }
}
