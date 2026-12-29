package com.example.game.typing

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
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
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

class TypeRushPlugin : OyaGamePlugin {
    override val gameId: String = "type_rush"
    override val displayName: String = "Type Rush"

    @Composable
    override fun GameCanvas(
        params: GameLaunchParams,
        hapticsEnabled: Boolean,
        onLiveScoreChange: (Int) -> Unit,
        onGameComplete: (GameResult) -> Unit
    ) {
        TypeRushScreen(
            params = params,
            hapticsEnabled = hapticsEnabled,
            onLiveScoreChange = onLiveScoreChange,
            onGameComplete = onGameComplete
        )
    }
}

private const val INPUT_SENTINEL = " "

@Composable
fun TypeRushScreen(
    params: GameLaunchParams,
    hapticsEnabled: Boolean,
    onLiveScoreChange: (Int) -> Unit,
    onGameComplete: (GameResult) -> Unit
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val soundEffects = rememberOyaSoundEffects(enabled = params.soundEnabled)

    val engine = remember(params.matchId, params.randomSeed, params.timeLimitMs) {
        TypeRushEngine(randomSeed = params.randomSeed, timeLimitMs = params.timeLimitMs)
    }

    val tapRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }
    val particles = remember(params.matchId) { mutableStateListOf<TypeRushParticle>() }
    val floatingTexts = remember(params.matchId) { mutableStateListOf<TypeRushFloatingText>() }

    var isPaused by remember(params.matchId) { mutableStateOf(false) }
    var submitted by remember(params.matchId) { mutableStateOf(false) }
    var uiRevision by remember(params.matchId) { mutableIntStateOf(0) }
    var lastReportedScore by remember(params.matchId) { mutableIntStateOf(0) }
    var worldTimeSec by remember(params.matchId) { mutableFloatStateOf(0f) }
    var dangerLineFlash by remember(params.matchId) { mutableFloatStateOf(0f) }
    var speedBanner by remember(params.matchId) { mutableStateOf<Pair<String, Color>?>(null) }
    var speedBannerNonce by remember(params.matchId) { mutableIntStateOf(0) }

    val focusRequester = remember { FocusRequester() }
    var hiddenInput by remember(params.matchId) {
        mutableStateOf(TextFieldValue(text = INPUT_SENTINEL, selection = TextRange(INPUT_SENTINEL.length)))
    }

    fun requestKeyboard() {
        runCatching {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    fun spawnBurst(xNorm: Float, yNorm: Float, color: Color, count: Int) {
        for (i in 0 until count) {
            val angle = (i.toFloat() / count.toFloat()) * (Math.PI * 2.0)
            val speed = 0.22f + (i % 3) * 0.12f
            particles.add(
                TypeRushParticle(
                    xNorm = xNorm,
                    yNorm = yNorm,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    color = color,
                    radiusDp = 2.6f + (i % 3) * 1.1f,
                    lifeMs = 460L,
                    maxLifeMs = 460L
                )
            )
        }
    }

    fun finishMatchNow() {
        if (submitted) return
        submitted = true
        keyboardController?.hide()
        engine.forceEndManual()
        soundEffects.playGameOver()
        onGameComplete(
            GameResult(
                score = engine.score,
                timePlayedMs = engine.activePlayTimeMs.coerceAtLeast(1_000L),
                tapRecord = tapRecords.toList(),
                extra = mapOf(
                    "game" to "type_rush",
                    "endReason" to engine.endReason.ifBlank { "time_up" },
                    "wpm" to engine.currentWpm,
                    "peakWpm" to engine.peakWpm,
                    "accuracyPct" to engine.accuracyPercent,
                    "wordsTyped" to engine.wordsCompleted,
                    "wordsMissed" to engine.wordsMissed,
                    "livesLeft" to engine.livesLeft,
                    "bestStreak" to engine.bestStreak,
                    "speedTier" to engine.speedTier
                )
            )
        )
    }

    fun processEngineEvents() {
        val events = engine.drainEvents()
        for (event in events) {
            when (event) {
                is TypeRushEvent.WordCompleted -> {
                    val burstColor = if (event.isOverclock) accents.gold else accents.lime
                    spawnBurst(event.xNorm, event.yNorm, burstColor, if (event.isOverclock) 16 else 12)
                    val label = if (event.streak >= 3) {
                        "+${event.pointsAwarded}  •  x${event.streak}"
                    } else {
                        "+${event.pointsAwarded}"
                    }
                    floatingTexts.add(
                        TypeRushFloatingText(
                            text = label,
                            xNorm = event.xNorm,
                            yNorm = (event.yNorm - 0.03f).coerceAtLeast(0.08f),
                            color = burstColor,
                            lifeMs = 760L,
                            maxLifeMs = 760L
                        )
                    )
                }

                is TypeRushEvent.WordMissed -> {
                    dangerLineFlash = 1f
                    spawnBurst(event.xNorm, TypeRushEngine.DANGER_LINE_Y, Color(0xFFFF4D6D), 12)
                    floatingTexts.add(
                        TypeRushFloatingText(
                            text = "MISS  -1 ♥",
                            xNorm = event.xNorm,
                            yNorm = TypeRushEngine.DANGER_LINE_Y - 0.05f,
                            color = Color(0xFFFF4D6D),
                            lifeMs = 820L,
                            maxLifeMs = 820L
                        )
                    )
                    if (hapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }

                is TypeRushEvent.SpeedTierChanged -> {
                    speedBanner = event.label to if (event.tier >= 3) Color(0xFFFF4D6D) else accents.purple
                    speedBannerNonce += 1
                    if (hapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }

                is TypeRushEvent.TypoHit -> {
                    // Subtle spark already handled via word red shake
                }
            }
        }
    }

    fun recordKeyTap(label: String, xNorm: Float, yNorm: Float) {
        if (tapRecords.size >= 1_200) return
        tapRecords.add(
            TapEvent(
                timestampOffsetMs = engine.activePlayTimeMs,
                xNorm = xNorm.coerceIn(0f, 1f),
                yNorm = yNorm.coerceIn(0f, 1f),
                action = "key_$label"
            )
        )
    }

    fun handleCharInput(ch: Char) {
        if (isPaused || submitted || engine.isGameOver) return
        recordKeyTap(ch.lowercase(), 0.5f, 0.85f)
        val res = engine.onCharacterInput(ch)
        when (res.outcome) {
            TypeRushKeyOutcome.CHAR_CORRECT -> {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            TypeRushKeyOutcome.CHAR_TYPO -> {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            TypeRushKeyOutcome.WORD_COMPLETED -> {
                soundEffects.playLineClear(if (res.isOverclock) 3 else 1)
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            TypeRushKeyOutcome.IGNORED -> Unit
        }
        processEngineEvents()
        if (engine.score != lastReportedScore) {
            lastReportedScore = engine.score
            onLiveScoreChange(engine.score)
        }
        uiRevision += 1
    }

    fun handleBackspace() {
        if (isPaused || submitted || engine.isGameOver) return
        if (engine.onBackspace()) {
            recordKeyTap("backspace", 0.9f, 0.85f)
            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            uiRevision += 1
        }
    }

    // Auto-clear speed-up flash banner
    LaunchedEffect(speedBannerNonce) {
        if (speedBanner != null) {
            delay(1_700L)
            speedBanner = null
        }
    }

    // Show system keyboard smoothly when match starts or resumes
    LaunchedEffect(params.matchId, isPaused, submitted) {
        if (!isPaused && !submitted && !engine.isGameOver) {
            delay(120L)
            requestKeyboard()
        }
    }

    // 60Hz falling-word & visual effects loop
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

                worldTimeSec += dtSec
                dangerLineFlash = (dangerLineFlash - dtSec * 2.1f).coerceAtLeast(0f)

                // Advance particles
                for (i in particles.lastIndex downTo 0) {
                    val p = particles[i]
                    val nextLife = p.lifeMs - dtMs
                    if (nextLife <= 0L) {
                        particles.removeAt(i)
                    } else {
                        particles[i] = p.copy(
                            xNorm = p.xNorm + p.vx * dtSec,
                            yNorm = p.yNorm + p.vy * dtSec,
                            vy = p.vy + 0.35f * dtSec,
                            lifeMs = nextLife
                        )
                    }
                }

                // Advance floating score texts
                for (i in floatingTexts.lastIndex downTo 0) {
                    val ft = floatingTexts[i]
                    val nextLife = ft.lifeMs - dtMs
                    if (nextLife <= 0L) {
                        floatingTexts.removeAt(i)
                    } else {
                        floatingTexts[i] = ft.copy(
                            yNorm = ft.yNorm - 0.09f * dtSec,
                            lifeMs = nextLife
                        )
                    }
                }

                val ended = engine.step(dtMs)
                processEngineEvents()
                uiRevision += 1

                if (ended || engine.isGameOver) {
                    if (engine.score != lastReportedScore) {
                        lastReportedScore = engine.score
                        onLiveScoreChange(engine.score)
                    }
                    finishMatchNow()
                }
            }
        }
    }

    @Suppress("UNUSED_EXPRESSION")
    uiRevision

    val remainingSec = ((engine.remainingTimeMs + 999L) / 1000L).toInt()
    val mins = remainingSec / 60
    val secs = remainingSec % 60
    val isLowTime = remainingSec <= 10
    val heartColor = Color(0xFFFF4D6D)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060914))
            .imePadding()
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action == AndroidKeyEvent.ACTION_DOWN) {
                    when (native.keyCode) {
                        AndroidKeyEvent.KEYCODE_DEL -> {
                            handleBackspace()
                            true
                        }
                        else -> {
                            val ch = native.unicodeChar.toChar()
                            if (ch.lowercaseChar() in 'a'..'z') {
                                handleCharInput(ch)
                                true
                            } else {
                                false
                            }
                        }
                    }
                } else {
                    false
                }
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Minimal Top Bar (Hearts left | Score + Timer center | Pause right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 3 Hearts
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("typerush_hearts_row")
            ) {
                repeat(TypeRushEngine.MAX_LIVES) { idx ->
                    val alive = idx < engine.livesLeft
                    val heartScale by animateFloatAsState(
                        targetValue = if (alive) 1f else 0.85f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "typerush_heart_scale_$idx"
                    )
                    Icon(
                        imageVector = if (alive) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (alive) "Life remaining" else "Life lost",
                        tint = if (alive) heartColor else Color.White.copy(alpha = 0.35f),
                        modifier = Modifier
                            .size(24.dp)
                            .scale(heartScale)
                    )
                }
            }

            // Score + Countdown Timer (+ Speed multiplier chip when boosted)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = String.format(Locale.US, "%,d", engine.score),
                    fontSize = 28.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    modifier = Modifier.testTag("typerush_score_text")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isLowTime) heartColor else accents.lime,
                        modifier = Modifier.testTag("typerush_timer_text")
                    )
                    if (engine.speedTier >= 2) {
                        Surface(
                            color = (if (engine.speedTier >= 3) heartColor else accents.purple).copy(alpha = 0.25f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = "Speed boost",
                                    tint = if (engine.speedTier >= 3) heartColor else Color(0xFFD8B4FE),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (engine.speedTier >= 3) "1.5×" else "1.2×",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (engine.speedTier >= 3) heartColor else Color(0xFFD8B4FE)
                                )
                            }
                        }
                    }
                }
            }

            // Pause button (48.dp touch target)
            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = CircleShape
            ) {
                IconButton(
                    onClick = {
                        if (!submitted) {
                            isPaused = !isPaused
                            if (isPaused) {
                                keyboardController?.hide()
                            } else {
                                requestKeyboard()
                            }
                        }
                    },
                    modifier = Modifier.testTag("typerush_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (isPaused) "Resume" else "Pause",
                        tint = Color.White
                    )
                }
            }
        }

        // 2. Full-Height Falling-Word Arena Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isPaused && !submitted) requestKeyboard() }
                )
                .testTag("typerush_arena")
        ) {
            TypeRushArenaCanvas(
                words = engine.activeWords.toList(),
                lockedWordId = engine.lockedWordId,
                speedTier = engine.speedTier,
                speedMultiplier = engine.speedMultiplier,
                dangerLineFlash = dangerLineFlash,
                worldTimeSec = worldTimeSec,
                particles = particles.toList(),
                floatingTexts = floatingTexts.toList()
            )

            // Speed ramp flash pill at 1:30 (+0.2x) and 0:30 (+0.3x)
            androidx.compose.animation.AnimatedVisibility(
                visible = speedBanner != null && !isPaused,
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
            ) {
                speedBanner?.let { (label, color) ->
                    Surface(
                        color = color.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Subtle streak pill inside top-right when streak >= 3
            if (engine.currentStreak >= 3 && !isPaused) {
                Surface(
                    color = (if (engine.isOverclockActive) accents.gold else accents.lime).copy(alpha = 0.18f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp)
                ) {
                    Text(
                        text = if (engine.isOverclockActive) "OVERCLOCK x${engine.currentStreak}" else "STREAK x${engine.currentStreak}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (engine.isOverclockActive) accents.gold else accents.lime,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Subtle bottom hint under the danger line (tap to bring back keyboard)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .alpha(0.65f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Keyboard,
                    contentDescription = "Tap to open keyboard",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (engine.lockedWord != null) {
                        engine.typedInput.uppercase(Locale.US)
                    } else {
                        "Tap arena for keyboard • ${engine.currentWpm} WPM"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (engine.lockedWord != null) accents.lime else Color.White.copy(alpha = 0.85f)
                )
            }

            // Invisible BasicTextField wired to Android's real system keyboard (zero autocorrect lag)
            BasicTextField(
                value = hiddenInput,
                onValueChange = { next ->
                    val newText = next.text
                    when {
                        newText.length < INPUT_SENTINEL.length -> {
                            handleBackspace()
                        }
                        newText.length > INPUT_SENTINEL.length -> {
                            val added = newText.substring(INPUT_SENTINEL.length)
                            added.forEach { ch ->
                                if (ch.lowercaseChar() in 'a'..'z') {
                                    handleCharInput(ch)
                                }
                            }
                        }
                        newText != INPUT_SENTINEL -> {
                            val letters = newText.filter { it.lowercaseChar() in 'a'..'z' }
                            letters.forEach { handleCharInput(it) }
                        }
                    }
                    hiddenInput = TextFieldValue(
                        text = INPUT_SENTINEL,
                        selection = TextRange(INPUT_SENTINEL.length)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    autoCorrectEnabled = false,
                    capitalization = KeyboardCapitalization.None,
                    imeAction = ImeAction.None
                ),
                cursorBrush = SolidColor(Color.Transparent),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .size(1.dp)
                    .alpha(0f)
                    .focusRequester(focusRequester)
                    .testTag("typerush_hidden_input")
            )

            // Pause Overlay (hides active words while paused)
            if (isPaused) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OyaBackground.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF211D45), OyaCard)
                                )
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Paused",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                            Text(
                                text = "Lives: ${engine.livesLeft}/${TypeRushEngine.MAX_LIVES}  •  Speed: ${engine.speedMultiplier}×",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    isPaused = false
                                    requestKeyboard()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accents.lime,
                                    contentColor = Color(0xFF090D1A)
                                ),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("typerush_resume_button")
                            ) {
                                Text("Resume", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    isPaused = false
                                    finishMatchNow()
                                },
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("typerush_finish_button")
                            ) {
                                Text("Finish Run", color = heartColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
