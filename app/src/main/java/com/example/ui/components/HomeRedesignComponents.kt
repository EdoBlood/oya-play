package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CatalogGame
import com.example.model.StreakRewardSlot
import com.example.model.Tournament
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val NeonLime = Color(0xFFC6FF00)
private val SoftNavyCard = Color(0xFF14182B)
private val SoftNavySurface = Color(0xFF1B2038)
private val SoftPurpleGlow = Color(0xFF8B5CF6)

@DrawableRes
fun oyaGameArtDrawable(gameId: String): Int? = when (gameId) {
    "block_puzzle" -> R.drawable.img_game_block_puzzle_1797780215500
    "pop_the_balloon" -> R.drawable.img_game_pop_balloon_1797780216320
    "sky_climber", "climber" -> R.drawable.img_game_sky_climber_1797780216897
    "type_rush", "typing" -> R.drawable.img_game_type_rush_1797780217622
    "runner_shooter" -> R.drawable.img_game_runner_shooter_1797780215640
    else -> null
}

@Composable
fun HomeSlimHeader(
    oyaId: String,
    coins: Long,
    xp: Long,
    onLogoTripleTap: () -> Unit,
    onCoinsClick: () -> Unit,
    onXpClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_greeting_header")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        val now = System.currentTimeMillis()
                        tapCount = if (now - lastTapMs <= 1200L) tapCount + 1 else 1
                        lastTapMs = now
                        if (tapCount >= 3) {
                            tapCount = 0
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLogoTripleTap()
                        }
                    }
                    .padding(vertical = 2.dp)
                    .testTag("oya_brand_logo")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(listOf(NeonLime, accents.purple))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Oya Play logo",
                        tint = OyaBackground,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OYA PLAY",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        letterSpacing = 0.4.sp
                    )
                    Text(
                        text = "Hi @$oyaId",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFD1D7EE),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Real OYA Coins chip
                CompactStatChip(
                    value = formatCompactNumber(coins),
                    icon = Icons.Rounded.MonetizationOn,
                    tint = accents.gold,
                    bgColor = SoftNavySurface,
                    contentDescription = "OYA Coins balance",
                    onClick = onCoinsClick,
                    testTag = "home_coins_chip"
                )
                // Real XP chip (honest alternative to unprovisioned Gems)
                CompactStatChip(
                    value = "${formatCompactNumber(xp)}",
                    icon = Icons.Rounded.Diamond,
                    tint = Color(0xFFA855F7),
                    bgColor = SoftNavySurface,
                    contentDescription = "Arena XP balance",
                    onClick = onXpClick,
                    testTag = "home_xp_chip"
                )
            }
        }
    }
}

@Composable
private fun CompactStatChip(
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bgColor: Color,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
fun HomeAnnouncementBanner(
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        SoftPurpleGlow.copy(alpha = 0.28f),
                        NeonLime.copy(alpha = 0.14f)
                    )
                )
            )
            .testTag("home_announcement_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = "Announcement",
                tint = NeonLime,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss announcement",
                    tint = Color(0xFFB4BCD6),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun HomeHeroCarousel(
    liveTournaments: List<Tournament>,
    fallbackGame: CatalogGame,
    onJoinTournament: (Tournament) -> Unit,
    onPlayFeaturedGame: (String) -> Unit,
    isSubmitting: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (liveTournaments.isEmpty()) {
        FeaturedGameHeroBanner(
            game = fallbackGame,
            onPlayNow = { onPlayFeaturedGame(fallbackGame.id) },
            modifier = modifier
        )
        return
    }

    val pagerState = rememberPagerState(pageCount = { liveTournaments.size })

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            TournamentHeroCard(
                tournament = liveTournaments[page],
                onJoin = { onJoinTournament(liveTournaments[page]) },
                isSubmitting = isSubmitting
            )
        }

        if (liveTournaments.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(liveTournaments.size) { index ->
                    val active = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (active) 22.dp else 7.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "hero_dot_width"
                    )
                    val color by animateColorAsState(
                        targetValue = if (active) NeonLime else Color(0xFF47506F),
                        label = "hero_dot_color"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(7.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }
        }
    }
}

