package com.example.game

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.game.arcade.CannonBlocksPlugin
import com.example.game.arcade.ColorTapPlugin
import com.example.game.arcade.HoleRushPlugin
import com.example.game.arcade.MemoryMatchPlugin
import com.example.game.arcade.ScrewPuzzlePlugin
import com.example.game.balloon.PopTheBalloonPlugin
import com.example.game.blockpuzzle.BlockPuzzlePlugin
import com.example.game.climber.ClimberPlugin
import com.example.game.runner.RunnerShooterPlugin
import com.example.game.typing.TypeRushPlugin
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Common Shared Game System contract.
 * Every Oya Play game plugs into this single interface without changing
 * lobby, countdown, networking, or result screens.
 */
data class GameLaunchParams(
    val matchId: String,
    val randomSeed: Long,
    val timeLimitMs: Long = 180_000L,
    val soundEnabled: Boolean = true
) {
    val seed: Long get() = randomSeed
    val timeLimitSec: Int get() = (timeLimitMs / 1000L).toInt().coerceAtLeast(1)
}

data class TapEvent(
    val timestampOffsetMs: Long,
    val xNorm: Float,
    val yNorm: Float,
    val action: String = "tap"
)

data class GameResult(
    val score: Int,
    val timePlayedMs: Long,
    val tapRecord: List<TapEvent>,
    val extra: Map<String, Any> = emptyMap()
)

interface OyaGamePlugin {
    val gameId: String
    val displayName: String

    @Composable
    fun GameCanvas(
        params: GameLaunchParams,
        hapticsEnabled: Boolean,
        onLiveScoreChange: (Int) -> Unit,
        onGameComplete: (GameResult) -> Unit
    )
}

object OyaGameRegistry {
    private val plugins: Map<String, OyaGamePlugin> = listOf(
        BlockPuzzlePlugin(),
        PopTheBalloonPlugin(),
        ClimberPlugin(),
        TypeRushPlugin(),
        CannonBlocksPlugin(),
        ScrewPuzzlePlugin(),
        HoleRushPlugin(),
        RunnerShooterPlugin(),
        ColorTapPlugin(),
        MemoryMatchPlugin(),
        ArenaSyncPlugin()
    ).associateBy { it.gameId }

    fun resolvePlugin(gameId: String): OyaGamePlugin {
        if (gameId == "climber") return plugins.getValue("sky_climber")
        if (gameId == "typing") return plugins.getValue("type_rush")
        return plugins[gameId] ?: ArenaSyncPlugin(overrideName = formatDisplayName(gameId))
    }

