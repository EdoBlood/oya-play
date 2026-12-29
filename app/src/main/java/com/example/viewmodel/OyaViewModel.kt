package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.OyaRepository
import com.example.game.PendingMatchUpload
import com.example.game.PendingMatchUploadStore
import com.example.game.anticheat.OyaReplayVerifier
import com.example.model.AdminEmailRecord
import com.example.model.AdminLog
import com.example.model.AdminPasscodeRecord
import com.example.model.AppConfig
import com.example.ui.auth.AdminPasscodeHash
import com.example.model.ArenaStakeTier
import com.example.model.ArenaStakeTiers
import com.example.model.CoinTransaction
import com.example.model.DailyCheckIn
import com.example.model.GameMatch
import com.example.model.OyaCatalog
import com.example.model.PlayerProfile
import com.example.model.RewardsConfig
import com.example.model.ScoreboardEntry
import com.example.model.Tournament
import com.example.model.UiState
import com.example.model.UserAccount
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface OyaIdAvailability {
    data object Idle : OyaIdAvailability
    data object Checking : OyaIdAvailability
    data class Available(val oyaId: String) : OyaIdAvailability
    data class Unavailable(val reason: String) : OyaIdAvailability
}

class OyaViewModel(
    private val repository: OyaRepository,
    private val pendingUploadStore: PendingMatchUploadStore,
    private val currentUserId: String
) : ViewModel() {

    private val accountRetryTrigger = MutableStateFlow(0)

    private fun <T> Flow<T>.mapToUiState(tagLabel: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tagLabel", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tagLabel"))
            }

    private fun <T> Flow<T>.toUiStateFlow(tagLabel: String): StateFlow<UiState<T>> =
        mapToUiState(tagLabel)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val userAccountState: StateFlow<UiState<UserAccount?>> =
        accountRetryTrigger
            .flatMapLatest {
                repository.observeUserAccount(currentUserId).mapToUiState("account")
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun retryAccountLoad() {
        accountRetryTrigger.value += 1
    }

    val appConfigState: StateFlow<UiState<AppConfig>> =
        repository.observeAppConfig().toUiStateFlow("config")

    val rewardsConfigState: StateFlow<UiState<RewardsConfig>> =
        repository.observeRewardsConfig().toUiStateFlow("rewardsConfig")

    val publicPlayersState: StateFlow<UiState<List<PlayerProfile>>> =
        repository.observePublicPlayers().toUiStateFlow("players")

    val tournamentsState: StateFlow<UiState<List<Tournament>>> =
        repository.observeTournaments().toUiStateFlow("tournaments")

    val myMatchesState: StateFlow<UiState<List<GameMatch>>> =
        repository.observeMyMatches(currentUserId).toUiStateFlow("myMatches")

    val waitingMatchesState: StateFlow<UiState<List<GameMatch>>> =
        repository.observeWaitingMatches().toUiStateFlow("waitingMatches")

    val scoreboardState: StateFlow<UiState<List<ScoreboardEntry>>> =
        repository.observeScoreboard().toUiStateFlow("scoreboard")

    val coinTransactionsState: StateFlow<UiState<List<CoinTransaction>>> =
        repository.observeCoinTransactions(currentUserId).toUiStateFlow("coinTransactions")

    val checkInsState: StateFlow<UiState<List<DailyCheckIn>>> =
        repository.observeCheckIns(currentUserId).toUiStateFlow("checkIns")

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    val adminLogsState: StateFlow<UiState<List<AdminLog>>> =
        repository.observeAdminLogs().toUiStateFlow("adminLogs")

    val adminEmailsState: StateFlow<UiState<List<AdminEmailRecord>>> =
        repository.observeAdminEmails().toUiStateFlow("adminEmails")

    val adminMatchesState: StateFlow<UiState<List<GameMatch>>> =
        repository.observeAllMatchesForAdmin().toUiStateFlow("adminMatches")

    val adminUsersState: StateFlow<UiState<List<UserAccount>>> =
        repository.observeAllUserAccountsForAdmin().toUiStateFlow("adminUsers")

    private val _adminPasscodeState = MutableStateFlow<UiState<AdminPasscodeRecord?>>(UiState.Loading)
    val adminPasscodeState: StateFlow<UiState<AdminPasscodeRecord?>> = _adminPasscodeState.asStateFlow()

    private val _oyaIdAvailability = MutableStateFlow<OyaIdAvailability>(OyaIdAvailability.Idle)
    val oyaIdAvailability: StateFlow<OyaIdAvailability> = _oyaIdAvailability.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    init {
        viewModelScope.launch {
            userAccountState.collect { state ->
                val account = (state as? UiState.Success)?.data
                val allowed = repository.checkIsAdmin(account)
                _isAdmin.value = allowed
                if (allowed) {
                    refreshAdminPasscode()
                }
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun showMessage(msg: String) {
        _actionMessage.value = msg
    }

    fun observeMatch(matchId: String): Flow<UiState<GameMatch?>> =
        repository.observeMatch(matchId)
            .map<GameMatch?, UiState<GameMatch?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync match"))
            }

    fun checkOyaId(candidate: String) {
        val trimmed = candidate.trim()
        if (!OyaCatalog.isValidOyaId(trimmed)) {
            _oyaIdAvailability.value = OyaIdAvailability.Unavailable(
                "3-20 characters: letters, numbers, or underscores only."
            )
            return
        }
        viewModelScope.launch {
            _oyaIdAvailability.value = OyaIdAvailability.Checking
            repository.checkOyaIdAvailability(trimmed)
                .onSuccess { available ->
                    _oyaIdAvailability.value = if (available) {
                        OyaIdAvailability.Available(trimmed)
                    } else {
                        OyaIdAvailability.Unavailable("@$trimmed is already taken.")
                    }
                }
                .onFailure { err ->
                    _oyaIdAvailability.value = OyaIdAvailability.Unavailable(
                        err.localizedMessage ?: "Unable to verify OYA ID."
                    )
                }
        }
    }

    fun createOyaAccount(oyaId: String, displayName: String, avatarId: String) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.createOyaAccount(oyaId, displayName, avatarId)
                .onSuccess {
                    _actionMessage.value = "Welcome to Oya Play, @$oyaId!"
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Could not create OYA ID."
                }
            _isSubmitting.value = false
        }
    }

    fun updateProfile(displayName: String, avatarId: String, soundEnabled: Boolean, hapticsEnabled: Boolean) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.updateUserProfile(displayName, avatarId, soundEnabled, hapticsEnabled)
                .onSuccess { _actionMessage.value = "Profile updated." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Update failed." }
            _isSubmitting.value = false
        }
    }

    fun deleteAccount(oyaIdLower: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.deleteAccount(oyaIdLower)
                .onSuccess {
                    onDeleted()
                }
                .onFailure {
                    _actionMessage.value = it.localizedMessage ?: "Could not delete account. Please re-authenticate and try again."
                }
            _isSubmitting.value = false
        }
    }

    fun recordDailyCheckIn() {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.recordDailyCheckIn()
                .onSuccess { result ->
                    val levelSuffix = if (result.leveledUp) " • LEVEL UP to Lv.${result.newLevel}!" else ""
                    val jackpotTag = if (result.cycleDay == 7) " JACKPOT!" else ""
                    _actionMessage.value =
                        "Day ${result.streakDay} Streak$jackpotTag +${result.coinsAwarded} OYA & +${result.xpAwarded} XP$levelSuffix"
                }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Check-in unavailable." }
            _isSubmitting.value = false
        }
    }

    fun observeTournamentEntries(tournamentId: String) =
        repository.observeTournamentEntries(tournamentId)

    fun joinTournament(tournament: Tournament, account: UserAccount, onResult: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.joinTournament(tournament, account)
                .onSuccess {
                    val feeText = if (tournament.entryFee > 0L) " (-${tournament.entryFee} OYA)" else ""
                    _actionMessage.value = "Joined ${tournament.name}$feeText!"
                    onResult?.invoke(true)
                }
                .onFailure {
                    _actionMessage.value = it.localizedMessage ?: "Could not join tournament."
                    onResult?.invoke(false)
                }
            _isSubmitting.value = false
        }
    }

    fun leaveTournament(tournamentId: String) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.leaveTournament(tournamentId)
                .onSuccess { refunded ->
                    _actionMessage.value = if (refunded > 0L) {
                        "Left tournament • Refunded +$refunded OYA."
                    } else {
                        "Left tournament."
                    }
                }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Could not leave tournament." }
            _isSubmitting.value = false
        }
    }

    fun submitTournamentScore(tournamentId: String, score: Long) {
        if (tournamentId.isBlank()) return
        viewModelScope.launch {
            repository.submitTournamentScore(tournamentId, score)
                .onSuccess { isNewBest ->
                    if (isNewBest) {
                        _actionMessage.value = "New tournament best: $score pts!"
                    }
                }
        }
    }

    private fun maintenanceBlockMessage(): String? {
        val cfg = (appConfigState.value as? UiState.Success)?.data ?: return null
        if (!cfg.maintenanceMode) return null
        return cfg.maintenanceMessage.ifBlank { "New matches are paused for maintenance. Please try again shortly." }
    }

    fun challengeFriendByOyaId(
        friendOyaId: String,
        creator: UserAccount,
        gameId: String,
        gameName: String,
        durationSec: Long,
        stakeTier: ArenaStakeTier = ArenaStakeTiers.FREE,
        onMatchCreated: (String) -> Unit
    ) {
        maintenanceBlockMessage()?.let { msg ->
            _actionMessage.value = msg
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            val lookup = repository.findPlayerByOyaId(friendOyaId)
            lookup.onSuccess { friend ->
                if (friend == null) {
                    _actionMessage.value = "No player found with OYA ID @$friendOyaId."
                } else if (friend.userId == creator.userId) {
                    _actionMessage.value = "You cannot challenge yourself."
                } else {
                    repository.createMatch(creator, gameId, gameName, durationSec, opponent = friend, stakeTier = stakeTier)
                        .onSuccess { matchId -> onMatchCreated(matchId) }
                        .onFailure { _actionMessage.value = it.localizedMessage ?: "Challenge failed." }
                }
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Player lookup failed."
            }
            _isSubmitting.value = false
        }
    }

    fun createQuickMatch(
        creator: UserAccount,
        gameId: String,
        gameName: String,
        durationSec: Long,
        tournamentId: String? = null,
        stakeTier: ArenaStakeTier = ArenaStakeTiers.FREE,
        onMatchCreated: (String) -> Unit
    ) {
        maintenanceBlockMessage()?.let { msg ->
            _actionMessage.value = msg
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.createMatch(creator, gameId, gameName, durationSec, opponent = null, tournamentId = tournamentId, stakeTier = stakeTier)
                .onSuccess { matchId -> onMatchCreated(matchId) }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Could not create match." }
            _isSubmitting.value = false
        }
    }

    fun claimMatchSettlement(match: GameMatch) {
        viewModelScope.launch {
            repository.claimMatchSettlement(match)
                .onSuccess { amount ->
                    if (amount > 0L) {
                        val verb = if (match.winnerUid == currentUserId && match.status == "completed") "Prize claimed" else "Stake refunded"
                        _actionMessage.value = "$verb: +$amount OYA Coins!"
                    }
                }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Could not settle match coins." }
        }
    }

    fun joinWaitingMatch(match: GameMatch, joiner: UserAccount, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.joinWaitingMatch(match, joiner)
                .onSuccess { onJoined(match.id) }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Could not join match." }
            _isSubmitting.value = false
        }
    }

    fun setPlayerReady(match: GameMatch, ready: Boolean) {
        viewModelScope.launch {
            repository.setPlayerReady(match, ready)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to update ready state." }
        }
    }

    fun markMatchInProgress(matchId: String) {
        viewModelScope.launch {
            repository.markMatchInProgress(matchId)
        }
    }

    fun requestRematch(
        finishedMatch: GameMatch,
        requester: UserAccount,
        onOpenMatch: (String) -> Unit
    ) {
        if (finishedMatch.rematchMatchId.isNotBlank() && finishedMatch.rematchRequestedByUid != requester.userId) {
            onOpenMatch(finishedMatch.rematchMatchId)
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.requestRematch(finishedMatch, requester)
                .onSuccess { newMatchId ->
                    _actionMessage.value = "Rematch sent! Waiting for opponent..."
                    onOpenMatch(newMatchId)
                }
                .onFailure {
                    _actionMessage.value = it.localizedMessage ?: "Could not start rematch."
                }
            _isSubmitting.value = false
        }
    }

    fun submitMatchResult(
        match: GameMatch,
        score: Int,
        timePlayedSec: Int,
        tapCount: Int,
        isOnline: Boolean,
        extra: Map<String, Any> = emptyMap(),
        timePlayedMs: Long = timePlayedSec * 1000L,
        onResultHandled: (uploaded: Boolean) -> Unit
    ) {
        // Deterministic replay / timing verification before trusting any score
        val verification = OyaReplayVerifier.verify(
            gameId = match.gameId,
            seed = match.seed,
            claimedScore = score,
            timePlayedMs = timePlayedMs,
            tapCount = tapCount,
            extra = extra,
            timeLimitMs = OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong() * 1000L
        )
        if (!verification.verified) {
            _actionMessage.value = "Score rejected: ${verification.reason} Account flagged for review."
            viewModelScope.launch {
                repository.flagCurrentUserForReview(match.id, verification.reason)
                onResultHandled(false)
            }
            return
        }

        val isP1 = match.player1Uid == currentUserId
        val now = System.currentTimeMillis()
        val deadline = if (match.uploadDeadlineMillis > 0L) match.uploadDeadlineMillis
        else now + OyaCatalog.UPLOAD_WINDOW_MILLIS

        val pending = PendingMatchUpload(
            matchId = match.id,
            playerUid = currentUserId,
            isPlayer1 = isP1,
            score = score,
            timePlayedSec = timePlayedSec,
            tapCount = tapCount,
            createdAtMillis = now,
            deadlineMillis = deadline
        )
        pendingUploadStore.save(pending)

        if (!isOnline) {
            onResultHandled(false)
            return
        }

        viewModelScope.launch {
            repository.submitMatchResult(match, score, timePlayedSec, tapCount)
                .onSuccess {
                    pendingUploadStore.remove(match.id)
                    repository.onlineGames.verifyMatchScoreOnServer(
                        matchId = match.id,
                        gameId = match.gameId,
                        score = score,
                        timePlayedMs = timePlayedMs,
                        tapCount = tapCount,
                        extra = extra
                    )
                    onResultHandled(true)
                }
                .onFailure {
                    onResultHandled(false)
                }
        }
    }

    suspend fun startOnlinePracticeRun(gameId: String) =
        repository.onlineGames.startOnlineGameRun(gameId = gameId, mode = "practice")

    suspend fun fetchOnlineGameStats(gameId: String) =
        repository.onlineGames.fetchOnlineGameStats(gameId = gameId)

    suspend fun verifyMatchServerOnline(matchId: String) =
        repository.onlineGames.verifyMatchServerOnline(matchId = matchId)

    suspend fun recordOnlinePracticeRun(
        run: com.example.model.ServerGameRun,
        score: Int,
        timePlayedMs: Long,
        tapCount: Int,
        extra: Map<String, Any>
    ) = repository.onlineGames.recordOnlinePracticeRun(run, score, timePlayedMs, tapCount, extra)

    fun retryPendingUpload(match: GameMatch, onUploaded: (Boolean) -> Unit = {}) {
        val pending = pendingUploadStore.get(match.id) ?: return
        if (System.currentTimeMillis() > pending.deadlineMillis) {
            viewModelScope.launch {
                repository.cancelMatch(match.id)
                pendingUploadStore.remove(match.id)
                _actionMessage.value = "Match cancelled: 10-minute upload window expired."
                onUploaded(false)
            }
            return
        }
        viewModelScope.launch {
            repository.submitMatchResult(match, pending.score, pending.timePlayedSec, pending.tapCount)
                .onSuccess {
                    pendingUploadStore.remove(match.id)
                    onUploaded(true)
                }
                .onFailure {
                    onUploaded(false)
                }
        }
    }

    fun getPendingUpload(matchId: String): PendingMatchUpload? = pendingUploadStore.get(matchId)

    fun cancelMatch(matchId: String) {
        viewModelScope.launch {
            repository.cancelMatch(matchId)
            pendingUploadStore.remove(matchId)
        }
    }

    // --- Admin Actions ---

    fun refreshAdminPasscode() {
        viewModelScope.launch {
            _adminPasscodeState.value = UiState.Loading
            repository.fetchAdminPasscode()
                .onSuccess { record -> _adminPasscodeState.value = UiState.Success(record) }
                .onFailure { err ->
                    _adminPasscodeState.value = UiState.Error(err.localizedMessage ?: "Failed to load admin lock.")
                }
        }
    }

    fun adminSavePasscode(actorOyaId: String, hash: AdminPasscodeHash) {
        viewModelScope.launch {
            repository.adminSavePasscode(actorOyaId, hash.saltBase64, hash.hashBase64, hash.iterations)
                .onSuccess {
                    _adminPasscodeState.value = UiState.Success(
                        AdminPasscodeRecord(
                            saltBase64 = hash.saltBase64,
                            hashBase64 = hash.hashBase64,
                            iterations = hash.iterations,
                            passcodeLength = 6,
                            updatedBy = currentUserId
                        )
                    )
                    _actionMessage.value = "Admin 6-digit passcode updated."
                }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to save passcode." }
        }
    }

    fun adminAddEmail(actorOyaId: String, email: String, label: String) {
        viewModelScope.launch {
            repository.adminAddEmail(actorOyaId, email, label)
                .onSuccess { _actionMessage.value = "$email authorized for Admin Access." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to authorize email." }
        }
    }

    fun adminRemoveEmail(actorOyaId: String, emailLower: String) {
        viewModelScope.launch {
            repository.adminRemoveEmail(actorOyaId, emailLower)
                .onSuccess { _actionMessage.value = "Removed $emailLower from Admin Access." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to remove email." }
        }
    }

    fun adminSaveConfig(actorOyaId: String, durationSec: Long, enabledGames: List<String>, featuredGameId: String) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.adminUpdateAppConfig(actorOyaId, durationSec, enabledGames, featuredGameId)
                .onSuccess { _actionMessage.value = "Platform settings saved." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Admin update failed." }
            _isSubmitting.value = false
        }
    }

    fun adminCreateTournament(
        actorOyaId: String,
        name: String,
        gameId: String,
        gameName: String,
        prize: String,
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
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.adminCreateTournament(
                actorOyaId = actorOyaId,
                name = name,
                gameId = gameId,
                gameName = gameName,
                prizeDescription = prize,
                maxPlayers = maxPlayers,
                startMillis = startMillis,
                endMillis = endMillis,
                entryFee = entryFee,
                bonusPoolCoins = bonusPoolCoins,
                platformFeePercent = platformFeePercent,
                payoutSplit = payoutSplit,
                practiceAllowed = practiceAllowed,
                rules = rules,
                bannerUrl = bannerUrl,
                featured = featured,
                status = status
            )
                .onSuccess { _actionMessage.value = "Tournament created." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Create failed." }
            _isSubmitting.value = false
        }
    }

    fun adminUpdateTournament(
        actorOyaId: String,
        tournamentId: String,
        name: String,
        gameId: String,
        gameName: String,
        prize: String,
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
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.adminUpdateTournament(
                actorOyaId = actorOyaId,
                tournamentId = tournamentId,
                name = name,
                gameId = gameId,
                gameName = gameName,
                prizeDescription = prize,
                maxPlayers = maxPlayers,
                status = status,
                startMillis = startMillis,
                endMillis = endMillis,
                entryFee = entryFee,
                bonusPoolCoins = bonusPoolCoins,
                platformFeePercent = platformFeePercent,
                payoutSplit = payoutSplit,
                practiceAllowed = practiceAllowed,
                rules = rules,
                bannerUrl = bannerUrl,
                featured = featured
            )
                .onSuccess { _actionMessage.value = "Tournament updated." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Update failed." }
            _isSubmitting.value = false
        }
    }

    fun adminSetTournamentStatus(actorOyaId: String, tournament: Tournament, newStatus: String) {
        viewModelScope.launch {
            repository.adminSetTournamentStatus(actorOyaId, tournament, newStatus)
                .onSuccess { _actionMessage.value = "${tournament.name} marked $newStatus." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Status update failed." }
        }
    }

    fun adminToggleTournamentFeatured(actorOyaId: String, tournament: Tournament, featured: Boolean) {
        viewModelScope.launch {
            repository.adminToggleTournamentFeatured(actorOyaId, tournament, featured)
                .onSuccess {
                    _actionMessage.value = if (featured) "Featured on Home!" else "Removed from Home featured."
                }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Feature toggle failed." }
        }
    }

    fun adminEndAndSettleTournament(actorOyaId: String, tournament: Tournament, payPrizes: Boolean = true) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.adminEndAndSettleTournament(actorOyaId, tournament, payPrizes)
                .onSuccess { summary -> _actionMessage.value = summary }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Settlement failed." }
            _isSubmitting.value = false
        }
    }

    fun adminCancelTournament(actorOyaId: String, tournament: Tournament) {
        viewModelScope.launch {
            repository.adminCancelTournament(actorOyaId, tournament)
                .onSuccess { _actionMessage.value = "Tournament cancelled." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Cancel failed." }
        }
    }

    fun adminDeleteTournament(actorOyaId: String, tournament: Tournament) {
        viewModelScope.launch {
            repository.adminDeleteTournament(actorOyaId, tournament)
                .onSuccess { _actionMessage.value = "Tournament deleted." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Delete failed." }
        }
    }

    fun adminSetUserSuspended(actorOyaId: String, target: PlayerProfile, suspended: Boolean) {
        viewModelScope.launch {
            repository.adminSetUserSuspended(actorOyaId, target.userId, target.oyaId, suspended)
                .onSuccess {
                    _actionMessage.value = if (suspended) "@${target.oyaId} suspended." else "@${target.oyaId} reinstated."
                }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    fun adminSavePlatformControls(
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
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.adminSavePlatformControls(
                actorOyaId = actorOyaId,
                enabledGameIds = enabledGameIds,
                featuredGameId = featuredGameId,
                featuredTournamentId = featuredTournamentId,
                announcementText = announcementText,
                announcementActive = announcementActive,
                gameOrder = gameOrder,
                gameTags = gameTags,
                maintenanceMode = maintenanceMode,
                maintenanceMessage = maintenanceMessage
            )
                .onSuccess { _actionMessage.value = "Home & platform controls saved." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to save controls." }
            _isSubmitting.value = false
        }
    }

    fun adminPublishUpdate(
        actorOyaId: String,
        currentConfig: AppConfig,
        latestVersionCode: Long,
        latestVersionName: String,
        updateTitle: String,
        updateNotes: String,
        updateRequired: Boolean,
        updateUrl: String,
        bumpContentRevision: Boolean
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.adminPublishUpdate(
                actorOyaId = actorOyaId,
                currentConfig = currentConfig,
                latestVersionCode = latestVersionCode,
                latestVersionName = latestVersionName,
                updateTitle = updateTitle,
                updateNotes = updateNotes,
                updateRequired = updateRequired,
                updateUrl = updateUrl,
                bumpContentRevision = bumpContentRevision
            )
                .onSuccess { rev ->
                    _actionMessage.value = "Update published live (rev $rev). Connected players are now notified."
                }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to publish update." }
            _isSubmitting.value = false
        }
    }

    fun adminUpdateRewardsConfig(
        actorOyaId: String,
        xpTarget: Long,
        offersCount: Long,
        offerTitle: String,
        offerNotes: String,
        questTitle: String
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.adminUpdateRewardsConfig(actorOyaId, xpTarget, offersCount, offerTitle, offerNotes, questTitle)
                .onSuccess { _actionMessage.value = "Offers & quests updated." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to update rewards." }
            _isSubmitting.value = false
        }
    }

    fun adminAdjustUserCoins(
        actorOyaId: String,
        targetUserId: String,
        targetOyaId: String,
        deltaCoins: Long,
        reason: String
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.adminAdjustUserCoins(actorOyaId, targetUserId, targetOyaId, deltaCoins, reason)
                .onSuccess { newBalance ->
                    val sign = if (deltaCoins > 0) "+" else ""
                    _actionMessage.value = "@$targetOyaId $sign$deltaCoins OYA (balance: $newBalance)."
                }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Coin adjustment failed." }
            _isSubmitting.value = false
        }
    }

    fun adminClearUserFlag(actorOyaId: String, target: PlayerProfile) {
        viewModelScope.launch {
            repository.adminClearUserFlag(actorOyaId, target.userId, target.oyaId)
                .onSuccess { _actionMessage.value = "Cleared review flag on @${target.oyaId}." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to clear flag." }
        }
    }

    fun adminCancelMatch(actorOyaId: String, match: GameMatch) {
        viewModelScope.launch {
            repository.adminCancelMatch(actorOyaId, match)
                .onSuccess { _actionMessage.value = "Match cancelled. Players can claim stake refunds." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to cancel match." }
        }
    }

    fun adminClearMatchFlag(actorOyaId: String, matchId: String) {
        viewModelScope.launch {
            repository.adminClearMatchFlag(actorOyaId, matchId)
                .onSuccess { _actionMessage.value = "Match anti-cheat flag cleared." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to clear match flag." }
        }
    }

    private companion object {
        const val TAG = "OyaViewModel"
    }
}
