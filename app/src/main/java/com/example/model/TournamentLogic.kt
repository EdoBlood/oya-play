package com.example.model

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Tabs on the redesigned Tournaments list screen.
 */
enum class TournamentTab(val label: String) {
    LIVE("Live"),
    UPCOMING("Upcoming"),
    ENDED("Ended")
}

/**
 * Pure Kotlin helpers for tournament status, prize pot math, countdowns, and payouts.
 * Kept free of Android framework dependencies so it can be unit-tested on the JVM.
 */
object TournamentPotMath {

    /** Default percentage split for top 3 places when a tournament has no custom split. */
    val DEFAULT_SPLIT_TOP_3 = listOf(50, 30, 20)

    /** Larger split used when displaying ranks 1..10 payouts on full pools. */
    val DEFAULT_SPLIT_TOP_10 = listOf(35, 22, 14, 9, 6, 4, 3, 3, 2, 2)

    fun effectiveStatus(tournament: Tournament, nowMs: Long = System.currentTimeMillis()): String {
        val raw = tournament.status.lowercase()
        val startMs = tournament.startTimeMillis
        val endMs = tournament.endTimeMillis
        return when {
            raw == "cancelled" -> "cancelled"
            raw == "completed" || raw == "ended" -> "completed"
            endMs in 1L..nowMs -> "completed"
            raw == "upcoming" && startMs > nowMs -> "upcoming"
            raw == "upcoming" && startMs in 1L..nowMs -> "active"
            else -> "active"
        }
    }

    fun tabForTournament(tournament: Tournament, nowMs: Long = System.currentTimeMillis()): TournamentTab {
        return when (effectiveStatus(tournament, nowMs)) {
            "upcoming" -> TournamentTab.UPCOMING
            "completed", "cancelled" -> TournamentTab.ENDED
            else -> TournamentTab.LIVE
        }
    }

    fun isFree(tournament: Tournament): Boolean = tournament.entryFee <= 0L

    fun isFull(tournament: Tournament): Boolean =
        tournament.maxPlayers > 0L && tournament.playerCount >= tournament.maxPlayers

    fun slotsRemaining(tournament: Tournament): Int =
        max(0L, tournament.maxPlayers - tournament.playerCount).toInt()

    fun slotsRemainingLabel(tournament: Tournament): String {
        val left = slotsRemaining(tournament)
        return when {
            left <= 0 -> "Full"
            left == 1 -> "1 slot left"
            else -> "$left slots left"
        }
    }

    fun clampedFeePercent(platformFeePercent: Int): Int =
        platformFeePercent.coerceIn(0, 30)

