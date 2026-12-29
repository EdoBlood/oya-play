package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DailyStreakRewards
import com.example.model.StreakRewardSlot
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCardElevated

/**
 * Reusable 7-day escalating coin & XP reward ladder rendered inside both HomeScreen and RewardsScreen.
 * Highlights claimed days, today's claimable bonus, and the Day 7 Jackpot milestone.
 */
@Composable
fun StreakRewardLadder(
    slots: List<StreakRewardSlot>,
    effectiveStreak: Int,
    checkedInToday: Boolean,
    isClaiming: Boolean,
    onClaimToday: () -> Unit,
    claimButtonTestTag: String = "daily_checkin_button",
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val nextSlot = slots.firstOrNull { it.isTodayTarget }
    val daysToJackpot = DailyStreakRewards.daysUntilJackpot(effectiveStreak, checkedInToday)
    val cycleProgress = if (effectiveStreak <= 0) 0f else {
        val pos = ((effectiveStreak - 1) % DailyStreakRewards.CYCLE_LENGTH) + 1
        pos.toFloat() / DailyStreakRewards.CYCLE_LENGTH.toFloat()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
    ) {
        // Milestone progress line toward Day 7 Jackpot
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = accents.orange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (effectiveStreak > 0) {
                        "$effectiveStreak-day streak active"
                    } else {
                        "Start your 7-day streak"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = when {
                    daysToJackpot == 0 -> "Jackpot claimed!"
                    daysToJackpot == 1 -> "1 day to Jackpot"
                    else -> "$daysToJackpot days to Jackpot"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (daysToJackpot <= 1) accents.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (daysToJackpot <= 1) FontWeight.Bold else FontWeight.Medium
            )
        }

        LinearProgressIndicator(
            progress = { cycleProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = if (daysToJackpot == 0) accents.gold else accents.lime,
            trackColor = OyaCardElevated
        )

        // 7-day horizontal reward slots (Days 1..6 + highlighted Day 7 Jackpot)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            slots.forEach { slot ->
                StreakSlotTile(
                    slot = slot,
                    compact = compact,
                    modifier = Modifier.weight(if (slot.isJackpot) 1.18f else 1f)
                )
            }
        }

        // Primary Claim / Status Action Button (minimum 48.dp touch target)
        Button(
            onClick = onClaimToday,
            enabled = !checkedInToday && !isClaiming && nextSlot != null,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (nextSlot?.isJackpot == true) accents.gold else accents.lime,
                contentColor = OyaBackground,
                disabledContainerColor = OyaCardElevated,
                disabledContentColor = accents.lime
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(claimButtonTestTag)
        ) {
            when {
                isClaiming -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = OyaBackground
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "CLAIMING REWARD...",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                checkedInToday -> {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = accents.lime,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "CLAIMED TODAY • RETURN TOMORROW",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                nextSlot != null -> {
                    Icon(
                        imageVector = if (nextSlot.isJackpot) Icons.Rounded.AutoAwesome else Icons.Rounded.MonetizationOn,
                        contentDescription = null,
                        tint = OyaBackground,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (nextSlot.isJackpot) {
                            "CLAIM JACKPOT • +${nextSlot.coins} OYA • +${nextSlot.xp} XP"
                        } else {
                            "CLAIM DAY ${nextSlot.displayStreakDay} • +${nextSlot.coins} OYA • +${nextSlot.xp} XP"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StreakSlotTile(
    slot: StreakRewardSlot,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val borderColor by animateColorAsState(
        targetValue = when {
            slot.isTodayTarget && slot.isJackpot -> accents.gold
            slot.isTodayTarget -> accents.lime
            slot.isClaimed -> accents.lime.copy(alpha = 0.65f)
            slot.isJackpot -> accents.gold.copy(alpha = 0.45f)
            else -> accents.border
        },
        animationSpec = tween(250),
        label = "slot_border"
    )

    val bgBrush = when {
        slot.isTodayTarget && slot.isJackpot -> Brush.verticalGradient(
            listOf(accents.gold.copy(alpha = 0.30f), OyaCardElevated)
        )
        slot.isTodayTarget -> Brush.verticalGradient(
            listOf(accents.lime.copy(alpha = 0.24f), OyaCardElevated)
        )
        slot.isClaimed -> Brush.verticalGradient(
            listOf(accents.lime.copy(alpha = 0.14f), OyaCardElevated.copy(alpha = 0.85f))
        )
        slot.isJackpot -> Brush.verticalGradient(
            listOf(accents.gold.copy(alpha = 0.14f), OyaCardElevated)
        )
        else -> Brush.verticalGradient(
            listOf(OyaCardElevated, OyaCardElevated)
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgBrush)
            .border(
                width = if (slot.isTodayTarget || (slot.isJackpot && !slot.isClaimed)) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(vertical = if (compact) 7.dp else 9.dp, horizontal = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = if (slot.isJackpot) "D${slot.displayStreakDay} ★" else "D${slot.displayStreakDay}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = if (slot.isTodayTarget || slot.isJackpot) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = when {
                    slot.isJackpot -> accents.gold
                    slot.isTodayTarget -> accents.lime
                    slot.isClaimed -> accents.lime
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            slot.isClaimed -> accents.lime.copy(alpha = 0.24f)
                            slot.isJackpot -> accents.gold.copy(alpha = 0.22f)
                            slot.isTodayTarget -> accents.lime.copy(alpha = 0.18f)
                            else -> Color.White.copy(alpha = 0.06f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    slot.isClaimed -> Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Day ${slot.displayStreakDay} claimed",
                        tint = accents.lime,
                        modifier = Modifier.size(14.dp)
                    )
                    slot.isJackpot -> Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Day ${slot.displayStreakDay} jackpot reward",
                        tint = accents.gold,
                        modifier = Modifier.size(13.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.MonetizationOn,
                        contentDescription = "Day ${slot.displayStreakDay} coin reward",
                        tint = if (slot.isTodayTarget) accents.lime else accents.gold.copy(alpha = 0.85f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            Text(
                text = "+${slot.coins}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.Bold,
                color = if (slot.isClaimed) MaterialTheme.colorScheme.onSurfaceVariant else accents.gold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )

            if (!compact) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = accents.purple,
                        modifier = Modifier.size(9.dp)
                    )
                    Text(
                        text = "${slot.xp}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            } else {
                Text(
                    text = "${slot.xp}xp",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
