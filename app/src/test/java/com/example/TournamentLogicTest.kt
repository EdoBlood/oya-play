package com.example

import com.example.model.Tournament
import com.example.model.TournamentPotMath
import com.example.model.TournamentTab
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class TournamentLogicTest {

    private fun ts(ms: Long): Timestamp = Timestamp(Date(ms))

    @Test
    fun netPoolAndRangeMath_matchesExpectedFormula() {
        // 100 entry * 20 players = 2000; minus 10% rake = 1800; plus 200 bonus = 2000
        assertEquals(
            2000,
            TournamentPotMath.netPoolCoins(
                entryFee = 100,
                players = 20,
                bonusPoolCoins = 200,
                platformFeePercent = 10
            )
        )

        val tournament = Tournament(
            id = "t1",
            name = "Runner Cup",
            gameId = "runner_shooter",
            gameName = "Runner Shooter",
            entryFee = 100L,
            bonusPoolCoins = 0L,
            platformFeePercent = 10L,
            maxPlayers = 70L,
            playerCount = 22L,
            status = "active"
        )
        assertEquals(1980, TournamentPotMath.currentPotCoins(tournament))
        assertEquals(1980, TournamentPotMath.minPotCoins(tournament))
        assertEquals(6300, TournamentPotMath.maxPotCoins(tournament))
        assertEquals("1.98k – 6.3k", TournamentPotMath.formatPotRangeCompact(tournament))
    }

    @Test
    fun distributePool_preservesTotalWithRemainderToFirst() {
        val amounts = TournamentPotMath.distributePool(100, listOf(50, 30, 20))
        assertEquals(listOf(50, 30, 20), amounts)

        val oddAmounts = TournamentPotMath.distributePool(101, listOf(50, 30, 20))
        assertEquals(101, oddAmounts.sum())
        assertEquals(51, oddAmounts[0])
    }

    @Test
    fun tabClassification_respectsTimestamps() {
        val now = 1_700_000_000_000L
        val upcoming = Tournament(status = "upcoming", startTime = ts(now + 60_000), endTime = ts(now + 120_000))
        val startedUpcoming = Tournament(status = "upcoming", startTime = ts(now - 10_000), endTime = ts(now + 60_000))
        val expiredLive = Tournament(status = "active", startTime = ts(now - 120_000), endTime = ts(now - 1_000))
        val completed = Tournament(status = "completed", startTime = ts(now - 120_000), endTime = ts(now + 60_000))

        assertEquals(TournamentTab.UPCOMING, TournamentPotMath.tabForTournament(upcoming, now))
        assertEquals(TournamentTab.LIVE, TournamentPotMath.tabForTournament(startedUpcoming, now))
        assertEquals(TournamentTab.ENDED, TournamentPotMath.tabForTournament(expiredLive, now))
        assertEquals(TournamentTab.ENDED, TournamentPotMath.tabForTournament(completed, now))
    }

    @Test
    fun countdownFormattingAndSlotsLabel() {
        val now = 1_700_000_000_000L
        val oneDayPlus = now + ((1 * 86_400L + 8 * 3_600L + 17 * 60L + 24L) * 1000L)
        assertEquals("1d: 08h: 17m: 24s", TournamentPotMath.formatCountdown(oneDayPlus, now))

        val t = Tournament(maxPlayers = 25L, playerCount = 22L)
        assertEquals(3, TournamentPotMath.slotsRemaining(t))
        assertEquals("3 slots left", TournamentPotMath.slotsRemainingLabel(t))
        assertFalse(TournamentPotMath.isFull(t))

        val full = Tournament(maxPlayers = 25L, playerCount = 25L)
        assertTrue(TournamentPotMath.isFull(full))
        assertEquals("Full", TournamentPotMath.slotsRemainingLabel(full))
    }
}
