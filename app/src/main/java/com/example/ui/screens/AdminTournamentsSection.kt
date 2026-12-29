package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.OyaCatalog
import com.example.model.Tournament
import com.example.model.TournamentEntry
import com.example.model.TournamentPotMath
import com.example.ui.components.AvatarBadge
import com.example.ui.components.oyaGameArtDrawable
import com.example.ui.theme.OyaBorder
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaGold
import com.example.ui.theme.OyaLime
import com.example.ui.theme.OyaTextMuted as OyaMuted
import com.example.ui.theme.OyaPurple
import com.example.ui.theme.OyaCardElevated as OyaSurface
import com.example.ui.theme.OyaTextPrimary as OyaWhite
import kotlinx.coroutines.flow.Flow

@Composable
fun AdminTournamentsSection(
    tournaments: List<Tournament>,
    observeEntries: (String) -> Flow<List<TournamentEntry>>,
    onCreate: (
        name: String,
        gameId: String,
        gameName: String,
        prize: String,
        maxPlayers: Long,
        startMillis: Long,
        endMillis: Long,
        entryFee: Long,
        bonusPoolCoins: Long,
        platformFeePercent: Long,
        practiceAllowed: Boolean,
        rules: String,
        bannerUrl: String,
        featured: Boolean,
        status: String
    ) -> Unit,
    onUpdate: (
        tournamentId: String,
        name: String,
        gameId: String,
        gameName: String,
        prize: String,
        maxPlayers: Long,
        status: String,
        startMillis: Long,
        endMillis: Long,
        entryFee: Long,
        bonusPoolCoins: Long,
        platformFeePercent: Long,
        practiceAllowed: Boolean,
        rules: String,
        bannerUrl: String,
        featured: Boolean
    ) -> Unit,
    onSetStatus: (Tournament, String) -> Unit,
    onToggleFeatured: (Tournament, Boolean) -> Unit,
    onEndAndSettle: (Tournament, Boolean) -> Unit,
    onCancel: (Tournament) -> Unit,
    onDelete: (Tournament) -> Unit
) {
    var filter by remember { mutableStateOf("all") }
    var editingTournament by remember { mutableStateOf<Tournament?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var duplicateSource by remember { mutableStateOf<Tournament?>(null) }
    var entriesTarget by remember { mutableStateOf<Tournament?>(null) }
    var deleteConfirm by remember { mutableStateOf<Tournament?>(null) }

    val filtered = remember(tournaments, filter) {
        if (filter == "all") tournaments
        else tournaments.filter { TournamentPotMath.effectiveStatus(it) == filter }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Tournaments Manager",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = OyaWhite
                )
                Text(
                    text = "${tournaments.size} total • ${tournaments.count { TournamentPotMath.effectiveStatus(it) == "active" }} live",
                    style = MaterialTheme.typography.labelSmall,
                    color = OyaMuted
                )
            }
            Button(
                onClick = { showCreateDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = OyaLime, contentColor = Color(0xFF0A0F1D)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("admin_create_tournament_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Cup", fontWeight = FontWeight.ExtraBold)
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "all" to "All",
                "active" to "Live",
                "upcoming" to "Upcoming",
                "completed" to "Ended",
                "cancelled" to "Cancelled"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = filter == key,
                    onClick = { filter = key },
                    label = { Text(label, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OyaPurple,
                        selectedLabelColor = OyaWhite,
                        containerColor = OyaCard,
                        labelColor = OyaMuted
                    )
                )
            }
        }

        if (filtered.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = OyaCard,
                border = BorderStroke(1.dp, OyaBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No tournaments match this filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OyaMuted,
                    modifier = Modifier.padding(20.dp)
                )
            }
        } else {
            filtered.forEach { t ->
                AdminTournamentCard(
                    tournament = t,
                    onEdit = { editingTournament = t },
                    onStartNow = { onSetStatus(t, "active") },
                    onToggleFeatured = { onToggleFeatured(t, !t.featured) },
                    onOpenEntries = { entriesTarget = t },
                    onDuplicate = { duplicateSource = t },
                    onCancel = { onCancel(t) },
                    onDelete = { deleteConfirm = t }
                )
            }
        }
    }

    if (showCreateDialog || duplicateSource != null) {
        AdminTournamentEditorDialog(
            existing = null,
            seedFrom = duplicateSource,
            onDismiss = {
                showCreateDialog = false
                duplicateSource = null
            },
            onSave = { data ->
                onCreate(
                    data.name, data.gameId, data.gameName, data.prize, data.maxPlayers,
                    data.startMillis, data.endMillis, data.entryFee, data.bonusPoolCoins,
                    data.platformFeePercent, data.practiceAllowed, data.rules, data.bannerUrl,
                    data.featured, data.status
                )
                showCreateDialog = false
                duplicateSource = null
            }
        )
    }

    editingTournament?.let { t ->
        AdminTournamentEditorDialog(
            existing = t,
            seedFrom = null,
            onDismiss = { editingTournament = null },
            onSave = { data ->
                onUpdate(
                    t.id, data.name, data.gameId, data.gameName, data.prize, data.maxPlayers,
                    data.status, data.startMillis, data.endMillis, data.entryFee, data.bonusPoolCoins,
                    data.platformFeePercent, data.practiceAllowed, data.rules, data.bannerUrl,
                    data.featured
                )
                editingTournament = null
            }
        )
    }

    entriesTarget?.let { t ->
        val entriesFlow = remember(t.id) { observeEntries(t.id) }
        val entries by entriesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        AdminTournamentEntriesDialog(
            tournament = t,
            entries = entries,
            onSettleWithPrizes = {
                onEndAndSettle(t, true)
                entriesTarget = null
            },
            onEndNoPayout = {
                onEndAndSettle(t, false)
                entriesTarget = null
            },
            onDismiss = { entriesTarget = null }
        )
    }

    deleteConfirm?.let { t ->
        AlertDialog(
            onDismissRequest = { deleteConfirm = null },
            containerColor = OyaCard,
            title = { Text("Delete Tournament?", color = OyaWhite, fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${t.name}\"? This cannot be undone.", color = OyaMuted) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(t)
                    deleteConfirm = null
                }) {
                    Text("Delete", color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = null }) {
                    Text("Cancel", color = OyaMuted)
                }
            }
        )
    }
}

