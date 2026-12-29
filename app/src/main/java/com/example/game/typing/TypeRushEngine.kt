package com.example.game.typing

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.random.Random

enum class TypeRushKeyOutcome {
    CHAR_CORRECT,
    CHAR_TYPO,
    WORD_COMPLETED,
    IGNORED
}

data class TypeRushKeyResult(
    val outcome: TypeRushKeyOutcome,
    val completedWord: String = "",
    val pointsAwarded: Int = 0,
    val currentWpm: Int = 0,
    val streakAfter: Int = 0,
    val isOverclock: Boolean = false,
    val targetWordId: Int? = null,
    val targetXNorm: Float = 0.5f,
    val targetYNorm: Float = 0.5f
)

data class FallingWord(
    val id: Int,
    val text: String,
    val lane: Int,
    val xNorm: Float,
    val yNorm: Float,
    val speedFactor: Float,
    val matchedCount: Int = 0,
    val typoFlashMs: Long = 0L
)

sealed interface TypeRushEvent {
    data class WordCompleted(
        val text: String,
        val xNorm: Float,
        val yNorm: Float,
        val pointsAwarded: Int,
        val streak: Int,
        val isOverclock: Boolean
    ) : TypeRushEvent

    data class WordMissed(
        val text: String,
        val xNorm: Float,
        val livesLeft: Int
    ) : TypeRushEvent

    data class SpeedTierChanged(
        val tier: Int,
        val multiplier: Float,
        val label: String
    ) : TypeRushEvent

    data class TypoHit(
        val wordId: Int?,
        val xNorm: Float,
        val yNorm: Float
    ) : TypeRushEvent
}

/**
 * Deterministic falling-word typing engine for Type Rush.
 *
 * Rules:
 * - Same [randomSeed] yields the exact same word order, lanes, and fall cadence for fair 1v1 duels.
 * - Words fall from top (0f) toward the danger line ([DANGER_LINE_Y]). Crossing it costs 1 heart and resets streak.
 * - 3 hearts max; losing all 3 or reaching 0:00 ends the run.
 * - Two-step speed ramp for a 3-minute match:
 *   - 3:00 -> 1:30 remaining: 1.0x
 *   - 1:30 -> 0:30 remaining: 1.2x (+0.2x)
 *   - 0:30 -> 0:00 remaining: 1.5x (+0.3x more)
 */
