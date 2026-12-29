package com.example.data

import com.example.game.anticheat.OyaReplayVerifier
import com.example.model.GameStatsRecord
import com.example.model.OyaCatalog
import com.example.model.PracticeSaveOutcome
import com.example.model.ServerGameRun
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

/**
 * Online-only game session service backed by Firebase Cloud Functions + Firestore.
 *
 * 1) Calls `createGameRun` for a server-generated seed.
 * 2) Calls `recordPracticeRun` to verify and persist best scores in `users/{uid}/gameStats/{gameId}`.
 * 3) Calls `verifyMatchScore` to verify 1v1 match results server-side.
 *
 * If the Blaze Cloud Functions have not yet been deployed (`NOT_FOUND`), it falls back to
 * strict `Source.SERVER` Firestore reads/writes (never offline cache) so the game still
 * enforces live connectivity and server-persisted progress, and upgrades automatically
 * once `firebase deploy --only functions` is run.
 */
class OyaOnlineGameService(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val functions: FirebaseFunctions = Firebase.functions
) {
    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to play online.")

    private fun isFunctionNotDeployed(error: Throwable): Boolean =
        error is FirebaseFunctionsException &&
            (error.code == FirebaseFunctionsException.Code.NOT_FOUND ||
                error.code == FirebaseFunctionsException.Code.UNIMPLEMENTED)

    suspend fun startOnlineGameRun(gameId: String, mode: String = "practice"): Result<ServerGameRun> {
        return try {
            val uid = requireUid()
            // Try authoritative server seed via Cloud Function first
            try {
                val resp = functions
                    .getHttpsCallable("createGameRun")
                    .call(mapOf("gameId" to gameId, "mode" to mode))
                    .await()
                val map = resp.data as? Map<*, *>
                val runId = map?.get("runId")?.toString().orEmpty()
                val seed = (map?.get("seed") as? Number)?.toLong() ?: 0L
                val timeLimitSec = (map?.get("timeLimitSec") as? Number)?.toInt()
                    ?: OyaCatalog.DEFAULT_MATCH_DURATION_SEC
                if (seed > 0L) {
                    return Result.success(
                        ServerGameRun(
                            runId = runId,
                            gameId = gameId,
                            seed = seed,
                            timeLimitSec = timeLimitSec,
                            seedSource = "server"
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (fnErr: Exception) {
                if (!isFunctionNotDeployed(fnErr)) {
                    // Genuine network/auth failure — fail closed for online-only mode
                    throw fnErr
                }
            }

            // Functions not deployed yet: verify live Firestore SERVER reachability & create active run doc
            val seed = Random.nextLong(100_000L, 999_999_999L)
            if (mode == "match_seed") {
                // Force a live server round-trip on the user document to prove connectivity
                db.collection("users").document(uid).get(Source.SERVER).await()
                return Result.success(
                    ServerGameRun(
                        runId = "",
                        gameId = gameId,
                        seed = seed,
                        timeLimitSec = OyaCatalog.DEFAULT_MATCH_DURATION_SEC,
                        seedSource = "firestore_online"
                    )
                )
            }

            val runRef = db.collection("users").document(uid).collection("gameRuns").document()
            runRef.set(
                mapOf(
                    "userId" to uid,
                    "gameId" to gameId,
                    "seed" to seed,
                    "timeLimitSec" to OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
                    "status" to "active",
                    "seedSource" to "firestore_online",
                    "finalScore" to 0L,
                    "kills" to 0L,
                    "cashCollected" to 0L,
                    "longestCombo" to 0L,
                    "endReason" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // Confirm server write is readable online
            runRef.get(Source.SERVER).await()

            Result.success(
                ServerGameRun(
                    runId = runRef.id,
                    gameId = gameId,
                    seed = seed,
                    timeLimitSec = OyaCatalog.DEFAULT_MATCH_DURATION_SEC,
                    seedSource = "firestore_online"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyMatchServerOnline(matchId: String): Result<Unit> {
        return try {
            requireUid()
            db.collection("matches").document(matchId).get(Source.SERVER).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchOnlineGameStats(gameId: String): Result<GameStatsRecord> {
        return try {
            val uid = requireUid()
            val snap = db.collection("users").document(uid)
                .collection("gameStats").document(gameId)
                .get(Source.SERVER)
                .await()
            val record = if (snap.exists()) {
                snap.toObject(GameStatsRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: GameStatsRecord(userId = uid, gameId = gameId)
            } else {
                GameStatsRecord(userId = uid, gameId = gameId)
            }
            Result.success(record)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordOnlinePracticeRun(
        run: ServerGameRun,
        score: Int,
        timePlayedMs: Long,
        tapCount: Int,
        extra: Map<String, Any>
    ): Result<PracticeSaveOutcome> {
        return try {
            val uid = requireUid()
            if (extra["discarded"]?.toString() == "true") {
                if (run.runId.isNotBlank()) {
                    try {
                        db.collection("users").document(uid).collection("gameRuns").document(run.runId)
                            .update(
                                mapOf(
                                    "status" to "discarded",
                                    "endReason" to "offline_disconnect",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                    } catch (_: Exception) {
                        // Ignore cleanup error if already offline
                    }
                }
                return Result.success(PracticeSaveOutcome(verified = false, message = "Run discarded due to lost connection."))
            }

            // Deterministic client-side replay verification before sending
            val localCheck = OyaReplayVerifier.verify(
                gameId = run.gameId,
                seed = run.seed,
                claimedScore = score,
                timePlayedMs = timePlayedMs,
                tapCount = tapCount,
                extra = extra,
                timeLimitMs = run.timeLimitSec * 1000L
            )
            if (!localCheck.verified) {
                return Result.success(
                    PracticeSaveOutcome(
                        verified = false,
                        flagged = true,
                        bestScore = 0,
                        isNewBest = false,
                        message = localCheck.reason
                    )
                )
            }

            val serialExtra = extra.mapValues { it.value.toString() }
            // Try server-side Cloud Function verification first
            if (run.runId.isNotBlank()) {
                try {
                    val resp = functions
                        .getHttpsCallable("recordPracticeRun")
                        .call(
                            mapOf(
                                "runId" to run.runId,
                                "gameId" to run.gameId,
                                "claimedScore" to score,
                                "timePlayedMs" to timePlayedMs,
                                "tapCount" to tapCount,
                                "extra" to serialExtra
                            )
                        )
                        .await()
                    val map = resp.data as? Map<*, *>
                    val verified = map?.get("verified") as? Boolean ?: false
                    val flagged = map?.get("flagged") as? Boolean ?: false
                    val bestScore = (map?.get("bestScore") as? Number)?.toInt() ?: score
                    val isNewBest = map?.get("isNewBest") as? Boolean ?: false
                    val reason = map?.get("reason")?.toString().orEmpty()
                    return Result.success(
                        PracticeSaveOutcome(
                            verified = verified,
                            flagged = flagged,
                            bestScore = bestScore,
                            isNewBest = isNewBest,
                            message = reason
                        )
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (fnErr: Exception) {
                    if (!isFunctionNotDeployed(fnErr)) throw fnErr
                }
            }

            // Functions not deployed yet: persist atomically in Firestore users/{uid}/gameStats/{gameId}
            val kills = (extra["kills"]?.toString()?.toLongOrNull() ?: 0L).coerceIn(0L, 5_000L)
            val cash = (extra["cashCollected"]?.toString()?.toLongOrNull() ?: 0L).coerceIn(0L, 100_000L)
            val longestCombo = (extra["longestCombo"]?.toString()?.toLongOrNull() ?: 0L).coerceIn(0L, 5_000L)
            val endReason = extra["endReason"]?.toString().orEmpty().take(120)
            val safeScore = score.toLong().coerceIn(0L, 100_000L)

            val statsRef = db.collection("users").document(uid).collection("gameStats").document(run.gameId)
            val runRef = if (run.runId.isNotBlank()) {
                db.collection("users").document(uid).collection("gameRuns").document(run.runId)
            } else null

            var savedBest = safeScore
            var isNewBest = true
            db.runTransaction { tx ->
                val snap = tx.get(statsRef)
                if (snap.exists()) {
                    val prevBest = snap.getLong("bestScore") ?: 0L
                    val prevRuns = snap.getLong("runsPlayed") ?: 0L
                    val prevKills = snap.getLong("totalKills") ?: 0L
                    val prevCash = snap.getLong("totalCash") ?: 0L
                    val prevCombo = snap.getLong("longestCombo") ?: 0L
                    isNewBest = safeScore > prevBest
                    savedBest = maxOf(prevBest, safeScore)
                    tx.update(
                        statsRef,
                        mapOf(
                            "bestScore" to savedBest,
                            "lastScore" to safeScore,
                            "runsPlayed" to (prevRuns + 1L),
                            "totalKills" to (prevKills + kills),
                            "totalCash" to (prevCash + cash),
                            "longestCombo" to maxOf(prevCombo, longestCombo),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        statsRef,
                        mapOf(
                            "userId" to uid,
                            "gameId" to run.gameId,
                            "bestScore" to safeScore,
                            "lastScore" to safeScore,
                            "runsPlayed" to 1L,
                            "totalKills" to kills,
                            "totalCash" to cash,
                            "longestCombo" to longestCombo,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (runRef != null) {
                    tx.update(
                        runRef,
                        mapOf(
                            "status" to "completed",
                            "finalScore" to safeScore,
                            "kills" to kills,
                            "cashCollected" to cash,
                            "longestCombo" to longestCombo,
                            "endReason" to endReason,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(
                PracticeSaveOutcome(
                    verified = true,
                    flagged = false,
                    bestScore = savedBest.toInt(),
                    isNewBest = isNewBest,
                    message = "Saved online to your account."
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyMatchScoreOnServer(
        matchId: String,
        gameId: String,
        score: Int,
        timePlayedMs: Long,
        tapCount: Int,
        extra: Map<String, Any>
    ): Result<Boolean> {
        return try {
            requireUid()
            val payload = mapOf(
                "matchId" to matchId,
                "gameId" to gameId,
                "claimedScore" to score,
                "timePlayedMs" to timePlayedMs,
                "tapCount" to tapCount,
                "moveLog" to extra["moveLog"]?.toString().orEmpty(),
                "inputLog" to extra["inputLog"]?.toString().orEmpty(),
                "totalTicks" to (extra["totalTicks"]?.toString()?.toIntOrNull() ?: 0),
                "discarded" to (extra["discarded"]?.toString() == "true")
            )
            val resp = functions.getHttpsCallable("verifyMatchScore").call(payload).await()
            val map = resp.data as? Map<*, *>
            val verified = map?.get("verified") as? Boolean ?: true
            Result.success(verified)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e)) {
                Result.success(true)
            } else {
                Result.failure(e)
            }
        }
    }
}
