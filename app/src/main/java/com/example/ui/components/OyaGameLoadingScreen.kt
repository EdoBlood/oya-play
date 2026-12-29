package com.example.ui.components

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.observeConnectivity
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCardElevated
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope

private fun isNetworkAvailable(context: Context): Boolean {
    val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * Shared 5-second online-only game loader shown before launching any game.
 * - Runs a smooth 0% → 100% progress bar over 5,000 ms.
 * - In parallel, executes [prepareOnline] (e.g., server seed request + stats sync).
 * - Blocks game entry and displays a "No connection" screen with Retry if offline or if server setup fails.
 */
@Composable
fun OyaGameLoadingScreen(
    gameTitle: String,
    accentColor: Color,
    modeLabel: String = "ONLINE • 3:00",
    durationMs: Long = 5_000L,
    prepareOnline: suspend () -> Result<Unit>,
    onReady: () -> Unit,
    onExit: () -> Unit
) {
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val isOnline by observeConnectivity(context).collectAsStateWithLifecycle(
        initialValue = isNetworkAvailable(context)
    )

    var attemptKey by remember { mutableIntStateOf(0) }
    var progress by remember(attemptKey) { mutableFloatStateOf(0f) }
    var errorMessage by remember(attemptKey) { mutableStateOf<String?>(null) }
    var serverReady by remember(attemptKey) { mutableStateOf(false) }

    val pulseTransition = rememberInfiniteTransition(label = "gameLoaderPulse")
    val iconScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "iconPulse"
    )

    LaunchedEffect(attemptKey) {
        errorMessage = null
        progress = 0f
        serverReady = false

        if (!isNetworkAvailable(context)) {
            errorMessage = "No internet connection. Connect to play online."
            return@LaunchedEffect
        }

        val stepMs = 50L
        val totalSteps = (durationMs / stepMs).toInt().coerceAtLeast(1)

        coroutineScope {
            val onlineTask = async { prepareOnline() }

            for (step in 1..totalSteps) {
                if (!isNetworkAvailable(context)) {
                    onlineTask.cancel()
                    errorMessage = "Connection lost while loading. Please retry."
                    return@coroutineScope
                }
                delay(stepMs)
                progress = (step.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
            }

            val result = onlineTask.await()
            result
                .onSuccess {
                    serverReady = true
                    progress = 1f
                    delay(120L)
                    onReady()
                }
                .onFailure { err ->
                    errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Could not reach game server. Check your connection and retry."
                }
        }
    }

    val statusText = when {
        errorMessage != null -> "Connection required"
        progress < 0.22f -> "Checking live connection..."
        progress < 0.52f -> "Requesting server seed..."
        progress < 0.82f -> "Syncing player progress..."
        progress < 1f -> "Loading game arena..."
        serverReady -> "Ready!"
        else -> "Finalizing online check..."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        AfroPatternBackground(modifier = Modifier.fillMaxSize())

        Surface(
            color = OyaCardElevated,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (errorMessage != null) Color(0xFFFF334B).copy(alpha = 0.55f)
                    else accentColor.copy(alpha = 0.45f),
                    RoundedCornerShape(26.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .scale(if (errorMessage == null) iconScale else 1f)
                        .background(
                            (if (errorMessage != null) Color(0xFFFF334B) else accentColor).copy(alpha = 0.16f),
                            CircleShape
                        )
                        .border(
                            2.dp,
                            (if (errorMessage != null) Color(0xFFFF334B) else accentColor).copy(alpha = 0.65f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (errorMessage != null) Icons.Rounded.CloudOff
                        else if (serverReady) Icons.Rounded.CloudDone
                        else Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = if (errorMessage != null) Color(0xFFFF334B) else accentColor,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (errorMessage != null) "No connection" else gameTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (errorMessage != null) errorMessage.orEmpty() else modeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (errorMessage != null) Color(0xFFFF6B7A) else accents.lime,
                        textAlign = TextAlign.Center
                    )
                }

                if (errorMessage == null) {
                    // 5-second neon progress bar
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFF0A0F20))
                                .border(1.dp, accents.border, RoundedCornerShape(999.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(accentColor, accents.lime)
                                        )
                                    )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("game_loader_status")
                            )
                            Text(
                                text = "${(progress * 100f).toInt()}%",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accents.lime,
                                modifier = Modifier.testTag("game_loader_percent")
                            )
                        }
                    }

                    Text(
                        text = if (isOnline) "Online verified • Server sync active" else "Waiting for internet...",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOnline) accents.lime.copy(alpha = 0.85f) else Color(0xFFFF6B7A),
                        textAlign = TextAlign.Center
                    )
                } else {
                    Button(
                        onClick = { attemptKey += 1 },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.lime,
                            contentColor = OyaBackground
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("game_loader_retry")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Retry", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onExit,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("game_loader_back")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Back to Games")
                    }
                }
            }
        }
    }
}
