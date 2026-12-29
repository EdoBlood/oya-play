package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Verified
import com.example.BuildConfig
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppConfig
import com.example.model.GameMatch
import com.example.model.PlayerProfile
import com.example.model.Tournament
import com.example.model.TournamentPotMath
import com.example.model.UiState
import com.example.model.UserAccount
import com.example.ui.components.OyaEmptyStateCard
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated

@Composable
fun AdminOverviewTabContent(
    appConfig: AppConfig,
    playersState: UiState<List<PlayerProfile>>,
    adminUsersState: UiState<List<UserAccount>>,
    adminMatchesState: UiState<List<GameMatch>>,
    tournamentsState: UiState<List<Tournament>> = UiState.Loading,
    onOpenUsersFlagged: () -> Unit,
    onOpenMatchesFlagged: () -> Unit,
    onOpenHomeControls: () -> Unit,
    onOpenTournaments: () -> Unit = {},
    onQuickBroadcast: (text: String, active: Boolean) -> Unit = { _, _ -> },
    onPublishUpdate: (
        latestVersionCode: Long,
        latestVersionName: String,
        title: String,
        notes: String,
        required: Boolean,
        updateUrl: String,
        bumpContentRevision: Boolean
    ) -> Unit = { _, _, _, _, _, _, _ -> }
) {
    val accents = LocalOyaColors.current
    val users = (adminUsersState as? UiState.Success)?.data.orEmpty()
    val players = (playersState as? UiState.Success)?.data.orEmpty()
    val matches = (adminMatchesState as? UiState.Success)?.data.orEmpty()
    val tournaments = (tournamentsState as? UiState.Success)?.data.orEmpty()

    val dayAgoMs = remember { System.currentTimeMillis() - 24L * 60L * 60L * 1000L }
    val totalPlayers = if (users.isNotEmpty()) users.size else players.size
    val active24h = remember(users, dayAgoMs) {
        users.count { (it.updatedAt?.toDate()?.time ?: 0L) >= dayAgoMs }
    }
    val liveMatches = remember(matches) {
        matches.count { it.status in setOf("waiting", "ready_check", "countdown", "in_progress", "uploading") }
    }
    val completedMatches = remember(matches) {
        matches.count { it.status == "completed" }
    }
    val flaggedPlayers = remember(players) {
        players.count { it.flaggedForReview }
    }
    val flaggedMatches = remember(matches) {
        matches.count { it.replayStatus == "flagged" }
    }
    val totalArenaFees = remember(matches) {
        matches
            .filter { it.status == "completed" && it.player1Paid && it.player2Paid && it.platformFee > 0L }
            .sumOf { it.platformFee }
    }
    val liveTournaments = remember(tournaments) {
        tournaments.count { TournamentPotMath.effectiveStatus(it) == "active" }
    }
    val upcomingTournaments = remember(tournaments) {
        tournaments.count { TournamentPotMath.effectiveStatus(it) == "upcoming" }
    }
    val endedTournaments = remember(tournaments) {
        tournaments.count { TournamentPotMath.effectiveStatus(it) == "ended" }
    }
    val totalCupEntrants = remember(tournaments) {
        tournaments.sumOf { it.playerCount }
    }
    val totalPrizePool = remember(tournaments) {
        tournaments.sumOf {
            TournamentPotMath.currentPotCoins(it).toLong()
        }
    }
    var broadcastDraft by remember(appConfig.announcementText) {
        mutableStateOf(appConfig.announcementText)
    }
    var broadcastActiveDraft by remember(appConfig.announcementActive) {
        mutableStateOf(appConfig.announcementActive)
    }
    var updateVersionCodeDraft by remember(appConfig.latestVersionCode) {
        mutableStateOf(
            (if (appConfig.latestVersionCode > 0L) appConfig.latestVersionCode else BuildConfig.VERSION_CODE.toLong()).toString()
        )
    }
    var updateVersionNameDraft by remember(appConfig.latestVersionName) {
        mutableStateOf(appConfig.latestVersionName.ifBlank { BuildConfig.VERSION_NAME })
    }
    var updateTitleDraft by remember(appConfig.updateTitle) {
        mutableStateOf(appConfig.updateTitle)
    }
    var updateNotesDraft by remember(appConfig.updateNotes) {
        mutableStateOf(appConfig.updateNotes)
    }
    var updateUrlDraft by remember(appConfig.updateUrl) {
        mutableStateOf(appConfig.updateUrl)
    }
    var updateRequiredDraft by remember(appConfig.updateRequired) {
        mutableStateOf(appConfig.updateRequired)
    }
    var bumpRevisionDraft by remember { mutableStateOf(true) }
    var updateUrlError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (appConfig.maintenanceMode) {
            item {
                Surface(
                    color = accents.coral.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accents.coral.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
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
                                Icons.Rounded.Construction,
                                contentDescription = "Maintenance mode active",
                                tint = accents.coral
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "MAINTENANCE MODE ON",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accents.coral
                                )
                                Text(
                                    text = appConfig.maintenanceMessage.ifBlank { "New matches are paused." },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(onClick = onOpenHomeControls) {
                            Text("Manage", color = accents.lime)
                        }
                    }
                }
            }
        }

        if (adminMatchesState is UiState.Loading && adminUsersState is UiState.Loading) {
            item { OyaLoadingCard("Loading live arena metrics...") }
        }
        if (adminMatchesState is UiState.Error) {
            item { OyaErrorCard("Matches: ${adminMatchesState.message}") }
        }
        if (adminUsersState is UiState.Error) {
            item { OyaErrorCard("Users: ${adminUsersState.message}") }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminKpiCard(
                    title = "Total Players",
                    value = "$totalPlayers",
                    subtitle = "Registered accounts",
                    icon = Icons.Rounded.Groups,
                    accent = accents.lime,
                    modifier = Modifier.weight(1f)
                )
                AdminKpiCard(
                    title = "Active (24h)",
                    value = "$active24h",
                    subtitle = "Recent updates",
                    icon = Icons.Rounded.CheckCircle,
                    accent = accents.gold,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminKpiCard(
                    title = "Live / Open",
                    value = "$liveMatches",
                    subtitle = "Active 1v1 rooms",
                    icon = Icons.Rounded.SportsEsports,
                    accent = accents.purple,
                    modifier = Modifier.weight(1f)
                )
                AdminKpiCard(
                    title = "Completed",
                    value = "$completedMatches",
                    subtitle = "Finished matches",
                    icon = Icons.Rounded.Verified,
                    accent = accents.lime,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminKpiCard(
                    title = "Flagged Users",
                    value = "$flaggedPlayers",
                    subtitle = "Pending review",
                    icon = Icons.Rounded.Flag,
                    accent = if (flaggedPlayers > 0) accents.coral else accents.muted,
                    modifier = Modifier.weight(1f)
                )
                AdminKpiCard(
                    title = "Arena Fees",
                    value = "$totalArenaFees",
                    subtitle = "Virtual coins kept",
                    icon = Icons.Rounded.MonetizationOn,
                    accent = accents.gold,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Anti-Cheat Review Queue",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "$flaggedPlayers flagged accounts • $flaggedMatches flagged matches",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenUsersFlagged,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_overview_review_users")
                        ) {
                            Text("Review Users", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = onOpenMatchesFlagged,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (flaggedMatches > 0) accents.coral else accents.purple,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_overview_review_matches")
                        ) {
                            Text("Review Matches", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Tournament Analytics Summary
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(16.dp))
                    .testTag("admin_tournament_analytics_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Tournament analytics",
                                tint = accents.gold,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Tournament Analytics",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                        TextButton(
                            onClick = onOpenTournaments,
                            modifier = Modifier.testTag("admin_overview_manage_tournaments")
                        ) {
                            Text("Manage", color = accents.lime)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminMiniStat(
                            label = "Live Cups",
                            value = "$liveTournaments",
                            accent = accents.lime,
                            modifier = Modifier.weight(1f)
                        )
                        AdminMiniStat(
                            label = "Upcoming",
                            value = "$upcomingTournaments",
                            accent = accents.purple,
                            modifier = Modifier.weight(1f)
                        )
                        AdminMiniStat(
                            label = "Ended",
                            value = "$endedTournaments",
                            accent = accents.muted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminMiniStat(
                            label = "Entrants",
                            value = "$totalCupEntrants",
                            accent = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        AdminMiniStat(
                            label = "Prize Pool",
                            value = "${TournamentPotMath.formatCoinsCompact(totalPrizePool.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())} OYA",
                            accent = accents.gold,
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                }
            }
        }

        // Quick Broadcast Banner Control
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(16.dp))
                    .testTag("admin_quick_broadcast_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                                imageVector = Icons.Rounded.Campaign,
                                contentDescription = "Broadcast banner",
                                tint = accents.lime,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Quick Broadcast Banner",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                        Switch(
                            checked = broadcastActiveDraft,
                            onCheckedChange = { broadcastActiveDraft = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OyaBackground,
                                checkedTrackColor = accents.lime
                            ),
                            modifier = Modifier.testTag("admin_quick_broadcast_switch")
                        )
                    }
                    OutlinedTextField(
                        value = broadcastDraft,
                        onValueChange = { if (it.length <= 240) broadcastDraft = it },
                        label = { Text("Announcement shown live to players") },
                        supportingText = { Text("${broadcastDraft.length}/240") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_quick_broadcast_input")
                    )
                    Button(
                        onClick = { onQuickBroadcast(broadcastDraft.trim(), broadcastActiveDraft) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.lime,
                            contentColor = OyaBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_quick_broadcast_submit")
                    ) {
                        Text(
                            text = if (broadcastActiveDraft) "Broadcast Live" else "Save Broadcast (Hidden)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Publish In-App Update Card
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(16.dp))
                    .testTag("admin_publish_update_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = "Publish app update",
                                tint = accents.lime,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Publish App Update",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                        Surface(
                            color = accents.lime.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} • Rev ${appConfig.contentRevision}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accents.lime,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Notify all players instantly inside the app. Live content updates apply with no uninstallation; optional https:// links open in the browser for new app builds.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = updateVersionCodeDraft,
                            onValueChange = { input ->
                                updateVersionCodeDraft = input.filter { it.isDigit() }.take(5)
                            },
                            label = { Text("Build Code") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_update_version_code")
                        )
                        OutlinedTextField(
                            value = updateVersionNameDraft,
                            onValueChange = { updateVersionNameDraft = it.take(24) },
                            label = { Text("Version Name") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("admin_update_version_name")
                        )
                    }

                    OutlinedTextField(
                        value = updateTitleDraft,
                        onValueChange = { updateTitleDraft = it.take(80) },
                        label = { Text("Update Title") },
                        placeholder = { Text("e.g. New Arena Update Live!") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_update_title")
                    )

                    OutlinedTextField(
                        value = updateNotesDraft,
                        onValueChange = { updateNotesDraft = it.take(500) },
                        label = { Text("Release Notes (What's New)") },
                        supportingText = { Text("${updateNotesDraft.length}/500") },
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_update_notes")
                    )

                    OutlinedTextField(
                        value = updateUrlDraft,
                        onValueChange = {
                            updateUrlDraft = it.take(300)
                            updateUrlError = null
                        },
                        label = { Text("Optional https:// Release Link") },
                        placeholder = { Text("https://...") },
                        isError = updateUrlError != null,
                        supportingText = {
                            updateUrlError?.let { Text(it, color = accents.coral) }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_update_url")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Push Live Content Refresh", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            Text(
                                "Triggers Update Available popup right away (no reinstall)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = bumpRevisionDraft,
                            onCheckedChange = { bumpRevisionDraft = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OyaBackground,
                                checkedTrackColor = accents.lime
                            ),
                            modifier = Modifier.testTag("admin_update_bump_rev_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Require Update", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            Text(
                                "Hides 'Later' button for newer build codes",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = updateRequiredDraft,
                            onCheckedChange = { updateRequiredDraft = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = accents.coral
                            ),
                            modifier = Modifier.testTag("admin_update_required_switch")
                        )
                    }

                    Button(
                        onClick = {
                            val trimmedUrl = updateUrlDraft.trim()
                            if (trimmedUrl.isNotEmpty() && !trimmedUrl.startsWith("https://")) {
                                updateUrlError = "Link must start with https://"
                                return@Button
                            }
                            val parsedCode = updateVersionCodeDraft.toLongOrNull() ?: BuildConfig.VERSION_CODE.toLong()
                            onPublishUpdate(
                                parsedCode,
                                updateVersionNameDraft.trim().ifBlank { BuildConfig.VERSION_NAME },
                                updateTitleDraft.trim(),
                                updateNotesDraft.trim(),
                                updateRequiredDraft,
                                trimmedUrl,
                                bumpRevisionDraft
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.lime,
                            contentColor = OyaBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_publish_update_submit")
                    ) {
                        Text("Publish Update to All Players", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMiniStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = OyaCardElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.border(1.dp, accents.border, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private enum class MatchFilter(val label: String) {
    ALL("All"),
    LIVE("Live"),
    FLAGGED("Flagged"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled")
}

@Composable
fun AdminMatchesTabContent(
    adminMatchesState: UiState<List<GameMatch>>,
    initialFlaggedOnly: Boolean = false,
    onCancelMatch: (GameMatch) -> Unit,
    onClearMatchFlag: (String) -> Unit
) {
    val accents = LocalOyaColors.current
    var filter by remember(initialFlaggedOnly) {
        mutableStateOf(if (initialFlaggedOnly) MatchFilter.FLAGGED else MatchFilter.ALL)
    }
    var search by remember { mutableStateOf("") }
    var matchToCancel by remember { mutableStateOf<GameMatch?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search game, @player, or reason") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_match_search")
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MatchFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option.label, style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (option == MatchFilter.FLAGGED) accents.coral else accents.lime,
                            selectedLabelColor = if (option == MatchFilter.FLAGGED) Color.White else OyaBackground,
                            containerColor = OyaCard
                        )
                    )
                }
            }
        }

        when (adminMatchesState) {
            is UiState.Loading -> item { OyaLoadingCard("Loading matches...") }
            is UiState.Error -> item { OyaErrorCard(adminMatchesState.message) }
            is UiState.Success -> {
                val filtered = adminMatchesState.data.filter { match ->
                    val statusMatches = when (filter) {
                        MatchFilter.ALL -> true
                        MatchFilter.LIVE -> match.status in setOf("waiting", "ready_check", "countdown", "in_progress", "uploading")
                        MatchFilter.FLAGGED -> match.replayStatus == "flagged"
                        MatchFilter.COMPLETED -> match.status == "completed"
                        MatchFilter.CANCELLED -> match.status == "cancelled"
                    }
                    if (!statusMatches) return@filter false
                    val q = search.trim()
                    if (q.isEmpty()) true
                    else match.gameName.contains(q, ignoreCase = true) ||
                        match.player1OyaId.contains(q, ignoreCase = true) ||
                        match.player2OyaId.contains(q, ignoreCase = true) ||
                        match.flagReason.contains(q, ignoreCase = true) ||
                        match.id.contains(q, ignoreCase = true)
                }

                if (filtered.isEmpty()) {
                    item {
                        OyaEmptyStateCard(
                            title = "No matching rooms",
                            subtitle = "Try clearing your search or switching the match filter."
                        )
                    }
                } else {
                    items(filtered.take(80), key = { it.id }) { match ->
                        AdminMatchCard(
                            match = match,
                            onCancel = { matchToCancel = match },
                            onClearFlag = { onClearMatchFlag(match.id) }
                        )
                    }
                }
            }
        }
    }

    matchToCancel?.let { target ->
        AlertDialog(
            onDismissRequest = { matchToCancel = null },
            containerColor = OyaCard,
            title = { Text("Cancel Stuck Match?") },
            text = {
                Text(
                    "This marks ${target.gameName} (@${target.player1OyaId} vs @${target.player2OyaId.ifBlank { "open" }}) as cancelled so paid participants can claim their stake refund.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelMatch(target)
                        matchToCancel = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accents.coral, contentColor = Color.White),
                    modifier = Modifier.testTag("admin_confirm_cancel_match")
                ) {
                    Text("Cancel Match")
                }
            },
            dismissButton = {
                TextButton(onClick = { matchToCancel = null }) {
                    Text("Keep Open")
                }
            }
        )
    }
}

@Composable
private fun AdminMatchCard(
    match: GameMatch,
    onCancel: () -> Unit,
    onClearFlag: () -> Unit
) {
    val accents = LocalOyaColors.current
    val isFlagged = match.replayStatus == "flagged"
    val canCancel = match.status !in setOf("completed", "cancelled")
    val statusColor = when (match.status) {
        "completed" -> accents.lime
        "cancelled" -> accents.coral
        else -> accents.purple
    }

    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isFlagged) accents.coral else accents.border,
                shape = RoundedCornerShape(16.dp)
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
                Text(
                    text = match.gameName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isFlagged) {
                        Surface(
                            color = accents.coral.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "FLAGGED",
                                style = MaterialTheme.typography.labelSmall,
                                color = accents.coral,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = match.status.replace('_', ' ').uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OyaCardElevated, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "@${match.player1OyaId.ifBlank { "P1" }}: ${match.player1Score}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (match.winnerUid.isNotBlank() && match.winnerUid == match.player1Uid) accents.lime else Color.White
                )
                Text(
                    text = "vs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (match.player2OyaId.isNotBlank()) "@${match.player2OyaId}: ${match.player2Score}" else "Open slot",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (match.winnerUid.isNotBlank() && match.winnerUid == match.player2Uid) accents.lime else Color.White
                )
            }

            Text(
                text = if (match.entryFee > 0L) {
                    "Entry ${match.entryFee} OYA • Prize ${match.prizePool} • Fee ${match.platformFee} • Seed ${match.seed}"
                } else {
                    "Free 1v1 • Seed ${match.seed}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isFlagged && match.flagReason.isNotBlank()) {
                Text(
                    text = "Flag reason: ${match.flagReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = accents.coral
                )
            }

            if (canCancel || isFlagged) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isFlagged) {
                        OutlinedButton(
                            onClick = onClearFlag,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_clear_match_flag_${match.id}")
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = accents.lime, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear Flag", color = accents.lime)
                        }
                    }
                    if (canCancel) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_cancel_match_${match.id}")
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, tint = accents.coral, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel Match", color = accents.coral)
                        }
                    }
                }
            }
        }
    }
}
