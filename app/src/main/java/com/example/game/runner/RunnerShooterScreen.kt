package com.example.game.runner

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameLaunchParams
import com.example.game.GameResult
import com.example.game.OyaGamePlugin
import com.example.game.TapEvent
import com.example.game.observeConnectivity
import com.example.game.rememberOyaSoundEffects
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCardElevated
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class RunnerShooterPlugin : OyaGamePlugin {
    override val gameId: String = "runner_shooter"
    override val displayName: String = "Runner Shooter"

    @Composable
    override fun GameCanvas(
        params: GameLaunchParams,
        hapticsEnabled: Boolean,
        onLiveScoreChange: (Int) -> Unit,
        onGameComplete: (GameResult) -> Unit
    ) {
        RunnerShooterScreen(
            params = params,
            hapticsEnabled = hapticsEnabled,
            onLiveScoreChange = onLiveScoreChange,
            onGameComplete = onGameComplete
        )
    }
}

private fun hasActiveInternet(context: Context): Boolean {
    val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

@Composable
fun RunnerShooterScreen(
    params: GameLaunchParams,
    hapticsEnabled: Boolean,
    onLiveScoreChange: (Int) -> Unit,
    onGameComplete: (GameResult) -> Unit
) {
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val sfx = rememberOyaSoundEffects(enabled = params.soundEnabled)

    val dangerRed = Color(0xFFFF334B)
    val rustColor = Color(0xFF9E4722)
    val cyan = Color(0xFF38BDF8)

    val liveOnline by observeConnectivity(context).collectAsStateWithLifecycle(
        initialValue = hasActiveInternet(context)
    )
    var hasStartedOnline by remember(params.matchId) { mutableStateOf(liveOnline) }
    var isReconnecting by remember(params.matchId) { mutableStateOf(false) }
    var reconnectCountdown by remember(params.matchId) { mutableIntStateOf(5) }
    var retryPulse by remember(params.matchId) { mutableIntStateOf(0) }

    val engine = remember(params.matchId, params.randomSeed, params.timeLimitMs) {
        RunnerShooterEngine(
            randomSeed = params.randomSeed,
            timeLimitMs = params.timeLimitMs.coerceAtMost(RunnerShooterEngine.FIXED_TIME_LIMIT_MS)
        )
    }
    val fxRng = remember(params.randomSeed) { Random(params.randomSeed xor 0x3A17C2E1L) }
    val paints = remember { RunnerCanvasPaints() }

    val steerRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }
    val particles = remember(params.matchId) { mutableStateListOf<RunnerParticle>() }
    val blastRings = remember(params.matchId) { mutableStateListOf<RunnerBlastRing>() }
    val floatingTexts = remember(params.matchId) { mutableStateListOf<RunnerFloatingText>() }

    var isPaused by remember(params.matchId) { mutableStateOf(false) }
    var finished by remember(params.matchId) { mutableStateOf(false) }
    var showDragHint by remember(params.matchId) { mutableStateOf(true) }
    var frameTick by remember(params.matchId) { mutableIntStateOf(0) }
    var timeSec by remember(params.matchId) { mutableFloatStateOf(0f) }
    var lastReportedScore by remember(params.matchId) { mutableIntStateOf(0) }
    var muzzleFlash by remember(params.matchId) { mutableFloatStateOf(0f) }
    var recoilPulse by remember(params.matchId) { mutableFloatStateOf(0f) }

    fun finishRun(discarded: Boolean, reason: String) {
        if (finished) return
        finished = true
        val elapsedMs = engine.activePlayTimeMs.coerceAtLeast(if (discarded) 0L else 1_000L)
        val finalScore = if (discarded) 0 else engine.score
        val extra = buildMap<String, Any> {
            put("game", "runner_shooter")
            put("kills", engine.kills)
            put("cashCollected", engine.cashCollected)
            put("longestCombo", engine.longestCombo.coerceAtLeast(if (engine.kills > 0) 1 else 0))
            put("barrelsDestroyed", engine.barrelsDestroyed)
            put("survivalBonus", engine.survivalBonusAwarded)
            put("totalTicks", engine.tickCount)
            put("endReason", reason)
            put("inputLog", engine.encodeInputLog())
            if (discarded) put("discarded", "true")
        }
        onGameComplete(
            GameResult(
                score = finalScore,
                timePlayedMs = elapsedMs,
                tapRecord = steerRecords.toList(),
                extra = extra
            )
        )
    }

    // Track online-only start gate
    LaunchedEffect(liveOnline, retryPulse) {
        if (!hasStartedOnline && liveOnline) {
            hasStartedOnline = true
        }
    }

    // Fade "Drag to move" after ~3 seconds of active play
    LaunchedEffect(hasStartedOnline, isPaused, isReconnecting) {
        if (hasStartedOnline && showDragHint && !isPaused && !isReconnecting) {
            delay(3_200L)
            showDragHint = false
        }
    }

    // Mid-run disconnect -> pause + 5-second Reconnecting countdown
    LaunchedEffect(liveOnline, hasStartedOnline, finished) {
        if (!hasStartedOnline || finished) return@LaunchedEffect
        if (!liveOnline) {
            isReconnecting = true
            reconnectCountdown = 5
            while (reconnectCountdown > 0 && !finished) {
                delay(1_000L)
                if (hasActiveInternet(context)) {
                    isReconnecting = false
                    return@LaunchedEffect
                }
                reconnectCountdown -= 1
            }
            if (!hasActiveInternet(context) && !finished) {
                finishRun(discarded = true, reason = "offline_disconnect")
            }
        } else {
            isReconnecting = false
        }
    }

    fun emitSparks(xNorm: Float, zDepth: Float, color: Color, count: Int) {
        if (particles.size > 48) return
        repeat(count.coerceAtMost(10)) {
            val angle = fxRng.nextFloat() * TWO_PI_F
            val spd = 0.45f + fxRng.nextFloat() * 0.9f
            particles.add(
                RunnerParticle(
                    xNorm = xNorm,
                    zDepth = zDepth,
                    vxNorm = cos(angle) * spd,
                    vzDepth = sin(angle) * spd * 0.25f,
                    vyLift = 18f + fxRng.nextFloat() * 28f,
                    lift = 18f,
                    radiusDp = 2.4f + fxRng.nextFloat() * 2.4f,
                    color = color,
                    life = 1f
                )
            )
        }
    }

    fun emitFloating(text: String, xNorm: Float, zDepth: Float, color: Color, large: Boolean = false) {
        while (floatingTexts.size >= 10) floatingTexts.removeAt(0)
        floatingTexts.add(
            RunnerFloatingText(
                text = text,
                xNorm = xNorm,
                zDepth = zDepth,
                color = color,
                isLarge = large,
                life = 1f
            )
        )
    }

    fun handleEngineEvents(events: List<RunnerEvent>) {
        var didDamageHaptic = false
        for (ev in events) {
            when (ev) {
                is RunnerEvent.EntityDamaged -> {
                    emitFloating("-${ev.damage}", ev.xNorm, ev.zDepth, dangerRed)
                    emitSparks(ev.xNorm, ev.zDepth, Color(0xFFFFE066), 2)
                    if (hapticsEnabled && !didDamageHaptic) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        didDamageHaptic = true
                    }
                }
                is RunnerEvent.EnemyDefeated -> {
                    emitSparks(ev.xNorm, ev.zDepth, dangerRed, 8)
                    blastRings.add(RunnerBlastRing(ev.xNorm, ev.zDepth, dangerRed, maxRadiusDp = 42f))
                    emitFloating("+${ev.points}", ev.xNorm, ev.zDepth, accents.lime, large = true)
                    sfx.playLineClear(ev.combo.coerceIn(1, 5))
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                is RunnerEvent.BarrelDestroyed -> {
                    emitSparks(ev.xNorm, ev.zDepth, accents.gold, 8)
                    blastRings.add(RunnerBlastRing(ev.xNorm, ev.zDepth, accents.gold, maxRadiusDp = 44f))
                    emitFloating("+${ev.points}", ev.xNorm, ev.zDepth, accents.gold)
                    sfx.playBlockDrop()
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                is RunnerEvent.GateBroken -> {
                    emitSparks(ev.xNorm, ev.zDepth, accents.lime, 7)
                    blastRings.add(RunnerBlastRing(ev.xNorm, ev.zDepth, accents.lime, maxRadiusDp = 50f))
                    sfx.playLineClear(1)
                }
                is RunnerEvent.CashCollected -> {
                    emitSparks(ev.xNorm, ev.zDepth, accents.gold, 6)
                    emitFloating("+$${ev.value}", ev.xNorm, ev.zDepth, accents.gold, large = true)
                    sfx.playPowerUp()
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                is RunnerEvent.PowerUpCollected -> {
                    val col = when (ev.kind) {
                        RunnerEntityKind.POWER_RAPID -> accents.lime
                        RunnerEntityKind.POWER_SHIELD -> cyan
                        else -> accents.gold
                    }
                    blastRings.add(RunnerBlastRing(ev.xNorm, ev.zDepth, col, maxRadiusDp = 54f))
                    val label = when (ev.kind) {
                        RunnerEntityKind.POWER_RAPID -> "RAPID x2"
                        RunnerEntityKind.POWER_SHIELD -> "SHIELD"
                        else -> "MAGNET"
                    }
                    emitFloating(label, ev.xNorm, ev.zDepth, col, large = true)
                    sfx.playPowerUp()
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                is RunnerEvent.ShieldAbsorbed -> {
                    blastRings.add(RunnerBlastRing(ev.xNorm, 0.04f, cyan, maxRadiusDp = 62f))
                    emitFloating("BLOCKED", ev.xNorm, 0.06f, cyan, large = true)
                    sfx.playBlockDrop()
                }
                is RunnerEvent.PlayerHit -> {
                    emitSparks(ev.xNorm, 0.04f, dangerRed, 10)
                    blastRings.add(RunnerBlastRing(ev.xNorm, 0.04f, dangerRed, maxRadiusDp = 64f))
                    emitFloating("-1 ♥", ev.xNorm, 0.06f, dangerRed, large = true)
                    sfx.playBlockDrop()
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                is RunnerEvent.ShotFired -> {
                    muzzleFlash = 1f
                    recoilPulse = 1f
                }
                is RunnerEvent.GameEnded -> {
                    sfx.playGameOver()
                    finishRun(discarded = false, reason = ev.endReason)
                }
            }
        }
    }

    // Fixed-timestep 60 FPS loop for exact determinism & smooth mid-range performance
    LaunchedEffect(params.matchId, hasStartedOnline, isPaused, isReconnecting, finished) {
        if (!hasStartedOnline || isPaused || isReconnecting || finished) return@LaunchedEffect
        var lastNanos = 0L
        var accumMs = 0L
        while (!finished && !engine.isGameOver) {
            withFrameNanos { nanos ->
                if (lastNanos == 0L) {
                    lastNanos = nanos
                    return@withFrameNanos
                }
                val rawDtMs = ((nanos - lastNanos) / 1_000_000L).coerceIn(1L, 64L)
                lastNanos = nanos
                val dtSec = rawDtMs / 1000f
                timeSec += dtSec
                accumMs += rawDtMs

                var ticksThisFrame = 0
                while (accumMs >= RunnerShooterEngine.FIXED_STEP_MS && ticksThisFrame < 4 && !engine.isGameOver) {
                    accumMs -= RunnerShooterEngine.FIXED_STEP_MS
                    ticksThisFrame += 1
                    val events = engine.stepFixedTick()
                    if (events.isNotEmpty()) handleEngineEvents(events)
                }

                // Update lightweight visual FX
                val pIt = particles.listIterator()
                while (pIt.hasNext()) {
                    val p = pIt.next()
                    p.xNorm += p.vxNorm * dtSec
                    p.zDepth += p.vzDepth * dtSec
                    p.lift += p.vyLift * dtSec
                    p.vyLift -= 85f * dtSec
                    p.life -= dtSec * 2.5f
                    if (p.life <= 0f) pIt.remove()
                }
                val rIt = blastRings.listIterator()
                while (rIt.hasNext()) {
                    val r = rIt.next()
                    r.life -= dtSec * 2.8f
                    if (r.life <= 0f) rIt.remove()
                }
                val fIt = floatingTexts.listIterator()
                while (fIt.hasNext()) {
                    val ft = fIt.next()
                    ft.liftDp += dtSec * 36f
                    ft.life -= dtSec * 1.45f
                    if (ft.life <= 0f) fIt.remove()
                }

                muzzleFlash = (muzzleFlash - dtSec * 12f).coerceAtLeast(0f)
                recoilPulse = (recoilPulse - dtSec * 9.5f).coerceAtLeast(0f)
                if (engine.score != lastReportedScore) {
                    lastReportedScore = engine.score
                    onLiveScoreChange(engine.score)
                }
                frameTick += 1
            }
        }
    }

    // Online-only pre-flight screen: Play does not start without connection
    if (!hasStartedOnline) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OyaBackground)
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = OyaCardElevated,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, dangerRed.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .background(dangerRed.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = "No connection",
                            tint = dangerRed,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text(
                        text = "No connection",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Runner Shooter requires an active internet connection in every mode.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            if (hasActiveInternet(context)) {
                                hasStartedOnline = true
                            }
                            retryPulse += 1
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.lime,
                            contentColor = OyaBackground
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("runner_no_connection_retry")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Retry", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
            .pointerInput(isPaused, isReconnecting, finished) {
                if (isPaused || isReconnecting || finished) return@pointerInput
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    showDragHint = false
                    val widthPx = size.width.coerceAtLeast(1).toFloat()
                    // Drag left/right anywhere on screen steers the hero smoothly
                    val deltaNorm = (dragAmount / widthPx) * 2.15f
                    engine.steerBy(deltaNorm)
                    if (steerRecords.size < 400) {
                        steerRecords.add(
                            TapEvent(
                                timestampOffsetMs = engine.activePlayTimeMs,
                                xNorm = (engine.playerXNorm + 1f) * 0.5f,
                                yNorm = 0.85f,
                                action = "steer"
                            )
                        )
                    }
                }
            }
            .testTag("runner_playfield")
    ) {
        // Full-bleed 60 FPS perspective canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val _tick = frameTick // subscribe cleanly to frame updates
            val shakePx = engine.screenShake * 7.dp.toPx()
            val shakeOffset = if (shakePx > 0.25f) {
                Offset(sin(timeSec * 52f) * shakePx, cos(timeSec * 61f) * shakePx * 0.6f)
            } else {
                Offset.Zero
            }
            drawRunnerShooterScene(
                engine = engine,
                particles = particles,
                blastRings = blastRings,
                floatingTexts = floatingTexts,
                paints = paints,
                timeSec = timeSec,
                shakeOffset = shakeOffset,
                muzzleFlash = muzzleFlash,
                recoilPulse = recoilPulse,
                lime = accents.lime,
                orange = accents.orange,
                dangerRed = dangerRed,
                rust = rustColor,
                gold = accents.gold,
                cyan = cyan
            )
            if (_tick < 0) Unit
        }

        // Reference solid black top bar: timer left, big bold score center, 3 hearts + round pause right
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x99060914))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Timer (left)
                val secLeft = (engine.remainingMs / 1000L).coerceAtLeast(0L)
                val timerText = String.format(Locale.US, "%02d:%02d", secLeft / 60L, secLeft % 60L)
                Text(
                    text = timerText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = if (secLeft <= 15L) dangerRed else Color.White,
                    modifier = Modifier.testTag("runner_timer_text")
                )

                // Large bold score (center)
                Text(
                    text = String.format(Locale.US, "%,d", engine.score),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    modifier = Modifier.testTag("runner_score_text")
                )

                // Three compact hearts + round pause button (right)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    repeat(engine.maxLives) { idx ->
                        val active = idx < engine.lives
                        Icon(
                            imageVector = if (active) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (active) "Heart remaining" else "Heart lost",
                            tint = if (active) dangerRed else Color(0xFF475569),
                            modifier = Modifier
                                .size(16.dp)
                                .padding(horizontal = 1.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = { isPaused = !isPaused },
                        modifier = Modifier
                            .background(Color(0xFF3A3A40), CircleShape)
                            .testTag("runner_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) "Resume game" else "Pause game",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // White pill cash counter (top-right) + combo/power-up pills (top-left)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (engine.combo >= 2) {
                        Surface(
                            color = Color(0xCC1A1333),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(1.dp, accents.lime.copy(alpha = 0.75f), RoundedCornerShape(999.dp))
                        ) {
                            Text(
                                text = "x${engine.combo} COMBO",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Black,
                                color = accents.lime,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("runner_combo_text")
                            )
                        }
                    }
                    if (engine.isRapidFireActive) {
                        Surface(color = Color(0xCC1A1333), shape = CircleShape) {
                            Icon(Icons.Rounded.Bolt, contentDescription = "Rapid fire active", tint = accents.lime, modifier = Modifier.padding(4.dp).size(16.dp))
                        }
                    }
                    if (engine.hasShield) {
                        Surface(color = Color(0xCC1A1333), shape = CircleShape) {
                            Icon(Icons.Rounded.Shield, contentDescription = "Shield active", tint = cyan, modifier = Modifier.padding(4.dp).size(16.dp))
                        }
                    }
                    if (engine.isMagnetActive) {
                        Surface(color = Color(0xCC1A1333), shape = CircleShape) {
                            Icon(Icons.Rounded.TrackChanges, contentDescription = "Magnet active", tint = accents.gold, modifier = Modifier.padding(4.dp).size(16.dp))
                        }
                    }
                }

                // Reference white pill cash counter with green cash icon
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(999.dp),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Payments,
                            contentDescription = "Cash collected",
                            tint = Color(0xFF47C728),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "${engine.cashCollected}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF1A1D24),
                            modifier = Modifier.testTag("runner_cash_text")
                        )
                    }
                }
            }
        }

        // Subtle watermark prompt beneath the hero at start, fading out after a few seconds
        AnimatedVisibility(
            visible = showDragHint && !isPaused && !isReconnecting,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(500)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Swipe,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "DRAG TO MOVE",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White.copy(alpha = 0.36f),
                    letterSpacing = 1.2.sp
                )
            }
        }

        // Pause Overlay (no Finish & Submit Score button)
        if (isPaused && !isReconnecting) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xBB060914)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = OyaCardElevated,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .padding(28.dp)
                        .fillMaxWidth()
                        .border(1.dp, accents.lime.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "PAUSED",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = accents.lime
                        )
                        Text(
                            text = "${String.format(Locale.US, "%,d", engine.score)} pts • ${engine.kills} kills • $${engine.cashCollected}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { isPaused = false },
                            colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("runner_resume_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Resume", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Reconnecting Overlay (5-second countdown if network drops during a run)
        if (isReconnecting) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD9060914)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = OyaCardElevated,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .padding(28.dp)
                        .fillMaxWidth()
                        .border(1.dp, accents.gold.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiFind,
                            contentDescription = "Reconnecting",
                            tint = accents.gold,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = "Reconnecting",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = accents.gold
                        )
                        Text(
                            text = "Run paused. Ends in ${reconnectCountdown}s and will not count if offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "$reconnectCountdown",
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Black,
                            color = dangerRed,
                            modifier = Modifier.testTag("runner_reconnect_countdown")
                        )
                    }
                }
            }
        }
    }
}
