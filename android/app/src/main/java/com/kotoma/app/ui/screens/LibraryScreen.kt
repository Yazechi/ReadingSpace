package com.kotoma.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kotoma.app.data.ChapterProgress
import com.kotoma.app.data.LibraryData
import com.kotoma.app.data.ProgressData
import com.kotoma.app.data.Series
import com.kotoma.app.sources.SourceClient
import com.kotoma.app.ui.components.EmptyStateView
import com.kotoma.app.ui.components.FlatMetaChip
import com.kotoma.app.ui.components.HairlineDivider
import com.kotoma.app.ui.components.SectionHeader
import com.kotoma.app.ui.components.SegmentedPill
import com.kotoma.app.ui.components.SeriesCoverCard
import com.kotoma.app.ui.components.sourceDisplayName
import com.kotoma.app.ui.theme.KotomaTheme

@Composable
fun LibraryScreen(
    library: LibraryData,
    progress: ProgressData,
    dataSaver: Boolean = false,
    onOpenSeries: (Series) -> Unit,
    onResumeSeries: (Series, ChapterProgress) -> Unit,
    onAddCollection: (String) -> Unit,
    onNavigateBrowse: () -> Unit
) {
    val p = KotomaTheme.palette
    val context = LocalContext.current
    var mediaTab by remember { mutableIntStateOf(0) } // 0=All, 1=Manga, 2=Novels
    var selectedCollection by remember { mutableStateOf("All") }
    var unreadOnly by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf("recent") } // recent | title | added | unread
    var sortMenuOpen by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showNewCollectionDialog by remember { mutableStateOf(false) }
    var newCollectionName by remember { mutableStateOf("") }

    val sortLabels = mapOf(
        "recent" to "Recently Read",
        "title" to "Title",
        "added" to "Date Added",
        "unread" to "Unread Count"
    )

    val seriesById = remember(library.series) { library.series.associateBy { it.id } }

    val continueReading = remember(progress, seriesById) {
        progress.history.mapNotNull { seriesId ->
            val s = seriesById[seriesId] ?: return@mapNotNull null
            val latest = progress.items.values
                .filter { it.seriesId == seriesId }
                .maxByOrNull { it.updatedAt } ?: return@mapNotNull null
            s to latest
        }.take(10)
    }

    val filtered = remember(library.series, mediaTab, selectedCollection, unreadOnly, sortBy, query) {
        val base = library.series.filter { s ->
            val mediaMatch = when (mediaTab) {
                1 -> s.mediaType == "manga"
                2 -> s.mediaType == "novel"
                else -> true
            }
            val collectionMatch = when (selectedCollection) {
                "All" -> true
                "Favorites" -> s.favorite
                else -> selectedCollection in s.collections
            }
            val unreadMatch = !unreadOnly || s.unreadCount > 0
            val q = query.trim().lowercase()
            val queryMatch = q.isEmpty() ||
                s.title.lowercase().contains(q) ||
                s.author.lowercase().contains(q) ||
                s.tags.any { it.lowercase().contains(q) }
            mediaMatch && collectionMatch && unreadMatch && queryMatch
        }
        when (sortBy) {
            "title" -> base.sortedBy { it.title.lowercase() }
            "added" -> base.sortedByDescending { it.addedAt }
            "unread" -> base.sortedByDescending { it.unreadCount }
            else -> base.sortedByDescending { s ->
                progress.items.values.filter { it.seriesId == s.id }.maxOfOrNull { it.updatedAt } ?: s.updatedAt
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = p.ink
                )
                Text(
                    text = "${library.series.size} saved / ${library.collections.size} collections",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(
                            imageVector = Icons.Outlined.SwapVert,
                            contentDescription = "Sort library",
                            tint = p.ink
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                        modifier = Modifier
                            .background(p.surface)
                            .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                    ) {
                        sortLabels.forEach { (key, label) ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(label, color = p.ink)
                                        if (sortBy == key) {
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
                                    sortBy = key
                                    sortMenuOpen = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = {
                    searchExpanded = !searchExpanded
                    if (!searchExpanded) query = ""
                }) {
                    Icon(
                        imageVector = if (searchExpanded) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = "Filter library",
                        tint = p.ink
                    )
                }
            }
        }

        AnimatedVisibility(visible = searchExpanded, enter = fadeIn(), exit = fadeOut()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filter by title, author, or tag") },
                singleLine = true,
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.accent,
                    unfocusedBorderColor = p.hairline,
                    focusedTextColor = p.ink,
                    unfocusedTextColor = p.ink,
                    focusedContainerColor = p.surface,
                    unfocusedContainerColor = p.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        SegmentedPill(
            options = listOf("All", "Manga", "Novels"),
            selectedIndex = mediaTab,
            onSelect = { mediaTab = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        // Collection chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FlatMetaChip(
                    label = "All",
                    selected = selectedCollection == "All",
                    onClick = { selectedCollection = "All" }
                )
            }
            item {
                FlatMetaChip(
                    label = "Unread Only",
                    selected = unreadOnly,
                    onClick = { unreadOnly = !unreadOnly }
                )
            }
            item {
                FlatMetaChip(
                    label = "Favorites",
                    selected = selectedCollection == "Favorites",
                    onClick = { selectedCollection = "Favorites" }
                )
            }
            items(library.collections) { col ->
                FlatMetaChip(
                    label = col,
                    selected = selectedCollection == col,
                    onClick = { selectedCollection = col }
                )
            }
            item {
                FlatMetaChip(
                    label = "New",
                    onClick = { showNewCollectionDialog = true },
                    leading = {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = p.inkMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
            }
        }

        HairlineDivider(modifier = Modifier.padding(top = 6.dp))

        if (library.series.isEmpty()) {
            EmptyStateView(
                title = "No series saved yet",
                description = "Open Browse to search WeebCentral, MangaKatana, NovelBuddy, Gutendex, or Syosetu.",
                actionLabel = "Open Browse",
                onAction = onNavigateBrowse
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (continueReading.isNotEmpty() && selectedCollection == "All" && query.isBlank()) {
                    item(span = { GridItemSpan(3) }) {
                        Column(modifier = Modifier.padding(bottom = 8.dp)) {
                            SectionHeader(title = "Continue Reading")
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(continueReading, key = { it.first.id }) { (s, prog) ->
                                    val ratio = when {
                                        s.mediaType == "novel" -> prog.scrollPercent.coerceIn(0f, 1f)
                                        prog.totalPages > 0 -> (prog.currentPage + 1).toFloat() / prog.totalPages.toFloat()
                                        else -> 0.1f
                                    }.coerceIn(0.02f, 1f)

                                    Row(
                                        modifier = Modifier
                                            .width(236.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(p.surface)
                                            .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                                            .clickable { onResumeSeries(s, prog) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = remember(s.coverUrl, s.sourceId, dataSaver) {
                                                SourceClient.buildImageRequest(
                                                    context,
                                                    s.coverUrl,
                                                    sourceId = s.sourceId,
                                                    dataSaver = dataSaver,
                                                    maxWidth = 240,
                                                    maxHeight = 360
                                                )
                                            },
                                            contentDescription = s.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .width(46.dp)
                                                .aspectRatio(2f / 3f)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(p.elevated)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = s.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = p.ink,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = if (s.mediaType == "novel") {
                                                    "Ch. ${prog.chapterNumber} / ${(ratio * 100).toInt()}%"
                                                } else {
                                                    "Ch. ${prog.chapterNumber} / Pg ${prog.currentPage + 1}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = p.inkMuted,
                                                maxLines = 1
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(p.elevated)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .fillMaxWidth(ratio)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(p.accent)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            HairlineDivider()
                            Spacer(Modifier.height(12.dp))
                            SectionHeader(
                                title = "Shelf",
                                trailing = {
                                    Text(
                                        text = "${filtered.size} titles",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = p.inkSubtle
                                    )
                                }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        EmptyStateView(
                            title = "No matching titles",
                            description = "Adjust your filter or collection selection."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { s ->
                        SeriesCoverCard(
                            title = s.title,
                            coverUrl = s.coverUrl,
                            sourceId = s.sourceId,
                            mediaType = s.mediaType,
                            unreadCount = s.unreadCount,
                            subtitle = sourceDisplayName(s.sourceId),
                            dataSaver = dataSaver,
                            onClick = { onOpenSeries(s) }
                        )
                    }
                }
            }
        }
    }

    if (showNewCollectionDialog) {
        AlertDialog(
            onDismissRequest = { showNewCollectionDialog = false },
            containerColor = p.surface,
            titleContentColor = p.ink,
            textContentColor = p.inkMuted,
            title = { Text("New Collection") },
            text = {
                OutlinedTextField(
                    value = newCollectionName,
                    onValueChange = { newCollectionName = it },
                    placeholder = { Text("e.g. Action, Sci-Fi, Classics") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.hairline,
                        focusedTextColor = p.ink,
                        unfocusedTextColor = p.ink
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newCollectionName.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddCollection(trimmed)
                            selectedCollection = trimmed
                        }
                        newCollectionName = ""
                        showNewCollectionDialog = false
                    }
                ) {
                    Text("Create", color = p.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCollectionDialog = false }) {
                    Text("Cancel", color = p.inkMuted)
                }
            }
        )
    }
}
