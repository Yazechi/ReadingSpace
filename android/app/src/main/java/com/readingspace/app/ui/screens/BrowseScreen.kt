package com.readingspace.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.readingspace.app.data.BrowseFilters
import com.readingspace.app.data.SourceHealth
import com.readingspace.app.data.SourceSeries
import com.readingspace.app.sources.SourceClient
import com.readingspace.app.ui.components.EmptyStateView
import com.readingspace.app.ui.components.FlatMetaChip
import com.readingspace.app.ui.components.HairlineDivider
import com.readingspace.app.ui.components.SeriesCoverCard
import com.readingspace.app.ui.components.StaticStatusDot
import com.readingspace.app.ui.theme.ReadingSpaceTheme
import kotlinx.coroutines.launch

@Composable
fun BrowseScreen(
    libraryIds: Set<String>,
    sourceHealth: Map<String, SourceHealth>,
    onHealthUpdated: (SourceHealth) -> Unit,
    onSelectResult: (SourceSeries) -> Unit
) {
    val p = ReadingSpaceTheme.palette
    val scope = rememberCoroutineScope()
    val allSources = remember { SourceClient.listSources() }

    var activeSourceId by remember { mutableStateOf(SourceClient.DEFAULT_MANGA_SOURCE) }
    var searchQuery by remember { mutableStateOf("") }
    var activeQueryLabel by remember { mutableStateOf("Popular") }
    var results by remember { mutableStateOf<List<SourceSeries>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Filter state (Comic Type, Status, Genre, Hide MTL/AI)
    var filterComicType by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("") }
    var filterGenre by remember { mutableStateOf("") }
    var excludeAiMtl by remember { mutableStateOf(false) }

    val isNovelSource = SourceClient.getSource(activeSourceId)?.mediaType == "novel"
    val comicTypeOptions = listOf("" to "All", "Manga" to "Manga", "Manhwa" to "Manhwa", "Manhua" to "Manhua")
    val statusOptions = listOf("" to "Any", "ongoing" to "Ongoing", "completed" to "Completed")
    val genreOptions = if (isNovelSource) {
        listOf("", "Action", "Fantasy", "Romance", "Adventure", "Mystery", "Sci-fi", "System")
    } else {
        listOf("", "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Isekai", "Romance", "Horror")
    }

    fun buildFilters(): BrowseFilters = BrowseFilters(
        comicType = if (!isNovelSource) filterComicType else "",
        status = filterStatus,
        genre = filterGenre,
        sort = "popular",
        excludeAiMtl = isNovelSource && excludeAiMtl
    )

    fun loadFeed(sourceId: String, query: String) {
        scope.launch {
            isLoading = true
            errorMsg = null
            activeQueryLabel = if (query.isBlank()) "Popular" else "Results for \"${query.trim()}\""
            val start = System.currentTimeMillis()
            val filters = buildFilters()
            val outcome = if (query.isBlank()) {
                SourceClient.getPopular(sourceId, 1, filters)
            } else {
                SourceClient.search(sourceId, query.trim(), 1, filters)
            }
            val elapsed = System.currentTimeMillis() - start
            outcome.onSuccess { list ->
                results = list
                onHealthUpdated(
                    SourceHealth(
                        sourceId = sourceId,
                        reachable = true,
                        latencyMs = elapsed,
                        message = "${list.size} items loaded"
                    )
                )
            }.onFailure { err ->
                results = emptyList()
                val msg = err.message ?: "Unable to reach source."
                errorMsg = msg
                onHealthUpdated(
                    SourceHealth(
                        sourceId = sourceId,
                        reachable = false,
                        latencyMs = elapsed,
                        message = msg
                    )
                )
            }
            isLoading = false
        }
    }

    LaunchedEffect(activeSourceId, filterComicType, filterStatus, filterGenre, excludeAiMtl) {
        loadFeed(activeSourceId, searchQuery)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = "Browse",
                style = MaterialTheme.typography.headlineMedium,
                color = p.ink
            )
            val src = SourceClient.getSource(activeSourceId)
            Text(
                text = "${src?.name ?: activeSourceId} / ${src?.mediaType?.uppercase() ?: ""} / ${src?.language ?: "EN"}",
                style = MaterialTheme.typography.bodySmall,
                color = p.inkMuted
            )
        }

        // Source chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(allSources, key = { it.id }) { src ->
                val health = sourceHealth[src.id]
                val dotColor = when {
                    health == null -> p.inkSubtle
                    health.reachable -> p.ok
                    else -> p.danger
                }
                FlatMetaChip(
                    label = "${src.name} (${if (src.mediaType == "novel") "Novel" else "Manga"})",
                    selected = activeSourceId == src.id,
                    onClick = { activeSourceId = src.id },
                    leading = { StaticStatusDot(color = dotColor) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search ${SourceClient.getSource(activeSourceId)?.name ?: ""}") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = p.inkMuted) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                            loadFeed(activeSourceId, "")
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = p.inkMuted)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { loadFeed(activeSourceId, searchQuery) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.accent,
                    unfocusedBorderColor = p.hairline,
                    focusedTextColor = p.ink,
                    unfocusedTextColor = p.ink,
                    focusedContainerColor = p.surface,
                    unfocusedContainerColor = p.surface
                ),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { loadFeed(activeSourceId, searchQuery) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.accent,
                    contentColor = p.onAccent
                ),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.height(52.dp)
            ) {
                Text("Go", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(8.dp))

        // Filter Chips Row (Comic Type / Status / Genre / Hide MTL-AI)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isNovelSource) {
                items(comicTypeOptions) { (value, label) ->
                    FlatMetaChip(
                        label = label,
                        selected = filterComicType == value,
                        onClick = { filterComicType = value }
                    )
                }
            } else {
                item {
                    FlatMetaChip(
                        label = if (excludeAiMtl) "MTL / AI Hidden" else "Hide MTL / AI",
                        selected = excludeAiMtl,
                        onClick = { excludeAiMtl = !excludeAiMtl }
                    )
                }
            }
            items(statusOptions) { (value, label) ->
                if (value.isNotEmpty()) {
                    FlatMetaChip(
                        label = label,
                        selected = filterStatus == value,
                        onClick = { filterStatus = if (filterStatus == value) "" else value }
                    )
                }
            }
            items(genreOptions.filter { it.isNotEmpty() }) { genre ->
                FlatMetaChip(
                    label = genre,
                    selected = filterGenre == genre,
                    onClick = { filterGenre = if (filterGenre == genre) "" else genre }
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        HairlineDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = activeQueryLabel,
                style = MaterialTheme.typography.labelMedium,
                color = p.inkMuted
            )
            if (!isLoading && results.isNotEmpty()) {
                Text(
                    text = "${results.size} titles",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkSubtle
                )
            }
        }

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Fetching from ${SourceClient.getSource(activeSourceId)?.name ?: activeSourceId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                    }
                }
            }

            errorMsg != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.surface)
                        .border(1.dp, p.danger.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Source unavailable",
                        style = MaterialTheme.typography.titleSmall,
                        color = p.danger,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(p.elevated)
                                .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                                .clickable { loadFeed(activeSourceId, searchQuery) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Retry", style = MaterialTheme.typography.labelMedium, color = p.ink)
                        }
                        if (activeSourceId != SourceClient.DEFAULT_MANGA_SOURCE) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(p.accent)
                                    .clickable { activeSourceId = SourceClient.DEFAULT_MANGA_SOURCE }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    "Use WeebCentral",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = p.onAccent
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(p.accent)
                                    .clickable { activeSourceId = SourceClient.DEFAULT_NOVEL_SOURCE }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    "Use NovelBuddy",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = p.onAccent
                                )
                            }
                        }
                    }
                }
            }

            results.isEmpty() -> {
                EmptyStateView(
                    title = "No results found",
                    description = "Try a different keyword or switch to another source chip above."
                )
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(results, key = { "${it.sourceId}:${it.externalId}" }) { res ->
                        val saved = "${res.sourceId}:${res.externalId}" in libraryIds
                        SeriesCoverCard(
                            title = res.title,
                            coverUrl = res.coverUrl,
                            sourceId = res.sourceId,
                            mediaType = res.mediaType,
                            subtitle = if (saved) "In Library" else res.author,
                            onClick = { onSelectResult(res) }
                        )
                    }
                }
            }
        }
    }
}
