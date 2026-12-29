package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsKabaddi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.PracticeStatsStore
import com.example.model.AppConfig
import com.example.model.CatalogGame
import com.example.model.GameMatch
import com.example.model.OyaCatalog
import com.example.model.UiState
import com.example.ui.components.OyaEmptyStateCard
import com.example.ui.components.oyaGameIcon
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import java.util.Locale

@Composable
fun GamesScreen(
    appConfig: AppConfig,
    waitingMatchesState: UiState<List<GameMatch>> = UiState.Loading,
    onOpenGameHub: (CatalogGame) -> Unit = {},
    onPlayGame: (CatalogGame) -> Unit = {},
    onPracticeGame: (CatalogGame) -> Unit = {}
) {
    val accents = LocalOyaColors.current
    val context = LocalContext.current
    val practiceStore = remember(context) { PracticeStatsStore(context) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }

    val openCountsByGame = remember(waitingMatchesState) {
        (waitingMatchesState as? UiState.Success)?.data
            ?.groupingBy { it.gameId }
            ?.eachCount()
            .orEmpty()
    }
    val totalOpenRooms = remember(openCountsByGame) { openCountsByGame.values.sum() }

    val filterChips = remember {
        val genres = OyaCatalog.games
            .map { it.genre }
            .distinct()
            .sorted()
        listOf("All", "1v1 Live", "Solo Ready") + genres
    }

    val filteredGames = remember(searchQuery, selectedFilter, appConfig.gameOrder) {
        val q = searchQuery.trim()
        val byId = OyaCatalog.games.associateBy { it.id }
        val customOrdered = appConfig.gameOrder.mapNotNull { byId[it] }
        val remaining = OyaCatalog.games.filter { it.id !in appConfig.gameOrder.toSet() }
        val ordered = customOrdered + remaining
        ordered.filter { game ->
            val matchesFilter = when (selectedFilter) {
                "All" -> true
                "1v1 Live" -> !game.comingSoon
                "Solo Ready" -> game.comingSoon
                else -> game.genre.equals(selectedFilter, ignoreCase = true)
            }
            val matchesQuery = q.isBlank() ||
                game.title.contains(q, ignoreCase = true) ||
                game.genre.contains(q, ignoreCase = true) ||
                game.tagline.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Compact live arena header strip
        Surface(
            color = OyaCard,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accents.border, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SportsKabaddi,
                        contentDescription = null,
                        tint = accents.lime,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Games Catalog • ${OyaCatalog.games.size} Titles",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Solo unlocked on every title • 1v1 live on ${OyaCatalog.games.count { !it.comingSoon }} games",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (totalOpenRooms > 0) {
                    Surface(
                        color = accents.orange.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "$totalOpenRooms OPEN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = accents.orange,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search games, genres, or modes") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search games",
                    tint = accents.lime
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.testTag("games_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accents.lime,
                unfocusedBorderColor = accents.border,
                focusedContainerColor = OyaCard,
                unfocusedContainerColor = OyaCard
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("games_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Category & Mode Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filterChips.forEach { chip ->
                val active = selectedFilter == chip
                FilterChip(
                    selected = active,
                    onClick = { selectedFilter = chip },
                    label = { Text(chip, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accents.lime,
                        selectedLabelColor = OyaBackground,
                        containerColor = OyaCard,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("games_filter_${chip.lowercase(Locale.US).replace(' ', '_')}")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filteredGames.isEmpty()) {
            OyaEmptyStateCard(
                title = "No matching games",
                subtitle = "Try another keyword or reset filters to browse all ${OyaCatalog.games.size} titles.",
                accent = accents.lime,
                actionLabel = "Clear Filters",
                onAction = {
                    searchQuery = ""
                    selectedFilter = "All"
                }
            )
        } else {
            // Adaptive grid automatically expands to 3-4 columns on foldables & tablets
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 158.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredGames, key = { it.id }) { game ->
                    val enabledByAdmin = appConfig.enabledGameIds.contains(game.id)
                    val record = practiceStore.getRecord(game.id)
                    val openRooms = openCountsByGame[game.id] ?: 0
                    GameCatalogCard(
                        game = game,
                        enabledByAdmin = enabledByAdmin,
                        bestScore = record.bestScore,
                        openRooms = openRooms,
                        onOpenHub = { onOpenGameHub(game) },
                        onPractice = { onPracticeGame(game) },
                        onPlay1v1 = { onPlayGame(game) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GameCatalogCard(
    game: CatalogGame,
    enabledByAdmin: Boolean,
    bestScore: Int,
    openRooms: Int,
    onOpenHub: () -> Unit,
    onPractice: () -> Unit,
    onPlay1v1: () -> Unit
) {
    val accents = LocalOyaColors.current
    val accent = Color(game.accentHex)

    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = if (!game.comingSoon) 0.78f else 0.45f), RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenHub)
            .testTag("game_card_${game.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(listOf(accent.copy(alpha = 0.32f), OyaCardElevated))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = oyaGameIcon(game.id),
                        contentDescription = game.title,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (openRooms > 0) {
                    Surface(
                        color = accents.orange.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "$openRooms OPEN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accents.orange,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = game.genre.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = game.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = game.tagline,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(34.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    bestScore > 0 -> "Best Solo: $bestScore"
                    !game.comingSoon -> "1v1 Live • Solo Ready"
                    enabledByAdmin -> "1v1 Soon • Solo Ready"
                    else -> "Solo Ready • 1v1 Soon"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (bestScore > 0) accents.gold else accents.lime,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = accent.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onPractice)
                        .testTag("practice_game_${game.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "SOLO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }
                }
                if (!game.comingSoon) {
                    Surface(
                        color = accents.orange,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onPlay1v1)
                            .testTag("play_1v1_${game.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "1v1",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = OyaBackground
                            )
                        }
                    }
                } else {
                    Surface(
                        color = accents.purple.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenHub)
                            .testTag("open_hub_${game.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "HUB",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
