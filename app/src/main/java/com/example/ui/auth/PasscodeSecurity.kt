package com.example.ui.auth

import android.content.Context
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.AfroPatternBackground
import com.example.ui.components.AvatarBadge
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import kotlinx.coroutines.delay
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class QuickPasscodeProfile(
    val userId: String,
    val oyaId: String,
    val avatarId: String,
    val displayName: String
)

sealed interface PasscodeVerifyResult {
    data object Success : PasscodeVerifyResult
    data class Invalid(val attemptsRemaining: Int) : PasscodeVerifyResult
    data class LockedOut(val remainingSeconds: Long) : PasscodeVerifyResult
}

object OyaPasscodeStore {
    private const val PREFS = "oya_passcode_prefs"
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 15_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    const val PASSCODE_LENGTH = 4
    private const val MAX_FAILED_ATTEMPTS = 5
    private const val LOCKOUT_DURATION_MS = 30_000L

    private const val KEY_LAST_UID = "last_uid"
    private const val KEY_LAST_OYA_ID = "last_oya_id"
    private const val KEY_LAST_AVATAR_ID = "last_avatar_id"
    private const val KEY_LAST_DISPLAY_NAME = "last_display_name"

    private fun hashKey(uid: String) = "pin_hash_$uid"
    private const val KEY_SKIPPED_PROMPT_PREFIX = "pin_skipped_"
    private fun skippedKey(uid: String) = "$KEY_SKIPPED_PROMPT_PREFIX$uid"
    private fun saltKey(uid: String) = "pin_salt_$uid"
    private fun failsKey(uid: String) = "pin_fails_$uid"
    private fun lockUntilKey(uid: String) = "pin_lock_until_$uid"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isValidPasscode(passcode: String): Boolean =
        passcode.length == PASSCODE_LENGTH && passcode.all { it.isDigit() }

    fun hasPasscode(context: Context, uid: String): Boolean {
        if (uid.isBlank()) return false
        val p = prefs(context)
        return !p.getString(hashKey(uid), null).isNullOrBlank() &&
            !p.getString(saltKey(uid), null).isNullOrBlank()
    }

    fun hasSkippedSetupPrompt(context: Context, uid: String): Boolean {
        if (uid.isBlank()) return false
        return prefs(context).getBoolean(skippedKey(uid), false)
    }

    fun markSkippedSetupPrompt(context: Context, uid: String, skipped: Boolean = true) {
        if (uid.isBlank()) return
        prefs(context).edit().putBoolean(skippedKey(uid), skipped).apply()
    }

