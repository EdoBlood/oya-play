package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.OyaCatalog
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    LegalDocumentScreen(
        title = "Privacy Policy",
        subtitle = "Oya Play (${OyaCatalog.BOT_HANDLE})",
        sections = listOf(
            "1. Information We Collect" to "Oya Play collects your Google account email and authentication identifier strictly to secure your account, plus your chosen OYA ID, avatar selection, match scores, tap timing logs, and tournament participation in Cloud Firestore.",
            "2. Public vs Private Data" to "Your email address and account settings are stored privately and visible only to you and authorized platform administrators. Your OYA ID, avatar, level, and competitive match/scoreboard stats are visible to other community players.",
            "3. Payments via Paystack" to "Coin top-ups are processed on Paystack's hosted checkout page. Oya Play never collects or stores your card number, CVV, PIN, or bank password—we only store order references, amounts, and coin credit statuses verified by our server.",
            "4. Account Deletion" to "You can permanently delete your Oya Play profile and OYA ID reservation at any time from Profile -> Delete Account."
        ),
        onBack = onBack
    )
}

@Composable
fun TermsOfServiceScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    LegalDocumentScreen(
        title = "Terms of Service",
        subtitle = OyaCatalog.TAGLINE,
        sections = listOf(
            "1. Competitive Gaming Community" to "Oya Play is strictly a skill-based competitive gaming community. It is NOT a betting, gambling, lottery, or financial service.",
            "2. OYA Coins & Top-Ups" to "OYA Coins may be earned through daily streaks or topped up via Paystack hosted checkout. Coins are credited only after server-side Paystack verification. Cash withdrawals remain locked and all balances, XP, and roles are governed solely by server-enforced rules.",
            "3. Fair Play & Anti-Tamper" to "Attempting to alter scores, XP, roles, or match seeds violates community rules and may result in account suspension by platform administrators.",
            "4. Connectivity & Match Uploads" to "Matches support temporary offline play. Scores must be uploaded within 10 minutes of match completion or the match will automatically cancel."
        ),
        onBack = onBack
    )
}

@Composable
private fun LegalDocumentScreen(
    title: String,
    subtitle: String,
    sections: List<Pair<String, String>>,
    onBack: () -> Unit
) {
    val accents = LocalOyaColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OyaBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("legal_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = accents.lime)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sections.forEach { (heading, body) ->
                Surface(
                    color = OyaCard,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accents.border, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(heading, style = MaterialTheme.typography.titleMedium, color = accents.gold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
