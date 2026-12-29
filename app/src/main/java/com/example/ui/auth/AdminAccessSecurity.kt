package com.example.ui.auth

import android.util.Base64
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AdminEmailRecord
import com.example.model.AdminPasscodeRecord
import com.example.model.OyaCatalog
import com.example.ui.components.OyaErrorCard
import com.example.ui.components.OyaLoadingCard
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import com.example.model.UiState
import kotlinx.coroutines.delay
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class AdminPasscodeHash(
    val saltBase64: String,
    val hashBase64: String,
    val iterations: Int
)

/**
 * Shared PBKDF2-HMAC-SHA256 helper compatible with Web Crypto SubtleCrypto in admin-web.
 * Passcodes are never stored or compared as plaintext in Firestore.
 */
object AdminPasscodeCrypto {
    const val PASSCODE_LENGTH = 6
    const val DEFAULT_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val ALGO = "PBKDF2WithHmacSHA256"

    fun isValidFormat(passcode: String): Boolean =
        passcode.length == PASSCODE_LENGTH && passcode.all { it.isDigit() }

    fun hashPasscode(passcode: String, iterations: Int = DEFAULT_ITERATIONS): AdminPasscodeHash {
        require(isValidFormat(passcode)) { "Admin passcode must be exactly $PASSCODE_LENGTH digits." }
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val derived = derive(passcode, salt, iterations)
        return AdminPasscodeHash(
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            hashBase64 = Base64.encodeToString(derived, Base64.NO_WRAP),
            iterations = iterations
        )
    }

    fun verify(passcode: String, record: AdminPasscodeRecord): Boolean {
        if (!isValidFormat(passcode)) return false
        if (record.saltBase64.isBlank() || record.hashBase64.isBlank()) return false
        return try {
            val salt = Base64.decode(record.saltBase64, Base64.NO_WRAP)
            val expected = Base64.decode(record.hashBase64, Base64.NO_WRAP)
            val iterations = record.iterations.coerceIn(50_000, 300_000)
            val candidate = derive(passcode, salt, iterations)
            MessageDigest.isEqual(expected, candidate)
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(passcode: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passcode.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

private const val MAX_ATTEMPTS = 5
private const val LOCKOUT_MS = 60_000L

@Composable
fun AdminPasscodeGateScreen(
    verifiedEmail: String,
    passcodeState: UiState<AdminPasscodeRecord?>,
    onRetryFetch: () -> Unit,
    onSetupPasscode: (AdminPasscodeHash) -> Unit,
    onUnlocked: () -> Unit
) {
    val accents = LocalOyaColors.current
    when (passcodeState) {
        is UiState.Loading -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = accents.lime)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Checking admin security lock...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return
        }

        is UiState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                OyaErrorCard(passcodeState.message)
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onRetryFetch,
                    colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground)
                ) {
                    Text("Retry")
                }
            }
            return
        }

        is UiState.Success -> {
            val savedRecord = passcodeState.data
            if (savedRecord == null || savedRecord.hashBase64.isBlank()) {
                AdminPasscodeSetupView(
                    verifiedEmail = verifiedEmail,
                    onSaveHash = { hash ->
                        onSetupPasscode(hash)
                        onUnlocked()
                    }
                )
            } else {
                AdminPasscodeVerifyView(
                    verifiedEmail = verifiedEmail,
                    record = savedRecord,
                    onUnlocked = onUnlocked
                )
            }
        }
    }
}

