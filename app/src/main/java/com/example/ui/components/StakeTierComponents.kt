package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ArenaStakeTier
import com.example.model.ArenaStakeTiers
import com.example.model.GameMatch
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated

@Composable
fun ChallengeStakeSelectorCard(
    selectedTier: ArenaStakeTier,
    currentCoins: Long,
    onSelectTier: (ArenaStakeTier) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val canAffordSelected = selectedTier.isFree || currentCoins >= selectedTier.entryFee

    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accents.gold.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.MonetizationOn,
                        contentDescription = null,
                        tint = accents.gold,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "1v1 Challenge Stake",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = accents.gold.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "$currentCoins OYA",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accents.gold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // 2x2 Grid for crisp readability & >=48dp touch targets
            val rows = ArenaStakeTiers.all.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { tier ->
                            val isSelected = tier.id == selectedTier.id
                            val affordable = tier.isFree || currentCoins >= tier.entryFee
                            StakeTierTile(
                                tier = tier,
                                selected = isSelected,
                                affordable = affordable,
                                onClick = { onSelectTier(tier) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Exact Pool Breakdown Summary
            Surface(
                color = OyaCardElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (selectedTier.isFree) accents.lime.copy(alpha = 0.35f)
                        else accents.gold.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (selectedTier.isFree) {
                        Text(
                            text = "Free Play • 0 OYA entry • Winner earns +50 XP",
                            style = MaterialTheme.typography.labelLarge,
                            color = accents.lime
                        )
                    } else {
                        Text(
                            text = "${selectedTier.entryFee} + ${selectedTier.entryFee} = ${selectedTier.totalPot} OYA pot",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = accents.gold
                        )
                        Text(
                            text = "Winner takes +${selectedTier.prizePool} OYA • Arena fee ${selectedTier.platformFee} OYA • Draw/cancel refunds full entry",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!canAffordSelected) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = accents.coral,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Need ${selectedTier.entryFee - currentCoins} more virtual OYA Coins. Claim daily check-ins or pick a lower tier.",
                        style = MaterialTheme.typography.bodySmall,
                        color = accents.coral
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = accents.muted,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Virtual OYA Coins only • Earned free in-app • No real-money deposits or cash out",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StakeTierTile(
    tier: ArenaStakeTier,
    selected: Boolean,
    affordable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val activeAccent = if (tier.isFree) accents.lime else accents.gold
    val bgColor = when {
        selected -> activeAccent.copy(alpha = 0.16f)
        else -> OyaBackground.copy(alpha = 0.65f)
    }
    val borderColor = when {
        selected -> activeAccent
        !affordable -> accents.border.copy(alpha = 0.55f)
        else -> accents.border
    }

    Column(
        modifier = modifier
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("stake_tier_${tier.id}"),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tier.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) activeAccent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = activeAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Text(
            text = if (tier.isFree) "0 OYA" else "${tier.entryFee} → Win ${tier.prizePool}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = when {
                !affordable && !selected -> MaterialTheme.colorScheme.onSurfaceVariant
                tier.isFree -> accents.lime
                else -> accents.gold
            },
            maxLines = 1
        )
        Text(
            text = if (tier.isFree) "XP only" else "Fee ${tier.platformFee} OYA",
            style = MaterialTheme.typography.labelSmall,
            color = if (!affordable && !tier.isFree) accents.coral else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun MatchStakePill(
    entryFee: Long,
    prizePool: Long,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val isFree = entryFee <= 0L
    val accentColor: Color = if (isFree) accents.lime else accents.gold
    Surface(
        color = accentColor.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isFree) Icons.Rounded.EmojiEvents else Icons.Rounded.MonetizationOn,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (isFree) "Free Play" else "$entryFee OYA → Win $prizePool",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
    }
}

@Composable
fun MatchPoolBreakdownBanner(
    match: GameMatch,
    modifier: Modifier = Modifier
) {
    if (match.entryFee <= 0L) return
    val accents = LocalOyaColors.current
    val totalPot = match.entryFee * 2L
    Surface(
        color = accents.gold.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accents.gold.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "VIRTUAL COIN POOL: ${match.entryFee} + ${match.entryFee} = $totalPot OYA",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accents.gold
            )
            Text(
                text = "Winner +${match.prizePool} OYA • Arena fee ${match.platformFee} OYA • No cash value",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
