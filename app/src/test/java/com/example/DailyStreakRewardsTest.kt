package com.example

import com.example.model.DailyCheckIn
import com.example.model.DailyStreakRewards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyStreakRewardsTest {

    @Test
    fun scheduleHasEscalatingSevenDayRewardsWithJackpot() {
        assertEquals(7, DailyStreakRewards.schedule.size)
        val coins = DailyStreakRewards.schedule.map { it.coins }
        val xps = DailyStreakRewards.schedule.map { it.xp }

        assertEquals(listOf(25L, 35L, 50L, 65L, 80L, 100L, 150L), coins)
        assertEquals(listOf(40L, 55L, 75L, 95L, 120L, 150L, 250L), xps)
        assertTrue(DailyStreakRewards.schedule.last().isJackpot)
        assertTrue(DailyStreakRewards.schedule.dropLast(1).none { it.isJackpot })
    }

    @Test
    fun rewardCyclesWrapCleanlyAfterDaySeven() {
        val day8 = DailyStreakRewards.rewardForStreakDay(8)
        val day14 = DailyStreakRewards.rewardForStreakDay(14)

        assertEquals(1, day8.cycleDay)
        assertEquals(25L, day8.coins)
        assertEquals(40L, day8.xp)
        assertFalse(day8.isJackpot)

        assertEquals(7, day14.cycleDay)
        assertEquals(150L, day14.coins)
        assertEquals(250L, day14.xp)
        assertTrue(day14.isJackpot)
    }

    @Test
    fun effectiveStreakContinuesFromYesterdayAndResetsAfterMissedDay() {
        val today = "2026-12-19"
        val yesterday = "2026-12-18"
        val twoDaysAgo = "2026-12-17"

        val checkedYesterday = listOf(DailyCheckIn(dateKey = yesterday, streakDay = 4L))
        assertEquals(4, DailyStreakRewards.computeEffectiveStreak(checkedYesterday, today, yesterday))
        assertFalse(DailyStreakRewards.hasCheckedInToday(checkedYesterday, today))
        assertEquals(5, DailyStreakRewards.nextClaimableStreakDay(checkedYesterday, today, yesterday))

        val missedDay = listOf(DailyCheckIn(dateKey = twoDaysAgo, streakDay = 6L))
        assertEquals(0, DailyStreakRewards.computeEffectiveStreak(missedDay, today, yesterday))
        assertEquals(1, DailyStreakRewards.nextClaimableStreakDay(missedDay, today, yesterday))

        val checkedToday = listOf(DailyCheckIn(dateKey = today, streakDay = 5L))
        assertEquals(5, DailyStreakRewards.computeEffectiveStreak(checkedToday, today, yesterday))
        assertTrue(DailyStreakRewards.hasCheckedInToday(checkedToday, today))
    }

    @Test
    fun sevenDayRewardTrackShowsClaimedTargetAndNextWeeklyCycle() {
        val today = "2026-12-19"
        val yesterday = "2026-12-18"

        // Fresh user -> Day 1 is today's target
        val freshTrack = DailyStreakRewards.buildSevenDayRewardTrack(emptyList(), today, yesterday)
        assertEquals(7, freshTrack.size)
        assertTrue(freshTrack[0].isTodayTarget)
        assertEquals(0, freshTrack.count { it.isClaimed })
        assertEquals(1, freshTrack[0].displayStreakDay)
        assertEquals(7, freshTrack[6].displayStreakDay)

        // Day 7 claimed today -> all 7 lit up as claimed, jackpot countdown 0
        val day7Claimed = listOf(DailyCheckIn(dateKey = today, streakDay = 7L))
        val day7Track = DailyStreakRewards.buildSevenDayRewardTrack(day7Claimed, today, yesterday)
        assertTrue(day7Track.all { it.isClaimed })
        assertTrue(day7Track.none { it.isTodayTarget })
        assertEquals(0, DailyStreakRewards.daysUntilJackpot(7, checkedInToday = true))

        // Day 7 claimed yesterday -> advances to weekly cycle 2 (Days 8..14), Day 8 is target
        val day7Yesterday = listOf(DailyCheckIn(dateKey = yesterday, streakDay = 7L))
        val week2Track = DailyStreakRewards.buildSevenDayRewardTrack(day7Yesterday, today, yesterday)
        assertEquals(8, week2Track[0].displayStreakDay)
        assertEquals(14, week2Track[6].displayStreakDay)
        assertTrue(week2Track[0].isTodayTarget)
        assertEquals(0, week2Track.count { it.isClaimed })
    }

    @Test
    fun levelCalculationMatchesFirestoreRulesBounds() {
        assertEquals(1L, DailyStreakRewards.levelForXp(0L))
        assertEquals(1L, DailyStreakRewards.levelForXp(499L))
        assertEquals(2L, DailyStreakRewards.levelForXp(500L))
        assertEquals(2L, DailyStreakRewards.levelForXp(999L))
        assertEquals(3L, DailyStreakRewards.levelForXp(1000L))
    }
}