@Composable
private fun AdminPasscodeSetupView(
    verifiedEmail: String,
    onSaveHash: (AdminPasscodeHash) -> Unit
) {
    val accents = LocalOyaColors.current
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var savedDone by remember { mutableStateOf(false) }

    val activePin = if (confirming) confirmPin else firstPin

    LaunchedEffect(savedDone) {
        if (savedDone) {
            delay(200L)
            onSaveHash(AdminPasscodeCrypto.hashPasscode(firstPin))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                color = accents.lime.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = accents.lime, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("FIRST-TIME ADMIN SETUP", style = MaterialTheme.typography.labelSmall, color = accents.lime)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (confirming) "Confirm 6-Digit Passcode" else "Set 6-Digit Admin Passcode",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Verified account: $verifiedEmail\nEnter your 6-digit passcode (stored securely as a salted hash in Firestore).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(22.dp))
            AdminPinDots(count = activePin.length, isError = errorMsg != null, isSuccess = savedDone)
            Spacer(modifier = Modifier.height(12.dp))
            when {
                savedDone -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accents.lime, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Passcode saved securely", color = accents.lime, style = MaterialTheme.typography.bodySmall)
                    }
                }
                errorMsg != null -> {
                    Text(errorMsg.orEmpty(), color = accents.coral, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
                else -> Spacer(modifier = Modifier.height(18.dp))
            }
        }

        AdminPinKeypad(
            enabled = !savedDone,
            onDigit = { digit ->
                errorMsg = null
                if (!confirming) {
                    if (firstPin.length < AdminPasscodeCrypto.PASSCODE_LENGTH) {
                        firstPin += digit
                        if (firstPin.length == AdminPasscodeCrypto.PASSCODE_LENGTH) {
                            confirming = true
                        }
                    }
                } else {
                    if (confirmPin.length < AdminPasscodeCrypto.PASSCODE_LENGTH) {
                        confirmPin += digit
                        if (confirmPin.length == AdminPasscodeCrypto.PASSCODE_LENGTH) {
                            if (confirmPin == firstPin) {
                                savedDone = true
                            } else {
                                errorMsg = "Passcodes did not match. Enter again."
                                firstPin = ""
                                confirmPin = ""
                                confirming = false
                            }
                        }
                    }
                }
            },
            onBackspace = {
                errorMsg = null
                if (confirming) {
                    if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1) else confirming = false
                } else if (firstPin.isNotEmpty()) {
                    firstPin = firstPin.dropLast(1)
                }
            },
            onClear = {
                errorMsg = null
                firstPin = ""
                confirmPin = ""
                confirming = false
            }
        )
    }
}

