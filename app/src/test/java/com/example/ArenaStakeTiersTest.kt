package com.example

import com.example.model.ArenaStakeTiers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArenaStakeTiersTest {

    @Test
    fun allTiersMatchExactPoolSplitMath() {
        assertEquals(listOf(0L, 24L, 60L, 120L), ArenaStakeTiers.all.map { it.entryFee })

        ArenaStakeTiers.all.forEach { tier ->
            assertEquals(
                "Total pot must equal entryFee * 2 for ${tier.id}",
                tier.entryFee * 2L,
                tier.totalPot
            )
            assertEquals(
                "Prize pool + arena fee must equal total pot for ${tier.id}",
                tier.totalPot,
                tier.prizePool + tier.platformFee
            )
        }
    }

    @Test
    fun quickDuelSplitIs24Plus24Equals40WinnerPlus8Fee() {
        val quick = ArenaStakeTiers.QUICK
        assertEquals(24L, quick.entryFee)
        assertEquals(48L, quick.totalPot)
        assertEquals(40L, quick.prizePool)
        assertEquals(8L, quick.platformFee)
        assertFalse(quick.isFree)
        assertEquals(16, ArenaStakeTiers.feePercent(quick))
    }

    @Test
    fun proDuelSplitIs60Plus60Equals100WinnerPlus20Fee() {
        val pro = ArenaStakeTiers.PRO
        assertEquals(60L, pro.entryFee)
        assertEquals(120L, pro.totalPot)
        assertEquals(100L, pro.prizePool)
        assertEquals(20L, pro.platformFee)
        assertFalse(pro.isFree)
        assertEquals(16, ArenaStakeTiers.feePercent(pro))
    }

    @Test
    fun championDuelSplitIs120Plus120Equals200WinnerPlus40Fee() {
        val champ = ArenaStakeTiers.CHAMPION
        assertEquals(120L, champ.entryFee)
        assertEquals(240L, champ.totalPot)
        assertEquals(200L, champ.prizePool)
        assertEquals(40L, champ.platformFee)
        assertFalse(champ.isFree)
        assertEquals(16, ArenaStakeTiers.feePercent(champ))
    }

    @Test
    fun freeTierHasZeroEntryPrizeAndFee() {
        val free = ArenaStakeTiers.FREE
        assertTrue(free.isFree)
        assertEquals(0L, free.totalPot)
        assertEquals(0L, free.prizePool)
        assertEquals(0L, free.platformFee)
        assertEquals(0, ArenaStakeTiers.feePercent(free))
    }

    @Test
    fun byEntryFeeAndValidationWorkForKnownAndUnknownValues() {
        assertEquals(ArenaStakeTiers.QUICK, ArenaStakeTiers.byEntryFee(24L))
        assertEquals(ArenaStakeTiers.PRO, ArenaStakeTiers.byEntryFee(60L))
        assertEquals(ArenaStakeTiers.CHAMPION, ArenaStakeTiers.byEntryFee(120L))
        assertEquals(ArenaStakeTiers.FREE, ArenaStakeTiers.byEntryFee(0L))
        assertEquals(ArenaStakeTiers.FREE, ArenaStakeTiers.byEntryFee(99L))

        assertTrue(ArenaStakeTiers.isValidEntryFee(0L))
        assertTrue(ArenaStakeTiers.isValidEntryFee(24L))
        assertTrue(ArenaStakeTiers.isValidEntryFee(60L))
        assertTrue(ArenaStakeTiers.isValidEntryFee(120L))
        assertFalse(ArenaStakeTiers.isValidEntryFee(-10L))
        assertFalse(ArenaStakeTiers.isValidEntryFee(50L))
    }
}
