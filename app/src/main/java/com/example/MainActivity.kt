package com.example

import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsKabaddi
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsKabaddi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.OyaRepository
import com.example.game.PendingMatchUploadStore
import com.example.model.AppConfig
import com.example.model.OyaCatalog
import com.example.model.RewardsConfig
import com.example.model.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.CreateOyaIdScreen
import com.example.ui.auth.OyaPasscodeStore
import com.example.ui.auth.OyaSessionPrefs
import com.example.ui.auth.PasscodeSetupScreen
import com.example.ui.auth.PasscodeUnlockScreen
import com.example.ui.auth.SplashScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.AfroPatternBackground
import com.example.ui.components.OyaBrandHeader
import com.example.ui.components.OyaCoinPill
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLiveAlert
import com.example.ui.components.OyaLiveAlertBanner
import com.example.ui.components.OyaLiveAlertKind
import com.example.ui.components.OyaLoadingCard
import com.example.ui.components.OyaUpdateDialog
import com.example.ui.components.OyaUpdatePrefs
import com.example.ui.components.OyaUpdatePrompt
import com.example.ui.components.evaluateOyaUpdatePrompt
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.CompeteScreen
import com.example.ui.screens.GameHubScreen
import com.example.ui.screens.GamesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MatchFlowScreen
import com.example.ui.screens.PracticeFlowScreen
import com.example.ui.screens.PrivacyPolicyScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RewardsScreen
import com.example.ui.screens.ScoreboardScreen
import com.example.ui.screens.TermsOfServiceScreen
import com.example.ui.screens.TournamentDetailScreen
import com.example.ui.screens.TournamentsScreen
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaPlayTheme
import com.example.viewmodel.OyaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object OyaRoutes {
    const val HOME = "home"
    const val GAMES = "games"
    const val COMPETE = "compete"
    const val REWARDS = "rewards"
    const val PROFILE = "profile"
    const val SCOREBOARD = "scoreboard"
    const val TOURNAMENTS = "tournaments"
    const val TOURNAMENT_DETAIL = "tournament/{tournamentId}"
    const val TOURNAMENT_PLAY = "tournament_play/{tournamentId}/{gameId}"
    const val ADMIN = "admin"
    const val PRIVACY = "privacy"
    const val TERMS = "terms"
    const val MATCH = "match/{matchId}"
    const val PRACTICE = "practice/{gameId}"
    const val GAME_HUB = "game/{gameId}"
    fun match(matchId: String) = "match/$matchId"
    fun practice(gameId: String) = "practice/$gameId"
    fun gameHub(gameId: String) = "game/$gameId"
    fun tournamentDetail(tournamentId: String) = "tournament/$tournamentId"
    fun tournamentPlay(tournamentId: String, gameId: String) = "tournament_play/$tournamentId/$gameId"
}

private enum class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(OyaRoutes.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    GAMES(OyaRoutes.GAMES, "Games", Icons.Rounded.SportsEsports, Icons.Outlined.SportsEsports),
    COMPETE(OyaRoutes.COMPETE, "Compete", Icons.Rounded.SportsKabaddi, Icons.Outlined.SportsKabaddi),
    REWARDS(OyaRoutes.REWARDS, "Rewards", Icons.Rounded.CardGiftcard, Icons.Outlined.CardGiftcard),
    PROFILE(OyaRoutes.PROFILE, "Profile", Icons.Rounded.Person, Icons.Outlined.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
            OyaPlayTheme {
                OyaAppRoot()
            }
        }
    }
}

