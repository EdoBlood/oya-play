package com.example.game.runner

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

enum class RunnerEntityKind {
    ENEMY_RUNNER,
    BARREL,
    GATE_PANEL,
    CASH_PICKUP,
    POWER_RAPID,
    POWER_SHIELD,
    POWER_MAGNET
}

data class RunnerEntity(
    val id: Int,
    val kind: RunnerEntityKind,
    /** Horizontal position in road space: -1f (left curb) .. +1f (right curb). */
    var xNorm: Float,
    /** Normalized depth: 0f (at hero) .. 1f (horizon). */
    var zDepth: Float,
    var hp: Int,
    val maxHp: Int,
    /** Half-width in road space for collisions and rendering. */
    val halfWidth: Float = 0.22f,
    /** Cash value for CASH_PICKUP, or cash dropped when BARREL / GATE_PANEL breaks. */
    val cashValue: Int = 0,
    var hitFlashMs: Float = 0f,
    val phaseSeed: Float = 0f,
    val speedMult: Float = 1f
) {
    val isEnemy: Boolean get() = kind == RunnerEntityKind.ENEMY_RUNNER
    val isBarrel: Boolean get() = kind == RunnerEntityKind.BARREL
    val isGate: Boolean get() = kind == RunnerEntityKind.GATE_PANEL
    val isCash: Boolean get() = kind == RunnerEntityKind.CASH_PICKUP
    val isPowerUp: Boolean
        get() = kind == RunnerEntityKind.POWER_RAPID ||
            kind == RunnerEntityKind.POWER_SHIELD ||
            kind == RunnerEntityKind.POWER_MAGNET
    val isShootable: Boolean get() = isEnemy || isBarrel || isGate
    val isHazard: Boolean get() = isEnemy || isBarrel
}

data class RunnerBullet(
    val id: Int,
    var xNorm: Float,
    var zDepth: Float,
    val damage: Int,
    val isPowered: Boolean = false
)

data class RunnerInputSample(
    val tick: Int,
    /** Encoded player xNorm in [-1000..1000]. */
    val xPermille: Int
) {
    companion object {
        fun encodeList(samples: List<RunnerInputSample>): String =
            samples.joinToString(";") { "${it.tick}:${it.xPermille}" }

        fun decodeList(encoded: String): List<RunnerInputSample> {
            if (encoded.isBlank()) return emptyList()
            val out = mutableListOf<RunnerInputSample>()
            for (token in encoded.split(';')) {
                val sep = token.indexOf(':')
                if (sep <= 0 || sep >= token.lastIndex) continue
                val tick = token.substring(0, sep).toIntOrNull() ?: continue
                val x = token.substring(sep + 1).toIntOrNull() ?: continue
                if (tick < 0 || x !in -1000..1000) continue
                out.add(RunnerInputSample(tick, x))
            }
            return out
        }
    }
}

sealed interface RunnerEvent {
    data class EntityDamaged(
        val xNorm: Float,
        val zDepth: Float,
        val damage: Int,
        val kind: RunnerEntityKind
    ) : RunnerEvent

    data class EnemyDefeated(
        val xNorm: Float,
        val zDepth: Float,
        val points: Int,
        val combo: Int
    ) : RunnerEvent

    data class BarrelDestroyed(
        val xNorm: Float,
        val zDepth: Float,
        val points: Int,
        val cashDropped: Int
    ) : RunnerEvent

    data class GateBroken(
        val xNorm: Float,
        val zDepth: Float,
        val cashDropped: Int
    ) : RunnerEvent

    data class CashCollected(
        val xNorm: Float,
        val zDepth: Float,
        val value: Int
    ) : RunnerEvent

    data class PowerUpCollected(
        val xNorm: Float,
        val zDepth: Float,
        val kind: RunnerEntityKind
    ) : RunnerEvent

    data class ShieldAbsorbed(val xNorm: Float) : RunnerEvent
    data class PlayerHit(val xNorm: Float, val livesLeft: Int) : RunnerEvent
    data object ShotFired : RunnerEvent
    data class GameEnded(val endReason: String, val survivalBonus: Int) : RunnerEvent
}

