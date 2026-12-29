package com.example.game.balloon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

const val BALLOON_MAX_LIVES = 3
const val FREEZE_DURATION_MS = 3_000L
const val NORMAL_BALLOON_POINTS = 15
const val GOLD_BALLOON_POINTS = 50
const val HAZARD_PENALTY_POINTS = 25
const val SURVIVAL_BONUS_PER_LIFE = 40

enum class BalloonType {
    NEON_ORANGE,
    NEON_LIME,
    NEON_PURPLE,
    NEON_CORAL,
    GOLD_STAR,
    FREEZE_CLOCK,
    MEGA_BURST,
    SPIKE_HAZARD
}

data class BalloonEntity(
    val id: Int,
    val type: BalloonType,
    val baseXNorm: Float,
    var yNorm: Float,
    val speedPerSec: Float,
    val radiusNorm: Float,
    val swayAmplitude: Float,
    val swaySpeed: Float,
    val swayPhase: Float,
    val spawnTimeSec: Float
) {
    fun currentXNorm(elapsedSec: Float): Float {
        val raw = baseXNorm + sin((elapsedSec - spawnTimeSec) * swaySpeed + swayPhase) * swayAmplitude
        return raw.coerceIn(0.09f, 0.91f)
    }

    val isHazard: Boolean get() = type == BalloonType.SPIKE_HAZARD
    val isPowerUp: Boolean get() = type == BalloonType.FREEZE_CLOCK || type == BalloonType.MEGA_BURST
    val isGold: Boolean get() = type == BalloonType.GOLD_STAR
}

data class PopTapResult(
    val hit: Boolean,
    val poppedBalloon: BalloonEntity? = null,
    val chainPopped: List<BalloonEntity> = emptyList(),
    val pointsDelta: Int = 0,
    val comboAfter: Int = 0,
    val triggeredFreeze: Boolean = false,
    val triggeredMegaBurst: Boolean = false,
    val tookDamage: Boolean = false,
    val gameEnded: Boolean = false
)

