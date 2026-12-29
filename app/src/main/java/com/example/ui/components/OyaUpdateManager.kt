package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AppConfig
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import kotlinx.coroutines.delay

object OyaUpdatePrefs {
    private const val PREFS_NAME = "oya_update_prefs"
    private const val KEY_APPLIED_REVISION = "last_applied_revision"
    private const val KEY_DISMISSED_VERSION = "last_dismissed_version_code"

    fun getLastAppliedRevision(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_APPLIED_REVISION, 0L)

    fun setLastAppliedRevision(context: Context, revision: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_APPLIED_REVISION, revision)
            .apply()
    }

    fun getLastDismissedVersionCode(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_DISMISSED_VERSION, 0L)

    fun setLastDismissedVersionCode(context: Context, versionCode: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_DISMISSED_VERSION, versionCode)
            .apply()
    }
}

sealed interface OyaUpdatePrompt {
    val title: String
    val notes: String
    val revision: Long

    data class LiveContentUpdate(
        override val revision: Long,
        override val title: String,
        override val notes: String,
        val versionLabel: String
    ) : OyaUpdatePrompt

    data class NewVersionUpdate(
        val versionCode: Long,
        val versionName: String,
        override val title: String,
        override val notes: String,
        val required: Boolean,
        val updateUrl: String,
        override val revision: Long
    ) : OyaUpdatePrompt
}

fun evaluateOyaUpdatePrompt(
    appConfig: AppConfig,
    installedVersionCode: Long,
    lastAppliedRevision: Long,
    lastDismissedVersionCode: Long,
    forceShow: Boolean = false
): OyaUpdatePrompt? {
    val safeUrl = appConfig.updateUrl.trim().takeIf { it.startsWith("https://") }.orEmpty()
    val hasNewBuild = appConfig.latestVersionCode > installedVersionCode
    if (hasNewBuild && (forceShow || appConfig.updateRequired || lastDismissedVersionCode < appConfig.latestVersionCode)) {
        val label = appConfig.latestVersionName.ifBlank { "v${appConfig.latestVersionCode}.0" }
        return OyaUpdatePrompt.NewVersionUpdate(
            versionCode = appConfig.latestVersionCode,
            versionName = label,
            title = appConfig.updateTitle.ifBlank { "Update Available ($label)" },
            notes = appConfig.updateNotes.ifBlank {
                "A new version of Oya Play is ready with improvements and fresh arena content."
            },
            required = appConfig.updateRequired,
            updateUrl = safeUrl,
            revision = appConfig.contentRevision
        )
    }
    if (appConfig.contentRevision > lastAppliedRevision) {
        val label = appConfig.latestVersionName.ifBlank { "Rev ${appConfig.contentRevision}" }
        return OyaUpdatePrompt.LiveContentUpdate(
            revision = appConfig.contentRevision,
            title = appConfig.updateTitle.ifBlank { "Live Update Ready" },
            notes = appConfig.updateNotes.ifBlank {
                "Fresh games, tournaments, and tuning updates are ready to apply inside the app."
            },
            versionLabel = label
        )
    }
    return null
}

@Composable
fun OyaUpdateDialog(
    prompt: OyaUpdatePrompt,
    onApplyLiveUpdate: (revision: Long) -> Unit,
    onDismissLater: (OyaUpdatePrompt) -> Unit
) {
    val context = LocalContext.current
    val accents = LocalOyaColors.current
    var isSyncing by remember(prompt) { mutableStateOf(false) }
    var syncProgress by remember(prompt) { mutableFloatStateOf(0f) }
    var syncDone by remember(prompt) { mutableStateOf(false) }

    val isRequired = prompt is OyaUpdatePrompt.NewVersionUpdate && prompt.required
    val externalUrl = (prompt as? OyaUpdatePrompt.NewVersionUpdate)?.updateUrl.orEmpty()
    val badgeText = when (prompt) {
        is OyaUpdatePrompt.NewVersionUpdate -> prompt.versionName
        is OyaUpdatePrompt.LiveContentUpdate -> "LIVE • ${prompt.versionLabel}"
    }

    LaunchedEffect(isSyncing) {
        if (!isSyncing) return@LaunchedEffect
        val steps = 12
        for (i in 1..steps) {
            syncProgress = i / steps.toFloat()
            delay(70L)
        }
        syncDone = true
        delay(350L)
        onApplyLiveUpdate(prompt.revision)
    }

    AlertDialog(
        onDismissRequest = {
            if (!isRequired && !isSyncing) {
                onDismissLater(prompt)
            }
        },
        containerColor = OyaCard,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accents.lime.copy(alpha = 0.16f))
                        .border(1.dp, accents.lime.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            syncDone -> Icons.Rounded.CheckCircle
                            prompt is OyaUpdatePrompt.NewVersionUpdate -> Icons.Rounded.SystemUpdate
                            else -> Icons.Rounded.AutoAwesome
                        },
                        contentDescription = "Update available",
                        tint = accents.lime,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = if (isRequired) accents.coral.copy(alpha = 0.2f) else accents.lime.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (isRequired) "REQUIRED • $badgeText" else badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isRequired) accents.coral else accents.lime,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = prompt.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = OyaCardElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accents.border, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "What's New",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accents.gold
                        )
                        Text(
                            text = prompt.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }

                Text(
                    text = if (externalUrl.isNotBlank()) {
                        "Apply live content instantly right here with no uninstall, or open the secure release link for the full app package."
                    } else {
                        "Updates apply live inside Oya Play immediately—no uninstallation or store redirect needed."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isSyncing || syncDone) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { syncProgress },
                            color = accents.lime,
                            trackColor = OyaCardElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Text(
                            text = if (syncDone) "Update applied! Arena synced." else "Applying live update... ${(syncProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accents.lime
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (externalUrl.isNotBlank() && !isSyncing) {
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(externalUrl)))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.lime,
                            contentColor = OyaBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("oya_update_open_link")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download Update", fontWeight = FontWeight.ExtraBold)
                    }
                }

                if (externalUrl.isNotBlank()) {
                    OutlinedButton(
                        enabled = !isSyncing,
                        onClick = { isSyncing = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("oya_update_apply_live")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = accents.lime,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh Live Content", color = accents.lime, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        enabled = !isSyncing,
                        onClick = { isSyncing = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.lime,
                            contentColor = OyaBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("oya_update_apply_live")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSyncing) "Applying..." else "Update Now",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                if (!isRequired && !isSyncing) {
                    TextButton(
                        onClick = { onDismissLater(prompt) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("oya_update_later")
                    ) {
                        Text("Later", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    )
}