@Composable
fun OyaAppRoot() {
    val context = LocalContext.current
    var showSplash by remember { mutableStateOf(true) }
    var authWarmupComplete by remember { mutableStateOf(false) }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(null) }
    var unauthLegalRoute by remember { mutableStateOf<String?>(null) }
    var passcodeVerifiedOnAuth by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        val warmedUser = withContext(Dispatchers.IO) {
            val auth = Firebase.auth
            OyaSessionPrefs.isRememberLoginEnabled(context)
            OyaPasscodeStore.getSavedQuickProfile(context)
            runCatching {
                FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            }
            val existingUser = auth.currentUser
            if (existingUser != null && OyaSessionPrefs.isSessionExpiredByIdle(context)) {
                auth.signOut()
                OyaSessionPrefs.markExplicitSignOut(context)
                null
            } else {
                if (existingUser != null) {
                    OyaSessionPrefs.touchSessionActivity(context)
                }
                existingUser
            }
        }
        currentUser = warmedUser
        authWarmupComplete = true
    }

    DisposableEffect(authWarmupComplete) {
        if (!authWarmupComplete) {
            onDispose { }
        } else {
            val auth = Firebase.auth
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                currentUser = firebaseAuth.currentUser
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
    }

    if (showSplash || !authWarmupComplete) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    val user = currentUser
    if (user == null) {
        when (unauthLegalRoute) {
            OyaRoutes.PRIVACY -> PrivacyPolicyScreen(onBack = { unauthLegalRoute = null })
            OyaRoutes.TERMS -> TermsOfServiceScreen(onBack = { unauthLegalRoute = null })
            else -> AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onOpenPrivacy = { unauthLegalRoute = OyaRoutes.PRIVACY },
                onOpenTerms = { unauthLegalRoute = OyaRoutes.TERMS },
                onPasscodeVerified = { passcodeVerifiedOnAuth = true }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedOyaShell(
                currentUserId = uid,
                suggestedDisplayName = user.displayName.orEmpty(),
                passcodePreUnlocked = passcodeVerifiedOnAuth,
                onSignedOut = {
                    passcodeVerifiedOnAuth = false
                    currentUser = null
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedOyaShell(
    currentUserId: String,
    suggestedDisplayName: String,
    passcodePreUnlocked: Boolean,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val initialHasPasscode = remember(currentUserId) {
        OyaPasscodeStore.hasPasscode(context, currentUserId)
    }
    var hasPasscode by remember(currentUserId) {
        mutableStateOf(initialHasPasscode)
    }
    var passcodeUnlocked by remember(currentUserId, passcodePreUnlocked) {
        mutableStateOf(passcodePreUnlocked || !initialHasPasscode)
    }
    var showPasscodeSetup by remember(currentUserId) { mutableStateOf(false) }
    var isEditingPasscodeFromProfile by remember(currentUserId) { mutableStateOf(false) }

    val viewModel: OyaViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                OyaViewModel(
                    repository = OyaRepository(db),
                    pendingUploadStore = PendingMatchUploadStore(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val accountState by viewModel.userAccountState.collectAsStateWithLifecycle()
    val appConfigState by viewModel.appConfigState.collectAsStateWithLifecycle()
    val rewardsConfigState by viewModel.rewardsConfigState.collectAsStateWithLifecycle()
    val tournamentsState by viewModel.tournamentsState.collectAsStateWithLifecycle()
    val myMatchesState by viewModel.myMatchesState.collectAsStateWithLifecycle()
    val waitingMatchesState by viewModel.waitingMatchesState.collectAsStateWithLifecycle()
    val publicPlayersState by viewModel.publicPlayersState.collectAsStateWithLifecycle()
    val scoreboardState by viewModel.scoreboardState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.coinTransactionsState.collectAsStateWithLifecycle()
    val checkInsState by viewModel.checkInsState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val oyaIdAvailability by viewModel.oyaIdAvailability.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    when (val acct = accountState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OyaBackground),
                contentAlignment = Alignment.Center
            ) {
                OyaLoadingCard("Loading your OYA profile...")
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OyaBackground)
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    OyaErrorCard(
                        message = acct.message,
                        onRetry = {
                            viewModel.retryAccountLoad()
                        }
                    )
                    TextButton(
                        onClick = {
                            signOutUser(context, credentialManager, scope, onSignedOut)
                        }
                    ) {
                        Text("Switch Google Account", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        is UiState.Success -> {
            val account = acct.data
            if (account == null) {
                CreateOyaIdScreen(
                    suggestedName = suggestedDisplayName,
                    availability = oyaIdAvailability,
                    isSubmitting = isSubmitting,
                    errorBanner = actionMessage,
                    onCheckAvailability = viewModel::checkOyaId,
                    onSubmit = viewModel::createOyaAccount,
                    onSignOut = { signOutUser(context, credentialManager, scope, onSignedOut) }
                )
            } else if (!passcodeUnlocked && hasPasscode) {
                PasscodeUnlockScreen(
                    oyaId = account.oyaId,
                    avatarId = account.avatarId,
                    displayName = account.displayName,
                    onVerifyPasscode = { pin ->
                        OyaPasscodeStore.verifyPasscode(context, currentUserId, pin)
                    },
                    onUnlockSuccess = {
                        passcodeUnlocked = true
                    },
                    onUseGoogleOrReset = {
                        OyaPasscodeStore.clearPasscode(context, currentUserId)
                        hasPasscode = false
                        signOutUser(context, credentialManager, scope, onSignedOut)
                    }
                )
            } else if (showPasscodeSetup) {
                PasscodeSetupScreen(
                    oyaId = account.oyaId,
                    avatarId = account.avatarId,
                    isUpdatingExisting = isEditingPasscodeFromProfile,
                    onSavePasscode = { pin ->
                        OyaPasscodeStore.savePasscode(
                            context = context,
                            uid = currentUserId,
                            oyaId = account.oyaId,
                            avatarId = account.avatarId,
                            displayName = account.displayName,
                            passcode = pin
                        )
                        hasPasscode = true
                        passcodeUnlocked = true
                        showPasscodeSetup = false
                        isEditingPasscodeFromProfile = false
                    },
                    onSkipOrCancel = {
                        if (!isEditingPasscodeFromProfile) {
                            OyaPasscodeStore.markSkippedSetupPrompt(context, currentUserId, true)
                        }
                        showPasscodeSetup = false
                        isEditingPasscodeFromProfile = false
                    }
                )
            } else {
                LaunchedEffect(account.userId, account.oyaId, account.avatarId, account.displayName) {
                    OyaSessionPrefs.markSignedIn(context)
                    OyaPasscodeStore.updateSavedProfileMetadata(
                        context = context,
                        uid = account.userId,
                        oyaId = account.oyaId,
                        avatarId = account.avatarId,
                        displayName = account.displayName
                    )
                }
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val accents = LocalOyaColors.current
                val appConfig = (appConfigState as? UiState.Success)?.data ?: AppConfig()
                val rewardsConfig = (rewardsConfigState as? UiState.Success)?.data ?: RewardsConfig()
                val bottomNavRoutes = remember { BottomNavTab.entries.map { it.route }.toSet() }
                val showChrome = currentRoute in bottomNavRoutes

                var activeLiveAlert by remember(account.userId) { mutableStateOf<OyaLiveAlert?>(null) }
                var seenMatchStatuses by remember(account.userId) { mutableStateOf<Map<String, String>?>(null) }
                var seenBroadcastKey by remember(account.userId) { mutableStateOf<String?>(null) }
                var lastAppliedRevision by remember(account.userId) {
                    mutableStateOf(OyaUpdatePrefs.getLastAppliedRevision(context))
                }
                var lastDismissedVersionCode by remember(account.userId) {
                    mutableStateOf(OyaUpdatePrefs.getLastDismissedVersionCode(context))
                }
                var forceShowUpdate by remember(account.userId) { mutableStateOf(false) }

                val pendingUpdatePrompt = remember(
                    appConfig,
                    lastAppliedRevision,
                    lastDismissedVersionCode,
                    forceShowUpdate
                ) {
                    evaluateOyaUpdatePrompt(
                        appConfig = appConfig,
                        installedVersionCode = BuildConfig.VERSION_CODE.toLong(),
                        lastAppliedRevision = lastAppliedRevision,
                        lastDismissedVersionCode = lastDismissedVersionCode,
                        forceShow = forceShowUpdate
                    )
                }

                LaunchedEffect(myMatchesState, account.userId) {
                    val matches = (myMatchesState as? UiState.Success)?.data ?: return@LaunchedEffect
                    val previous = seenMatchStatuses
                    val currentMap = matches.associate { it.id to it.status }
                    if (previous == null) {
                        seenMatchStatuses = currentMap
                        return@LaunchedEffect
                    }
                    val newlyWon = matches.firstOrNull { match ->
                        match.status == "completed" &&
                            match.winnerUid == account.userId &&
                            previous[match.id] != "completed"
                    }
                    val incomingChallenge = matches.firstOrNull { match ->
                        val prevStatus = previous[match.id]
                        (match.status == "ready_check" && prevStatus != "ready_check") ||
                            (match.status == "waiting" && prevStatus == null && match.player1Uid != account.userId)
                    }
                    seenMatchStatuses = currentMap
                    when {
                        newlyWon != null -> {
                            activeLiveAlert = OyaLiveAlert(
                                id = "win_${newlyWon.id}_${System.currentTimeMillis()}",
                                kind = OyaLiveAlertKind.WIN,
                                title = "Victory! ${newlyWon.gameName}",
                                message = if (newlyWon.prizePool > 0L) {
                                    "You won the match! Prize pool: ${newlyWon.prizePool} OYA."
                                } else {
                                    "You won your 1v1 match! Tap to view results."
                                },
                                actionLabel = "Results",
                                targetMatchId = newlyWon.id
                            )
                        }
                        incomingChallenge != null -> {
                            val challenger = if (incomingChallenge.player1Uid == account.userId) {
                                incomingChallenge.player2OyaId.ifBlank { "Your opponent" }
                            } else {
                                incomingChallenge.player1OyaId.ifBlank { "A rival" }
                            }
                            activeLiveAlert = OyaLiveAlert(
                                id = "challenge_${incomingChallenge.id}_${incomingChallenge.status}",
                                kind = OyaLiveAlertKind.CHALLENGE,
                                title = if (incomingChallenge.status == "ready_check") "Match Ready!" else "New Challenge!",
                                message = "@$challenger • ${incomingChallenge.gameName}",
                                actionLabel = "Join",
                                targetMatchId = incomingChallenge.id
                            )
                        }
                    }
                }

                LaunchedEffect(appConfig.announcementActive, appConfig.announcementText) {
                    val key = "${appConfig.announcementActive}|${appConfig.announcementText.trim()}"
                    if (seenBroadcastKey == null) {
                        seenBroadcastKey = key
                        return@LaunchedEffect
                    }
                    if (key != seenBroadcastKey) {
                        seenBroadcastKey = key
                        if (appConfig.announcementActive && appConfig.announcementText.isNotBlank()) {
                            activeLiveAlert = OyaLiveAlert(
                                id = "broadcast_${System.currentTimeMillis()}",
                                kind = OyaLiveAlertKind.BROADCAST,
                                title = "Live Arena Broadcast",
                                message = appConfig.announcementText.trim(),
                                actionLabel = "View",
                                targetMatchId = null,
                                autoDismissMs = 6000L
                            )
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OyaBackground)
                ) {
                    val useNavRail = maxWidth >= 600.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (showChrome && useNavRail) {
                            NavigationRail(
                                containerColor = OyaCard,
                                windowInsets = NavigationRailDefaults.windowInsets,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                BottomNavTab.entries.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = OyaBackground,
                                            selectedTextColor = accents.lime,
                                            indicatorColor = accents.lime,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("rail_${tab.route}")
                                    )
                                }
                            }
                        }

                        Scaffold(
                            containerColor = OyaBackground,
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            modifier = Modifier.weight(1f),
                            topBar = {
                                if (showChrome && currentRoute != OyaRoutes.HOME) {
                                    OyaBrandHeader(
                                        onLogoTripleTap = {
                                            if (isAdmin) {
                                                navController.navigate(OyaRoutes.ADMIN) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        },
                                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                                        trailingContent = {
                                            OyaCoinPill(coins = account.coins)
                                        }
                                    )
                                }
                            },
                            bottomBar = {
                                if (showChrome && !useNavRail) {
                                    NavigationBar(
                                        containerColor = OyaCard,
                                        windowInsets = WindowInsets.navigationBars
                                    ) {
                                        BottomNavTab.entries.forEach { tab ->
                                            val selected = currentRoute == tab.route
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = {
                                                    navController.navigate(tab.route) {
                                                        popUpTo(navController.graph.findStartDestination().id) {
                                                            saveState = true
                                                        }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = tab.label,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = OyaBackground,
                                                    selectedTextColor = accents.lime,
                                                    indicatorColor = accents.lime,
                                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                modifier = Modifier.testTag("tab_${tab.route}")
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                AfroPatternBackground(modifier = Modifier.fillMaxSize())
                                Box(
                                    modifier = if (useNavRail && showChrome) {
                                        Modifier
                                            .widthIn(max = 1040.dp)
                                            .fillMaxSize()
                                    } else {
                                        Modifier.fillMaxSize()
                                    }
                                ) {
                                    NavHost(
                                        navController = navController,
                                        startDestination = OyaRoutes.HOME
                                    ) {
                            composable(OyaRoutes.HOME) {
                                HomeScreen(
                                    account = account,
                                    appConfig = appConfig,
                                    rewardsConfig = rewardsConfig,
                                    tournamentsState = tournamentsState,
                                    myMatchesState = myMatchesState,
                                    checkInsState = checkInsState,
                                    publicPlayersState = publicPlayersState,
                                    waitingMatchesState = waitingMatchesState,
                                    onNavigateToCompete = {
                                        navController.navigate(OyaRoutes.COMPETE) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onNavigateToGames = {
                                        navController.navigate(OyaRoutes.GAMES) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onNavigateToRewards = {
                                        navController.navigate(OyaRoutes.REWARDS) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onOpenGameHub = { gameId ->
                                        navController.navigate(OyaRoutes.gameHub(gameId))
                                    },
                                    onOpenMatch = { id ->
                                        navController.navigate(OyaRoutes.match(id))
                                    },
                                    onJoinTournament = { tourney ->
                                        navController.navigate(OyaRoutes.tournamentDetail(tourney.id))
                                    },
                                    onDailyCheckIn = viewModel::recordDailyCheckIn,
                                    onLogoTripleTap = {
                                        if (isAdmin) {
                                            navController.navigate(OyaRoutes.ADMIN) {
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    isSubmitting = isSubmitting,
                                    onPracticeGame = { gameId ->
                                        navController.navigate(OyaRoutes.practice(gameId))
                                    },
                                    onSeeAllTournaments = {
                                        navController.navigate(OyaRoutes.TOURNAMENTS)
                                    }
                                )
                            }

                            composable(OyaRoutes.GAMES) {
                                GamesScreen(
                                    appConfig = appConfig,
                                    waitingMatchesState = waitingMatchesState,
                                    onOpenGameHub = { game ->
                                        navController.navigate(OyaRoutes.gameHub(game.id))
                                    },
                                    onPlayGame = { game ->
                                        navController.navigate(OyaRoutes.gameHub(game.id))
                                    },
                                    onPracticeGame = { game ->
                                        navController.navigate(OyaRoutes.practice(game.id))
                                    }
                                )
                            }

                            composable(OyaRoutes.COMPETE) {
                                CompeteScreen(
                                    account = account,
                                    appConfig = appConfig,
                                    waitingMatchesState = waitingMatchesState,
                                    tournamentsState = tournamentsState,
                                    publicPlayersState = publicPlayersState,
                                    isSubmitting = isSubmitting,
                                    onChallengeFriend = { friendOyaId, gameId, gameName, stakeTier ->
                                        viewModel.challengeFriendByOyaId(
                                            friendOyaId = friendOyaId,
                                            creator = account,
                                            gameId = gameId,
                                            gameName = gameName,
                                            durationSec = OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
                                            stakeTier = stakeTier
                                        ) { matchId ->
                                            navController.navigate(OyaRoutes.match(matchId))
                                        }
                                    },
                                    onCreateQuickMatch = { gameId, gameName, stakeTier ->
                                        viewModel.createQuickMatch(
                                            creator = account,
                                            gameId = gameId,
                                            gameName = gameName,
                                            durationSec = OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
                                            stakeTier = stakeTier
                                        ) { matchId ->
                                            navController.navigate(OyaRoutes.match(matchId))
                                        }
                                    },
                                    onJoinWaitingMatch = { match ->
                                        viewModel.joinWaitingMatch(match, account) { matchId ->
                                            navController.navigate(OyaRoutes.match(matchId))
                                        }
                                    },
                                    onJoinTournament = { tourney ->
                                        navController.navigate(OyaRoutes.tournamentDetail(tourney.id))
                                    },
                                    onLeaveTournament = { tourneyId ->
                                        viewModel.leaveTournament(tourneyId)
                                    },
                                    onOpenScoreboard = {
                                        navController.navigate(OyaRoutes.SCOREBOARD)
                                    },
                                    onPracticeGame = { gameId ->
                                        navController.navigate(OyaRoutes.practice(gameId))
                                    },
                                    onOpenTournament = { tourney ->
                                        navController.navigate(OyaRoutes.tournamentDetail(tourney.id))
                                    },
                                    onSeeAllTournaments = {
                                        navController.navigate(OyaRoutes.TOURNAMENTS)
                                    }
                                )
                            }

                            composable(OyaRoutes.REWARDS) {
                                RewardsScreen(
                                    account = account,
                                    transactionsState = transactionsState,
                                    checkInsState = checkInsState,
                                    onDailyCheckIn = viewModel::recordDailyCheckIn,
                                    isSubmitting = isSubmitting
                                )
                            }

                            composable(OyaRoutes.PROFILE) {
                                ProfileScreen(
                                    account = account,
                                    myMatchesState = myMatchesState,
                                    isSubmitting = isSubmitting,
                                    hasPasscode = hasPasscode,
                                    onConfigurePasscode = {
                                        isEditingPasscodeFromProfile = true
                                        showPasscodeSetup = true
                                    },
                                    onRemovePasscode = {
                                        OyaPasscodeStore.clearPasscode(context, currentUserId)
                                        hasPasscode = false
                                    },
                                    onLockWithPasscode = {
                                        if (hasPasscode) {
                                            passcodeUnlocked = false
                                        }
                                    },
                                    onUpdateProfile = viewModel::updateProfile,
                                    onOpenPrivacy = { navController.navigate(OyaRoutes.PRIVACY) },
                                    onOpenTerms = { navController.navigate(OyaRoutes.TERMS) },
                                    onCheckForUpdates = {
                                        val checkPrompt = evaluateOyaUpdatePrompt(
                                            appConfig = appConfig,
                                            installedVersionCode = BuildConfig.VERSION_CODE.toLong(),
                                            lastAppliedRevision = lastAppliedRevision,
                                            lastDismissedVersionCode = 0L,
                                            forceShow = true
                                        )
                                        if (checkPrompt != null) {
                                            forceShowUpdate = true
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("You are on the latest version (v${BuildConfig.VERSION_NAME}).")
                                            }
                                        }
                                    },
                                    onLogout = { signOutUser(context, credentialManager, scope, onSignedOut) },
                                    onDeleteAccount = {
                                        viewModel.deleteAccount(account.oyaIdLower) {
                                            OyaPasscodeStore.clearPasscode(context, currentUserId)
                                            hasPasscode = false
                                            signOutUser(context, credentialManager, scope, onSignedOut)
                                        }
                                    }
                                )
                            }

                            composable(OyaRoutes.SCOREBOARD) {
                                ScoreboardScreen(
                                    playersState = publicPlayersState,
                                    scoreboardState = scoreboardState,
                                    tournamentsState = tournamentsState,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(OyaRoutes.TOURNAMENTS) {
                                TournamentsScreen(
                                    tournamentsState = tournamentsState,
                                    account = account,
                                    isSubmitting = isSubmitting,
                                    observeEntries = viewModel::observeTournamentEntries,
                                    onOpenTournament = { tourney ->
                                        navController.navigate(OyaRoutes.tournamentDetail(tourney.id))
                                    },
                                    onJoinTournament = { tourney ->
                                        viewModel.joinTournament(tourney, account)
                                    },
                                    onPlayTournament = { tourney ->
                                        navController.navigate(OyaRoutes.tournamentPlay(tourney.id, tourney.gameId))
                                    },
                                    onOpenWallet = {
                                        navController.navigate(OyaRoutes.REWARDS) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(OyaRoutes.TOURNAMENT_DETAIL) { entry ->
                                val tourneyId = entry.arguments?.getString("tournamentId").orEmpty()
                                when (tournamentsState) {
                                    is UiState.Loading -> {
                                        OyaLoadingCard("Loading tournament...")
                                    }
                                    is UiState.Error -> {
                                        OyaErrorCard(
                                            message = (tournamentsState as UiState.Error).message,
                                            onRetry = { navController.popBackStack() }
                                        )
                                    }
                                    is UiState.Success -> {
                                        val tourney = (tournamentsState as UiState.Success).data
                                            .firstOrNull { it.id == tourneyId }
                                        if (tourney != null) {
                                            TournamentDetailScreen(
                                                tournament = tourney,
                                                account = account,
                                                isSubmitting = isSubmitting,
                                                observeEntries = viewModel::observeTournamentEntries,
                                                onJoin = { viewModel.joinTournament(it, account) },
                                                onLeave = { viewModel.leaveTournament(it) },
                                                onPlayTournament = { t ->
                                                    navController.navigate(OyaRoutes.tournamentPlay(t.id, t.gameId))
                                                },
                                                onPracticeGame = { gId ->
                                                    navController.navigate(OyaRoutes.practice(gId))
                                                },
                                                onOpenWallet = {
                                                    navController.navigate(OyaRoutes.REWARDS) {
                                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                },
                                                onBack = { navController.popBackStack() }
                                            )
                                        } else {
                                            OyaErrorCard(
                                                message = "This tournament is no longer available.",
                                                onRetry = { navController.popBackStack() }
                                            )
                                        }
                                    }
                                }
                            }

                            composable(OyaRoutes.TOURNAMENT_PLAY) { entry ->
                                val tourneyId = entry.arguments?.getString("tournamentId").orEmpty()
                                val gameId = entry.arguments?.getString("gameId").orEmpty()
                                val tourney = (tournamentsState as? UiState.Success)?.data
                                    ?.firstOrNull { it.id == tourneyId }
                                PracticeFlowScreen(
                                    gameId = gameId,
                                    account = account,
                                    appConfig = appConfig,
                                    viewModel = viewModel,
                                    tournamentId = tourneyId,
                                    tournamentName = tourney?.name.orEmpty(),
                                    onExitToGames = { navController.popBackStack() },
                                    onGoToCompete = { navController.popBackStack() }
                                )
                            }

                            composable(OyaRoutes.ADMIN) {
                                AdminScreen(
                                    isAdmin = isAdmin,
                                    account = account,
                                    appConfig = appConfig,
                                    rewardsConfig = rewardsConfig,
                                    tournamentsState = tournamentsState,
                                    playersState = publicPlayersState,
                                    adminMatchesFlow = viewModel.adminMatchesState,
                                    adminUsersFlow = viewModel.adminUsersState,
                                    adminLogsFlow = viewModel.adminLogsState,
                                    adminEmailsFlow = viewModel.adminEmailsState,
                                    adminPasscodeFlow = viewModel.adminPasscodeState,
                                    onRetryPasscodeFetch = viewModel::refreshAdminPasscode,
                                    onSavePasscode = { hash ->
                                        viewModel.adminSavePasscode(account.oyaId, hash)
                                    },
                                    onAddAdminEmail = { email, label ->
                                        viewModel.adminAddEmail(account.oyaId, email, label)
                                    },
                                    onRemoveAdminEmail = { emailLower ->
                                        viewModel.adminRemoveEmail(account.oyaId, emailLower)
                                    },
                                    onSavePlatformControls = { enabledIds, featuredId, featuredTourneyId, annText, annActive, gameOrder, gameTags, maintMode, maintMsg ->
                                        viewModel.adminSavePlatformControls(
                                            actorOyaId = account.oyaId,
                                            enabledGameIds = enabledIds,
                                            featuredGameId = featuredId,
                                            featuredTournamentId = featuredTourneyId,
                                            announcementText = annText,
                                            announcementActive = annActive,
                                            gameOrder = gameOrder,
                                            gameTags = gameTags,
                                            maintenanceMode = maintMode,
                                            maintenanceMessage = maintMsg
                                        )
                                    },
                                    onPublishUpdate = { versionCode, versionName, title, notes, required, updateUrl, bumpRev ->
                                        viewModel.adminPublishUpdate(
                                            actorOyaId = account.oyaId,
                                            currentConfig = appConfig,
                                            latestVersionCode = versionCode,
                                            latestVersionName = versionName,
                                            updateTitle = title,
                                            updateNotes = notes,
                                            updateRequired = required,
                                            updateUrl = updateUrl,
                                            bumpContentRevision = bumpRev
                                        )
                                    },
                                    onSaveRewardsConfig = { xpTarget, offersCount, offerTitle, offerNotes, questTitle ->
                                        viewModel.adminUpdateRewardsConfig(
                                            actorOyaId = account.oyaId,
                                            xpTarget = xpTarget,
                                            offersCount = offersCount,
                                            offerTitle = offerTitle,
                                            offerNotes = offerNotes,
                                            questTitle = questTitle
                                        )
                                    },
                                    onAdjustUserCoins = { targetUid, targetOyaId, delta, reason ->
                                        viewModel.adminAdjustUserCoins(account.oyaId, targetUid, targetOyaId, delta, reason)
                                    },
                                    onClearUserFlag = { target ->
                                        viewModel.adminClearUserFlag(account.oyaId, target)
                                    },
                                    onCancelMatch = { match ->
                                        viewModel.adminCancelMatch(account.oyaId, match)
                                    },
                                    onClearMatchFlag = { matchId ->
                                        viewModel.adminClearMatchFlag(account.oyaId, matchId)
                                    },
                                    observeTournamentEntries = viewModel::observeTournamentEntries,
                                    onCreateTournament = { name, gameId, gameName, prize, maxPlayers, startMs, endMs, entryFee, bonusPool, feePct, practiceAllowed, rules, bannerUrl, featured, status ->
                                        viewModel.adminCreateTournament(
                                            actorOyaId = account.oyaId,
                                            name = name,
                                            gameId = gameId,
                                            gameName = gameName,
                                            prize = prize,
                                            maxPlayers = maxPlayers,
                                            startMillis = startMs,
                                            endMillis = endMs,
                                            entryFee = entryFee,
                                            bonusPoolCoins = bonusPool,
                                            platformFeePercent = feePct,
                                            practiceAllowed = practiceAllowed,
                                            rules = rules,
                                            bannerUrl = bannerUrl,
                                            featured = featured,
                                            status = status
                                        )
                                    },
                                    onUpdateTournament = { id, name, gameId, gameName, prize, maxPlayers, status, startMs, endMs, entryFee, bonusPool, feePct, practiceAllowed, rules, bannerUrl, featured ->
                                        viewModel.adminUpdateTournament(
                                            actorOyaId = account.oyaId,
                                            tournamentId = id,
                                            name = name,
                                            gameId = gameId,
                                            gameName = gameName,
                                            prize = prize,
                                            maxPlayers = maxPlayers,
                                            status = status,
                                            startMillis = startMs,
                                            endMillis = endMs,
                                            entryFee = entryFee,
                                            bonusPoolCoins = bonusPool,
                                            platformFeePercent = feePct,
                                            practiceAllowed = practiceAllowed,
                                            rules = rules,
                                            bannerUrl = bannerUrl,
                                            featured = featured
                                        )
                                    },
                                    onSetTournamentStatus = { tourney, status ->
                                        viewModel.adminSetTournamentStatus(account.oyaId, tourney, status)
                                    },
                                    onToggleTournamentFeatured = { tourney, featured ->
                                        viewModel.adminToggleTournamentFeatured(account.oyaId, tourney, featured)
                                    },
                                    onEndAndSettleTournament = { tourney, payPrizes ->
                                        viewModel.adminEndAndSettleTournament(account.oyaId, tourney, payPrizes)
                                    },
                                    onCancelTournament = { tourney ->
                                        viewModel.adminCancelTournament(account.oyaId, tourney)
                                    },
                                    onDeleteTournament = { tourney ->
                                        viewModel.adminDeleteTournament(account.oyaId, tourney)
                                    },
                                    onSuspendUser = { target, suspended ->
                                        viewModel.adminSetUserSuspended(account.oyaId, target, suspended)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(OyaRoutes.PRIVACY) {
                                PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                            }

                            composable(OyaRoutes.TERMS) {
                                TermsOfServiceScreen(onBack = { navController.popBackStack() })
                            }

                            composable(OyaRoutes.MATCH) { entry ->
                                val matchId = entry.arguments?.getString("matchId").orEmpty()
                                MatchFlowScreen(
                                    matchId = matchId,
                                    account = account,
                                    viewModel = viewModel,
                                    onExitToCompete = { navController.popBackStack() },
                                    onOpenRematch = { newMatchId ->
                                        navController.navigate(OyaRoutes.match(newMatchId)) {
                                            popUpTo(OyaRoutes.COMPETE)
                                        }
                                    }
                                )
                            }

                            composable(OyaRoutes.PRACTICE) { entry ->
                                val gameId = entry.arguments?.getString("gameId").orEmpty()
                                PracticeFlowScreen(
                                    gameId = gameId,
                                    account = account,
                                    appConfig = appConfig,
                                    viewModel = viewModel,
                                    onExitToGames = { navController.popBackStack() },
                                    onGoToCompete = {
                                        navController.navigate(OyaRoutes.COMPETE) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                )
                            }

                            composable(OyaRoutes.GAME_HUB) { entry ->
                                val gameId = entry.arguments?.getString("gameId").orEmpty()
                                GameHubScreen(
                                    gameId = gameId,
                                    account = account,
                                    appConfig = appConfig,
                                    publicPlayersState = publicPlayersState,
                                    waitingMatchesState = waitingMatchesState,
                                    scoreboardState = scoreboardState,
                                    isSubmitting = isSubmitting,
                                    onBack = { navController.popBackStack() },
                                    onNavigateToRewards = {
                                        navController.navigate(OyaRoutes.REWARDS) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onStartPractice = { id ->
                                        navController.navigate(OyaRoutes.practice(id))
                                    },
                                    onCreateQuickMatch = { id, name, stakeTier ->
                                        viewModel.createQuickMatch(
                                            creator = account,
                                            gameId = id,
                                            gameName = name,
                                            durationSec = OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
                                            stakeTier = stakeTier
                                        ) { matchId ->
                                            navController.navigate(OyaRoutes.match(matchId))
                                        }
                                    },
                                    onChallengeFriend = { friendOyaId, id, name, stakeTier ->
                                        viewModel.challengeFriendByOyaId(
                                            friendOyaId = friendOyaId,
                                            creator = account,
                                            gameId = id,
                                            gameName = name,
                                            durationSec = OyaCatalog.DEFAULT_MATCH_DURATION_SEC.toLong(),
                                            stakeTier = stakeTier
                                        ) { matchId ->
                                            navController.navigate(OyaRoutes.match(matchId))
                                        }
                                    },
                                    onJoinWaitingMatch = { match ->
                                        viewModel.joinWaitingMatch(match, account) { matchId ->
                                            navController.navigate(OyaRoutes.match(matchId))
                                        }
                                    }
                                )
                            }
                        }
                                }

                                OyaLiveAlertBanner(
                                    alert = activeLiveAlert,
                                    onAction = { alert ->
                                        activeLiveAlert = null
                                        val targetId = alert.targetMatchId
                                        if (!targetId.isNullOrBlank()) {
                                            navController.navigate(OyaRoutes.match(targetId)) {
                                                launchSingleTop = true
                                            }
                                        } else {
                                            navController.navigate(OyaRoutes.HOME) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    onDismiss = { activeLiveAlert = null },
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .windowInsetsPadding(WindowInsets.statusBars)
                                )
                            }
                        }
                    }
                }

                if (showChrome && pendingUpdatePrompt != null) {
                    OyaUpdateDialog(
                        prompt = pendingUpdatePrompt,
                        onApplyLiveUpdate = { appliedRev ->
                            OyaUpdatePrefs.setLastAppliedRevision(context, appliedRev)
                            lastAppliedRevision = appliedRev
                            forceShowUpdate = false
                            if (pendingUpdatePrompt is OyaUpdatePrompt.NewVersionUpdate) {
                                OyaUpdatePrefs.setLastDismissedVersionCode(context, pendingUpdatePrompt.versionCode)
                                lastDismissedVersionCode = pendingUpdatePrompt.versionCode
                            }
                            scope.launch {
                                snackbarHostState.showSnackbar("Update applied! Oya Play is synced with the latest content.")
                            }
                        },
                        onDismissLater = { prompt ->
                            forceShowUpdate = false
                            if (prompt is OyaUpdatePrompt.NewVersionUpdate) {
                                OyaUpdatePrefs.setLastDismissedVersionCode(context, prompt.versionCode)
                                lastDismissedVersionCode = prompt.versionCode
                            } else {
                                OyaUpdatePrefs.setLastAppliedRevision(context, prompt.revision)
                                lastAppliedRevision = prompt.revision
                            }
                        }
                    )
                }
            }
        }
    }
}
