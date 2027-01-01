package com.kotoma.app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kotoma.app.data.DownloadItem
import com.kotoma.app.data.ProgressData
import com.kotoma.app.data.Series
import com.kotoma.app.data.SourceChapter
import com.kotoma.app.data.SourceSeries
import com.kotoma.app.data.downloadKey
import com.kotoma.app.data.progressKey
import com.kotoma.app.sources.SourceClient
import com.kotoma.app.ui.components.FlatMetaChip
import com.kotoma.app.ui.components.HairlineDivider
import com.kotoma.app.ui.components.SectionHeader
import com.kotoma.app.ui.components.SegmentedPill
import com.kotoma.app.ui.components.sourceDisplayName
import com.kotoma.app.ui.theme.KotomaTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeriesDetailScreen(
    series: Series,
    isInLibrary: Boolean,
    allCollections: List<String>,
    progress: ProgressData,
    downloads: Map<String, DownloadItem>,
    dataSaver: Boolean = false,
    onBack: () -> Unit,
    onAddToLibrary: (Series) -> Unit,
    onRemoveFromLibrary: (Series) -> Unit,
    onUpdateSeries: (Series) -> Unit,
    onReadChapter: (Series, SourceChapter, List<SourceChapter>) -> Unit,
    onToggleChapterRead: (Series, SourceChapter, Boolean) -> Unit,
    onDownloadChapter: (Series, SourceChapter) -> Unit,
    onDeleteChapterDownload: (Series, SourceChapter) -> Unit,
    onSearchElsewhere: (String) -> Unit = {}
) {
    val p = KotomaTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BackHandler(onBack = onBack)

    var enriched by remember(series.id) { mutableStateOf(series) }
    var chapters by remember(series.id) { mutableStateOf<List<SourceChapter>>(emptyList()) }
    var isLoading by remember(series.id) { mutableStateOf(true) }
    var errorMsg by remember(series.id) { mutableStateOf<String?>(null) }
    var sortDescending by remember { mutableStateOf(true) }
    var chapterFilterIdx by remember { mutableIntStateOf(0) } // 0=All, 1=Unread, 2=Downloaded
    var synopsisExpanded by remember { mutableStateOf(false) }
    var showCollectionsDialog by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }

    fun loadDetails() {
        scope.launch {
            isLoading = true
            errorMsg = null
            // Enrich metadata in parallel with chapters fetch
            launch {
                val base = SourceSeries(
                    externalId = series.externalId,
                    sourceId = series.sourceId,
                    title = series.title,
                    author = series.author,
                    coverUrl = series.coverUrl,
                    synopsis = series.synopsis,
                    status = series.status,
                    mediaType = series.mediaType,
                    tags = series.tags
                )
                SourceClient.enrichSeries(base).onSuccess { res ->
                    val updated = enriched.copy(
                        author = res.author.ifBlank { enriched.author },
                        coverUrl = res.coverUrl.ifBlank { enriched.coverUrl },
                        synopsis = res.synopsis.ifBlank { enriched.synopsis },
                        status = res.status.ifBlank { enriched.status },
                        tags = res.tags.ifEmpty { enriched.tags }
                    )
                    enriched = updated
                    if (isInLibrary) onUpdateSeries(updated)
                }
            }
            SourceClient.getChapters(series.sourceId, series.externalId)
                .onSuccess { list ->
                    chapters = list
                    if (isInLibrary && list.isNotEmpty()) {
                        val readCount = list.count { ch ->
                            progress.items[progressKey(series.id, ch.id)]?.completed == true
                        }
                        val unread = (list.size - readCount).coerceAtLeast(0)
                        val updated = enriched.copy(totalChapters = list.size, unreadCount = unread)
                        enriched = updated
                        onUpdateSeries(updated)
                    }
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "Unable to load chapters."
                }
            isLoading = false
        }
    }

    LaunchedEffect(series.id) {
        loadDetails()
    }

    val sortedChapters = remember(chapters, sortDescending, chapterFilterIdx, progress.items, downloads) {
        val filtered = chapters.filter { ch ->
            when (chapterFilterIdx) {
                1 -> progress.items[progressKey(series.id, ch.id)]?.completed != true
                2 -> downloads[downloadKey(series.id, ch.id)]?.status == "completed"
                else -> true
            }
        }
        if (sortDescending) {
            filtered.sortedByDescending { it.number.toFloatOrNull() ?: 0f }
        } else {
            filtered.sortedBy { it.number.toFloatOrNull() ?: 0f }
        }
    }

    val resumeTarget = remember(chapters, progress.items, series.id) {
        val latest = progress.items.values
            .filter { it.seriesId == series.id }
            .maxByOrNull { it.updatedAt }
        if (latest != null) {
            chapters.find { it.id == latest.chapterId } ?: chapters.lastOrNull()
        } else {
            chapters.minByOrNull { it.number.toFloatOrNull() ?: Float.MAX_VALUE }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Masked backdrop header
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (enriched.coverUrl.isNotBlank()) {
                        AsyncImage(
                            model = remember(enriched.coverUrl, enriched.sourceId, dataSaver) {
                                SourceClient.buildImageRequest(
                                    context,
                                    enriched.coverUrl,
                                    sourceId = enriched.sourceId,
                                    dataSaver = dataSaver,
                                    maxWidth = 480,
                                    maxHeight = 720
                                )
                            },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp)
                                .alpha(0.32f)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .background(p.elevated)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        p.background.copy(alpha = 0.25f),
                                        p.background.copy(alpha = 0.85f),
                                        p.background
                                    )
                                )
                            )
                    )

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    tint = p.ink
                                )
                            }
                            if (isInLibrary) {
                                IconButton(onClick = { showRemoveDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove from library",
                                        tint = p.danger
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            AsyncImage(
                                model = remember(enriched.coverUrl, enriched.sourceId, dataSaver) {
                                    SourceClient.buildImageRequest(
                                        context,
                                        enriched.coverUrl,
                                        sourceId = enriched.sourceId,
                                        dataSaver = dataSaver,
                                        maxWidth = 360,
                                        maxHeight = 540
                                    )
                                },
                                contentDescription = enriched.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(108.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(p.elevated)
                                    .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = enriched.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = p.ink,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = enriched.author.ifBlank { sourceDisplayName(enriched.sourceId) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${sourceDisplayName(enriched.sourceId)} / ${enriched.mediaType.replaceFirstChar { it.uppercase() }} / ${enriched.status.replaceFirstChar { it.uppercase() }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.inkSubtle
                                )
                            }
                        }
                    }
                }
            }

            // Action buttons row
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val primaryLabel = when {
                            resumeTarget == null -> "No Chapters"
                            progress.items.values.any { it.seriesId == series.id } ->
                                "Resume Ch. ${resumeTarget.number}"
                            else -> "Start Reading"
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (resumeTarget != null) p.accent else p.elevated)
                                .clickable(enabled = resumeTarget != null) {
                                    resumeTarget?.let { onReadChapter(enriched, it, sortedChapters.reversed()) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = primaryLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (resumeTarget != null) p.onAccent else p.inkSubtle,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isInLibrary) p.elevated else p.surface)
                                .border(1.dp, if (isInLibrary) p.accent else p.hairline, RoundedCornerShape(6.dp))
                                .clickable {
                                    if (isInLibrary) {
                                        showCollectionsDialog = true
                                    } else {
                                        onAddToLibrary(enriched.copy(totalChapters = chapters.size, unreadCount = chapters.size))
                                    }
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isInLibrary) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                    contentDescription = null,
                                    tint = if (isInLibrary) p.accent else p.ink,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isInLibrary) "Saved" else "Add",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = p.ink
                                )
                            }
                        }

                        if (isInLibrary) {
                            IconButton(
                                onClick = {
                                    val updated = enriched.copy(favorite = !enriched.favorite)
                                    enriched = updated
                                    onUpdateSeries(updated)
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(p.elevated)
                                    .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                            ) {
                                Icon(
                                    imageVector = if (enriched.favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (enriched.favorite) p.accent else p.inkMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { showCollectionsDialog = true },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(p.elevated)
                                    .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = "Collections",
                                    tint = p.inkMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (enriched.synopsis.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = enriched.synopsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted,
                            maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { synopsisExpanded = !synopsisExpanded }
                        )
                    }

                    if (enriched.tags.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            enriched.tags.forEach { tag ->
                                FlatMetaChip(label = tag)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlatMetaChip(
                            label = "Other Sources",
                            onClick = { onSearchElsewhere(enriched.title) },
                            leading = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = p.inkMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                        if (chapters.isNotEmpty()) {
                            FlatMetaChip(
                                label = "Download Next 5",
                                onClick = {
                                    chapters
                                        .sortedBy { it.number.toFloatOrNull() ?: 0f }
                                        .filter { ch ->
                                            val isRead = progress.items[progressKey(series.id, ch.id)]?.completed == true
                                            val isDl = downloads[downloadKey(series.id, ch.id)]?.status == "completed"
                                            !isRead && !isDl
                                        }
                                        .take(5)
                                        .forEach { ch -> onDownloadChapter(enriched, ch) }
                                },
                                leading = {
                                    Icon(
                                        imageVector = Icons.Outlined.Download,
                                        contentDescription = null,
                                        tint = p.inkMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }
                HairlineDivider()
            }

            // Chapter list header
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = "${sortedChapters.size} Chapters",
                            modifier = Modifier.weight(1f)
                        )
                        FlatMetaChip(
                            label = if (sortDescending) "Newest" else "Oldest",
                            onClick = { sortDescending = !sortDescending },
                            leading = {
                                Icon(
                                    imageVector = Icons.Outlined.SwapVert,
                                    contentDescription = null,
                                    tint = p.inkMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                    SegmentedPill(
                        options = listOf("All", "Unread", "Downloaded"),
                        selectedIndex = chapterFilterIdx,
                        onSelect = { chapterFilterIdx = it }
                    )
                }
                HairlineDivider()
            }

            when {
                isLoading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp)
                        }
                    }
                }

                errorMsg != null -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = p.danger
                            )
                            TextButton(onClick = { loadDetails() }) {
                                Text("Retry", color = p.accent)
                            }
                        }
                    }
                }

                sortedChapters.isEmpty() -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No chapters listed by this source.",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.inkMuted
                            )
                        }
                    }
                }

                else -> {
                    items(sortedChapters, key = { it.id }) { ch ->
                        val chProg = progress.items[progressKey(series.id, ch.id)]
                        val isRead = chProg?.completed == true
                        val dl = downloads[downloadKey(series.id, ch.id)]
                        val isDownloaded = dl?.status == "completed"
                        val isDownloading = dl?.status == "downloading" || dl?.status == "queued"

                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onReadChapter(
                                            enriched,
                                            ch,
                                            chapters.sortedBy { it.number.toFloatOrNull() ?: 0f }
                                        )
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.title.ifBlank { "Chapter ${ch.number}" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isRead) p.inkSubtle else p.ink,
                                        fontWeight = if (isRead) FontWeight.Normal else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaParts = buildList {
                                        if (ch.publishedAt.isNotBlank()) add(ch.publishedAt)
                                        if (ch.scanlator.isNotBlank()) add(ch.scanlator)
                                        if (chProg != null && !isRead && chProg.currentPage > 0) {
                                            add("Page ${chProg.currentPage + 1}")
                                        }
                                        if (isDownloaded) add("Offline")
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = metaParts.joinToString(" / "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = p.inkSubtle,
                                            maxLines = 1
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { onToggleChapterRead(enriched, ch, !isRead) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isRead) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                        contentDescription = if (isRead) "Mark unread" else "Mark read",
                                        tint = if (isRead) p.ok else p.inkSubtle,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (isDownloaded) {
                                            onDeleteChapterDownload(enriched, ch)
                                        } else if (!isDownloading) {
                                            onDownloadChapter(enriched, ch)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    when {
                                        isDownloading -> CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = p.accent
                                        )
                                        isDownloaded -> Icon(
                                            imageVector = Icons.Outlined.DownloadDone,
                                            contentDescription = "Delete offline chapter",
                                            tint = p.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        else -> Icon(
                                            imageVector = Icons.Outlined.Download,
                                            contentDescription = "Download chapter",
                                            tint = p.inkMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            HairlineDivider()
                        }
                    }
                }
            }
        }
    }

    if (showCollectionsDialog) {
        AlertDialog(
            onDismissRequest = { showCollectionsDialog = false },
            containerColor = p.surface,
            titleContentColor = p.ink,
            title = { Text("Collections") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    allCollections.forEach { col ->
                        val checked = col in enriched.collections
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val next = if (checked) {
                                        enriched.collections - col
                                    } else {
                                        (enriched.collections + col).distinct()
                                    }
                                    val updated = enriched.copy(collections = next)
                                    enriched = updated
                                    onUpdateSeries(updated)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(checkedColor = p.accent)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(text = col, color = p.ink, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollectionsDialog = false }) {
                    Text("Done", color = p.accent)
                }
            }
        )
    }

    if (showRemoveDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            containerColor = p.surface,
            titleContentColor = p.ink,
            textContentColor = p.inkMuted,
            title = { Text("Remove from Library") },
            text = { Text("Remove \"${enriched.title}\" from your library? Offline chapters remain until purged in Downloads.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemoveDialog = false
                        onRemoveFromLibrary(enriched)
                        onBack()
                    }
                ) {
                    Text("Remove", color = p.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDialog = false }) {
                    Text("Cancel", color = p.inkMuted)
                }
            }
        )
    }
}