class TypeRushEngine(
    val randomSeed: Long,
    val timeLimitMs: Long = DEFAULT_TIME_LIMIT_MS
) {
    private val rng = Random(randomSeed)

    private val shortWords = listOf(
        "core", "code", "fast", "dash", "rush", "glow", "neon", "play",
        "win", "bolt", "zoom", "spin", "apex", "beat", "drop", "flip",
        "move", "goal", "kick", "star", "zone", "sync", "rank", "hero",
        "pace", "boom", "volt", "jump", "snap", "fire", "gold", "flow",
        "echo", "wave", "byte", "grid", "link", "nova", "beam", "rift"
    )

    private val mediumWords = listOf(
        "speed", "spark", "flash", "boost", "pulse", "glide", "drift",
        "flame", "storm", "laser", "turbo", "craft", "score", "skill",
        "focus", "surge", "comet", "orbit", "pixel", "arena", "combo",
        "crown", "quest", "rival", "shift", "track", "blaze", "hyper"
    )

    private val longerWords = listOf(
        "rocket", "sprint", "energy", "strike", "rhythm", "reflex",
        "impact", "arcade", "launch", "vector", "ignite", "shield",
        "streak", "motion", "silver", "lagos", "accra", "beacon",
        "safari", "voyage", "summit", "charge", "clutch", "dynamo"
    )

    var remainingTimeMs: Long = timeLimitMs
        private set
    var activePlayTimeMs: Long = 0L
        private set

    var score: Int = 0
        private set
    var livesLeft: Int = MAX_LIVES
        private set
    var wordsCompleted: Int = 0
        private set
    var wordsMissed: Int = 0
        private set
    var currentStreak: Int = 0
        private set
    var bestStreak: Int = 0
        private set
    var correctKeystrokes: Int = 0
        private set
    var totalKeystrokes: Int = 0
        private set
    var typoCount: Int = 0
        private set
    var peakWpm: Int = 0
        private set

    var speedTier: Int = 1
        private set
    var speedMultiplier: Float = SPEED_TIER_1
        private set

    var isGameOver: Boolean = false
        private set
    var endReason: String = ""
        private set

    var lockedWordId: Int? = null
        private set

    private val _activeWords = mutableListOf<FallingWord>()
    val activeWords: List<FallingWord>
        get() = _activeWords

    private val pendingEvents = ArrayDeque<TypeRushEvent>()
    private var nextWordId: Int = 1
    private var spawnCooldownMs: Long = INITIAL_SPAWN_DELAY_MS
    private var totalSpawnedCount: Int = 0
    private var lastSpawnedWord: String = ""
    private var lastSpawnedLane: Int = -1
    private var wordLockStartedAtMs: Long = 0L

    private val speedBoost1ElapsedMs: Long = timeLimitMs / 2L
    private val speedBoost2ElapsedMs: Long = (timeLimitMs * 5L) / 6L

    init {
        // Spawn the opening word immediately so the screen is alive on frame 1
        spawnWord(initialY = 0.08f)
    }

    val typedInput: String
        get() {
            val locked = lockedWord ?: return ""
            return locked.text.take(locked.matchedCount)
        }

    val lockedWord: FallingWord?
        get() = lockedWordId?.let { id -> _activeWords.firstOrNull { it.id == id } }

    val currentWpm: Int
        get() {
            if (activePlayTimeMs < 800L || correctKeystrokes <= 0) return 0
            val minutes = activePlayTimeMs.toDouble() / 60_000.0
            return ((correctKeystrokes.toDouble() / 5.0) / minutes).roundToInt().coerceIn(0, 260)
        }

    val accuracyPercent: Int
        get() {
            if (totalKeystrokes <= 0) return 100
            return ((correctKeystrokes.toDouble() / totalKeystrokes.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }

    val isOverclockActive: Boolean
        get() = currentStreak >= 5

    val dangerProgress: Float
        get() = (_activeWords.maxOfOrNull { it.yNorm } ?: 0f) / DANGER_LINE_Y

    fun drainEvents(): List<TypeRushEvent> {
        if (pendingEvents.isEmpty()) return emptyList()
        val list = pendingEvents.toList()
        pendingEvents.clear()
        return list
    }

    fun step(dtMs: Long): Boolean {
        if (isGameOver || dtMs <= 0L) return false
        val clamped = dtMs.coerceAtMost(100L)
        activePlayTimeMs += clamped
        remainingTimeMs = (remainingTimeMs - clamped).coerceAtLeast(0L)

        updateSpeedTier()

        val dtSec = clamped / 1000f
        val missedIndices = mutableListOf<Int>()

        for (i in _activeWords.indices) {
            val word = _activeWords[i]
            val nextY = word.yNorm + (BASE_FALL_SPEED_PER_SEC * speedMultiplier * word.speedFactor * dtSec)
            val nextFlash = (word.typoFlashMs - clamped).coerceAtLeast(0L)
            val updated = word.copy(yNorm = nextY, typoFlashMs = nextFlash)
            _activeWords[i] = updated
            if (updated.yNorm >= DANGER_LINE_Y) {
                missedIndices.add(i)
            }
        }

        // Remove words that crossed the danger line from back to front
        for (idx in missedIndices.asReversed()) {
            val missed = _activeWords.removeAt(idx)
            wordsMissed += 1
            currentStreak = 0
            livesLeft = (livesLeft - 1).coerceAtLeast(0)
            if (lockedWordId == missed.id) {
                lockedWordId = null
            }
            pendingEvents.addLast(
                TypeRushEvent.WordMissed(
                    text = missed.text,
                    xNorm = missed.xNorm,
                    livesLeft = livesLeft
                )
            )
        }

        if (livesLeft <= 0) {
            finishRun(reason = "out_of_lives")
            return true
        }

        // Spawn next word when cooldown finishes and lane capacity allows
        spawnCooldownMs -= clamped
        val maxOnScreen = when (speedTier) {
            1 -> 3
            else -> 4
        }
        if (spawnCooldownMs <= 0L && _activeWords.size < maxOnScreen) {
            val spawned = spawnWord(initialY = 0.04f)
            if (spawned) {
                spawnCooldownMs = nextSpawnIntervalMs()
            } else {
                // Retry quickly once top lane clears
                spawnCooldownMs = 220L
            }
        } else if (_activeWords.isEmpty()) {
            // Never leave the screen completely empty after a fast clear
            if (spawnWord(initialY = 0.05f)) {
                spawnCooldownMs = (nextSpawnIntervalMs() * 0.85f).roundToLong()
            }
        }

        val liveWpm = currentWpm
        if (liveWpm > peakWpm) {
            peakWpm = liveWpm
        }

        if (remainingTimeMs <= 0L) {
            finishRun(reason = "time_up")
            return true
        }
        return false
    }

    fun onCharacterInput(rawChar: Char): TypeRushKeyResult {
        if (isGameOver) return TypeRushKeyResult(TypeRushKeyOutcome.IGNORED)
        val ch = rawChar.lowercaseChar()
        if (ch !in 'a'..'z') {
            return TypeRushKeyResult(TypeRushKeyOutcome.IGNORED)
        }

        totalKeystrokes += 1

        // Resolve target word: keep current lock if alive, otherwise lock lowest matching word
        var target = lockedWord
        if (target == null) {
            lockedWordId = null
            target = _activeWords
                .filter { it.text.startsWith(ch) }
                .maxByOrNull { it.yNorm }

            if (target == null) {
                typoCount += 1
                currentStreak = 0
                pendingEvents.addLast(TypeRushEvent.TypoHit(null, 0.5f, 0.5f))
                return TypeRushKeyResult(
                    outcome = TypeRushKeyOutcome.CHAR_TYPO,
                    currentWpm = currentWpm,
                    streakAfter = 0,
                    isOverclock = false
                )
            }
            lockedWordId = target.id
            wordLockStartedAtMs = activePlayTimeMs
        }

        val expectedChar = target.text.getOrNull(target.matchedCount)
        if (expectedChar == ch) {
            correctKeystrokes += 1
            val nextMatched = target.matchedCount + 1
            val targetIdx = _activeWords.indexOfFirst { it.id == target.id }

            if (nextMatched >= target.text.length) {
                // Completed word!
                if (targetIdx >= 0) {
                    _activeWords.removeAt(targetIdx)
                }
                lockedWordId = null
                wordsCompleted += 1
                currentStreak += 1
                if (currentStreak > bestStreak) {
                    bestStreak = currentStreak
                }

                val liveWpm = currentWpm
                if (liveWpm > peakWpm) {
                    peakWpm = liveWpm
                }

                val lockDurationMs = (activePlayTimeMs - wordLockStartedAtMs).coerceAtLeast(250L)
                val basePoints = target.text.length * 15
                val streakBonus = currentStreak.coerceAtMost(10) * 6
                val speedBonus = when {
                    speedTier == 3 -> 20
                    speedTier == 2 -> 10
                    else -> 0
                }
                val burstBonus = when {
                    lockDurationMs <= 1_200L -> 20
                    lockDurationMs <= 2_100L -> 10
                    else -> 0
                }
                val overclockBonus = if (isOverclockActive) 18 else 0
                val totalPoints = basePoints + streakBonus + speedBonus + burstBonus + overclockBonus
                score += totalPoints

                pendingEvents.addLast(
                    TypeRushEvent.WordCompleted(
                        text = target.text,
                        xNorm = target.xNorm,
                        yNorm = target.yNorm,
                        pointsAwarded = totalPoints,
                        streak = currentStreak,
                        isOverclock = isOverclockActive
                    )
                )

                return TypeRushKeyResult(
                    outcome = TypeRushKeyOutcome.WORD_COMPLETED,
                    completedWord = target.text,
                    pointsAwarded = totalPoints,
                    currentWpm = liveWpm,
                    streakAfter = currentStreak,
                    isOverclock = isOverclockActive,
                    targetWordId = target.id,
                    targetXNorm = target.xNorm,
                    targetYNorm = target.yNorm
                )
            } else {
                if (targetIdx >= 0) {
                    _activeWords[targetIdx] = target.copy(
                        matchedCount = nextMatched,
                        typoFlashMs = 0L
                    )
                }
                return TypeRushKeyResult(
                    outcome = TypeRushKeyOutcome.CHAR_CORRECT,
                    currentWpm = currentWpm,
                    streakAfter = currentStreak,
                    isOverclock = isOverclockActive,
                    targetWordId = target.id,
                    targetXNorm = target.xNorm,
                    targetYNorm = target.yNorm
                )
            }
        } else {
            // Wrong letter on locked word: flash red & break streak without jamming progress
            typoCount += 1
            currentStreak = 0
            val targetIdx = _activeWords.indexOfFirst { it.id == target.id }
            if (targetIdx >= 0) {
                _activeWords[targetIdx] = target.copy(typoFlashMs = TYPO_FLASH_DURATION_MS)
            }
            pendingEvents.addLast(TypeRushEvent.TypoHit(target.id, target.xNorm, target.yNorm))
            return TypeRushKeyResult(
                outcome = TypeRushKeyOutcome.CHAR_TYPO,
                currentWpm = currentWpm,
                streakAfter = 0,
                isOverclock = false,
                targetWordId = target.id,
                targetXNorm = target.xNorm,
                targetYNorm = target.yNorm
            )
        }
    }

    fun onBackspace(): Boolean {
        if (isGameOver) return false
        val target = lockedWord ?: return false
        val idx = _activeWords.indexOfFirst { it.id == target.id }
        if (idx < 0) {
            lockedWordId = null
            return false
        }
        val nextMatched = (target.matchedCount - 1).coerceAtLeast(0)
        _activeWords[idx] = target.copy(matchedCount = nextMatched, typoFlashMs = 0L)
        if (nextMatched == 0) {
            lockedWordId = null
        }
        return true
    }

    fun forceEndManual() {
        if (!isGameOver) {
            finishRun(reason = "time_up")
        }
    }

    private fun updateSpeedTier() {
        if (speedTier < 2 && activePlayTimeMs >= speedBoost1ElapsedMs) {
            speedTier = 2
            speedMultiplier = SPEED_TIER_2
            pendingEvents.addLast(
                TypeRushEvent.SpeedTierChanged(
                    tier = 2,
                    multiplier = SPEED_TIER_2,
                    label = "SPEED UP • 1.2×"
                )
            )
        }
        if (speedTier < 3 && activePlayTimeMs >= speedBoost2ElapsedMs) {
            speedTier = 3
            speedMultiplier = SPEED_TIER_3
            pendingEvents.addLast(
                TypeRushEvent.SpeedTierChanged(
                    tier = 3,
                    multiplier = SPEED_TIER_3,
                    label = "FINAL RUSH • 1.5×"
                )
            )
        }
    }

    private fun spawnWord(initialY: Float): Boolean {
        val text = nextSeededWord()
        val halfWidthEst = estimatedHalfWidthNorm(text)

        // Filter out lanes occupied near the top to guarantee zero overlap
        val candidateLanes = (0 until LANE_COUNT).filter { lane ->
            val laneX = laneCenterX(lane, halfWidthEst)
            _activeWords.none { existing ->
                val sameLaneTop = existing.lane == lane && existing.yNorm < TOP_LANE_CLEARANCE_Y
                val closeHorizontallyNearTop = existing.yNorm < TOP_BAND_Y &&
                    abs(existing.xNorm - laneX) < (halfWidthEst + estimatedHalfWidthNorm(existing.text) + HORIZONTAL_GAP_NORM)
                sameLaneTop || closeHorizontallyNearTop
            }
        }

        if (candidateLanes.isEmpty()) return false

        // Prefer a lane different from the previous spawn for dynamic eye movement
        val preferred = candidateLanes.filter { it != lastSpawnedLane }.ifEmpty { candidateLanes }
        val chosenLane = preferred[rng.nextInt(preferred.size)]
        val xNorm = laneCenterX(chosenLane, halfWidthEst)
        val jitter = 0.94f + rng.nextFloat() * 0.14f

        _activeWords.add(
            FallingWord(
                id = nextWordId++,
                text = text,
                lane = chosenLane,
                xNorm = xNorm,
                yNorm = initialY,
                speedFactor = jitter
            )
        )
        lastSpawnedWord = text
        lastSpawnedLane = chosenLane
        totalSpawnedCount += 1
        return true
    }

    private fun nextSeededWord(): String {
        val pool = when {
            speedTier == 1 && totalSpawnedCount < 10 -> shortWords
            speedTier == 1 -> if (rng.nextFloat() < 0.65f) shortWords else mediumWords
            speedTier == 2 -> {
                val roll = rng.nextFloat()
                when {
                    roll < 0.40f -> shortWords
                    roll < 0.82f -> mediumWords
                    else -> longerWords
                }
            }
            else -> {
                val roll = rng.nextFloat()
                when {
                    roll < 0.28f -> shortWords
                    roll < 0.68f -> mediumWords
                    else -> longerWords
                }
            }
        }

        // Also avoid duplicating the starting letter of another active word when easy alternatives exist
        val activeStarts = _activeWords.map { it.text.first() }.toSet()
        val distinctChoices = pool.filter { it != lastSpawnedWord && it.first() !in activeStarts }
        if (distinctChoices.isNotEmpty()) {
            return distinctChoices[rng.nextInt(distinctChoices.size)]
        }

        val fallback = pool.filter { it != lastSpawnedWord }.ifEmpty { pool }
        return fallback[rng.nextInt(fallback.size)]
    }

    private fun nextSpawnIntervalMs(): Long {
        return when (speedTier) {
            1 -> {
                val progress = (activePlayTimeMs.toFloat() / speedBoost1ElapsedMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                (2_650L - (progress * 350f).roundToLong()).coerceAtLeast(2_200L)
            }
            2 -> 2_000L
            else -> 1_550L
        }
    }

    private fun laneCenterX(lane: Int, halfWidthNorm: Float): Float {
        val baseCenter = when (lane) {
            0 -> 0.20f
            1 -> 0.40f
            2 -> 0.60f
            else -> 0.80f
        }
        val minCenter = (halfWidthNorm + EDGE_MARGIN_NORM).coerceAtMost(0.5f)
        val maxCenter = (1f - halfWidthNorm - EDGE_MARGIN_NORM).coerceAtLeast(0.5f)
        return baseCenter.coerceIn(minCenter, maxCenter)
    }

    private fun estimatedHalfWidthNorm(word: String): Float {
        // Approximate half-width of an outlined bold monospace/display word on a ~360dp phone
        return (word.length * 0.029f).coerceIn(0.06f, 0.22f)
    }

    private fun finishRun(reason: String) {
        if (isGameOver) return
        isGameOver = true
        endReason = reason
        if (wordsCompleted > 0) {
            val accuracyBonus = accuracyPercent * 2
            val wpmBonus = currentWpm * 2
            score += accuracyBonus + wpmBonus
        }
    }

    companion object {
        const val DEFAULT_TIME_LIMIT_MS = 180_000L
        const val MAX_LIVES = 3
        const val LANE_COUNT = 4
        const val DANGER_LINE_Y = 0.88f
        const val SPEED_TIER_1 = 1.0f
        const val SPEED_TIER_2 = 1.2f
        const val SPEED_TIER_3 = 1.5f

        private const val BASE_FALL_SPEED_PER_SEC = 0.088f
        private const val INITIAL_SPAWN_DELAY_MS = 1_900L
        private const val TOP_LANE_CLEARANCE_Y = 0.30f
        private const val TOP_BAND_Y = 0.24f
        private const val HORIZONTAL_GAP_NORM = 0.05f
        private const val EDGE_MARGIN_NORM = 0.05f
        private const val TYPO_FLASH_DURATION_MS = 280L
    }
}