@Composable
private fun AdminTournamentCard(
    tournament: Tournament,
    onEdit: () -> Unit,
    onStartNow: () -> Unit,
    onToggleFeatured: () -> Unit,
    onOpenEntries: () -> Unit,
    onDuplicate: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val effStatus = TournamentPotMath.effectiveStatus(tournament)
    val badgeColor = when (effStatus) {
        "active" -> OyaLime
        "upcoming" -> Color(0xFFA78BFA)
        "completed" -> OyaGold
        else -> Color(0xFFFF6B6B)
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = OyaCard,
        border = BorderStroke(
            width = if (tournament.featured) 1.5.dp else 1.dp,
            color = if (tournament.featured) OyaLime.copy(alpha = 0.6f) else OyaBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    painter = painterResource(id = oyaGameArtDrawable(tournament.gameId) ?: com.example.R.drawable.oya_hero_arena_1797523140732),
                    contentDescription = tournament.gameName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tournament.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = OyaWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(shape = RoundedCornerShape(999.dp), color = badgeColor.copy(alpha = 0.18f)) {
                            Text(
                                text = effStatus.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${tournament.gameName} • ${tournament.playerCount}/${tournament.maxPlayers} players",
                        style = MaterialTheme.typography.labelSmall,
                        color = OyaMuted
                    )
                    Text(
                        text = "Entry: ${if (tournament.entryFee <= 0L) "Free" else "${tournament.entryFee} OYA"} • Pot: ${TournamentPotMath.formatPotRangeCompact(tournament)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = OyaGold
                    )
                }
                IconButton(onClick = onToggleFeatured) {
                    Icon(
                        imageVector = if (tournament.featured) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "Feature on Home",
                        tint = if (tournament.featured) OyaLime else OyaMuted
                    )
                }
            }

            if (tournament.winnerOyaId.isNotBlank()) {
                Text(
                    text = "Winner: @${tournament.winnerOyaId}" +
                        if (tournament.winnerPrizeCoins > 0L) " • Paid ${tournament.winnerPrizeCoins} OYA" else "",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = OyaLime
                )
            }

            // Quick Actions Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
                OutlinedButton(onClick = onOpenEntries, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp), tint = OyaGold)
                    Spacer(Modifier.width(4.dp))
                    Text("Standings / Settle", color = OyaWhite)
                }
                if (effStatus == "upcoming") {
                    Button(
                        onClick = onStartNow,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OyaLime, contentColor = Color(0xFF0A0F1D))
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Start Now", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(onClick = onDuplicate, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Duplicate")
                }
                if (effStatus in listOf("upcoming", "active")) {
                    TextButton(onClick = onCancel) {
                        Text("Cancel", color = Color(0xFFFFB830))
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFFF6B6B))
                }
            }
        }
    }
}

private data class TournamentFormData(
    val name: String,
    val gameId: String,
    val gameName: String,
    val prize: String,
    val maxPlayers: Long,
    val status: String,
    val startMillis: Long,
    val endMillis: Long,
    val entryFee: Long,
    val bonusPoolCoins: Long,
    val platformFeePercent: Long,
    val practiceAllowed: Boolean,
    val rules: String,
    val bannerUrl: String,
    val featured: Boolean
)

