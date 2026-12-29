package com.example.game.blockpuzzle

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val NeonLime = Color(0xFFC6FF00)
private val NeonPurple = Color(0xFF8B5CF6)
private val DangerRed = Color(0xFFFF3B5C)
private val NavyBg = Color(0xFF0A0D1C)
private val NavySurface = Color(0xFF151A30)
private val NavyElevated = Color(0xFF1D2442)

@Composable
internal fun BlockPuzzleTopBar(
    score: Int,
    remainingMs: Long,
    timerStarted: Boolean,
    theme: BlockPuzzleTheme,
    onCycleTheme: () -> Unit,
    onPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedScore by animateIntAsState(
        targetValue = score,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "bp_score_count"
    )

    val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    val timerText = String.format(Locale.US, "%d:%02d", mins, secs)
    val isLowTime = totalSeconds <= 10L && timerStarted

    val pulseTransition = rememberInfiniteTransition(label = "bp_low_time_pulse")
    val lowTimeScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bp_timer_scale"
    )

    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(theme.trayBg, theme.slotBg.copy(alpha = 0.94f))
                )
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Large bold score
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SCORE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF9AA5C7),
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = String.format(Locale.US, "%,d", animatedScore),
                    fontSize = 32.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = theme.accent,
                    modifier = Modifier.testTag("bp_score_text")
                )
            }

            // Countdown timer (turns red in last 10 seconds)
            Surface(
                color = if (isLowTime) DangerRed.copy(alpha = 0.22f) else theme.boardBgBottom,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .graphicsLayer {
                        if (isLowTime) {
                            scaleX = lowTimeScale
                            scaleY = lowTimeScale
                        }
                    }
                    .testTag("bp_timer_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Time left",
                        tint = if (isLowTime) DangerRed else Color(0xFFD1D7EE),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = timerText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isLowTime) DangerRed else Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Theme toggle button (48.dp touch target)
            IconButton(
                onClick = onCycleTheme,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(theme.slotBg)
                    .testTag("bp_theme_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Switch theme (${theme.label})",
                        tint = theme.accent,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Pause button (48.dp touch target)
            IconButton(
                onClick = onPause,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(theme.slotBg)
                    .testTag("bp_pause_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = "Pause game",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
internal fun BlockPuzzleLoadingOverlay(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 120),
        label = "bp_loading_progress"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF10152B), NavyBg)
                )
            )
            .testTag("bp_loading_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 36.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(NeonLime, NeonPurple))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "Block Puzzle",
                    tint = NavyBg,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "BLOCK PUZZLE",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Drag • Drop • Clear Lines",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB3BBD4)
            )
            Spacer(modifier = Modifier.height(24.dp))
            LinearProgressIndicator(
                progress = { smoothProgress },
                color = NeonLime,
                trackColor = Color(0xFF232A4A),
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }
    }
}

@Composable
internal fun BlockPuzzleTutorialOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "bp_tutorial_hand")
    val slideY by transition.animateFloat(
        initialValue = 28f,
        targetValue = -42f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bp_hand_y"
    )
    val handAlpha by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bp_hand_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xB8070A16))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("bp_tutorial_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = NavyElevated,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(NeonPurple.copy(alpha = 0.28f), NavyBg)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = "Drag piece onto the board",
                        tint = NeonLime,
                        modifier = Modifier
                            .size(54.dp)
                            .offset(y = slideY.dp)
                            .graphicsLayer { alpha = handAlpha }
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Drag & Drop to Play",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Pick any piece from the tray and drag it onto the 8×8 board. Fill a full row or column to clear it and build combos!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC5CEE8),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonLime,
                        contentColor = NavyBg
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("bp_tutorial_got_it")
                ) {
                    Text("Got it!", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
internal fun BlockPuzzlePauseOverlay(
    allowRestart: Boolean,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xC9070A16))
            .testTag("bp_pause_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = NavyElevated,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "Paused",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonLime,
                        contentColor = NavyBg
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("bp_resume_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Resume", fontWeight = FontWeight.ExtraBold)
                }
                if (allowRestart) {
                    OutlinedButton(
                        onClick = onRestart,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("bp_pause_restart_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restart", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("bp_pause_exit_button")
                ) {
                    Text(
                        text = if (allowRestart) "Finish & Exit" else "Submit & Exit",
                        color = Color(0xFFFF8EA1),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

