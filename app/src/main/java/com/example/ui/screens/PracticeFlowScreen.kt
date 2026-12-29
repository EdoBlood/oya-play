package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.game.GameLaunchParams
import com.example.game.GameResult
import com.example.game.OyaGameRegistry
import com.example.model.AppConfig
import com.example.model.OyaCatalog
import com.example.model.ServerGameRun
import com.example.model.UserAccount
import com.example.ui.components.GameOverStatItem
import com.example.ui.components.OyaGameLoadingScreen
import com.example.ui.components.OyaGameOverData
import com.example.ui.components.OyaGameOverModal
import com.example.ui.components.OyaGameOverMode
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.viewmodel.OyaViewModel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Online-only Solo Practice flow:
 * - Always runs a 5-second online loading progress bar before opening any game.
 * - Requests a server seed (`createGameRun` / live Firestore `gameRuns`) and syncs
 *   best score from `users/{uid}/gameStats/{gameId}`.
 * - Fixed 3-minute (180s) countdown on every game.
 * - Finishes on the shared OyaGameOverModal titled "Game Over".
 */
@Composable
fun PracticeFlowScreen(
    gameId: String,
    account: UserAccount,
    @Suppress("UNUSED_PARAMETER") appConfig: AppConfig,
    viewModel: OyaViewModel,
    onExitToGames: () -> Unit,
    onGoToCompete: () -> Unit,
    tournamentId: String = "",
    tournamentName: String = ""
) {
    val accents = LocalOyaColors.current
    val scope = rememberCoroutineScope()
    val game = remember(gameId) {
        OyaCatalog.games.firstOrNull { it.id == gameId } ?: OyaCatalog.games.first()
    }
    val plugin = remember(game.id) { OyaGameRegistry.resolvePlugin(game.id) }
    val accent = Color(game.accentHex)

    val fixedDurationMs = OyaCatalog.DEFAULT_MATCH_DURATION_SEC * 1000L
    var runCounter by remember(game.id) { mutableIntStateOf(1) }
    var isLoadingRun by remember(game.id) { mutableStateOf(true) }
    var keepPreviousSeed by remember(game.id) { mutableStateOf(false) }
    var activeRun by remember(game.id) { mutableStateOf<ServerGameRun?>(null) }
    var bestScore by remember(game.id) { mutableIntStateOf(0) }
    var lastResult by remember(game.id) { mutableStateOf<GameResult?>(null) }
    var isNewBest by remember(game.id) { mutableStateOf(false) }
    var saveNotice by remember(game.id) { mutableStateOf<String?>(null) }

    BackHandler(onBack = onExitToGames)

    fun startNewRun(keepSameSeed: Boolean = false) {
        keepPreviousSeed = keepSameSeed && activeRun != null
        runCounter += 1
        lastResult = null
        isNewBest = false
        saveNotice = null
        isLoadingRun = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        if (isLoadingRun || activeRun == null) {
            key(game.id, runCounter) {
                OyaGameLoadingScreen(
                    gameTitle = game.title,
                    accentColor = accent,
                    modeLabel = if (tournamentId.isNotBlank()) "TOURNAMENT • 3:00" else "ONLINE PRACTICE • 3:00",
                    durationMs = 5_000L,
                    prepareOnline = {
                        val runResult = viewModel.startOnlinePracticeRun(game.id)
                        val statsResult = viewModel.fetchOnlineGameStats(game.id)
                        val run = runResult.getOrElse { return@OyaGameLoadingScreen Result.failure(it) }
                        val serverStats = statsResult.getOrElse { return@OyaGameLoadingScreen Result.failure(it) }
                        val finalRun = if (keepPreviousSeed && activeRun != null) {
                            run.copy(seed = activeRun!!.seed)
                        } else {
                            run
                        }
                        activeRun = finalRun
                        bestScore = serverStats.bestScore.toInt()
                        Result.success(Unit)
                    },
                    onReady = { isLoadingRun = false },
                    onExit = onExitToGames
                )
            }
            return@Box
        }

        val currentRun = activeRun!!
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal header bar for games without their own slim top HUD
            if (game.id != "block_puzzle" && game.id != "runner_shooter") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onExitToGames,
                            modifier = Modifier.testTag("practice_playing_back")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit Practice")
                        }
                        Column {
                            Text(
                                text = "${game.title} • ONLINE",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )
                            Text(
                                text = "Best: ${String.format(Locale.US, "%,d", bestScore)} • 3:00",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = { startNewRun(keepSameSeed = false) },
                        modifier = Modifier.testTag("practice_restart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Restart Practice",
                            tint = accents.lime
                        )
                    }
                }
            }

            plugin.GameCanvas(
                params = GameLaunchParams(
                    matchId = "practice_${game.id}_${runCounter}_${currentRun.runId.ifBlank { currentRun.seed.toString() }}",
                    randomSeed = currentRun.seed,
                    timeLimitMs = fixedDurationMs,
                    soundEnabled = account.soundEnabled
                ),
                hapticsEnabled = account.hapticsEnabled,
                onLiveScoreChange = {},
                onGameComplete = { result ->
                    if (result.extra["discarded"]?.toString() == "true") {
                        scope.launch {
                            viewModel.recordOnlinePracticeRun(
                                run = currentRun,
                                score = 0,
                                timePlayedMs = result.timePlayedMs,
                                tapCount = result.tapRecord.size,
                                extra = result.extra
                            )
                        }
                        onExitToGames()
                    } else {
                        lastResult = result
                        scope.launch {
                            viewModel.recordOnlinePracticeRun(
                                run = currentRun,
                                score = result.score,
                                timePlayedMs = result.timePlayedMs,
                                tapCount = result.tapRecord.size,
                                extra = result.extra
                            ).onSuccess { outcome ->
                                if (outcome.verified) {
                                    bestScore = maxOf(bestScore, outcome.bestScore)
                                    isNewBest = outcome.isNewBest
                                    saveNotice = if (tournamentId.isNotBlank()) {
                                        viewModel.submitTournamentScore(tournamentId, result.score.toLong())
                                        "Score submitted to ${tournamentName.ifBlank { "tournament" }}!"
                                    } else null
                                } else {
                                    saveNotice = outcome.message.ifBlank { "Score rejected by verification." }
                                }
                            }.onFailure { err ->
                                saveNotice = err.localizedMessage ?: "Could not sync score online."
                            }
                        }
                    }
                }
            )
        }

        val completed = lastResult
        if (completed != null) {
            val endReasonRaw = completed.extra["endReason"]?.toString().orEmpty()
            val endReasonLabel = when (endReasonRaw) {
                "time_up" -> "Time's up"
                "no_moves" -> "Out of moves"
                "out_of_lives" -> "Out of hearts"
                else -> ""
            }
            OyaGameOverModal(
                data = OyaGameOverData(
                    gameName = game.title,
                    mode = OyaGameOverMode.PRACTICE,
                    finalScore = completed.score,
                    bestScore = maxOf(bestScore, completed.score),
                    isNewBest = isNewBest,
                    endReasonLabel = endReasonLabel,
                    stats = buildGameOverStats(completed),
                    antiCheatNotice = saveNotice,
                    replaySeedLabel = "Replay Same Seed",
                    secondaryActionLabel = if (!game.comingSoon) "Play Ranked 1v1" else null
                ),
                hapticsEnabled = account.hapticsEnabled,
                onPlayAgain = { startNewRun(keepSameSeed = false) },
                onReplaySameSeed = { startNewRun(keepSameSeed = true) },
                onSecondaryAction = if (!game.comingSoon) onGoToCompete else null,
                onExit = onExitToGames
            )
        }
    }
}