@Composable
private fun AdminPasscodeVerifyView(
    verifiedEmail: String,
    record: AdminPasscodeRecord,
    onUnlocked: () -> Unit
) {
    val accents = LocalOyaColors.current
    var enteredPin by remember { mutableStateOf("") }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockUntilMs by remember { mutableLongStateOf(0L) }
    var lockoutRemainingSec by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var unlocked by remember { mutableStateOf(false) }

    LaunchedEffect(lockUntilMs) {
        while (lockUntilMs > System.currentTimeMillis()) {
            lockoutRemainingSec = (((lockUntilMs - System.currentTimeMillis()) + 999L) / 1000L).toInt()
            delay(500L)
        }
        lockoutRemainingSec = 0
        if (lockUntilMs != 0L) {
            lockUntilMs = 0L
            failedAttempts = 0
            errorMsg = null
        }
    }

    LaunchedEffect(unlocked) {
        if (unlocked) {
            delay(160L)
            onUnlocked()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                color = accents.purple.copy(alpha = 0.2f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFFD8B4FE), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PASSCODE REQUIRED", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD8B4FE))
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Enter Admin Passcode",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Google verified: $verifiedEmail",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(22.dp))
            AdminPinDots(count = enteredPin.length, isError = errorMsg != null, isSuccess = unlocked)
            Spacer(modifier = Modifier.height(12.dp))
            when {
                lockoutRemainingSec > 0 -> {
                    Text(
                        text = "Too many wrong attempts. Try again in ${lockoutRemainingSec}s.",
                        color = accents.coral,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
                errorMsg != null -> {
                    Text(errorMsg.orEmpty(), color = accents.coral, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
                else -> Spacer(modifier = Modifier.height(18.dp))
            }
        }

        AdminPinKeypad(
            enabled = !unlocked && lockoutRemainingSec == 0,
            onDigit = { digit ->
                errorMsg = null
                if (enteredPin.length < AdminPasscodeCrypto.PASSCODE_LENGTH) {
                    enteredPin += digit
                    if (enteredPin.length == AdminPasscodeCrypto.PASSCODE_LENGTH) {
                        if (AdminPasscodeCrypto.verify(enteredPin, record)) {
                            unlocked = true
                        } else {
                            failedAttempts += 1
                            enteredPin = ""
                            if (failedAttempts >= MAX_ATTEMPTS) {
                                lockUntilMs = System.currentTimeMillis() + LOCKOUT_MS
                                errorMsg = null
                            } else {
                                errorMsg = "Wrong passcode (${MAX_ATTEMPTS - failedAttempts} tries left)"
                            }
                        }
                    }
                }
            },
            onBackspace = {
                errorMsg = null
                if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
            },
            onClear = {
                errorMsg = null
                enteredPin = ""
            }
        )
    }
}

@Composable
private fun AdminPinDots(
    count: Int,
    isError: Boolean,
    isSuccess: Boolean
) {
    val accents = LocalOyaColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(AdminPasscodeCrypto.PASSCODE_LENGTH) { idx ->
            val filled = idx < count
            val color by animateColorAsState(
                targetValue = when {
                    isSuccess -> accents.lime
                    isError -> accents.coral
                    filled -> accents.lime
                    else -> OyaCardElevated
                },
                label = "admin_pin_dot_$idx"
            )
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = 1.4.dp,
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
private fun AdminPinKeypad(
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("CLR", "0", "DEL")
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { key ->
                    val isAction = key == "CLR" || key == "DEL"
                    Surface(
                        color = if (isAction) OyaCard else OyaCardElevated,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .border(1.dp, if (isAction) accents.border else accents.purple.copy(alpha = 0.4f), CircleShape)
                            .clickable(enabled = enabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (key) {
                                    "CLR" -> onClear()
                                    "DEL" -> onBackspace()
                                    else -> onDigit(key.first())
                                }
                            }
                            .testTag("admin_pin_key_$key")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when (key) {
                                "DEL" -> Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = "Delete",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                "CLR" -> Text("CLR", style = MaterialTheme.typography.labelLarge, color = accents.gold)
                                else -> Text(key, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminSecurityTabContent(
    currentEmail: String,
    adminEmailsState: UiState<List<AdminEmailRecord>>,
    passcodeState: UiState<AdminPasscodeRecord?>,
    onAddAdminEmail: (email: String, label: String) -> Unit,
    onRemoveAdminEmail: (emailLower: String) -> Unit,
    onChangePasscode: (AdminPasscodeHash) -> Unit,
    onLockNow: () -> Unit
) {
    val accents = LocalOyaColors.current
    var newEmail by remember { mutableStateOf("") }
    var newLabel by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf<String?>(null) }
    var showChangePasscodeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Active session + Lock button
        item {
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF211C45), OyaCard)))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Admin Session Unlocked", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accents.lime)
                        Text(currentEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(
                        onClick = onLockNow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("admin_lock_now_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lock")
                    }
                }
            }
        }

        // 6-digit passcode card
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, accents.border, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("6-Digit Admin Passcode", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            text = "Required after verified Google sign-in. Stored as a salted hash only.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { showChangePasscodeDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = accents.purple, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("admin_change_passcode_button")
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Change")
                    }
                }
            }
        }

        // Add authorized Google account
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, accents.border, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Authorized Admin Google Accounts", style = MaterialTheme.typography.titleMedium, color = accents.lime)
                    Text(
                        text = "Add a verified Google email to grant Admin Access, or remove one to revoke access immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newEmail,
                        onValueChange = {
                            newEmail = it.trim()
                            emailError = null
                        },
                        label = { Text("Google email") },
                        placeholder = { Text("name@gmail.com") },
                        singleLine = true,
                        isError = emailError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth().testTag("admin_email_input")
                    )
                    OutlinedTextField(
                        value = newLabel,
                        onValueChange = { newLabel = it.take(40) },
                        label = { Text("Label (optional)") },
                        placeholder = { Text("Co-Admin") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    emailError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = accents.coral)
                    }
                    Button(
                        onClick = {
                            val normalized = newEmail.trim().lowercase(Locale.US)
                            val valid = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(normalized)
                            if (!valid) {
                                emailError = "Enter a valid Google email address."
                            } else {
                                onAddAdminEmail(normalized, newLabel.trim().ifBlank { "Admin" })
                                newEmail = ""
                                newLabel = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_add_email_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Authorize Google Account", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Recovery Owner row (always protected)
        item {
            Surface(
                color = OyaCard,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, accents.lime.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(OyaCatalog.BOOTSTRAPPED_ADMIN_EMAIL, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text("Primary Owner • Recovery protected", style = MaterialTheme.typography.bodySmall, color = accents.lime)
                    }
                    Icon(Icons.Rounded.Shield, contentDescription = "Protected owner", tint = accents.lime)
                }
            }
        }

        // Dynamic allowed emails from Firestore
        when (adminEmailsState) {
            is UiState.Loading -> item { OyaLoadingCard() }
            is UiState.Error -> item { OyaErrorCard(adminEmailsState.message) }
            is UiState.Success -> {
                val extras = adminEmailsState.data.filter {
                    it.emailLower.lowercase(Locale.US) != OyaCatalog.BOOTSTRAPPED_ADMIN_EMAIL.lowercase(Locale.US)
                }
                items(extras, key = { it.emailLower.ifBlank { it.id } }) { entry ->
                    Surface(
                        color = OyaCard,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, accents.border, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.email, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(
                                    entry.label.ifBlank { "Authorized Admin" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onRemoveAdminEmail(entry.emailLower) },
                                modifier = Modifier.testTag("admin_remove_email_${entry.emailLower}")
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove admin email", tint = accents.coral)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showChangePasscodeDialog) {
        val currentRecord = (passcodeState as? UiState.Success)?.data
        ChangeAdminPasscodeDialog(
            currentRecord = currentRecord,
            onDismiss = { showChangePasscodeDialog = false },
            onSave = { hash ->
                onChangePasscode(hash)
                showChangePasscodeDialog = false
            }
        )
    }
}

@Composable
private fun ChangeAdminPasscodeDialog(
    currentRecord: AdminPasscodeRecord?,
    onDismiss: () -> Unit,
    onSave: (AdminPasscodeHash) -> Unit
) {
    val accents = LocalOyaColors.current
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OyaCard,
        title = { Text("Change Admin Passcode") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (currentRecord != null && currentRecord.hashBase64.isNotBlank()) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { currentPin = it.filter(Char::isDigit).take(6); errorMsg = null },
                        label = { Text("Current 6-digit passcode") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter(Char::isDigit).take(6); errorMsg = null },
                    label = { Text("New 6-digit passcode") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it.filter(Char::isDigit).take(6); errorMsg = null },
                    label = { Text("Confirm new passcode") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true
                )
                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = accents.coral)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (currentRecord != null && currentRecord.hashBase64.isNotBlank()) {
                        if (!AdminPasscodeCrypto.verify(currentPin, currentRecord)) {
                            errorMsg = "Current passcode is incorrect."
                            return@Button
                        }
                    }
                    if (!AdminPasscodeCrypto.isValidFormat(newPin)) {
                        errorMsg = "New passcode must be exactly 6 digits."
                        return@Button
                    }
                    if (newPin != confirmPin) {
                        errorMsg = "New passcodes do not match."
                        return@Button
                    }
                    onSave(AdminPasscodeCrypto.hashPasscode(newPin))
                },
                colors = ButtonDefaults.buttonColors(containerColor = accents.lime, contentColor = OyaBackground)
            ) {
                Text("Save Passcode")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
