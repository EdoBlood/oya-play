package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.SportsKabaddi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppConfig
import com.example.model.ArenaStakeTier
import com.example.model.ArenaStakeTiers
import com.example.model.GameMatch
import com.example.model.OyaCatalog
import com.example.model.PlayerProfile
import com.example.model.ScoreboardEntry
import com.example.model.Tournament
import com.example.model.UiState
import com.example.model.UserAccount
import com.example.ui.components.AvatarBadge
import com.example.ui.components.ChallengeStakeSelectorCard
import com.example.ui.components.MatchStakePill
import com.example.ui.components.OyaEmptyStateCard
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.components.OyaSectionHeader
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated

@Composable
fun CompeteScreen(
    account: UserAccount,
    appConfig: AppConfig,
    waitingMatchesState: UiState<List<GameMatch>>,
    tournamentsState: UiState<List<Tournament>>,
    isSubmitting: Boolean,
    onChallengeFriend: (friendOyaId: String, gameId: String, gameName: String, stakeTier: ArenaStakeTier) -> Unit,
    onCreateQuickMatch: (gameId: String, gameName: String, stakeTier: ArenaStakeTier) -> Unit,
    onJoinWaitingMatch: (GameMatch) -> Unit,
    onJoinTournament: (Tournament) -> Unit,
    onLeaveTournament: (String) -> Unit,
    onOpenScoreboard: () -> Unit,
    onPracticeGame: (String) -> Unit = {},
    onOpenTournament: (Tournament) -> Unit = onJoinTournament,
    onSeeAllTournaments: () -> Unit = {},
    publicPlayersState: UiState<List<PlayerProfile>> = UiState.Loading
) {
    val accents = LocalOyaColors.current
    var friendOyaId by remember { mutableStateOf("") }
    var selectedStakeTier by remember {
        mutableStateOf(
            if (account.coins >= ArenaStakeTiers.QUICK.entryFee) ArenaStakeTiers.QUICK
            else ArenaStakeTiers.FREE
        )
    }
    val canAffordStake = selectedStakeTier.isFree || account.coins >= selectedStakeTier.entryFee
    val live1v1Games = remember(appConfig.enabledGameIds) {
        OyaCatalog.games.filter { !it.comingSoon || appConfig.enabledGameIds.contains(it.id) }
            .ifEmpty { OyaCatalog.games.filter { !it.comingSoon } }
    }
    var selectedGameId by remember(live1v1Games) {
        mutableStateOf(
            if (live1v1Games.any { it.id == appConfig.featuredGameId }) appConfig.featuredGameId
            else live1v1Games.first().id
        )
    }
    val selectedGame = live1v1Games.firstOrNull { it.id == selectedGameId } ?: live1v1Games.first()

    val openByGame = remember(waitingMatchesState) {
        (waitingMatchesState as? UiState.Success)?.data
            ?.groupingBy { it.gameId }
            ?.eachCount()
            .orEmpty()
    }
    val openDuelsTotal = remember(openByGame) { openByGame.values.sum() }
    val liveTournamentsTotal = remember(tournamentsState) {
        (tournamentsState as? UiState.Success)?.data
            ?.count { it.status.equals("active", ignoreCase = true) }
            ?: 0
    }
    val activePlayersTotal = remember(publicPlayersState, waitingMatchesState) {
        val recentCutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        val recent = (publicPlayersState as? UiState.Success)?.data
            ?.count { (it.updatedAt?.toDate()?.time ?: 0L) >= recentCutoff }
            ?: 0
        maxOf(recent, openDuelsTotal)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Real-time Arena Presence & Status Strip
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(16.dp))
                    .testTag("compete_live_status_strip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Live status",
                            tint = accents.lime,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (activePlayersTotal > 0) "$activePlayersTotal active today" else "Live Arena",
                            style = MaterialTheme.typography.labelMedium,
                            color = accents.lime
                        )
                    }
                    Text(
                        text = "$openDuelsTotal open • $liveTournamentsTotal live cups",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        // 1v1 Game Selector (Pop the Balloon, Block Puzzle, Climber & Type Rush)
        item {
            OyaSectionHeader(title = "Choose 1v1 Game", accent = accents.lime)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(live1v1Games, key = { it.id }) { game ->
                    val active = game.id == selectedGame.id
                    val gAccent = Color(game.accentHex)
                    val openCount = openByGame[game.id] ?: 0
                    val chipText = if (openCount > 0) "${game.title} ($openCount)" else game.title
                    FilterChip(
                        selected = active,
                        onClick = { selectedGameId = game.id },
                        label = { Text(chipText, style = MaterialTheme.typography.labelLarge) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = gAccent,
                            selectedLabelColor = OyaBackground,
                            containerColor = OyaCard,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.testTag("compete_select_game_${game.id}")
                    )
                }
            }
        }
        // 4-Tier Virtual OYA Coin Challenge Stake Selector
        item {
            ChallengeStakeSelectorCard(
                selectedTier = selectedStakeTier,
                currentCoins = account.coins,
                onSelectTier = { selectedStakeTier = it }
            )
        }
        // Challenge a Friend
        item {
            OyaSectionHeader(title = "Challenge a Friend", accent = accents.coral)
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.coral.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter a friend's OYA ID to launch a head-to-head ${selectedGame.title} match (${appConfig.matchDurationSec}s limit).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = friendOyaId,
                        onValueChange = { friendOyaId = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(20) },
                        label = { Text("Friend OYA ID") },
                        prefix = { Text("@", color = accents.coral) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accents.coral,
                            unfocusedBorderColor = accents.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("challenge_friend_input")
                    )
                    Button(
                        onClick = { onChallengeFriend(friendOyaId.trim(), selectedGame.id, selectedGame.title, selectedStakeTier) },
                        enabled = friendOyaId.trim().length >= 3 && !isSubmitting && canAffordStake,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.coral,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("challenge_friend_button")
                    ) {
                        Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedStakeTier.isFree) "SEND FREE DUEL CHALLENGE"
                            else "CHALLENGE (${selectedStakeTier.entryFee} → WIN ${selectedStakeTier.prizePool})",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Quick Match
        item {
            OyaSectionHeader(title = "Quick Match", accent = accents.orange)
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.orange.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SportsKabaddi, contentDescription = null, tint = accents.orange, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("${selectedGame.title} • Quick Match", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "1v1 seeded match • ${appConfig.matchDurationSec}s limit",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = { onCreateQuickMatch(selectedGame.id, selectedGame.title, selectedStakeTier) },
                        enabled = !isSubmitting && canAffordStake,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.orange,
                            contentColor = OyaBackground
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("create_quick_match_button")
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedStakeTier.isFree) "CREATE FREE QUICK MATCH"
                            else "QUICK MATCH (${selectedStakeTier.entryFee} → WIN ${selectedStakeTier.prizePool})",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Solo Practice Warm-Up for All 10 Games
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.lime.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SOLO PRACTICE WARM-UP", style = MaterialTheme.typography.labelLarge, color = accents.lime)
                    Text(
                        text = "Sharpen your skills solo on any of the 10 arcade games before entering 1v1.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(OyaCatalog.games, key = { it.id }) { game ->
                            val chipAccent = Color(game.accentHex)
                            FilterChip(
                                selected = false,
                                onClick = { onPracticeGame(game.id) },
                                label = { Text(game.title, style = MaterialTheme.typography.labelMedium, color = chipAccent) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = OyaCardElevated
                                ),
                                modifier = Modifier.testTag("compete_practice_${game.id}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (waitingMatchesState) {
                is UiState.Loading -> OyaLoadingCard("Checking open lobbies...")
                is UiState.Error -> OyaErrorCard(waitingMatchesState.message)
                is UiState.Success -> {
                    val openMatches = waitingMatchesState.data.filter { it.player1Uid != account.userId }
                    if (openMatches.isEmpty()) {
                        OyaEmptyStateCard(
                            title = "No open lobbies right now",
                            subtitle = "Create a Quick Match above and share your match room, or challenge a friend directly.",
                            accent = accents.orange
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            openMatches.forEach { match ->
                                Surface(
                                    color = OyaCard,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, accents.border, RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            AvatarBadge(avatarId = match.player1AvatarId, size = 40.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text("@${match.player1OyaId}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                                Text("${match.gameName} • 3:00", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                MatchStakePill(entryFee = match.entryFee, prizePool = match.prizePool)
                                            }
                                        }
                                        val canJoinMatch = match.entryFee <= 0L || account.coins >= match.entryFee
                                        Button(
                                            onClick = { onJoinWaitingMatch(match) },
                                            enabled = !isSubmitting && canJoinMatch,
                                            colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(
                                                text = when {
                                                    !canJoinMatch -> "NEED ${match.entryFee}"
                                                    match.entryFee > 0L -> "JOIN ${match.entryFee}"
                                                    else -> "JOIN"
                                                },
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scoreboard Entry Card
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.lime.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Leaderboard, contentDescription = null, tint = accents.lime, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Community Scoreboard", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Global, Weekly, Per-Game & Tournament rankings", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Button(
                        onClick = onOpenScoreboard,
                        colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("open_scoreboard_button")
                    ) {
                        Text("RANKINGS", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Tournaments
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OyaSectionHeader(title = "Tournaments", accent = accents.purple)
                TextButton(
                    onClick = onSeeAllTournaments,
                    modifier = Modifier.testTag("compete_see_all_tournaments")
                ) {
                    Text("See All", color = accents.lime, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            when (tournamentsState) {
                is UiState.Loading -> OyaLoadingCard("Loading tournaments...")
                is UiState.Error -> OyaErrorCard(tournamentsState.message)
                is UiState.Success -> {
                    val nowMs = System.currentTimeMillis()
                    val list = tournamentsState.data
                        .filter { it.status.lowercase() != "cancelled" }
                        .filter {
                            com.example.model.TournamentPotMath.tabForTournament(it, nowMs) !=
                                com.example.model.TournamentTab.ENDED
                        }
                        .sortedWith(
                            compareByDescending<Tournament> { it.featured }
                                .thenBy { com.example.model.TournamentPotMath.effectiveStatus(it, nowMs) != "active" }
                                .thenBy { it.endTimeMillis }
                        )
                    if (list.isEmpty()) {
                        OyaEmptyStateCard(
                            title = "No live tournaments right now",
                            subtitle = "Tap See All to browse upcoming cups and past winners.",
                            accent = accents.purple
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            list.take(3).forEach { tourney ->
                                val isUpcoming = com.example.model.TournamentPotMath.effectiveStatus(tourney, nowMs) == "upcoming"
                                ActiveTournamentHeroCard(
                                    tournament = tourney,
                                    isUpcoming = isUpcoming,
                                    nowMs = nowMs,
                                    onClick = { onOpenTournament(tourney) }
                                )
                            }
                            if (list.size > 3) {
                                OutlinedButton(
                                    onClick = onSeeAllTournaments,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("View All ${list.size} Tournaments", color = accents.lime)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private enum class ScoreboardFilter(val label: String, val scopeKey: String) {
    GLOBAL("Global", "global"),
    WEEKLY("Weekly", "weekly"),
    PER_GAME("Per-Game", "game"),
    PER_TOURNAMENT("Per-Tournament", "tournament")
}

@Composable
fun ScoreboardScreen(
    playersState: UiState<List<PlayerProfile>>,
    scoreboardState: UiState<List<ScoreboardEntry>>,
    tournamentsState: UiState<List<Tournament>>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val accents = LocalOyaColors.current
    var selectedFilter by remember { mutableStateOf(ScoreboardFilter.GLOBAL) }
    var selectedGameId by remember { mutableStateOf(OyaCatalog.games.first().id) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("scoreboard_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = accents.gold, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("SCOREBOARD", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ScoreboardFilter.entries) { filter ->
                val active = filter == selectedFilter
                FilterChip(
                    selected = active,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accents.lime,
                        selectedLabelColor = OyaBackground,
                        containerColor = OyaCard,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("scoreboard_filter_${filter.scopeKey}")
                )
            }
        }

        if (selectedFilter == ScoreboardFilter.PER_GAME) {
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(OyaCatalog.games) { game ->
                    FilterChip(
                        selected = game.id == selectedGameId,
                        onClick = { selectedGameId = game.id },
                        label = { Text(game.title, style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.orange,
                            selectedLabelColor = OyaBackground
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (selectedFilter) {
                ScoreboardFilter.GLOBAL -> {
                    when (playersState) {
                        is UiState.Loading -> item { OyaLoadingCard("Loading global rankings...") }
                        is UiState.Error -> item { OyaErrorCard(playersState.message) }
                        is UiState.Success -> {
                            val ranked = playersState.data.filter { !it.suspended }.sortedByDescending { it.xp }
                            if (ranked.isEmpty()) {
                                item {
                                    OyaEmptyStateCard(
                                        title = "No ranked players yet",
                                        subtitle = "Real players appear here as accounts join Oya Play.",
                                        accent = accents.lime
                                    )
                                }
                            } else {
                                itemsIndexed(ranked, key = { _, p -> p.userId }) { idx, player ->
                                    ScoreboardRowCard(
                                        rank = idx + 1,
                                        name = "@${player.oyaId}",
                                        level = player.level,
                                        score = player.xp,
                                        scoreLabel = "XP"
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    when (scoreboardState) {
                        is UiState.Loading -> item { OyaLoadingCard("Loading rankings...") }
                        is UiState.Error -> item { OyaErrorCard(scoreboardState.message) }
                        is UiState.Success -> {
                            val entries = scoreboardState.data.filter { entry ->
                                when (selectedFilter) {
                                    ScoreboardFilter.WEEKLY -> entry.scope == "weekly"
                                    ScoreboardFilter.PER_GAME -> entry.scope == "game" && entry.scopeKey == selectedGameId
                                    ScoreboardFilter.PER_TOURNAMENT -> entry.scope == "tournament"
                                    ScoreboardFilter.GLOBAL -> true
                                }
                            }
                            if (entries.isEmpty()) {
                                item {
                                    val tourneyCount = (tournamentsState as? UiState.Success)?.data?.size ?: 0
                                    OyaEmptyStateCard(
                                        title = "No ${selectedFilter.label.lowercase()} scores yet",
                                        subtitle = if (selectedFilter == ScoreboardFilter.PER_TOURNAMENT && tourneyCount == 0) {
                                            "Verified tournament leaderboard entries appear here once tournaments conclude."
                                        } else {
                                            "Verified scores appear here once official season matches are settled."
                                        },
                                        accent = accents.gold
                                    )
                                }
                            } else {
                                itemsIndexed(entries, key = { _, e -> e.id }) { idx, entry ->
                                    ScoreboardRowCard(
                                        rank = idx + 1,
                                        name = "@${entry.oyaId}",
                                        level = entry.level,
                                        score = entry.score,
                                        scoreLabel = "PTS"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreboardRowCard(
    rank: Int,
    name: String,
    level: Long,
    score: Long,
    scoreLabel: String
) {
    val accents = LocalOyaColors.current
    val rankColor = when (rank) {
        1 -> accents.gold
        2 -> Color(0xFFE2E8F0)
        3 -> accents.orange
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (rank <= 3) rankColor.copy(alpha = 0.45f) else accents.border, RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    color = OyaCardElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(36.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("#$rank", style = MaterialTheme.typography.labelLarge, color = rankColor)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("Level $level", style = MaterialTheme.typography.bodySmall, color = accents.lime)
                }
            }
            Text("$score $scoreLabel", style = MaterialTheme.typography.titleMedium, color = accents.gold)
        }
    }
}
