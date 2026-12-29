package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.OyaCatalog
import com.example.model.Tournament
import com.example.model.TournamentEntry
import com.example.model.TournamentPotMath
import com.example.model.UserAccount
import com.example.ui.components.Arcade3DButton
import com.example.ui.components.AvatarBadge
import com.example.ui.components.TournamentPrizePoolDialog
import com.example.ui.components.oyaGameArtDrawable
import com.example.ui.theme.OyaBackground as OyaBg
import com.example.ui.theme.OyaBorder
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaGold
import com.example.ui.theme.OyaLime
import com.example.ui.theme.OyaTextMuted as OyaMuted
import com.example.ui.theme.OyaPurple
import com.example.ui.theme.OyaCardElevated as OyaSurface
import com.example.ui.theme.OyaTextPrimary as OyaWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

@Composable
fun TournamentDetailScreen(
    tournament: Tournament,
    account: UserAccount?,
    isSubmitting: Boolean,
    observeEntries: (String) -> Flow<List<TournamentEntry>>,
    onJoin: (Tournament) -> Unit,
    onLeave: (String) -> Unit,
    onPlayTournament: (Tournament) -> Unit,
    onPracticeGame: (String) -> Unit,
    onOpenWallet: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val entriesFlow = remember(tournament.id) { observeEntries(tournament.id) }
    val entries by entriesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var showPotInfoDialog by remember { mutableStateOf(false) }
    var showFullLeaderboard by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val effectiveStatus = TournamentPotMath.effectiveStatus(tournament, nowMs)
    val myEntry = remember(entries, account?.userId) {
        account?.userId?.let { uid -> entries.firstOrNull { it.userId == uid } }
    }
    val isJoined = myEntry != null
    val isFull = TournamentPotMath.isFull(tournament)
    val isFree = TournamentPotMath.isFree(tournament)
    val hasEnoughCoins = (account?.coins ?: 0L) >= tournament.entryFee
    val potRange = TournamentPotMath.formatPotRangeCompact(tournament)
    val progressFraction = if (tournament.maxPlayers > 0L) {
        (tournament.playerCount.toFloat() / tournament.maxPlayers.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val shareTournament = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, tournament.name)
            putExtra(Intent.EXTRA_TEXT, TournamentPotMath.buildShareInviteText(tournament))
        }
        context.startActivity(Intent.createChooser(intent, "Invite Friends"))
    }

    Scaffold(
        containerColor = OyaBg,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(bottom = 36.dp)
            ) {
            // Full-bleed Game Artwork Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                ) {
                    Image(
                        painter = painterResource(id = oyaGameArtDrawable(tournament.gameId) ?: com.example.R.drawable.oya_hero_arena_1797523140732),
                        contentDescription = tournament.gameName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.62f),
                                    0.5f to Color.Black.copy(alpha = 0.18f),
                                    1.0f to OyaBg
                                )
                            )
                    )

                    // Top Navigation Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .testTag("tournament_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = OyaWhite
                            )
                        }

                        Text(
                            text = tournament.name.ifBlank { tournament.gameName },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = OyaWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                            textAlign = TextAlign.Center
                        )

                        IconButton(
                            onClick = { showRulesDialog = true },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .testTag("tournament_rules_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HelpOutline,
                                contentDescription = "Tournament Rules",
                                tint = OyaWhite
                            )
                        }
                    }

                    // Bottom Header Row: Coins Balance Pill + Victory Pot Range
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 32.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        // Coin balance pill shortcut to Rewards/Paystack
                        Surface(
                            onClick = onOpenWallet,
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier.testTag("detail_coin_balance_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MonetizationOn,
                                    contentDescription = "Coins",
                                    tint = OyaGold,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = TournamentPotMath.formatCoinsCompact((account?.coins ?: 0L).toInt()),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                    color = Color(0xFF1E1B4B)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(OyaPurple),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Add Coins",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        // Victory Pot + info button
                        Column(horizontalAlignment = Alignment.End) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MonetizationOn,
                                    contentDescription = null,
                                    tint = OyaGold,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = potRange,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                    color = OyaWhite
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { showPotInfoDialog = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Victory Pot",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Prize Breakdown",
                                    tint = Color(0xFFA78BFA),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Floating Summary Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = OyaCard,
                    border = BorderStroke(1.dp, OyaBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .offset(y = (-18).dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Countdown header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.verticalGradient(listOf(Color(0xFF8A6BFF), Color(0xFF4C2CD1)))
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = OyaWhite,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                val label = when (effectiveStatus) {
                                    "upcoming" -> "Tournament starts in..."
                                    "completed" -> "Tournament ended"
                                    "cancelled" -> "Tournament cancelled"
                                    else -> "Tournament ends in..."
                                }
                                val timer = when (effectiveStatus) {
                                    "upcoming" -> TournamentPotMath.formatCountdown(tournament.startTimeMillis, nowMs)
                                    "completed", "cancelled" -> if (tournament.winnerOyaId.isNotBlank()) {
                                        "Winner: @${tournament.winnerOyaId}"
                                    } else {
                                        "Final standings locked"
                                    }
                                    else -> TournamentPotMath.formatCountdown(tournament.endTimeMillis, nowMs)
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OyaMuted
                                )
                                Text(
                                    text = timer,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                    color = OyaWhite
                                )
                            }
                        }

                        // Stacked Avatars + Progress Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StackedPlayerAvatars(entries = entries)
                            Text(
                                text = tournament.playerCount.toString(),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = OyaWhite
                            )
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = OyaPurple,
                                trackColor = OyaSurface,
                                strokeCap = StrokeCap.Round
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = OyaSurface,
                                border = BorderStroke(1.dp, OyaBorder)
                            ) {
                                Text(
                                    text = tournament.maxPlayers.toString(),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = OyaWhite,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Primary Glossy 3D CTA Button
                        when {
                            effectiveStatus == "completed" || effectiveStatus == "cancelled" -> {
                                Arcade3DButton(
                                    text = if (effectiveStatus == "cancelled") "Cancelled" else "Tournament Ended",
                                    faceTop = Color(0xFF475569),
                                    faceBottom = Color(0xFF334155),
                                    bezelColor = Color(0xFF1E293B),
                                    contentColor = OyaWhite,
                                    enabled = false,
                                    onClick = {}
                                )
                            }
                            isJoined && effectiveStatus == "active" -> {
                                Arcade3DButton(
                                    text = if (myEntry != null && myEntry.score > 0L) "Play Again (Best ${myEntry.score})" else "Play Tournament",
                                    faceTop = Color(0xFFD6FF3F),
                                    faceBottom = OyaLime,
                                    bezelColor = Color(0xFF7CA300),
                                    contentColor = Color(0xFF0A0F1D),
                                    onClick = { onPlayTournament(tournament) },
                                    modifier = Modifier.testTag("tournament_play_button"),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = Color(0xFF0A0F1D),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                )
                            }
                            isJoined && effectiveStatus == "upcoming" -> {
                                Arcade3DButton(
                                    text = "Registered! Waiting to Start",
                                    faceTop = Color(0xFF6D4AFF),
                                    faceBottom = Color(0xFF4C2CD1),
                                    bezelColor = Color(0xFF2D168C),
                                    contentColor = Color.White,
                                    enabled = false,
                                    onClick = {}
                                )
                                TextButton(
                                    onClick = { onLeave(tournament.id) },
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .testTag("tournament_leave_button")
                                ) {
                                    Text(
                                        text = if (isFree) "Leave tournament" else "Leave & refund ${tournament.entryFee} OYA",
                                        color = Color(0xFFFF8A8A),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            isFull -> {
                                Arcade3DButton(
                                    text = "Tournament Full",
                                    faceTop = Color(0xFF475569),
                                    faceBottom = Color(0xFF334155),
                                    bezelColor = Color(0xFF1E293B),
                                    contentColor = OyaWhite,
                                    enabled = false,
                                    onClick = {}
                                )
                            }
                            !isFree && !hasEnoughCoins -> {
                                Arcade3DButton(
                                    text = "Get ${tournament.entryFee} OYA to Join",
                                    faceTop = Color(0xFFFFCA4D),
                                    faceBottom = Color(0xFFE69A00),
                                    bezelColor = Color(0xFF9C6600),
                                    contentColor = Color(0xFF1E1400),
                                    onClick = onOpenWallet,
                                    modifier = Modifier.testTag("tournament_topup_button"),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.MonetizationOn,
                                            contentDescription = null,
                                            tint = Color(0xFF1E1400),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                )
                            }
                            else -> {
                                Arcade3DButton(
                                    text = if (isFree) "Join for Free" else "Join with ${tournament.entryFee}",
                                    faceTop = Color(0xFF8A6BFF),
                                    faceBottom = Color(0xFF5B3CE6),
                                    bezelColor = Color(0xFF39219D),
                                    contentColor = Color.White,
                                    enabled = !isSubmitting,
                                    onClick = { onJoin(tournament) },
                                    modifier = Modifier.testTag("tournament_join_button"),
                                    leadingIcon = if (!isFree) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.MonetizationOn,
                                                contentDescription = null,
                                                tint = OyaGold,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    } else null
                                )
                            }
                        }

                        if (tournament.practiceAllowed && effectiveStatus != "cancelled") {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onPracticeGame(tournament.gameId) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .testTag("tournament_practice_link")
                            ) {
                                Text(
                                    text = "Practice for Free",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color(0xFFA78BFA)
                                )
                            }
                        }
                    }
                }
            }

            // Invite Friends Banner
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF281B5A),
                    border = BorderStroke(1.dp, OyaPurple.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Invite friends to join tournament",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                color = OyaWhite
                            )
                            Text(
                                text = "Show your friend who's boss!",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = shareTournament,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF4C2CD1)
                                ),
                                modifier = Modifier.testTag("invite_friends_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Invite Friends",
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        // Clustered avatars cluster
                        Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                            AvatarBadge(
                                avatarId = OyaCatalog.avatars[1].id,
                                size = 40.dp,
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            AvatarBadge(
                                avatarId = OyaCatalog.avatars[2].id,
                                size = 40.dp,
                                modifier = Modifier.align(Alignment.BottomStart)
                            )
                            AvatarBadge(
                                avatarId = OyaCatalog.avatars[4].id,
                                size = 42.dp,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                            AvatarBadge(
                                avatarId = OyaCatalog.avatars[0].id,
                                size = 56.dp,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }

            // Leaderboard Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Leaderboard",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                        color = OyaWhite
                    )
                    Text(
                        text = "${entries.size} player${if (entries.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = OyaMuted
                    )
                }
            }

            // Purple Sunburst Podium Card + Ranks 4..10
            item {
                LeaderboardSunburstCard(
                    tournament = tournament,
                    entries = entries,
                    currentUserId = account?.userId,
                    onFullLeaderboard = { showFullLeaderboard = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }
        }
        }
    }

    if (showRulesDialog) {
        AlertDialog(
            onDismissRequest = { showRulesDialog = false },
            containerColor = OyaCard,
            title = {
                Text("Tournament Rules", color = OyaWhite, fontWeight = FontWeight.ExtraBold)
            },
            text = {
                val rulesText = tournament.rules.ifBlank {
                    "• Join before slots fill up.\n• Play ${tournament.gameName} while the tournament is live.\n• Your highest score counts on the leaderboard.\n• Prizes are paid out from the net victory pot when the clock ends."
                }
                Text(rulesText, color = OyaWhite.copy(alpha = 0.88f))
            },
            confirmButton = {
                TextButton(onClick = { showRulesDialog = false }) {
                    Text("Got it", color = OyaLime, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showPotInfoDialog) {
        TournamentPrizePoolDialog(
            tournament = tournament,
            onDismiss = { showPotInfoDialog = false }
        )
    }

    if (showFullLeaderboard) {
        FullLeaderboardDialog(
            tournament = tournament,
            entries = entries,
            currentUserId = account?.userId,
            onDismiss = { showFullLeaderboard = false }
        )
    }
}

@Composable
private fun StackedPlayerAvatars(entries: List<TournamentEntry>) {
    val avatars = if (entries.isNotEmpty()) {
        entries.take(3).map { it.avatarId }
    } else {
        OyaCatalog.avatars.take(3).map { it.id }
    }
    Box(modifier = Modifier.width((24 + (avatars.size - 1) * 16).dp).height(28.dp)) {
        avatars.forEachIndexed { index, avatarId ->
            AvatarBadge(
                avatarId = avatarId,
                size = 28.dp,
                modifier = Modifier
                    .offset(x = (index * 16).dp)
                    .border(1.5.dp, OyaCard, CircleShape)
            )
        }
    }
}

@Composable
private fun LeaderboardSunburstCard(
    tournament: Tournament,
    entries: List<TournamentEntry>,
    currentUserId: String?,
    onFullLeaderboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val top1 = entries.getOrNull(0)
    val top2 = entries.getOrNull(1)
    val top3 = entries.getOrNull(2)
    val rest = entries.drop(3).take(7)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF8364FF), Color(0xFF4F2EDB)))
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
    ) {
        PurpleSunburstRays(modifier = Modifier.matchParentSize())

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = OyaGold,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "No players on the podium yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = OyaWhite
                    )
                    Text(
                        text = "Be the first to join and set the score to beat!",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // Podium Row (2nd | 1st | 3rd)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PodiumColumn(
                        rank = 2,
                        entry = top2,
                        prizeCoins = TournamentPotMath.prizeForRank(2, tournament),
                        pedestalHeight = 126.dp,
                        pedestalTop = Color(0xFFDCE3EC),
                        pedestalBottom = Color(0xFFA2AEBD),
                        tiltDeg = -3f,
                        modifier = Modifier.weight(1f)
                    )
                    PodiumColumn(
                        rank = 1,
                        entry = top1,
                        prizeCoins = TournamentPotMath.prizeForRank(1, tournament),
                        pedestalHeight = 162.dp,
                        pedestalTop = Color(0xFFFFEA52),
                        pedestalBottom = Color(0xFFF5B800),
                        tiltDeg = 0f,
                        modifier = Modifier.weight(1.12f)
                    )
                    PodiumColumn(
                        rank = 3,
                        entry = top3,
                        prizeCoins = TournamentPotMath.prizeForRank(3, tournament),
                        pedestalHeight = 112.dp,
                        pedestalTop = Color(0xFFE5A467),
                        pedestalBottom = Color(0xFFB76E32),
                        tiltDeg = 3f,
                        modifier = Modifier.weight(1f)
                    )
                }

                // White / Frosted Rounded List for Ranks 4th–10th
                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = Color(0xFFF8F9FC),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (rest.isNotEmpty()) {
                            rest.forEachIndexed { idx, entry ->
                                val rank = idx + 4
                                val prize = TournamentPotMath.prizeForRank(rank, tournament)
                                LeaderboardRowItem(
                                    rank = rank,
                                    entry = entry,
                                    prizeCoins = prize,
                                    isMe = entry.userId == currentUserId
                                )
                                if (idx < rest.lastIndex) {
                                    HorizontalDivider(color = Color(0xFFE5E7EB))
                                }
                            }
                        } else {
                            Text(
                                text = "Top ${entries.size} players ranked so far.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF64748B),
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            )
                        }

                        // Footer Full Leaderboard Link
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onFullLeaderboard)
                                .padding(vertical = 12.dp)
                                .testTag("full_leaderboard_button"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Full Leaderboard",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = OyaPurple
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = OyaPurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodiumColumn(
    rank: Int,
    entry: TournamentEntry?,
    prizeCoins: Int,
    pedestalHeight: androidx.compose.ui.unit.Dp,
    pedestalTop: Color,
    pedestalBottom: Color,
    tiltDeg: Float,
    modifier: Modifier = Modifier
) {
    val badgeBg = when (rank) {
        1 -> Color(0xFFFFD54F)
        2 -> Color(0xFFE2E8F0)
        else -> Color(0xFFDD8A4B)
    }
    val textOnPedestal = if (rank == 1) Color(0xFF422006) else Color(0xFF1E293B)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        if (entry != null) {
            Box(contentAlignment = Alignment.TopCenter) {
                AvatarBadge(
                    avatarId = entry.avatarId,
                    size = if (rank == 1) 70.dp else 58.dp,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .border(2.5.dp, Color.White, CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$rank",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                        color = textOnPedestal
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = entry.oyaId,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = OyaWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
        } else {
            Spacer(modifier = Modifier.height(78.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(pedestalHeight)
                .rotate(tiltDeg)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(Brush.verticalGradient(listOf(pedestalTop, pedestalBottom)))
                .padding(horizontal = 6.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = when (rank) { 1 -> "1st"; 2 -> "2nd"; else -> "3rd" },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                        color = textOnPedestal
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.22f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = entry?.score?.toString() ?: "—",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
                if (prizeCoins > 0) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.9f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonetizationOn,
                            contentDescription = null,
                            tint = OyaGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = TournamentPotMath.formatCoinsCompact(prizeCoins),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                            color = Color(0xFF1E1B4B),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRowItem(
    rank: Int,
    entry: TournamentEntry,
    prizeCoins: Int,
    isMe: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isMe) OyaPurple.copy(alpha = 0.1f) else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            AvatarBadge(
                avatarId = entry.avatarId,
                size = 42.dp,
                modifier = Modifier.padding(top = 6.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF334155))
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "${rank}th",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isMe) "@${entry.oyaId} (You)" else "@${entry.oyaId}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = Color(0xFF0F172A),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFE2E8F0))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = entry.score.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF334155)
                )
            }
        }

        if (prizeCoins > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MonetizationOn,
                    contentDescription = null,
                    tint = OyaGold,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = TournamentPotMath.formatCoinsCompact(prizeCoins),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                    color = Color(0xFF0F172A)
                )
            }
        }
    }
}

@Composable
private fun FullLeaderboardDialog(
    tournament: Tournament,
    entries: List<TournamentEntry>,
    currentUserId: String?,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFFF8F9FC),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Full Leaderboard",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "${tournament.name} • ${entries.size} players",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF64748B)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color(0xFF334155)
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(entries, key = { _, e -> e.userId }) { index, entry ->
                        LeaderboardRowItem(
                            rank = index + 1,
                            entry = entry,
                            prizeCoins = TournamentPotMath.prizeForRank(index + 1, tournament),
                            isMe = entry.userId == currentUserId
                        )
                    }
                }
            }
        }
    }
}
