package com.example.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class StreakDayReward(
    val cycleDay: Int, // 1..7
    val coins: Long,
    val xp: Long,
    val isJackpot: Boolean = false
)

data class StreakRewardSlot(
    val cycleDay: Int, // 1..7
    val displayStreakDay: Int, // actual streak day number in current cycle (e.g., 1..7, 8..14, ...)
    val coins: Long,
    val xp: Long,
    val isClaimed: Boolean,
    val isTodayTarget: Boolean,
    val isJackpot: Boolean
)

data class StreakClaimResult(
    val dateKey: String,
    val streakDay: Int,
    val cycleDay: Int,
    val coinsAwarded: Long,
    val xpAwarded: Long,
    val newCoins: Long,
    val newXp: Long,
    val newLevel: Long,
    val leveledUp: Boolean
)

/**
 * Deterministic 7-day repeating daily check-in streak reward schedule.
 * Mirrors the exact server-side validation rules in firestore.rules.
 * Uses UTC calendar date keys so client UI and Firestore Timestamp.date() checks stay aligned.
 */
object DailyStreakRewards {
    const val CYCLE_LENGTH = 7
    const val XP_PER_LEVEL = 500L

    val schedule: List<StreakDayReward> = listOf(
        StreakDayReward(cycleDay = 1, coins = 25L, xp = 40L),
        StreakDayReward(cycleDay = 2, coins = 35L, xp = 55L),
        StreakDayReward(cycleDay = 3, coins = 50L, xp = 75L),
        StreakDayReward(cycleDay = 4, coins = 65L, xp = 95L),
        StreakDayReward(cycleDay = 5, coins = 80L, xp = 120L),
        StreakDayReward(cycleDay = 6, coins = 100L, xp = 150L),
        StreakDayReward(cycleDay = 7, coins = 150L, xp = 250L, isJackpot = true)
    )

    private fun utcDateFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String =
        utcDateFormat().format(Date(nowMillis))

    fun yesterdayDateKey(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return utcDateFormat().format(cal.time)
    }

    fun rewardForStreakDay(streakDay: Int): StreakDayReward {
        val safeDay = streakDay.coerceAtLeast(1)
        val index = (safeDay - 1) % CYCLE_LENGTH
        return schedule[index]
    }

    fun levelForXp(xp: Long): Long = (xp.coerceAtLeast(0L) / XP_PER_LEVEL) + 1L

    /**
     * Returns the player's effective consecutive streak:
     * - If checked in today -> today's streakDay (minimum 1)
     * - Else if checked in yesterday -> yesterday's streakDay (minimum 1)
     * - Else (missed >= 1 full calendar day) -> 0
     */
    fun computeEffectiveStreak(
        checkIns: List<DailyCheckIn>,
        todayKey: String = todayDateKey(),
        yesterdayKey: String = yesterdayDateKey()
    ): Int {
        val todayEntry = checkIns.firstOrNull { it.dateKey == todayKey }
        if (todayEntry != null) {
            return todayEntry.streakDay.toInt().coerceAtLeast(1)
        }
        val yesterdayEntry = checkIns.firstOrNull { it.dateKey == yesterdayKey }
        if (yesterdayEntry != null) {
            return yesterdayEntry.streakDay.toInt().coerceAtLeast(1)
        }
        return 0
    }

    fun hasCheckedInToday(
        checkIns: List<DailyCheckIn>,
        todayKey: String = todayDateKey()
    ): Boolean = checkIns.any { it.dateKey == todayKey }

    fun nextClaimableStreakDay(
        checkIns: List<DailyCheckIn>,
        todayKey: String = todayDateKey(),
        yesterdayKey: String = yesterdayDateKey()
    ): Int = computeEffectiveStreak(checkIns, todayKey, yesterdayKey) + 1

    /**
     * Builds the 7-slot reward ladder shown on HomeScreen and RewardsScreen.
     * Shows claimed days in the current weekly tier, highlights today's claimable slot,
     * and highlights the Day 7 Jackpot.
     */
    fun buildSevenDayRewardTrack(
        checkIns: List<DailyCheckIn>,
        todayKey: String = todayDateKey(),
        yesterdayKey: String = yesterdayDateKey()
    ): List<StreakRewardSlot> {
        val checkedToday = hasCheckedInToday(checkIns, todayKey)
        val effectiveStreak = computeEffectiveStreak(checkIns, todayKey, yesterdayKey)

        // When already claimed today, stay on today's cycle so Day 7 shows completed (all 7 lit up).
        val anchorDay = if (checkedToday) {
            effectiveStreak.coerceAtLeast(1)
        } else {
            effectiveStreak + 1
        }
        val cycleIndex = (anchorDay - 1) / CYCLE_LENGTH // 0 for days 1..7, 1 for days 8..14, etc.
        val cycleStartDay = cycleIndex * CYCLE_LENGTH + 1
        val completedCountInCycle = if (checkedToday) {
            ((effectiveStreak - 1) % CYCLE_LENGTH) + 1
        } else {
            if (effectiveStreak == 0) 0 else (effectiveStreak % CYCLE_LENGTH)
        }

        return schedule.mapIndexed { idx, reward ->
            val slotStreakDay = cycleStartDay + idx
            val isClaimed = idx < completedCountInCycle
            val isTodayTarget = !checkedToday && idx == completedCountInCycle
            StreakRewardSlot(
                cycleDay = reward.cycleDay,
                displayStreakDay = slotStreakDay,
                coins = reward.coins,
                xp = reward.xp,
                isClaimed = isClaimed,
                isTodayTarget = isTodayTarget,
                isJackpot = reward.isJackpot
            )
        }
    }

    fun daysUntilJackpot(
        effectiveStreak: Int,
        checkedInToday: Boolean
    ): Int {
        if (effectiveStreak <= 0) return CYCLE_LENGTH
        val posInCycle = ((effectiveStreak - 1) % CYCLE_LENGTH) + 1
        return if (posInCycle == CYCLE_LENGTH && checkedInToday) 0 else CYCLE_LENGTH - posInCycle
    }

    fun reasonText(streakDay: Int, isJackpot: Boolean): String =
        if (isJackpot) "Day $streakDay Streak Jackpot" else "Day $streakDay Daily Streak"
}