/**
 * Pure, deterministic third-person Runner Shooter simulation.
 *
 * - Continuous horizontal steering in road space (`-1f..+1f`).
 * - Auto-fire runs constantly; player only drags left/right.
 * - Fixed 3-minute countdown (180_000L ms). Ends at 0ms or 0 hearts.
 * - Exact scoring:
 *   - Enemy defeated: 10 + 5 * combo
 *   - Barrel destroyed: 5 (+ cash dropped on pickup)
 *   - Cash pickup: +value to score and cashCollected
 *   - Survive 3:00: +100 per remaining heart
 */
class RunnerShooterEngine(
    val randomSeed: Long,
    val timeLimitMs: Long = FIXED_TIME_LIMIT_MS,
    val maxLives: Int = 3
) {
    private val rng = Random(randomSeed)

    var score: Int = 0
        private set
    var cashCollected: Int = 0
        private set
    var kills: Int = 0
        private set
    var barrelsDestroyed: Int = 0
        private set
    var gatesBroken: Int = 0
        private set
    var combo: Int = 0
        private set
    var longestCombo: Int = 0
        private set
    var powerUpsCollected: Int = 0
        private set
    var lives: Int = maxLives
        private set
    var survivalBonusAwarded: Int = 0
        private set
    var endReason: String = ""
        private set

    var remainingMs: Long = timeLimitMs.coerceAtMost(FIXED_TIME_LIMIT_MS)
        private set
    var activePlayTimeMs: Long = 0L
        private set
    var tickCount: Int = 0
        private set
    var isGameOver: Boolean = false
        private set

    /** Hero horizontal position in road space (-PLAYABLE_X..+PLAYABLE_X). */
    var playerXNorm: Float = 0f
        private set
    var playerTilt: Float = 0f
        private set
    var runPhase: Float = 0f
        private set

    // Automatic power-ups (no buttons)
    var hasShield: Boolean = false
        private set
    var rapidFireRemainingMs: Long = 0L
        private set
    var magnetRemainingMs: Long = 0L
        private set
    var invulnerableRemainingMs: Long = 0L
        private set

    // Camera/visual feel
    var roadScroll: Float = 0f
        private set
    var screenShake: Float = 0f
        private set
    var hitFlashAlpha: Float = 0f
        private set

    val entities: MutableList<RunnerEntity> = mutableListOf()
    val bullets: MutableList<RunnerBullet> = mutableListOf()
    val inputSamples: MutableList<RunnerInputSample> = mutableListOf()

    private var nextEntityId: Int = 1
    private var nextBulletId: Int = 1
    private var fireAccumSec: Float = 0.08f
    private var spawnAccumSec: Float = 0.25f
    private var waveIndex: Int = 0
    private var lastRecordedXPermille: Int = 0
    private var lastRecordedTick: Int = -1
    private var desiredXPermille: Int = 0

    val isRapidFireActive: Boolean get() = rapidFireRemainingMs > 0L
    val isMagnetActive: Boolean get() = magnetRemainingMs > 0L

    /** 0f at run start -> 1f at end of 3-minute countdown. */
    val difficultyProgress: Float
        get() = (activePlayTimeMs.toFloat() / timeLimitMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

    /** Move player horizontally by a delta in road space (drag left/right control). */
    fun steerBy(deltaXNorm: Float) {
        if (isGameOver) return
        setPlayerX(playerXNorm + deltaXNorm)
    }

    /** Set player horizontal position directly in road space (-PLAYABLE_X..+PLAYABLE_X). */
    fun setPlayerX(xNorm: Float) {
        if (isGameOver) return
        val clamped = xNorm.coerceIn(-PLAYABLE_X, PLAYABLE_X)
        val permille = (clamped * 1000f).roundToInt().coerceIn(-MAX_X_PERMILLE, MAX_X_PERMILLE)
        desiredXPermille = permille
        val snapped = permille / 1000f
        val delta = snapped - playerXNorm
        playerXNorm = snapped
        playerTilt = (delta * 9f).coerceIn(-1f, 1f)
    }

    private fun recordInputForCurrentTick(force: Boolean = false) {
        if (inputSamples.size >= MAX_INPUT_SAMPLES) return
        val permille = desiredXPermille
        if (force || (permille != lastRecordedXPermille && tickCount != lastRecordedTick)) {
            inputSamples.add(RunnerInputSample(tickCount, permille))
            lastRecordedXPermille = permille
            lastRecordedTick = tickCount
        }
    }

    fun stepFixedTick(): List<RunnerEvent> = step(FIXED_STEP_MS)

    fun step(rawDtMs: Long): List<RunnerEvent> {
        if (isGameOver) return emptyList()
        val dtMs = rawDtMs.coerceIn(1L, 64L)
        val dtSec = dtMs / 1000f
        val events = mutableListOf<RunnerEvent>()

        // Apply and log exact steering position at the start of this tick for 1:1 replay
        playerXNorm = desiredXPermille / 1000f
        recordInputForCurrentTick()

        tickCount += 1
        activePlayTimeMs += dtMs
        remainingMs = (remainingMs - dtMs).coerceAtLeast(0L)

        if (remainingMs <= 0L) {
            isGameOver = true
            endReason = "time_up"
            survivalBonusAwarded = lives.coerceAtLeast(0) * SURVIVAL_BONUS_PER_HEART
            score += survivalBonusAwarded
            events.add(RunnerEvent.GameEnded(endReason, survivalBonusAwarded))
            return events
        }

        // Decay timers and feedback
        if (rapidFireRemainingMs > 0L) {
            rapidFireRemainingMs = (rapidFireRemainingMs - dtMs).coerceAtLeast(0L)
        }
        if (magnetRemainingMs > 0L) {
            magnetRemainingMs = (magnetRemainingMs - dtMs).coerceAtLeast(0L)
        }
        if (invulnerableRemainingMs > 0L) {
            invulnerableRemainingMs = (invulnerableRemainingMs - dtMs).coerceAtLeast(0L)
        }
        screenShake = (screenShake - dtSec * 4.5f).coerceAtLeast(0f)
        hitFlashAlpha = (hitFlashAlpha - dtSec * 3.8f).coerceAtLeast(0f)
        playerTilt *= (1f - (dtSec * 10f).coerceAtMost(0.95f))

        val diff = difficultyProgress
        val scrollSpeed = 0.72f + diff * 0.42f
        roadScroll = (roadScroll + dtSec * scrollSpeed * 1.9f) % 1f
        runPhase = (runPhase + dtSec * (11.5f + diff * 4.0f)) % (Math.PI.toFloat() * 2f)

        // Continuous auto-fire (player never taps to shoot)
        val fireIntervalSec = if (isRapidFireActive) 0.11f else 0.19f
        fireAccumSec += dtSec
        if (fireAccumSec >= fireIntervalSec) {
            fireAccumSec -= fireIntervalSec
            fireAutoBullets()
            events.add(RunnerEvent.ShotFired)
        }

        // Spawn deterministic waves with slowly increasing difficulty
        val spawnIntervalSec = (1.58f - diff * 0.62f).coerceAtLeast(0.86f)
        spawnAccumSec += dtSec
        if (spawnAccumSec >= spawnIntervalSec) {
            spawnAccumSec -= spawnIntervalSec
            spawnWave(diff)
        }

        // Update bullets & resolve collisions against shootable entities
        val bulletSpeed = 1.85f
        val bulletIt = bullets.listIterator()
        while (bulletIt.hasNext()) {
            val b = bulletIt.next()
            val prevZ = b.zDepth
            b.zDepth += bulletSpeed * dtSec
            if (b.zDepth > 1.06f) {
                bulletIt.remove()
                continue
            }

            // Pick closest shootable entity crossed by the bullet path
            var hit: RunnerEntity? = null
            var bestZ = Float.MAX_VALUE
            for (e in entities) {
                if (!e.isShootable) continue
                val zHit = e.zDepth in (prevZ - 0.04f)..(b.zDepth + 0.06f)
                if (!zHit) continue
                val xHit = abs(e.xNorm - b.xNorm) <= (e.halfWidth + 0.055f)
                if (xHit && e.zDepth < bestZ) {
                    bestZ = e.zDepth
                    hit = e
                }
            }

            if (hit != null) {
                bulletIt.remove()
                applyBulletHit(hit, b.damage, events)
            }
        }

        // Update entities & check hero pickup/hazard collisions
        val baseApproach = 0.25f + diff * 0.17f
        val spawnedDrops = mutableListOf<RunnerEntity>()
        val entIt = entities.listIterator()
        while (entIt.hasNext()) {
            val e = entIt.next()
            val moveSpeed = when (e.kind) {
                RunnerEntityKind.ENEMY_RUNNER -> baseApproach * 1.18f * e.speedMult
                RunnerEntityKind.CASH_PICKUP -> baseApproach * 0.92f
                else -> baseApproach * 0.90f
            }
            e.zDepth -= moveSpeed * dtSec
            if (e.hitFlashMs > 0f) {
                e.hitFlashMs = (e.hitFlashMs - dtMs).coerceAtLeast(0f)
            }

            // Gentle magnet attraction on gold cash pickups
            if (e.isCash && e.zDepth < 0.55f) {
                val pullStrength = if (isMagnetActive) 5.2f else if (abs(e.xNorm - playerXNorm) < 0.38f) 1.5f else 0f
                if (pullStrength > 0f) {
                    e.xNorm += (playerXNorm - e.xNorm) * (dtSec * pullStrength).coerceAtMost(1f)
                }
            }

            // Hero collision band
            val nearHeroZ = e.zDepth in -0.02f..0.09f
            val xOverlap = abs(e.xNorm - playerXNorm) <= (e.halfWidth + HERO_HALF_WIDTH)
            if (nearHeroZ && xOverlap) {
                when {
                    e.isCash -> {
                        entIt.remove()
                        cashCollected += e.cashValue
                        score += e.cashValue
                        events.add(RunnerEvent.CashCollected(e.xNorm, 0.04f, e.cashValue))
                    }
                    e.isPowerUp -> {
                        entIt.remove()
                        powerUpsCollected += 1
                        when (e.kind) {
                            RunnerEntityKind.POWER_RAPID -> rapidFireRemainingMs = RAPID_FIRE_DURATION_MS
                            RunnerEntityKind.POWER_SHIELD -> hasShield = true
                            RunnerEntityKind.POWER_MAGNET -> magnetRemainingMs = MAGNET_DURATION_MS
                            else -> Unit
                        }
                        events.add(RunnerEvent.PowerUpCollected(e.xNorm, 0.04f, e.kind))
                    }
                    e.isHazard -> {
                        entIt.remove()
                        if (invulnerableRemainingMs <= 0L) {
                            if (hasShield) {
                                hasShield = false
                                invulnerableRemainingMs = 700L
                                screenShake = maxOf(screenShake, 0.45f)
                                events.add(RunnerEvent.ShieldAbsorbed(playerXNorm))
                            } else {
                                lives = (lives - 1).coerceAtLeast(0)
                                combo = 0
                                invulnerableRemainingMs = 1_150L
                                screenShake = 0.95f
                                hitFlashAlpha = 0.65f
                                events.add(RunnerEvent.PlayerHit(playerXNorm, lives))
                                if (lives <= 0) {
                                    isGameOver = true
                                    endReason = "out_of_lives"
                                    events.add(RunnerEvent.GameEnded(endReason, 0))
                                    return events
                                }
                            }
                        }
                    }
                    e.isGate -> {
                        // Passing through an unbroken gate simply clears it behind the hero
                        entIt.remove()
                    }
                }
            } else if (e.zDepth < -0.10f) {
                entIt.remove()
            }
        }

        if (spawnedDrops.isNotEmpty()) {
            entities.addAll(spawnedDrops)
        }

        return events
    }

    private fun fireAutoBullets() {
        if (isRapidFireActive) {
            bullets.add(
                RunnerBullet(
                    id = nextBulletId++,
                    xNorm = (playerXNorm - 0.09f).coerceIn(-PLAYABLE_X, PLAYABLE_X),
                    zDepth = 0.04f,
                    damage = 2,
                    isPowered = true
                )
            )
            bullets.add(
                RunnerBullet(
                    id = nextBulletId++,
                    xNorm = (playerXNorm + 0.09f).coerceIn(-PLAYABLE_X, PLAYABLE_X),
                    zDepth = 0.04f,
                    damage = 2,
                    isPowered = true
                )
            )
        } else {
            bullets.add(
                RunnerBullet(
                    id = nextBulletId++,
                    xNorm = playerXNorm,
                    zDepth = 0.04f,
                    damage = 1,
                    isPowered = false
                )
            )
        }
    }

    private fun applyBulletHit(target: RunnerEntity, damage: Int, events: MutableList<RunnerEvent>) {
        target.hp = (target.hp - damage).coerceAtLeast(0)
        target.hitFlashMs = 85f
        events.add(RunnerEvent.EntityDamaged(target.xNorm, target.zDepth, damage, target.kind))

        if (target.hp > 0) return

        entities.remove(target)
        when (target.kind) {
            RunnerEntityKind.ENEMY_RUNNER -> {
                kills += 1
                combo += 1
                if (combo > longestCombo) longestCombo = combo
                val pts = ENEMY_KILL_BASE_PTS + COMBO_BONUS_PER_KILL * combo
                score += pts
                screenShake = maxOf(screenShake, 0.25f)
                events.add(RunnerEvent.EnemyDefeated(target.xNorm, target.zDepth, pts, combo))
            }
            RunnerEntityKind.BARREL -> {
                barrelsDestroyed += 1
                score += BARREL_DESTROY_PTS
                screenShake = maxOf(screenShake, 0.22f)
                spawnCashDrop(target.xNorm, target.zDepth, target.cashValue)
                events.add(RunnerEvent.BarrelDestroyed(target.xNorm, target.zDepth, BARREL_DESTROY_PTS, target.cashValue))
            }
            RunnerEntityKind.GATE_PANEL -> {
                gatesBroken += 1
                screenShake = maxOf(screenShake, 0.18f)
                spawnCashDrop(target.xNorm, target.zDepth, target.cashValue)
                events.add(RunnerEvent.GateBroken(target.xNorm, target.zDepth, target.cashValue))
            }
            else -> Unit
        }
    }

    private fun spawnCashDrop(xNorm: Float, zDepth: Float, value: Int) {
        if (value <= 0) return
        entities.add(
            RunnerEntity(
                id = nextEntityId++,
                kind = RunnerEntityKind.CASH_PICKUP,
                xNorm = xNorm.coerceIn(-PLAYABLE_X, PLAYABLE_X),
                zDepth = zDepth.coerceIn(0.14f, 0.98f),
                hp = 1,
                maxHp = 1,
                halfWidth = 0.20f,
                cashValue = value,
                phaseSeed = rng.nextFloat() * 6.28f
            )
        )
    }

    private fun spawnWave(diff: Float) {
        waveIndex += 1
        val lanes = listOf(-0.62f, 0f, 0.62f)
        val pattern = when {
            waveIndex % 6 == 0 -> WavePattern.GATE_ROW
            waveIndex % 7 == 4 -> WavePattern.POWER_UP_WITH_ENEMY
            waveIndex % 3 == 0 -> WavePattern.BARREL_LINE
            else -> WavePattern.ENEMY_WAVE
        }

        when (pattern) {
            WavePattern.GATE_ROW -> {
                // Row of numbered gates across the road — shooting them drops gold cash!
                val baseHp = 3 + (diff * 7f).roundToInt()
                lanes.forEach { lx ->
                    val gateHp = (baseHp + rng.nextInt(0, 3)).coerceAtLeast(2)
                    val cashDrop = 15 + gateHp * 4
                    entities.add(
                        RunnerEntity(
                            id = nextEntityId++,
                            kind = RunnerEntityKind.GATE_PANEL,
                            xNorm = lx,
                            zDepth = 1.02f,
                            hp = gateHp,
                            maxHp = gateHp,
                            halfWidth = 0.28f,
                            cashValue = cashDrop,
                            phaseSeed = rng.nextFloat() * 6.28f
                        )
                    )
                }
            }

            WavePattern.BARREL_LINE -> {
                // Numbered barrels (rust + gold) sitting on the road + occasional enemy
                val shuffled = lanes.shuffled(rng)
                val barrelCount = if (rng.nextFloat() < 0.45f + diff * 0.25f) 2 else 1
                shuffled.take(barrelCount).forEach { lx ->
                    val hp = (2 + (diff * 6f).roundToInt() + rng.nextInt(0, 2)).coerceAtLeast(2)
                    entities.add(
                        RunnerEntity(
                            id = nextEntityId++,
                            kind = RunnerEntityKind.BARREL,
                            xNorm = lx,
                            zDepth = 1.02f,
                            hp = hp,
                            maxHp = hp,
                            halfWidth = 0.21f,
                            cashValue = 12 + hp * 5,
                            phaseSeed = rng.nextFloat() * 6.28f
                        )
                    )
                }
                // Spawn an approaching enemy in the open lane
                val openLane = shuffled.last()
                spawnEnemy(openLane, 1.06f, diff)
            }

            WavePattern.POWER_UP_WITH_ENEMY -> {
                val shuffled = lanes.shuffled(rng)
                val pKind = when (rng.nextInt(3)) {
                    0 -> RunnerEntityKind.POWER_RAPID
                    1 -> RunnerEntityKind.POWER_SHIELD
                    else -> RunnerEntityKind.POWER_MAGNET
                }
                entities.add(
                    RunnerEntity(
                        id = nextEntityId++,
                        kind = pKind,
                        xNorm = shuffled[0],
                        zDepth = 1.02f,
                        hp = 1,
                        maxHp = 1,
                        halfWidth = 0.20f,
                        phaseSeed = rng.nextFloat() * 6.28f
                    )
                )
                spawnEnemy(shuffled[1], 1.00f, diff)
                if (diff > 0.35f) {
                    spawnEnemy(shuffled[2], 1.08f, diff)
                }
            }

            WavePattern.ENEMY_WAVE -> {
                val count = when {
                    diff > 0.65f && rng.nextFloat() < 0.55f -> 3
                    diff > 0.22f && rng.nextFloat() < 0.72f -> 2
                    else -> 1
                }
                val shuffled = lanes.shuffled(rng)
                shuffled.take(count).forEachIndexed { idx, lx ->
                    val jitterX = (rng.nextFloat() - 0.5f) * 0.14f
                    spawnEnemy((lx + jitterX).coerceIn(-PLAYABLE_X, PLAYABLE_X), 1.02f + idx * 0.055f, diff)
                }
            }
        }
    }

    private fun spawnEnemy(xNorm: Float, zDepth: Float, diff: Float) {
        val baseHp = 2 + (diff * 5f).roundToInt() + rng.nextInt(0, 2)
        entities.add(
            RunnerEntity(
                id = nextEntityId++,
                kind = RunnerEntityKind.ENEMY_RUNNER,
                xNorm = xNorm,
                zDepth = zDepth,
                hp = baseHp,
                maxHp = baseHp,
                halfWidth = 0.20f,
                speedMult = 0.92f + rng.nextFloat() * 0.24f,
                phaseSeed = rng.nextFloat() * 6.28f
            )
        )
    }

    fun encodeInputLog(): String {
        return RunnerInputSample.encodeList(inputSamples)
    }

    private enum class WavePattern {
        ENEMY_WAVE,
        BARREL_LINE,
        GATE_ROW,
        POWER_UP_WITH_ENEMY
    }

    companion object {
        const val FIXED_TIME_LIMIT_MS = 180_000L
        const val FIXED_STEP_MS = 16L
        const val PLAYABLE_X = 0.84f
        const val MAX_X_PERMILLE = 840
        const val HERO_HALF_WIDTH = 0.15f
        const val ENEMY_KILL_BASE_PTS = 10
        const val COMBO_BONUS_PER_KILL = 5
        const val BARREL_DESTROY_PTS = 5
        const val SURVIVAL_BONUS_PER_HEART = 100
        const val RAPID_FIRE_DURATION_MS = 6_000L
        const val MAGNET_DURATION_MS = 7_000L
        private const val MAX_INPUT_SAMPLES = 4_000

        /**
         * Deterministically replay a recorded steering log against the exact same seed.
         * Returns the simulated engine at termination (or after totalTicks).
         */
        fun replayFromInputs(
            seed: Long,
            inputs: List<RunnerInputSample>,
            totalTicks: Int,
            timeLimitMs: Long = FIXED_TIME_LIMIT_MS
        ): RunnerShooterEngine {
            val engine = RunnerShooterEngine(randomSeed = seed, timeLimitMs = timeLimitMs)
            val maxTicks = totalTicks.coerceIn(0, ((timeLimitMs + 2_000L) / FIXED_STEP_MS).toInt() + 4)
            var idx = 0
            for (t in 0 until maxTicks) {
                while (idx < inputs.size && inputs[idx].tick <= t) {
                    engine.setPlayerX(inputs[idx].xPermille / 1000f)
                    idx += 1
                }
                engine.stepFixedTick()
                if (engine.isGameOver) break
            }
            return engine
        }
    }
}