@Composable
private fun TournamentHeroCard(
    tournament: Tournament,
    onJoin: () -> Unit,
    isSubmitting: Boolean
) {
    val accents = LocalOyaColors.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(tournament.id, tournament.endTime, tournament.startTime) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val targetMs = if (tournament.status == "upcoming") {
        tournament.startTime?.toDate()?.time ?: nowMillis
    } else {
        tournament.endTime?.toDate()?.time ?: nowMillis
    }
    val countdownLabel = remember(nowMillis / 1000L, targetMs, tournament.status) {
        val prefix = if (tournament.status == "upcoming") "Starts in " else "Ends in "
        prefix + formatCountdown(targetMs - nowMillis)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "hero_tourney_scale"
    )

    val artRes = oyaGameArtDrawable(tournament.gameId) ?: R.drawable.oya_hero_arena_1797523140732

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(214.dp)
            .scale(scale)
            .clip(RoundedCornerShape(28.dp))
            .background(SoftNavyCard)
            .testTag("home_hero_tournament_${tournament.id}")
    ) {
        AsyncDrawableImage(
            resId = artRes,
            contentDescription = tournament.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.58f }
        )

        // Soft navy & purple gradient scrim for effortless text contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0x550C1022),
                            0.45f to Color(0xAA10142A),
                            1.0f to Color(0xF50B0E1D)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            SoftPurpleGlow.copy(alpha = 0.28f),
                            Color.Transparent,
                            NeonLime.copy(alpha = 0.14f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (tournament.status == "active") NeonLime else SoftPurpleGlow,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (tournament.status == "active") OyaBackground else Color.White)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (tournament.status == "active") "LIVE TOURNAMENT" else "UPCOMING",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (tournament.status == "active") OyaBackground else Color.White
                        )
                    }
                }

                Surface(
                    color = Color(0xCC0D1124),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Countdown",
                            tint = NeonLime,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = countdownLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            Column {
                Text(
                    text = tournament.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = accents.gold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = tournament.prizeDescription,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = accents.gold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = "Players joined",
                            tint = Color(0xFFB4BCD6),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${tournament.playerCount}/${tournament.maxPlayers} joined",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFD5DCF2)
                        )
                        if (tournament.entryFee > 0L) {
                            Text(
                                text = " • ${tournament.entryFee} OYA",
                                style = MaterialTheme.typography.labelMedium,
                                color = accents.gold
                            )
                        } else {
                            Text(
                                text = " • Free",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonLime
                            )
                        }
                    }

                    Button(
                        onClick = onJoin,
                        enabled = !isSubmitting,
                        interactionSource = interactionSource,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonLime,
                            contentColor = Color(0xFF0A0D1C)
                        ),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("home_hero_join_button_${tournament.id}")
                    ) {
                        Text(
                            text = "Join",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedGameHeroBanner(
    game: CatalogGame,
    onPlayNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(game.accentHex)
    val artRes = oyaGameArtDrawable(game.id) ?: R.drawable.oya_hero_arena_1797523140732
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "hero_game_scale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .scale(scale)
            .clip(RoundedCornerShape(28.dp))
            .background(SoftNavyCard)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onPlayNow
            )
            .testTag("home_hero_featured_game")
    ) {
        AsyncDrawableImage(
            resId = artRes,
            contentDescription = game.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.72f }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xEC0B0F21),
                            0.55f to Color(0xBB10152D),
                            1.0f to Color(0x441B153A)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.6f to Color(0x660B0F21),
                            1.0f to Color(0xE8090C1B)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = SoftPurpleGlow.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "FEATURED GAME",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (!game.comingSoon) {
                    Surface(
                        color = NeonLime.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "1v1 LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = NeonLime,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Column {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = game.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD2D8EE),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(0.78f)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onPlayNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonLime,
                        contentColor = Color(0xFF0A0D1C)
                    ),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_hero_play_now_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Play Now",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Soft corner glow accent
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.14f),
                    radius = size.minDimension * 0.55f
                ),
                center = Offset(size.width * 0.92f, size.height * 0.14f),
                radius = size.minDimension * 0.55f
            )
        }
    }
}

@Composable
fun HomeUpcomingTournamentsSection(
    upcoming: List<Tournament>,
    notifyEnabled: Boolean,
    onToggleNotify: () -> Unit,
    onJoinTournament: (Tournament) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Upcoming tournaments",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            TextButton(onClick = onSeeAll) {
                Text("See all", color = NeonLime, fontWeight = FontWeight.SemiBold)
            }
        }

        if (upcoming.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(SoftNavySurface, Color(0xFF1F1736))
                        )
                    )
                    .testTag("home_upcoming_teaser_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SoftPurpleGlow.copy(alpha = 0.24f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = accents.gold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Next tournament coming soon",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Get a heads-up when brackets open",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB3BBD4)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = if (notifyEnabled) NeonLime.copy(alpha = 0.2f) else SoftPurpleGlow,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onToggleNotify)
                            .testTag("home_notify_me_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (notifyEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                contentDescription = if (notifyEnabled) "Reminders on" else "Notify me",
                                tint = if (notifyEnabled) NeonLime else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (notifyEnabled) "Notified" else "Notify me",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (notifyEnabled) NeonLime else Color.White
                            )
                        }
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.testTag("home_upcoming_tournaments_row")
            ) {
                items(upcoming.take(8), key = { it.id }) { tourney ->
                    UpcomingTournamentMiniCard(
                        tournament = tourney,
                        onClick = { onJoinTournament(tourney) }
                    )
                }
            }
        }
    }
}

