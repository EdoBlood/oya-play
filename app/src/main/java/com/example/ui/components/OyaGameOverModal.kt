package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsKabaddi
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class OyaGameOverMode {
    PRACTICE,
    DUEL_1V1,
    TOURNAMENT
}

data class GameOverStatItem(
    val label: String,
    val value: String,
    val valueColorHex: Long = 0xFFFFFFFF
)

data class GameOverPlayerResult(
    val oyaId: String,
    val avatarId: String,
    val score: Long,
    val isWinner: Boolean,
    val isMe: Boolean = false
)

data class OyaGameOverData(
    val gameName: String,
    val mode: OyaGameOverMode,
    val finalScore: Int,
    val bestScore: Int = 0,
    val isNewBest: Boolean = false,
    val endReasonLabel: String = "",
    val stats: List<GameOverStatItem> = emptyList(),
    // Mode-specific reward display (never shown in Practice)
    val coinsEarned: Long = 0L,
    val xpEarned: Long = 0L,
    val rewardNote: String = "",
    // 1v1 / Tournament opponent comparison
    val player1: GameOverPlayerResult? = null,
    val player2: GameOverPlayerResult? = null,
    val outcomeLabel: String = "", // "WIN", "LOSE", "DRAW", "CANCELLED"
    val prizeLabel: String = "",
    val claimActionLabel: String? = null,
    // Rematch live state for 1v1
    val rematchPendingLabel: String? = null,
    val opponentRequestedRematch: Boolean = false,
    val replaySeedLabel: String? = null,
    val secondaryActionLabel: String? = null,
    val antiCheatNotice: String? = null
)

/**
 * Shared arcade sunburst Game Over modal used across every game and mode in OYA PLAY.
 * Title is always "GAME OVER" with a frosted 2-column score panel and glossy 3D buttons.
 */
