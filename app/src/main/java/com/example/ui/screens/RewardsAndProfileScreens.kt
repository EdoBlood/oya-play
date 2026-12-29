package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Vibration
import com.example.BuildConfig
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.rememberOyaSoundEffects
import com.example.model.CoinTransaction
import com.example.model.DailyCheckIn
import com.example.model.DailyStreakRewards
import com.example.model.GameMatch
import com.example.model.OyaCatalog
import com.example.model.UiState
import com.example.model.UserAccount
import com.example.ui.components.AvatarBadge
import com.example.ui.components.CoinStoreSection
import com.example.ui.components.OyaEmptyStateCard
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.components.OyaSectionHeader
import com.example.ui.components.StreakRewardLadder
import com.example.ui.components.XpProgressBar
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
fun RewardsScreen(
    account: UserAccount,
    transactionsState: UiState<List<CoinTransaction>>,
    checkInsState: UiState<List<DailyCheckIn>>,
    onDailyCheckIn: () -> Unit,
    isSubmitting: Boolean = false
) {
    val accents = LocalOyaColors.current
    val todayKey = remember { DailyStreakRewards.todayDateKey() }
    val yesterdayKey = remember { DailyStreakRewards.yesterdayDateKey() }
    val checkIns = (checkInsState as? UiState.Success)?.data.orEmpty()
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
        account.lastCheckInDate == todayKey || DailyStreakRewards.hasCheckedInToday(trackedCheckIns, todayKey) ||
            DailyStreakRewards.hasCheckedInToday(checkIns, todayKey)
    }
    val streak = remember(trackedCheckIns, todayKey, yesterdayKey) {
        DailyStreakRewards.computeEffectiveStreak(trackedCheckIns, todayKey, yesterdayKey)
    }
    val rewardSlots = remember(trackedCheckIns, todayKey, yesterdayKey) {
        DailyStreakRewards.buildSevenDayRewardTrack(trackedCheckIns, todayKey, yesterdayKey)
    }
    val dateDisplayFormatter = remember {
        SimpleDateFormat("MMM d • HH:mm 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // OYA Coin Wallet Card
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.gold.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = accents.gold, modifier = Modifier.size(26.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("OYA Coin Wallet", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Surface(
                            color = accents.lime.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "DAILY STREAKS LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = accents.lime,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "${account.coins} OYA",
                        style = MaterialTheme.typography.displayMedium,
                        color = accents.gold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    XpProgressBar(
                        level = account.level,
                        xpIntoLevel = account.xpIntoCurrentLevel,
                        xpForNext = account.xpForNextLevel
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = OyaCardElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Withdrawals Locked", tint = accents.coral, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Withdrawals Locked", style = MaterialTheme.typography.titleSmall, color = accents.coral)
                                Text(
                                    "Top up securely via Paystack (Card, Bank Transfer, USSD). Coins credit after server verification. Cash withdrawals are locked.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Coin Store (Paystack Hosted Checkout — server-verified)
        item {
            CoinStoreSection(
                userId = account.userId,
                accountEmail = account.email
            )
        }

        // Daily Check-In Streak Rewards (7-Day Escalating Ladder)
        item {
            OyaSectionHeader(title = "Daily Check-In Streak", accent = accents.lime)
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(20.dp))
                    .testTag("rewards_streak_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.CardGiftcard,
                                contentDescription = null,
                                tint = accents.lime,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    "7-Day Bonus Ladder",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Claim daily coins & XP • Day 7 Jackpot +150 OYA & +250 XP",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    StreakRewardLadder(
                        slots = rewardSlots,
                        effectiveStreak = streak,
                        checkedInToday = checkedInToday,
                        isClaiming = isSubmitting,
                        onClaimToday = onDailyCheckIn,
                        claimButtonTestTag = "daily_checkin_button",
                        compact = false
                    )

                    Text(
                        text = "Missing a full UTC day resets the ladder to Day 1. After Day 7, the cycle repeats for another jackpot!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Full Coin Transaction Ledger
        item {
            OyaSectionHeader(title = "Coin Ledger", accent = accents.gold)
            Spacer(modifier = Modifier.height(8.dp))
            var ledgerFilter by remember { mutableStateOf("All") }
            var ledgerQuery by remember { mutableStateOf("") }

            when (transactionsState) {
                is UiState.Loading -> OyaLoadingCard("Loading wallet ledger...")
                is UiState.Error -> OyaErrorCard(transactionsState.message)
                is UiState.Success -> {
                    val itemsList = transactionsState.data
                    if (itemsList.isEmpty()) {
                        OyaEmptyStateCard(
                            title = "No coin history yet",
                            subtitle = "Claim your Day 1 streak bonus above to earn your first OYA Coins and XP.",
                            accent = accents.gold
                        )
                    } else {
                        val totalIn = remember(itemsList) { itemsList.filter { it.amount > 0L }.sumOf { it.amount } }
                        val totalOut = remember(itemsList) { itemsList.filter { it.amount < 0L }.sumOf { -it.amount } }
                        val netFlow = totalIn - totalOut
                        val filtered = remember(itemsList, ledgerFilter, ledgerQuery) {
                            val q = ledgerQuery.trim()
                            itemsList.filter { tx ->
                                val matchesFilter = when (ledgerFilter) {
                                    "Credits" -> tx.amount > 0L
                                    "Debits" -> tx.amount < 0L
                                    "Paystack" -> tx.reason.contains("paystack", ignoreCase = true) || tx.reason.contains("top-up", ignoreCase = true)
                                    "Matches" -> tx.reason.contains("match", ignoreCase = true) || tx.reason.contains("tournament", ignoreCase = true) || tx.reason.contains("duel", ignoreCase = true)
                                    "Streaks" -> tx.reason.contains("streak", ignoreCase = true) || tx.reason.contains("check-in", ignoreCase = true) || tx.reason.contains("daily", ignoreCase = true)
                                    else -> true
                                }
                                val matchesQuery = q.isBlank() || tx.reason.contains(q, ignoreCase = true)
                                matchesFilter && matchesQuery
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Summary KPI strip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = OyaCard,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).border(1.dp, accents.border, RoundedCornerShape(14.dp))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Total In", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("+$totalIn", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = accents.lime, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Surface(
                                    color = OyaCard,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).border(1.dp, accents.border, RoundedCornerShape(14.dp))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Total Out", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("-$totalOut", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = accents.coral, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Surface(
                                    color = OyaCard,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).border(1.dp, accents.border, RoundedCornerShape(14.dp))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Net Flow", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        val netColor = if (netFlow >= 0L) accents.gold else accents.coral
                                        Text(
                                            if (netFlow >= 0L) "+$netFlow" else "$netFlow",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = netColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Search box
                            OutlinedTextField(
                                value = ledgerQuery,
                                onValueChange = { ledgerQuery = it },
                                placeholder = { Text("Search ledger entries") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Search, contentDescription = "Search ledger", tint = accents.gold)
                                },
                                trailingIcon = {
                                    if (ledgerQuery.isNotEmpty()) {
                                        IconButton(onClick = { ledgerQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accents.gold,
                                    unfocusedBorderColor = accents.border,
                                    focusedContainerColor = OyaCard,
                                    unfocusedContainerColor = OyaCard
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wallet_ledger_search")
                            )

                            // Filter chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("All", "Credits", "Debits", "Paystack", "Matches", "Streaks").forEach { chip ->
                                    FilterChip(
                                        selected = ledgerFilter == chip,
                                        onClick = { ledgerFilter = chip },
                                        label = { Text(chip, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accents.gold,
                                            selectedLabelColor = OyaBackground,
                                            containerColor = OyaCard
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("wallet_ledger_filter_${chip.lowercase(Locale.US)}")
                                    )
                                }
                            }

                            if (filtered.isEmpty()) {
                                OyaEmptyStateCard(
                                    title = "No matching entries",
                                    subtitle = "Try clearing your search or choosing All to see every transaction.",
                                    accent = accents.gold,
                                    actionLabel = "Reset",
                                    onAction = {
                                        ledgerQuery = ""
                                        ledgerFilter = "All"
                                    }
                                )
                            } else {
                                filtered.forEach { tx ->
                                    val isDebit = tx.amount < 0L
                                    val txColor = if (isDebit) accents.coral else accents.lime
                                    val formattedAmount = if (tx.amount >= 0L) "+${tx.amount} OYA" else "${tx.amount} OYA"
                                    val categoryTag = remember(tx.reason) {
                                        when {
                                            tx.reason.contains("paystack", ignoreCase = true) || tx.reason.contains("top-up", ignoreCase = true) -> "Paystack"
                                            tx.reason.contains("tournament", ignoreCase = true) -> "Tournament"
                                            tx.reason.contains("match", ignoreCase = true) || tx.reason.contains("duel", ignoreCase = true) -> "1v1 Match"
                                            tx.reason.contains("streak", ignoreCase = true) || tx.reason.contains("check-in", ignoreCase = true) || tx.reason.contains("daily", ignoreCase = true) -> "Streak"
                                            tx.reason.contains("admin", ignoreCase = true) -> "Admin"
                                            else -> "Wallet"
                                        }
                                    }
                                    Surface(
                                        color = OyaCard,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, accents.border, RoundedCornerShape(14.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Surface(
                                                    color = txColor.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isDebit) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                                        contentDescription = if (isDebit) "Debit" else "Credit",
                                                        tint = txColor,
                                                        modifier = Modifier.padding(8.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        text = tx.reason,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Surface(
                                                            color = OyaCardElevated,
                                                            shape = RoundedCornerShape(6.dp)
                                                        ) {
                                                            Text(
                                                                text = categoryTag,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = accents.gold,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                        tx.createdAt?.toDate()?.let { date ->
                                                            Text(
                                                                text = dateDisplayFormatter.format(date),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Surface(
                                                color = txColor.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(999.dp)
                                            ) {
                                                Text(
                                                    text = formattedAmount,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = txColor,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun ProfileScreen(
    account: UserAccount,
    myMatchesState: UiState<List<GameMatch>>,
    isSubmitting: Boolean,
    hasPasscode: Boolean = false,
    onConfigurePasscode: () -> Unit = {},
    onRemovePasscode: () -> Unit = {},
    onLockWithPasscode: () -> Unit = {},
    onUpdateProfile: (displayName: String, avatarId: String, soundEnabled: Boolean, hapticsEnabled: Boolean) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onCheckForUpdates: () -> Unit = {},
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    val previewSfx = rememberOyaSoundEffects(enabled = true)
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Profile Header
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            AvatarBadge(avatarId = account.avatarId, size = 60.dp)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(account.displayName, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("@${account.oyaId}", style = MaterialTheme.typography.titleSmall, color = accents.lime)
                                if (account.suspended) {
                                    Text("SUSPENDED", style = MaterialTheme.typography.labelSmall, color = accents.coral)
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit profile", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit")
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    XpProgressBar(account.level, account.xpIntoCurrentLevel, account.xpForNextLevel)
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatBox("WINS", account.wins.toString(), accents.lime, Modifier.weight(1f))
                        StatBox("PLAYED", account.gamesPlayed.toString(), accents.orange, Modifier.weight(1f))
                        StatBox("WIN RATE", "${account.winRatePercent}%", accents.gold, Modifier.weight(1f))
                    }
                }
            }
        }

        // Recent Activity
        item {
            OyaSectionHeader(title = "Recent Activity", accent = accents.coral)
            Spacer(modifier = Modifier.height(8.dp))
            when (myMatchesState) {
                is UiState.Loading -> OyaLoadingCard("Loading activity...")
                is UiState.Error -> OyaErrorCard(myMatchesState.message)
                is UiState.Success -> {
                    val recent = myMatchesState.data.take(4)
                    if (recent.isEmpty()) {
                        OyaEmptyStateCard(
                            title = "No recent matches",
                            subtitle = "Your completed and active matches will appear here.",
                            accent = accents.coral
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recent.forEach { match ->
                                Surface(
                                    color = OyaCard,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, accents.border, RoundedCornerShape(14.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = accents.coral, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(match.gameName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                                Text("Status: ${match.status}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        val myScore = if (match.player1Uid == account.userId) match.player1Score else match.player2Score
                                        Text("$myScore pts", style = MaterialTheme.typography.labelLarge, color = accents.lime)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Settings
        item {
            OyaSectionHeader(title = "Settings & Legal", accent = accents.purple)
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val next = !account.soundEnabled
                                if (next) previewSfx.playPowerUp()
                                onUpdateProfile(account.displayName, account.avatarId, next, account.hapticsEnabled)
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("profile_sound_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (account.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = "Sound effects",
                                tint = if (account.soundEnabled) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Sound Effects",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    if (account.soundEnabled) "Game hits, pickups & win chimes on" else "All in-game sound effects muted",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = account.soundEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) previewSfx.playPowerUp()
                                onUpdateProfile(account.displayName, account.avatarId, enabled, account.hapticsEnabled)
                            },
                            modifier = Modifier.testTag("profile_sound_toggle"),
                            colors = SwitchDefaults.colors(checkedThumbColor = OyaBackground, checkedTrackColor = accents.lime)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val next = !account.hapticsEnabled
                                if (next) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onUpdateProfile(account.displayName, account.avatarId, account.soundEnabled, next)
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("profile_haptics_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Vibration,
                                contentDescription = "Haptic feedback",
                                tint = if (account.hapticsEnabled) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Haptic Feedback",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    if (account.hapticsEnabled) "Vibration on hits, kills & buttons" else "In-game vibrations turned off",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = account.hapticsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onUpdateProfile(account.displayName, account.avatarId, account.soundEnabled, enabled)
                            },
                            modifier = Modifier.testTag("profile_haptics_toggle"),
                            colors = SwitchDefaults.colors(checkedThumbColor = OyaBackground, checkedTrackColor = accents.lime)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onConfigurePasscode)
                            .padding(vertical = 12.dp, horizontal = 4.dp)
                            .testTag("profile_passcode_setup_button"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = accents.lime)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (hasPasscode) "Change 4-Digit Passcode" else "Set 4-Digit Quick Passcode",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (hasPasscode) "Quick login enabled on this phone" else "Unlock OYA PLAY faster after sign-up",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = if (hasPasscode) "EDIT" else "SET UP",
                            style = MaterialTheme.typography.labelLarge,
                            color = accents.lime
                        )
                    }
                    if (hasPasscode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLockWithPasscode,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_lock_passcode_button")
                            ) {
                                Text("Lock App", color = accents.gold)
                            }
                            TextButton(
                                onClick = onRemovePasscode,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_remove_passcode_button")
                            ) {
                                Text("Remove Passcode", color = accents.coral)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onCheckForUpdates)
                            .padding(vertical = 12.dp, horizontal = 4.dp)
                            .testTag("profile_check_updates_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = "Check for updates", tint = accents.lime)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Check for Updates", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text("CHECK", style = MaterialTheme.typography.labelLarge, color = accents.lime)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenPrivacy)
                            .padding(vertical = 12.dp, horizontal = 4.dp)
                            .testTag("profile_privacy_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Policy, contentDescription = null, tint = accents.purple)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Privacy Policy", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenTerms)
                            .padding(vertical = 12.dp, horizontal = 4.dp)
                            .testTag("profile_terms_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = accents.purple)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Terms of Service", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Logout & Delete Account
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onLogout,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("LOG OUT", style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.coral.copy(alpha = 0.16f),
                        contentColor = accents.coral
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("delete_account_button")
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("DELETE ACCOUNT", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showEditDialog) {
        var newName by remember { mutableStateOf(account.displayName) }
        var newAvatar by remember { mutableStateOf(account.avatarId) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = OyaCard,
            title = { Text("Edit Profile", style = MaterialTheme.typography.headlineMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(50) },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Avatar", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OyaCatalog.avatars.forEach { preset ->
                            AvatarBadge(
                                avatarId = preset.id,
                                size = 38.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(19.dp))
                                    .border(
                                        width = if (newAvatar == preset.id) 2.dp else 0.dp,
                                        color = if (newAvatar == preset.id) accents.lime else Color.Transparent,
                                        shape = RoundedCornerShape(19.dp)
                                    )
                                    .clickable { newAvatar = preset.id }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(newName, newAvatar, account.soundEnabled, account.hapticsEnabled)
                        showEditDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = OyaCard,
            title = { Text("Delete Account?", color = accents.coral) },
            text = {
                Text("This permanently deletes your Oya Play profile and releases @${account.oyaId}. This cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accents.coral, contentColor = Color.White)
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatBox(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        color = OyaCardElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accent)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
