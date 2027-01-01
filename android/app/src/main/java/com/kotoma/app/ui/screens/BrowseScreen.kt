package com.kotoma.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.kotoma.app.data.BrowseFilters
import com.kotoma.app.data.SourceHealth
import com.kotoma.app.data.SourceSeries
import com.kotoma.app.sources.SourceClient
import com.kotoma.app.ui.components.EmptyStateView
import com.kotoma.app.ui.components.FlatMetaChip
import com.kotoma.app.ui.components.HairlineDivider
import com.kotoma.app.ui.components.SegmentedPill
import com.kotoma.app.ui.components.SeriesCoverCard
import com.kotoma.app.ui.components.StaticStatusDot
import com.kotoma.app.ui.components.sourceDisplayName
import com.kotoma.app.ui.theme.KotomaTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowseScreen(
    libraryIds: Set<String>,
    sourceHealth: Map<String, SourceHealth>,
    dataSaver: Boolean = false,
    initialQuery: String = "",
    onConsumedInitialQuery: () -> Unit = {},
    onHealthUpdated: (SourceHealth) -> Unit,
    onSelectResult: (SourceSeries) -> Unit
) {
    val p = KotomaTheme.palette
    val scope = rememberCoroutineScope()
    val allSources = remember { SourceClient.listSources() }
    val mangaSources = remember(allSources) { allSources.filter { it.mediaType == "manga" } }
    val novelSources = remember(allSources) { allSources.filter { it.mediaType == "novel" } }

    var activeSourceId by remember { mutableStateOf(SourceClient.DEFAULT_MANGA_SOURCE) }
    var sourceDropdownOpen by remember { mutableStateOf(false) }
    var filterSheetOpen by remember { mutableStateOf(false) }
    var searchScopeIdx by remember { mutableIntStateOf(0) } // 0 = This Source, 1 = All Sources
    var checkingHealth by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<SourceSeries>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Filter state (full parity with Windows!)
    var filterComicType by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("") }
    var filterGenre by remember { mutableStateOf("") }
    var filterSort by remember { mutableStateOf("popular") }
    var excludeAiMtl by remember { mutableStateOf(false) }

    val currentSource = SourceClient.getSource(activeSourceId)
    val isNovelSource = currentSource?.mediaType == "novel"

    val comicTypeOptions = listOf(
        "" to "All Types",
        "Manga" to "Manga",
        "Manhwa" to "Manhwa",
        "Manhua" to "Manhua",
        "OEL" to "OEL"
    )
    val statusOptions = listOf(
        "" to "Any Status",
        "ongoing" to "Ongoing",
        "completed" to "Completed",
        "hiatus" to "Hiatus",
        "canceled" to "Canceled"
    )
    val sortOptions = listOf(
        "popular" to "Popular",
        "latest" to "Latest Updated",
        "newest" to "Recently Added",
        "alphabet" to "Alphabetical"
    )
    val genreOptions = if (isNovelSource) {
        listOf(
            "Action", "Adventure", "Comedy", "Drama", "Eastern", "Fantasy", "Game",
            "Gender Bender", "Harem", "Historical", "Horror", "Josei", "Martial Arts",
            "Mature", "Mecha", "Military", "Modern Life", "Mystery", "Psychological",
            "Reincarnation", "Romance", "School Life", "Sci-fi", "Seinen", "Shoujo",
            "Shounen", "Slice of Life", "Sports", "Supernatural", "System", "Tragedy", "Xuanhuan"
        )
    } else {
        listOf(
            "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Harem", "Historical",
            "Horror", "Isekai", "Josei", "Martial Arts", "Mecha", "Mystery", "Psychological",
            "Romance", "School Life", "Sci-fi", "Seinen", "Shoujo", "Shounen", "Slice of Life",
            "Sports", "Supernatural", "Thriller", "Tragedy"
        )
    }

    val activeFilterCount = listOfNotNull(
        filterComicType.takeIf { !isNovelSource && it.isNotBlank() },
        filterStatus.takeIf { it.isNotBlank() },
        filterGenre.takeIf { it.isNotBlank() },
        "mtl".takeIf { isNovelSource && excludeAiMtl }
    ).size

    fun buildFilters(): BrowseFilters = BrowseFilters(
        comicType = if (!isNovelSource) filterComicType else "",
        status = filterStatus,
        genre = filterGenre,
        sort = filterSort,
        excludeAiMtl = isNovelSource && excludeAiMtl
    )

    fun loadFeed(sourceId: String, query: String, reset: Boolean = true) {
        scope.launch {
            val targetPage = if (reset) 1 else page + 1
            if (reset) {
                page = 1
                isLoading = true
                errorMsg = null
                activeQuery = query.trim()
            } else {
                isLoadingMore = true
            }
            val start = System.currentTimeMillis()
            val filters = buildFilters()

            if (searchScopeIdx == 1 && query.isNotBlank()) {
                val merged = coroutineScope {
                    allSources.map { src ->
                        async {
                            SourceClient.search(src.id, query.trim(), targetPage, filters).getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }
                if (reset) {
                    results = merged.distinctBy { "${it.sourceId}:${it.externalId}" }
                } else {
                    results = (results + merged).distinctBy { "${it.sourceId}:${it.externalId}" }
                }
                page = targetPage
                hasMore = merged.size >= 12
                if (results.isEmpty()) errorMsg = "No titles returned from any source."
            } else {
                val outcome = if (query.isBlank()) {
                    SourceClient.getPopular(sourceId, targetPage, filters)
                } else {
                    SourceClient.search(sourceId, query.trim(), targetPage, filters)
                }
                val elapsed = System.currentTimeMillis() - start
                outcome.onSuccess { list ->
                    if (reset) {
                        results = list
                    } else {
                        results = (results + list).distinctBy { "${it.sourceId}:${it.externalId}" }
                    }
                    page = targetPage
                    hasMore = list.size >= 10
                    onHealthUpdated(
                        SourceHealth(
                            sourceId = sourceId,
                            reachable = true,
                            latencyMs = elapsed,
                            message = "${list.size} items loaded"
                        )
                    )
                }.onFailure { err ->
                    if (reset) results = emptyList()
                    hasMore = false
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
            }
            isLoading = false
            isLoadingMore = false
        }
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            searchQuery = initialQuery
            searchScopeIdx = 1
            onConsumedInitialQuery()
            loadFeed(activeSourceId, initialQuery, true)
        }
    }

    LaunchedEffect(activeSourceId, filterComicType, filterStatus, filterGenre, filterSort, excludeAiMtl) {
        if (initialQuery.isBlank()) {
            loadFeed(activeSourceId, searchQuery, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
    ) {
        // Header + Source Switcher Dropdown
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Browse",
                    style = MaterialTheme.typography.headlineMedium,
                    color = p.ink
                )
                Text(
                    text = "${currentSource?.name ?: activeSourceId} / ${results.size} titles",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
            }

            Box {
                val curHealth = sourceHealth[activeSourceId]
                val dotColor = when {
                    curHealth == null -> p.inkSubtle
                    curHealth.reachable -> p.ok
                    else -> p.danger
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.surface)
                        .border(1.dp, p.hairline, RoundedCornerShape(8.dp))
                        .clickable { sourceDropdownOpen = true }
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    StaticStatusDot(color = dotColor)
                    Text(
                        text = currentSource?.name ?: activeSourceId,
                        style = MaterialTheme.typography.labelMedium,
                        color = p.ink,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Choose source",
                        tint = p.inkMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = sourceDropdownOpen,
                    onDismissRequest = { sourceDropdownOpen = false },
                    modifier = Modifier
                        .background(p.surface)
                        .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                ) {
                    Text(
                        text = "MANGA",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.inkSubtle,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    mangaSources.forEach { src ->
                        val h = sourceHealth[src.id]
                        val dot = when {
                            h == null -> p.inkSubtle
                            h.reachable -> p.ok
                            else -> p.danger
                        }
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StaticStatusDot(color = dot)
                                    Text(src.name, color = p.ink)
                                    if (src.id == activeSourceId) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = p.accent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            },
                            onClick = {
                                activeSourceId = src.id
                                searchScopeIdx = 0
                                filterGenre = ""
                                sourceDropdownOpen = false
                            }
                        )
                    }
                    HairlineDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "LIGHT NOVELS & BOOKS",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.inkSubtle,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    novelSources.forEach { src ->
                        val h = sourceHealth[src.id]
                        val dot = when {
                            h == null -> p.inkSubtle
                            h.reachable -> p.ok
                            else -> p.danger
                        }
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StaticStatusDot(color = dot)
                                    Text(src.name, color = p.ink)
                                    if (src.id == activeSourceId) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = p.accent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            },
                            onClick = {
                                activeSourceId = src.id
                                searchScopeIdx = 0
                                filterGenre = ""
                                sourceDropdownOpen = false
                            }
                        )
                    }
                    HairlineDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = p.inkMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    if (checkingHealth) "Checking..." else "Check All Sources",
                                    color = p.inkMuted
                                )
                            }
                        },
                        enabled = !checkingHealth,
                        onClick = {
                            scope.launch {
                                checkingHealth = true
                                for (src in allSources) {
                                    onHealthUpdated(SourceClient.checkHealth(src.id))
                                }
                                checkingHealth = false
                            }
                        }
                    )
                }
            }
        }

        // Search Bar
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
                placeholder = { Text("Search ${currentSource?.name ?: ""}...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = p.inkMuted) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                            loadFeed(activeSourceId, "", true)
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = p.inkMuted)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { loadFeed(activeSourceId, searchQuery, true) }),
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
                onClick = { loadFeed(activeSourceId, searchQuery, true) },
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

        Spacer(Modifier.height(10.dp))

        // Scope Toggle + Filters Dropdown Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SegmentedPill(
                options = listOf("This Source", "All Sources"),
                selectedIndex = searchScopeIdx,
                onSelect = { searchScopeIdx = it },
                modifier = Modifier.weight(1f)
            )

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (activeFilterCount > 0) p.accentSoft else p.surface)
                    .border(
                        1.dp,
                        if (activeFilterCount > 0) p.accent else p.hairline,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { filterSheetOpen = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "Filters",
                    tint = if (activeFilterCount > 0) p.accent else p.inkMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters",
                    style = MaterialTheme.typography.labelMedium,
                    color = p.ink,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        HairlineDivider()

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (searchScopeIdx == 1) "Searching all sources" else "Fetching from ${currentSource?.name ?: activeSourceId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                    }
                }
            }

            errorMsg != null && results.isEmpty() -> {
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
                        FlatMetaChip(
                            label = "Retry",
                            onClick = { loadFeed(activeSourceId, searchQuery, true) }
                        )
                        val fallback = if (isNovelSource) SourceClient.DEFAULT_NOVEL_SOURCE else SourceClient.DEFAULT_MANGA_SOURCE
                        if (activeSourceId != fallback) {
                            FlatMetaChip(
                                label = "Switch to ${SourceClient.getSource(fallback)?.name ?: fallback}",
                                selected = true,
                                onClick = { activeSourceId = fallback }
                            )
                        }
                    }
                }
            }

            results.isEmpty() -> {
                EmptyStateView(
                    title = "No titles matched",
                    description = "Try broadening your search, genre, status, or switch sources.",
                    actionLabel = if (activeFilterCount > 0) "Clear Filters" else null,
                    onAction = if (activeFilterCount > 0) {
                        {
                            filterComicType = ""
                            filterStatus = ""
                            filterGenre = ""
                            filterSort = "popular"
                            excludeAiMtl = false
                        }
                    } else null
                )
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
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
                            subtitle = if (saved) "In Library" else sourceDisplayName(res.sourceId),
                            dataSaver = dataSaver,
                            onClick = { onSelectResult(res) }
                        )
                    }
                    if (hasMore) {
                        item(span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(p.surface)
                                        .border(1.dp, p.hairline, RoundedCornerShape(8.dp))
                                        .clickable(enabled = !isLoadingMore) {
                                            loadFeed(activeSourceId, activeQuery, false)
                                        }
                                        .padding(horizontal = 20.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = if (isLoadingMore) "Loading..." else "Load More",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = p.ink
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Filter ModalBottomSheet (full dropdown parity with Desktop!)
    if (filterSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { filterSheetOpen = false },
            sheetState = sheetState,
            containerColor = p.surface,
            contentColor = p.ink
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Browse Filters",
                        style = MaterialTheme.typography.titleMedium,
                        color = p.ink,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = {
                        filterComicType = ""
                        filterStatus = ""
                        filterGenre = ""
                        filterSort = "popular"
                        excludeAiMtl = false
                    }) {
                        Text("Reset", color = p.inkMuted)
                    }
                }

                // Sort
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sort Order", style = MaterialTheme.typography.labelMedium, color = p.inkMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sortOptions.forEach { (value, label) ->
                            FlatMetaChip(
                                label = label,
                                selected = filterSort == value,
                                onClick = { filterSort = value }
                            )
                        }
                    }
                }

                // Comic Type (Manga only)
                if (!isNovelSource) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Type", style = MaterialTheme.typography.labelMedium, color = p.inkMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            comicTypeOptions.forEach { (value, label) ->
                                FlatMetaChip(
                                    label = label,
                                    selected = filterComicType == value,
                                    onClick = { filterComicType = value }
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hide MTL / AI Novels", style = MaterialTheme.typography.bodyMedium, color = p.ink)
                            Text(
                                "Filter out machine-translated or AI-generated entries.",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.inkMuted
                            )
                        }
                        Switch(
                            checked = excludeAiMtl,
                            onCheckedChange = { excludeAiMtl = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = p.accent)
                        )
                    }
                }

                // Status
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Status", style = MaterialTheme.typography.labelMedium, color = p.inkMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        statusOptions.forEach { (value, label) ->
                            FlatMetaChip(
                                label = label,
                                selected = filterStatus == value,
                                onClick = { filterStatus = value }
                            )
                        }
                    }
                }

                // Genre
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Genre", style = MaterialTheme.typography.labelMedium, color = p.inkMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlatMetaChip(
                            label = "All Genres",
                            selected = filterGenre.isBlank(),
                            onClick = { filterGenre = "" }
                        )
                        genreOptions.forEach { genre ->
                            FlatMetaChip(
                                label = genre,
                                selected = filterGenre == genre,
                                onClick = { filterGenre = if (filterGenre == genre) "" else genre }
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        filterSheetOpen = false
                        loadFeed(activeSourceId, searchQuery, true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.accent,
                        contentColor = p.onAccent
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text("Apply Filters", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
