package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.PracticeStatsStore
import com.example.model.AppConfig
import com.example.model.DailyCheckIn
import com.example.model.DailyStreakRewards
import com.example.model.GameMatch
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.example.model.OyaCatalog
import com.example.model.PlayerProfile
import com.example.model.RewardsConfig
import com.example.model.Tournament
import com.example.model.UiState
import com.example.model.UserAccount
import com.example.ui.components.HomeAnnouncementBanner
import com.example.ui.components.HomeCompactStreakStrip
import com.example.ui.components.HomeGameGridCard
import com.example.ui.components.HomeHeroCarousel
import com.example.ui.components.HomeOffersAndQuestsRow
import com.example.ui.components.HomeSlimHeader
import com.example.ui.components.HomeUpcomingTournamentsSection
import com.example.ui.components.OyaEmptyStateCard
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.components.OyaSectionHeader
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated

private const val HOME_PREFS_NAME = "oya_home_prefs"
private const val KEY_NOTIFY_TOURNAMENTS = "notify_next_tournament"
private val HomeSoftSurface = Color(0xFF171C32)
private val HomeSoftPurple = Color(0xFF8B5CF6)
private val HomeNeonLime = Color(0xFFC6FF00)

@Composable
fun HomeScreen(
    account: UserAccount,
    appConfig: AppConfig,
    rewardsConfig: RewardsConfig = RewardsConfig(),
    tournamentsState: UiState<List<Tournament>>,
    myMatchesState: UiState<List<GameMatch>>,
    checkInsState: UiState<List<DailyCheckIn>>,
    onNavigateToCompete: () -> Unit,
    onNavigateToGames: () -> Unit,
    onNavigateToRewards: () -> Unit,
    onOpenGameHub: (String) -> Unit,
    onOpenMatch: (String) -> Unit,
    onJoinTournament: (Tournament) -> Unit,
    onDailyCheckIn: () -> Unit,
    onLogoTripleTap: () -> Unit = {},
    isSubmitting: Boolean = false,
    onPracticeGame: (String) -> Unit = {},
    onSeeAllTournaments: () -> Unit = onNavigateToCompete,
    publicPlayersState: UiState<List<PlayerProfile>> = UiState.Loading,
    waitingMatchesState: UiState<List<GameMatch>> = UiState.Loading
) {
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val practiceStore = remember(context) { PracticeStatsStore(context) }
    val homePrefs = remember(context) {
        context.getSharedPreferences(HOME_PREFS_NAME, Context.MODE_PRIVATE)
    }

    var showQuestsExpanded by remember { mutableStateOf(false) }
    var showStreakInfo by remember { mutableStateOf(false) }
    var notifyEnabled by remember {
        mutableStateOf(homePrefs.getBoolean(KEY_NOTIFY_TOURNAMENTS, false))
    }
    var dismissedAnnouncement by remember(appConfig.announcementText) { mutableStateOf(false) }
    var sectionVisible by remember { mutableStateOf(false) }
    var popularFilter by remember { mutableStateOf("All") }

    LaunchedEffect(Unit) {
        sectionVisible = true
    }

    val quests = remember(account.gamesPlayed, account.wins, account.level) {
        listOf(
            Triple("First Arena Clash", "Complete 1 match", account.gamesPlayed >= 1L),
            Triple("Taste of Victory", "Win 1 competitive duel", account.wins >= 1L),
            Triple("Rank Climber", "Reach Level 2+", account.level >= 2L)
        )
    }
    val completedQuests = quests.count { it.third }

    val achievements = remember(account.gamesPlayed, account.wins) {
        listOf(
            Triple("Challenger", "Play 1+", account.gamesPlayed >= 1L),
            Triple("Victor", "Win 1+", account.wins >= 1L),
            Triple("Veteran", "Play 5+", account.gamesPlayed >= 5L),
            Triple("Champion", "Win 5+", account.wins >= 5L)
        )
    }

    val checkIns = (checkInsState as? UiState.Success)?.data.orEmpty()
    val todayKey = remember { DailyStreakRewards.todayDateKey() }
    val yesterdayKey = remember { DailyStreakRewards.yesterdayDateKey() }
    val trackedCheckIns = remember(checkIns, account.lastCheckInAt, account.streakCount, account.userId, todayKey) {
        if (account.lastCheckInAt != null && account.streakCount > 0L) {
            listOf(
                DailyCheckIn(
                    userId = account.userId,
                    dateKey = DailyStreakRewards.todayDateKey(account.lastCheckInAt.toDate().time),
                    streakDay = account.streakCount
                )
            )
        } else {
            checkIns.filter { it.dateKey == todayKey }
        }
    }
    val checkedInToday = remember(trackedCheckIns, checkIns, account.lastCheckInDate, todayKey) {
        account.lastCheckInDate == todayKey ||
            DailyStreakRewards.hasCheckedInToday(trackedCheckIns, todayKey) ||
            DailyStreakRewards.hasCheckedInToday(checkIns, todayKey)
    }
    val currentStreakCount = remember(trackedCheckIns, todayKey, yesterdayKey) {
        DailyStreakRewards.computeEffectiveStreak(trackedCheckIns, todayKey, yesterdayKey)
    }
    val rewardSlots = remember(trackedCheckIns, todayKey, yesterdayKey) {
        DailyStreakRewards.buildSevenDayRewardTrack(trackedCheckIns, todayKey, yesterdayKey)
    }

    // Config-driven tournament ordering: featured tournament first, then active, then upcoming.
    val allTournaments = (tournamentsState as? UiState.Success)?.data.orEmpty()
    val heroTournaments = remember(allTournaments, appConfig.featuredTournamentId) {
        allTournaments
            .filter { it.status == "active" || (it.status == "upcoming" && (it.featured || it.id == appConfig.featuredTournamentId)) }
            .sortedWith(
                compareByDescending<Tournament> { it.id == appConfig.featuredTournamentId }
                    .thenByDescending { it.featured }
                    .thenByDescending { it.status == "active" }
                    .thenBy { it.startTime?.toDate()?.time ?: Long.MAX_VALUE }
            )
    }
    val upcomingTournaments = remember(allTournaments) {
        allTournaments
            .filter { it.status == "upcoming" }
            .sortedBy { it.startTime?.toDate()?.time ?: Long.MAX_VALUE }
    }

    // Config-driven game ordering & optional admin enabled filter
    val orderedGames = remember(appConfig.featuredGameId, appConfig.gameOrder, appConfig.enabledGameIds) {
        val allowed = if (appConfig.enabledGameIds.isEmpty()) {
            OyaCatalog.games
        } else {
            OyaCatalog.games.filter { it.id in appConfig.enabledGameIds }
                .ifEmpty { OyaCatalog.games }
        }
        val byId = allowed.associateBy { it.id }
        val customOrdered = appConfig.gameOrder.mapNotNull { byId[it] }
        val remaining = allowed.filter { it.id !in appConfig.gameOrder.toSet() }
        val featured = (customOrdered + remaining).firstOrNull { it.id == appConfig.featuredGameId }
        val live = (customOrdered + remaining).filter { !it.comingSoon && it.id != featured?.id }
        val solo = (customOrdered + remaining).filter { it.comingSoon && it.id != featured?.id }
        listOfNotNull(featured) + live + solo
    }

    val featuredFallbackGame = remember(orderedGames, appConfig.featuredGameId) {
        OyaCatalog.games.firstOrNull { it.id == appConfig.featuredGameId }
            ?: orderedGames.firstOrNull()
            ?: OyaCatalog.games.first()
    }

    val gamePairs = remember(orderedGames, popularFilter) {
        val filtered = when (popularFilter) {
            "1v1 Live" -> orderedGames.filter { !it.comingSoon }
            "Best Scores" -> orderedGames.sortedByDescending { practiceStore.getRecord(it.id).bestScore }
            else -> orderedGames
        }
        filtered.take(6).chunked(2)
    }

    val activePlayersCount = remember(publicPlayersState, allTournaments, waitingMatchesState) {
        val recentMs = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        val recentProfiles = (publicPlayersState as? UiState.Success)?.data
            ?.count { (it.updatedAt?.toDate()?.time ?: 0L) >= recentMs }
            ?: 0
        val waitingUsers = (waitingMatchesState as? UiState.Success)?.data
            ?.mapNotNull { it.player1Uid.takeIf(String::isNotBlank) }
            ?.toSet()
            ?.size
            ?: 0
        maxOf(recentProfiles, waitingUsers)
    }
    val openDuelsCount = remember(waitingMatchesState) {
        (waitingMatchesState as? UiState.Success)?.data?.size ?: 0
    }
    val liveCupsCount = remember(allTournaments) {
        allTournaments.count { it.status.equals("active", ignoreCase = true) }
    }

    val readyOffersCount = remember(checkedInToday, completedQuests, quests.size, rewardsConfig.offersCount) {
        (if (!checkedInToday) 1 else 0) +
            (quests.size - completedQuests).coerceAtLeast(0) +
            rewardsConfig.offersCount.toInt().coerceAtLeast(0)
    }

    if (showStreakInfo) {
        AlertDialog(
            onDismissRequest = { showStreakInfo = false },
            containerColor = OyaCard,
            title = { Text("Daily Streak Rewards", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    "Check in once every UTC calendar day to earn escalating bonus OYA Coins and XP:\n\n" +
                        "Day 1: +25 OYA • +40 XP\n" +
                        "Day 2: +35 OYA • +55 XP\n" +
                        "Day 3: +50 OYA • +75 XP\n" +
                        "Day 4: +65 OYA • +95 XP\n" +
                        "Day 5: +80 OYA • +120 XP\n" +
                        "Day 6: +100 OYA • +150 XP\n" +
                        "Day 7 Jackpot: +150 OYA • +250 XP\n\n" +
                        "Missing a full day resets your streak back to Day 1. After Day 7, the weekly cycle repeats with a new jackpot!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { showStreakInfo = false }) {
                    Text("Got it", color = HomeNeonLime)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Slim unified header: OYA PLAY + Hi @username + Coin & XP chips
        item(key = "home_header") {
            HomeSlimHeader(
                oyaId = account.oyaId,
                coins = account.coins,
                xp = account.xp,
                onLogoTripleTap = onLogoTripleTap,
                onCoinsClick = onNavigateToRewards,
                onXpClick = { showQuestsExpanded = !showQuestsExpanded }
            )
        }

        // 1b. Live Arena Pulse Strip (real Firestore counts only)
        item(key = "home_live_pulse") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_live_pulse_strip"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HomeLivePulseChip(
                    label = if (activePlayersCount > 0) "$activePlayersCount Active" else "Arena Live",
                    dotColor = HomeNeonLime,
                    onClick = onNavigateToCompete,
                    modifier = Modifier.weight(1f)
                )
                HomeLivePulseChip(
                    label = "$openDuelsCount Open Duels",
                    dotColor = accents.orange,
                    onClick = onNavigateToCompete,
                    modifier = Modifier.weight(1f)
                )
                HomeLivePulseChip(
                    label = "$liveCupsCount Live Cups",
                    dotColor = accents.gold,
                    onClick = onSeeAllTournaments,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Maintenance mode banner (when paused from Admin)
        if (appConfig.maintenanceMode) {
            item(key = "home_maintenance") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = accents.coral.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_maintenance_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Construction,
                            contentDescription = "Maintenance mode",
                            tint = accents.coral,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Maintenance Mode",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accents.coral
                            )
                            Text(
                                text = appConfig.maintenanceMessage.ifBlank {
                                    "New matches are temporarily paused. Practice solo anytime!"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Optional admin announcement banner
        if (appConfig.announcementActive && appConfig.announcementText.isNotBlank() && !dismissedAnnouncement) {
            item(key = "home_announcement") {
                HomeAnnouncementBanner(
                    text = appConfig.announcementText,
                    onDismiss = { dismissedAnnouncement = true }
                )
            }
        }

        // 2. Hero banner: live tournament carousel or featured game fallback
        item(key = "home_hero") {
            AnimatedVisibility(
                visible = sectionVisible,
                enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 8 }
            ) {
                HomeHeroCarousel(
                    liveTournaments = heroTournaments,
                    fallbackGame = featuredFallbackGame,
                    onJoinTournament = onJoinTournament,
                    onPlayFeaturedGame = onOpenGameHub,
                    isSubmitting = isSubmitting
                )
            }
        }

        // 2b. Direct Tournaments Arena Hero CTA
        item(key = "home_tournaments_cta") {
            val liveCount = allTournaments.count { it.status.equals("active", ignoreCase = true) }
            val upcomingCount = upcomingTournaments.size
            val subtitleText = when {
                liveCount > 0 && upcomingCount > 0 -> "$liveCount live now • $upcomingCount upcoming • View prize pools"
                liveCount > 0 -> "$liveCount live tournament${if (liveCount == 1) "" else "s"} • Join for prizes"
                upcomingCount > 0 -> "$upcomingCount upcoming cup${if (upcomingCount == 1) "" else "s"} • Reserve your spot"
                else -> "Browse active cups, sign up & check prize pools"
            }
            Surface(
                onClick = onSeeAllTournaments,
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF3E2699), Color(0xFF1D1B44))
                        )
                    )
                    .testTag("home_tournaments_hero_cta")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(HomeNeonLime.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = "Tournaments",
                            tint = HomeNeonLime,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tournaments Arena",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD5DAEE),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = HomeNeonLime,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Open",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0A0D1C)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = Color(0xFF0A0D1C),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. Upcoming tournaments horizontal swipe row or friendly Notify Me teaser
        item(key = "home_upcoming") {
            AnimatedVisibility(
                visible = sectionVisible,
                enter = fadeIn(tween(280, delayMillis = 40)) + slideInVertically(tween(280, delayMillis = 40)) { it / 8 }
            ) {
                HomeUpcomingTournamentsSection(
                    upcoming = upcomingTournaments,
                    notifyEnabled = notifyEnabled,
                    onToggleNotify = {
                        val next = !notifyEnabled
                        notifyEnabled = next
                        homePrefs.edit().putBoolean(KEY_NOTIFY_TOURNAMENTS, next).apply()
                    },
                    onJoinTournament = onJoinTournament,
                    onSeeAll = onSeeAllTournaments
                )
            }
        }

        // 4. Slim combined Offers + Quests row (expandable quest checklist below)
        item(key = "home_offers_quests") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeOffersAndQuestsRow(
                    readyOffersCount = readyOffersCount,
                    xpIntoLevel = account.xpIntoCurrentLevel,
                    xpTarget = rewardsConfig.xpTarget.coerceAtLeast(100L),
                    completedQuests = completedQuests,
                    totalQuests = quests.size,
                    onOffersClick = onNavigateToRewards,
                    onQuestsClick = { showQuestsExpanded = !showQuestsExpanded }
                )

                AnimatedVisibility(visible = showQuestsExpanded) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = HomeSoftSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = rewardsConfig.questTitle.ifBlank { "Daily Arena Quests" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HomeNeonLime
                            )
                            if (rewardsConfig.offerTitle.isNotBlank()) {
                                Surface(
                                    color = accents.gold.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = rewardsConfig.offerTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = accents.gold
                                        )
                                        if (rewardsConfig.offerNotes.isNotBlank()) {
                                            Text(
                                                text = rewardsConfig.offerNotes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                            quests.forEach { (title, desc, done) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(OyaCardElevated.copy(alpha = 0.65f))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.FlashOn,
                                            contentDescription = null,
                                            tint = if (done) HomeNeonLime else accents.gold,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White
                                            )
                                            Text(
                                                text = desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFA9B2CF)
                                            )
                                        }
                                    }
                                    Surface(
                                        color = if (done) HomeNeonLime.copy(alpha = 0.16f) else HomeSoftPurple.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = if (done) "DONE" else "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (done) HomeNeonLime else Color(0xFFD9C7FF),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Compact 7-day streak strip
        item(key = "home_streaks") {
            HomeCompactStreakStrip(
                slots = rewardSlots,
                effectiveStreak = currentStreakCount,
                checkedInToday = checkedInToday,
                isClaiming = isSubmitting,
                onClaimToday = onDailyCheckIn,
                onOpenInfo = { showStreakInfo = true },
                onOpenWallet = onNavigateToRewards
            )
        }

        // 6. Most popular games — 2-column grid with discovery quick filters
        item(key = "home_games_header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_popular_games_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Most popular games",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    TextButton(onClick = onNavigateToGames) {
                        Text(
                            text = "All ${orderedGames.size}",
                            color = HomeNeonLime,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "1v1 Live", "Best Scores").forEach { option ->
                        FilterChip(
                            selected = popularFilter == option,
                            onClick = { popularFilter = option },
                            label = { Text(option, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HomeNeonLime,
                                selectedLabelColor = Color(0xFF0A0D1C),
                                containerColor = HomeSoftSurface,
                                labelColor = Color.White
                            ),
                            modifier = Modifier.testTag("home_games_filter_${option.lowercase().replace(' ', '_')}")
                        )
                    }
                }
            }
        }

        items(
            count = gamePairs.size,
            key = { index -> "game_row_${gamePairs[index].joinToString("_") { it.id }}" }
        ) { rowIndex ->
            val pair = gamePairs[rowIndex]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { game ->
                    val bestSolo = practiceStore.getRecord(game.id).bestScore
                    HomeGameGridCard(
                        game = game,
                        modeTagOverride = appConfig.gameTags[game.id],
                        bestSoloScore = bestSolo,
                        onClick = { onOpenGameHub(game.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // 7. My Matches (preserved)
        item(key = "home_my_matches") {
            Spacer(modifier = Modifier.height(4.dp))
            OyaSectionHeader(title = "My Matches", accent = accents.coral)
            Spacer(modifier = Modifier.height(8.dp))
            when (myMatchesState) {
                is UiState.Loading -> OyaLoadingCard("Loading your matches...")
                is UiState.Error -> OyaErrorCard(myMatchesState.message)
                is UiState.Success -> {
                    val matches = myMatchesState.data.take(5)
                    if (matches.isEmpty()) {
                        OyaEmptyStateCard(
                            title = "No matches played yet",
                            subtitle = "Start a Quick Match or challenge a friend by OYA ID in Compete.",
                            accent = accents.coral,
                            actionLabel = "Find Match",
                            onAction = onNavigateToCompete
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            matches.forEach { match ->
                                val opponentName = if (match.player1Uid == account.userId) {
                                    match.player2OyaId.ifBlank { "Waiting for opponent..." }
                                } else {
                                    match.player1OyaId
                                }
                                Surface(
                                    color = HomeSoftSurface,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { onOpenMatch(match.id) }
                                        .testTag("home_match_card_${match.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SportsEsports,
                                                contentDescription = null,
                                                tint = accents.coral,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = "${match.gameName} vs @$opponentName",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Status: ${match.status.replace('_', ' ').uppercase()}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color(0xFFA8B2CF)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "OPEN",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = HomeNeonLime
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8. Achievements (preserved, softer rounded cards)
        item(key = "home_achievements") {
            OyaSectionHeader(title = "Achievements", accent = accents.gold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                achievements.forEach { (title, desc, unlocked) ->
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (unlocked) {
                                    Brush.verticalGradient(
                                        listOf(accents.gold.copy(alpha = 0.2f), HomeSoftSurface)
                                    )
                                } else {
                                    Brush.verticalGradient(listOf(HomeSoftSurface, HomeSoftSurface))
                                }
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (unlocked) Icons.Rounded.EmojiEvents else Icons.Rounded.MilitaryTech,
                                contentDescription = title,
                                tint = if (unlocked) accents.gold else accents.muted,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (unlocked) Color.White else accents.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9EA8C7),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun HomeLivePulseChip(
    label: String,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HomeSoftSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
