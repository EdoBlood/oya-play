package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val oyaId: String = "",
    val oyaIdLower: String = "",
    val displayName: String = "",
    val avatarId: String = "avatar_lion",
    val role: String = "player",
    val coins: Long = 0L,
    val xp: Long = 0L,
    val level: Long = 1L,
    val wins: Long = 0L,
    val gamesPlayed: Long = 0L,
    val suspended: Boolean = false,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val lastCheckInDate: String = "",
    val lastCheckInAt: Timestamp? = null,
    val streakCount: Long = 0L,
    val lastMatchTxId: String = "",
    val flaggedForReview: Boolean = false,
    val flagReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val winRatePercent: Int
        get() = if (gamesPlayed <= 0L) 0 else ((wins.toDouble() / gamesPlayed.toDouble()) * 100.0).toInt()

    val xpIntoCurrentLevel: Long
        get() = xp % 500L

    val xpForNextLevel: Long
        get() = 500L

    val isAdminRole: Boolean
        get() = role == "admin"
}

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val visibility: String = "public",
    val oyaId: String = "",
    val oyaIdLower: String = "",
    val displayName: String = "",
    val avatarId: String = "avatar_lion",
    val level: Long = 1L,
    val xp: Long = 0L,
    val wins: Long = 0L,
    val gamesPlayed: Long = 0L,
    val suspended: Boolean = false,
    val flaggedForReview: Boolean = false,
    val flagReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "global",
    val matchDurationSec: Long = 180L,
    val enabledGameIds: List<String> = emptyList(),
    val featuredGameId: String = "block_puzzle",
    val featuredTournamentId: String = "",
    val announcementText: String = "",
    val announcementActive: Boolean = false,
    val gameOrder: List<String> = emptyList(),
    val gameTags: Map<String, String> = emptyMap(),
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val latestVersionCode: Long = 0L,
    val latestVersionName: String = "",
    val updateTitle: String = "",
    val updateNotes: String = "",
    val updateRequired: Boolean = false,
    val updateUrl: String = "",
    val contentRevision: Long = 0L,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RewardsConfig(
    @DocumentId val id: String = "global",
    val xpTarget: Long = 500L,
    val offersCount: Long = 0L,
    val offerTitle: String = "",
    val offerNotes: String = "",
    val questTitle: String = "Daily Arena Quests",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Tournament(
    @DocumentId val id: String = "",
    val visibility: String = "public",
    val name: String = "",
    val gameId: String = "",
    val gameName: String = "",
    val prizeDescription: String = "",
    val entryFee: Long = 0L,
    val bonusPoolCoins: Long = 0L,
    val platformFeePercent: Long = 10L,
    val payoutSplit: List<Long> = emptyList(),
    val payoutDone: Boolean = false,
    val winnerPrizeCoins: Long = 0L,
    val winnerAvatarId: String = "",
    val practiceAllowed: Boolean = true,
    val rules: String = "",
    val bannerUrl: String = "",
    val featured: Boolean = false,
    val winnerOyaId: String = "",
    val maxPlayers: Long = 32L,
    val playerCount: Long = 0L,
    val status: String = "upcoming",
    val startTime: Timestamp? = null,
    val endTime: Timestamp? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val startTimeMillis: Long get() = startTime?.toDate()?.time ?: 0L
    val endTimeMillis: Long get() = endTime?.toDate()?.time ?: 0L
}

@Keep
@IgnoreExtraProperties
data class TournamentEntry(
    @DocumentId val id: String = "",
    val tournamentId: String = "",
    val userId: String = "",
    val oyaId: String = "",
    val avatarId: String = "avatar_lion",
    val level: Long = 1L,
    val score: Long = 0L,
    val playsCount: Long = 0L,
    val visibility: String = "public",
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameMatch(
    @DocumentId val id: String = "",
    val gameId: String = "block_puzzle",
    val gameName: String = "Block Puzzle",
    val seed: Long = 0L,
    val timeLimitSec: Long = 180L,
    val tournamentId: String? = null,
    val status: String = "waiting",
    val participantUids: List<String> = emptyList(),
    val player1Uid: String = "",
    val player1OyaId: String = "",
    val player1AvatarId: String = "avatar_lion",
    val player1Level: Long = 1L,
    val player1Ready: Boolean = false,
    val player1Score: Long = 0L,
    val player1TimePlayedSec: Long = 0L,
    val player1TapCount: Long = 0L,
    val player1Uploaded: Boolean = false,
    val player2Uid: String = "",
    val player2OyaId: String = "",
    val player2AvatarId: String = "",
    val player2Level: Long = 1L,
    val player2Ready: Boolean = false,
    val player2Score: Long = 0L,
    val player2TimePlayedSec: Long = 0L,
    val player2TapCount: Long = 0L,
    val player2Uploaded: Boolean = false,
    val winnerUid: String = "",
    val uploadDeadlineMillis: Long = 0L,
    val entryFee: Long = 0L,
    val prizePool: Long = 0L,
    val platformFee: Long = 0L,
    val player1Paid: Boolean = false,
    val player2Paid: Boolean = false,
    val winnerPaid: Boolean = false,
    val player1Refunded: Boolean = false,
    val player2Refunded: Boolean = false,
    val rematchMatchId: String = "",
    val rematchRequestedByUid: String = "",
    val replayStatus: String = "",
    val flagReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoinTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val amount: Long = 0L,
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyCheckIn(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val streakDay: Long = 1L,
    val coinsAwarded: Long = 0L,
    val xpAwarded: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScoreboardEntry(
    @DocumentId val id: String = "",
    val visibility: String = "public",
    val scope: String = "global",
    val scopeKey: String = "global",
    val userId: String = "",
    val oyaId: String = "",
    val level: Long = 1L,
    val score: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorOyaId: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminEmailRecord(
    @DocumentId val id: String = "",
    val email: String = "",
    val emailLower: String = "",
    val label: String = "",
    val addedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminPasscodeRecord(
    val saltBase64: String = "",
    val hashBase64: String = "",
    val iterations: Int = 100_000,
    val passcodeLength: Int = 6,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CatalogGame(
    val id: String,
    val title: String,
    val genre: String,
    val tagline: String,
    val accentHex: Long,
    val comingSoon: Boolean = true
)

data class AvatarPreset(
    val id: String,
    val label: String,
    val badgeCode: String,
    val accentHex: Long
)

object OyaCatalog {
    const val TAGLINE = "PLAY • COMPETE • EARN • REPEAT"
    const val BOT_HANDLE = "@oyaplaybot"
    const val BOOTSTRAPPED_ADMIN_EMAIL = "davidmoses2510@gmail.com"
    const val DEFAULT_MATCH_DURATION_SEC = 180
    const val UPLOAD_WINDOW_MILLIS = 10L * 60L * 1000L // 10 minutes

    val games: List<CatalogGame> = listOf(
        CatalogGame("pop_the_balloon", "Pop the Balloon", "Reflex", "Pop neon balloons fast and chain big combos.", 0xFFFF6B00, comingSoon = false),
        CatalogGame("block_puzzle", "Block Puzzle", "Strategy", "Pick, drop, and clear lines before time runs out.", 0xFFC8FF00, comingSoon = false),
        CatalogGame("sky_climber", "Climber", "Arcade", "Climb sky towers higher before the clock hits zero.", 0xFF8B5CF6, comingSoon = false),
        CatalogGame("type_rush", "Type Rush", "Speed", "Type fast and stay accurate to beat your rival.", 0xFF38BDF8, comingSoon = false),
        CatalogGame("cannon_blocks", "Cannon Blocks", "Physics", "Blast stacked towers with precision shots.", 0xFFFF4D6D),
        CatalogGame("screw_puzzle", "Screw Puzzle", "Logic", "Unpin layered plates in the right order.", 0xFFFFB830),
        CatalogGame("hole_rush", "Hole Rush", "Action", "Sweep the arena and grow before time runs out.", 0xFFC8FF00),
        CatalogGame("runner_shooter", "Runner Shooter", "Action", "Run the road, shoot barrels, and grab gold cash.", 0xFFFF6B00, comingSoon = false),
        CatalogGame("color_tap", "Color Tap", "Speed", "Match vibrant shades under split-second pressure.", 0xFFFF4D6D),
        CatalogGame("memory_match", "Memory Match", "Brain", "Flip and pair tiles faster than your rival.", 0xFF8B5CF6)
    )

    val avatars: List<AvatarPreset> = listOf(
        AvatarPreset("avatar_lion", "Simba Spark", "LN", 0xFFFFB830),
        AvatarPreset("avatar_falcon", "Sky Falcon", "FC", 0xFFC8FF00),
        AvatarPreset("avatar_crown", "Gold Crown", "CR", 0xFFFF6B00),
        AvatarPreset("avatar_bolt", "Neon Bolt", "BL", 0xFF8B5CF6),
        AvatarPreset("avatar_panther", "Night Panther", "PT", 0xFFFF4D6D),
        AvatarPreset("avatar_drum", "Rhythm Ace", "DR", 0xFFC8FF00)
    )

    fun avatarById(id: String): AvatarPreset =
        avatars.firstOrNull { it.id == id } ?: avatars.first()

    fun isValidOyaId(input: String): Boolean =
        input.length in 3..20 && input.matches(Regex("^[A-Za-z0-9_]+$"))
}

@Keep
@IgnoreExtraProperties
data class ServerGameRun(
    val runId: String = "",
    val gameId: String = "",
    val seed: Long = 0L,
    val timeLimitSec: Int = OyaCatalog.DEFAULT_MATCH_DURATION_SEC,
    val seedSource: String = "firestore_online"
)

@Keep
@IgnoreExtraProperties
data class GameStatsRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gameId: String = "",
    val bestScore: Long = 0L,
    val lastScore: Long = 0L,
    val runsPlayed: Long = 0L,
    val totalKills: Long = 0L,
    val totalCash: Long = 0L,
    val longestCombo: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PracticeSaveOutcome(
    val verified: Boolean,
    val flagged: Boolean = false,
    val bestScore: Int = 0,
    val isNewBest: Boolean = false,
    val message: String = ""
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
