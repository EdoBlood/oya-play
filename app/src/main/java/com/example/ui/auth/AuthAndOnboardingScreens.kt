package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.model.OyaCatalog
import com.example.ui.components.AfroPatternBackground
import com.example.ui.components.AsyncDrawableImage
import com.example.ui.components.AvatarBadge
import com.example.ui.components.OyaDrawableCache
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import com.example.viewmodel.OyaIdAvailability
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object OyaSessionPrefs {
    private const val PREFS = "oya_session_prefs"
    private const val KEY_REMEMBER_LOGIN = "remember_login"
    private const val KEY_ONBOARDING_DONE = "onboarding_done"
    private const val KEY_EXPLICIT_SIGNOUT = "explicit_signout"
    private const val KEY_HAS_SIGNED_IN = "has_signed_in_before"
    private const val KEY_LAST_ACTIVE_MS = "last_active_at_ms"
    const val IDLE_EXPIRY_MS = 30L * 24L * 60L * 60L * 1000L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isRememberLoginEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_REMEMBER_LOGIN, true)

    fun setRememberLoginEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_REMEMBER_LOGIN, enabled).apply()
    }

    fun hasCompletedOnboarding(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONBOARDING_DONE, false)

    fun setCompletedOnboarding(context: Context) {
        prefs(context).edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
    }

    fun wasExplicitSignOut(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EXPLICIT_SIGNOUT, false)

    fun hasSignedInBefore(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HAS_SIGNED_IN, false)

    fun touchSessionActivity(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_ACTIVE_MS, nowMillis).apply()
    }

    fun isSessionExpiredByIdle(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val lastActive = prefs(context).getLong(KEY_LAST_ACTIVE_MS, 0L)
        return lastActive > 0L && (nowMillis - lastActive) > IDLE_EXPIRY_MS
    }

    fun shouldAutoRestoreSession(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean =
        isRememberLoginEnabled(context) &&
            !wasExplicitSignOut(context) &&
            hasSignedInBefore(context) &&
            !isSessionExpiredByIdle(context, nowMillis)

    fun markSignedIn(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putBoolean(KEY_EXPLICIT_SIGNOUT, false)
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .putBoolean(KEY_HAS_SIGNED_IN, true)
            .putLong(KEY_LAST_ACTIVE_MS, nowMillis)
            .apply()
    }

    fun markExplicitSignOut(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_EXPLICIT_SIGNOUT, true)
            .remove(KEY_LAST_ACTIVE_MS)
            .apply()
    }
}

