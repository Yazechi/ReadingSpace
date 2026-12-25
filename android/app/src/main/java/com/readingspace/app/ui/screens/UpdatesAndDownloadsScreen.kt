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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.readingspace.app.data.DownloadItem
import com.readingspace.app.data.DownloadsData
import com.readingspace.app.data.UpdateEntry
import com.readingspace.app.data.UpdatesData
import com.readingspace.app.sources.SourceClient
import com.readingspace.app.ui.components.EmptyStateView
import com.readingspace.app.ui.components.HairlineDivider
import com.readingspace.app.ui.components.HoldToConfirmButton
import com.readingspace.app.ui.components.SegmentedPill
import com.readingspace.app.ui.components.formatBytes
import com.readingspace.app.ui.components.formatTimestamp
import com.readingspace.app.ui.components.sourceDisplayName
import com.readingspace.app.ui.theme.ReadingSpaceTheme

@Composable
fun UpdatesAndDownloadsScreen(
    updates: UpdatesData,
    isCheckingUpdates: Boolean,
    downloads: DownloadsData,
    totalStorageBytes: Long,
    onCheckUpdates: () -> Unit,
    onOpenUpdate: (UpdateEntry) -> Unit,
    onOpenDownload: (DownloadItem) -> Unit,
    onRetryDownload: (DownloadItem) -> Unit,
    onDeleteDownload: (DownloadItem) -> Unit,
    onPurgeAllDownloads: () -> Unit
) {
    val p = ReadingSpaceTheme.palette
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) } // 0 = Updates, 1 = Downloads

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (tab == 0) "Updates" else "Downloads",
                    style = MaterialTheme.typography.headlineMedium,
                    color = p.ink
                )
                Text(
                    text = if (tab == 0) {
                        "Last checked: ${formatTimestamp(updates.lastCheckedAt)}"
                    } else {
                        "${downloads.items.count { it.status == "completed" }} offline / ${formatBytes(totalStorageBytes)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
            }
            if (tab == 0) {
                IconButton(
                    enabled = !isCheckingUpdates,
                    onClick = onCheckUpdates
                ) {
                    if (isCheckingUpdates) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = p.accent)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh library updates",
                            tint = p.ink
                        )
                    }
                }
            }
        }

        SegmentedPill(
            options = listOf("Updates (${updates.items.size})", "Downloads (${downloads.items.size})"),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        )

        Spacer(Modifier.height(6.dp))
        HairlineDivider()

        if (tab == 0) {
            if (updates.items.isEmpty()) {
                EmptyStateView(
                    title = "No chapter updates yet",
                    description = "Tap Refresh to check saved series for new chapters.",
                    actionLabel = if (isCheckingUpdates) "Checking..." else "Check Now",
                    onAction = { if (!isCheckingUpdates) onCheckUpdates() }
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(updates.items, key = { it.id }) { entry ->
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenUpdate(entry) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = remember(entry.coverUrl, entry.sourceId) {
                                        SourceClient.buildImageRequest(context, entry.coverUrl, sourceId = entry.sourceId)
                                    },
                                    contentDescription = entry.seriesTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(42.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(p.elevated)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.seriesTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = p.ink,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.chapterTitle.ifBlank { "Chapter ${entry.chapterNumber}" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = p.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${sourceDisplayName(entry.sourceId)} / ${formatTimestamp(entry.foundAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = p.inkSubtle
                                    )
                                }
                            }
                            HairlineDivider()
                        }
                    }
                }
            }
        } else {
            // Downloads queue + storage bar
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Offline Storage",
                            style = MaterialTheme.typography.labelMedium,
                            color = p.inkMuted
                        )
                        Text(
                            text = formatBytes(totalStorageBytes),
                            style = MaterialTheme.typography.titleMedium,
                            color = p.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (downloads.items.isNotEmpty() || totalStorageBytes > 0L) {
                        HoldToConfirmButton(
                            label = "Hold to Purge All",
                            holdingLabel = "Purging...",
                            onConfirmed = onPurgeAllDownloads
                        )
                    }
                }
                HairlineDivider()

                if (downloads.items.isEmpty()) {
                    EmptyStateView(
                        title = "Queue is empty",
                        description = "Tap the download icon beside any chapter in Series Detail to cache it for offline reading."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(downloads.items.sortedByDescending { it.updatedAt }, key = { it.id }) { item ->
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = item.status == "completed") {
                                            onOpenDownload(item)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.seriesTitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = p.ink,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.chapterTitle.ifBlank { "Chapter ${item.chapterNumber}" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = p.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        val statusText = when (item.status) {
                                            "completed" -> "Completed / ${formatBytes(item.sizeBytes)}"
                                            "downloading" -> "Downloading ${(item.progress * 100).toInt()}%"
                                            "failed" -> "Failed: ${item.error ?: "network error"}"
                                            else -> "Queued"
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when (item.status) {
                                                "completed" -> p.ok
                                                "failed" -> p.danger
                                                "downloading" -> p.accent
                                                else -> p.inkSubtle
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.status == "downloading") {
                                            Spacer(Modifier.height(6.dp))
                                            LinearProgressIndicator(
                                                progress = { item.progress.coerceIn(0f, 1f) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(2.dp)),
                                                color = p.accent,
                                                trackColor = p.hairline
                                            )
                                        }
                                    }

                                    if (item.status == "failed") {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(p.elevated)
                                                .border(1.dp, p.hairline, RoundedCornerShape(4.dp))
                                                .clickable { onRetryDownload(item) }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text("Retry", style = MaterialTheme.typography.labelSmall, color = p.ink)
                                        }
                                        Spacer(Modifier.width(6.dp))
                                    }

                                    IconButton(
                                        onClick = { onDeleteDownload(item) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete download",
                                            tint = p.inkMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                HairlineDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}
