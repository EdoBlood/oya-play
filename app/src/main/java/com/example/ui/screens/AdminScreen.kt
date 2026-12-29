package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AdminLog
import com.example.model.AppConfig
import com.example.model.OyaCatalog
import com.example.model.PlayerProfile
import com.example.model.Tournament
import com.example.model.UiState
import com.example.model.UserAccount
import com.example.ui.components.OyaEmptyStateCard
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import kotlin.math.roundToLong

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.ui.text.font.FontWeight
import com.example.model.AdminEmailRecord
import com.example.model.AdminPasscodeRecord
import com.example.model.GameMatch
import com.example.model.RewardsConfig
import com.example.ui.auth.AdminPasscodeGateScreen
import com.example.ui.auth.AdminPasscodeHash
import com.example.ui.auth.AdminSecurityTabContent

private enum class AdminTab(val label: String) {
    OVERVIEW("Overview"),
    TOURNAMENTS("Tournaments"),
    MATCHES("Matches"),
    HOME("Home"),
    USERS("Users"),
    PAYMENTS("Paystack"),
    REWARDS("Rewards"),
    LOGS("Logs"),
    SECURITY("Security")
}

@Composable
fun AdminScreen(
    isAdmin: Boolean,
    account: UserAccount,
    appConfig: AppConfig,
    rewardsConfig: RewardsConfig,
    tournamentsState: UiState<List<Tournament>>,
    playersState: UiState<List<PlayerProfile>>,
    adminMatchesFlow: StateFlow<UiState<List<GameMatch>>>,
    adminUsersFlow: StateFlow<UiState<List<UserAccount>>>,
    adminLogsFlow: StateFlow<UiState<List<AdminLog>>>,
    adminEmailsFlow: StateFlow<UiState<List<AdminEmailRecord>>>,
    adminPasscodeFlow: StateFlow<UiState<AdminPasscodeRecord?>>,
    onRetryPasscodeFetch: () -> Unit,
    onSavePasscode: (AdminPasscodeHash) -> Unit,
    onAddAdminEmail: (email: String, label: String) -> Unit,
    onRemoveAdminEmail: (emailLower: String) -> Unit,
    onSavePlatformControls: (
        enabledGameIds: List<String>,
        featuredGameId: String,
        featuredTournamentId: String,
        announcementText: String,
        announcementActive: Boolean,
        gameOrder: List<String>,
        gameTags: Map<String, String>,
        maintenanceMode: Boolean,
        maintenanceMessage: String
    ) -> Unit,
    onPublishUpdate: (
        latestVersionCode: Long,
        latestVersionName: String,
        title: String,
        notes: String,
        required: Boolean,
        updateUrl: String,
        bumpContentRevision: Boolean
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onSaveRewardsConfig: (xpTarget: Long, offersCount: Long, offerTitle: String, offerNotes: String, questTitle: String) -> Unit,
    onAdjustUserCoins: (targetUserId: String, targetOyaId: String, deltaCoins: Long, reason: String) -> Unit,
    onClearUserFlag: (PlayerProfile) -> Unit,
    onCancelMatch: (GameMatch) -> Unit,
    onClearMatchFlag: (String) -> Unit,
    observeTournamentEntries: (String) -> kotlinx.coroutines.flow.Flow<List<com.example.model.TournamentEntry>>,
    onCreateTournament: (
        name: String,
        gameId: String,
        gameName: String,
        prize: String,
        maxPlayers: Long,
        startMs: Long,
        endMs: Long,
        entryFee: Long,
        bonusPoolCoins: Long,
        platformFeePercent: Long,
        practiceAllowed: Boolean,
        rules: String,
        bannerUrl: String,
        featured: Boolean,
        status: String
    ) -> Unit,
    onUpdateTournament: (
        id: String,
        name: String,
        gameId: String,
        gameName: String,
        prize: String,
        maxPlayers: Long,
        status: String,
        startMs: Long,
        endMs: Long,
        entryFee: Long,
        bonusPoolCoins: Long,
        platformFeePercent: Long,
        practiceAllowed: Boolean,
        rules: String,
        bannerUrl: String,
        featured: Boolean
    ) -> Unit,
    onSetTournamentStatus: (Tournament, String) -> Unit,
    onToggleTournamentFeatured: (Tournament, Boolean) -> Unit,
    onEndAndSettleTournament: (Tournament, Boolean) -> Unit,
    onCancelTournament: (Tournament) -> Unit,
    onDeleteTournament: (Tournament) -> Unit,
    onSuspendUser: (PlayerProfile, Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val accents = LocalOyaColors.current
    var selectedTab by remember { mutableStateOf(AdminTab.OVERVIEW) }
    var passcodeUnlocked by remember(account.userId) { mutableStateOf(false) }
    var usersFlaggedOnly by remember { mutableStateOf(false) }
    var matchesFlaggedOnly by remember { mutableStateOf(false) }
    var coinAdjustTarget by remember { mutableStateOf<Pair<PlayerProfile, Long>?>(null) }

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
            IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = accents.lime, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("ADMIN ACCESS", style = MaterialTheme.typography.headlineMedium, color = accents.lime)
        }

        if (!isAdmin) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = accents.coral, modifier = Modifier.size(48.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Restricted Area", style = MaterialTheme.typography.headlineMedium, color = accents.coral)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Only authenticated accounts with the Firestore admin role can enter Admin Access.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = accents.orange, contentColor = OyaBackground)) {
                    Text("Return to App")
                }
            }
            return
        }

        val adminPasscodeState by adminPasscodeFlow.collectAsStateWithLifecycle()
        if (!passcodeUnlocked) {
            AdminPasscodeGateScreen(
                verifiedEmail = account.email.ifBlank { OyaCatalog.BOOTSTRAPPED_ADMIN_EMAIL },
                passcodeState = adminPasscodeState,
                onRetryFetch = onRetryPasscodeFetch,
                onSetupPasscode = onSavePasscode,
                onUnlocked = { passcodeUnlocked = true }
            )
            return
        }

        val adminMatchesState by adminMatchesFlow.collectAsStateWithLifecycle()
        val adminUsersState by adminUsersFlow.collectAsStateWithLifecycle()
        val adminLogsState by adminLogsFlow.collectAsStateWithLifecycle()
        val adminEmailsState by adminEmailsFlow.collectAsStateWithLifecycle()
        val coinsByUid = remember(adminUsersState) {
            (adminUsersState as? UiState.Success)?.data
                ?.associate { it.userId to it.coins }
                .orEmpty()
        }
        val emailsByUid = remember(adminUsersState) {
            (adminUsersState as? UiState.Success)?.data
                ?.associate { it.userId to it.email }
                .orEmpty()
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminTab.entries.forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = {
                        if (tab == AdminTab.MATCHES && selectedTab != AdminTab.MATCHES) {
                            matchesFlaggedOnly = false
                        }
                        if (tab == AdminTab.USERS && selectedTab != AdminTab.USERS) {
                            usersFlaggedOnly = false
                        }
                        selectedTab = tab
                    },
                    label = { Text(tab.label, style = MaterialTheme.typography.bodySmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accents.lime,
                        selectedLabelColor = OyaBackground,
                        containerColor = OyaCard
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (selectedTab) {
            AdminTab.OVERVIEW -> {
                AdminOverviewTabContent(
                    appConfig = appConfig,
                    playersState = playersState,
                    adminUsersState = adminUsersState,
                    adminMatchesState = adminMatchesState,
                    tournamentsState = tournamentsState,
                    onOpenUsersFlagged = {
                        usersFlaggedOnly = true
                        selectedTab = AdminTab.USERS
                    },
                    onOpenMatchesFlagged = {
                        matchesFlaggedOnly = true
                        selectedTab = AdminTab.MATCHES
                    },
                    onOpenHomeControls = { selectedTab = AdminTab.HOME },
                    onOpenTournaments = { selectedTab = AdminTab.TOURNAMENTS },
                    onQuickBroadcast = { text, active ->
                        onSavePlatformControls(
                            appConfig.enabledGameIds,
                            appConfig.featuredGameId,
                            appConfig.featuredTournamentId,
                            text,
                            active,
                            appConfig.gameOrder,
                            appConfig.gameTags,
                            appConfig.maintenanceMode,
                            appConfig.maintenanceMessage
                        )
                    },
                    onPublishUpdate = onPublishUpdate
                )
            }

            AdminTab.TOURNAMENTS -> {
                when (tournamentsState) {
                    is UiState.Loading -> Box(Modifier.fillMaxSize().padding(16.dp)) { OyaLoadingCard() }
                    is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp)) { OyaErrorCard(tournamentsState.message) }
                    is UiState.Success -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                AdminTournamentsSection(
                                    tournaments = tournamentsState.data,
                                    observeEntries = observeTournamentEntries,
                                    onCreate = onCreateTournament,
                                    onUpdate = onUpdateTournament,
                                    onSetStatus = onSetTournamentStatus,
                                    onToggleFeatured = onToggleTournamentFeatured,
                                    onEndAndSettle = onEndAndSettleTournament,
                                    onCancel = onCancelTournament,
                                    onDelete = onDeleteTournament
                                )
                            }
                        }
                    }
                }
            }

            AdminTab.MATCHES -> {
                AdminMatchesTabContent(
                    adminMatchesState = adminMatchesState,
                    initialFlaggedOnly = matchesFlaggedOnly,
                    onCancelMatch = onCancelMatch,
                    onClearMatchFlag = onClearMatchFlag
                )
            }

            AdminTab.HOME -> {
                AdminHomeControlsTabContent(
                    appConfig = appConfig,
                    tournamentsState = tournamentsState,
                    onSavePlatformControls = onSavePlatformControls
                )
            }

            AdminTab.USERS -> {
                var query by remember { mutableStateOf("") }
                val flaggedTotal = remember(playersState) {
                    (playersState as? UiState.Success)?.data?.count { it.flaggedForReview } ?: 0
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Search OYA ID, Name, Email, or Flag") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_user_search")
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !usersFlaggedOnly,
                                onClick = { usersFlaggedOnly = false },
                                label = { Text("All Players") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accents.lime,
                                    selectedLabelColor = OyaBackground,
                                    containerColor = OyaCard
                                )
                            )
                            FilterChip(
                                selected = usersFlaggedOnly,
                                onClick = { usersFlaggedOnly = true },
                                label = { Text("Flagged ($flaggedTotal)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accents.coral,
                                    selectedLabelColor = Color.White,
                                    containerColor = OyaCard
                                ),
                                modifier = Modifier.testTag("admin_users_flagged_filter")
                            )
                        }
                    }
                    when (playersState) {
                        is UiState.Loading -> item { OyaLoadingCard() }
                        is UiState.Error -> item { OyaErrorCard(playersState.message) }
                        is UiState.Success -> {
                            val filtered = playersState.data.filter { player ->
                                if (usersFlaggedOnly && !player.flaggedForReview) return@filter false
                                val email = emailsByUid[player.userId].orEmpty()
                                query.isBlank() ||
                                    player.oyaId.contains(query, ignoreCase = true) ||
                                    player.displayName.contains(query, ignoreCase = true) ||
                                    email.contains(query, ignoreCase = true) ||
                                    player.flagReason.contains(query, ignoreCase = true)
                            }
                            if (filtered.isEmpty()) {
                                item { OyaEmptyStateCard("No matching users", "Players appear here after claiming their OYA ID.") }
                            } else {
                                items(filtered, key = { it.userId }) { player ->
                                    val liveBalance = coinsByUid[player.userId] ?: 0L
                                    val email = emailsByUid[player.userId].orEmpty()
                                    Surface(
                                        color = OyaCard,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                1.dp,
                                                if (player.flaggedForReview) accents.coral else accents.border,
                                                RoundedCornerShape(14.dp)
                                            )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("@${player.oyaId} • LVL ${player.level}", style = MaterialTheme.typography.titleSmall)
                                                    Text(
                                                        "${player.displayName} • ${player.wins}W / ${player.gamesPlayed}G",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (email.isNotBlank()) {
                                                        Text(
                                                            email,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Surface(
                                                    color = accents.gold.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(999.dp)
                                                ) {
                                                    Text(
                                                        text = "$liveBalance OYA",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = accents.gold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                            if (player.flaggedForReview) {
                                                Text(
                                                    text = "FLAGGED: ${player.flagReason.ifBlank { "Replay verification failed" }}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = accents.coral
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { coinAdjustTarget = player to liveBalance },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("admin_user_coins_${player.userId}")
                                                ) {
                                                    Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = accents.gold, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Coins", color = accents.gold)
                                                }
                                                if (player.flaggedForReview) {
                                                    OutlinedButton(
                                                        onClick = { onClearUserFlag(player) },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("admin_user_clear_flag_${player.userId}")
                                                    ) {
                                                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = accents.lime, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Clear", color = accents.lime)
                                                    }
                                                }
                                                if (player.userId != account.userId) {
                                                    OutlinedButton(
                                                        onClick = { onSuspendUser(player, !player.suspended) },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (player.suspended) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                                                            contentDescription = null,
                                                            tint = if (player.suspended) accents.lime else accents.coral,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            if (player.suspended) "Restore" else "Ban",
                                                            color = if (player.suspended) accents.lime else accents.coral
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
                }
            }

            AdminTab.PAYMENTS -> {
                AdminPaymentsTabContent(emailsByUid = emailsByUid)
            }

            AdminTab.REWARDS -> {
                AdminRewardsTabContent(
                    rewardsConfig = rewardsConfig,
                    onSaveRewardsConfig = onSaveRewardsConfig
                )
            }

            AdminTab.LOGS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (val logsState = adminLogsState) {
                        is UiState.Loading -> item { OyaLoadingCard("Loading logs...") }
                        is UiState.Error -> item { OyaErrorCard(logsState.message) }
                        is UiState.Success -> {
                            if (logsState.data.isEmpty()) {
                                item { OyaEmptyStateCard("No admin activity yet", "Admin actions are recorded here automatically.") }
                            } else {
                                items(logsState.data, key = { it.id }) { log ->
                                    Surface(
                                        color = OyaCardElevated,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("${log.action} • @${log.actorOyaId}", style = MaterialTheme.typography.titleSmall, color = accents.lime)
                                            Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AdminTab.SECURITY -> {
                AdminSecurityTabContent(
                    currentEmail = account.email.ifBlank { OyaCatalog.BOOTSTRAPPED_ADMIN_EMAIL },
                    adminEmailsState = adminEmailsState,
                    passcodeState = adminPasscodeState,
                    onAddAdminEmail = onAddAdminEmail,
                    onRemoveAdminEmail = onRemoveAdminEmail,
                    onChangePasscode = onSavePasscode,
                    onLockNow = { passcodeUnlocked = false }
                )
            }
        }
    }

    coinAdjustTarget?.let { (target, balance) ->
        AdminCoinAdjustDialog(
            oyaId = target.oyaId,
            currentBalance = balance,
            onDismiss = { coinAdjustTarget = null },
            onConfirm = { delta, reason ->
                onAdjustUserCoins(target.userId, target.oyaId, delta, reason)
                coinAdjustTarget = null
            }
        )
    }
}