internal tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (OyaSessionPrefs.isSessionExpiredByIdle(context)) {
        Firebase.auth.signOut()
        OyaSessionPrefs.markExplicitSignOut(context)
        onUnauthenticated()
        return
    }
    if (Firebase.auth.currentUser != null) {
        OyaSessionPrefs.markSignedIn(context)
        onAuthSuccess()
        return
    }
    if (!OyaSessionPrefs.isRememberLoginEnabled(context) || OyaSessionPrefs.wasExplicitSignOut(context)) {
        onUnauthenticated()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }

    suspend fun tryGoogleId(filterAuthorized: Boolean): Boolean {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterAuthorized)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            OyaSessionPrefs.markSignedIn(context)
            return true
        }
        return false
    }

    scope.launch {
        try {
            val signedIn = try {
                tryGoogleId(filterAuthorized = true)
            } catch (_: NoCredentialException) {
                if (OyaSessionPrefs.hasSignedInBefore(context)) {
                    tryGoogleId(filterAuthorized = false)
                } else {
                    false
                }
            }
            if (signedIn) {
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("Auth", "Auto sign-in skipped: ${e.message}")
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    rememberLogin: Boolean,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                OyaSessionPrefs.setRememberLoginEnabled(context, rememberLogin)
                OyaSessionPrefs.markSignedIn(context)
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOutUser(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    OyaSessionPrefs.markExplicitSignOut(context)
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val accents = LocalOyaColors.current
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        withFrameNanos { }
        launch {
            OyaDrawableCache.loadOrGet(context, R.drawable.oya_hero_arena_1797523140732)
            OyaDrawableCache.loadOrGet(context, R.drawable.oya_onboarding_art_1797523141675)
        }
        delay(200L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("oya_splash_landing"),
        contentAlignment = Alignment.Center
    ) {
        AfroPatternBackground(modifier = Modifier.fillMaxSize())
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(
                        Brush.radialGradient(
                            listOf(
                                accents.lime.copy(alpha = 0.30f),
                                accents.orange.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(Brush.linearGradient(listOf(accents.lime, accents.orange)))
                        .border(1.5.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(26.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Oya Play emblem",
                        tint = OyaBackground,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "OYA PLAY",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = OyaCatalog.TAGLINE,
                style = MaterialTheme.typography.labelLarge,
                color = accents.lime,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = OyaCatalog.BOT_HANDLE,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private enum class AuthTab {
    SIGN_IN,
    SIGN_UP
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onPasscodeVerified: () -> Unit = {}
) {
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val savedQuickProfile = remember(context) { OyaPasscodeStore.getSavedQuickProfile(context) }
    var usePasscodeGate by remember { mutableStateOf(false) }
    var selectedTab by remember {
        mutableStateOf(
            if (OyaSessionPrefs.hasSignedInBefore(context)) AuthTab.SIGN_IN else AuthTab.SIGN_UP
        )
    }
    var rememberLogin by remember { mutableStateOf(OyaSessionPrefs.isRememberLoginEnabled(context)) }
    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSavedSession by remember {
        mutableStateOf(OyaSessionPrefs.shouldAutoRestoreSession(context))
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        delay(250L)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingSavedSession = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingSavedSession = false
            },
            scope = scope
        )
    }

    if (usePasscodeGate && savedQuickProfile != null) {
        PasscodeUnlockScreen(
            oyaId = savedQuickProfile.oyaId,
            avatarId = savedQuickProfile.avatarId,
            displayName = savedQuickProfile.displayName,
            isLoading = isLoading,
            externalError = errorMessage,
            onVerifyPasscode = { pin ->
                OyaPasscodeStore.verifyPasscode(context, savedQuickProfile.userId, pin)
            },
            onUnlockSuccess = {
                errorMessage = null
                isLoading = true
                onPasscodeVerified()
                OyaSessionPrefs.setRememberLoginEnabled(context, true)
                OyaSessionPrefs.markSignedIn(context)
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        isLoading = false
                        onAuthSuccess()
                    },
                    onUnauthenticated = {
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            rememberLogin = true,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                                errorMessage = "Google confirmation needed. Tap below to continue."
                            }
                        )
                    },
                    scope = scope
                )
            },
            onUseGoogleOrReset = {
                errorMessage = null
                usePasscodeGate = false
            }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
    ) {
        AfroPatternBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Full-bleed crossfading esports hero stage (bleeds under status bar)
            WelcomeHeroStage(isSignUp = selectedTab == AuthTab.SIGN_UP)

            Spacer(modifier = Modifier.height(4.dp))

            // 2. Live scrollable showcase of playable 1v1 games + daily rewards
            WelcomeGameShowcaseStrip()

            Spacer(modifier = Modifier.height(16.dp))

            // 3. Responsive centered frosted login sheet/card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = OyaCard.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(26.dp),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    accents.lime.copy(alpha = 0.35f),
                                    accents.border,
                                    accents.purple.copy(alpha = 0.3f)
                                )
                            ),
                            shape = RoundedCornerShape(26.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Segmented Sign Up / Log In Switcher
                        Surface(
                            color = OyaBackground.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, accents.border, RoundedCornerShape(999.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    AuthTab.SIGN_UP to "New Player",
                                    AuthTab.SIGN_IN to "Sign In"
                                ).forEach { (tab, label) ->
                                    val selected = selectedTab == tab
                                    Surface(
                                        color = if (selected) accents.purple else Color.Transparent,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                selectedTab = tab
                                                errorMessage = null
                                            }
                                            .testTag("auth_tab_${tab.name.lowercase()}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (selectedTab == AuthTab.SIGN_UP) {
                                    "Create your player pass in seconds"
                                } else {
                                    "Jump straight back into your arena"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (selectedTab == AuthTab.SIGN_UP) {
                                    "Verify once with Google, then claim your @oyaId handle and avatar."
                                } else {
                                    "Restore your matches, streak rewards, and leaderboard rank."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (isCheckingSavedSession && !isLoading) {
                            Surface(
                                color = accents.lime.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, accents.lime.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = accents.lime,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Restoring your OYA session...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accents.lime
                                    )
                                }
                            }
                        }

                        // Signature Primary Google CTA
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isLoading) {
                                        Brush.horizontalGradient(listOf(accents.lime.copy(alpha = 0.7f), accents.lime.copy(alpha = 0.7f)))
                                    } else {
                                        Brush.horizontalGradient(listOf(accents.lime, Color(0xFFD6FF38), accents.gold))
                                    }
                                )
                                .clickable(enabled = !isLoading) {
                                    errorMessage = null
                                    isLoading = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        rememberLogin = rememberLogin,
                                        onAuthSuccess = {
                                            isLoading = false
                                            OyaSessionPrefs.setCompletedOnboarding(context)
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = {
                                            isLoading = false
                                            errorMessage = "Google Sign-In was cancelled. Tap to try again."
                                        }
                                    )
                                }
                                .testTag("google_sign_in_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = OyaBackground,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "CONNECTING...",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = OyaBackground
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    GoogleBrandGlyph()
                                    Text(
                                        text = if (selectedTab == AuthTab.SIGN_UP) {
                                            "GET STARTED WITH GOOGLE"
                                        } else {
                                            "CONTINUE WITH GOOGLE"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = OyaBackground
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = OyaBackground,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // Saved Passcode Quick Unlock Card Button
                        if (savedQuickProfile != null) {
                            Surface(
                                color = OyaCardElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, accents.lime.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        errorMessage = null
                                        usePasscodeGate = true
                                    }
                                    .testTag("open_quick_passcode_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarBadge(avatarId = savedQuickProfile.avatarId, size = 34.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Quick Unlock with Passcode",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = accents.lime
                                        )
                                        Text(
                                            text = "@${savedQuickProfile.oyaId}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.LockOpen,
                                        contentDescription = "Unlock with passcode",
                                        tint = accents.lime,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // Slim integrated 30-day session toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(OyaBackground.copy(alpha = 0.55f))
                                .border(1.dp, accents.border.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (rememberLogin) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Stay signed in · 30 days",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Auto-restores until idle for 30 days",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = rememberLogin,
                                onCheckedChange = {
                                    rememberLogin = it
                                    OyaSessionPrefs.setRememberLoginEnabled(context, it)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OyaBackground,
                                    checkedTrackColor = accents.lime,
                                    uncheckedBorderColor = accents.border
                                )
                            )
                        }

                        if (errorMessage != null) {
                            Surface(
                                color = accents.coral.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, accents.coral.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = accents.coral,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = errorMessage ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = accents.coral
                                    )
                                }
                            }
                        }
                    }
                }

                // Community promise + legal footer
                Text(
                    text = "Free to play  •  No entry fees  •  No cash out",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onOpenPrivacy, modifier = Modifier.testTag("auth_privacy_button")) {
                        Text(
                            "Privacy Policy",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onOpenTerms, modifier = Modifier.testTag("auth_terms_button")) {
                        Text(
                            "Terms of Service",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CreateOyaIdScreen(
    suggestedName: String,
    availability: OyaIdAvailability,
    isSubmitting: Boolean,
    errorBanner: String?,
    onCheckAvailability: (String) -> Unit,
    onSubmit: (oyaId: String, displayName: String, avatarId: String) -> Unit,
    onSignOut: () -> Unit
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    var oyaIdInput by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf(suggestedName.take(50)) }
    var selectedAvatar by remember { mutableStateOf(OyaCatalog.avatars.first().id) }

    val canSubmit = !isSubmitting &&
        OyaCatalog.isValidOyaId(oyaIdInput.trim()) &&
        availability is OyaIdAvailability.Available &&
        availability.oyaId.equals(oyaIdInput.trim(), ignoreCase = true)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        AfroPatternBackground(modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accents.lime.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(1.dp, accents.lime.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                ) {
                    Text(
                        text = "STEP 2 OF 2 • PLAYER CARD",
                        style = MaterialTheme.typography.labelSmall,
                        color = accents.lime,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                TextButton(onClick = onSignOut) {
                    Text("Switch Account", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Live Player Card Preview
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        Brush.linearGradient(listOf(accents.lime.copy(alpha = 0.55f), accents.orange.copy(alpha = 0.55f))),
                        RoundedCornerShape(22.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(listOf(Color(0xFF172033), OyaCard))
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarBadge(avatarId = selectedAvatar, size = 58.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName.trim().ifBlank { "New Challenger" },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1
                        )
                        Text(
                            text = "@${oyaIdInput.trim().ifBlank { "your_oyaid" }}",
                            style = MaterialTheme.typography.titleSmall,
                            color = accents.lime
                        )
                    }
                    Surface(
                        color = accents.purple.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "LVL 1",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE9D5FF),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Claim Your Arena Handle",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = oyaIdInput,
                        onValueChange = { next ->
                            val filtered = next.filter { it.isLetterOrDigit() || it == '_' }.take(20)
                            oyaIdInput = filtered
                            if (filtered.length >= 3) {
                                onCheckAvailability(filtered)
                            }
                        },
                        label = { Text("OYA ID") },
                        prefix = { Text("@", color = accents.lime) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accents.lime,
                            unfocusedBorderColor = accents.border,
                            focusedLabelColor = accents.lime
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("oya_id_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            when (availability) {
                                OyaIdAvailability.Idle -> Text(
                                    "3-20 chars: A-Z, 0-9, _",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OyaIdAvailability.Checking -> Text(
                                    "Checking availability...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accents.gold
                                )
                                is OyaIdAvailability.Available -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = accents.lime,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "@${availability.oyaId} is available!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = accents.lime
                                    )
                                }
                                is OyaIdAvailability.Unavailable -> Text(
                                    availability.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accents.coral
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { onCheckAvailability(oyaIdInput) },
                            modifier = Modifier.testTag("check_oya_id_button")
                        ) {
                            Text("Check", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(50) },
                        label = { Text("Display Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accents.lime,
                            unfocusedBorderColor = accents.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("display_name_input")
                    )
                }
            }

            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.border, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Choose Your Avatar",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OyaCatalog.avatars.forEach { preset ->
                            val selected = preset.id == selectedAvatar
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        width = if (selected) 1.5.dp else 0.dp,
                                        color = if (selected) accents.lime else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .background(if (selected) accents.lime.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedAvatar = preset.id
                                    }
                                    .padding(6.dp)
                                    .testTag("avatar_option_${preset.id}")
                            ) {
                                AvatarBadge(avatarId = preset.id, size = 44.dp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = preset.badgeCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (errorBanner != null) {
                Text(
                    text = errorBanner,
                    style = MaterialTheme.typography.bodySmall,
                    color = accents.coral
                )
            }

            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSubmit(oyaIdInput.trim(), displayName.trim().ifBlank { oyaIdInput.trim() }, selectedAvatar)
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.orange,
                    contentColor = OyaBackground
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("claim_oya_id_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = OyaBackground)
                } else {
                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ENTER OYA PLAY", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
