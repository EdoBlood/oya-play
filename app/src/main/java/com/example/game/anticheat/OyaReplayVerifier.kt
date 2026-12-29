package com.example.game.anticheat

import com.example.game.blockpuzzle.BlockMoveRecord
import com.example.game.blockpuzzle.BlockPuzzleEngine
import com.example.game.blockpuzzle.DEFAULT_BLOCK_TIME_LIMIT_MS
import com.example.game.runner.RunnerInputSample
import com.example.game.runner.RunnerShooterEngine

data class ReplayVerificationResult(
    val verified: Boolean,
    val expectedScore: Int,
    val reason: String
)

/**
 * Deterministic replay verifier used client-side before submission (and mirrored
 * identically in `/functions/verifyScore.js` for server-side enforcement).
 *
 * - Block Puzzle: replays every move against the shared match seed, checking legality,
 *   monotonic timestamps within the fixed 3-minute limit (+2s grace), and exact score.
 * - Other games: checks duration bounds, non-negative score, and plausible action rate.
 */
object OyaReplayVerifier {
    const val FIXED_MATCH_TIME_LIMIT_MS: Long = DEFAULT_BLOCK_TIME_LIMIT_MS
    private const val CLOCK_GRACE_MS: Long = 2_000L
    private const val MIN_MOVE_INTERVAL_MS: Long = 35L

    fun verify(
        gameId: String,
        seed: Long,
        claimedScore: Int,
        timePlayedMs: Long,
        tapCount: Int,
        extra: Map<String, Any> = emptyMap(),
        timeLimitMs: Long = FIXED_MATCH_TIME_LIMIT_MS
    ): ReplayVerificationResult {
        if (claimedScore < 0) {
            return ReplayVerificationResult(false, 0, "Negative score rejected.")
        }
        val effectiveLimitMs = timeLimitMs.coerceAtMost(FIXED_MATCH_TIME_LIMIT_MS)
        if (timePlayedMs < 0L || timePlayedMs > effectiveLimitMs + CLOCK_GRACE_MS) {
            return ReplayVerificationResult(
                verified = false,
                expectedScore = 0,
                reason = "Play duration (${timePlayedMs}ms) exceeds 3-minute limit."
            )
        }

        if (gameId == "block_puzzle") {
            val encoded = extra["moveLog"]?.toString().orEmpty()
            val moves = BlockMoveRecord.decodeList(encoded)
            return verifyBlockPuzzleMoves(
                seed = seed,
                claimedScore = claimedScore,
                moves = moves,
                timeLimitMs = effectiveLimitMs
            )
        }

        if (gameId == "runner_shooter") {
            if (extra["discarded"]?.toString() == "true") {
                return ReplayVerificationResult(false, 0, "Run ended due to lost connection and does not count.")
            }
            val encoded = extra["inputLog"]?.toString().orEmpty()
            val hasExplicitTicks = extra.containsKey("totalTicks")
            val totalTicks = extra["totalTicks"]?.toString()?.toIntOrNull()
                ?: ((timePlayedMs / RunnerShooterEngine.FIXED_STEP_MS).toInt())
            if (claimedScore > 0 && totalTicks <= 0) {
                return ReplayVerificationResult(false, 0, "Non-zero score with zero simulation ticks.")
            }
            if (hasExplicitTicks && timePlayedMs > 0L && kotlin.math.abs(timePlayedMs - totalTicks * RunnerShooterEngine.FIXED_STEP_MS) > 2_500L) {
                return ReplayVerificationResult(false, 0, "Elapsed time does not match simulation ticks.")
            }
            val kills = extra["kills"]?.toString()?.toIntOrNull()
            val longestCombo = extra["longestCombo"]?.toString()?.toIntOrNull()
            if (kills != null && longestCombo != null && longestCombo > kills) {
                return ReplayVerificationResult(false, 0, "Longest combo exceeds total kills.")
            }
            val survivalBonus = extra["survivalBonus"]?.toString()?.toIntOrNull()
            if (survivalBonus != null) {
                if (survivalBonus !in setOf(0, 100, 200, 300)) {
                    return ReplayVerificationResult(false, 0, "Invalid survival bonus value.")
                }
                if (survivalBonus > 0 && timePlayedMs < effectiveLimitMs - 3_000L) {
                    return ReplayVerificationResult(false, 0, "Survival bonus claimed before 3-minute finish.")
                }
            }
            return verifyRunnerShooterInputs(
                seed = seed,
                claimedScore = claimedScore,
                inputs = RunnerInputSample.decodeList(encoded),
                totalTicks = totalTicks,
                timeLimitMs = effectiveLimitMs
            )
        }

        // General sanity bounds for non-block-puzzle games
        if (claimedScore > 0 && tapCount <= 0) {
            return ReplayVerificationResult(false, 0, "Non-zero score with zero recorded actions.")
        }
        val maxPlausibleScore = when (gameId) {
            "pop_the_balloon" -> 25_000
            "sky_climber" -> 50_000
            "type_rush" -> 30_000
            "runner_shooter" -> 80_000
            else -> 100_000
        }
        if (claimedScore > maxPlausibleScore) {
            return ReplayVerificationResult(
                verified = false,
                expectedScore = maxPlausibleScore,
                reason = "Claimed score ($claimedScore) exceeds maximum verified ceiling."
            )
        }
        val elapsedSec = (timePlayedMs / 1000.0).coerceAtLeast(1.0)
        if (tapCount / elapsedSec > 25.0) {
            return ReplayVerificationResult(
                verified = false,
                expectedScore = 0,
                reason = "Action rate exceeds human limit."
            )
        }
        return ReplayVerificationResult(true, claimedScore, "Timing and sanity checks passed.")
    }