class PopBalloonEngine(
    val randomSeed: Long,
    val timeLimitMs: Long = 180_000L
) {
    private val rng = Random(randomSeed)

    val balloons: MutableList<BalloonEntity> = mutableListOf()

    var remainingTimeMs: Long = timeLimitMs
        private set
    var activePlayTimeMs: Long = 0L
        private set
    var score: Int = 0
        private set
    var combo: Int = 0
        private set
    var bestCombo: Int = 0
        private set
    var lives: Int = BALLOON_MAX_LIVES
        private set
    var poppedCount: Int = 0
        private set
    var goldPoppedCount: Int = 0
        private set
    var totalTaps: Int = 0
        private set
    var accurateTaps: Int = 0
        private set
    var powerUpsUsed: Int = 0
        private set
    var freezeRemainingMs: Long = 0L
        private set
    var damageFlashMs: Long = 0L
        private set
    var megaFlashMs: Long = 0L
        private set
    var isGameOver: Boolean = false
        private set
    var endReason: String = ""
        private set

    private var nextId = 1
    private var spawnAccumSec = 0.28f
    private var powerUpCooldownSpawns = 22
    private var survivalBonusAwarded = false

    val isFreezeActive: Boolean
        get() = freezeRemainingMs > 0L

    val isFeverActive: Boolean
        get() = combo >= 5

    val accuracyPercent: Int
        get() = if (totalTaps <= 0) 100 else ((accurateTaps.toDouble() / totalTaps.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)

    init {
        // Seed a lively initial wave immediately on frame 1
        repeat(5) { idx ->
            spawnBalloon(initialYNorm = 0.42f + idx * 0.14f)
        }
    }

    fun step(dtMs: Long): Boolean {
        if (isGameOver || dtMs <= 0L) return false
        val clampedDt = dtMs.coerceAtMost(80L)
        activePlayTimeMs += clampedDt
        remainingTimeMs = (remainingTimeMs - clampedDt).coerceAtLeast(0L)
        val dtSec = clampedDt / 1000f

        if (freezeRemainingMs > 0L) {
            freezeRemainingMs = (freezeRemainingMs - clampedDt).coerceAtLeast(0L)
        }
        if (damageFlashMs > 0L) {
            damageFlashMs = (damageFlashMs - clampedDt).coerceAtLeast(0L)
        }
        if (megaFlashMs > 0L) {
            megaFlashMs = (megaFlashMs - clampedDt).coerceAtLeast(0L)
        }

        val speedRamp = 1f + (activePlayTimeMs / 60_000f).coerceAtMost(1.15f)
        val freezeMultiplier = if (isFreezeActive) 0.55f else 1f

        spawnAccumSec += dtSec * speedRamp * (if (isFreezeActive) 0.72f else 1f)
        val spawnInterval = (0.42f / speedRamp).coerceAtLeast(0.22f)
        if (spawnAccumSec >= spawnInterval && balloons.size < 20) {
            spawnAccumSec = 0f
            spawnBalloon(initialYNorm = 1.07f)
            // Snappy double waves as the match warms up
            if (activePlayTimeMs > 10_000L && balloons.size < 19 && rng.nextFloat() < 0.34f) {
                spawnBalloon(initialYNorm = 1.13f)
            }
        }

        val it = balloons.listIterator()
        while (it.hasNext()) {
            val b = it.next()
            b.yNorm -= b.speedPerSec * speedRamp * freezeMultiplier * dtSec
            if (b.yNorm < -0.14f) {
                it.remove()
            }
        }

        if (remainingTimeMs <= 0L) {
            finishGame(reason = "time_up", awardSurvival = true)
            return true
        }
        return false
    }

    fun onTap(xNorm: Float, yNorm: Float, aspectRatioHeightOverWidth: Float = 1.45f): PopTapResult {
        if (isGameOver) return PopTapResult(hit = false, gameEnded = true)
        totalTaps += 1
        val elapsedSec = activePlayTimeMs / 1000f

        // Check topmost balloon first with generous safe hitbox and fair tighter hazard hitbox
        val safeAspect = aspectRatioHeightOverWidth.coerceIn(0.8f, 2.4f)
        val hitIdx = balloons.indexOfLast { b ->
            val bx = b.currentXNorm(elapsedSec)
            val dx = xNorm - bx
            val dy = (yNorm - b.yNorm) * safeAspect
            val hitRadius = if (b.isHazard) b.radiusNorm * 1.12f else b.radiusNorm * 1.58f
            hypot(dx, dy) <= hitRadius
        }

        if (hitIdx < 0) {
            combo = 0
            return PopTapResult(hit = false, comboAfter = 0)
        }

        val hit = balloons.removeAt(hitIdx)
        if (hit.isHazard) {
            combo = 0
            lives = (lives - 1).coerceAtLeast(0)
            val prev = score
            score = (score - HAZARD_PENALTY_POINTS).coerceAtLeast(0)
            damageFlashMs = 460L
            val ended = lives <= 0
            if (ended) {
                finishGame(reason = "out_of_lives", awardSurvival = false)
            }
            return PopTapResult(
                hit = true,
                poppedBalloon = hit,
                pointsDelta = score - prev,
                comboAfter = 0,
                tookDamage = true,
                gameEnded = ended
            )
        }

        accurateTaps += 1
        poppedCount += 1
        combo += 1
        if (combo > bestCombo) {
            bestCombo = combo
        }

        val comboBonus = combo.coerceAtMost(10) * 3
        val feverBonus = if (isFeverActive) 10 else 0
        var gained = 0
        var triggeredFreeze = false
        var triggeredMega = false
        val chainList = mutableListOf<BalloonEntity>()

        when (hit.type) {
            BalloonType.GOLD_STAR -> {
                goldPoppedCount += 1
                gained = GOLD_BALLOON_POINTS + comboBonus + feverBonus
            }
            BalloonType.FREEZE_CLOCK -> {
                powerUpsUsed += 1
                freezeRemainingMs = FREEZE_DURATION_MS
                triggeredFreeze = true
                gained = 35 + comboBonus
            }
            BalloonType.MEGA_BURST -> {
                powerUpsUsed += 1
                megaFlashMs = 380L
                triggeredMega = true
                gained = 45 + comboBonus
                val toPop = balloons.filter { !it.isHazard }
                toPop.forEach { target ->
                    balloons.remove(target)
                    chainList.add(target)
                    poppedCount += 1
                    if (target.isGold) goldPoppedCount += 1
                    gained += if (target.isGold) 35 else 12
                }
            }
            else -> {
                gained = NORMAL_BALLOON_POINTS + comboBonus + feverBonus
            }
        }

        score += gained
        return PopTapResult(
            hit = true,
            poppedBalloon = hit,
            chainPopped = chainList,
            pointsDelta = gained,
            comboAfter = combo,
            triggeredFreeze = triggeredFreeze,
            triggeredMegaBurst = triggeredMega
        )
    }

    fun forceEndManual() {
        if (!isGameOver) {
            finishGame(reason = "manual_finish", awardSurvival = true)
        }
    }

    private fun finishGame(reason: String, awardSurvival: Boolean) {
        if (isGameOver) return
        isGameOver = true
        endReason = reason
        if (awardSurvival && !survivalBonusAwarded && lives > 0) {
            survivalBonusAwarded = true
            score += lives * SURVIVAL_BONUS_PER_LIFE
        }
    }

    private fun spawnBalloon(initialYNorm: Float) {
        val elapsedSec = activePlayTimeMs / 1000f
        powerUpCooldownSpawns = (powerUpCooldownSpawns - 1).coerceAtLeast(0)
        val roll = rng.nextFloat()

        val type = when {
            powerUpCooldownSpawns == 0 && roll < 0.12f -> {
                powerUpCooldownSpawns = 28 + rng.nextInt(14)
                if (rng.nextFloat() < 0.50f) BalloonType.FREEZE_CLOCK else BalloonType.MEGA_BURST
            }
            roll < 0.15f -> BalloonType.SPIKE_HAZARD
            roll < 0.23f -> BalloonType.GOLD_STAR
            else -> {
                when (rng.nextInt(4)) {
                    0 -> BalloonType.NEON_ORANGE
                    1 -> BalloonType.NEON_LIME
                    2 -> BalloonType.NEON_PURPLE
                    else -> BalloonType.NEON_CORAL
                }
            }
        }

        val baseX = (0.14f + rng.nextFloat() * 0.72f)
        val speed = when (type) {
            BalloonType.GOLD_STAR -> 0.48f + rng.nextFloat() * 0.16f
            BalloonType.FREEZE_CLOCK, BalloonType.MEGA_BURST -> 0.38f + rng.nextFloat() * 0.10f
            BalloonType.SPIKE_HAZARD -> 0.34f + rng.nextFloat() * 0.14f
            else -> 0.36f + rng.nextFloat() * 0.16f
        }
        val radius = when (type) {
            BalloonType.GOLD_STAR -> 0.076f
            BalloonType.FREEZE_CLOCK, BalloonType.MEGA_BURST -> 0.084f
            BalloonType.SPIKE_HAZARD -> 0.074f
            else -> 0.090f
        }

        balloons.add(
            BalloonEntity(
                id = nextId++,
                type = type,
                baseXNorm = baseX,
                yNorm = initialYNorm,
                speedPerSec = speed,
                radiusNorm = radius,
                swayAmplitude = if (type == BalloonType.SPIKE_HAZARD) 0.02f else 0.03f + rng.nextFloat() * 0.045f,
                swaySpeed = 1.6f + rng.nextFloat() * 1.4f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                spawnTimeSec = elapsedSec
            )
        )
    }

    fun debugAddBalloonForTest(type: BalloonType, xNorm: Float, yNorm: Float): BalloonEntity {
        val entity = BalloonEntity(
            id = nextId++,
            type = type,
            baseXNorm = xNorm,
            yNorm = yNorm,
            speedPerSec = 0.05f,
            radiusNorm = 0.09f,
            swayAmplitude = 0f,
            swaySpeed = 0f,
            swayPhase = 0f,
            spawnTimeSec = activePlayTimeMs / 1000f
        )
        balloons.add(entity)
        return entity
    }

    fun balloonOverlapCheck(a: BalloonEntity, b: BalloonEntity, elapsedSec: Float): Boolean =
        abs(a.currentXNorm(elapsedSec) - b.currentXNorm(elapsedSec)) < 0.08f && abs(a.yNorm - b.yNorm) < 0.08f
}
