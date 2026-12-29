package com.example

import com.example.game.balloon.BALLOON_MAX_LIVES
import com.example.game.balloon.BalloonType
import com.example.game.balloon.FREEZE_DURATION_MS
import com.example.game.balloon.PopBalloonEngine
import com.example.game.balloon.SURVIVAL_BONUS_PER_LIFE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopBalloonEngineTest {

    @Test
    fun sameSeedProducesIdenticalInitialAndSpawnedWaves() {
        val engineA = PopBalloonEngine(randomSeed = 88888L, timeLimitMs = 60_000L)
        val engineB = PopBalloonEngine(randomSeed = 88888L, timeLimitMs = 60_000L)

        repeat(40) {
            engineA.step(50L)
            engineB.step(50L)
        }

        assertEquals(engineA.balloons.size, engineB.balloons.size)
        engineA.balloons.zip(engineB.balloons).forEach { (a, b) ->
            assertEquals(a.type, b.type)
            assertEquals(a.baseXNorm, b.baseXNorm, 0.0001f)
            assertEquals(a.yNorm, b.yNorm, 0.0001f)
        }
    }

    @Test
    fun poppingGoldAndNormalBalloonsBuildsScoreComboAndAccuracy() {
        val engine = PopBalloonEngine(randomSeed = 111L, timeLimitMs = 60_000L)
        engine.balloons.clear()
        engine.debugAddBalloonForTest(BalloonType.NEON_LIME, xNorm = 0.3f, yNorm = 0.5f)
        engine.debugAddBalloonForTest(BalloonType.GOLD_STAR, xNorm = 0.7f, yNorm = 0.5f)

        val first = engine.onTap(0.3f, 0.5f)
        assertTrue(first.hit)
        assertEquals(1, engine.combo)
        assertEquals(1, engine.poppedCount)

        val second = engine.onTap(0.7f, 0.5f)
        assertTrue(second.hit)
        assertEquals(2, engine.combo)
        assertEquals(2, engine.poppedCount)
        assertEquals(1, engine.goldPoppedCount)
        assertEquals(100, engine.accuracyPercent)
        assertTrue(second.pointsDelta > first.pointsDelta)
    }

    @Test
    fun freezeClockPowerUpActivatesSlowMotionWindow() {
        val engine = PopBalloonEngine(randomSeed = 222L, timeLimitMs = 60_000L)
        engine.balloons.clear()
        engine.debugAddBalloonForTest(BalloonType.FREEZE_CLOCK, xNorm = 0.5f, yNorm = 0.5f)

        val res = engine.onTap(0.5f, 0.5f)
        assertTrue(res.triggeredFreeze)
        assertTrue(engine.isFreezeActive)
        assertEquals(FREEZE_DURATION_MS, engine.freezeRemainingMs)
        assertEquals(1, engine.powerUpsUsed)
    }

    @Test
    fun megaBurstPopsAllSafeBalloonsAndLeavesHazards() {
        val engine = PopBalloonEngine(randomSeed = 333L, timeLimitMs = 60_000L)
        engine.balloons.clear()
        engine.debugAddBalloonForTest(BalloonType.NEON_ORANGE, xNorm = 0.2f, yNorm = 0.4f)
        engine.debugAddBalloonForTest(BalloonType.GOLD_STAR, xNorm = 0.8f, yNorm = 0.4f)
        engine.debugAddBalloonForTest(BalloonType.SPIKE_HAZARD, xNorm = 0.5f, yNorm = 0.2f)
        engine.debugAddBalloonForTest(BalloonType.MEGA_BURST, xNorm = 0.5f, yNorm = 0.6f)

        val res = engine.onTap(0.5f, 0.6f)
        assertTrue(res.triggeredMegaBurst)
        assertEquals(2, res.chainPopped.size)
        assertEquals(1, engine.balloons.size)
        assertTrue(engine.balloons.first().isHazard)
        assertEquals(3, engine.poppedCount)
    }

    @Test
    fun hittingThreeSpikeHazardsEndsMatchWithZeroLives() {
        val engine = PopBalloonEngine(randomSeed = 444L, timeLimitMs = 60_000L)
        engine.balloons.clear()
        repeat(BALLOON_MAX_LIVES) { idx ->
            engine.debugAddBalloonForTest(BalloonType.SPIKE_HAZARD, xNorm = 0.2f + idx * 0.25f, yNorm = 0.5f)
        }

        val h1 = engine.onTap(0.2f, 0.5f)
        assertTrue(h1.tookDamage)
        assertFalse(h1.gameEnded)
        assertEquals(2, engine.lives)

        engine.onTap(0.45f, 0.5f)
        val h3 = engine.onTap(0.7f, 0.5f)
        assertTrue(h3.tookDamage)
        assertTrue(h3.gameEnded)
        assertTrue(engine.isGameOver)
        assertEquals(0, engine.lives)
    }

    @Test
    fun survivingTimerAwardsLifeSurvivalBonus() {
        val engine = PopBalloonEngine(randomSeed = 555L, timeLimitMs = 1_000L)
        engine.balloons.clear()
        var ended = false
        repeat(20) {
            if (!ended) ended = engine.step(60L)
        }
        assertTrue(ended)
        assertTrue(engine.isGameOver)
        assertEquals(BALLOON_MAX_LIVES * SURVIVAL_BONUS_PER_LIFE, engine.score)
    }

    @Test
    fun powerUpsStayRareAcrossSustainedRun() {
        val engine = PopBalloonEngine(randomSeed = 99999L, timeLimitMs = 60_000L)
        val seenIds = mutableSetOf<Int>()
        var powerUpCount = 0
        repeat(600) {
            engine.step(50L)
            engine.balloons.forEach { b ->
                if (seenIds.add(b.id) && b.isPowerUp) {
                    powerUpCount += 1
                }
            }
        }
        assertTrue("Expected at least 30 balloons spawned, got ${seenIds.size}", seenIds.size >= 30)
        assertTrue("Expected rare power-ups (<= 4 in 30s), got $powerUpCount", powerUpCount <= 4)
    }
}