    fun getSavedQuickProfile(context: Context): QuickPasscodeProfile? {
        val p = prefs(context)
        val uid = p.getString(KEY_LAST_UID, null)?.takeIf { it.isNotBlank() } ?: return null
        if (!hasPasscode(context, uid)) return null
        val oyaId = p.getString(KEY_LAST_OYA_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val avatarId = p.getString(KEY_LAST_AVATAR_ID, "avatar_lion") ?: "avatar_lion"
        val displayName = p.getString(KEY_LAST_DISPLAY_NAME, oyaId) ?: oyaId
        return QuickPasscodeProfile(
            userId = uid,
            oyaId = oyaId,
            avatarId = avatarId,
            displayName = displayName
        )
    }

    fun updateSavedProfileMetadata(
        context: Context,
        uid: String,
        oyaId: String,
        avatarId: String,
        displayName: String
    ) {
        if (uid.isBlank() || !hasPasscode(context, uid)) return
        prefs(context).edit()
            .putString(KEY_LAST_UID, uid)
            .putString(KEY_LAST_OYA_ID, oyaId)
            .putString(KEY_LAST_AVATAR_ID, avatarId)
            .putString(KEY_LAST_DISPLAY_NAME, displayName)
            .apply()
    }

    fun savePasscode(
        context: Context,
        uid: String,
        oyaId: String,
        avatarId: String,
        displayName: String,
        passcode: String
    ): Boolean {
        if (uid.isBlank() || !isValidPasscode(passcode)) return false
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = pbkdf2(passcode, salt)

        prefs(context).edit()
            .putString(saltKey(uid), Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(hashKey(uid), Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt(failsKey(uid), 0)
            .putLong(lockUntilKey(uid), 0L)
            .putBoolean(skippedKey(uid), false)
            .putString(KEY_LAST_UID, uid)
            .putString(KEY_LAST_OYA_ID, oyaId)
            .putString(KEY_LAST_AVATAR_ID, avatarId)
            .putString(KEY_LAST_DISPLAY_NAME, displayName)
            .apply()
        return true
    }

    fun verifyPasscode(
        context: Context,
        uid: String,
        passcode: String,
        nowMillis: Long = System.currentTimeMillis()
    ): PasscodeVerifyResult {
        if (uid.isBlank() || !hasPasscode(context, uid)) {
            return PasscodeVerifyResult.Invalid(0)
        }
        val p = prefs(context)
        val lockUntil = p.getLong(lockUntilKey(uid), 0L)
        if (nowMillis < lockUntil) {
            val remainingSec = ((lockUntil - nowMillis) + 999L) / 1000L
            return PasscodeVerifyResult.LockedOut(remainingSec)
        }
        if (!isValidPasscode(passcode)) {
            return PasscodeVerifyResult.Invalid(MAX_FAILED_ATTEMPTS)
        }

        val saltStr = p.getString(saltKey(uid), null) ?: return PasscodeVerifyResult.Invalid(0)
        val hashStr = p.getString(hashKey(uid), null) ?: return PasscodeVerifyResult.Invalid(0)
        val salt = Base64.decode(saltStr, Base64.NO_WRAP)
        val expectedHash = Base64.decode(hashStr, Base64.NO_WRAP)
        val candidateHash = pbkdf2(passcode, salt)

        return if (MessageDigest.isEqual(expectedHash, candidateHash)) {
            p.edit()
                .putInt(failsKey(uid), 0)
                .putLong(lockUntilKey(uid), 0L)
                .apply()
            PasscodeVerifyResult.Success
        } else {
            val nextFails = p.getInt(failsKey(uid), 0) + 1
            if (nextFails >= MAX_FAILED_ATTEMPTS) {
                val until = nowMillis + LOCKOUT_DURATION_MS
                p.edit()
                    .putInt(failsKey(uid), 0)
                    .putLong(lockUntilKey(uid), until)
                    .apply()
                PasscodeVerifyResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
            } else {
                p.edit().putInt(failsKey(uid), nextFails).apply()
                PasscodeVerifyResult.Invalid(MAX_FAILED_ATTEMPTS - nextFails)
            }
        }
    }

    fun clearPasscode(context: Context, uid: String) {
        if (uid.isBlank()) return
        val p = prefs(context)
        val editor = p.edit()
            .remove(hashKey(uid))
            .remove(saltKey(uid))
            .remove(failsKey(uid))
            .remove(lockUntilKey(uid))
        if (p.getString(KEY_LAST_UID, null) == uid) {
            editor.remove(KEY_LAST_UID)
                .remove(KEY_LAST_OYA_ID)
                .remove(KEY_LAST_AVATAR_ID)
                .remove(KEY_LAST_DISPLAY_NAME)
        }
        editor.apply()
    }

    private fun pbkdf2(passcode: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passcode.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

@Composable
fun PasscodeSetupScreen(
    oyaId: String,
    avatarId: String,
    isUpdatingExisting: Boolean = false,
    onSavePasscode: (String) -> Unit,
    onSkipOrCancel: () -> Unit
) {
    if (isUpdatingExisting) {
        BackHandler(onBack = onSkipOrCancel)
    }
    val accents = LocalOyaColors.current
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isConfirmStep by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var savedSuccess by remember { mutableStateOf(false) }

    val activePin = if (isConfirmStep) confirmPin else firstPin

    LaunchedEffect(savedSuccess) {
        if (savedSuccess) {
            delay(220L)
            onSavePasscode(firstPin)
        }
    }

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
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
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
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = accents.lime, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("QUICK PASSCODE", style = MaterialTheme.typography.labelSmall, color = accents.lime)
                    }
                }
                TextButton(
                    onClick = onSkipOrCancel,
                    modifier = Modifier.testTag("passcode_setup_skip_button")
                ) {
                    Text(
                        text = if (isUpdatingExisting) "Cancel" else "Skip for now",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 12.dp)
            ) {
                AvatarBadge(avatarId = avatarId, size = 60.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "@$oyaId",
                    style = MaterialTheme.typography.titleMedium,
                    color = accents.lime
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = when {
                        savedSuccess -> "Passcode Saved!"
                        isConfirmStep -> "Confirm Your 4-Digit Passcode"
                        isUpdatingExisting -> "Set New 4-Digit Passcode"
                        else -> "Create Quick Login Passcode"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        isConfirmStep -> "Re-enter the same 4 digits to lock in instant access on this phone."
                        else -> "Use your 4-digit passcode to jump straight into OYA PLAY next time without re-entering credentials."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))
                PasscodeDotsRow(
                    enteredCount = activePin.length,
                    isError = errorMessage != null,
                    isSuccess = savedSuccess
                )

                Spacer(modifier = Modifier.height(14.dp))
                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = accents.coral,
                        textAlign = TextAlign.Center
                    )
                } else if (savedSuccess) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accents.lime, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Quick login enabled", style = MaterialTheme.typography.bodySmall, color = accents.lime)
                    }
                } else {
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PasscodeKeypad(
                    enabled = !savedSuccess,
                    onDigit = { digit ->
                        errorMessage = null
                        if (!isConfirmStep) {
                            if (firstPin.length < OyaPasscodeStore.PASSCODE_LENGTH) {
                                firstPin += digit
                                if (firstPin.length == OyaPasscodeStore.PASSCODE_LENGTH) {
                                    isConfirmStep = true
                                }
                            }
                        } else {
                            if (confirmPin.length < OyaPasscodeStore.PASSCODE_LENGTH) {
                                confirmPin += digit
                                if (confirmPin.length == OyaPasscodeStore.PASSCODE_LENGTH) {
                                    if (confirmPin == firstPin) {
                                        savedSuccess = true
                                    } else {
                                        errorMessage = "Passcodes didn't match. Enter your new 4-digit code again."
                                        firstPin = ""
                                        confirmPin = ""
                                        isConfirmStep = false
                                    }
                                }
                            }
                        }
                    },
                    onBackspace = {
                        errorMessage = null
                        if (isConfirmStep) {
                            if (confirmPin.isNotEmpty()) {
                                confirmPin = confirmPin.dropLast(1)
                            } else {
                                isConfirmStep = false
                            }
                        } else if (firstPin.isNotEmpty()) {
                            firstPin = firstPin.dropLast(1)
                        }
                    },
                    onClear = {
                        errorMessage = null
                        firstPin = ""
                        confirmPin = ""
                        isConfirmStep = false
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun PasscodeUnlockScreen(
    oyaId: String,
    avatarId: String,
    displayName: String,
    isLoading: Boolean = false,
    externalError: String? = null,
    onVerifyPasscode: (String) -> PasscodeVerifyResult,
    onUnlockSuccess: () -> Unit,
    onUseGoogleOrReset: () -> Unit
) {
    val accents = LocalOyaColors.current
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutSeconds by remember { mutableIntStateOf(0) }
    var unlocked by remember { mutableStateOf(false) }

    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0) {
            delay(1000L)
            lockoutSeconds -= 1
            if (lockoutSeconds == 0) {
                errorMessage = null
            }
        }
    }

    LaunchedEffect(unlocked) {
        if (unlocked) {
            delay(150L)
            onUnlockSuccess()
        }
    }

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
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "OYA PLAY",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Surface(
                    color = accents.purple.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(1.dp, accents.purple.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFFD8B4FE), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("QUICK LOGIN", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD8B4FE))
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 12.dp)
            ) {
                AvatarBadge(avatarId = avatarId, size = 68.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Welcome back, $displayName",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "@$oyaId",
                    style = MaterialTheme.typography.titleSmall,
                    color = accents.lime
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Enter your 4-digit passcode to enter the arena",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))
                PasscodeDotsRow(
                    enteredCount = enteredPin.length,
                    isError = errorMessage != null || externalError != null,
                    isSuccess = unlocked
                )
                Spacer(modifier = Modifier.height(14.dp))

                when {
                    isLoading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = accents.lime, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Signing you in...", style = MaterialTheme.typography.bodySmall, color = accents.lime)
                        }
                    }
                    lockoutSeconds > 0 -> {
                        Text(
                            text = "Too many attempts. Try again in ${lockoutSeconds}s or use Google Sign-In.",
                            style = MaterialTheme.typography.bodySmall,
                            color = accents.coral,
                            textAlign = TextAlign.Center
                        )
                    }
                    externalError != null -> {
                        Text(
                            text = externalError,
                            style = MaterialTheme.typography.bodySmall,
                            color = accents.coral,
                            textAlign = TextAlign.Center
                        )
                    }
                    errorMessage != null -> {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = accents.coral,
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> Spacer(modifier = Modifier.height(18.dp))
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PasscodeKeypad(
                    enabled = !isLoading && !unlocked && lockoutSeconds == 0,
                    onDigit = { digit ->
                        errorMessage = null
                        if (enteredPin.length < OyaPasscodeStore.PASSCODE_LENGTH) {
                            enteredPin += digit
                            if (enteredPin.length == OyaPasscodeStore.PASSCODE_LENGTH) {
                                when (val result = onVerifyPasscode(enteredPin)) {
                                    PasscodeVerifyResult.Success -> {
                                        unlocked = true
                                    }
                                    is PasscodeVerifyResult.Invalid -> {
                                        enteredPin = ""
                                        errorMessage = "Incorrect passcode (${result.attemptsRemaining} tries left)"
                                    }
                                    is PasscodeVerifyResult.LockedOut -> {
                                        enteredPin = ""
                                        lockoutSeconds = result.remainingSeconds.toInt().coerceAtLeast(1)
                                    }
                                }
                            }
                        }
                    },
                    onBackspace = {
                        errorMessage = null
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                        }
                    },
                    onClear = {
                        errorMessage = null
                        enteredPin = ""
                    }
                )

                OutlinedButton(
                    onClick = onUseGoogleOrReset,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("passcode_use_google_button")
                ) {
                    Text(
                        text = "Forgot Passcode or Switch Google Account",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun PasscodeDotsRow(
    enteredCount: Int,
    isError: Boolean,
    isSuccess: Boolean
) {
    val accents = LocalOyaColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(OyaPasscodeStore.PASSCODE_LENGTH) { index ->
            val filled = index < enteredCount
            val dotColor by animateColorAsState(
                targetValue = when {
                    isSuccess -> accents.lime
                    isError -> accents.coral
                    filled -> accents.lime
                    else -> OyaCardElevated
                },
                label = "pinDot"
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(
                        width = 1.5.dp,
                        color = when {
                            isError -> accents.coral
                            filled || isSuccess -> accents.lime
                            else -> accents.border
                        },
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun PasscodeKeypad(
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("CLR", "0", "DEL")
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { rowKeys ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowKeys.forEach { keyLabel ->
                    PasscodeKeyButton(
                        label = keyLabel,
                        enabled = enabled,
                        onClick = {
                            when (keyLabel) {
                                "CLR" -> onClear()
                                "DEL" -> onBackspace()
                                else -> onDigit(keyLabel.first())
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PasscodeKeyButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    val isAction = label == "CLR" || label == "DEL"

    Surface(
        color = if (isAction) OyaCard else OyaCardElevated,
        shape = CircleShape,
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .border(
                width = 1.dp,
                color = if (isAction) accents.border else accents.purple.copy(alpha = 0.35f),
                shape = CircleShape
            )
            .clickable(enabled = enabled) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag("passcode_key_$label")
    ) {
        Box(contentAlignment = Alignment.Center) {
            when (label) {
                "DEL" -> Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "Delete digit",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                "CLR" -> Text(
                    text = "CLR",
                    style = MaterialTheme.typography.labelLarge,
                    color = accents.gold
                )
                else -> Text(
                    text = label,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}
