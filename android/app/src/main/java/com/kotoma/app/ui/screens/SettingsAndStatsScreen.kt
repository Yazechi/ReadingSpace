package com.kotoma.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kotoma.app.data.AchievementsData
import com.kotoma.app.data.LibraryData
import com.kotoma.app.data.LocalStorage
import com.kotoma.app.data.PeerDevice
import com.kotoma.app.data.ProgressData
import com.kotoma.app.data.SettingsData
import com.kotoma.app.data.SourceHealth
import com.kotoma.app.sources.SourceClient
import com.kotoma.app.sync.LanSync
import com.kotoma.app.ui.components.HairlineDivider
import com.kotoma.app.ui.components.SectionHeader
import com.kotoma.app.ui.components.SegmentedPill
import com.kotoma.app.ui.components.StaticStatusDot
import com.kotoma.app.ui.components.formatBytes
import com.kotoma.app.ui.components.formatTimestamp
import com.kotoma.app.ui.theme.AllAppThemes
import com.kotoma.app.ui.theme.KotomaTheme
import kotlinx.coroutines.launch

@Composable
fun SettingsAndStatsScreen(
    storage: LocalStorage,
    settings: SettingsData,
    library: LibraryData,
    progress: ProgressData,
    achievements: AchievementsData,
    totalStorageBytes: Long,
    sourceHealth: Map<String, SourceHealth>,
    onUpdateSettings: (SettingsData) -> Unit,
    onHealthUpdated: (SourceHealth) -> Unit,
    onDataImported: (LibraryData, ProgressData, AchievementsData) -> Unit
) {
    val p = KotomaTheme.palette
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    var isCheckingHealth by remember { mutableStateOf(false) }
    var isScanningPeers by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var discoveredPeers by remember { mutableStateOf<List<PeerDevice>>(emptyList()) }
    var manualIp by remember(settings.lastSyncPeerIp) { mutableStateOf(settings.lastSyncPeerIp) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var imageCacheBytes by remember { mutableStateOf(storage.imageCacheSizeBytes()) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            storage.exportBackupToUri(uri)
                .onSuccess { n -> backupMessage = "Exported $n local JSON files to backup ZIP." }
                .onFailure { e -> backupMessage = "Export failed: ${e.message}" }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            storage.importBackupFromUri(uri)
                .onSuccess { n ->
                    val lib = storage.loadLibrary()
                    val prog = storage.loadProgress()
                    val ach = storage.loadAchievements()
                    onDataImported(lib, prog, ach)
                    backupMessage = "Imported $n files from backup ZIP."
                }
                .onFailure { e -> backupMessage = "Import failed: ${e.message}" }
        }
    }

    fun runSync(ip: String, port: Int) {
        scope.launch {
            isSyncing = true
            syncMessage = "Syncing with $ip:$port..."
            val res = LanSync.syncWithPeer(storage, settings, ip, port)
            syncMessage = res.message
            if (res.ok && res.library != null && res.progress != null && res.achievements != null) {
                onDataImported(res.library, res.progress, res.achievements)
                onUpdateSettings(
                    settings.copy(
                        lastSyncPeerIp = ip,
                        lastSyncPeerPort = port,
                        lastSyncAt = System.currentTimeMillis()
                    )
                )
            }
            isSyncing = false
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background),
        contentPadding = PaddingValues(bottom = 36.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = "Settings & Stats",
                    style = MaterialTheme.typography.headlineMedium,
                    color = p.ink
                )
                Text(
                    text = "Local-first storage / no account required",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
            }
            HairlineDivider()
        }

        // Theme Switcher
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(title = "Appearance")
                AllAppThemes.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { theme ->
                            val selected = settings.theme == theme.id
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) p.accentSoft else p.surface)
                                    .border(1.dp, if (selected) p.accent else p.hairline, RoundedCornerShape(6.dp))
                                    .clickable { onUpdateSettings(settings.copy(theme = theme.id)) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(theme.background)
                                        .border(1.dp, theme.hairline, RoundedCornerShape(4.dp))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .align(Alignment.BottomEnd)
                                            .background(theme.accent)
                                    )
                                }
                                Text(
                                    text = theme.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = p.ink,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            HairlineDivider()
        }

        // Reader Defaults
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(title = "Reader Defaults")
                val modes = listOf("paged-rtl", "paged-ltr", "webtoon")
                val labels = listOf("Paged RTL", "Paged LTR", "Webtoon")
                SegmentedPill(
                    options = labels,
                    selectedIndex = modes.indexOf(settings.defaultMangaMode).coerceAtLeast(0),
                    onSelect = { idx -> onUpdateSettings(settings.copy(defaultMangaMode = modes[idx])) }
                )

                HairlineDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Data Saver", style = MaterialTheme.typography.bodyMedium, color = p.ink)
                        Text(
                            "Downscale pages and use compact RGB565 decoding to cut memory and bandwidth.",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted
                        )
                    }
                    Switch(
                        checked = settings.dataSaver,
                        onCheckedChange = { onUpdateSettings(settings.copy(dataSaver = it)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = p.accent)
                    )
                }

                HairlineDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Image Disk Cache", style = MaterialTheme.typography.bodyMedium, color = p.ink)
                        Text(
                            "Cached covers and manga pages (${formatBytes(imageCacheBytes)}).",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.elevated)
                            .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                            .clickable(enabled = imageCacheBytes > 0L) {
                                storage.clearImageCache()
                                imageCacheBytes = 0L
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Clear", style = MaterialTheme.typography.labelSmall, color = p.ink)
                    }
                }

                HairlineDivider()

                Text("Default Novel Font", style = MaterialTheme.typography.labelMedium, color = p.inkMuted)
                val fontIds = listOf("serif", "sans", "mono")
                val fontLabels = listOf("Serif", "Sans", "Mono")
                SegmentedPill(
                    options = fontLabels,
                    selectedIndex = fontIds.indexOf(settings.novelFontFamily).coerceAtLeast(0),
                    onSelect = { idx -> onUpdateSettings(settings.copy(novelFontFamily = fontIds[idx])) }
                )

                HairlineDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Incognito Reading", style = MaterialTheme.typography.bodyMedium, color = p.ink)
                        Text(
                            "Pause history, progress writes, and achievement tracking.",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted
                        )
                    }
                    Switch(
                        checked = settings.incognito,
                        onCheckedChange = { onUpdateSettings(settings.copy(incognito = it)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = p.accent)
                    )
                }
            }
            HairlineDivider()
        }

        // Local Stats & Achievements
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(title = "Reading Stats")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    StatCell(label = "Chapters", value = achievements.chaptersRead.toString(), modifier = Modifier.weight(1f))
                    StatCell(label = "Pages", value = achievements.pagesRead.toString(), modifier = Modifier.weight(1f))
                    StatCell(label = "Streak", value = "${achievements.streakDays}d", modifier = Modifier.weight(1f))
                    StatCell(label = "Saved", value = library.series.size.toString(), modifier = Modifier.weight(1f))
                }
                Text(
                    text = "Offline cache: ${formatBytes(totalStorageBytes)} / Tracked chapters: ${progress.items.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkSubtle
                )

                Spacer(Modifier.height(4.dp))
                SectionHeader(title = "Achievements")
                achievements.unlocked.forEach { ach ->
                    val ratio = (ach.progress.toFloat() / ach.target.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    val done = ach.unlockedAt != null
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ach.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (done) p.ok else p.ink,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${ach.progress} / ${ach.target}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (done) p.ok else p.inkSubtle
                            )
                        }
                        Text(
                            text = ach.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted
                        )
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = if (done) p.ok else p.accent,
                            trackColor = p.hairline
                        )
                        HairlineDivider(modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            HairlineDivider()
        }

        // Source Health Checker
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "Source Health",
                    trailing = {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(p.elevated)
                                .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                                .clickable(enabled = !isCheckingHealth) {
                                    scope.launch {
                                        isCheckingHealth = true
                                        for (src in SourceClient.listSources()) {
                                            val h = SourceClient.checkHealth(src.id)
                                            onHealthUpdated(h)
                                        }
                                        isCheckingHealth = false
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            if (isCheckingHealth) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = p.accent)
                            } else {
                                Text("Check All", style = MaterialTheme.typography.labelSmall, color = p.ink)
                            }
                        }
                    }
                )

                SourceClient.listSources().forEach { src ->
                    val health = sourceHealth[src.id]
                    val dotColor = when {
                        health == null -> p.inkSubtle
                        health.reachable -> p.ok
                        else -> p.danger
                    }
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StaticStatusDot(color = dotColor)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${src.name} / ${src.mediaType.replaceFirstChar { it.uppercase() }} / ${src.language}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.ink,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = health?.message ?: src.notes,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (health?.reachable == false) p.danger else p.inkMuted,
                                    maxLines = 2
                                )
                            }
                            if (health != null) {
                                Text(
                                    text = "${health.latencyMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.inkSubtle
                                )
                            }
                        }
                        HairlineDivider()
                    }
                }
            }
            HairlineDivider()
        }

        // LAN Sync
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "LAN Sync",
                    trailing = {
                        Text(
                            text = "Last: ${formatTimestamp(settings.lastSyncAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkSubtle
                        )
                    }
                )

                OutlinedTextField(
                    value = settings.deviceName,
                    onValueChange = { onUpdateSettings(settings.copy(deviceName = it)) },
                    label = { Text("Device Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.hairline,
                        focusedTextColor = p.ink,
                        unfocusedTextColor = p.ink
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        label = { Text("Desktop IP (or IP:port)") },
                        placeholder = { Text("192.168.1.42") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.hairline,
                            focusedTextColor = p.ink,
                            unfocusedTextColor = p.ink
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .height(52.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.accent)
                            .clickable(enabled = !isSyncing) {
                                runSync(manualIp, settings.lastSyncPeerPort)
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = p.onAccent)
                        } else {
                            Text("Sync", style = MaterialTheme.typography.labelMedium, color = p.onAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.elevated)
                            .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                            .clickable(enabled = !isScanningPeers) {
                                scope.launch {
                                    isScanningPeers = true
                                    syncMessage = "Scanning UDP port ${LanSync.DISCOVERY_PORT}..."
                                    val found = LanSync.discoverPeers(settings.deviceId, settings.deviceName)
                                    discoveredPeers = found
                                    syncMessage = if (found.isEmpty()) {
                                        "No peers found via broadcast. Enter Desktop IP manually above."
                                    } else {
                                        "Found ${found.size} peer(s)."
                                    }
                                    isScanningPeers = false
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = if (isScanningPeers) "Scanning..." else "Scan Peers",
                            style = MaterialTheme.typography.labelMedium,
                            color = p.ink
                        )
                    }
                }

                discoveredPeers.forEach { peer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.surface)
                            .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(peer.deviceName, style = MaterialTheme.typography.bodySmall, color = p.ink, fontWeight = FontWeight.Medium)
                            Text("${peer.ip}:${peer.port}", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(p.accent)
                                .clickable(enabled = !isSyncing) { runSync(peer.ip, peer.port) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Sync", style = MaterialTheme.typography.labelSmall, color = p.onAccent)
                        }
                    }
                }

                if (syncMessage != null) {
                    Text(
                        text = syncMessage.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = p.inkMuted
                    )
                }
            }
            HairlineDivider()
        }

        // Backup ZIP Export / Import
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(title = "Backup Archive")
                Text(
                    text = "Export or restore library, progress, achievements, and settings as a portable ZIP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.elevated)
                            .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                            .clickable { exportLauncher.launch("kotoma-backup.zip") }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text("Export ZIP", style = MaterialTheme.typography.labelMedium, color = p.ink)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.elevated)
                            .border(1.dp, p.hairline, RoundedCornerShape(6.dp))
                            .clickable { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text("Import ZIP", style = MaterialTheme.typography.labelMedium, color = p.ink)
                    }
                }
                if (backupMessage != null) {
                    Text(
                        text = backupMessage.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = p.inkMuted
                    )
                }
            }
            HairlineDivider()
        }

        // About & Credits
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(title = "About Kotoma")
                Text(
                    text = "From Japanese koto (word) and koma (comic panel). Local-first manga and light novel reader with zero central servers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
                HairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Version", style = MaterialTheme.typography.bodySmall, color = p.ink)
                    Text("v1.1.0 (Android)", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                }
                HairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { runCatching { uriHandler.openUri("https://github.com/Yazechi") } }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Author", style = MaterialTheme.typography.bodySmall, color = p.ink)
                        Text("github.com/Yazechi", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    }
                    Text("Yazechi", style = MaterialTheme.typography.labelMedium, color = p.accent, fontWeight = FontWeight.Medium)
                }
                HairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { runCatching { uriHandler.openUri("https://github.com/Yazechi/Kotoma") } }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Source Repository", style = MaterialTheme.typography.bodySmall, color = p.ink)
                        Text("github.com/Yazechi/Kotoma", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    }
                    Text("Open GitHub", style = MaterialTheme.typography.labelMedium, color = p.accent, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val p = KotomaTheme.palette
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = p.ink,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = p.inkMuted
        )
    }
}
