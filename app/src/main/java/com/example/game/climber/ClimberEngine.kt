package com.example.game.climber

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

const val CLIMBER_LANES = 3
const val CLIMBER_MAX_LIVES = 3
const val BANANA_SHIELD_DURATION_MS = 6_000L
const val PEPPER_BOOST_DURATION_MS = 5_000L
const val PEPPER_BOOST_END_BONUS = 150
const val ORB_POINTS = 10
const val STAR_POINTS = 50

enum class ClimberItemType {
    NEON_ORB,
    GOLD_STAR,
    BANANA_SHIELD,
    PEPPER_BOOST
}

enum class ClimberObstacleType {
    MOVING_PLATFORM,
    LASER_BEAM,
    FALLING_DEBRIS
}

data class ClimberItem(
    val id: Int,
    val lane: Int,
    val heightM: Float,
    val type: ClimberItemType,
    var collected: Boolean = false
)

data class ClimberObstacle(
    val id: Int,
    val baseLane: Int,
    val spanLanes: Int, // 1 or 2 lanes for laser/platform
    var heightM: Float,
    val type: ClimberObstacleType,
    val phaseOffset: Float,
    val speedFactor: Float,
    var consumed: Boolean = false
) {
    fun currentLaneCenter(elapsedSec: Float): Float {
        return when (type) {
            ClimberObstacleType.MOVING_PLATFORM -> {
                1f + sin(elapsedSec * speedFactor + phaseOffset) * 1.0f
            }
            else -> baseLane.toFloat()
        }
    }
}

data class ClimberStepEvent(
    val collectedItems: List<ClimberItem> = emptyList(),
    val pepperBoostEndedBonusAwarded: Boolean = false,
    val shieldAbsorbedHit: Boolean = false,
    val tookDamage: Boolean = false,
    val gameEnded: Boolean = false
)

