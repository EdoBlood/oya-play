package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameLaunchParams
import com.example.game.OyaGameRegistry
import com.example.game.PracticeStatsStore
import com.example.game.observeConnectivity
import com.example.model.ArenaStakeTiers
import com.example.model.GameMatch
import com.example.model.OyaCatalog
import com.example.model.UiState
import com.example.model.UserAccount
import com.example.ui.components.AfroPatternBackground
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GameOverPlayerResult
import com.example.ui.components.MatchPoolBreakdownBanner
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaGameLoadingScreen
import com.example.ui.components.OyaGameOverData
import com.example.ui.components.OyaGameOverModal
import com.example.ui.components.OyaGameOverMode
import com.example.ui.components.OyaLoadingCard
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import com.example.viewmodel.OyaViewModel
import com.example.wallet.OyaWalletModule
import com.example.wallet.VirtualSettlementType
import kotlinx.coroutines.delay

@Composable
fun MatchFlowScreen(
    matchId: String,
    account: UserAccount,
    viewModel: OyaViewModel,
    onExitToCompete: () -> Unit,
    onOpenRematch: (String) -> Unit
) {
    BackHandler(onBack = onExitToCompete)
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val matchState by viewModel.observeMatch(matchId).collectAsStateWithLifecycle(initialValue = UiState.Loading)
    val isOnline by observeConnectivity(context).collectAsStateWithLifecycle(initialValue = true)

    var showStatsDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        AfroPatternBackground(modifier = Modifier.fillMaxSize())

        when (val state = matchState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    OyaLoadingCard("Connecting to match room...")
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    OyaErrorCard(state.message, onRetry = onExitToCompete)
                }
            }
            is UiState.Success -> {
                val match = state.data
                if (match == null) {
                    Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        OyaErrorCard("Match not found.", onRetry = onExitToCompete)
                    }
                } else {
                    val pendingUpload = viewModel.getPendingUpload(match.id)
                    LaunchedEffect(isOnline, pendingUpload?.matchId) {
                        if (isOnline && pendingUpload != null) {
                            viewModel.retryPendingUpload(match)
                        }
                    }

                    when (match.status) {
                        "waiting", "ready_check" -> {
                            MatchReadyLobbyView(
                                match = match,
                                currentUid = account.userId,
                                currentCoins = account.coins,
                                onToggleReady = { ready -> viewModel.setPlayerReady(match, ready) },
                                onCancel = {
                                    viewModel.cancelMatch(match.id)
                                    onExitToCompete()
                                },
                                onBack = onExitToCompete
                            )
                        }
                        "countdown" -> {
                            MatchCountdownView(
                                match = match,
                                onCountdownFinished = {
                                    viewModel.markMatchInProgress(match.id)
                                }
                            )
                        }
                        "in_progress" -> {
                            if (pendingUpload != null) {
                                PendingUploadView(
                                    match = match,
                                    isOnline = isOnline,
                                    deadlineMillis = pendingUpload.deadlineMillis,
                                    onRetryNow = { viewModel.retryPendingUpload(match) },
                                    onPlayAnotherGame = onExitToCompete,
                                    onExpired = { viewModel.cancelMatch(match.id) }
                                )
                            } else {
                                var matchArenaReady by remember(match.id) { mutableStateOf(false) }
                                if (!matchArenaReady) {
                                    val gameAccent = Color(
                                        OyaCatalog.games.firstOrNull { it.id == match.gameId }?.accentHex ?: 0xFFC6FF00L
                                    )
                                    OyaGameLoadingScreen(
                                        gameTitle = match.gameName,
                                        accentColor = gameAccent,
                                        modeLabel = "LIVE 1V1 • 3:00",
                                        durationMs = 5_000L,
                                        prepareOnline = { viewModel.verifyMatchServerOnline(match.id) },
                                        onReady = { matchArenaReady = true },
                                        onExit = onExitToCompete
                                    )
                                } else {
                                    MatchLiveArenaView(
                                        match = match,
                                        hapticsEnabled = account.hapticsEnabled,
                                        soundEnabled = account.soundEnabled,
                                        isOnline = isOnline,
                                        onGameComplete = { result ->
                                            if (result.extra["discarded"]?.toString() == "true") {
                                                viewModel.cancelMatch(match.id)
                                                onExitToCompete()
                                                return@MatchLiveArenaView
                                            }
                                            PracticeStatsStore(context).saveMatchExtras(match.id, result.extra)
                                            viewModel.submitMatchResult(
                                                match = match,
                                                score = result.score,
                                                timePlayedSec = (result.timePlayedMs / 1000L).toInt().coerceAtLeast(1),
                                                tapCount = result.tapRecord.size,
                                                isOnline = isOnline,
                                                extra = result.extra,
                                                timePlayedMs = result.timePlayedMs
                                            ) { _ -> }
                                        }
                                    )
                                }
                            }
                        }
                        "uploading" -> {
                            val myUploaded = if (match.player1Uid == account.userId) match.player1Uploaded else match.player2Uploaded
                            val deadline = when {
                                pendingUpload != null -> pendingUpload.deadlineMillis
                                match.uploadDeadlineMillis > 0L -> match.uploadDeadlineMillis
                                else -> System.currentTimeMillis() + OyaCatalog.UPLOAD_WINDOW_MILLIS
                            }
                            if (!myUploaded && pendingUpload != null) {
                                PendingUploadView(
                                    match = match,
                                    isOnline = isOnline,
                                    deadlineMillis = deadline,
                                    onRetryNow = { viewModel.retryPendingUpload(match) },
                                    onPlayAnotherGame = onExitToCompete,
                                    onExpired = { viewModel.cancelMatch(match.id) }
                                )
                            } else {
                                WaitingForOpponentUploadView(
                                    match = match,
                                    deadlineMillis = deadline,
                                    onPlayAnotherGame = onExitToCompete,
                                    onExpired = { viewModel.cancelMatch(match.id) }
                                )
                            }
                        }
                        "completed", "cancelled" -> {
                            MatchResultView(
                                match = match,
                                currentUid = account.userId,
                                hapticsEnabled = account.hapticsEnabled,
                                onClaimSettlement = { viewModel.claimMatchSettlement(match) },
                                onPlayAgain = {
                                    viewModel.createQuickMatch(
                                        creator = account,
                                        gameId = match.gameId,
                                        gameName = match.gameName,
                                        durationSec = OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
                                        stakeTier = ArenaStakeTiers.byEntryFee(match.entryFee),
                                        onMatchCreated = onOpenRematch
                                    )
                                },
                                onRematch = {
                                    viewModel.requestRematch(
                                        finishedMatch = match,
                                        requester = account,
                                        onOpenMatch = onOpenRematch
                                    )
                                },
                                onExit = onExitToCompete
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchReadyLobbyView(
    match: GameMatch,
    currentUid: String,
    currentCoins: Long,
    onToggleReady: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    val isP1 = match.player1Uid == currentUid
    val myReady = if (isP1) match.player1Ready else match.player2Ready
    val hasOpponent = match.player2Uid.isNotBlank()
    val p2NeedsStake = !isP1 && match.entryFee > 0L && !match.player2Paid
    val canAffordStake = !p2NeedsStake || currentCoins >= match.entryFee

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("match_lobby_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column {
                Text(match.gameName.uppercase(), style = MaterialTheme.typography.headlineMedium, color = accents.lime)
                Text("Match ID: ${match.id.take(8)} • 3:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Surface(
            color = OyaCard,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accents.border, RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("PRE-MATCH READY CHECK", style = MaterialTheme.typography.labelLarge, color = accents.gold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerSlotCard(
                        oyaId = "@${match.player1OyaId}",
                        avatarId = match.player1AvatarId,
                        level = match.player1Level,
                        ready = match.player1Ready,
                        accent = accents.lime,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "VS",
                        style = MaterialTheme.typography.headlineLarge,
                        color = accents.coral,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    if (hasOpponent) {
                        PlayerSlotCard(
                            oyaId = "@${match.player2OyaId}",
                            avatarId = match.player2AvatarId,
                            level = match.player2Level,
                            ready = match.player2Ready,
                            accent = accents.orange,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                color = OyaCardElevated,
                                shape = CircleShape,
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("?", style = MaterialTheme.typography.headlineMedium, color = accents.muted)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Waiting...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                MatchPoolBreakdownBanner(match = match)

                Text(
                    text = when {
                        p2NeedsStake && !canAffordStake ->
                            "You need ${match.entryFee} virtual OYA Coins to accept (you have $currentCoins)."
                        p2NeedsStake ->
                            "Tapping Ready locks your ${match.entryFee} OYA virtual stake into the pot."
                        hasOpponent ->
                            "Both players must tap Ready to start the 3-2-1 countdown."
                        else ->
                            "Waiting for an opponent to join from Quick Match."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (p2NeedsStake && !canAffordStake) accents.coral else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleReady(!myReady)
                },
                enabled = hasOpponent && (myReady || canAffordStake),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (myReady) accents.lime else if (p2NeedsStake) accents.gold else accents.orange,
                    contentColor = OyaBackground
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("match_ready_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        myReady -> "READY! (TAP TO UNREADY)"
                        p2NeedsStake && !canAffordStake -> "NEED ${match.entryFee} OYA COINS"
                        p2NeedsStake -> "PAY ${match.entryFee} OYA & READY"
                        else -> "I'M READY"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cancel_match_button")
            ) {
                Text("Cancel Match", color = accents.coral)
            }
        }
    }
}

@Composable
private fun PlayerSlotCard(
    oyaId: String,
    avatarId: String,
    level: Long,
    ready: Boolean,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AvatarBadge(avatarId = avatarId, size = 56.dp)
        Spacer(modifier = Modifier.height(6.dp))
        Text(oyaId, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text("LVL $level", style = MaterialTheme.typography.labelSmall, color = accent)
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            color = if (ready) accents.lime.copy(alpha = 0.2f) else OyaCardElevated,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = if (ready) "READY" else "NOT READY",
                style = MaterialTheme.typography.labelSmall,
                color = if (ready) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun MatchCountdownView(
    match: GameMatch,
    onCountdownFinished: () -> Unit
) {
    val accents = LocalOyaColors.current
    var count by remember(match.id) { mutableIntStateOf(3) }
    val scale by animateFloatAsState(
        targetValue = if (count > 0) 1.15f else 1f,
        animationSpec = tween(250),
        label = "countdownScale"
    )

    LaunchedEffect(match.id) {
        while (count > 0) {
            delay(1000L)
            count -= 1
        }
        delay(550L)
        onCountdownFinished()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("GAME IS STARTING", style = MaterialTheme.typography.labelLarge, color = accents.lime)
        Spacer(modifier = Modifier.height(6.dp))
        Text(match.gameName, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(modifier = Modifier.height(28.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AvatarBadge(avatarId = match.player1AvatarId, size = 64.dp)
                Spacer(modifier = Modifier.height(6.dp))
                Text("@${match.player1OyaId}", style = MaterialTheme.typography.titleSmall)
            }
            Text("VS", style = MaterialTheme.typography.displayMedium, color = accents.coral)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AvatarBadge(avatarId = match.player2AvatarId, size = 64.dp)
                Spacer(modifier = Modifier.height(6.dp))
                Text("@${match.player2OyaId}", style = MaterialTheme.typography.titleSmall)
            }
        }

        Spacer(modifier = Modifier.height(34.dp))

        Box(
            modifier = Modifier
                .size(120.dp)
                .scale(scale)
                .border(3.dp, if (count == 0) accents.lime else accents.orange, CircleShape)
                .background(OyaCard, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (count > 0) count.toString() else "OYA!",
                style = if (count > 0) MaterialTheme.typography.displayLarge else MaterialTheme.typography.headlineLarge,
                color = if (count > 0) accents.lime else accents.gold
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Surface(
            color = accents.gold.copy(alpha = 0.14f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.border(1.dp, accents.gold.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
        ) {
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = accents.gold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Do not disconnect", style = MaterialTheme.typography.labelLarge, color = accents.gold)
            }
        }
    }
}

@Composable
private fun MatchLiveArenaView(
    match: GameMatch,
    hapticsEnabled: Boolean,
    soundEnabled: Boolean,
    isOnline: Boolean,
    onGameComplete: (com.example.game.GameResult) -> Unit
) {
    val accents = LocalOyaColors.current
    val plugin = remember(match.gameId) { OyaGameRegistry.resolvePlugin(match.gameId) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${match.gameName} • @${match.player1OyaId} vs @${match.player2OyaId.ifBlank { "Solo" }}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Surface(
                color = if (isOnline) accents.lime.copy(alpha = 0.15f) else accents.coral.copy(alpha = 0.18f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = if (isOnline) "ONLINE" else "OFFLINE • SAVING LOCAL",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOnline) accents.lime else accents.coral,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        plugin.GameCanvas(
            params = GameLaunchParams(
                matchId = match.id,
                randomSeed = match.seed,
                timeLimitMs = OyaCatalog.DEFAULT_MATCH_DURATION_SEC * 1000L,
                soundEnabled = soundEnabled
            ),
            hapticsEnabled = hapticsEnabled,
            onLiveScoreChange = {},
            onGameComplete = onGameComplete
        )
    }
}

@Composable
private fun PendingUploadView(
    match: GameMatch,
    isOnline: Boolean,
    deadlineMillis: Long,
    onRetryNow: () -> Unit,
    onPlayAnotherGame: () -> Unit,
    onExpired: () -> Unit
) {
    val accents = LocalOyaColors.current
    var remainingSec by remember(deadlineMillis) {
        mutableLongStateOf(((deadlineMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
    }

    LaunchedEffect(deadlineMillis) {
        while (remainingSec > 0L) {
            delay(1000L)
            remainingSec = ((deadlineMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        }
        onExpired()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (isOnline) Icons.Rounded.CloudUpload else Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = if (isOnline) accents.lime else accents.coral,
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (isOnline) "Uploading Match Score..." else "Network Dropped — Score Saved Locally",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        val mins = remainingSec / 60L
        val secs = remainingSec % 60L
        Text(
            text = "Upload window remaining: ${mins}m ${secs}s.\nIf no upload completes within 10 minutes, ${match.gameName} cancels automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onRetryNow,
            colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("RETRY UPLOAD NOW", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onPlayAnotherGame,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Play Another Game While Waiting")
        }
    }
}

@Composable
private fun WaitingForOpponentUploadView(
    match: GameMatch,
    deadlineMillis: Long,
    onPlayAnotherGame: () -> Unit,
    onExpired: () -> Unit
) {
    val accents = LocalOyaColors.current
    var remainingSec by remember(deadlineMillis) {
        mutableLongStateOf(((deadlineMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
    }

    LaunchedEffect(deadlineMillis) {
        while (remainingSec > 0L) {
            delay(1000L)
            remainingSec = ((deadlineMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        }
        onExpired()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = accents.purple, modifier = Modifier.size(52.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text("Your Score Is Uploaded!", style = MaterialTheme.typography.headlineMedium, color = accents.lime)
        Spacer(modifier = Modifier.height(8.dp))
        val mins = remainingSec / 60L
        val secs = remainingSec % 60L
        Text(
            text = "Waiting for opponent upload (${mins}m ${secs}s before auto-cancel). You can stay here or play another game.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onPlayAnotherGame,
            colors = ButtonDefaults.buttonColors(containerColor = accents.orange, contentColor = OyaBackground),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("PLAY ANOTHER GAME", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun MatchResultView(
    match: GameMatch,
    currentUid: String,
    hapticsEnabled: Boolean,
    onClaimSettlement: () -> Unit,
    onPlayAgain: () -> Unit,
    onRematch: () -> Unit,
    onExit: () -> Unit
) {
    val localContext = LocalContext.current
    val practiceStore = remember(localContext) { PracticeStatsStore(localContext) }
    val matchExtras = remember(match.id) { practiceStore.getMatchExtras(match.id) }
    val walletPreview = remember(match, currentUid) {
        OyaWalletModule.service.previewSettlement(match, currentUid)
    }

    val isP1 = match.player1Uid == currentUid
    val myScore = if (isP1) match.player1Score.toInt() else match.player2Score.toInt()
    val myTimeSec = if (isP1) match.player1TimePlayedSec else match.player2TimePlayedSec
    val myTapCount = if (isP1) match.player1TapCount else match.player2TapCount

    val isCancelled = match.status == "cancelled"
    val isDraw = !isCancelled && match.winnerUid.isBlank() && match.player2Uid.isNotBlank()
    val isWinner = !isCancelled && match.winnerUid == currentUid

    val outcomeLabel = when {
        isCancelled -> "CANCELLED"
        isDraw -> "DRAW"
        isWinner -> "WIN"
        else -> "LOSE"
    }
    val xpReward = when {
        isCancelled -> 0L
        isWinner -> 50L
        isDraw -> 25L
        else -> 15L
    }
    val coinsEarned = if (
        walletPreview.type == VirtualSettlementType.WINNER_PRIZE &&
        walletPreview.amountCoins > 0L
    ) walletPreview.amountCoins else 0L

    val claimLabel = when {
        walletPreview.type == VirtualSettlementType.WINNER_PRIZE && !walletPreview.alreadyClaimed ->
            "Claim Prize (+${walletPreview.amountCoins} OYA)"
        walletPreview.type == VirtualSettlementType.REFUND && !walletPreview.alreadyClaimed ->
            "Claim Refund (+${walletPreview.amountCoins} OYA)"
        else -> null
    }
    val prizeLabel = when {
        isWinner && match.prizePool > 0L -> "+${match.prizePool} OYA"
        isDraw && match.entryFee > 0L -> "Refunded"
        else -> ""
    }

    val opponentRequestedRematch =
        match.rematchMatchId.isNotBlank() && match.rematchRequestedByUid != currentUid
    val iRequestedRematch =
        match.rematchMatchId.isNotBlank() && match.rematchRequestedByUid == currentUid
    val secondaryLabel = when {
        opponentRequestedRematch -> "Accept Rematch"
        iRequestedRematch -> "Rematch Sent"
        match.player2Uid.isNotBlank() -> "Rematch"
        else -> "Play Ranked 1v1"
    }
    val opponentHandle = if (isP1) match.player2OyaId else match.player1OyaId

    OyaGameOverModal(
        data = OyaGameOverData(
            gameName = match.gameName,
            mode = if (!match.tournamentId.isNullOrBlank()) OyaGameOverMode.TOURNAMENT else OyaGameOverMode.DUEL_1V1,
            finalScore = myScore,
            bestScore = maxOf(practiceStore.getRecord(match.gameId).bestScore, myScore),
            isNewBest = myScore > 0 && myScore >= practiceStore.getRecord(match.gameId).bestScore && isWinner,
            outcomeLabel = outcomeLabel,
            prizeLabel = prizeLabel,
            coinsEarned = coinsEarned,
            xpEarned = xpReward,
            rewardNote = if (isCancelled) "Match cancelled — no XP awarded." else "",
            stats = buildGameOverStatsFromStrings(
                extra = matchExtras,
                timePlayedSec = myTimeSec,
                tapCount = myTapCount
            ),
            player1 = GameOverPlayerResult(
                oyaId = match.player1OyaId.ifBlank { "Player1" },
                avatarId = match.player1AvatarId.ifBlank { "avatar_lion" },
                score = match.player1Score,
                isWinner = !isCancelled && match.winnerUid == match.player1Uid,
                isMe = isP1
            ),
            player2 = if (match.player2Uid.isNotBlank()) GameOverPlayerResult(
                oyaId = match.player2OyaId.ifBlank { "Player2" },
                avatarId = match.player2AvatarId.ifBlank { "avatar_falcon" },
                score = match.player2Score,
                isWinner = !isCancelled && match.winnerUid == match.player2Uid,
                isMe = !isP1
            ) else null,
            claimActionLabel = claimLabel,
            opponentRequestedRematch = opponentRequestedRematch,
            rematchPendingLabel = if (opponentRequestedRematch) {
                "@${opponentHandle.ifBlank { "Opponent" }} wants a rematch (new seed)!"
            } else null,
            secondaryActionLabel = secondaryLabel,
            antiCheatNotice = if (match.replayStatus == "flagged" && match.flagReason.isNotBlank()) {
                "Flagged for review: ${match.flagReason}"
            } else null
        ),
        hapticsEnabled = hapticsEnabled,
        onPlayAgain = onPlayAgain,
        onSecondaryAction = onRematch,
        onClaimPrize = if (claimLabel != null) onClaimSettlement else null,
        onExit = onExit
    )
}

