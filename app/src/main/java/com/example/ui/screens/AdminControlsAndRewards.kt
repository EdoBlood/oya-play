package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppConfig
import com.example.model.OyaCatalog
import com.example.model.RewardsConfig
import com.example.model.Tournament
import com.example.model.UiState
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard

private val ADMIN_TAG_OPTIONS = listOf("1v1 LIVE", "SOLO", "NEW", "HOT")

@Composable
fun AdminHomeControlsTabContent(
    appConfig: AppConfig,
    tournamentsState: UiState<List<Tournament>>,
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
    ) -> Unit
) {
    val accents = LocalOyaColors.current
    val allGamesById = remember { OyaCatalog.games.associateBy { it.id } }

    var maintenanceMode by remember(appConfig.maintenanceMode) { mutableStateOf(appConfig.maintenanceMode) }
    var maintenanceMessage by remember(appConfig.maintenanceMessage) { mutableStateOf(appConfig.maintenanceMessage) }
    var announcementActive by remember(appConfig.announcementActive) { mutableStateOf(appConfig.announcementActive) }
    var announcementText by remember(appConfig.announcementText) { mutableStateOf(appConfig.announcementText) }
    var featuredTournamentId by remember(appConfig.featuredTournamentId) { mutableStateOf(appConfig.featuredTournamentId) }
    var featuredGameId by remember(appConfig.featuredGameId) { mutableStateOf(appConfig.featuredGameId) }

    val enabledIds = remember(appConfig.enabledGameIds) {
        mutableStateListOf<String>().apply {
            val initial = appConfig.enabledGameIds.ifEmpty { OyaCatalog.games.map { it.id } }
            addAll(initial)
        }
    }
    val orderedGameIds = remember(appConfig.gameOrder) {
        mutableStateListOf<String>().apply {
            val valid = appConfig.gameOrder.filter { allGamesById.containsKey(it) }
            addAll(valid)
            OyaCatalog.games.map { it.id }.forEach { id ->
                if (!contains(id)) add(id)
            }
        }
    }
    val gameTags = remember(appConfig.gameTags) {
        mutableStateMapOf<String, String>().apply {
            OyaCatalog.games.forEach { g ->
                put(g.id, appConfig.gameTags[g.id].orEmpty().ifBlank { if (g.comingSoon) "SOLO" else "1v1 LIVE" })
            }
        }
    }

    val tournaments = (tournamentsState as? UiState.Success)?.data.orEmpty()
        .filter { it.status == "active" || it.status == "upcoming" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Maintenance Mode Switch
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = if (maintenanceMode) accents.coral else accents.border,
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.Construction,
                                contentDescription = null,
                                tint = if (maintenanceMode) accents.coral else accents.muted
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Maintenance Mode", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text(
                                    text = if (maintenanceMode) "New matches paused" else "Arena open normally",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (maintenanceMode) accents.coral else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = maintenanceMode,
                            onCheckedChange = { maintenanceMode = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = accents.coral
                            ),
                            modifier = Modifier.testTag("admin_maintenance_switch")
                        )
                    }
                    OutlinedTextField(
                        value = maintenanceMessage,
                        onValueChange = { maintenanceMessage = it.take(240) },
                        label = { Text("Maintenance notice shown to players") },
                        singleLine = false,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Live Announcement Banner
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Campaign, contentDescription = null, tint = accents.lime)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Live Announcement Banner", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                        Switch(
                            checked = announcementActive,
                            onCheckedChange = { announcementActive = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OyaBackground,
                                checkedTrackColor = accents.lime
                            ),
                            modifier = Modifier.testTag("admin_announcement_switch")
                        )
                    }
                    OutlinedTextField(
                        value = announcementText,
                        onValueChange = { announcementText = it.take(240) },
                        label = { Text("Banner text on Home screen") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("admin_announcement_input")
                    )
                }
            }
        }

        // Featured Hero Tournament
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Pinned Hero Tournament", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = featuredTournamentId.isBlank(),
                            onClick = { featuredTournamentId = "" },
                            label = { Text("Auto / None") }
                        )
                        tournaments.forEach { t ->
                            FilterChip(
                                selected = featuredTournamentId == t.id,
                                onClick = { featuredTournamentId = t.id },
                                label = { Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accents.purple,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        // Locked Timer Reminder
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Global Match Duration: 3:00 (180s)", style = MaterialTheme.typography.titleSmall, color = accents.lime)
                    Text(
                        "Locked across every game in Practice, 1v1, and Tournaments.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Games Order, Toggle, Featured, Tags
        itemsIndexed(orderedGameIds, key = { _, id -> id }) { idx, gameId ->
            val game = allGamesById[gameId] ?: return@itemsIndexed
            val isEnabled = enabledIds.contains(gameId)
            val isFeatured = featuredGameId == gameId
            val currentTag = gameTags[gameId].orEmpty()

            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, if (isFeatured) accents.gold else accents.border, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${idx + 1}. ${game.title}", style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(
                                text = if (isFeatured) "Featured fallback on Home" else game.genre,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isFeatured) accents.gold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    val prev = orderedGameIds[idx - 1]
                                    orderedGameIds[idx - 1] = gameId
                                    orderedGameIds[idx] = prev
                                }
                            },
                            enabled = idx > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move ${game.title} up")
                        }
                        IconButton(
                            onClick = {
                                if (idx < orderedGameIds.lastIndex) {
                                    val next = orderedGameIds[idx + 1]
                                    orderedGameIds[idx + 1] = gameId
                                    orderedGameIds[idx] = next
                                }
                            },
                            enabled = idx < orderedGameIds.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move ${game.title} down")
                        }
                        IconButton(onClick = { featuredGameId = gameId }) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = "Feature ${game.title}",
                                tint = if (isFeatured) accents.gold else accents.muted
                            )
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked ->
                                if (checked && !enabledIds.contains(gameId)) enabledIds.add(gameId)
                                else if (!checked) enabledIds.remove(gameId)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OyaBackground,
                                checkedTrackColor = accents.lime
                            )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ADMIN_TAG_OPTIONS.forEach { tag ->
                            FilterChip(
                                selected = currentTag.equals(tag, ignoreCase = true),
                                onClick = { gameTags[gameId] = tag },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accents.purple,
                                    selectedLabelColor = Color.White,
                                    containerColor = OyaBackground
                                )
                            )
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    val orderedEnabled = orderedGameIds.filter { enabledIds.contains(it) }
                    onSavePlatformControls(
                        orderedEnabled,
                        featuredGameId,
                        featuredTournamentId,
                        announcementText,
                        announcementActive,
                        orderedGameIds.toList(),
                        gameTags.toMap(),
                        maintenanceMode,
                        maintenanceMessage
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_save_home_controls_button")
            ) {
                Text("SAVE HOME & PLATFORM CONTROLS", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun AdminRewardsTabContent(
    rewardsConfig: RewardsConfig,
    onSaveRewardsConfig: (xpTarget: Long, offersCount: Long, offerTitle: String, offerNotes: String, questTitle: String) -> Unit
) {
    val accents = LocalOyaColors.current
    var offersCountText by remember(rewardsConfig.offersCount) { mutableStateOf(rewardsConfig.offersCount.toString()) }
    var offerTitle by remember(rewardsConfig.offerTitle) { mutableStateOf(rewardsConfig.offerTitle) }
    var offerNotes by remember(rewardsConfig.offerNotes) { mutableStateOf(rewardsConfig.offerNotes) }
    var xpTargetText by remember(rewardsConfig.xpTarget) { mutableStateOf(rewardsConfig.xpTarget.toString()) }
    var questTitle by remember(rewardsConfig.questTitle) {
        mutableStateOf(rewardsConfig.questTitle.ifBlank { "Daily Arena Quests" })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = accents.gold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Offers & Quests Editor", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Text(
                        "Updates the Offers badge, promo details, and Quests header shown live on the Home screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = offersCountText,
                            onValueChange = { offersCountText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Bonus Offers") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_rewards_offers_count")
                        )
                        OutlinedTextField(
                            value = xpTargetText,
                            onValueChange = { xpTargetText = it.filter(Char::isDigit).take(4) },
                            label = { Text("XP Target") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_rewards_xp_target")
                        )
                    }
                    OutlinedTextField(
                        value = questTitle,
                        onValueChange = { questTitle = it.take(80) },
                        label = { Text("Quests Section Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = offerTitle,
                        onValueChange = { offerTitle = it.take(100) },
                        label = { Text("Featured Offer Headline") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_rewards_offer_title")
                    )
                    OutlinedTextField(
                        value = offerNotes,
                        onValueChange = { offerNotes = it.take(300) },
                        label = { Text("Offer Details / Notes") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val xp = (xpTargetText.toLongOrNull() ?: 500L).coerceIn(100L, 5000L)
                            val count = (offersCountText.toLongOrNull() ?: 0L).coerceIn(0L, 99L)
                            onSaveRewardsConfig(xp, count, offerTitle, offerNotes, questTitle)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("admin_save_rewards_button")
                    ) {
                        Text("SAVE OFFERS & QUESTS", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminCoinAdjustDialog(
    oyaId: String,
    currentBalance: Long,
    onDismiss: () -> Unit,
    onConfirm: (deltaCoins: Long, reason: String) -> Unit
) {
    val accents = LocalOyaColors.current
    var isAdd by remember { mutableStateOf(true) }
    var amountText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }

    val parsedAmount = amountText.toLongOrNull() ?: 0L
    val delta = if (isAdd) parsedAmount else -parsedAmount
    val previewBalance = currentBalance + delta
    val isValid = parsedAmount in 1L..100_000L && previewBalance >= 0L && reason.trim().length >= 3

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OyaCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = accents.gold)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Coins • @$oyaId")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current balance: $currentBalance OYA",
                    style = MaterialTheme.typography.titleSmall,
                    color = accents.gold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isAdd,
                        onClick = { isAdd = true },
                        label = { Text("+ Add") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.lime,
                            selectedLabelColor = OyaBackground
                        )
                    )
                    FilterChip(
                        selected = !isAdd,
                        onClick = { isAdd = false },
                        label = { Text("− Deduct") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.coral,
                            selectedLabelColor = Color.White
                        )
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit).take(6) },
                    label = { Text("Amount (1 - 100,000)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_coin_amount_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(100) },
                    label = { Text("Reason (min 3 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_coin_reason_input")
                )
                if (parsedAmount > 0L) {
                    Text(
                        text = if (previewBalance >= 0L) {
                            "New balance: $previewBalance OYA"
                        } else {
                            "Insufficient balance for this deduction."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (previewBalance >= 0L) accents.lime else accents.coral
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(delta, reason.trim()) },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isAdd) accents.lime else accents.coral,
                    contentColor = if (isAdd) OyaBackground else Color.White
                ),
                modifier = Modifier.testTag("admin_coin_confirm_button")
            ) {
                Text(if (isAdd) "Add Coins" else "Deduct Coins")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