@Composable
private fun UpcomingTournamentMiniCard(
    tournament: Tournament,
    onClick: () -> Unit
) {
    val accents = LocalOyaColors.current
    val startLabel = remember(tournament.startTime) {
        val date = tournament.startTime?.toDate()
        if (date == null) "Soon"
        else SimpleDateFormat("EEE, HH:mm", Locale.getDefault()).format(date)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        modifier = Modifier
            .width(198.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(SoftNavySurface, Color(0xFF1E1734))
                )
            )
            .clickable(onClick = onClick)
            .testTag("home_upcoming_card_${tournament.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = SoftPurpleGlow.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = Color(0xFFD8B4FE),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = startLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE5D4FF)
                        )
                    }
                }
                Text(
                    text = "${tournament.playerCount}/${tournament.maxPlayers}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonLime
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = tournament.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = tournament.prizeDescription,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = accents.gold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HomeOffersAndQuestsRow(
    readyOffersCount: Int,
    xpIntoLevel: Long,
    xpTarget: Long,
    completedQuests: Int,
    totalQuests: Int,
    onOffersClick: () -> Unit,
    onQuestsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val safeTarget = xpTarget.coerceAtLeast(1L)
    val progress by animateFloatAsState(
        targetValue = (xpIntoLevel.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "home_xp_bar"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Offers tile
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            modifier = Modifier
                .weight(1f)
                .height(92.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF241B36), Color(0xFF1A1628))
                    )
                )
                .clickable(onClick = onOffersClick)
                .testTag("home_offers_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Offers",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = if (readyOffersCount > 0) NeonLime.copy(alpha = 0.2f) else SoftPurpleGlow.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (readyOffersCount > 0) "$readyOffersCount available" else "All claimed",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (readyOffersCount > 0) NeonLime else Color(0xFFD5C4FF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            Brush.radialGradient(
                                listOf(accents.gold.copy(alpha = 0.34f), SoftPurpleGlow.copy(alpha = 0.16f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CardGiftcard,
                        contentDescription = "Offers",
                        tint = accents.gold,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Quests tile
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            modifier = Modifier
                .weight(1f)
                .height(92.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF14213B), SoftNavySurface)
                    )
                )
                .clickable(onClick = onQuestsClick)
                .testTag("home_quests_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quests",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "$completedQuests/$totalQuests",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeonLime
                    )
                }
                Column {
                    LinearProgressIndicator(
                        progress = { progress },
                        color = NeonLime,
                        trackColor = Color(0xFF283254),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "$xpIntoLevel of $safeTarget XP",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB4BCD6),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun HomeCompactStreakStrip(
    slots: List<StreakRewardSlot>,
    effectiveStreak: Int,
    checkedInToday: Boolean,
    isClaiming: Boolean,
    onClaimToday: () -> Unit,
    onOpenInfo: () -> Unit,
    onOpenWallet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val nextSlot = slots.firstOrNull { it.isTodayTarget }
    val pulseTransition = rememberInfiniteTransition(label = "streak_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "streak_today_pulse"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(SoftNavySurface, Color(0xFF1A1630))
                )
            )
            .testTag("home_streaks_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = NeonLime,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "7-Day Streak",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    if (effectiveStreak > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = NeonLime.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${effectiveStreak}d",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeonLime,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenInfo,
                        modifier = Modifier.testTag("home_streak_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Streak details",
                            tint = Color(0xFFA9B2CF),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    TextButton(onClick = onOpenWallet) {
                        Text("Wallet", color = accents.gold, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                slots.forEach { slot ->
                    val isClaimable = slot.isTodayTarget && !checkedInToday && !isClaiming
                    val circleBg = when {
                        slot.isClaimed -> NeonLime
                        slot.isJackpot -> SoftPurpleGlow.copy(alpha = 0.35f)
                        isClaimable -> NeonLime.copy(alpha = 0.2f)
                        else -> Color(0xFF232945)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = isClaimable, onClick = onClaimToday)
                            .then(if (isClaimable) Modifier.testTag("home_daily_checkin_button") else Modifier)
                            .padding(vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .graphicsLayer {
                                    if (isClaimable) {
                                        scaleX = pulseScale
                                        scaleY = pulseScale
                                    }
                                }
                                .clip(CircleShape)
                                .background(circleBg),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isClaiming && slot.isTodayTarget -> CircularProgressIndicator(
                                    color = NeonLime,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                slot.isClaimed -> Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Day ${slot.cycleDay} claimed",
                                    tint = Color(0xFF0A0D1C),
                                    modifier = Modifier.size(19.dp)
                                )
                                slot.isJackpot -> Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "Day 7 jackpot",
                                    tint = accents.gold,
                                    modifier = Modifier.size(20.dp)
                                )
                                slot.cycleDay == 1 -> Icon(
                                    imageVector = Icons.Rounded.MonetizationOn,
                                    contentDescription = "Day 1 reward",
                                    tint = if (isClaimable) NeonLime else accents.gold,
                                    modifier = Modifier.size(17.dp)
                                )
                                else -> Text(
                                    text = "${slot.coins}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp,
                                    color = if (isClaimable) NeonLime else Color(0xFFD5DCF2)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = "D${slot.cycleDay}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (slot.isClaimed || slot.isTodayTarget) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                slot.isClaimed -> NeonLime
                                slot.isTodayTarget -> Color.White
                                slot.isJackpot -> accents.gold
                                else -> Color(0xFF8C96B8)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = when {
                    checkedInToday -> "Claimed today, return tomorrow"
                    nextSlot != null && nextSlot.isJackpot -> "Tap D7 to claim your +${nextSlot.coins} OYA jackpot"
                    nextSlot != null -> "Tap D${nextSlot.cycleDay} to claim +${nextSlot.coins} OYA • +${nextSlot.xp} XP"
                    else -> "Check in daily to build your streak"
                },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (!checkedInToday) FontWeight.SemiBold else FontWeight.Normal,
                color = if (!checkedInToday) NeonLime else Color(0xFFA9B2CF),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HomeGameGridCard(
    game: CatalogGame,
    modeTagOverride: String?,
    bestSoloScore: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val accent = Color(game.accentHex)
    val artRes = oyaGameArtDrawable(game.id)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "game_card_scale"
    )

    val modeLabel = modeTagOverride?.takeIf { it.isNotBlank() }
        ?: if (!game.comingSoon) "1v1 LIVE" else "SOLO"
    val isLiveMode = modeLabel.contains("LIVE", ignoreCase = true) || modeLabel.contains("1v1", ignoreCase = true)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SoftNavySurface,
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag("home_popular_game_${game.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.26f)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.38f), Color(0xFF171430), SoftNavyCard)
                        )
                    )
            ) {
                if (artRes != null) {
                    AsyncDrawableImage(
                        resId = artRes,
                        contentDescription = game.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color(0x220D1020),
                                        0.65f to Color.Transparent,
                                        1.0f to Color(0xAA111529)
                                    )
                                )
                            )
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(accent.copy(alpha = 0.42f), Color.Transparent)
                            ),
                            radius = size.minDimension * 0.58f
                        )
                    }
                    Icon(
                        imageVector = oyaGameIcon(game.id),
                        contentDescription = game.title,
                        tint = accent,
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center)
                    )
                }

                Surface(
                    color = if (isLiveMode) NeonLime else SoftPurpleGlow,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = modeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp,
                        color = if (isLiveMode) Color(0xFF0A0D1C) else Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (!game.comingSoon) NeonLime else accents.gold,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = when {
                            bestSoloScore > 0 -> "Best $bestSoloScore"
                            !game.comingSoon -> "${game.genre} • Arena"
                            else -> "${game.genre} • Solo"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA8B2CF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatCountdown(remainingMs: Long): String {
    if (remainingMs <= 0L) return "Live now"
    val totalSec = remainingMs / 1000L
    val days = totalSec / 86_400L
    val hours = (totalSec % 86_400L) / 3_600L
    val mins = (totalSec % 3_600L) / 60L
    val secs = totalSec % 60L
    return when {
        days > 0L -> String.format(Locale.US, "%dd %02dh %02dm", days, hours, mins)
        hours > 0L -> String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
        else -> String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

private fun formatCompactNumber(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 10_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}