    fun grossPoolCoins(entryFee: Int, players: Int, bonusPoolCoins: Int): Int {
        val safeFee = max(0, entryFee).toLong()
        val safePlayers = max(0, players).toLong()
        val safeBonus = max(0, bonusPoolCoins).toLong()
        return (safeFee * safePlayers + safeBonus).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun netPoolCoins(
        entryFee: Int,
        players: Int,
        bonusPoolCoins: Int,
        platformFeePercent: Int
    ): Int {
        val fee = clampedFeePercent(platformFeePercent)
        val entryTotal = max(0, entryFee).toLong() * max(0, players).toLong()
        val afterRake = (entryTotal * (100 - fee)) / 100L
        val total = afterRake + max(0, bonusPoolCoins).toLong()
        return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun currentPotCoins(tournament: Tournament): Int =
        netPoolCoins(
            entryFee = tournament.entryFee.toInt(),
            players = tournament.playerCount.toInt(),
            bonusPoolCoins = tournament.bonusPoolCoins.toInt(),
            platformFeePercent = tournament.platformFeePercent.toInt()
        )

    fun minPotCoins(tournament: Tournament): Int {
        val baselinePlayers = max(2, tournament.playerCount.toInt())
        return netPoolCoins(
            entryFee = tournament.entryFee.toInt(),
            players = baselinePlayers,
            bonusPoolCoins = tournament.bonusPoolCoins.toInt(),
            platformFeePercent = tournament.platformFeePercent.toInt()
        )
    }

    fun maxPotCoins(tournament: Tournament): Int =
        netPoolCoins(
            entryFee = tournament.entryFee.toInt(),
            players = max(2, tournament.maxPlayers.toInt()),
            bonusPoolCoins = tournament.bonusPoolCoins.toInt(),
            platformFeePercent = tournament.platformFeePercent.toInt()
        )

    fun effectiveSplit(tournament: Tournament): List<Int> {
        val custom = tournament.payoutSplit.map { it.toInt() }.filter { it > 0 }
        if (custom.isNotEmpty() && custom.sum() == 100) return custom
        return if (tournament.maxPlayers >= 12L) DEFAULT_SPLIT_TOP_10 else DEFAULT_SPLIT_TOP_3
    }

    /**
     * Splits [poolCoins] according to [splitPercentages] (normalized if sum != 100).
     * Any rounding remainder is awarded to 1st place so payouts never exceed or underpay the pool.
     */
    fun distributePool(poolCoins: Int, splitPercentages: List<Int>): List<Int> {
        if (poolCoins <= 0 || splitPercentages.isEmpty()) return emptyList()
        val positive = splitPercentages.map { max(0, it) }
        val totalPct = positive.sum()
        if (totalPct <= 0) return emptyList()

        val raw = positive.map { pct ->
            ((poolCoins.toLong() * pct.toLong()) / totalPct.toLong()).toInt()
        }.toMutableList()
        val remainder = poolCoins - raw.sum()
        if (remainder > 0 && raw.isNotEmpty()) {
            raw[0] = raw[0] + remainder
        }
        return raw
    }

    fun prizeBreakdown(tournament: Tournament, useMaxPot: Boolean = false): List<Pair<Int, Int>> {
        val pool = if (useMaxPot) maxPotCoins(tournament) else currentPotCoins(tournament).let {
            if (it > 0) it else minPotCoins(tournament)
        }
        val split = effectiveSplit(tournament)
        val amounts = distributePool(pool, split)
        return amounts.mapIndexed { idx, amount -> (idx + 1) to amount }
            .filter { it.second > 0 }
    }

    fun prizeForRank(rank: Int, tournament: Tournament, useMaxPot: Boolean = false): Int {
        if (rank <= 0) return 0
        val pool = if (useMaxPot) maxPotCoins(tournament) else currentPotCoins(tournament).let {
            if (it > 0) it else minPotCoins(tournament)
        }
        val split = effectiveSplit(tournament)
        val amounts = distributePool(pool, split)
        return amounts.getOrNull(rank - 1) ?: 0
    }

    fun formatCoinsCompact(coins: Int): String {
        val safe = max(0, coins)
        return when {
            safe >= 1_000_000 -> {
                val value = (safe / 10_000.0).roundToInt() / 100.0
                "${trimTrailingZeros(value)}M"
            }
            safe >= 1_000 -> {
                val value = (safe / 10.0).roundToInt() / 100.0
                "${trimTrailingZeros(value)}k"
            }
            else -> safe.toString()
        }
    }

    private fun trimTrailingZeros(value: Double): String {
        val formatted = "%.2f".format(java.util.Locale.US, value)
        return formatted.trimEnd('0').trimEnd('.')
    }

    fun formatPotRangeCompact(tournament: Tournament): String {
        val minPot = minPotCoins(tournament)
        val maxPot = maxPotCoins(tournament)
        if (minPot <= 0 && maxPot <= 0) {
            return tournament.prizeDescription.ifBlank { "Bragging Rights" }
        }
        return if (minPot == maxPot) {
            "${formatCoinsCompact(minPot)} OYA"
        } else {
            "${formatCoinsCompact(minPot)} – ${formatCoinsCompact(maxPot)}"
        }
    }

    fun formatCountdown(targetTimeMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (targetTimeMs <= 0L) return "--:--"
        val remainingSec = max(0L, (targetTimeMs - nowMs) / 1000L)
        if (remainingSec <= 0L) return "00m: 00s"
        val days = remainingSec / 86_400L
        val hours = (remainingSec % 86_400L) / 3_600L
        val minutes = (remainingSec % 3_600L) / 60L
        val seconds = remainingSec % 60L
        return when {
            days > 0L -> String.format(java.util.Locale.US, "%dd: %02dh: %02dm: %02ds", days, hours, minutes, seconds)
            hours > 0L -> String.format(java.util.Locale.US, "%02dh: %02dm: %02ds", hours, minutes, seconds)
            else -> String.format(java.util.Locale.US, "%02dm: %02ds", minutes, seconds)
        }
    }

    fun buildShareInviteText(tournament: Tournament): String {
        val entryLabel = if (isFree(tournament)) "Free entry" else "${tournament.entryFee} OYA entry"
        val potLabel = formatPotRangeCompact(tournament)
        return "Join my ${tournament.gameName} tournament \"${tournament.name}\" on OYA PLAY! " +
            "Victory pot: $potLabel ($entryLabel). Think you can beat my high score?"
    }
}