/**
 * Shared helper converting GameResult extras into concise stat tiles for OyaGameOverModal.
 */
fun buildGameOverStats(result: GameResult): List<GameOverStatItem> {
    val extra = result.extra
    val items = mutableListOf<GameOverStatItem>()

    extra["linesCleared"]?.toString()?.let {
        items.add(GameOverStatItem("LINES", it, 0xFF5CF2FF))
    }
    extra["longestCombo"]?.toString()?.let {
        items.add(GameOverStatItem("COMBO", "x${it.toIntOrNull()?.coerceAtLeast(1) ?: 1}", 0xFFD6B4FF))
    }
    extra["heightReached"]?.toString()?.let {
        items.add(GameOverStatItem("HEIGHT", "${it}m", 0xFFC6FF00))
    }
    extra["itemsCollected"]?.toString()?.let {
        items.add(GameOverStatItem("ITEMS", it, 0xFFFFC933))
    }
    extra["wpm"]?.toString()?.let {
        items.add(GameOverStatItem("WPM", it, 0xFF38BDF8))
    }
    extra["poppedCount"]?.toString()?.let {
        items.add(GameOverStatItem("POPPED", it, 0xFFFF7A2E))
    }
    extra["accuracyPct"]?.toString()?.let {
        items.add(GameOverStatItem("ACC", "$it%", 0xFFC6FF00))
    }
    extra["wordsTyped"]?.toString()?.let {
        items.add(GameOverStatItem("WORDS", it, 0xFFFFC933))
    }
    extra["kills"]?.toString()?.let {
        items.add(GameOverStatItem("KILLS", it, 0xFFFF4D6D))
    }
    extra["cashCollected"]?.toString()?.let {
        items.add(GameOverStatItem("CASH", "$$it", 0xFFFFC933))
    }
    extra["dronesBlasted"]?.toString()?.let {
        items.add(GameOverStatItem("BLASTED", it, 0xFFFF7A2E))
    }
    extra["waveReached"]?.toString()?.let {
        items.add(GameOverStatItem("WAVE", it, 0xFFFFC933))
    }
    extra["distanceMeters"]?.toString()?.let {
        items.add(GameOverStatItem("DIST", "${it}m", 0xFFC6FF00))
    }

    if (items.isEmpty()) {
        val playedSec = (result.timePlayedMs / 1000L).coerceAtLeast(1L)
        items.add(GameOverStatItem("TIME", "${playedSec}s", 0xFF5CF2FF))
        items.add(GameOverStatItem("ACTIONS", result.tapRecord.size.toString(), 0xFFD6B4FF))
    }
    return items.take(3)
}

