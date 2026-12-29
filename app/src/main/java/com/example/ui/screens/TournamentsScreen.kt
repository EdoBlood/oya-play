package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.model.TournamentTab
import com.example.model.UiState
import com.example.model.UserAccount
import com.example.ui.components.Arcade3DButton
import com.example.ui.components.AvatarBadge
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.components.OyaVictoryCardData
import com.example.ui.components.OyaVictoryCardSharer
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
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TournamentsScreen(
    tournamentsState: UiState<List<Tournament>>,
    account: UserAccount?,
    isSubmitting: Boolean = false,
    initialTab: TournamentTab = TournamentTab.LIVE,
    observeEntries: (String) -> Flow<List<TournamentEntry>>,
    onOpenTournament: (Tournament) -> Unit,
    onJoinTournament: ((Tournament) -> Unit)? = null,
    onPlayTournament: ((Tournament) -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onOpenWallet: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableStateOf(initialTab) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var revealTournament by remember { mutableStateOf<Tournament?>(null) }
    var prizePoolTournament by remember { mutableStateOf<Tournament?>(null) }
    var confirmJoinTournament by remember { mutableStateOf<Tournament?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val tournaments = (tournamentsState as? UiState.Success)?.data.orEmpty()

    val grouped = remember(tournaments, nowMs) {
        val visible = tournaments.filter { it.status.lowercase() != "cancelled" }
        mapOf(
            TournamentTab.LIVE to visible
                .filter { TournamentPotMath.tabForTournament(it, nowMs) == TournamentTab.LIVE }
                .sortedWith(compareByDescending<Tournament> { it.featured }.thenBy { it.endTimeMillis }),
            TournamentTab.UPCOMING to visible
                .filter { TournamentPotMath.tabForTournament(it, nowMs) == TournamentTab.UPCOMING }
                .sortedWith(compareByDescending<Tournament> { it.featured }.thenBy { it.startTimeMillis }),
            TournamentTab.ENDED to visible
                .filter { TournamentPotMath.tabForTournament(it, nowMs) == TournamentTab.ENDED }
                .sortedByDescending { it.endTimeMillis }
        )
    }

    val currentList = grouped[selectedTab].orEmpty()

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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
            ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("tournaments_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = OyaWhite
                    )
                }
                Text(
                    text = "Tournaments",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = OyaWhite,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (account != null) {
                    Surface(
                        onClick = onOpenWallet,
                        shape = RoundedCornerShape(999.dp),
                        color = OyaCard,
                        border = BorderStroke(1.dp, OyaGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("tournaments_wallet_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MonetizationOn,
                                contentDescription = "OYA Coins",
                                tint = OyaGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = TournamentPotMath.formatCoinsCompact(account.coins.toInt()),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = OyaWhite
                            )
                        }
                    }
                }
            }

            // Segmented Pill Switcher (Live / Upcoming / Ended)
            TournamentSegmentedTabs(
                selected = selectedTab,
                counts = mapOf(
                    TournamentTab.LIVE to (grouped[TournamentTab.LIVE]?.size ?: 0),
                    TournamentTab.UPCOMING to (grouped[TournamentTab.UPCOMING]?.size ?: 0),
                    TournamentTab.ENDED to (grouped[TournamentTab.ENDED]?.size ?: 0)
                ),
                onSelect = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            when (tournamentsState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        OyaLoadingCard("Loading tournaments...")
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        OyaErrorCard(
                            message = tournamentsState.message,
                            onRetry = onRetry
                        )
                    }
                }
                is UiState.Success -> {
                    if (currentList.isEmpty()) {
                        EmptyTournamentTabState(
                            tab = selectedTab,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(32.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(currentList, key = { it.id }) { tournament ->
                                if (selectedTab == TournamentTab.ENDED) {
                                    EndedTournamentHeroCard(
                                        tournament = tournament,
                                        onRevealWinners = { revealTournament = tournament },
                                        onPrizePoolClick = { prizePoolTournament = tournament },
                                        onOpenDetail = { onOpenTournament(tournament) }
                                    )
                                } else {
                                    val entriesFlow = remember(tournament.id) { observeEntries(tournament.id) }
                                    val entries by entriesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                                    val isJoined = account != null && entries.any { it.userId == account.userId }
                                    val isUpcoming = selectedTab == TournamentTab.UPCOMING
                                    val isFull = TournamentPotMath.isFull(tournament)

                                    ActiveTournamentHeroCard(
                                        tournament = tournament,
                                        isUpcoming = isUpcoming,
                                        nowMs = nowMs,
                                        isJoined = isJoined,
                                        actionBusy = isSubmitting,
                                        onPrizePoolClick = { prizePoolTournament = tournament },
                                        onActionClick = {
                                            when {
                                                isJoined && !isUpcoming && onPlayTournament != null -> {
                                                    onPlayTournament(tournament)
                                                }
                                                isJoined -> {
                                                    onOpenTournament(tournament)
                                                }
                                                isFull || onJoinTournament == null || account == null -> {
                                                    onOpenTournament(tournament)
                                                }
                                                TournamentPotMath.isFree(tournament) -> {
                                                    onJoinTournament(tournament)
                                                }
                                                else -> {
                                                    confirmJoinTournament = tournament
                                                }
                                            }
                                        },
                                        onClick = { onOpenTournament(tournament) }
                                    )
                                }
                            }
                            item { Spacer(modifier = Modifier.height(24.dp)) }
                        }
                    }
                }
            }
        }
        }
    }

    // Prize Pool Breakdown Dialog
    prizePoolTournament?.let { tourney ->
        val tab = TournamentPotMath.tabForTournament(tourney, nowMs)
        val canSignUp = tab != TournamentTab.ENDED && !TournamentPotMath.isFull(tourney) && account != null
        TournamentPrizePoolDialog(
            tournament = tourney,
            onDismiss = { prizePoolTournament = null },
            primaryActionLabel = if (canSignUp && onJoinTournament != null) "View & Join" else null,
            onPrimaryAction = if (canSignUp && onJoinTournament != null) {
                {
                    prizePoolTournament = null
                    onOpenTournament(tourney)
                }
            } else null
        )
    }

    // Confirmation Dialog for Paid Quick Sign-Up
    confirmJoinTournament?.let { tourney ->
        val balance = account?.coins ?: 0L
        val fee = tourney.entryFee
        val canAfford = balance >= fee
        AlertDialog(
            onDismissRequest = { confirmJoinTournament = null },
            containerColor = OyaCard,
            title = {
                Text(
                    text = if (canAfford) "Confirm Tournament Sign-Up" else "Not Enough OYA Coins",
                    color = OyaWhite,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tourney.name.ifBlank { tourney.gameName },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = OyaWhite
                    )
                    Text(
                        text = if (canAfford) {
                            "Entry fee: $fee OYA\nYour balance: $balance OYA\nRemaining after sign-up: ${balance - fee} OYA"
                        } else {
                            "Entry fee is $fee OYA, and your current balance is $balance OYA. Open Rewards to earn or top up ${fee - balance} more OYA Coins."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = OyaMuted
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmJoinTournament = null
                        if (canAfford) {
                            onJoinTournament?.invoke(tourney)
                        } else {
                            onOpenWallet()
                        }
                    },
                    modifier = Modifier.testTag("tournament_confirm_join_button")
                ) {
                    Text(
                        text = if (canAfford) "Join (-$fee OYA)" else "Open Rewards",
                        color = OyaLime,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmJoinTournament = null }) {
                    Text("Cancel", color = OyaMuted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Winners Reveal Overlay for Ended Tournaments
    revealTournament?.let { endedTour ->
        val entriesFlow = remember(endedTour.id) { observeEntries(endedTour.id) }
        val entries by entriesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        TournamentWinnersRevealDialog(
            tournament = endedTour,
            entries = entries,
            onViewLeaderboard = {
                revealTournament = null
                onOpenTournament(endedTour)
            },
            onDismiss = { revealTournament = null }
        )
    }
}

@Composable
private fun TournamentSegmentedTabs(
    selected: TournamentTab,
    counts: Map<TournamentTab, Int>,
    onSelect: (TournamentTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = OyaCard,
        border = BorderStroke(1.dp, OyaBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TournamentTab.entries.forEach { tab ->
                val isSelected = tab == selected
                val bgBrush = if (isSelected) {
                    Brush.verticalGradient(listOf(Color(0xFF7B5CFF), OyaPurple))
                } else {
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                }
                val count = counts[tab] ?: 0
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bgBrush)
                        .clickable { onSelect(tab) }
                        .testTag("tournament_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                            ),
                            color = if (isSelected) OyaWhite else OyaMuted,
                            maxLines = 1
                        )
                        if (count > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isSelected) Color.White.copy(alpha = 0.22f)
                                        else OyaSurface
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isSelected) OyaWhite else OyaMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActiveTournamentHeroCard(
    tournament: Tournament,
    isUpcoming: Boolean,
    nowMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isJoined: Boolean = false,
    actionBusy: Boolean = false,
    onPrizePoolClick: (() -> Unit)? = null,
    onActionClick: (() -> Unit)? = null
) {
    val artRes = oyaGameArtDrawable(tournament.gameId) ?: com.example.R.drawable.oya_hero_arena_1797523140732
    val potRange = TournamentPotMath.formatPotRangeCompact(tournament)
    val countdownTarget = if (isUpcoming) tournament.startTimeMillis else tournament.endTimeMillis
    val countdownPrefix = if (isUpcoming) "Starts in " else "Ends in "
    val countdownText = TournamentPotMath.formatCountdown(countdownTarget, nowMs)
    val slotsLeft = TournamentPotMath.slotsRemaining(tournament)
    val isFull = TournamentPotMath.isFull(tournament)
    val isFree = TournamentPotMath.isFree(tournament)
    val ctaLabel = when {
        isJoined && !isUpcoming -> "Play now"
        isJoined -> "Joined"
        isFull -> "Full"
        isUpcoming -> "Sign Up"
        else -> "Join"
    }
    val ctaIsLime = isJoined && !isUpcoming
    val showGameSubtitle = tournament.name.isNotBlank() &&
        tournament.gameName.isNotBlank() &&
        !tournament.name.equals(tournament.gameName, ignoreCase = true)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(228.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(
                width = if (tournament.featured || isJoined) 1.5.dp else 1.dp,
                color = when {
                    isJoined -> OyaLime.copy(alpha = 0.8f)
                    tournament.featured -> OyaLime.copy(alpha = 0.65f)
                    else -> OyaBorder
                },
                shape = RoundedCornerShape(24.dp)
            )
            .clickable(onClick = onClick)
            .testTag("tournament_card_${tournament.id}")
    ) {
        Image(
            painter = painterResource(id = artRes),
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
                        0.45f to Color.Black.copy(alpha = 0.22f),
                        1.0f to Color(0xEE0A0F1D)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Tappable Victory pot + CTA button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (onPrizePoolClick != null) {
                                Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable(onClick = onPrizePoolClick)
                                    .testTag("tournament_prize_info_${tournament.id}")
                            } else Modifier
                        )
                        .padding(end = 8.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Victory pot",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        if (onPrizePoolClick != null) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "View prize pool breakdown",
                                tint = OyaLime,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (tournament.featured) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Featured",
                                tint = OyaGold,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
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
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = OyaWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            when {
                                ctaIsLime -> Brush.horizontalGradient(listOf(OyaLime, Color(0xFF96CC00)))
                                isJoined -> Brush.horizontalGradient(listOf(Color(0xCC132613), Color(0xCC132613)))
                                isFull -> Brush.horizontalGradient(listOf(Color(0xFF475569), Color(0xFF334155)))
                                else -> Brush.horizontalGradient(listOf(Color(0xFF7B5CFF), OyaPurple))
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (isJoined) OyaLime.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(999.dp)
                        )
                        .clickable(
                            enabled = !actionBusy,
                            onClick = { (onActionClick ?: onClick).invoke() }
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("tournament_cta_${tournament.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (actionBusy && !isJoined && !isFull) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = OyaWhite
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isJoined && isUpcoming) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Signed up",
                                    tint = OyaLime,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = ctaLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = when {
                                    ctaIsLime -> Color(0xFF0A0E17)
                                    isJoined -> OyaLime
                                    else -> OyaWhite
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Row: Title + Game Name + Frosted Pills
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = tournament.name.ifBlank { tournament.gameName },
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 21.sp
                    ),
                    color = OyaWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showGameSubtitle) {
                    Text(
                        text = tournament.gameName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrostedPill(
                        icon = Icons.Rounded.Schedule,
                        text = "$countdownPrefix$countdownText",
                        iconTint = OyaLime
                    )
                    FrostedPill(
                        icon = Icons.Rounded.Groups,
                        text = if (slotsLeft in 1..5) "$slotsLeft left" else "${tournament.playerCount}/${tournament.maxPlayers}",
                        iconTint = if (slotsLeft in 1..5) Color(0xFFFFB830) else OyaWhite
                    )
                    FrostedPill(
                        icon = Icons.Rounded.MonetizationOn,
                        text = if (isFree) "Free" else "${tournament.entryFee} OYA",
                        iconTint = if (isFree) OyaLime else OyaGold
                    )
                }
            }
        }
    }
}

@Composable
private fun EndedTournamentHeroCard(
    tournament: Tournament,
    onRevealWinners: () -> Unit,
    onPrizePoolClick: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val artRes = oyaGameArtDrawable(tournament.gameId) ?: com.example.R.drawable.oya_hero_arena_1797523140732
    val potRange = TournamentPotMath.formatPotRangeCompact(tournament)
    val topWon = if (tournament.winnerPrizeCoins > 0L) {
        TournamentPotMath.formatCoinsCompact(tournament.winnerPrizeCoins.toInt())
    } else {
        TournamentPotMath.formatCoinsCompact(TournamentPotMath.prizeForRank(1, tournament))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, OyaBorder, RoundedCornerShape(24.dp))
            .clickable(onClick = onRevealWinners)
            .testTag("ended_tournament_card_${tournament.id}")
    ) {
        Image(
            painter = painterResource(id = artRes),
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
                        0.5f to Color.Black.copy(alpha = 0.35f),
                        1.0f to Color(0xF00A0F1D)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onPrizePoolClick)
                        .padding(end = 8.dp, bottom = 4.dp)
                        .testTag("ended_tournament_prize_info_${tournament.id}"),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Victory pot",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "View prize pool breakdown",
                            tint = OyaLime,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonetizationOn,
                            contentDescription = null,
                            tint = OyaGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = potRange,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = OyaWhite
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenDetail)
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = "Standings",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = OyaWhite
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tournament.name.ifBlank { tournament.gameName },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                    color = OyaWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Bottom frosted 2-column summary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.48f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Total Players",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = tournament.playerCount.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = OyaWhite
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp)
                    ) {
                        Text(
                            text = "1st place won",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MonetizationOn,
                                contentDescription = null,
                                tint = OyaGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = topWon,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = OyaGold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrostedPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    iconTint: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.Black.copy(alpha = 0.52f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = OyaWhite,
            maxLines = 1
        )
    }
}

@Composable
private fun EmptyTournamentTabState(
    tab: TournamentTab,
    modifier: Modifier = Modifier
) {
    val (title, subtitle) = when (tab) {
        TournamentTab.LIVE -> "No live tournaments" to "Check Upcoming to reserve your spot or practice in the arcade."
        TournamentTab.UPCOMING -> "No upcoming tournaments" to "New scheduled cups will appear here as soon as they open."
        TournamentTab.ENDED -> "No ended tournaments yet" to "Completed tournaments and their winners will show up here."
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = OyaPurple.copy(alpha = 0.16f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = OyaPurple,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = OyaWhite
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = OyaMuted
        )
    }
}

@Composable
private fun TournamentWinnersRevealDialog(
    tournament: Tournament,
    entries: List<TournamentEntry>,
    onViewLeaderboard: () -> Unit,
    onDismiss: () -> Unit
) {
    val topWinners = remember(entries, tournament) {
        if (entries.isNotEmpty()) {
            entries.take(3)
        } else if (tournament.winnerOyaId.isNotBlank()) {
            listOf(
                TournamentEntry(
                    userId = "winner",
                    oyaId = tournament.winnerOyaId,
                    avatarId = tournament.winnerAvatarId.ifBlank { OyaCatalog.avatars.first().id },
                    score = 0L
                )
            )
        } else {
            emptyList()
        }
    }

    val shareContext = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { topWinners.size.coerceAtLeast(1) })
    val topWinnersNotEmpty = topWinners.isNotEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(horizontal = 20.dp)
                    .clickable(enabled = false) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Compact Ended Game Badge
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = OyaCard,
                    border = BorderStroke(1.dp, OyaBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = oyaGameArtDrawable(tournament.gameId) ?: com.example.R.drawable.oya_hero_arena_1797523140732),
                            contentDescription = tournament.gameName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = tournament.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = OyaWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Final Results • ${tournament.playerCount} players",
                                style = MaterialTheme.typography.labelSmall,
                                color = OyaMuted
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = OyaMuted
                            )
                        }
                    }
                }

                if (topWinners.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = OyaCard,
                        border = BorderStroke(1.dp, OyaBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = OyaGold,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "No winners recorded",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = OyaWhite
                            )
                            Text(
                                text = "This tournament ended with no scored entries.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OyaMuted
                            )
                        }
                    }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val winner = topWinners[page]
                        val rank = page + 1
                        val prize = if (rank == 1 && tournament.winnerPrizeCoins > 0L) {
                            tournament.winnerPrizeCoins.toInt()
                        } else {
                            TournamentPotMath.prizeForRank(rank, tournament)
                        }
                        WinnerSunburstCard(
                            rank = rank,
                            entry = winner,
                            prizeCoins = prize
                        )
                    }

                    if (topWinners.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(topWinners.size) { index ->
                                Box(
                                    modifier = Modifier
                                        .size(if (pagerState.currentPage == index) 20.dp else 7.dp, 7.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (pagerState.currentPage == index) OyaLime else Color.White.copy(alpha = 0.3f)
                                        )
                                )
                            }
                        }
                    }
                }

                // Glossy 3D Close Button + Share Cup & Leaderboard shortcuts
                Arcade3DButton(
                    text = "Close",
                    faceTop = Color(0xFF8A6BFF),
                    faceBottom = Color(0xFF5B3CE6),
                    bezelColor = Color(0xFF39219D),
                    contentColor = Color.White,
                    onClick = onDismiss,
                    modifier = Modifier.testTag("winners_reveal_close_button")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (topWinnersNotEmpty) {
                        TextButton(
                            onClick = {
                                val currentIdx = pagerState.currentPage.coerceIn(0, topWinners.lastIndex)
                                val winner = topWinners[currentIdx]
                                val rank = currentIdx + 1
                                val rankLabel = when (rank) {
                                    1 -> "1ST PLACE"
                                    2 -> "2ND PLACE"
                                    else -> "3RD PLACE"
                                }
                                val prize = if (rank == 1 && tournament.winnerPrizeCoins > 0L) {
                                    tournament.winnerPrizeCoins
                                } else {
                                    TournamentPotMath.prizeForRank(rank, tournament).toLong()
                                }
                                OyaVictoryCardSharer.shareVictoryCard(
                                    context = shareContext,
                                    data = OyaVictoryCardData(
                                        headline = rankLabel,
                                        gameName = tournament.name,
                                        scoreText = if (winner.score > 0L) {
                                            String.format(Locale.US, "%,d", winner.score)
                                        } else {
                                            "CHAMPION"
                                        },
                                        scoreLabel = if (winner.score > 0L) "FINAL SCORE" else "TITLE",
                                        subtitle = tournament.gameName,
                                        badgeLabel = "TOURNAMENT CUP",
                                        prizeCoins = prize,
                                        playerOyaId = winner.oyaId,
                                        isTournamentCup = true
                                    )
                                )
                            },
                            modifier = Modifier.testTag("winners_reveal_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share cup card",
                                tint = OyaGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Share Cup",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = OyaGold
                            )
                        }
                    }

                    Text(
                        text = "View full leaderboard",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = OyaLime,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onViewLeaderboard)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WinnerSunburstCard(
    rank: Int,
    entry: TournamentEntry,
    prizeCoins: Int
) {
    val badgeColor = when (rank) {
        1 -> Color(0xFFFFD54F)
        2 -> Color(0xFFD6DCE5)
        else -> Color(0xFFDA8A4E)
    }
    val rankText = when (rank) {
        1 -> "1st Place"
        2 -> "2nd Place"
        else -> "3rd Place"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF7D5CFF), Color(0xFF4C2CD1)))
            )
            .border(1.5.dp, badgeColor.copy(alpha = 0.7f), RoundedCornerShape(28.dp))
    ) {
        PurpleSunburstRays(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeColor
            ) {
                Text(
                    text = rankText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                    color = Color(0xFF1A1405),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }

            Box(contentAlignment = Alignment.TopCenter) {
                AvatarBadge(
                    avatarId = entry.avatarId,
                    size = 96.dp
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                        .border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$rank",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                        color = Color(0xFF1A1405)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "@${entry.oyaId}",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                    color = OyaWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.score > 0L) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "${entry.score} pts",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = OyaWhite
                        )
                    }
                }
                if (prizeCoins > 0) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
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
                            text = TournamentPotMath.formatCoinsCompact(prizeCoins),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = Color(0xFF1E1B4B)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PurpleSunburstRays(
    modifier: Modifier = Modifier,
    rayColor: Color = Color.White.copy(alpha = 0.08f),
    rayCount: Int = 16
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height * 0.42f
        val radius = maxOf(size.width, size.height) * 1.15f
        val step = (2.0 * PI) / rayCount
        for (i in 0 until rayCount step 2) {
            val a1 = i * step
            val a2 = a1 + step * 0.58
            val path = Path().apply {
                moveTo(cx, cy)
                lineTo(cx + (cos(a1) * radius).toFloat(), cy + (sin(a1) * radius).toFloat())
                lineTo(cx + (cos(a2) * radius).toFloat(), cy + (sin(a2) * radius).toFloat())
                close()
            }
            drawPath(path = path, color = rayColor)
        }
        drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = minOf(size.width, size.height) * 0.28f,
            center = Offset(cx, cy)
        )
    }
}
