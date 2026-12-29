package com.example

import com.example.game.anticheat.OyaReplayVerifier
import com.example.game.runner.RunnerEntity
import com.example.game.runner.RunnerEntityKind
import com.example.game.runner.RunnerEvent
import com.example.game.runner.RunnerInputSample
import com.example.game.runner.RunnerShooterEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunnerShooterEngineTest {

    @Test
    fun sameSeedProducesIdenticalWaveSequence() {
        val e1 = RunnerShooterEngine(randomSeed = 777L, timeLimitMs = 60_000L)
        val e2 = RunnerShooterEngine(randomSeed = 777L, timeLimitMs = 60_000L)

        repeat(240) {
            e1.stepFixedTick()
            e2.stepFixedTick()
        }

        assertEquals(
            e1.entities.map { Triple(it.kind, it.hp, it.cashValue) },
            e2.entities.map { Triple(it.kind, it.hp, it.cashValue) }
        )
        assertEquals(e1.score, e2.score)
        assertEquals(e1.kills, e2.kills)
        assertEquals(e1.cashCollected, e2.cashCollected)
    }

    @Test
    fun enemyKillScoringFollowsTenPlusFiveTimesCombo() {
        val engine = RunnerShooterEngine(randomSeed = 42L, timeLimitMs = 180_000L)
        engine.entities.clear()
        engine.entities.add(
            RunnerEntity(
                id = 1,
                kind = RunnerEntityKind.ENEMY_RUNNER,
                xNorm = 0f,
                zDepth = 0.25f,
                hp = 1,
                maxHp = 1
            )
        )
        engine.entities.add(
            RunnerEntity(
                id = 2,
                kind = RunnerEntityKind.ENEMY_RUNNER,
                xNorm = 0f,
                zDepth = 0.50f,
                hp = 1,
                maxHp = 1
            )
        )

        var defeatedEvents = 0
        repeat(40) {
            val ev = engine.stepFixedTick()
            defeatedEvents += ev.count { it is RunnerEvent.EnemyDefeated }
        }

        assertEquals(2, defeatedEvents)
        assertEquals(2, engine.kills)
        assertEquals(2, engine.combo)
        assertEquals(2, engine.longestCombo)
        // Kill 1: 10 + 5*1 = 15; Kill 2: 10 + 5*2 = 20 -> Total = 35
        assertEquals(35, engine.score)
    }

    @Test
    fun barrelDestroyAwardsFivePointsAndDropsCashPickup() {
        val engine = RunnerShooterEngine(randomSeed = 11L, timeLimitMs = 180_000L)
        engine.entities.clear()
        engine.entities.add(
            RunnerEntity(
                id = 10,
                kind = RunnerEntityKind.BARREL,
                xNorm = 0f,
                zDepth = 0.22f,
                hp = 1,
                maxHp = 1,
                cashValue = 25
            )
        )

        var barrelBroken = false
        var cashPicked = false
        repeat(80) {
            val ev = engine.stepFixedTick()
            if (ev.any { it is RunnerEvent.BarrelDestroyed && it.points == 5 && it.cashDropped == 25 }) {
                barrelBroken = true
            }
            if (ev.any { it is RunnerEvent.CashCollected && it.value == 25 }) {
                cashPicked = true
            }
        }

        assertTrue("Expected barrel to break", barrelBroken)
        assertTrue("Expected cash pickup from broken barrel", cashPicked)
        assertEquals(1, engine.barrelsDestroyed)
        assertEquals(25, engine.cashCollected)
        // 5 pts barrel + 25 cash pickup (plus ignore any later wave hits if none reached)
        assertTrue(engine.score >= 30)
    }

    @Test
    fun gateBreakDropsCashAndAddsToScore() {
        val engine = RunnerShooterEngine(randomSeed = 19L, timeLimitMs = 180_000L)
        engine.entities.clear()
        engine.entities.add(
            RunnerEntity(
                id = 20,
                kind = RunnerEntityKind.GATE_PANEL,
                xNorm = 0f,
                zDepth = 0.25f,
                hp = 1,
                maxHp = 1,
                halfWidth = 0.28f,
                cashValue = 30
            )
        )

        var gateBroken = false
        var cashPicked = false
        repeat(80) {
            val ev = engine.stepFixedTick()
            if (ev.any { it is RunnerEvent.GateBroken && it.cashDropped == 30 }) gateBroken = true
            if (ev.any { it is RunnerEvent.CashCollected && it.value == 30 }) cashPicked = true
        }

        assertTrue("Expected numbered gate to break", gateBroken)
        assertTrue("Expected cash drop from gate", cashPicked)
        assertEquals(1, engine.gatesBroken)
        assertEquals(30, engine.cashCollected)
    }

    @Test
    fun hitResetsComboAndShieldAbsorbsFirst() {
        val engine = RunnerShooterEngine(randomSeed = 99L, timeLimitMs = 180_000L)
        engine.entities.clear()

        // Build combo first
        engine.entities.add(RunnerEntity(1, RunnerEntityKind.ENEMY_RUNNER, 0f, 0.22f, hp = 1, maxHp = 1))
        repeat(20) { engine.stepFixedTick() }
        assertTrue(engine.combo >= 1)

        // Pick up auto shield
        engine.entities.clear()
        engine.entities.add(RunnerEntity(2, RunnerEntityKind.POWER_SHIELD, 0f, 0.05f, hp = 1, maxHp = 1))
        engine.stepFixedTick()
        assertTrue(engine.hasShield)

        // Enemy reaches hero -> shield absorbs without losing heart or combo
        engine.entities.add(RunnerEntity(3, RunnerEntityKind.ENEMY_RUNNER, 0f, 0.05f, hp = 5, maxHp = 5))
        val shieldEvents = engine.stepFixedTick()
        assertTrue(shieldEvents.any { it is RunnerEvent.ShieldAbsorbed })
        assertFalse(engine.hasShield)
        assertEquals(3, engine.lives)
        assertTrue(engine.combo >= 1)

        // Wait out invulnerability then take unshielded hit -> resets combo & loses 1 heart
        repeat(50) { engine.stepFixedTick() }
        engine.entities.clear()
        engine.entities.add(RunnerEntity(4, RunnerEntityKind.ENEMY_RUNNER, 0f, 0.05f, hp = 5, maxHp = 5))
        val hitEvents = engine.stepFixedTick()
        assertTrue(hitEvents.any { it is RunnerEvent.PlayerHit })
        assertEquals(2, engine.lives)
        assertEquals(0, engine.combo)
    }

    @Test
    fun survivalBonusAwardsHundredPerRemainingHeartAtTimeUp() {
        val engine = RunnerShooterEngine(randomSeed = 505L, timeLimitMs = 320L)
        engine.entities.clear()
        var ended: RunnerEvent.GameEnded? = null
        while (!engine.isGameOver) {
            val ev = engine.stepFixedTick()
            ended = ev.filterIsInstance<RunnerEvent.GameEnded>().firstOrNull() ?: ended
        }
        assertEquals("time_up", engine.endReason)
        assertEquals(300, engine.survivalBonusAwarded)
        assertEquals(300, ended?.survivalBonus)
        assertTrue(engine.score >= 300)
    }

    @Test
    fun replayVerifierAcceptsValidInputLogAndRejectsTamperedScore() {
        val seed = 202607L
        val live = RunnerShooterEngine(randomSeed = seed, timeLimitMs = 10_000L)
        for (t in 0 until 220) {
            if (t == 25) live.steerBy(0.35f)
            if (t == 90) live.steerBy(-0.65f)
            if (t == 150) live.steerBy(0.45f)
            live.stepFixedTick()
            if (live.isGameOver) break
        }
        val encoded = live.encodeInputLog()
        val ok = OyaReplayVerifier.verify(
            gameId = "runner_shooter",
            seed = seed,
            claimedScore = live.score,
            timePlayedMs = live.activePlayTimeMs,
            tapCount = 3,
            extra = mapOf(
                "inputLog" to encoded,
                "totalTicks" to live.tickCount
            ),
            timeLimitMs = 10_000L
        )
        assertTrue("Expected exact replay to verify: ${ok.reason}", ok.verified)

        val tampered = OyaReplayVerifier.verify(
            gameId = "runner_shooter",
            seed = seed,
            claimedScore = live.score + 50,
            timePlayedMs = live.activePlayTimeMs,
            tapCount = 3,
            extra = mapOf(
                "inputLog" to encoded,
                "totalTicks" to live.tickCount
            ),
            timeLimitMs = 10_000L
        )
        assertFalse("Expected tampered score to fail replay check", tampered.verified)
        assertEquals(live.score, tampered.expectedScore)

        val discarded = OyaReplayVerifier.verify(
            gameId = "runner_shooter",
            seed = seed,
            claimedScore = live.score,
            timePlayedMs = live.activePlayTimeMs,
            tapCount = 3,
            extra = mapOf(
                "discarded" to "true",
                "inputLog" to encoded,
                "totalTicks" to live.tickCount
            ),
            timeLimitMs = 10_000L
        )
        assertFalse("Expected disconnected discarded run to be rejected", discarded.verified)
    }

    @Test
    fun inputSampleEncodingRoundTripsCleanly() {
        val samples = listOf(RunnerInputSample(0, -450), RunnerInputSample(12, 0), RunnerInputSample(44, 620))
        val encoded = RunnerInputSample.encodeList(samples)
        assertEquals(samples, RunnerInputSample.decodeList(encoded))
    }
}
