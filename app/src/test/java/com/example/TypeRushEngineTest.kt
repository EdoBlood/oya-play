package com.example

import com.example.game.typing.TypeRushEngine
import com.example.game.typing.TypeRushEvent
import com.example.game.typing.TypeRushKeyOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeRushEngineTest {

    @Test
    fun sameSeedProducesIdenticalWordAndLaneSequence() {
        val engineA = TypeRushEngine(randomSeed = 424242L, timeLimitMs = 180_000L)
        val engineB = TypeRushEngine(randomSeed = 424242L, timeLimitMs = 180_000L)

        repeat(8) {
            val wordA = engineA.activeWords.first()
            val wordB = engineB.activeWords.first()
            assertEquals(wordA.text, wordB.text)
            assertEquals(wordA.lane, wordB.lane)
            assertEquals(wordA.xNorm, wordB.xNorm, 0.0001f)

            wordA.text.forEach { engineA.onCharacterInput(it) }
            wordB.text.forEach { engineB.onCharacterInput(it) }
            engineA.step(100L)
            engineB.step(100L)
        }
    }

    @Test
    fun typingExactWordAwardsScoreIncrementsStreakAndComputesWpm() {
        val engine = TypeRushEngine(randomSeed = 999L, timeLimitMs = 180_000L)
        val target = engine.activeWords.first()
        repeat(12) { engine.step(100L) }

        var lastOutcome = TypeRushKeyOutcome.IGNORED
        var pointsAwarded = 0
        target.text.forEach { ch ->
            val res = engine.onCharacterInput(ch)
            lastOutcome = res.outcome
            pointsAwarded = res.pointsAwarded
        }

        assertEquals(TypeRushKeyOutcome.WORD_COMPLETED, lastOutcome)
        assertTrue(pointsAwarded > 0)
        assertEquals(pointsAwarded, engine.score)
        assertEquals(1, engine.wordsCompleted)
        assertEquals(1, engine.currentStreak)
        assertEquals(100, engine.accuracyPercent)
        assertTrue(engine.currentWpm > 0)
    }

    @Test
    fun typoFlashesErrorAndBreaksStreakWithoutJammingLock() {
        val engine = TypeRushEngine(randomSeed = 777L, timeLimitMs = 180_000L)
        val first = engine.activeWords.first()
        first.text.forEach { engine.onCharacterInput(it) }
        assertEquals(1, engine.currentStreak)

        // Advance so a fresh word is definitely on screen
        engine.step(100L)
        val next = engine.activeWords.first()
        val firstRes = engine.onCharacterInput(next.text.first())
        assertEquals(TypeRushKeyOutcome.CHAR_CORRECT, firstRes.outcome)
        assertEquals(next.id, engine.lockedWordId)

        val expectedSecond = next.text[1]
        val wrongChar = if (expectedSecond == 'z') 'q' else 'z'
        val typoRes = engine.onCharacterInput(wrongChar)

        assertEquals(TypeRushKeyOutcome.CHAR_TYPO, typoRes.outcome)
        assertEquals(0, engine.currentStreak)
        assertEquals(1, engine.typoCount)
        assertTrue(engine.accuracyPercent < 100)
        // Word stays locked at the matched prefix so player can recover cleanly
        assertEquals(next.id, engine.lockedWordId)
        assertEquals(1, engine.lockedWord?.matchedCount)
        assertTrue((engine.lockedWord?.typoFlashMs ?: 0L) > 0L)

        // Finish typing remaining letters
        for (i in 1 until next.text.length) {
            engine.onCharacterInput(next.text[i])
        }
        assertEquals(2, engine.wordsCompleted)
        assertNull(engine.lockedWordId)
    }

    @Test
    fun fiveConsecutiveCleanWordsActivatesOverclock() {
        val engine = TypeRushEngine(randomSeed = 12345L, timeLimitMs = 180_000L)
        repeat(5) {
            if (engine.activeWords.isEmpty()) engine.step(100L)
            val target = engine.activeWords.first()
            target.text.forEach { engine.onCharacterInput(it) }
            engine.step(100L)
        }
        assertEquals(5, engine.currentStreak)
        assertTrue(engine.isOverclockActive)
    }

    @Test
    fun wordsCrossingDangerLineCostHeartsAndEndGameAfterThreeMisses() {
        val engine = TypeRushEngine(randomSeed = 2025L, timeLimitMs = 180_000L)
        var missedEvents = 0

        var steps = 0
        while (!engine.isGameOver && steps < 600) {
            engine.step(100L)
            missedEvents += engine.drainEvents().count { it is TypeRushEvent.WordMissed }
            steps += 1
        }

        assertTrue(engine.isGameOver)
        assertEquals("out_of_lives", engine.endReason)
        assertEquals(0, engine.livesLeft)
        assertEquals(3, engine.wordsMissed)
        assertEquals(3, missedEvents)
    }

    @Test
    fun speedRampsUpAtHalfwayAndFinalThirtySeconds() {
        val engine = TypeRushEngine(randomSeed = 31415L, timeLimitMs = 180_000L)
        assertEquals(1, engine.speedTier)
        assertEquals(1.0f, engine.speedMultiplier, 0.001f)

        var sawTier2Event = false
        var sawTier3Event = false

        // Keep clearing words so lives stay intact while advancing to 1:30 remaining (90s elapsed)
        repeat(920) {
            engine.activeWords.minByOrNull { -it.yNorm }?.let { word ->
                if (word.yNorm > 0.55f) {
                    word.text.forEach { engine.onCharacterInput(it) }
                }
            }
            engine.step(100L)
            engine.drainEvents().forEach { ev ->
                if (ev is TypeRushEvent.SpeedTierChanged && ev.tier == 2) sawTier2Event = true
            }
        }

        assertTrue(sawTier2Event)
        assertEquals(2, engine.speedTier)
        assertEquals(1.2f, engine.speedMultiplier, 0.001f)

        // Advance past 0:30 remaining (150s elapsed)
        repeat(620) {
            engine.activeWords.minByOrNull { -it.yNorm }?.let { word ->
                if (word.yNorm > 0.55f) {
                    word.text.forEach { engine.onCharacterInput(it) }
                }
            }
            engine.step(100L)
            engine.drainEvents().forEach { ev ->
                if (ev is TypeRushEvent.SpeedTierChanged && ev.tier == 3) sawTier3Event = true
            }
        }

        assertTrue(sawTier3Event)
        assertEquals(3, engine.speedTier)
        assertEquals(1.5f, engine.speedMultiplier, 0.001f)
    }

    @Test
    fun backspaceStepsBackMatchedPrefixAndUnlocksAtZero() {
        val engine = TypeRushEngine(randomSeed = 888L, timeLimitMs = 180_000L)
        val word = engine.activeWords.first()
        engine.onCharacterInput(word.text.first())
        assertNotNull(engine.lockedWordId)
        assertEquals(1, engine.lockedWord?.matchedCount)

        assertTrue(engine.onBackspace())
        assertNull(engine.lockedWordId)
        assertFalse(engine.onBackspace())
    }

    @Test
    fun timerExpirationAppliesAccuracyAndWpmBonuses() {
        val engine = TypeRushEngine(randomSeed = 2026L, timeLimitMs = 2_000L)
        val word = engine.activeWords.first()
        repeat(10) { engine.step(100L) }
        word.text.forEach { engine.onCharacterInput(it) }
        val scoreBeforeBonus = engine.score

        var ended = false
        repeat(20) {
            if (!ended) ended = engine.step(100L)
        }
        assertTrue(ended)
        assertTrue(engine.isGameOver)
        assertEquals("time_up", engine.endReason)
        assertEquals(0L, engine.remainingTimeMs)
        assertTrue(engine.score > scoreBeforeBonus)
    }
}