fun buildGameOverStatsFromStrings(
    extra: Map<String, String>,
    timePlayedSec: Long = 0L,
    tapCount: Long = 0L
): List<GameOverStatItem> {
    val items = mutableListOf<GameOverStatItem>()
    extra["linesCleared"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("LINES", it, 0xFF5CF2FF))
    }
    extra["longestCombo"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("COMBO", "x${it.toIntOrNull()?.coerceAtLeast(1) ?: 1}", 0xFFD6B4FF))
    }
    extra["heightReached"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("HEIGHT", "${it}m", 0xFFC6FF00))
    }
    extra["itemsCollected"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("ITEMS", it, 0xFFFFC933))
    }
    extra["wpm"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("WPM", it, 0xFF38BDF8))
    }
    extra["poppedCount"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("POPPED", it, 0xFFFF7A2E))
    }
    extra["accuracyPct"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("ACC", "$it%", 0xFFC6FF00))
    }
    extra["wordsTyped"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("WORDS", it, 0xFFFFC933))
    }
    extra["kills"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("KILLS", it, 0xFFFF4D6D))
    }
    extra["cashCollected"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("CASH", "$$it", 0xFFFFC933))
    }
    extra["dronesBlasted"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("BLASTED", it, 0xFFFF7A2E))
    }
    extra["waveReached"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("WAVE", it, 0xFFFFC933))
    }
    extra["distanceMeters"]?.takeIf { it.isNotBlank() }?.let {
        items.add(GameOverStatItem("DIST", "${it}m", 0xFFC6FF00))
    }
    if (items.isEmpty() && (timePlayedSec > 0L || tapCount > 0L)) {
        items.add(GameOverStatItem("TIME", "${timePlayedSec.coerceAtLeast(1L)}s", 0xFF5CF2FF))
        items.add(GameOverStatItem("ACTIONS", tapCount.toString(), 0xFFD6B4FF))
    }
    return items.take(3)
}
