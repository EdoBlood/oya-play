package com.example.ui.auth

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.OyaCatalog
import com.example.ui.components.AsyncDrawableImage
import com.example.ui.components.oyaGameIcon
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import kotlinx.coroutines.delay

private data class WelcomeHeroSlide(
    val imageRes: Int,
    val badge: String,
    val subtitle: String,
    val accentHex: Long
)

private val welcomeSlides = listOf(
    WelcomeHeroSlide(
        imageRes = R.drawable.oya_hero_arena_1797523140732,
        badge = "LIVE 1v1 ARENA",
        subtitle = "Seeded duels • 10 neon arcade games • Daily coin streaks",
        accentHex = 0xFFC8FF00
    ),
    WelcomeHeroSlide(
        imageRes = R.drawable.oya_onboarding_art_1797523141675,
        badge = "7-DAY JACKPOT",
        subtitle = "Claim daily OYA Coins & XP — up to +150 OYA on Day 7",
        accentHex = 0xFFFFB830
    )
)

@Composable
fun WelcomeHeroStage(
    isSignUp: Boolean,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    var activeSlideIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(4600L)
            activeSlideIndex = (activeSlideIndex + 1) % welcomeSlides.size
        }
    }

    val slide = welcomeSlides[activeSlideIndex]
    val pulseTransition = rememberInfiniteTransition(label = "live_dot")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_dot_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(332.dp)
            .background(OyaBackground)
    ) {
        // Full-bleed crossfading esports hero artwork (already pre-warmed in OyaDrawableCache)
        Crossfade(
            targetState = activeSlideIndex,
            animationSpec = tween(durationMillis = 650),
            label = "welcome_hero_crossfade"
        ) { idx ->
            val current = welcomeSlides[idx]
            AsyncDrawableImage(
                resId = current.imageRes,
                contentDescription = "Oya Play neon arena showcase",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Dramatic top & bottom atmospheric fade melting seamlessly into OyaBackground
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x990A0E1A),
                        0.28f to Color(0x280A0E1A),
                        0.58f to Color(0x9E0A0E1A),
                        0.84f to Color(0xE80A0E1A),
                        1.0f to OyaBackground
                    )
                )
        )

        // Subtle left-edge accent wash behind the hero headline
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0x990A0E1A),
                        0.6f to Color.Transparent
                    )
                )
        )

        // Top HUD brand bar (safe under status bar / notch)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(accents.lime, accents.orange)))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Oya Play emblem",
                        tint = OyaBackground,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "OYA PLAY",
                        style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 1.2.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = OyaCatalog.BOT_HANDLE,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color(0xFFD1D5DB)
                    )
                }
            }

            // Live pulsing status badge
            Surface(
                color = Color(0xB80A0E1A),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    width = 1.dp,
                    color = Color(slide.accentHex).copy(alpha = 0.6f),
                    shape = RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(dotAlpha)
                            .clip(CircleShape)
                            .background(Color(slide.accentHex))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = slide.badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color(slide.accentHex),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Bottom-anchored asymmetric hero headline & slide indicators
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = OyaCatalog.TAGLINE,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                color = accents.lime,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))

            val headline = buildAnnotatedString {
                if (isSignUp) {
                    append("CLAIM YOUR\n")
                    withStyle(SpanStyle(color = accents.lime)) {
                        append("ARENA CROWN")
                    }
                } else {
                    append("WELCOME BACK\n")
                    withStyle(SpanStyle(color = accents.gold)) {
                        append("CHAMPION")
                    }
                }
            }
            Text(
                text = headline,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    letterSpacing = (-0.6).sp
                ),
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = slide.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD5DBE8),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                // Accessible slide switcher pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    welcomeSlides.indices.forEach { idx ->
                        val active = idx == activeSlideIndex
                        val pillWidth by animateDpAsState(
                            targetValue = if (active) 22.dp else 7.dp,
                            animationSpec = tween(250),
                            label = "slide_pill_width"
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { activeSlideIndex = idx }
                                .semantics {
                                    contentDescription = "Show highlight slide ${idx + 1}"
                                }
                                .padding(horizontal = 2.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(pillWidth)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) accents.lime else Color.White.copy(alpha = 0.35f)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WelcomeGameShowcaseStrip(
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val liveGames = remember { OyaCatalog.games.filter { !it.comingSoon } }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Surface(
                color = OyaCard.copy(alpha = 0.9f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    1.dp,
                    accents.gold.copy(alpha = 0.55f),
                    RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = accents.gold,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Daily Rewards",
                        style = MaterialTheme.typography.labelMedium,
                        color = accents.gold,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        items(liveGames, key = { it.id }) { game ->
            val gameAccent = Color(game.accentHex)
            Surface(
                color = OyaCard.copy(alpha = 0.9f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    1.dp,
                    gameAccent.copy(alpha = 0.38f),
                    RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = oyaGameIcon(game.id),
                        contentDescription = null,
                        tint = gameAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }

        item {
            Surface(
                color = OyaCard.copy(alpha = 0.9f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    1.dp,
                    accents.purple.copy(alpha = 0.45f),
                    RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = accents.purple,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "+6 Solo Games",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE9D5FF),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun GoogleBrandGlyph(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "G",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Black,
                fontSize = 15.sp
            ),
            color = Color(0xFF0A0E1A)
        )
    }
}
