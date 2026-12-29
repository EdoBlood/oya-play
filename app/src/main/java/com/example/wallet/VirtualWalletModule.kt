package com.example.wallet

import com.example.model.ArenaStakeTier
import com.example.model.ArenaStakeTiers
import com.example.model.GameMatch

/**
 * Isolated virtual wallet boundary for OYA PLAY testing mode.
 *
 * All coins and prizes are strictly virtual in-app tokens. Games, lobbies, and
 * Game Over modals read quotes from this module instead of hardcoding fees or
 * payment logic so a real payment provider can be plugged in later without
 * modifying any game code.
 */
data class VirtualEntryQuote(
    val tier: ArenaStakeTier,
    val entryCoins: Long,
    val winnerPrizeCoins: Long,
    val totalPotCoins: Long,
    val arenaFeeCoins: Long,
    val canAfford: Boolean,
    val shortfallCoins: Long,
    val isTestingMode: Boolean = true
)

enum class VirtualSettlementType {
    NONE,
    WINNER_PRIZE,
    REFUND
}

data class VirtualSettlementPreview(
    val type: VirtualSettlementType,
    val amountCoins: Long,
    val alreadyClaimed: Boolean
)

interface VirtualWalletService {
    val isTestingMode: Boolean
    val currencyLabel: String
    val availableTiers: List<ArenaStakeTier>

    fun quoteEntry(tier: ArenaStakeTier, currentBalanceCoins: Long): VirtualEntryQuote
    fun previewSettlement(match: GameMatch, currentUid: String): VirtualSettlementPreview
    fun isValidEntryFee(entryFee: Long): Boolean
}

class OyaVirtualWalletService : VirtualWalletService {
    override val isTestingMode: Boolean = true
    override val currencyLabel: String = "OYA Coins (Virtual)"
    override val availableTiers: List<ArenaStakeTier> = listOf(
        ArenaStakeTiers.FREE,
        ArenaStakeTiers.QUICK,
        ArenaStakeTiers.PRO,
        ArenaStakeTiers.CHAMPION
    )

    override fun quoteEntry(tier: ArenaStakeTier, currentBalanceCoins: Long): VirtualEntryQuote {
        val safeBalance = currentBalanceCoins.coerceAtLeast(0L)
        val shortfall = (tier.entryFee - safeBalance).coerceAtLeast(0L)
        return VirtualEntryQuote(
            tier = tier,
            entryCoins = tier.entryFee,
            winnerPrizeCoins = tier.prizePool,
            totalPotCoins = tier.totalPot,
            arenaFeeCoins = tier.platformFee,
            canAfford = shortfall == 0L,
            shortfallCoins = shortfall,
            isTestingMode = isTestingMode
        )
    }

    override fun previewSettlement(match: GameMatch, currentUid: String): VirtualSettlementPreview {
        if (match.entryFee <= 0L) {
            return VirtualSettlementPreview(VirtualSettlementType.NONE, 0L, false)
        }
        val isP1 = match.player1Uid == currentUid
        val isP2 = match.player2Uid == currentUid
        if (!isP1 && !isP2) {
            return VirtualSettlementPreview(VirtualSettlementType.NONE, 0L, false)
        }

        val isCancelled = match.status == "cancelled"
        val isCompleted = match.status == "completed"
        val isDraw = isCompleted && match.winnerUid.isBlank() && match.player2Uid.isNotBlank()
        val isWinner = isCompleted && match.winnerUid == currentUid
        val myPaid = if (isP1) match.player1Paid else match.player2Paid
        val myRefunded = if (isP1) match.player1Refunded else match.player2Refunded

        return when {
            isWinner && match.player1Paid && match.player2Paid -> VirtualSettlementPreview(
                type = VirtualSettlementType.WINNER_PRIZE,
                amountCoins = match.prizePool,
                alreadyClaimed = match.winnerPaid
            )
            (isCancelled || isDraw) && myPaid -> VirtualSettlementPreview(
                type = VirtualSettlementType.REFUND,
                amountCoins = match.entryFee,
                alreadyClaimed = myRefunded
            )
            else -> VirtualSettlementPreview(VirtualSettlementType.NONE, 0L, false)
        }
    }

    override fun isValidEntryFee(entryFee: Long): Boolean = ArenaStakeTiers.isValidEntryFee(entryFee)
}

object OyaWalletModule {
    val service: VirtualWalletService = OyaVirtualWalletService()
}