    fun verifyBlockPuzzleMoves(
        seed: Long,
        claimedScore: Int,
        moves: List<BlockMoveRecord>,
        timeLimitMs: Long = FIXED_MATCH_TIME_LIMIT_MS
    ): ReplayVerificationResult {
        if (moves.isEmpty()) {
            return if (claimedScore == 0) {
                ReplayVerificationResult(true, 0, "Empty zero-score run verified.")
            } else {
                ReplayVerificationResult(false, 0, "Missing move log for claimed score $claimedScore.")
            }
        }

        val engine = BlockPuzzleEngine(randomSeed = seed, timeLimitMs = timeLimitMs)
        var lastTimestamp = -1L

        for ((index, move) in moves.withIndex()) {
            if (move.timestampOffsetMs < 0L || move.timestampOffsetMs > timeLimitMs + CLOCK_GRACE_MS) {
                return ReplayVerificationResult(
                    verified = false,
                    expectedScore = engine.score,
                    reason = "Move #$index timestamp ${move.timestampOffsetMs}ms outside 3-minute window."
                )
            }
            if (lastTimestamp >= 0L && move.timestampOffsetMs < lastTimestamp) {
                return ReplayVerificationResult(
                    verified = false,
                    expectedScore = engine.score,
                    reason = "Move #$index timestamp went backwards."
                )
            }
            if (index > 0 && move.timestampOffsetMs - lastTimestamp < MIN_MOVE_INTERVAL_MS && lastTimestamp > 0L) {
                // Allow fast consecutive drops only if elapsed is still realistic; reject blatant macro bursts
                return ReplayVerificationResult(
                    verified = false,
                    expectedScore = engine.score,
                    reason = "Move #$index interval (${move.timestampOffsetMs - lastTimestamp}ms) below human threshold."
                )
            }
            val placement = engine.placePiece(move.slotIndex, move.row, move.col)
            if (placement == null) {
                return ReplayVerificationResult(
                    verified = false,
                    expectedScore = engine.score,
                    reason = "Illegal move #$index (slot=${move.slotIndex}, r=${move.row}, c=${move.col})."
                )
            }
            lastTimestamp = move.timestampOffsetMs
        }

        return if (engine.score == claimedScore) {
            ReplayVerificationResult(true, engine.score, "Exact replay verified (${moves.size} moves).")
        } else {
            ReplayVerificationResult(
                verified = false,
                expectedScore = engine.score,
                reason = "Score mismatch: claimed $claimedScore vs replayed ${engine.score}."
            )
        }
    }

    fun verifyRunnerShooterInputs(
        seed: Long,
        claimedScore: Int,
        inputs: List<RunnerInputSample>,
        totalTicks: Int,
        timeLimitMs: Long = FIXED_MATCH_TIME_LIMIT_MS
    ): ReplayVerificationResult {
        val maxTicks = ((timeLimitMs + CLOCK_GRACE_MS) / RunnerShooterEngine.FIXED_STEP_MS).toInt() + 4
        if (totalTicks < 0 || totalTicks > maxTicks) {
            return ReplayVerificationResult(
                verified = false,
                expectedScore = 0,
                reason = "Tick count ($totalTicks) outside 3-minute limit."
            )
        }
        var lastTick = -1
        for ((index, sample) in inputs.withIndex()) {
            if (sample.tick < 0 || sample.tick > totalTicks) {
                return ReplayVerificationResult(
                    verified = false,
                    expectedScore = 0,
                    reason = "Input #$index tick (${sample.tick}) outside run duration."
                )
            }
            if (lastTick >= 0 && sample.tick < lastTick) {
                return ReplayVerificationResult(
                    verified = false,
                    expectedScore = 0,
                    reason = "Input #$index tick went backwards."
                )
            }
            if (sample.xPermille !in -1000..1000) {
                return ReplayVerificationResult(
                    verified = false,
                    expectedScore = 0,
                    reason = "Input #$index steering position out of road bounds."
                )
            }
            lastTick = sample.tick
        }

        val replayed = RunnerShooterEngine.replayFromInputs(
            seed = seed,
            inputs = inputs,
            totalTicks = totalTicks,
            timeLimitMs = timeLimitMs
        )
        return if (replayed.score == claimedScore) {
            ReplayVerificationResult(true, replayed.score, "Exact Runner Shooter replay verified.")
        } else {
            ReplayVerificationResult(
                verified = false,
                expectedScore = replayed.score,
                reason = "Score mismatch: claimed $claimedScore vs replayed ${replayed.score}."
            )
        }
    }
}