class ClimberEngine(
    val randomSeed: Long,
    val timeLimitMs: Long = 180_000L
) {
    private val rng = Random(randomSeed)

    var playerLane: Int = 1
        private set
    var heightMeters: Float = 0f
        private set
    var maxHeightMeters: Float = 0f
        private set
    var lives: Int = CLIMBER_MAX_LIVES
        private set
    var itemsCollected: Int = 0
        private set
    var itemPoints: Int = 0
        private set
    var powerUpBonusPoints: Int = 0
        private set
    var powerUpsUsed: Int = 0
        private set
    var survivalBonusPoints: Int = 0
        private set

    var remainingTimeMs: Long = timeLimitMs
        private set
    var activePlayTimeMs: Long = 0L
        private set

    var bananaShieldRemainingMs: Long = 0L
        private set
    var pepperBoostRemainingMs: Long = 0L
        private set
    var invulnerableMs: Long = 0L
        private set
    var damageFlashMs: Long = 0L
        private set
    var isClimbingFast: Boolean = false

    var isGameOver: Boolean = false
        private set
    var endReason: String = ""
        private set

    val items: MutableList<ClimberItem> = mutableListOf()
    val obstacles: MutableList<ClimberObstacle> = mutableListOf()

    private var nextEntityId = 1
    private var generatedUpToM = 8f
    private var powerUpCooldownChunks = 2
    private var pepperBonusPending = false

    val isBananaShieldActive: Boolean
        get() = bananaShieldRemainingMs > 0L

    val isPepperBoostActive: Boolean
        get() = pepperBoostRemainingMs > 0L

    val heightPoints: Int
        get() = ((maxHeightMeters.toInt() / 10) * 5)

    val score: Int
        get() = heightPoints + itemPoints + powerUpBonusPoints + survivalBonusPoints

    init {
        generateAheadIfNeeded()
    }

    fun moveLeft(): Boolean {
        if (isGameOver || playerLane <= 0) return false
        playerLane -= 1
        return true
    }

    fun moveRight(): Boolean {
        if (isGameOver || playerLane >= CLIMBER_LANES - 1) return false
        playerLane += 1
        return true
    }

    fun setLane(lane: Int): Boolean {
        if (isGameOver) return false
        val clamped = lane.coerceIn(0, CLIMBER_LANES - 1)
        if (clamped == playerLane) return false
        playerLane = clamped
        return true
    }

    fun step(dtMs: Long): ClimberStepEvent {
        if (isGameOver || dtMs <= 0L) return ClimberStepEvent()

        val clampedDt = dtMs.coerceAtMost(80L)
        activePlayTimeMs += clampedDt
        remainingTimeMs = (remainingTimeMs - clampedDt).coerceAtLeast(0L)

        val dtSec = clampedDt / 1000f
        val elapsedSec = activePlayTimeMs / 1000f

        var boostEndedBonus = false
        var shieldAbsorbed = false
        var tookDamage = false
        val collectedThisTick = mutableListOf<ClimberItem>()

        // Tick timers
        if (invulnerableMs > 0L) {
            invulnerableMs = (invulnerableMs - clampedDt).coerceAtLeast(0L)
        }
        if (damageFlashMs > 0L) {
            damageFlashMs = (damageFlashMs - clampedDt).coerceAtLeast(0L)
        }
        if (bananaShieldRemainingMs > 0L) {
            bananaShieldRemainingMs = (bananaShieldRemainingMs - clampedDt).coerceAtLeast(0L)
        }
        if (pepperBoostRemainingMs > 0L) {
            pepperBoostRemainingMs = (pepperBoostRemainingMs - clampedDt).coerceAtLeast(0L)
            if (pepperBoostRemainingMs == 0L && pepperBonusPending) {
                pepperBonusPending = false
                powerUpBonusPoints += PEPPER_BOOST_END_BONUS
                boostEndedBonus = true
            }
        }

        // Climb speed
        val difficultyScale = (maxHeightMeters / 300f).coerceIn(0f, 1.0f)
        val climbSpeedMps = when {
            isPepperBoostActive -> 24.0f
            isClimbingFast -> 11.8f + (difficultyScale * 2.2f)
            else -> 6.8f + (difficultyScale * 1.8f)
        }
        heightMeters += climbSpeedMps * dtSec
        if (heightMeters > maxHeightMeters) {
            maxHeightMeters = heightMeters
        }

        generateAheadIfNeeded()

        // Update falling debris obstacles
        obstacles.forEach { obs ->
            if (!obs.consumed && obs.type == ClimberObstacleType.FALLING_DEBRIS) {
                // Debris drops downward only once within range above player
                if (obs.heightM > heightMeters - 4f && obs.heightM < heightMeters + 26f) {
                    obs.heightM -= obs.speedFactor * dtSec
                }
            }
        }

        // Collect items in path
        val pickupWindowM = if (isPepperBoostActive) 3.2f else 1.55f
        items.forEach { item ->
            if (!item.collected && abs(item.heightM - heightMeters) <= pickupWindowM) {
                val laneMatches = isPepperBoostActive || item.lane == playerLane
                if (laneMatches) {
                    item.collected = true
                    collectedThisTick.add(item)
                    when (item.type) {
                        ClimberItemType.NEON_ORB -> {
                            itemsCollected += 1
                            itemPoints += ORB_POINTS
                        }
                        ClimberItemType.GOLD_STAR -> {
                            itemsCollected += 1
                            itemPoints += STAR_POINTS
                        }
                        ClimberItemType.BANANA_SHIELD -> {
                            powerUpsUsed += 1
                            bananaShieldRemainingMs = BANANA_SHIELD_DURATION_MS
                        }
                        ClimberItemType.PEPPER_BOOST -> {
                            powerUpsUsed += 1
                            if (pepperBonusPending) {
                                powerUpBonusPoints += PEPPER_BOOST_END_BONUS
                                boostEndedBonus = true
                            }
                            pepperBoostRemainingMs = PEPPER_BOOST_DURATION_MS
                            pepperBonusPending = true
                        }
                    }
                }
            }
        }

        // Check obstacle collisions (Pepper Boost grants full invincibility!)
        if (!isPepperBoostActive && invulnerableMs <= 0L) {
            val hitObs = obstacles.firstOrNull { obs ->
                if (obs.consumed) return@firstOrNull false
                if (abs(obs.heightM - heightMeters) > 1.05f) return@firstOrNull false
                when (obs.type) {
                    ClimberObstacleType.MOVING_PLATFORM -> {
                        val center = obs.currentLaneCenter(elapsedSec)
                        abs(center - playerLane.toFloat()) <= 0.56f
                    }
                    ClimberObstacleType.LASER_BEAM -> {
                        playerLane in obs.baseLane until (obs.baseLane + obs.spanLanes)
                    }
                    ClimberObstacleType.FALLING_DEBRIS -> {
                        obs.baseLane == playerLane
                    }
                }
            }

            if (hitObs != null) {
                hitObs.consumed = true
                if (bananaShieldRemainingMs > 0L) {
                    // Banana Shield absorbs one obstacle cleanly!
                    bananaShieldRemainingMs = 0L
                    invulnerableMs = 650L
                    shieldAbsorbed = true
                } else {
                    lives = (lives - 1).coerceAtLeast(0)
                    heightMeters = (heightMeters - 5.5f).coerceAtLeast(0f)
                    invulnerableMs = 1_250L
                    damageFlashMs = 420L
                    tookDamage = true
                    if (lives <= 0) {
                        isGameOver = true
                        endReason = "no_lives"
                    }
                }
            }
        }

        // Clean up old behind-player entities to stay lightweight over 3 minutes
        val pruneBelowM = heightMeters - 18f
        items.removeAll { it.collected || it.heightM < pruneBelowM }
        obstacles.removeAll { it.consumed || it.heightM < pruneBelowM }

        // Check time up
        if (!isGameOver && remainingTimeMs <= 0L) {
            if (pepperBonusPending) {
                pepperBonusPending = false
                powerUpBonusPoints += PEPPER_BOOST_END_BONUS
                boostEndedBonus = true
            }
            if (lives > 0) {
                survivalBonusPoints = 100 + (lives * 25)
            }
            isGameOver = true
            endReason = "time_up"
        }

        return ClimberStepEvent(
            collectedItems = collectedThisTick,
            pepperBoostEndedBonusAwarded = boostEndedBonus,
            shieldAbsorbedHit = shieldAbsorbed,
            tookDamage = tookDamage,
            gameEnded = isGameOver
        )
    }

    fun forceEndManual() {
        if (isGameOver) return
        if (pepperBonusPending) {
            pepperBonusPending = false
            powerUpBonusPoints += PEPPER_BOOST_END_BONUS
        }
        isGameOver = true
        endReason = "manual_finish"
    }

    private fun generateAheadIfNeeded() {
        val targetHeightM = heightMeters + 90f
        while (generatedUpToM < targetHeightM) {
            spawnSegmentAt(generatedUpToM)
            generatedUpToM += 7.5f
        }
    }

    private fun spawnSegmentAt(segHeightM: Float) {
        // Always leave at least one safe lane!
        val safeLane = rng.nextInt(CLIMBER_LANES)
        val obstacleLanes = (0 until CLIMBER_LANES).filter { it != safeLane }

        // Spawn collectible trail in safe lane or adjacent lane
        val itemRoll = rng.nextFloat()
        if (itemRoll < 0.85f) {
            val isStar = rng.nextFloat() < 0.22f
            items.add(
                ClimberItem(
                    id = nextEntityId++,
                    lane = safeLane,
                    heightM = segHeightM + 1.5f,
                    type = if (isStar) ClimberItemType.GOLD_STAR else ClimberItemType.NEON_ORB
                )
            )
            // Extra orb line occasionally for juicy combo paths
            if (rng.nextFloat() < 0.45f) {
                items.add(
                    ClimberItem(
                        id = nextEntityId++,
                        lane = safeLane,
                        heightM = segHeightM + 4.2f,
                        type = ClimberItemType.NEON_ORB
                    )
                )
            }
        }

        // Deterministic fair power-up cadence (every ~5-7 segments, alternating/seeded)
        powerUpCooldownChunks -= 1
        if (powerUpCooldownChunks <= 0) {
            powerUpCooldownChunks = 4 + rng.nextInt(3)
            val puType = if (rng.nextFloat() < 0.55f) {
                ClimberItemType.BANANA_SHIELD
            } else {
                ClimberItemType.PEPPER_BOOST
            }
            val puLane = rng.nextInt(CLIMBER_LANES)
            items.add(
                ClimberItem(
                    id = nextEntityId++,
                    lane = puLane,
                    heightM = segHeightM + 2.8f,
                    type = puType
                )
            )
        }

        // Spawn obstacle (avoid blocking safeLane with static/laser obstacles)
        if (segHeightM >= 14f && rng.nextFloat() < 0.72f) {
            val obsTypeRoll = rng.nextFloat()
            val obsType = when {
                obsTypeRoll < 0.36f -> ClimberObstacleType.MOVING_PLATFORM
                obsTypeRoll < 0.70f -> ClimberObstacleType.LASER_BEAM
                else -> ClimberObstacleType.FALLING_DEBRIS
            }

            when (obsType) {
                ClimberObstacleType.MOVING_PLATFORM -> {
                    obstacles.add(
                        ClimberObstacle(
                            id = nextEntityId++,
                            baseLane = 1,
                            spanLanes = 1,
                            heightM = segHeightM + 5.2f,
                            type = ClimberObstacleType.MOVING_PLATFORM,
                            phaseOffset = rng.nextFloat() * 6.28f,
                            speedFactor = 1.6f + rng.nextFloat() * 0.9f
                        )
                    )
                }
                ClimberObstacleType.LASER_BEAM -> {
                    // Pick either a 2-lane beam on [0,1] or [1,2] excluding safeLane, or a 1-lane beam
                    val startLane: Int
                    val span: Int
                    if (safeLane == 0) {
                        startLane = 1
                        span = if (rng.nextBoolean()) 2 else 1
                    } else if (safeLane == 2) {
                        startLane = if (rng.nextBoolean()) 0 else 1
                        span = if (startLane == 0 && rng.nextBoolean()) 2 else 1
                    } else {
                        startLane = obstacleLanes[rng.nextInt(obstacleLanes.size)]
                        span = 1
                    }
                    obstacles.add(
                        ClimberObstacle(
                            id = nextEntityId++,
                            baseLane = startLane,
                            spanLanes = span,
                            heightM = segHeightM + 5.0f,
                            type = ClimberObstacleType.LASER_BEAM,
                            phaseOffset = rng.nextFloat() * 3.14f,
                            speedFactor = 3.5f
                        )
                    )
                }
                ClimberObstacleType.FALLING_DEBRIS -> {
                    val debrisLane = obstacleLanes[rng.nextInt(obstacleLanes.size)]
                    obstacles.add(
                        ClimberObstacle(
                            id = nextEntityId++,
                            baseLane = debrisLane,
                            spanLanes = 1,
                            heightM = segHeightM + 8.5f,
                            type = ClimberObstacleType.FALLING_DEBRIS,
                            phaseOffset = 0f,
                            speedFactor = 4.5f + rng.nextFloat() * 2.5f
                        )
                    )
                }
            }
        }
    }
}