    private fun formatDisplayName(gameId: String): String {
        if (gameId == "arena_sync") return "Arena Sync"
        return gameId.split("_").joinToString(" ") { part ->
            part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }
}

/**
 * Fallback calibration arena plugin for unimplemented/coming-soon titles.
 */
class ArenaSyncPlugin(
    private val overrideName: String = "Arena Sync"
) : OyaGamePlugin {
    override val gameId: String = "arena_sync"
    override val displayName: String = overrideName

    @Composable
    override fun GameCanvas(
        params: GameLaunchParams,
        hapticsEnabled: Boolean,
        onLiveScoreChange: (Int) -> Unit,
        onGameComplete: (GameResult) -> Unit
    ) {
        val accents = LocalOyaColors.current
        val haptics = LocalHapticFeedback.current
        val rng = remember(params.randomSeed) { Random(params.randomSeed) }

        var remainingSec by remember(params.matchId) { mutableIntStateOf(params.timeLimitSec) }
        var score by remember(params.matchId) { mutableIntStateOf(0) }
        var combo by remember(params.matchId) { mutableIntStateOf(0) }
        var targetX by remember(params.randomSeed) { mutableStateOf(0.5f) }
        var targetY by remember(params.randomSeed) { mutableStateOf(0.5f) }
        var targetColorIdx by remember(params.randomSeed) { mutableIntStateOf(0) }
        val tapRecords = remember(params.matchId) { mutableStateListOf<TapEvent>() }
        val startElapsedMs = remember(params.matchId) { System.currentTimeMillis() }
        var finished by remember(params.matchId) { mutableStateOf(false) }

        val targetColors = listOf(accents.lime, accents.orange, accents.coral, accents.gold, accents.purple)

        fun finishNow() {
            if (finished) return
            finished = true
            val elapsedMs = (System.currentTimeMillis() - startElapsedMs)
                .coerceIn(1_000L, params.timeLimitMs)
            onGameComplete(
                GameResult(
                    score = score,
                    timePlayedMs = elapsedMs,
                    tapRecord = tapRecords.toList(),
                    extra = mapOf("mode" to "arena_sync")
                )
            )
        }

        LaunchedEffect(params.matchId) {
            while (remainingSec > 0 && !finished) {
                delay(1000L)
                remainingSec -= 1
            }
            if (!finished) {
                finishNow()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SCORE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = score.toString(),
                            style = MaterialTheme.typography.headlineLarge,
                            color = accents.lime
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "STREAK",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${combo}x",
                            style = MaterialTheme.typography.titleLarge,
                            color = accents.gold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "TIME LEFT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val mins = remainingSec / 60
                        val secs = remainingSec % 60
                        Text(
                            text = String.format("%d:%02d", mins, secs),
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (remainingSec <= 15) accents.coral else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Surface(
                color = Color(0xFF0E1424),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, accents.border, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val activeColor = targetColors[targetColorIdx % targetColors.size]
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(params.matchId, targetX, targetY) {
                                detectTapGestures { offset ->
                                    if (finished) return@detectTapGestures
                                    val xNorm = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val yNorm = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    tapRecords.add(
                                        TapEvent(
                                            timestampOffsetMs = System.currentTimeMillis() - startElapsedMs,
                                            xNorm = xNorm,
                                            yNorm = yNorm
                                        )
                                    )
                                    val cx = targetX * size.width
                                    val cy = targetY * size.height
                                    val dist = hypot(offset.x - cx, offset.y - cy)
                                    val hitRadius = size.width * 0.14f
                                    if (dist <= hitRadius) {
                                        combo += 1
                                        val points = 10 + (combo.coerceAtMost(10) * 2)
                                        score += points
                                        onLiveScoreChange(score)
                                        if (hapticsEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        targetX = 0.18f + rng.nextFloat() * 0.64f
                                        targetY = 0.18f + rng.nextFloat() * 0.64f
                                        targetColorIdx += 1
                                    } else {
                                        combo = 0
                                    }
                                }
                            }
                    ) {
                        val stepX = size.width / 6f
                        val stepY = size.height / 8f
                        for (i in 1..5) {
                            drawLine(
                                color = Color(0xFF1A233A),
                                start = Offset(stepX * i, 0f),
                                end = Offset(stepX * i, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        for (j in 1..7) {
                            drawLine(
                                color = Color(0xFF1A233A),
                                start = Offset(0f, stepY * j),
                                end = Offset(size.width, stepY * j),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        val center = Offset(targetX * size.width, targetY * size.height)
                        val radius = size.width * 0.11f
                        drawCircle(
                            color = activeColor.copy(alpha = 0.18f),
                            radius = radius * 1.45f,
                            center = center
                        )
                        drawCircle(
                            color = activeColor,
                            radius = radius,
                            center = center
                        )
                        drawCircle(
                            color = OyaBackground,
                            radius = radius * 0.42f,
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }

                    Text(
                        text = "SHARED ARENA ENGINE • SEED ${params.randomSeed.toString().takeLast(6)}\nTap glowing targets to record deterministic match score",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(12.dp)
                    )
                }
            }

            Button(
                onClick = { finishNow() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.orange,
                    contentColor = Color(0xFF0A0E1A)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("finish_match_button")
            ) {
                Text(
                    text = "FINISH & SUBMIT SCORE",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Local offline queue for match submissions so if network drops during play,
 * the match continues uninterrupted and uploads as soon as connectivity returns
 * within the 10-minute window.
 */
data class PendingMatchUpload(
    val matchId: String,
    val playerUid: String,
    val isPlayer1: Boolean,
    val score: Int,
    val timePlayedSec: Int,
    val tapCount: Int,
    val createdAtMillis: Long,
    val deadlineMillis: Long
)

class PendingMatchUploadStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("oya_pending_uploads", Context.MODE_PRIVATE)

    fun save(upload: PendingMatchUpload) {
        val current = getAll().filterNot { it.matchId == upload.matchId }.toMutableList()
        current.add(upload)
        persist(current)
    }

    fun remove(matchId: String) {
        val updated = getAll().filterNot { it.matchId == matchId }
        persist(updated)
    }

    fun get(matchId: String): PendingMatchUpload? = getAll().firstOrNull { it.matchId == matchId }

    fun getAll(): List<PendingMatchUpload> {
        val raw = prefs.getString(KEY_UPLOADS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        PendingMatchUpload(
                            matchId = obj.getString("matchId"),
                            playerUid = obj.getString("playerUid"),
                            isPlayer1 = obj.getBoolean("isPlayer1"),
                            score = obj.getInt("score"),
                            timePlayedSec = obj.getInt("timePlayedSec"),
                            tapCount = obj.getInt("tapCount"),
                            createdAtMillis = obj.getLong("createdAtMillis"),
                            deadlineMillis = obj.getLong("deadlineMillis")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persist(list: List<PendingMatchUpload>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("matchId", item.matchId)
                    put("playerUid", item.playerUid)
                    put("isPlayer1", item.isPlayer1)
                    put("score", item.score)
                    put("timePlayedSec", item.timePlayedSec)
                    put("tapCount", item.tapCount)
                    put("createdAtMillis", item.createdAtMillis)
                    put("deadlineMillis", item.deadlineMillis)
                }
            )
        }
        prefs.edit().putString(KEY_UPLOADS, arr.toString()).apply()
    }

    private companion object {
        const val KEY_UPLOADS = "pending_match_uploads"
    }
}

fun observeConnectivity(context: Context): Flow<Boolean> = callbackFlow {
    val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    fun checkNow(): Boolean {
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    trySend(checkNow())

    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(true)
        }

        override fun onLost(network: Network) {
            trySend(checkNow())
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            trySend(networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        }
    }

    val request = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()

    cm.registerNetworkCallback(request, callback)
    awaitClose { cm.unregisterNetworkCallback(callback) }
}

data class PracticeGameRecord(
    val bestScore: Int = 0,
    val sessionsPlayed: Int = 0,
    val lastScore: Int = 0
)

class PracticeStatsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("oya_practice_stats", Context.MODE_PRIVATE)

    fun getRecord(gameId: String): PracticeGameRecord {
        return PracticeGameRecord(
            bestScore = prefs.getInt("${gameId}_best", 0),
            sessionsPlayed = prefs.getInt("${gameId}_runs", 0),
            lastScore = prefs.getInt("${gameId}_last", 0)
        )
    }

    fun recordRun(gameId: String, score: Int): Boolean {
        val currentBest = prefs.getInt("${gameId}_best", 0)
        val runs = prefs.getInt("${gameId}_runs", 0) + 1
        val isNewBest = score > currentBest
        prefs.edit()
            .putInt("${gameId}_best", if (isNewBest) score else currentBest)
            .putInt("${gameId}_runs", runs)
            .putInt("${gameId}_last", score)
            .apply()
        return isNewBest
    }

    fun saveMatchExtras(matchId: String, extra: Map<String, Any>) {
        if (extra.isEmpty()) return
        val json = JSONObject().apply {
            extra.forEach { (k, v) -> put(k, v.toString()) }
        }
        prefs.edit().putString("match_extra_$matchId", json.toString()).apply()
    }

    fun getMatchExtras(matchId: String): Map<String, String> {
        val raw = prefs.getString("match_extra_$matchId", null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    put(key, obj.optString(key))
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
