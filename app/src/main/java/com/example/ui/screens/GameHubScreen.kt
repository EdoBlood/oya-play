package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.PracticeStatsStore
import com.example.model.AppConfig
import com.example.model.ArenaStakeTier
import com.example.model.ArenaStakeTiers
import com.example.model.GameMatch
import com.example.model.OyaCatalog
import com.example.model.PlayerProfile
import com.example.model.ScoreboardEntry
import com.example.model.UiState
import com.example.model.UserAccount
import com.example.ui.components.AsyncDrawableImage
import com.example.ui.components.AvatarBadge
import com.example.ui.components.OyaDualBalanceRow
import com.example.ui.components.OyaEmptyStateCard
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.components.oyaGameArtDrawable
import com.example.ui.components.oyaGameIcon
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import com.example.wallet.OyaWalletModule
import java.util.Locale

private enum class GameHubTab {
    PLAY,
    LEADERBOARD
}

@Composable
fun GameHubScreen(
    gameId: String,
    account: UserAccount,
    appConfig: AppConfig,
    publicPlayersState: UiState<List<PlayerProfile>>,
    waitingMatchesState: UiState<List<GameMatch>>,
    scoreboardState: UiState<List<ScoreboardEntry>>,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onNavigateToRewards: () -> Unit,
    onStartPractice: (String) -> Unit,
    onCreateQuickMatch: (gameId: String, gameName: String, stakeTier: ArenaStakeTier) -> Unit,
    onChallengeFriend: (friendOyaId: String, gameId: String, gameName: String, stakeTier: ArenaStakeTier) -> Unit,
    onJoinWaitingMatch: (GameMatch) -> Unit
) {
    BackHandler(onBack = onBack)
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val wallet = remember { OyaWalletModule.service }
    val game = remember(gameId) {
        OyaCatalog.games.firstOrNull { it.id == gameId } ?: OyaCatalog.games.first()
    }
    val gameAccent = Color(game.accentHex)
    val isLive1v1 = !game.comingSoon || appConfig.enabledGameIds.contains(game.id)
    val practiceRecord = remember(game.id) { PracticeStatsStore(context).getRecord(game.id) }
    val artRes = remember(game.id) { oyaGameArtDrawable(game.id) ?: R.drawable.oya_hero_arena_1797523140732 }

    val registeredPlayersCount = (publicPlayersState as? UiState.Success)?.data?.size ?: 0
    val openForGame = (waitingMatchesState as? UiState.Success)?.data
        ?.filter { it.gameId == game.id && it.player1Uid != account.userId }
        .orEmpty()

    var selectedTab by remember(game.id) { mutableStateOf(GameHubTab.PLAY) }
    var showFriendDialog by remember { mutableStateOf(false) }
    var friendInput by remember { mutableStateOf("") }
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogBody by remember { mutableStateOf<String?>(null) }

    if (showFriendDialog) {
        AlertDialog(
            onDismissRequest = { showFriendDialog = false },
            containerColor = OyaCard,
            title = { Text("Challenge a Friend", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isLive1v1) {
                            "Enter your friend's OYA ID for a 3-minute ${game.title} 1v1 match with the same seed."
                        } else {
                            "1v1 multiplayer for ${game.title} is coming soon. Play Solo anytime!"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isLive1v1) {
                        OutlinedTextField(
                            value = friendInput,
                            onValueChange = { friendInput = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(20) },
                            label = { Text("Friend OYA ID") },
                            prefix = { Text("@", color = accents.purple) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (isLive1v1) {
                    Button(
                        onClick = {
                            val target = friendInput.trim()
                            if (target.length >= 3) {
                                showFriendDialog = false
                                onChallengeFriend(target, game.id, game.title, ArenaStakeTiers.FREE)
                            }
                        },
                        enabled = friendInput.trim().length >= 3 && !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground)
                    ) {
                        Text("Send Challenge", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            showFriendDialog = false
                            onStartPractice(game.id)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground)
                    ) {
                        Text("Play Solo", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showFriendDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (infoDialogBody != null) {
        AlertDialog(
            onDismissRequest = {
                infoDialogTitle = null
                infoDialogBody = null
            },
            containerColor = OyaCard,
            title = { Text(infoDialogTitle ?: game.title, color = accents.lime, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = infoDialogBody.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        infoDialogTitle = null
                        infoDialogBody = null
                    }
                ) {
                    Text("Got it", color = accents.lime, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B0F21), Color(0xFF070A16))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Slim Header: Back + Coin & XP chips (nothing covers the hero banner!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("game_hub_back_button")
                ) {
                    Surface(
                        color = Color(0xFF171D36),
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                OyaDualBalanceRow(
                    coins = account.coins,
                    xp = account.xp,
                    onCoinsClick = onNavigateToRewards
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Soft Glow Hero Banner with real game art, clear title & short tagline
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF1A1F3C), gameAccent.copy(alpha = 0.25f), Color(0xFF0D1124))
                                )
                            )
                    ) {
                        AsyncDrawableImage(
                            resId = artRes,
                            contentDescription = "${game.title} banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0x660A0D1C),
                                            Color(0xE80A0D1C)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = gameAccent.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = oyaGameIcon(game.id),
                                            contentDescription = null,
                                            tint = gameAccent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isLive1v1) "1v1 LIVE" else "SOLO",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = gameAccent
                                        )
                                    }
                                }
                                Surface(
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Timer,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "3:00",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            Text(
                                text = game.title,
                                fontSize = 28.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = game.tagline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFD5DDF5),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Segmented [ Play | Leaderboard ] pill switcher (lime active pill)
                item {
                    Surface(
                        color = Color(0xFF141930),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val playSelected = selectedTab == GameHubTab.PLAY
                            Surface(
                                color = if (playSelected) accents.lime else Color.Transparent,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedTab = GameHubTab.PLAY }
                                    .testTag("game_hub_tab_play")
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.SportsEsports,
                                        contentDescription = null,
                                        tint = if (playSelected) Color(0xFF0A0D1C) else Color(0xFFB4BDDD),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Play",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (playSelected) Color(0xFF0A0D1C) else Color(0xFFB4BDDD)
                                    )
                                }
                            }

                            val lbSelected = selectedTab == GameHubTab.LEADERBOARD
                            Surface(
                                color = if (lbSelected) accents.lime else Color.Transparent,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedTab = GameHubTab.LEADERBOARD }
                                    .testTag("game_hub_tab_leaderboard")
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Leaderboard,
                                        contentDescription = null,
                                        tint = if (lbSelected) Color(0xFF0A0D1C) else Color(0xFFB4BDDD),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Leaderboard",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (lbSelected) Color(0xFF0A0D1C) else Color(0xFFB4BDDD)
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedTab == GameHubTab.PLAY) {
                    // Instant Practice Card — tapping Play launches immediately (3:00 fixed timer, NO setup screen)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Practice",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                if (practiceRecord.bestScore > 0) {
                                    Text(
                                        text = "Best ${String.format(Locale.US, "%,d", practiceRecord.bestScore)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = accents.lime
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF1D2444), Color(0xFF141830))
                                        )
                                    )
                                    .padding(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Beat your best",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "Fixed 3 min • No entry fee",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFB5BFE0)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Button(
                                        onClick = { onStartPractice(game.id) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accents.lime,
                                            contentColor = Color(0xFF0A0D1C)
                                        ),
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                                        modifier = Modifier
                                            .heightIn(min = 50.dp)
                                            .testTag("game_hub_practice_play")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Play", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }

                    // Play with Friends soft purple gradient banner
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(26.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF7C3AED), Color(0xFF4C1D95))
                                    )
                                )
                                .clickable { showFriendDialog = true }
                                .padding(18.dp)
                                .testTag("game_hub_play_friends")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.18f),
                                    shape = CircleShape,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Group, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Challenge a friend",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (isLive1v1) "Same seed 1v1 duel by OYA ID" else "Friend duels launching soon",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.86f)
                                    )
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Battle Section (honest player count, bold Prize & Entry numbers, fee details behind info icon)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Battle",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    val presenceText = when {
                                        !isLive1v1 -> "1v1 battles launching soon"
                                        openForGame.isNotEmpty() -> "$registeredPlayersCount players in arena • ${openForGame.size} open"
                                        registeredPlayersCount > 0 -> "$registeredPlayersCount players in arena"
                                        else -> "Ready for a 1v1 duel"
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (isLive1v1) accents.lime else Color(0xFF7B86A8))
                                        )
                                        Text(
                                            text = presenceText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFB5BFE0)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        infoDialogTitle = "Battle Rules & Testing Mode"
                                        infoDialogBody = "Every 1v1 match uses a shared seed and a fixed 3-minute timer. All coins and prizes are virtual (testing mode — no real money). Tap the info icon on any card for its exact pot and arena fee breakdown."
                                    },
                                    modifier = Modifier.testTag("game_hub_battle_info")
                                ) {
                                    Icon(Icons.Rounded.Info, contentDescription = "Battle info", tint = accents.lime)
                                }
                            }

                            // Free 1v1 Card
                            val openFree = openForGame.firstOrNull { it.entryFee <= 0L }
                            BattleTierCard(
                                prizeText = "+50 XP",
                                prizeLabel = "Win reward",
                                entryText = "FREE",
                                accent = accents.lime,
                                buttonLabel = when {
                                    !isLive1v1 -> "Coming Soon"
                                    openFree != null -> "Join 1v1"
                                    else -> "Play"
                                },
                                enabled = isLive1v1 && !isSubmitting,
                                onInfoClick = {
                                    infoDialogTitle = "Free 1v1 Duel"
                                    infoDialogBody = "Zero entry fee. Both players play the same seed for 3 minutes. Winner earns +50 XP, Draw +25 XP, Runner-up +15 XP."
                                },
                                onActionClick = {
                                    if (openFree != null) onJoinWaitingMatch(openFree)
                                    else onCreateQuickMatch(game.id, game.title, ArenaStakeTiers.FREE)
                                },
                                testTag = "game_hub_battle_free"
                            )

                            // Virtual Coin Tiers from isolated wallet module
                            wallet.availableTiers.filter { !it.isFree }.forEach { tier ->
                                val quote = wallet.quoteEntry(tier, account.coins)
                                val openTierMatch = openForGame.firstOrNull { it.entryFee == tier.entryFee }
                                BattleTierCard(
                                    prizeText = "${quote.winnerPrizeCoins} OYA",
                                    prizeLabel = "Prize",
                                    entryText = "${quote.entryCoins} OYA",
                                    accent = accents.gold,
                                    buttonLabel = when {
                                        !isLive1v1 -> "Coming Soon"
                                        !quote.canAfford -> "Need ${quote.shortfallCoins} OYA"
                                        openTierMatch != null -> "Join Duel"
                                        else -> "Play"
                                    },
                                    enabled = isLive1v1 && !isSubmitting && quote.canAfford,
                                    onInfoClick = {
                                        infoDialogTitle = "${tier.label} Breakdown"
                                        infoDialogBody = "Virtual coins only (testing mode).\n\n" +
                                            "• Entry: ${quote.entryCoins} OYA per player\n" +
                                            "• Total pot: ${quote.totalPotCoins} OYA\n" +
                                            "• Winner prize: ${quote.winnerPrizeCoins} OYA\n" +
                                            "• Arena fee: ${quote.arenaFeeCoins} OYA\n\n" +
                                            "Draws and cancelled matches refund your ${quote.entryCoins} OYA entry."
                                    },
                                    onActionClick = {
                                        if (openTierMatch != null) onJoinWaitingMatch(openTierMatch)
                                        else onCreateQuickMatch(game.id, game.title, tier)
                                    },
                                    testTag = "game_hub_battle_${tier.id}"
                                )
                            }
                        }
                    }
                } else {
                    // Per-Game Leaderboard Tab
                    item {
                        when (scoreboardState) {
                            is UiState.Loading -> OyaLoadingCard("Loading ${game.title} rankings...")
                            is UiState.Error -> OyaErrorCard(scoreboardState.message)
                            is UiState.Success -> {
                                val entries = scoreboardState.data.filter { it.scope == "game" && it.scopeKey == game.id }
                                if (entries.isEmpty()) {
                                    OyaEmptyStateCard(
                                        title = "No ${game.title} rankings yet",
                                        subtitle = if (practiceRecord.bestScore > 0) {
                                            "Your local best is ${practiceRecord.bestScore} pts. Ranked 1v1 scores appear here after matches finish."
                                        } else {
                                            "Play 1v1 matches in ${game.title} to climb the leaderboard."
                                        },
                                        accent = gameAccent,
                                        actionLabel = "Play Practice",
                                        onAction = { onStartPractice(game.id) }
                                    )
                                }
                            }
                        }
                    }
                    val entries = (scoreboardState as? UiState.Success)?.data
                        ?.filter { it.scope == "game" && it.scopeKey == game.id }
                        .orEmpty()
                    itemsIndexed(entries, key = { _, e -> e.id }) { idx, entry ->
                        Surface(
                            color = Color(0xFF151B33),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "#${idx + 1}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (idx == 0) accents.gold else accents.lime
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    val entryAvatarId = OyaCatalog.avatars[
                                        kotlin.math.abs(entry.userId.hashCode()) % OyaCatalog.avatars.size
                                    ].id
                                    AvatarBadge(avatarId = entryAvatarId, size = 38.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("@${entry.oyaId}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("LVL ${entry.level}", style = MaterialTheme.typography.labelSmall, color = accents.lime)
                                    }
                                }
                                Text(
                                    text = "${String.format(Locale.US, "%,d", entry.score)} PTS",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accents.gold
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
private fun BattleTierCard(
    prizeText: String,
    prizeLabel: String,
    entryText: String,
    accent: Color,
    buttonLabel: String,
    enabled: Boolean,
    onInfoClick: () -> Unit,
    onActionClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF19203C), Color(0xFF11162B))
                )
            )
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MonetizationOn,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = prizeText,
                        fontSize = 22.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$prizeLabel • Entry ",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFAAB4D4)
                    )
                    Text(
                        text = entryText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }

            IconButton(
                onClick = onInfoClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Pot and arena fee details",
                    tint = Color(0xFF9BA6C8),
                    modifier = Modifier.size(20.dp)
                )
            }

            Button(
                onClick = onActionClick,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color(0xFF0A0D1C),
                    disabledContainerColor = OyaCardElevated,
                    disabledContentColor = Color(0xFF8C96B8)
                ),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(testTag)
            ) {
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }
    }
}
