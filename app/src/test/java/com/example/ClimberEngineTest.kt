package com.example

import com.example.game.climber.BANANA_SHIELD_DURATION_MS
import com.example.game.climber.CLIMBER_MAX_LIVES
import com.example.game.climber.ClimberEngine
import com.example.game.climber.ClimberItem
import com.example.game.climber.ClimberItemType
import com.example.game.climber.ClimberObstacle
import com.example.game.climber.ClimberObstacleType
import com.example.game.climber.PEPPER_BOOST_DURATION_MS
import com.example.game.climber.PEPPER_BOOST_END_BONUS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimberEngineTest {

    @Test
    fun sameSeedProducesIdenticalBuildingLayoutAndSpawns() {
        val a = ClimberEngine(randomSeed = 777_888L)
        val b = ClimberEngine(randomSeed = 777_888L)

        assertEquals(a.items.size, b.items.size)
        assertEquals(a.obstacles.size, b.obstacles.size)
        assertEquals(
            a.items.map { Triple(it.lane, it.heightM, it.type) },
            b.items.map { Triple(it.lane, it.heightM, it.type) }
        )
        assertEquals(
            a.obstacles.map { Triple(it.baseLane, it.heightM, it.type) },
            b.obstacles.map { Triple(it.baseLane, it.heightM, it.type) }
        )
    }

    @Test
    fun laneMovementClampsWithinThreeLanes() {
        val engine = ClimberEngine(randomSeed = 101L)
        assertEquals(1, engine.playerLane)
        assertTrue(engine.moveLeft())
        assertEquals(0, engine.playerLane)
        assertFalse(engine.moveLeft())
        assertEquals(0, engine.playerLane)
        assertTrue(engine.moveRight())
        assertTrue(engine.moveRight())
        assertEquals(2, engine.playerLane)
        assertFalse(engine.moveRight())
    }

    @Test
    fun bananaShieldAutoActivatesAndAbsorbsOneObstacleHit() {
        val engine = ClimberEngine(randomSeed = 202L)
        engine.items.clear()
        engine.obstacles.clear()
        engine.items.add(ClimberItem(id = 9001, lane = 1, heightM = 0.5f, type = ClimberItemType.BANANA_SHIELD))
        engine.obstacles.add(
            ClimberObstacle(
                id = 9002,
                baseLane = 1,
                spanLanes = 1,
                heightM = 2.6f,
                type = ClimberObstacleType.LASER_BEAM,
                phaseOffset = 0f,
                speedFactor = 1f
            )
        )

        val pickEvent = engine.step(60L)
        assertTrue(pickEvent.collectedItems.any { it.type == ClimberItemType.BANANA_SHIELD })
        assertTrue(engine.isBananaShieldActive)
        assertEquals(BANANA_SHIELD_DURATION_MS, engine.bananaShieldRemainingMs)

        // Advance into the laser beam
        var absorbed = false
        repeat(10) {
            val ev = engine.step(60L)
            if (ev.shieldAbsorbedHit) absorbed = true
        }
        assertTrue("Banana shield should absorb obstacle hit", absorbed)
        assertFalse("Shield should be consumed after absorbing hit", engine.isBananaShieldActive)
        assertEquals(CLIMBER_MAX_LIVES, engine.lives)
    }

    @Test
    fun pepperBoostFliesInvincibleCollectsItemsAndAwards150BonusAtEnd() {
        val engine = ClimberEngine(randomSeed = 303L)
        engine.items.clear()
        engine.obstacles.clear()
        engine.items.add(ClimberItem(id = 9101, lane = 1, heightM = 0.5f, type = ClimberItemType.PEPPER_BOOST))
        // Orb in lane 0 should be auto-collected during Pepper Boost
        engine.items.add(ClimberItem(id = 9102, lane = 0, heightM = 12.0f, type = ClimberItemType.NEON_ORB))
        engine.obstacles.add(
            ClimberObstacle(
                id = 9103,
                baseLane = 1,
                spanLanes = 1,
                heightM = 10.0f,
                type = ClimberObstacleType.LASER_BEAM,
                phaseOffset = 0f,
                speedFactor = 1f
            )
        )

        engine.step(60L)
        assertTrue(engine.isPepperBoostActive)

        var boostBonusAwarded = false
        val totalTicks = (PEPPER_BOOST_DURATION_MS / 50L).toInt() + 2
        repeat(totalTicks) {
            // Remove any extra generated power-ups so we test the single 5s boost ending cleanly
            engine.items.removeAll { it.type == ClimberItemType.PEPPER_BOOST && it.id != 9101 }
            val ev = engine.step(50L)
            if (ev.pepperBoostEndedBonusAwarded) boostBonusAwarded = true
        }

        assertTrue(boostBonusAwarded)
        assertTrue(engine.powerUpBonusPoints >= PEPPER_BOOST_END_BONUS)
        assertEquals(CLIMBER_MAX_LIVES, engine.lives)
        assertTrue("Orb in adjacent lane should be magnetized during boost", engine.itemsCollected >= 1)
    }

    @Test
    fun timerExpirationEndsMatchAndAwardsSurvivalBonus() {
        val engine = ClimberEngine(randomSeed = 404L, timeLimitMs = 500L)
        engine.items.clear()
        engine.obstacles.clear()

        repeat(12) {
            engine.step(50L)
        }
        assertTrue(engine.isGameOver)
        assertEquals("time_up", engine.endReason)
        assertTrue(engine.survivalBonusPoints > 0)
    }
}
