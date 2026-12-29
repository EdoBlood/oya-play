package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.Tournament
import com.example.model.TournamentPotMath
import com.example.ui.theme.OyaBorder
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import com.example.ui.theme.OyaGold
import com.example.ui.theme.OyaLime
import com.example.ui.theme.OyaPurple
import com.example.ui.theme.OyaTextMuted
import com.example.ui.theme.OyaTextPrimary

/**
 * Shared modal showing a tournament's complete prize pool math:
 * entry fee, bonus pool, platform fee %, current vs. max net victory pot,
 * and rank-by-rank coin payouts.
 */
@Composable
fun TournamentPrizePoolDialog(
    tournament: Tournament,
    onDismiss: () -> Unit,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null
) {
    val isFree = TournamentPotMath.isFree(tournament)
    val currentPot = TournamentPotMath.currentPotCoins(tournament)
    val maxPot = TournamentPotMath.maxPotCoins(tournament)
    val showToggle = maxPot > currentPot
    var showMaxPot by remember(tournament.id) { mutableStateOf(false) }

    val activePot = if (showMaxPot) maxPot else currentPot
    val breakdown = remember(tournament, showMaxPot) {
        TournamentPotMath.prizeBreakdown(tournament, useMaxPot = showMaxPot)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 20.dp)
                .testTag("prize_pool_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = OyaCard,
            border = BorderStroke(1.dp, OyaBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(OyaGold.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = "Prize Pool",
                            tint = OyaGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Victory Pot Breakdown",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = OyaTextPrimary
                        )
                        Text(
                            text = tournament.name.ifBlank { tournament.gameName },
                            style = MaterialTheme.typography.labelMedium,
                            color = OyaTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("prize_pool_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close prize pool breakdown",
                            tint = OyaTextMuted
                        )
                    }
                }

                // Highlighted Net Pot Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF4A2BC4), Color(0xFF281A63))
                            )
                        )
                        .border(1.dp, OyaPurple.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (showMaxPot) "FULL-FIELD MAX NET POT" else "CURRENT NET POT",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MonetizationOn,
                                contentDescription = null,
                                tint = OyaGold,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "$activePot OYA",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                                color = OyaTextPrimary
                            )
                        }
                        if (showToggle) {
                            Text(
                                text = "Current: $currentPot OYA (${tournament.playerCount}/${tournament.maxPlayers} joined) • Max: $maxPot OYA",
                                style = MaterialTheme.typography.labelSmall,
                                color = OyaLime
                            )
                        }
                    }
                }

                // Key Metrics Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrizeStatChip(
                        label = "Entry Fee",
                        value = if (isFree) "Free" else "${tournament.entryFee} OYA",
                        valueColor = if (isFree) OyaLime else OyaGold,
                        modifier = Modifier.weight(1f)
                    )
                    PrizeStatChip(
                        label = "Bonus Pool",
                        value = "${tournament.bonusPoolCoins} OYA",
                        valueColor = OyaTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    PrizeStatChip(
                        label = "Platform Fee",
                        value = "${tournament.platformFeePercent}%",
                        valueColor = OyaTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Current vs Max toggle
                if (showToggle) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .background(OyaCardElevated)
                            .border(1.dp, OyaBorder, RoundedCornerShape(999.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrizePotModeTab(
                            label = "Current Pot",
                            selected = !showMaxPot,
                            onClick = { showMaxPot = false },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prize_pool_mode_current")
                        )
                        PrizePotModeTab(
                            label = "If Full",
                            selected = showMaxPot,
                            onClick = { showMaxPot = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prize_pool_mode_max")
                        )
                    }
                }

                HorizontalDivider(color = OyaBorder)

                // Rank Payouts
                if (breakdown.isEmpty()) {
                    Text(
                        text = tournament.prizeDescription.ifBlank {
                            "Champion Crown & bragging rights on the leaderboard."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = OyaTextPrimary
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        breakdown.forEach { (rank, amount) ->
                            val badgeColor = when (rank) {
                                1 -> Color(0xFFFFD54F)
                                2 -> Color(0xFFD6DCE5)
                                3 -> Color(0xFFDA8A4E)
                                else -> OyaCardElevated
                            }
                            val badgeTextColor = if (rank in 1..3) Color(0xFF1A1405) else OyaTextMuted
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(OyaCardElevated.copy(alpha = if (rank == 1) 0.95f else 0.65f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$rank",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                                            color = badgeTextColor
                                        )
                                    }
                                    Text(
                                        text = when (rank) {
                                            1 -> "1st Place"
                                            2 -> "2nd Place"
                                            3 -> "3rd Place"
                                            else -> "Rank #$rank"
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = OyaTextPrimary
                                    )
                                }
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
                                        text = "$amount OYA",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = OyaGold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Footer Actions
                if (primaryActionLabel != null && onPrimaryAction != null) {
                    Arcade3DButton(
                        text = primaryActionLabel,
                        faceTop = OyaLime,
                        faceBottom = Color(0xFF96CC00),
                        bezelColor = Color(0xFF537000),
                        contentColor = Color(0xFF0A0E17),
                        onClick = onPrimaryAction,
                        modifier = Modifier.testTag("prize_pool_primary_action")
                    )
                } else {
                    Arcade3DButton(
                        text = "Close",
                        faceTop = Color(0xFF8A6BFF),
                        faceBottom = Color(0xFF5B3CE6),
                        bezelColor = Color(0xFF39219D),
                        contentColor = Color.White,
                        onClick = onDismiss,
                        modifier = Modifier.testTag("prize_pool_close_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun PrizeStatChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(OyaCardElevated)
            .border(1.dp, OyaBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = OyaTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PrizePotModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (selected) Brush.verticalGradient(listOf(Color(0xFF7B5CFF), OyaPurple))
                else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
            ),
            color = if (selected) OyaTextPrimary else OyaTextMuted,
            maxLines = 1
        )
    }
}
