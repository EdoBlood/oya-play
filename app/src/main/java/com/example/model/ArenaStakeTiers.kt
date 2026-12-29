package com.example.model

/**
 * Virtual OYA Coin 1v1 Challenge Stake Tiers (Creator Program compliant:
 * virtual in-app coins earned free from daily streaks — zero real-money deposits or cash out).
 *
 * Tier math mirrors the exact 1v1 pool split:
 * - Free Play: 0 + 0 = 0 (Winner 0, Arena Fee 0)
 * - Quick Duel: 24 + 24 = 48 (Winner 40, Arena Fee 8)
 * - Pro Duel: 60 + 60 = 120 (Winner 100, Arena Fee 20)
 * - Champion Duel: 120 + 120 = 240 (Winner 200, Arena Fee 40)
 */
data class ArenaStakeTier(
    val id: String,
    val label: String,
    val entryFee: Long,
    val prizePool: Long,
    val platformFee: Long
) {
    val totalPot: Long get() = entryFee * 2L
    val isFree: Boolean get() = entryFee <= 0L
}

object ArenaStakeTiers {
    val FREE = ArenaStakeTier(
        id = "free",
        label = "Free Play",
        entryFee = 0L,
        prizePool = 0L,
        platformFee = 0L
    )

    val QUICK = ArenaStakeTier(
        id = "quick_24",
        label = "Quick Duel",
        entryFee = 24L,
        prizePool = 40L,
        platformFee = 8L
    )

    val PRO = ArenaStakeTier(
        id = "pro_60",
        label = "Pro Duel",
        entryFee = 60L,
        prizePool = 100L,
        platformFee = 20L
    )

    val CHAMPION = ArenaStakeTier(
        id = "champ_120",
        label = "Champion",
        entryFee = 120L,
        prizePool = 200L,
        platformFee = 40L
    )

    val all: List<ArenaStakeTier> = listOf(FREE, QUICK, PRO, CHAMPION)

    fun byEntryFee(entryFee: Long): ArenaStakeTier =
        all.firstOrNull { it.entryFee == entryFee } ?: FREE

    fun isValidEntryFee(entryFee: Long): Boolean =
        all.any { it.entryFee == entryFee }

    fun feePercent(tier: ArenaStakeTier): Int {
        if (tier.totalPot <= 0L) return 0
        return ((tier.platformFee.toDouble() / tier.totalPot.toDouble()) * 100.0).toInt()
    }
}
