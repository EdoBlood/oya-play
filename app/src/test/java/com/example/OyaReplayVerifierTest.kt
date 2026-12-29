package com.example

import com.example.game.anticheat.OyaReplayVerifier
import com.example.game.blockpuzzle.BLOCK_GRID_COLS
import com.example.game.blockpuzzle.BLOCK_GRID_ROWS
import com.example.game.blockpuzzle.BlockMoveRecord
import com.example.game.blockpuzzle.BlockPuzzleEngine
import com.example.model.ArenaStakeTiers
import com.example.model.GameMatch
import com.example.wallet.OyaWalletModule
import com.example.wallet.VirtualSettlementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OyaReplayVerifierTest {

    private fun playDeterministicMoves(engine: BlockPuzzleEngine, count: Int): List<BlockMoveRecord> {
        val log = mutableListOf<BlockMoveRecord>()
        var elapsed = 500L
        repeat(count) {
            if (engine.isGameOver) return log
            var placed = false
            for (slot in 0..2) {
                val piece = engine.tray[slot]
                if (piece.placed) continue
                for (r in 0..BLOCK_GRID_ROWS - piece.shape.height) {
                    for (c in 0..BLOCK_GRID_COLS - piece.shape.width) {
                        if (engine.canPlace(piece.shape, r, c)) {
                            engine.startTimerOnFirstPick()
                            engine.advanceActiveTime(600L)
                            elapsed += 600L
                            val summary = engine.placePiece(slot, r, c)
                            if (summary != null) {
                                log.add(BlockMoveRecord(slot, r, c, engine.activePlayTimeMs))
                                placed = true
                                break
                            }
                        }
                    }
                    if (placed) break
                }
                if (placed) break
            }
        }
        return log
    }

    @Test
    fun validBlockPuzzleReplayPassesExactScore() {
        val seed = 424242L
        val engine = BlockPuzzleEngine(randomSeed = seed)
        val moves = playDeterministicMoves(engine, 6)
        assertTrue(moves.isNotEmpty())
        val result = engine.toGameResult(emptyList())

        val verdict = OyaReplayVerifier.verify(
            gameId = "block_puzzle",
            seed = seed,
            claimedScore = result.score,
            timePlayedMs = result.timePlayedMs,
            tapCount = moves.size,
            extra = result.extra
        )
        assertTrue(verdict.reason, verdict.verified)
        assertEquals(engine.score, verdict.expectedScore)
    }

    @Test
    fun tamperedScoreIsRejected() {
        val seed = 13371337L
        val engine = BlockPuzzleEngine(randomSeed = seed)
        val moves = playDeterministicMoves(engine, 5)
        val result = engine.toGameResult(emptyList())

        val verdict = OyaReplayVerifier.verify(
            gameId = "block_puzzle",
            seed = seed,
            claimedScore = result.score + 500,
            timePlayedMs = result.timePlayedMs,
            tapCount = moves.size,
            extra = result.extra
        )
        assertFalse(verdict.verified)
        assertEquals(engine.score, verdict.expectedScore)
    }

    @Test
    fun impossibleMoveIsRejected() {
        val seed = 999111L
        val badMoves = listOf(BlockMoveRecord(slotIndex = 0, row = 99, col = 0, timestampOffsetMs = 500L))
        val verdict = OyaReplayVerifier.verifyBlockPuzzleMoves(
            seed = seed,
            claimedScore = 5,
            moves = badMoves
        )
        assertFalse(verdict.verified)
    }

    @Test
    fun durationBeyondThreeMinutesIsRejected() {
        val verdict = OyaReplayVerifier.verify(
            gameId = "block_puzzle",
            seed = 123L,
            claimedScore = 0,
            timePlayedMs = 185_000L,
            tapCount = 0
        )
        assertFalse(verdict.verified)
    }

    @Test
    fun backwardsTimestampIsRejected() {
        val seed = 777888L
        val engine = BlockPuzzleEngine(randomSeed = seed)
        val moves = playDeterministicMoves(engine, 2)
        val reversed = listOf(
            moves[0].copy(timestampOffsetMs = 2_000L),
            moves[1].copy(timestampOffsetMs = 1_000L)
        )
        val verdict = OyaReplayVerifier.verifyBlockPuzzleMoves(
            seed = seed,
            claimedScore = engine.score,
            moves = reversed
        )
        assertFalse(verdict.verified)
    }

    @Test
    fun macroBurstIntervalIsRejected() {
        val seed = 555666L
        val engine = BlockPuzzleEngine(randomSeed = seed)
        val moves = playDeterministicMoves(engine, 2)
        val tooFast = listOf(
            moves[0].copy(timestampOffsetMs = 1_000L),
            moves[1].copy(timestampOffsetMs = 1_010L)
        )
        val verdict = OyaReplayVerifier.verifyBlockPuzzleMoves(
            seed = seed,
            claimedScore = engine.score,
            moves = tooFast
        )
        assertFalse(verdict.verified)
    }

    @Test
    fun virtualWalletQuotesAndSettlementPreviewMatchExactTiers() {
        val wallet = OyaWalletModule.service
        assertTrue(wallet.isTestingMode)

        val quickQuote = wallet.quoteEntry(ArenaStakeTiers.QUICK, currentBalanceCoins = 10L)
        assertEquals(24L, quickQuote.entryCoins)
        assertEquals(40L, quickQuote.winnerPrizeCoins)
        assertEquals(48L, quickQuote.totalPotCoins)
        assertEquals(8L, quickQuote.arenaFeeCoins)
        assertFalse(quickQuote.canAfford)
        assertEquals(14L, quickQuote.shortfallCoins)

        val completedWin = GameMatch(
            id = "m1",
            status = "completed",
            player1Uid = "u1",
            player2Uid = "u2",
            winnerUid = "u1",
            entryFee = 60L,
            prizePool = 100L,
            platformFee = 20L,
            player1Paid = true,
            player2Paid = true,
            winnerPaid = false
        )
        val winPreview = wallet.previewSettlement(completedWin, "u1")
        assertEquals(VirtualSettlementType.WINNER_PRIZE, winPreview.type)
        assertEquals(100L, winPreview.amountCoins)
        assertFalse(winPreview.alreadyClaimed)

        val drawMatch = completedWin.copy(winnerUid = "")
        val refundPreview = wallet.previewSettlement(drawMatch, "u2")
        assertEquals(VirtualSettlementType.REFUND, refundPreview.type)
        assertEquals(60L, refundPreview.amountCoins)
    }

    @Test
    fun runnerShooterAntiCheatRejectsSpoofedTimingAndStats() {
        // Tick drift mismatch
        val driftVerdict = OyaReplayVerifier.verify(
            gameId = "runner_shooter",
            seed = 12345L,
            claimedScore = 200,
            timePlayedMs = 5_000L,
            tapCount = 10,
            extra = mapOf("totalTicks" to 1_000, "inputLog" to "0:0")
        )
        assertFalse(driftVerdict.verified)

        // Combo > kills impossible
        val comboVerdict = OyaReplayVerifier.verify(
            gameId = "runner_shooter",
            seed = 12345L,
            claimedScore = 100,
            timePlayedMs = 1_600L,
            tapCount = 4,
            extra = mapOf("totalTicks" to 100, "kills" to 2, "longestCombo" to 5, "inputLog" to "0:0")
        )
        assertFalse(comboVerdict.verified)

        // Survival bonus claimed early
        val bonusVerdict = OyaReplayVerifier.verify(
            gameId = "runner_shooter",
            seed = 12345L,
            claimedScore = 300,
            timePlayedMs = 10_000L,
            tapCount = 5,
            extra = mapOf("totalTicks" to 625, "survivalBonus" to 300, "inputLog" to "0:0")
        )
        assertFalse(bonusVerdict.verified)
    }
}
