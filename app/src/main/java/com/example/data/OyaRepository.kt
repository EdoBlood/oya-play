package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AdminEmailRecord
import com.example.model.AdminLog
import com.example.model.AdminPasscodeRecord
import com.example.model.AppConfig
import com.example.model.ArenaStakeTier
import com.example.model.ArenaStakeTiers
import com.example.model.CoinTransaction
import com.example.model.DailyCheckIn
import com.example.model.DailyStreakRewards
import com.example.model.GameMatch
import com.example.model.OyaCatalog
import com.example.model.PlayerProfile
import com.example.model.RewardsConfig
import com.example.model.ScoreboardEntry
import com.example.model.StreakClaimResult
import com.example.model.Tournament
import com.example.model.TournamentEntry
import com.example.model.UserAccount
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class OyaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    val onlineGames: OyaOnlineGameService = OyaOnlineGameService(db, auth)

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.unwrapFirestoreError(op: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    // --- User Account & OYA ID Onboarding ---

    fun observeUserAccount(userId: String): Flow<UserAccount?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user account listener." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .unwrapFirestoreError(OperationType.GET, path, uid)
        )
    }

    suspend fun checkOyaIdAvailability(oyaId: String): Result<Boolean> {
        val cleaned = oyaId.trim()
        if (!OyaCatalog.isValidOyaId(cleaned)) {
            return Result.failure(IllegalArgumentException("Use 3-20 letters, numbers, or underscores."))
        }
        val lower = cleaned.lowercase(Locale.ROOT)
        val path = "usernames/$lower"
        return try {
            requireUserId()
            val doc = db.collection("usernames").document(lower).get().await()
            Result.success(!doc.exists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createOyaAccount(
        oyaId: String,
        displayName: String,
        avatarId: String
    ): Result<Unit> {
        val trimmedId = oyaId.trim()
        if (!OyaCatalog.isValidOyaId(trimmedId)) {
            return Result.failure(IllegalArgumentException("OYA ID must be 3-20 letters, numbers, or underscores."))
        }
        val lower = trimmedId.lowercase(Locale.ROOT)
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val email = auth.currentUser?.email.orEmpty()
        val safeName = displayName.trim().ifBlank { trimmedId }.take(50)
        val path = "users/$uid"

        return try {
            val existingReservation = db.collection("usernames").document(lower).get().await()
            if (existingReservation.exists()) {
                return Result.failure(IllegalStateException("That OYA ID is already taken. Try another."))
            }

            val batch = db.batch()
            val usernameRef = db.collection("usernames").document(lower)
            batch.set(
                usernameRef,
                mapOf(
                    "userId" to uid,
                    "oyaId" to trimmedId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val userRef = db.collection("users").document(uid)
            batch.set(
                userRef,
                mapOf(
                    "userId" to uid,
                    "email" to email,
                    "oyaId" to trimmedId,
                    "oyaIdLower" to lower,
                    "displayName" to safeName,
                    "avatarId" to avatarId,
                    "role" to "player",
                    "coins" to 0L,
                    "xp" to 0L,
                    "level" to 1L,
                    "wins" to 0L,
                    "gamesPlayed" to 0L,
                    "suspended" to false,
                    "soundEnabled" to true,
                    "hapticsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val playerRef = db.collection("players").document(uid)
            batch.set(
                playerRef,
                mapOf(
                    "userId" to uid,
                    "visibility" to "public",
                    "oyaId" to trimmedId,
                    "oyaIdLower" to lower,
                    "displayName" to safeName,
                    "avatarId" to avatarId,
                    "level" to 1L,
                    "xp" to 0L,
                    "wins" to 0L,
                    "gamesPlayed" to 0L,
                    "suspended" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        avatarId: String,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean
    ): Result<Unit> {
        val trimmedName = displayName.trim().take(50)
        if (trimmedName.isBlank()) {
            return Result.failure(IllegalArgumentException("Display name cannot be empty."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid"
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "displayName" to trimmedName,
                    "avatarId" to avatarId,
                    "soundEnabled" to soundEnabled,
                    "hapticsEnabled" to hapticsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("players").document(uid),
                mapOf(
                    "displayName" to trimmedName,
                    "avatarId" to avatarId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(oyaIdLower: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid"
        return try {
            val batch = db.batch()
            batch.delete(db.collection("users").document(uid))
            batch.delete(db.collection("players").document(uid))
            if (oyaIdLower.isNotBlank()) {
                batch.delete(db.collection("usernames").document(oyaIdLower))
            }
            batch.commit().await()
            auth.currentUser?.delete()?.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- App Config ---

    fun observeAppConfig(): Flow<AppConfig> = flow {
        val uid = requireUserId()
        val path = "appConfig/global"
        emitAll(
            db.collection("appConfig").document("global")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) AppConfig()
                    else snap.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: AppConfig()
                }
                .unwrapFirestoreError(OperationType.GET, path, uid)
        )
    }

    fun observeRewardsConfig(): Flow<RewardsConfig> = flow {
        val uid = requireUserId()
        val path = "rewardsConfig/global"
        emitAll(
            db.collection("rewardsConfig").document("global")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) RewardsConfig()
                    else snap.toObject(RewardsConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: RewardsConfig()
                }
                .unwrapFirestoreError(OperationType.GET, path, uid)
        )
    }

    // --- Public Players & Scoreboard ---

    fun observePublicPlayers(): Flow<List<PlayerProfile>> = flow {
        val uid = requireUserId()
        val path = "players"
        emitAll(
            db.collection("players")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.xp }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    suspend fun findPlayerByOyaId(oyaIdQuery: String): Result<PlayerProfile?> {
        val lower = oyaIdQuery.trim().lowercase(Locale.ROOT)
        if (lower.length < 3) {
            return Result.failure(IllegalArgumentException("Enter at least 3 characters."))
        }
        return try {
            requireUserId()
            val snap = db.collection("players")
                .whereEqualTo("visibility", "public")
                .whereEqualTo("oyaIdLower", lower)
                .limit(1)
                .get()
                .await()
            val player = snap.toObjects(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).firstOrNull()
            Result.success(player)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "players")
            Result.failure(e)
        }
    }

    fun observeScoreboard(): Flow<List<ScoreboardEntry>> = flow {
        val uid = requireUserId()
        val path = "scoreboard"
        emitAll(
            db.collection("scoreboard")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ScoreboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.score }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    // --- Tournaments ---

    fun observeTournaments(): Flow<List<Tournament>> = flow {
        val uid = requireUserId()
        val path = "tournaments"
        emitAll(
            db.collection("tournaments")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Tournament::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    fun observeTournamentEntries(tournamentId: String): Flow<List<TournamentEntry>> = flow {
        val uid = requireUserId()
        val path = "tournaments/$tournamentId/entries"
        emitAll(
            db.collection("tournaments").document(tournamentId).collection("entries")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap ->
                    snap.toObjects(TournamentEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.score }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    suspend fun joinTournament(tournament: Tournament, account: UserAccount): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (account.suspended) {
            return Result.failure(IllegalStateException("Suspended accounts cannot join tournaments."))
        }
        val path = "tournaments/${tournament.id}"
        val tournamentRef = db.collection("tournaments").document(tournament.id)
        val entryRef = tournamentRef.collection("entries").document(uid)
        val userRef = db.collection("users").document(uid)
        val nowTs = System.currentTimeMillis()
        return try {
            db.runTransaction { tx ->
                val freshTourSnap = tx.get(tournamentRef)
                if (!freshTourSnap.exists()) {
                    throw IllegalStateException("Tournament no longer exists.")
                }
                val freshTour = freshTourSnap.toObject(Tournament::class.java)
                    ?: throw IllegalStateException("Could not load tournament details.")
                if (freshTour.status !in listOf("upcoming", "active")) {
                    throw IllegalStateException("This tournament is no longer open.")
                }
                if (freshTour.playerCount >= freshTour.maxPlayers) {
                    throw IllegalStateException("Tournament is already full.")
                }
                if (tx.get(entryRef).exists()) {
                    throw IllegalStateException("You have already joined this tournament.")
                }
                val fee = freshTour.entryFee.coerceAtLeast(0L)
                if (fee > 0L) {
                    val freshUser = tx.get(userRef).toObject(UserAccount::class.java)
                        ?: throw IllegalStateException("Account unavailable.")
                    if (freshUser.coins < fee) {
                        throw IllegalStateException("You need $fee OYA coins to join (you have ${freshUser.coins}).")
                    }
                    val txId = "tjoin__${tournament.id}__$nowTs"
                    val coinTxRef = userRef.collection("coinTransactions").document(txId)
                    tx.set(
                        coinTxRef,
                        mapOf(
                            "userId" to uid,
                            "amount" to -fee,
                            "reason" to "Entry: ${freshTour.name}".take(100),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        userRef,
                        mapOf(
                            "coins" to (freshUser.coins - fee),
                            "lastMatchTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.set(
                    entryRef,
                    mapOf(
                        "tournamentId" to tournament.id,
                        "userId" to uid,
                        "oyaId" to account.oyaId,
                        "avatarId" to account.avatarId,
                        "level" to account.level,
                        "score" to 0L,
                        "playsCount" to 0L,
                        "visibility" to "public",
                        "joinedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    tournamentRef,
                    mapOf(
                        "playerCount" to (freshTour.playerCount + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveTournament(tournamentId: String): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "tournaments/$tournamentId"
        val tournamentRef = db.collection("tournaments").document(tournamentId)
        val entryRef = tournamentRef.collection("entries").document(uid)
        val userRef = db.collection("users").document(uid)
        val nowTs = System.currentTimeMillis()
        return try {
            val refunded = db.runTransaction { tx ->
                val entrySnap = tx.get(entryRef)
                if (!entrySnap.exists()) return@runTransaction 0L
                val freshTour = tx.get(tournamentRef).toObject(Tournament::class.java)
                    ?: throw IllegalStateException("Tournament unavailable.")
                val fee = freshTour.entryFee.coerceAtLeast(0L)
                if (fee > 0L && freshTour.status == "active") {
                    throw IllegalStateException("Paid live tournaments cannot be refunded after kickoff.")
                }
                if (fee > 0L && freshTour.status in listOf("upcoming", "cancelled")) {
                    val freshUser = tx.get(userRef).toObject(UserAccount::class.java)
                        ?: throw IllegalStateException("Account unavailable.")
                    val txId = "trefund__${tournamentId}__$nowTs"
                    val coinTxRef = userRef.collection("coinTransactions").document(txId)
                    tx.set(
                        coinTxRef,
                        mapOf(
                            "userId" to uid,
                            "amount" to fee,
                            "reason" to "Refund: ${freshTour.name}".take(100),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        userRef,
                        mapOf(
                            "coins" to (freshUser.coins + fee),
                            "lastMatchTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.delete(entryRef)
                tx.update(
                    tournamentRef,
                    mapOf(
                        "playerCount" to (freshTour.playerCount - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                fee
            }.await()
            Result.success(refunded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun submitTournamentScore(tournamentId: String, score: Long): Result<Boolean> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanScore = score.coerceIn(0L, 100_000L)
        val path = "tournaments/$tournamentId/entries/$uid"
        val tournamentRef = db.collection("tournaments").document(tournamentId)
        val entryRef = tournamentRef.collection("entries").document(uid)
        return try {
            val isNewBest = db.runTransaction { tx ->
                val tourSnap = tx.get(tournamentRef)
                val tour = tourSnap.toObject(Tournament::class.java) ?: return@runTransaction false
                if (tour.status != "active") return@runTransaction false
                val entrySnap = tx.get(entryRef)
                if (!entrySnap.exists()) return@runTransaction false
                val prevScore = entrySnap.getLong("score") ?: 0L
                val prevPlays = entrySnap.getLong("playsCount") ?: 0L
                val best = maxOf(prevScore, cleanScore)
                tx.update(
                    entryRef,
                    mapOf(
                        "score" to best,
                        "playsCount" to (prevPlays + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                cleanScore > prevScore
            }.await()
            Result.success(isNewBest)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Rewards & Check-ins ---

    fun observeCoinTransactions(userId: String): Flow<List<CoinTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$userId/coinTransactions"
        emitAll(
            db.collection("users").document(userId).collection("coinTransactions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(CoinTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    fun observeCheckIns(userId: String): Flow<List<DailyCheckIn>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$userId/checkins"
        emitAll(
            db.collection("users").document(userId).collection("checkins")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DailyCheckIn::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    suspend fun recordDailyCheckIn(): Result<StreakClaimResult> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val dateKey = DailyStreakRewards.todayDateKey()
        val yesterdayKey = DailyStreakRewards.yesterdayDateKey()
        val userRef = db.collection("users").document(uid)
        val playerRef = db.collection("players").document(uid)
        val checkInRef = userRef.collection("checkins").document(dateKey)
        val txRef = userRef.collection("coinTransactions").document("checkin_$dateKey")
        val path = "users/$uid/checkins/$dateKey"

        return try {
            val claimResult = db.runTransaction { tx ->
                val checkInSnap = tx.get(checkInRef)
                if (checkInSnap.exists()) {
                    throw IllegalStateException("Already checked in today.")
                }
                val userSnap = tx.get(userRef)
                if (!userSnap.exists()) {
                    throw IllegalStateException("Player account not found.")
                }
                val playerSnap = tx.get(playerRef)

                val lastCheckInDate = userSnap.getString("lastCheckInDate").orEmpty()
                if (lastCheckInDate == dateKey) {
                    throw IllegalStateException("Already checked in today.")
                }
                val lastCheckInAt = userSnap.getTimestamp("lastCheckInAt")
                val lastStreakCount = (userSnap.getLong("streakCount") ?: 0L).toInt().coerceAtLeast(0)

                val continuedFromYesterday = lastCheckInAt != null &&
                    DailyStreakRewards.todayDateKey(lastCheckInAt.toDate().time) == yesterdayKey &&
                    lastStreakCount > 0

                val newStreakDay = if (continuedFromYesterday) lastStreakCount + 1 else 1
                val reward = DailyStreakRewards.rewardForStreakDay(newStreakDay)

                val oldCoins = userSnap.getLong("coins") ?: 0L
                val oldXp = userSnap.getLong("xp") ?: 0L
                val oldLevel = userSnap.getLong("level") ?: DailyStreakRewards.levelForXp(oldXp)

                val newCoins = oldCoins + reward.coins
                val newXp = oldXp + reward.xp
                val newLevel = DailyStreakRewards.levelForXp(newXp)
                val leveledUp = newLevel > oldLevel

                tx.set(
                    checkInRef,
                    mapOf(
                        "userId" to uid,
                        "dateKey" to dateKey,
                        "streakDay" to newStreakDay.toLong(),
                        "coinsAwarded" to reward.coins,
                        "xpAwarded" to reward.xp,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "amount" to reward.coins,
                        "reason" to DailyStreakRewards.reasonText(newStreakDay, reward.isJackpot),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    userRef,
                    mapOf(
                        "coins" to newCoins,
                        "xp" to newXp,
                        "level" to newLevel,
                        "lastCheckInDate" to dateKey,
                        "lastCheckInAt" to FieldValue.serverTimestamp(),
                        "streakCount" to newStreakDay.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (playerSnap.exists()) {
                    tx.update(
                        playerRef,
                        mapOf(
                            "xp" to newXp,
                            "level" to newLevel,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                StreakClaimResult(
                    dateKey = dateKey,
                    streakDay = newStreakDay,
                    cycleDay = reward.cycleDay,
                    coinsAwarded = reward.coins,
                    xpAwarded = reward.xp,
                    newCoins = newCoins,
                    newXp = newXp,
                    newLevel = newLevel,
                    leveledUp = leveledUp
                )
            }.await()
            Result.success(claimResult)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Shared Match Engine ---

    fun observeMyMatches(userId: String): Flow<List<GameMatch>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "matches"
        emitAll(
            db.collection("matches")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GameMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    fun observeWaitingMatches(): Flow<List<GameMatch>> = flow {
        val uid = requireUserId()
        val path = "matches"
        emitAll(
            db.collection("matches")
                .whereEqualTo("status", "waiting")
                .snapshots()
                .map { snap ->
                    snap.toObjects(GameMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    fun observeMatch(matchId: String): Flow<GameMatch?> = flow {
        val uid = requireUserId()
        val path = "matches/$matchId"
        emitAll(
            db.collection("matches").document(matchId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(GameMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .unwrapFirestoreError(OperationType.GET, path, uid)
        )
    }

    suspend fun createMatch(
        creator: UserAccount,
        gameId: String,
        gameName: String,
        timeLimitSec: Long,
        opponent: PlayerProfile? = null,
        tournamentId: String? = null,
        stakeTier: ArenaStakeTier = ArenaStakeTiers.FREE
    ): Result<String> {
        if (creator.suspended) {
            return Result.failure(IllegalStateException("Suspended accounts cannot start matches."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!ArenaStakeTiers.isValidEntryFee(stakeTier.entryFee)) {
            return Result.failure(IllegalArgumentException("Invalid challenge tier selected."))
        }
        val docRef = db.collection("matches").document()
        val path = docRef.path
        val seedResult = onlineGames.startOnlineGameRun(gameId = gameId, mode = "match_seed")
        val seed = seedResult.getOrElse { return Result.failure(it) }.seed
        val participants = if (opponent != null) listOf(uid, opponent.userId) else listOf(uid)
        val initialStatus = if (opponent != null) "ready_check" else "waiting"

        val payload = mapOf(
            "gameId" to gameId,
            "gameName" to gameName,
            "seed" to seed,
            "timeLimitSec" to OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
            "tournamentId" to tournamentId?.takeIf { it.isNotBlank() },
            "status" to initialStatus,
            "participantUids" to participants,
            "player1Uid" to uid,
            "player1OyaId" to creator.oyaId,
            "player1AvatarId" to creator.avatarId,
            "player1Level" to creator.level,
            "player1Ready" to false,
            "player1Score" to 0L,
            "player1TimePlayedSec" to 0L,
            "player1TapCount" to 0L,
            "player1Uploaded" to false,
            "player2Uid" to (opponent?.userId ?: ""),
            "player2OyaId" to (opponent?.oyaId ?: ""),
            "player2AvatarId" to (opponent?.avatarId ?: ""),
            "player2Level" to (opponent?.level ?: 1L),
            "player2Ready" to false,
            "player2Score" to 0L,
            "player2TimePlayedSec" to 0L,
            "player2TapCount" to 0L,
            "player2Uploaded" to false,
            "winnerUid" to "",
            "uploadDeadlineMillis" to 0L,
            "entryFee" to stakeTier.entryFee,
            "prizePool" to stakeTier.prizePool,
            "platformFee" to stakeTier.platformFee,
            "player1Paid" to (!stakeTier.isFree),
            "player2Paid" to false,
            "winnerPaid" to false,
            "player1Refunded" to false,
            "player2Refunded" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }

        return try {
            if (stakeTier.isFree) {
                docRef.set(payload).await()
            } else {
                val userRef = db.collection("users").document(uid)
                val txId = "stake_${docRef.id}"
                val txRef = userRef.collection("coinTransactions").document(txId)
                db.runTransaction { tx ->
                    val userSnap = tx.get(userRef)
                    val currentCoins = userSnap.getLong("coins") ?: 0L
                    if (currentCoins < stakeTier.entryFee) {
                        throw IllegalStateException("Need ${stakeTier.entryFee} OYA Coins (you have $currentCoins).")
                    }
                    tx.set(docRef, payload)
                    tx.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "amount" to -stakeTier.entryFee,
                            "reason" to "${stakeTier.label} Entry • $gameName",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        userRef,
                        mapOf(
                            "coins" to (currentCoins - stakeTier.entryFee),
                            "lastMatchTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinWaitingMatch(match: GameMatch, joiner: UserAccount): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (match.player1Uid == uid) {
            return Result.failure(IllegalStateException("You cannot join your own open match."))
        }
        val path = "matches/${match.id}"
        return try {
            val matchRef = db.collection("matches").document(match.id)
            if (match.entryFee <= 0L) {
                matchRef.update(
                    mapOf(
                        "player2Uid" to uid,
                        "player2OyaId" to joiner.oyaId,
                        "player2AvatarId" to joiner.avatarId,
                        "player2Level" to joiner.level,
                        "participantUids" to listOf(match.player1Uid, uid),
                        "status" to "ready_check",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val userRef = db.collection("users").document(uid)
                val txId = "stake_${match.id}"
                val txRef = userRef.collection("coinTransactions").document(txId)
                val tier = ArenaStakeTiers.byEntryFee(match.entryFee)
                db.runTransaction { tx ->
                    val matchSnap = tx.get(matchRef)
                    val userSnap = tx.get(userRef)
                    val liveStatus = matchSnap.getString("status").orEmpty()
                    val liveP2Uid = matchSnap.getString("player2Uid").orEmpty()
                    val liveEntryFee = matchSnap.getLong("entryFee") ?: match.entryFee
                    if (liveStatus != "waiting" || liveP2Uid.isNotBlank()) {
                        throw IllegalStateException("This match has already been joined.")
                    }
                    if (liveEntryFee != match.entryFee) {
                        throw IllegalStateException("Match stake changed. Please refresh open lobbies.")
                    }
                    val currentCoins = userSnap.getLong("coins") ?: 0L
                    if (currentCoins < liveEntryFee) {
                        throw IllegalStateException("Need $liveEntryFee OYA Coins to join (you have $currentCoins).")
                    }
                    tx.update(
                        matchRef,
                        mapOf(
                            "player2Uid" to uid,
                            "player2OyaId" to joiner.oyaId,
                            "player2AvatarId" to joiner.avatarId,
                            "player2Level" to joiner.level,
                            "participantUids" to listOf(match.player1Uid, uid),
                            "player2Paid" to true,
                            "status" to "ready_check",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "amount" to -liveEntryFee,
                            "reason" to "${tier.label} Entry • ${match.gameName}",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        userRef,
                        mapOf(
                            "coins" to (currentCoins - liveEntryFee),
                            "lastMatchTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setPlayerReady(match: GameMatch, ready: Boolean): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val isP1 = match.player1Uid == uid
        val isP2 = match.player2Uid == uid
        if (!isP1 && !isP2) {
            return Result.failure(IllegalStateException("Not a participant in this match."))
        }
        val otherReady = if (isP1) match.player2Ready else match.player1Ready
        val nextStatus = if (ready && otherReady && match.player2Uid.isNotBlank()) "countdown" else "ready_check"
        val readyField = if (isP1) "player1Ready" else "player2Ready"
        val path = "matches/${match.id}"
        return try {
            val matchRef = db.collection("matches").document(match.id)
            val needsP2StakePayment = isP2 && ready && match.entryFee > 0L && !match.player2Paid
            if (!needsP2StakePayment) {
                matchRef.update(
                    mapOf(
                        readyField to ready,
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val userRef = db.collection("users").document(uid)
                val txId = "stake_${match.id}"
                val txRef = userRef.collection("coinTransactions").document(txId)
                val tier = ArenaStakeTiers.byEntryFee(match.entryFee)
                db.runTransaction { tx ->
                    val matchSnap = tx.get(matchRef)
                    val userSnap = tx.get(userRef)
                    val liveStatus = matchSnap.getString("status").orEmpty()
                    if (liveStatus != "ready_check") {
                        throw IllegalStateException("This match is no longer waiting for ready check.")
                    }
                    val liveP1Ready = matchSnap.getBoolean("player1Ready") ?: false
                    val liveP2Paid = matchSnap.getBoolean("player2Paid") ?: false
                    val liveEntryFee = matchSnap.getLong("entryFee") ?: match.entryFee
                    val liveNextStatus = if (liveP1Ready) "countdown" else "ready_check"
                    if (liveP2Paid) {
                        tx.update(
                            matchRef,
                            mapOf(
                                "player2Ready" to true,
                                "status" to liveNextStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        return@runTransaction
                    }
                    val currentCoins = userSnap.getLong("coins") ?: 0L
                    if (currentCoins < liveEntryFee) {
                        throw IllegalStateException("Need $liveEntryFee OYA Coins to accept challenge (you have $currentCoins).")
                    }
                    tx.update(
                        matchRef,
                        mapOf(
                            "player2Ready" to true,
                            "player2Paid" to true,
                            "status" to liveNextStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "amount" to -liveEntryFee,
                            "reason" to "${tier.label} Entry • ${match.gameName}",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        userRef,
                        mapOf(
                            "coins" to (currentCoins - liveEntryFee),
                            "lastMatchTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimMatchSettlement(match: GameMatch): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (match.entryFee <= 0L) return Result.success(0L)
        val isP1 = match.player1Uid == uid
        val isP2 = match.player2Uid == uid
        if (!isP1 && !isP2) {
            return Result.failure(IllegalStateException("Not a participant."))
        }

        val path = "matches/${match.id}"
        return try {
            val matchRef = db.collection("matches").document(match.id)
            val userRef = db.collection("users").document(uid)
            val credited = db.runTransaction { tx ->
                val latestSnap = tx.get(matchRef)
                val userSnap = tx.get(userRef)
                val latest = latestSnap.toObject(GameMatch::class.java) ?: return@runTransaction 0L
                val currentCoins = userSnap.getLong("coins") ?: 0L

                val isWinnerPayout = latest.status == "completed" &&
                    latest.winnerUid == uid &&
                    latest.player1Paid &&
                    latest.player2Paid &&
                    !latest.winnerPaid

                val isRefund = (latest.status == "cancelled" || (latest.status == "completed" && latest.winnerUid.isBlank())) &&
                    ((isP1 && latest.player1Paid && !latest.player1Refunded) ||
                        (isP2 && latest.player2Paid && !latest.player2Refunded))

                when {
                    isWinnerPayout -> {
                        val txId = "win_${match.id}"
                        val txRef = userRef.collection("coinTransactions").document(txId)
                        tx.update(
                            matchRef,
                            mapOf(
                                "winnerPaid" to true,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            txRef,
                            mapOf(
                                "userId" to uid,
                                "amount" to latest.prizePool,
                                "reason" to "1v1 Win • ${latest.gameName}",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.update(
                            userRef,
                            mapOf(
                                "coins" to (currentCoins + latest.prizePool),
                                "lastMatchTxId" to txId,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        latest.prizePool
                    }
                    isRefund -> {
                        val txId = "refund_${match.id}"
                        val txRef = userRef.collection("coinTransactions").document(txId)
                        val refundField = if (isP1) "player1Refunded" else "player2Refunded"
                        tx.update(
                            matchRef,
                            mapOf(
                                refundField to true,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            txRef,
                            mapOf(
                                "userId" to uid,
                                "amount" to latest.entryFee,
                                "reason" to "1v1 Refund • ${latest.gameName}",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.update(
                            userRef,
                            mapOf(
                                "coins" to (currentCoins + latest.entryFee),
                                "lastMatchTxId" to txId,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        latest.entryFee
                    }
                    else -> 0L
                }
            }.await()
            Result.success(credited)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMatchInProgress(matchId: String): Result<Unit> {
        val path = "matches/$matchId"
        return try {
            requireUserId()
            db.collection("matches").document(matchId).update(
                mapOf(
                    "status" to "in_progress",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitMatchResult(
        match: GameMatch,
        score: Int,
        timePlayedSec: Int,
        tapCount: Int
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val isP1 = match.player1Uid == uid
        val isP2 = match.player2Uid == uid
        if (!isP1 && !isP2) {
            return Result.failure(IllegalStateException("Not a participant."))
        }
        val path = "matches/${match.id}"
        return try {
            val latest = db.collection("matches").document(match.id).get().await()
                .toObject(GameMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: match
            if (latest.status == "completed" || latest.status == "cancelled") {
                return Result.success(Unit)
            }

            val nowMs = System.currentTimeMillis()
            val deadlineMs = if (latest.uploadDeadlineMillis > 0L) latest.uploadDeadlineMillis
            else nowMs + OyaCatalog.UPLOAD_WINDOW_MILLIS

            if (nowMs > deadlineMs && latest.uploadDeadlineMillis > 0L) {
                db.collection("matches").document(match.id).update(
                    mapOf("status" to "cancelled", "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                return Result.failure(IllegalStateException("Match expired after the 10-minute upload window."))
            }

            val otherUploaded = if (isP1) latest.player2Uploaded else latest.player1Uploaded
            val bothKnown = latest.player2Uid.isNotBlank()
            val p1FinalScore = if (isP1) score.toLong() else latest.player1Score
            val p2FinalScore = if (isP2) score.toLong() else latest.player2Score

            val resolvedStatus = when {
                !bothKnown -> "completed"
                otherUploaded -> "completed"
                else -> "uploading"
            }

            val winnerUid = if (resolvedStatus == "completed" && bothKnown) {
                when {
                    p1FinalScore > p2FinalScore -> latest.player1Uid
                    p2FinalScore > p1FinalScore -> latest.player2Uid
                    else -> "" // Draw
                }
            } else if (resolvedStatus == "completed") {
                latest.player1Uid
            } else ""

            val updates = if (isP1) {
                mapOf(
                    "player1Score" to score.toLong().coerceAtLeast(0L),
                    "player1TimePlayedSec" to timePlayedSec.toLong().coerceAtLeast(0L),
                    "player1TapCount" to tapCount.toLong().coerceAtLeast(0L),
                    "player1Uploaded" to true,
                    "status" to resolvedStatus,
                    "winnerUid" to winnerUid,
                    "uploadDeadlineMillis" to deadlineMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "player2Score" to score.toLong().coerceAtLeast(0L),
                    "player2TimePlayedSec" to timePlayedSec.toLong().coerceAtLeast(0L),
                    "player2TapCount" to tapCount.toLong().coerceAtLeast(0L),
                    "player2Uploaded" to true,
                    "status" to resolvedStatus,
                    "winnerUid" to winnerUid,
                    "uploadDeadlineMillis" to deadlineMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection("matches").document(match.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelMatch(matchId: String): Result<Unit> {
        val path = "matches/$matchId"
        return try {
            requireUserId()
            db.collection("matches").document(matchId).update(
                mapOf(
                    "status" to "cancelled",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Creates a linked 1v1 rematch with a brand-new random seed and notifies
     * the opponent in real time by updating rematchMatchId on the completed match.
     */
    suspend fun requestRematch(
        finishedMatch: GameMatch,
        requester: UserAccount
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val opponentProfile = when {
            finishedMatch.player1Uid == uid && finishedMatch.player2Uid.isNotBlank() -> PlayerProfile(
                userId = finishedMatch.player2Uid,
                oyaId = finishedMatch.player2OyaId,
                avatarId = finishedMatch.player2AvatarId.ifBlank { "avatar_falcon" },
                level = finishedMatch.player2Level
            )
            finishedMatch.player2Uid == uid && finishedMatch.player1Uid.isNotBlank() -> PlayerProfile(
                userId = finishedMatch.player1Uid,
                oyaId = finishedMatch.player1OyaId,
                avatarId = finishedMatch.player1AvatarId.ifBlank { "avatar_lion" },
                level = finishedMatch.player1Level
            )
            else -> null
        }
        val tier = ArenaStakeTiers.byEntryFee(finishedMatch.entryFee)
        val created = createMatch(
            creator = requester,
            gameId = finishedMatch.gameId,
            gameName = finishedMatch.gameName,
            timeLimitSec = OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
            opponent = opponentProfile,
            stakeTier = tier
        )
        val newMatchId = created.getOrElse { return Result.failure(it) }

        return try {
            db.collection("matches").document(finishedMatch.id).update(
                mapOf(
                    "rematchMatchId" to newMatchId,
                    "rematchRequestedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(newMatchId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Still return newMatchId so the requester can enter the created room cleanly
            Result.success(newMatchId)
        }
    }

    /**
     * Marks the current player's account for review in the admin console when
     * deterministic replay verification rejects a submitted score.
     */
    suspend fun flagCurrentUserForReview(matchId: String, reason: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val safeReason = reason.trim().take(240).ifBlank { "Failed score replay check" }
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "flaggedForReview" to true,
                    "flagReason" to safeReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("players").document(uid),
                mapOf(
                    "flaggedForReview" to true,
                    "flagReason" to safeReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            runCatching {
                db.collection("matches").document(matchId).update(
                    mapOf(
                        "replayStatus" to "flagged",
                        "flagReason" to safeReason,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- Admin Operations ---

    suspend fun checkIsAdmin(@Suppress("UNUSED_PARAMETER") account: UserAccount?): Boolean {
        val user = auth.currentUser ?: return false
        val emailLower = user.email?.trim()?.lowercase().orEmpty()
        if (user.isEmailVerified && emailLower == OyaCatalog.BOOTSTRAPPED_ADMIN_EMAIL.lowercase()) {
            return true
        }
        if (user.isEmailVerified && emailLower.isNotBlank()) {
            val allowedByEmail = try {
                db.collection("adminEmails").document(emailLower).get().await().exists()
            } catch (_: Exception) {
                false
            }
            if (allowedByEmail) return true
        }
        return try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    fun observeAdminEmails(): Flow<List<AdminEmailRecord>> = flow {
        val uid = requireUserId()
        val path = "adminEmails"
        emitAll(
            db.collection("adminEmails")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminEmailRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.emailLower }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    suspend fun fetchAdminPasscode(): Result<AdminPasscodeRecord?> {
        val path = "adminSecurity/passcode"
        return try {
            requireUserId()
            val snap = db.collection("adminSecurity").document("passcode").get().await()
            if (!snap.exists()) {
                Result.success(null)
            } else {
                Result.success(snap.toObject(AdminPasscodeRecord::class.java))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun adminSavePasscode(
        actorOyaId: String,
        saltBase64: String,
        hashBase64: String,
        iterations: Int
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "adminSecurity/passcode"
        return try {
            db.collection("adminSecurity").document("passcode").set(
                mapOf(
                    "saltBase64" to saltBase64,
                    "hashBase64" to hashBase64,
                    "iterations" to iterations.coerceIn(50_000, 300_000),
                    "passcodeLength" to 6,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Updated admin passcode",
                targetType = "adminSecurity",
                targetId = "passcode",
                details = "Salted PBKDF2 hash updated"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminAddEmail(
        actorOyaId: String,
        rawEmail: String,
        label: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val normalized = rawEmail.trim().lowercase()
        if (!Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(normalized)) {
            return Result.failure(IllegalArgumentException("Enter a valid Google email address."))
        }
        val path = "adminEmails/$normalized"
        return try {
            db.collection("adminEmails").document(normalized).set(
                mapOf(
                    "email" to rawEmail.trim(),
                    "emailLower" to normalized,
                    "label" to label.trim().ifBlank { "Admin" }.take(60),
                    "addedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Authorized admin email",
                targetType = "adminEmail",
                targetId = normalized,
                details = "Added $normalized"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminRemoveEmail(
        actorOyaId: String,
        rawEmailLower: String
    ): Result<Unit> {
        val normalized = rawEmailLower.trim().lowercase()
        if (normalized == OyaCatalog.BOOTSTRAPPED_ADMIN_EMAIL.lowercase()) {
            return Result.failure(IllegalStateException("Primary recovery owner cannot be removed."))
        }
        val path = "adminEmails/$normalized"
        return try {
            requireUserId()
            db.collection("adminEmails").document(normalized).delete().await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Removed admin email",
                targetType = "adminEmail",
                targetId = normalized,
                details = "Revoked $normalized"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeAdminLogs(): Flow<List<AdminLog>> = flow {
        val uid = requireUserId()
        val path = "adminLogs"
        emitAll(
            db.collection("adminLogs")
                .whereNotEqualTo("actorUid", "")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    private suspend fun writeAdminLog(
        actorOyaId: String,
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        db.collection("adminLogs").document().set(
            mapOf(
                "actorUid" to uid,
                "actorOyaId" to actorOyaId.ifBlank { "Admin" }.take(20),
                "action" to action.take(80),
                "targetType" to targetType.take(40),
                "targetId" to targetId.take(128),
                "details" to details.take(300),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun adminUpdateAppConfig(
        actorOyaId: String,
        matchDurationSec: Long,
        enabledGameIds: List<String>,
        featuredGameId: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "appConfig/global"
        return try {
            db.collection("appConfig").document("global").set(
                mapOf(
                    "matchDurationSec" to OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
                    "enabledGameIds" to enabledGameIds.take(20),
                    "featuredGameId" to featuredGameId.ifBlank { "pop_the_balloon" },
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Updated platform config",
                targetType = "appConfig",
                targetId = "global",
                details = "Duration 180s (fixed 3:00), enabled=${enabledGameIds.size} games"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminCreateTournament(
        actorOyaId: String,
        name: String,
        gameId: String,
        gameName: String,
        prizeDescription: String,
        maxPlayers: Long,
        startMillis: Long,
        endMillis: Long,
        entryFee: Long = 0L,
        bonusPoolCoins: Long = 0L,
        platformFeePercent: Long = 10L,
        payoutSplit: List<Long> = emptyList(),
        practiceAllowed: Boolean = true,
        rules: String = "",
        bannerUrl: String = "",
        featured: Boolean = false,
        status: String = "active"
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("tournaments").document()
        val path = docRef.path
        val cleanStatus = if (status in listOf("upcoming", "active", "completed", "cancelled")) status else "active"
        val cleanBanner = bannerUrl.trim().take(400).let { if (it.startsWith("http://") || it.startsWith("https://")) it else "" }
        return try {
            val payload = mutableMapOf<String, Any>(
                "visibility" to "public",
                "name" to name.trim().take(80),
                "gameId" to gameId,
                "gameName" to gameName,
                "prizeDescription" to prizeDescription.trim().ifBlank { "OYA Coin Pot" }.take(200),
                "entryFee" to entryFee.coerceIn(0L, 10_000L),
                "bonusPoolCoins" to bonusPoolCoins.coerceIn(0L, 1_000_000L),
                "platformFeePercent" to platformFeePercent.coerceIn(0L, 30L),
                "payoutDone" to false,
                "practiceAllowed" to practiceAllowed,
                "rules" to rules.trim().take(1000),
                "bannerUrl" to cleanBanner,
                "featured" to featured,
                "winnerOyaId" to "",
                "winnerPrizeCoins" to 0L,
                "winnerAvatarId" to "",
                "maxPlayers" to maxPlayers.coerceIn(2L, 1000L),
                "playerCount" to 0L,
                "status" to cleanStatus,
                "startTime" to Timestamp(Date(startMillis)),
                "endTime" to Timestamp(Date(endMillis.coerceAtLeast(startMillis + 60_000L))),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (payoutSplit.isNotEmpty()) {
                payload["payoutSplit"] = payoutSplit.take(10)
            }
            docRef.set(payload).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Created tournament",
                targetType = "tournament",
                targetId = docRef.id,
                details = "$name ($gameName • $cleanStatus • ${entryFee}c entry)"
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateTournament(
        actorOyaId: String,
        tournamentId: String,
        name: String,
        gameId: String,
        gameName: String,
        prizeDescription: String,
        maxPlayers: Long,
        status: String,
        startMillis: Long,
        endMillis: Long,
        entryFee: Long = 0L,
        bonusPoolCoins: Long = 0L,
        platformFeePercent: Long = 10L,
        payoutSplit: List<Long> = emptyList(),
        practiceAllowed: Boolean = true,
        rules: String = "",
        bannerUrl: String = "",
        featured: Boolean = false
    ): Result<Unit> {
        val path = "tournaments/$tournamentId"
        val cleanStatus = if (status in listOf("upcoming", "active", "completed", "cancelled")) status else "active"
        val cleanBanner = bannerUrl.trim().take(400).let { if (it.startsWith("http://") || it.startsWith("https://")) it else "" }
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "name" to name.trim().take(80),
                "gameId" to gameId,
                "gameName" to gameName,
                "prizeDescription" to prizeDescription.trim().ifBlank { "OYA Coin Pot" }.take(200),
                "entryFee" to entryFee.coerceIn(0L, 10_000L),
                "bonusPoolCoins" to bonusPoolCoins.coerceIn(0L, 1_000_000L),
                "platformFeePercent" to platformFeePercent.coerceIn(0L, 30L),
                "practiceAllowed" to practiceAllowed,
                "rules" to rules.trim().take(1000),
                "bannerUrl" to cleanBanner,
                "featured" to featured,
                "maxPlayers" to maxPlayers.coerceIn(2L, 1000L),
                "status" to cleanStatus,
                "startTime" to Timestamp(Date(startMillis)),
                "endTime" to Timestamp(Date(endMillis.coerceAtLeast(startMillis + 60_000L))),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (payoutSplit.isNotEmpty()) {
                updates["payoutSplit"] = payoutSplit.take(10)
            }
            db.collection("tournaments").document(tournamentId).update(updates).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Updated tournament",
                targetType = "tournament",
                targetId = tournamentId,
                details = "$name [$cleanStatus]"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSetTournamentStatus(
        actorOyaId: String,
        tournament: Tournament,
        newStatus: String
    ): Result<Unit> {
        val path = "tournaments/${tournament.id}"
        val cleanStatus = if (newStatus in listOf("upcoming", "active", "completed", "cancelled")) newStatus else return Result.failure(IllegalArgumentException("Invalid status"))
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to cleanStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanStatus == "active" && tournament.startTimeMillis > System.currentTimeMillis()) {
                updates["startTime"] = Timestamp.now()
            }
            db.collection("tournaments").document(tournament.id).update(updates).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Tournament status -> $cleanStatus",
                targetType = "tournament",
                targetId = tournament.id,
                details = tournament.name
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminToggleTournamentFeatured(
        actorOyaId: String,
        tournament: Tournament,
        featured: Boolean
    ): Result<Unit> {
        val path = "tournaments/${tournament.id}"
        return try {
            requireUserId()
            db.collection("tournaments").document(tournament.id).update(
                mapOf(
                    "featured" to featured,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = if (featured) "Featured tournament" else "Unfeatured tournament",
                targetType = "tournament",
                targetId = tournament.id,
                details = tournament.name
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminEndAndSettleTournament(
        actorOyaId: String,
        tournament: Tournament,
        payPrizes: Boolean = true
    ): Result<String> {
        val path = "tournaments/${tournament.id}"
        return try {
            requireUserId()
            val tourRef = db.collection("tournaments").document(tournament.id)
            val freshTour = tourRef.get().await().toObject(Tournament::class.java)
                ?: return Result.failure(IllegalStateException("Tournament not found."))
            val entriesSnap = tourRef.collection("entries").get().await()
            val ranked = entriesSnap.toObjects(TournamentEntry::class.java)
                .sortedWith(
                    compareByDescending<TournamentEntry> { it.score }
                        .thenBy { it.joinedAt?.toDate()?.time ?: Long.MAX_VALUE }
                )

            val topWinner = ranked.firstOrNull()
            val netPool = com.example.model.TournamentPotMath.currentPotCoins(freshTour)
            val split = com.example.model.TournamentPotMath.effectiveSplit(freshTour)
            val payouts = if (payPrizes && !freshTour.payoutDone && netPool > 0 && ranked.isNotEmpty()) {
                val eligibleCount = minOf(ranked.size, split.size)
                val activeSplit = split.take(eligibleCount)
                val amounts = com.example.model.TournamentPotMath.distributePool(netPool, activeSplit)
                ranked.take(eligibleCount).zip(amounts).filter { it.second > 0 }
            } else {
                emptyList()
            }

            val ts = System.currentTimeMillis()
            val batch = db.batch()
            var paidTotal = 0L
            for ((idx, pair) in payouts.withIndex()) {
                val (entry, prizeAmount) = pair
                val userRef = db.collection("users").document(entry.userId)
                val userSnap = userRef.get().await()
                if (!userSnap.exists()) continue
                val currentCoins = userSnap.getLong("coins") ?: 0L
                val txId = "admin_tpayout_${tournament.id.take(20)}_r${idx + 1}_$ts"
                batch.set(
                    userRef.collection("coinTransactions").document(txId),
                    mapOf(
                        "userId" to entry.userId,
                        "amount" to prizeAmount.toLong(),
                        "reason" to "Prize #${idx + 1}: ${freshTour.name}".take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    userRef,
                    mapOf(
                        "coins" to (currentCoins + prizeAmount.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                paidTotal += prizeAmount.toLong()
            }

            val topPrize = payouts.firstOrNull()?.second?.toLong() ?: freshTour.winnerPrizeCoins
            batch.update(
                tourRef,
                mapOf(
                    "status" to "completed",
                    "payoutDone" to (freshTour.payoutDone || payouts.isNotEmpty() || !payPrizes),
                    "winnerOyaId" to (topWinner?.oyaId ?: freshTour.winnerOyaId).take(20),
                    "winnerAvatarId" to (topWinner?.avatarId ?: freshTour.winnerAvatarId).take(40),
                    "winnerPrizeCoins" to topPrize,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            val summary = buildString {
                append("Ended ${freshTour.name}")
                if (topWinner != null) append(" • Winner @${topWinner.oyaId} (${topWinner.score} pts)")
                if (paidTotal > 0L) append(" • Paid $paidTotal OYA to ${payouts.size} winner(s)")
            }
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Settled tournament",
                targetType = "tournament",
                targetId = tournament.id,
                details = summary.take(200)
            )
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminCancelTournament(actorOyaId: String, tournament: Tournament): Result<Unit> {
        val path = "tournaments/${tournament.id}"
        return try {
            requireUserId()
            db.collection("tournaments").document(tournament.id).update(
                mapOf(
                    "status" to "cancelled",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Cancelled tournament",
                targetType = "tournament",
                targetId = tournament.id,
                details = tournament.name
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteTournament(actorOyaId: String, tournament: Tournament): Result<Unit> {
        val path = "tournaments/${tournament.id}"
        return try {
            requireUserId()
            db.collection("tournaments").document(tournament.id).delete().await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Deleted tournament",
                targetType = "tournament",
                targetId = tournament.id,
                details = tournament.name
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSetUserSuspended(
        actorOyaId: String,
        targetUserId: String,
        targetOyaId: String,
        suspended: Boolean
    ): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("players").document(targetUserId),
                mapOf(
                    "suspended" to suspended,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val userSnap = db.collection("users").document(targetUserId).get().await()
            if (userSnap.exists()) {
                batch.update(
                    db.collection("users").document(targetUserId),
                    mapOf(
                        "suspended" to suspended,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = if (suspended) "Suspended user" else "Unsuspended user",
                targetType = "user",
                targetId = targetUserId,
                details = "@$targetOyaId"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeAllMatchesForAdmin(): Flow<List<GameMatch>> = flow {
        val uid = requireUserId()
        val path = "matches"
        emitAll(
            db.collection("matches")
                .snapshots()
                .map { snap ->
                    snap.toObjects(GameMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    fun observeAllUserAccountsForAdmin(): Flow<List<UserAccount>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.oyaIdLower.ifBlank { it.oyaId.lowercase(Locale.ROOT) } }
                }
                .unwrapFirestoreError(OperationType.LIST, path, uid)
        )
    }

    suspend fun adminSavePlatformControls(
        actorOyaId: String,
        enabledGameIds: List<String>,
        featuredGameId: String,
        featuredTournamentId: String,
        announcementText: String,
        announcementActive: Boolean,
        gameOrder: List<String>,
        gameTags: Map<String, String>,
        maintenanceMode: Boolean,
        maintenanceMessage: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanAnnouncement = announcementText.trim().take(240)
        val cleanMaintenanceMsg = maintenanceMessage.trim().take(240)
        val cleanTags = gameTags
            .filterKeys { it.isNotBlank() }
            .mapValues { it.value.trim().take(16) }
            .filterValues { it.isNotBlank() }
            .entries.take(20)
            .associate { it.key to it.value }
        val path = "appConfig/global"
        return try {
            db.collection("appConfig").document("global").set(
                mapOf(
                    "matchDurationSec" to OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
                    "enabledGameIds" to enabledGameIds.distinct().take(20),
                    "featuredGameId" to featuredGameId.ifBlank { "block_puzzle" }.take(60),
                    "featuredTournamentId" to featuredTournamentId.trim().take(128),
                    "announcementText" to cleanAnnouncement,
                    "announcementActive" to (announcementActive && cleanAnnouncement.isNotEmpty()),
                    "gameOrder" to gameOrder.distinct().take(20),
                    "gameTags" to cleanTags,
                    "maintenanceMode" to maintenanceMode,
                    "maintenanceMessage" to cleanMaintenanceMsg,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = if (maintenanceMode) "Updated home & maintenance ON" else "Updated home controls",
                targetType = "appConfig",
                targetId = "global",
                details = "Enabled=${enabledGameIds.size}, banner=${announcementActive && cleanAnnouncement.isNotEmpty()}, maint=$maintenanceMode"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminPublishUpdate(
        actorOyaId: String,
        currentConfig: AppConfig,
        latestVersionCode: Long,
        latestVersionName: String,
        updateTitle: String,
        updateNotes: String,
        updateRequired: Boolean,
        updateUrl: String,
        bumpContentRevision: Boolean
    ): Result<Long> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanUrl = updateUrl.trim().take(300)
        if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Update link must start with https://"))
        }
        val safeVersionCode = latestVersionCode.coerceIn(0L, 99999L)
        val cleanVersionName = latestVersionName.trim().take(24)
        val cleanTitle = updateTitle.trim().take(80)
        val cleanNotes = updateNotes.trim().take(500)
        val nextRevision = if (bumpContentRevision) {
            (currentConfig.contentRevision + 1L).coerceIn(1L, 999999L)
        } else {
            currentConfig.contentRevision.coerceIn(0L, 999999L)
        }
        val path = "appConfig/global"
        return try {
            val payload = hashMapOf<String, Any>(
                "matchDurationSec" to currentConfig.matchDurationSec.coerceIn(30L, 600L),
                "enabledGameIds" to currentConfig.enabledGameIds.distinct().take(20),
                "featuredGameId" to currentConfig.featuredGameId.ifBlank { "block_puzzle" }.take(60),
                "latestVersionCode" to safeVersionCode,
                "latestVersionName" to cleanVersionName,
                "updateTitle" to cleanTitle,
                "updateNotes" to cleanNotes,
                "updateRequired" to updateRequired,
                "updateUrl" to cleanUrl,
                "contentRevision" to nextRevision,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("appConfig").document("global").set(payload, SetOptions.merge()).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Published app update",
                targetType = "appConfig",
                targetId = "global",
                details = "v${cleanVersionName.ifBlank { "-" }} (code $safeVersionCode) • rev $nextRevision • required=$updateRequired"
            )
            Result.success(nextRevision)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateRewardsConfig(
        actorOyaId: String,
        xpTarget: Long,
        offersCount: Long,
        offerTitle: String,
        offerNotes: String,
        questTitle: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val safeXp = xpTarget.coerceIn(100L, 5000L)
        val safeOffersCount = offersCount.coerceIn(0L, 99L)
        val safeTitle = offerTitle.trim().take(100)
        val safeNotes = offerNotes.trim().take(300)
        val safeQuestTitle = questTitle.trim().take(80).ifBlank { "Daily Arena Quests" }
        val path = "rewardsConfig/global"
        return try {
            db.collection("rewardsConfig").document("global").set(
                mapOf(
                    "xpTarget" to safeXp,
                    "offersCount" to safeOffersCount,
                    "offerTitle" to safeTitle,
                    "offerNotes" to safeNotes,
                    "questTitle" to safeQuestTitle,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Updated offers & quests",
                targetType = "rewardsConfig",
                targetId = "global",
                details = "Offers=$safeOffersCount, XP=$safeXp, $safeTitle".take(300)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminAdjustUserCoins(
        actorOyaId: String,
        targetUserId: String,
        targetOyaId: String,
        deltaCoins: Long,
        reason: String
    ): Result<Long> {
        val cleanReason = reason.trim().take(100)
        if (deltaCoins == 0L || deltaCoins !in -100_000L..100_000L) {
            return Result.failure(IllegalArgumentException("Enter a coin amount between 1 and 100,000."))
        }
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Enter a short reason (at least 3 characters)."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val userRef = db.collection("users").document(targetUserId)
        val path = "users/$targetUserId"
        return try {
            val snap = userRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("User account not found."))
            }
            val currentCoins = snap.getLong("coins") ?: 0L
            val newCoins = currentCoins + deltaCoins
            if (newCoins < 0L) {
                return Result.failure(
                    IllegalArgumentException("Cannot deduct more than @$targetOyaId's balance ($currentCoins OYA).")
                )
            }
            val txId = "admin_${System.currentTimeMillis()}_${Random.nextInt(100, 999)}"
            val txRef = userRef.collection("coinTransactions").document(txId)
            val logRef = db.collection("adminLogs").document()

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "coins" to newCoins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "userId" to targetUserId,
                    "amount" to deltaCoins,
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                logRef,
                mapOf(
                    "actorUid" to uid,
                    "actorOyaId" to actorOyaId.ifBlank { "Admin" }.take(20),
                    "action" to (if (deltaCoins > 0L) "Added coins" else "Deducted coins"),
                    "targetType" to "user",
                    "targetId" to targetUserId,
                    "details" to "@$targetOyaId ${if (deltaCoins > 0) "+" else ""}$deltaCoins OYA • $cleanReason".take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(newCoins)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminClearUserFlag(
        actorOyaId: String,
        targetUserId: String,
        targetOyaId: String
    ): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("players").document(targetUserId),
                mapOf(
                    "flaggedForReview" to false,
                    "flagReason" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val userSnap = db.collection("users").document(targetUserId).get().await()
            if (userSnap.exists()) {
                batch.update(
                    db.collection("users").document(targetUserId),
                    mapOf(
                        "flaggedForReview" to false,
                        "flagReason" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Cleared anti-cheat flag",
                targetType = "user",
                targetId = targetUserId,
                details = "@$targetOyaId"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminCancelMatch(actorOyaId: String, match: GameMatch): Result<Unit> {
        val path = "matches/${match.id}"
        return try {
            requireUserId()
            db.collection("matches").document(match.id).update(
                mapOf(
                    "status" to "cancelled",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Cancelled stuck match",
                targetType = "match",
                targetId = match.id,
                details = "${match.gameName}: @${match.player1OyaId} vs @${match.player2OyaId.ifBlank { "open" }}".take(300)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminClearMatchFlag(actorOyaId: String, matchId: String): Result<Unit> {
        val path = "matches/$matchId"
        return try {
            requireUserId()
            db.collection("matches").document(matchId).update(
                mapOf(
                    "replayStatus" to "verified",
                    "flagReason" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAdminLog(
                actorOyaId = actorOyaId,
                action = "Cleared match flag",
                targetType = "match",
                targetId = matchId,
                details = "Marked replay as verified"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