@Composable
fun OyaGameOverModal(
    data: OyaGameOverData,
    hapticsEnabled: Boolean = true,
    onPlayAgain: () -> Unit,
    onReplaySameSeed: (() -> Unit)? = null,
    onSecondaryAction: (() -> Unit)? = null,
    onClaimPrize: (() -> Unit)? = null,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val lime = Color(0xFFC6FF00)
    val gold = Color(0xFFFFC933)
    val coral = Color(0xFFFF5C7A)
    val navyDeep = Color(0xFF140D33)

    // Vibrant royal-purple sunburst palette matching the reference arcade card
    val cardTop = Color(0xFF5D43DE)
    val cardBottom = Color(0xFF422BB8)
    val rayColor = Color(0xFF7257F0).copy(alpha = 0.42f)

    // Glossy 3D button palettes
    val playAgainFaceTop = Color(0xFF9C7EFF)
    val playAgainFaceBottom = Color(0xFF714CEB)
    val playAgainBezel = Color(0xFF4929B0)

    val exitFaceTop = Color(0xFFFF5A68)
    val exitFaceBottom = Color(0xFFF0273D)
    val exitBezel = Color(0xFF9E1124)

    val cardScale = remember { Animatable(0.86f) }
    val burstProgress = remember { Animatable(0f) }
    var targetScore by remember(data.finalScore) { mutableIntStateOf(0) }

    LaunchedEffect(data.finalScore, data.isNewBest) {
        if (hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        targetScore = data.finalScore.coerceAtLeast(0)
        cardScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    LaunchedEffect(data.isNewBest, data.outcomeLabel) {
        if (data.isNewBest || data.outcomeLabel == "WIN") {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(1f, animationSpec = tween(1100, easing = FastOutSlowInEasing))
        }
    }

    val countedScore by animateIntAsState(
        targetValue = targetScore,
        animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing),
        label = "oya_gameover_score_count"
    )

    val outcomeColor = when (data.outcomeLabel.uppercase(Locale.US)) {
        "WIN" -> lime
        "DRAW" -> gold
        "LOSE", "CANCELLED" -> Color(0xFFFFB0B8)
        else -> Color(0xFFE6DDFF)
    }

    val bestValue = maxOf(data.bestScore, data.finalScore)

    Dialog(
        onDismissRequest = onExit,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xB8080912))
                .padding(horizontal = 18.dp, vertical = 24.dp)
                .testTag("oya_game_over_modal"),
            contentAlignment = Alignment.Center
        ) {
            // Subtle celebratory confetti burst on New Best or 1v1 Win
            if ((data.isNewBest || data.outcomeLabel == "WIN") && burstProgress.value < 1f) {
                val p = burstProgress.value
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height * 0.38f)
                    val palette = listOf(lime, gold, Color.White, Color(0xFF5CF2FF))
                    val count = 18
                    for (i in 0 until count) {
                        val angle = (i.toFloat() / count.toFloat()) * 6.28318f
                        val dist = (48f + (i % 3) * 42f) * p * density
                        val pos = Offset(
                            x = center.x + cos(angle) * dist,
                            y = center.y + sin(angle) * dist - (p * 18f * density)
                        )
                        drawCircle(
                            color = palette[i % palette.size].copy(alpha = (1f - p).coerceIn(0f, 1f)),
                            radius = (4.8f - p * 2.5f).coerceAtLeast(1.5f) * density,
                            center = pos
                        )
                    }
                }
            }

            // Rounded Arcade Sunburst Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .graphicsLayer {
                        scaleX = cardScale.value
                        scaleY = cardScale.value
                    }
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.verticalGradient(listOf(cardTop, cardBottom))
                    )
                    .border(
                        width = 1.5.dp,
                        color = Color.White.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(30.dp)
                    )
            ) {
                // Radial sunburst rays background
                Canvas(modifier = Modifier.matchParentSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.48f
                    val radius = hypot(size.width, size.height) * 0.85f
                    val rayCount = 16
                    val wedgeAngle = (2.0 * Math.PI / rayCount).toFloat()
                    val path = Path()
                    for (i in 0 until rayCount step 2) {
                        val a0 = i * wedgeAngle
                        val a1 = a0 + wedgeAngle * 0.92f
                        path.reset()
                        path.moveTo(cx, cy)
                        path.lineTo(cx + cos(a0) * radius, cy + sin(a0) * radius)
                        path.lineTo(cx + cos(a1) * radius, cy + sin(a1) * radius)
                        path.close()
                        drawPath(path = path, color = rayColor)
                    }
                    // Soft inner brightness vignette around center
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = size.width * 0.65f
                        ),
                        radius = size.width * 0.65f,
                        center = Offset(cx, cy)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Compact game tag + New Best badge
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (data.gameName.isNotBlank()) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = data.gameName.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.85f),
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (data.isNewBest) {
                            Surface(
                                color = gold,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("game_over_new_best_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = navyDeep,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "NEW BEST",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = navyDeep
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Big chunky uppercase "GAME OVER" title
                    Text(
                        text = "GAME OVER",
                        style = TextStyle(
                            fontSize = 36.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            letterSpacing = 1.sp,
                            shadow = Shadow(
                                color = Color(0x99200F61),
                                offset = Offset(0f, 5f),
                                blurRadius = 0f
                            )
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("game_over_title")
                    )

                    // Optional crisp outcome / reason badge
                    val subtitle = when {
                        data.outcomeLabel.isNotBlank() && data.prizeLabel.isNotBlank() ->
                            "${data.outcomeLabel.uppercase(Locale.US)} • ${data.prizeLabel}"
                        data.outcomeLabel.isNotBlank() -> data.outcomeLabel.uppercase(Locale.US)
                        data.endReasonLabel.isNotBlank() -> data.endReasonLabel
                        else -> ""
                    }
                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = Color.Black.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = outcomeColor,
                                modifier = Modifier
                                    .padding(horizontal = 14.dp, vertical = 5.dp)
                                    .testTag("game_over_outcome_badge")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Optional 1v1 head-to-head strip above the frosted score panel
                    if (data.player1 != null && data.player2 != null) {
                        Surface(
                            color = Color.White.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                VersusColumn(data.player1, lime, gold, Modifier.weight(1f))
                                Text(
                                    text = "VS",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFFFFD166),
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                VersusColumn(data.player2, lime, gold, Modifier.weight(1f))
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Reference 2-Column Frosted Score Box: YOUR SCORE | BEST SCORE
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%,d", countedScore),
                                    style = TextStyle(
                                        fontSize = 36.sp,
                                        lineHeight = 40.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        shadow = Shadow(
                                            color = Color(0x6622105C),
                                            offset = Offset(0f, 3f),
                                            blurRadius = 0f
                                        )
                                    ),
                                    maxLines = 1,
                                    modifier = Modifier.testTag("game_over_final_score")
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "YOUR SCORE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.78f),
                                    letterSpacing = 0.9.sp
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(48.dp)
                                    .background(Color.White.copy(alpha = 0.24f))
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%,d", bestValue),
                                    style = TextStyle(
                                        fontSize = 32.sp,
                                        lineHeight = 40.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (data.isNewBest) gold else Color.White.copy(alpha = 0.92f),
                                        shadow = Shadow(
                                            color = Color(0x6622105C),
                                            offset = Offset(0f, 3f),
                                            blurRadius = 0f
                                        )
                                    ),
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "BEST SCORE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.78f),
                                    letterSpacing = 0.9.sp
                                )
                            }
                        }
                    }

                    // Compact game-specific stat strip (Kills / Cash / Combo, Lines / Height / WPM, etc.)
                    if (data.stats.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            data.stats.take(3).forEach { stat ->
                                Surface(
                                    color = Color.Black.copy(alpha = 0.20f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                    ) {
                                        Text(
                                            text = stat.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.70f),
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = stat.value,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(stat.valueColorHex),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rewards / Practice notice
                    if (data.mode == OyaGameOverMode.PRACTICE) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Practice run — no coins or XP earned.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.74f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("game_over_practice_reward_note")
                        )
                    } else if (data.coinsEarned > 0L || data.xpEarned > 0L || data.rewardNote.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = Color.Black.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (data.coinsEarned > 0L) {
                                    Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = gold, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+${data.coinsEarned} OYA", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = gold)
                                }
                                if (data.coinsEarned > 0L && data.xpEarned > 0L) {
                                    Spacer(modifier = Modifier.width(12.dp))
                                }
                                if (data.xpEarned > 0L) {
                                    Icon(Icons.Rounded.Stars, contentDescription = null, tint = lime, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+${data.xpEarned} XP", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = lime)
                                }
                                if (data.coinsEarned == 0L && data.xpEarned == 0L && data.rewardNote.isNotBlank()) {
                                    Text(
                                        text = data.rewardNote,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.90f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    if (!data.antiCheatNotice.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = coral.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = data.antiCheatNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Claim prize / refund button (1v1 staked matches)
                    if (!data.claimActionLabel.isNullOrBlank() && onClaimPrize != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Arcade3DButton(
                            text = data.claimActionLabel.uppercase(Locale.US),
                            faceTop = Color(0xFFFFDA55),
                            faceBottom = Color(0xFFF2A900),
                            bezelColor = Color(0xFFA86F00),
                            contentColor = navyDeep,
                            onClick = onClaimPrize,
                            leadingIcon = {
                                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = navyDeep, modifier = Modifier.size(18.dp))
                            },
                            modifier = Modifier.testTag("game_over_claim_button")
                        )
                    }

                    if (data.opponentRequestedRematch && !data.rematchPendingLabel.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = data.rematchPendingLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // PRIMARY 3D GLOSSY BUTTON: PLAY AGAIN
                    Arcade3DButton(
                        text = "PLAY AGAIN",
                        faceTop = playAgainFaceTop,
                        faceBottom = playAgainFaceBottom,
                        bezelColor = playAgainBezel,
                        contentColor = Color.White,
                        onClick = onPlayAgain,
                        modifier = Modifier.testTag("game_over_play_again_button")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // SECONDARY 3D GLOSSY BUTTON: EXIT
                    Arcade3DButton(
                        text = "EXIT",
                        faceTop = exitFaceTop,
                        faceBottom = exitFaceBottom,
                        bezelColor = exitBezel,
                        contentColor = Color.White,
                        onClick = onExit,
                        modifier = Modifier.testTag("game_over_exit_button")
                    )

                    // Optional compact utility links tucked neatly underneath
                    val shareContext = LocalContext.current
                    val hasSeedReplay = data.mode == OyaGameOverMode.PRACTICE && onReplaySameSeed != null
                    val hasSecondary = !data.secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null
                    val isWin = data.outcomeLabel.equals("WIN", ignoreCase = true)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val myHandle = listOfNotNull(data.player1, data.player2)
                                    .firstOrNull { it.isMe }
                                    ?.oyaId
                                    .orEmpty()
                                val headline = when {
                                    isWin -> "VICTORY!"
                                    data.isNewBest -> "NEW BEST!"
                                    data.mode == OyaGameOverMode.TOURNAMENT -> "TOURNAMENT RUN"
                                    else -> "GAME OVER"
                                }
                                val badge = when {
                                    isWin && data.mode == OyaGameOverMode.DUEL_1V1 -> "1V1 DUEL WINNER"
                                    data.mode == OyaGameOverMode.TOURNAMENT -> "TOURNAMENT"
                                    data.isNewBest -> "PERSONAL RECORD"
                                    else -> "ARCADE RUN"
                                }
                                OyaVictoryCardSharer.shareVictoryCard(
                                    context = shareContext,
                                    data = OyaVictoryCardData(
                                        headline = headline,
                                        gameName = data.gameName,
                                        scoreText = String.format(Locale.US, "%,d", data.finalScore),
                                        subtitle = if (data.bestScore > 0 && !data.isNewBest) {
                                            "Best: ${String.format(Locale.US, "%,d", data.bestScore)}"
                                        } else {
                                            data.endReasonLabel
                                        },
                                        badgeLabel = badge,
                                        prizeCoins = if (isWin) data.coinsEarned else 0L,
                                        playerOyaId = myHandle,
                                        isTournamentCup = data.mode == OyaGameOverMode.TOURNAMENT && isWin
                                    )
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("game_over_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share victory card",
                                tint = lime,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isWin || data.isNewBest) "Share Victory" else "Share Score",
                                style = MaterialTheme.typography.labelMedium,
                                color = lime,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (hasSeedReplay && onReplaySameSeed != null) {
                            TextButton(
                                onClick = onReplaySameSeed,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("game_over_replay_seed_link")
                            ) {
                                Text(
                                    text = data.replaySeedLabel ?: "Replay Seed",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (hasSecondary && onSecondaryAction != null) {
                            TextButton(
                                onClick = onSecondaryAction,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("game_over_secondary_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SportsKabaddi,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = data.secondaryActionLabel.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Chunky glossy 3D arcade button matching the reference modal:
 * darker bottom bezel lip, bright rounded face gradient, and top-left specular shine pill.
 */
@Composable
internal fun Arcade3DButton(
    text: String,
    faceTop: Color,
    faceBottom: Color,
    bezelColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val lipHeight = if (isPressed && enabled) 2.dp else 5.dp
    val faceOffset = if (isPressed && enabled) 3.dp else 0.dp
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                onClick = onClick
            )
    ) {
        // Darker 3D bottom bezel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(53.dp)
                .align(Alignment.BottomCenter)
                .clip(shape)
                .background(bezelColor)
        )

        // Glossy main face
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp - lipHeight)
                .offset(y = faceOffset)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(faceTop, faceBottom)))
                .border(1.dp, Color.White.copy(alpha = 0.22f), shape),
            contentAlignment = Alignment.Center
        ) {
            // Subtle top gloss strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.14f))
            )

            // Signature top-left specular oval pill highlight
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 7.dp)
                    .width(15.dp)
                    .height(8.dp)
                    .rotate(-18f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.50f))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = TextStyle(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = contentColor,
                        letterSpacing = 0.8.sp,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.28f),
                            offset = Offset(0f, 2f),
                            blurRadius = 0f
                        )
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun VersusColumn(
    player: GameOverPlayerResult,
    lime: Color,
    gold: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
            if (player.isWinner) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = "Winner",
                    tint = gold,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        AvatarBadge(avatarId = player.avatarId, size = 46.dp)
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = "@${player.oyaId}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (player.isMe) Color.White else Color.White.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = String.format(Locale.US, "%,d", player.score),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black,
            color = if (player.isWinner) lime else Color.White.copy(alpha = 0.9f),
            maxLines = 1
        )
    }
}