@Composable
private fun AdminTournamentEditorDialog(
    existing: Tournament?,
    seedFrom: Tournament?,
    onDismiss: () -> Unit,
    onSave: (TournamentFormData) -> Unit
) {
    val base = existing ?: seedFrom
    val now = remember { System.currentTimeMillis() }

    var name by remember { mutableStateOf(if (existing != null) existing.name else seedFrom?.name?.let { "$it Copy" } ?: "") }
    var selectedGameId by remember { mutableStateOf(base?.gameId?.ifBlank { OyaCatalog.games.first().id } ?: OyaCatalog.games.first().id) }
    var prize by remember { mutableStateOf(base?.prizeDescription ?: "OYA Coin Pot + Champion Crown") }
    var entryFeeStr by remember { mutableStateOf((base?.entryFee ?: 0L).toString()) }
    var bonusPoolStr by remember { mutableStateOf((base?.bonusPoolCoins ?: 0L).toString()) }
    var feePctStr by remember { mutableStateOf((base?.platformFeePercent ?: 10L).toString()) }
    var maxPlayersStr by remember { mutableStateOf((base?.maxPlayers ?: 32L).toString()) }
    var status by remember { mutableStateOf(existing?.status ?: "active") }
    var startOffsetHours by remember { mutableLongStateOf(0L) }
    var durationHours by remember {
        val diffHrs = if (existing != null && existing.endTimeMillis > existing.startTimeMillis) {
            ((existing.endTimeMillis - existing.startTimeMillis) / 3_600_000L).coerceAtLeast(1L)
        } else 24L
        mutableLongStateOf(diffHrs)
    }
    var rules by remember { mutableStateOf(base?.rules ?: "") }
    var bannerUrl by remember { mutableStateOf(base?.bannerUrl ?: "") }
    var featured by remember { mutableStateOf(existing?.featured ?: false) }
    var practiceAllowed by remember { mutableStateOf(base?.practiceAllowed ?: true) }

    val selectedGame = OyaCatalog.games.firstOrNull { it.id == selectedGameId } ?: OyaCatalog.games.first()
    val parsedEntry = entryFeeStr.toLongOrNull()?.coerceIn(0L, 10_000L) ?: 0L
    val parsedBonus = bonusPoolStr.toLongOrNull()?.coerceIn(0L, 1_000_000L) ?: 0L
    val parsedFee = feePctStr.toLongOrNull()?.coerceIn(0L, 30L) ?: 10L
    val parsedMax = maxPlayersStr.toLongOrNull()?.coerceIn(2L, 1000L) ?: 32L
    val estMaxPot = TournamentPotMath.netPoolCoins(parsedEntry.toInt(), parsedMax.toInt(), parsedBonus.toInt(), parsedFee.toInt())

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = OyaCard,
            border = BorderStroke(1.dp, OyaBorder),
            modifier = Modifier
                .fillMaxWidth()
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
                    Text(
                        text = if (existing != null) "Edit Tournament" else "Create Tournament",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        color = OyaWhite
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = OyaMuted)
                    }
                }
                HorizontalDivider(color = OyaBorder)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Tournament Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Select Game (All 10)", style = MaterialTheme.typography.labelMedium, color = OyaMuted)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OyaCatalog.games.forEach { game ->
                            FilterChip(
                                selected = selectedGameId == game.id,
                                onClick = { selectedGameId = game.id },
                                label = { Text(game.title) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OyaPurple,
                                    selectedLabelColor = OyaWhite,
                                    containerColor = OyaSurface,
                                    labelColor = OyaMuted
                                )
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = entryFeeStr,
                            onValueChange = { entryFeeStr = it.filter(Char::isDigit) },
                            label = { Text("Entry (OYA)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxPlayersStr,
                            onValueChange = { maxPlayersStr = it.filter(Char::isDigit) },
                            label = { Text("Max Players") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = bonusPoolStr,
                            onValueChange = { bonusPoolStr = it.filter(Char::isDigit) },
                            label = { Text("Bonus Pot") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = feePctStr,
                            onValueChange = { feePctStr = it.filter(Char::isDigit) },
                            label = { Text("Fee % (0-30)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Live pot estimate preview
                    Surface(shape = RoundedCornerShape(12.dp), color = OyaSurface, border = BorderStroke(1.dp, OyaBorder)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Projected Max Pot", style = MaterialTheme.typography.labelMedium, color = OyaMuted)
                            Text(
                                text = "${TournamentPotMath.formatCoinsCompact(estMaxPot)} OYA",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                color = OyaGold
                            )
                        }
                    }

                    Text("Status", style = MaterialTheme.typography.labelMedium, color = OyaMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("active", "upcoming", "completed", "cancelled").forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.replaceFirstChar(Char::uppercase)) }
                            )
                        }
                    }

                    if (existing == null) {
                        Text("Start Delay", style = MaterialTheme.typography.labelMedium, color = OyaMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0L to "Now", 1L to "+1h", 6L to "+6h", 24L to "+24h").forEach { (hrs, lbl) ->
                                FilterChip(
                                    selected = startOffsetHours == hrs,
                                    onClick = {
                                        startOffsetHours = hrs
                                        if (hrs > 0L) status = "upcoming"
                                    },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                    }

                    Text("Duration", style = MaterialTheme.typography.labelMedium, color = OyaMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(2L to "2h", 12L to "12h", 24L to "1d", 72L to "3d", 168L to "7d").forEach { (hrs, lbl) ->
                            FilterChip(
                                selected = durationHours == hrs,
                                onClick = { durationHours = hrs },
                                label = { Text(lbl) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = prize,
                        onValueChange = { prize = it },
                        label = { Text("Prize Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rules,
                        onValueChange = { rules = it },
                        label = { Text("Rules (optional)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bannerUrl,
                        onValueChange = { bannerUrl = it },
                        label = { Text("Banner URL (optional https://)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Feature on Home Screen", color = OyaWhite, fontWeight = FontWeight.SemiBold)
                        Switch(checked = featured, onCheckedChange = { featured = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Allow Free Practice", color = OyaWhite, fontWeight = FontWeight.SemiBold)
                        Switch(checked = practiceAllowed, onCheckedChange = { practiceAllowed = it })
                    }
                }

                HorizontalDivider(color = OyaBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = OyaMuted)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = name.trim().length >= 3,
                        colors = ButtonDefaults.buttonColors(containerColor = OyaLime, contentColor = Color(0xFF0A0F1D)),
                        onClick = {
                            val startMs = existing?.startTimeMillis?.takeIf { it > 0L }
                                ?: (now + startOffsetHours * 3_600_000L)
                            val endMs = startMs + durationHours * 3_600_000L
                            onSave(
                                TournamentFormData(
                                    name = name.trim(),
                                    gameId = selectedGame.id,
                                    gameName = selectedGame.title,
                                    prize = prize.trim().ifBlank { "OYA Coin Pot" },
                                    maxPlayers = parsedMax,
                                    status = status,
                                    startMillis = startMs,
                                    endMillis = endMs,
                                    entryFee = parsedEntry,
                                    bonusPoolCoins = parsedBonus,
                                    platformFeePercent = parsedFee,
                                    practiceAllowed = practiceAllowed,
                                    rules = rules.trim(),
                                    bannerUrl = bannerUrl.trim(),
                                    featured = featured
                                )
                            )
                        }
                    ) {
                        Text(if (existing != null) "Save Changes" else "Create Cup", fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminTournamentEntriesDialog(
    tournament: Tournament,
    entries: List<TournamentEntry>,
    onSettleWithPrizes: () -> Unit,
    onEndNoPayout: () -> Unit,
    onDismiss: () -> Unit
) {
    val netPot = TournamentPotMath.currentPotCoins(tournament)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = OyaCard,
            border = BorderStroke(1.dp, OyaBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tournament.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = OyaWhite
                        )
                        Text(
                            text = "${entries.size} entries • Net pot: $netPot OYA" +
                                if (tournament.payoutDone) " • PAID" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tournament.payoutDone) OyaLime else OyaGold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = OyaMuted)
                    }
                }
                HorizontalDivider(color = OyaBorder)

                if (entries.isEmpty()) {
                    Text(
                        text = "No players have joined this tournament yet.",
                        color = OyaMuted,
                        modifier = Modifier.padding(24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(entries, key = { _, e -> e.userId }) { idx, e ->
                            val prize = TournamentPotMath.prizeForRank(idx + 1, tournament)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(OyaSurface)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                    color = if (idx == 0) OyaGold else OyaMuted
                                )
                                AvatarBadge(avatarId = e.avatarId, size = 34.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("@${e.oyaId}", color = OyaWhite, fontWeight = FontWeight.Bold)
                                    Text("${e.score} pts • ${e.playsCount} run(s)", style = MaterialTheme.typography.labelSmall, color = OyaMuted)
                                }
                                if (prize > 0) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = OyaGold, modifier = Modifier.size(15.dp))
                                        Text("$prize", color = OyaGold, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = OyaBorder)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!tournament.payoutDone && netPot > 0 && entries.isNotEmpty()) {
                        Button(
                            onClick = onSettleWithPrizes,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = OyaLime, contentColor = Color(0xFF0A0F1D))
                        ) {
                            Text("End & Pay Winners ($netPot OYA)", fontWeight = FontWeight.Black)
                        }
                    }
                    OutlinedButton(
                        onClick = onEndNoPayout,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mark Ended (No Payout)", color = OyaWhite)
                    }
                }
            }
        }
    }
}
