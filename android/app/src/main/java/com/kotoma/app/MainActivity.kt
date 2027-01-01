package com.kotoma.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.kotoma.app.data.ChapterProgress
import com.kotoma.app.data.DownloadItem
import com.kotoma.app.data.LocalStorage
import com.kotoma.app.data.Series
import com.kotoma.app.data.SourceChapter
import com.kotoma.app.data.SourceHealth
import com.kotoma.app.data.UpdateEntry
import com.kotoma.app.data.downloadKey
import com.kotoma.app.data.progressKey
import com.kotoma.app.sources.SourceClient
import com.kotoma.app.ui.components.HairlineDivider
import com.kotoma.app.ui.screens.BrowseScreen
import com.kotoma.app.ui.screens.LibraryScreen
import com.kotoma.app.ui.screens.ReaderScreen
import com.kotoma.app.ui.screens.SeriesDetailScreen
import com.kotoma.app.ui.screens.SettingsAndStatsScreen
import com.kotoma.app.ui.screens.UpdatesAndDownloadsScreen
import com.kotoma.app.ui.theme.KotomaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

private data class ReaderSession(
    val series: Series,
    val chapter: SourceChapter,
    val chapterList: List<SourceChapter>
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val storage = LocalStorage(this)

        // Configure global Coil ImageLoader with disk/memory cache, pooling, and transient retry
        val imageOkHttp = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
            .addInterceptor { chain ->
                val original = chain.request()
                val req = if (original.header("User-Agent") == null) {
                    original.newBuilder()
                        .header("User-Agent", SourceClient.USER_AGENT)
                        .build()
                } else {
                    original
                }
                var response: okhttp3.Response? = null
                var lastEx: IOException? = null
                for (attempt in 0..1) {
                    try {
                        response = chain.proceed(req)
                        if (response.isSuccessful || response.code !in listOf(429, 502, 503, 504)) {
                            return@addInterceptor response
                        }
                        if (attempt == 0) response.close()
                    } catch (e: IOException) {
                        lastEx = e
                    }
                }
                response ?: throw (lastEx ?: IOException("Image request failed"))
            }
            .build()
        Coil.setImageLoader(
            ImageLoader.Builder(this)
                .okHttpClient(imageOkHttp)
                .memoryCache {
                    MemoryCache.Builder(this)
                        .maxSizePercent(0.25)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(storage.imageCacheDir())
                        .maxSizeBytes(120L * 1024L * 1024L)
                        .build()
                }
                .crossfade(true)
                .build()
        )
        setContent {
            val initialSettings = remember { storage.loadSettings() }
            var settings by remember { mutableStateOf(initialSettings) }

            KotomaTheme(themeId = settings.theme) {
                KotomaApp(
                    storage = storage,
                    settings = settings,
                    onUpdateSettings = { next ->
                        settings = next
                        storage.saveSettings(next)
                    }
                )
            }
        }
    }
}

@Composable
private fun KotomaApp(
    storage: LocalStorage,
    settings: com.kotoma.app.data.SettingsData,
    onUpdateSettings: (com.kotoma.app.data.SettingsData) -> Unit
) {
    val p = KotomaTheme.palette
    val scope = rememberCoroutineScope()

    var tab by remember { mutableIntStateOf(0) } // 0=Library, 1=Updates/DL, 2=Browse, 3=Settings
    var library by remember { mutableStateOf(storage.loadLibrary()) }
    var progress by remember { mutableStateOf(storage.loadProgress()) }
    var achievements by remember { mutableStateOf(storage.loadAchievements()) }
    var downloads by remember { mutableStateOf(storage.loadDownloads()) }
    var updates by remember { mutableStateOf(storage.loadUpdates()) }
    var totalStorageBytes by remember { mutableLongStateOf(storage.totalDownloadsSizeBytes()) }
    var isCheckingUpdates by remember { mutableStateOf(false) }

    val sourceHealth = remember { mutableStateMapOf<String, SourceHealth>() }

    var detailSeries by remember { mutableStateOf<Series?>(null) }
    var readerSession by remember { mutableStateOf<ReaderSession?>(null) }
    var browseInitialQuery by remember { mutableStateOf("") }

    val libraryIds = remember(library.series) { library.series.map { it.id }.toSet() }
    val downloadMap = remember(downloads.items) { downloads.items.associateBy { it.id } }

    fun saveLibraryState(next: com.kotoma.app.data.LibraryData) {
        library = next
        val nextAch = storage.syncCollectionAchievements(achievements, next, downloads)
        achievements = nextAch
        scope.launch(Dispatchers.IO) {
            storage.saveLibrary(next)
        }
    }

    fun updateSeriesInLibrary(updated: Series) {
        val exists = library.series.any { it.id == updated.id }
        if (!exists) return
        val nextList = library.series.map {
            if (it.id == updated.id) updated.copy(updatedAt = System.currentTimeMillis()) else it
        }
        saveLibraryState(library.copy(series = nextList))
    }

    fun recordChapterProgress(
        series: Series,
        chapter: SourceChapter,
        currentPage: Int,
        totalPages: Int,
        scrollPercent: Float,
        completed: Boolean
    ) {
        if (settings.incognito) return
        val key = progressKey(series.id, chapter.id)
        val prev = progress.items[key]
        val wasCompleted = prev?.completed == true
        val pageGain = if (series.mediaType == "manga" && currentPage > (prev?.currentPage ?: -1)) {
            (currentPage - (prev?.currentPage ?: -1)).coerceIn(0, 5)
        } else 0
        val chapterGain = if (completed && !wasCompleted) 1 else 0

        val nextItem = ChapterProgress(
            seriesId = series.id,
            chapterId = chapter.id,
            chapterNumber = chapter.number,
            chapterTitle = chapter.title,
            currentPage = currentPage,
            totalPages = totalPages,
            scrollPercent = scrollPercent,
            completed = completed || wasCompleted,
            updatedAt = System.currentTimeMillis()
        )
        val nextItems = progress.items.toMutableMap().apply { put(key, nextItem) }
        val nextHistory = (listOf(series.id) + progress.history.filterNot { it == series.id }).take(50)
        val nextProg = progress.copy(items = nextItems, history = nextHistory, updatedAt = System.currentTimeMillis())
        progress = nextProg
        scope.launch(Dispatchers.IO) {
            storage.saveProgress(nextProg)
        }

        if (chapterGain > 0 || pageGain > 0) {
            achievements = storage.recordReadingActivity(achievements, chapterGain, pageGain, library, downloads)
        }

        if (chapterGain > 0 && series.id in libraryIds) {
            val readCount = nextItems.values.count { it.seriesId == series.id && it.completed }
            val existing = library.series.find { it.id == series.id }
            if (existing != null) {
                val unread = (existing.totalChapters - readCount).coerceAtLeast(0)
                updateSeriesInLibrary(existing.copy(unreadCount = unread))
            }
        }
    }

    fun startDownload(series: Series, chapter: SourceChapter) {
        val id = downloadKey(series.id, chapter.id)
        val initial = DownloadItem(
            id = id,
            seriesId = series.id,
            seriesTitle = series.title,
            sourceId = series.sourceId,
            mediaType = series.mediaType,
            chapterId = chapter.id,
            chapterNumber = chapter.number,
            chapterTitle = chapter.title,
            status = "downloading",
            progress = 0f,
            updatedAt = System.currentTimeMillis()
        )
        val nextItems = downloads.items.filterNot { it.id == id } + initial
        downloads = downloads.copy(items = nextItems)
        storage.saveDownloads(downloads)

        scope.launch {
            val res = SourceClient.downloadChapterToCache(
                storage = storage,
                seriesId = series.id,
                sourceId = series.sourceId,
                chapterId = chapter.id,
                dataSaver = settings.dataSaver,
                onProgress = { prog ->
                    val updatedList = downloads.items.map { item ->
                        if (item.id == id) item.copy(progress = prog, status = "downloading") else item
                    }
                    downloads = downloads.copy(items = updatedList)
                }
            )
            val finished = res.fold(
                onSuccess = { (pageCount, bytes) ->
                    initial.copy(
                        status = "completed",
                        progress = 1f,
                        pageCount = pageCount,
                        sizeBytes = bytes,
                        error = null,
                        updatedAt = System.currentTimeMillis()
                    )
                },
                onFailure = { err ->
                    initial.copy(
                        status = "failed",
                        error = err.message ?: "Download failed",
                        updatedAt = System.currentTimeMillis()
                    )
                }
            )
            val finalList = downloads.items.filterNot { it.id == id } + finished
            downloads = downloads.copy(items = finalList)
            storage.saveDownloads(downloads)
            achievements = storage.syncCollectionAchievements(achievements, library, downloads)
            totalStorageBytes = storage.totalDownloadsSizeBytes()
        }
    }

    fun deleteDownload(seriesId: String, chapterId: String) {
        val id = downloadKey(seriesId, chapterId)
        storage.deleteOfflineChapter(seriesId, chapterId)
        val next = downloads.copy(items = downloads.items.filterNot { it.id == id })
        downloads = next
        storage.saveDownloads(next)
        totalStorageBytes = storage.totalDownloadsSizeBytes()
    }

    fun checkLibraryUpdates() {
        if (isCheckingUpdates || library.series.isEmpty()) return
        scope.launch {
            isCheckingUpdates = true
            val found = mutableListOf<UpdateEntry>()
            val existingIds = updates.items.map { it.id }.toSet()
            for (s in library.series) {
                SourceClient.getChapters(s.sourceId, s.externalId).onSuccess { chapters ->
                    if (chapters.isNotEmpty()) {
                        val readCount = chapters.count { ch ->
                            progress.items[progressKey(s.id, ch.id)]?.completed == true
                        }
                        val unread = (chapters.size - readCount).coerceAtLeast(0)
                        if (chapters.size != s.totalChapters || unread != s.unreadCount) {
                            updateSeriesInLibrary(s.copy(totalChapters = chapters.size, unreadCount = unread))
                        }
                        val latest = chapters.maxByOrNull { it.number.toFloatOrNull() ?: 0f } ?: chapters.first()
                        val entryId = "${s.id}::${latest.id}"
                        if (entryId !in existingIds) {
                            found.add(
                                UpdateEntry(
                                    id = entryId,
                                    seriesId = s.id,
                                    seriesTitle = s.title,
                                    coverUrl = s.coverUrl,
                                    sourceId = s.sourceId,
                                    mediaType = s.mediaType,
                                    chapterId = latest.id,
                                    chapterNumber = latest.number,
                                    chapterTitle = latest.title,
                                    foundAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }
            val merged = (found + updates.items).distinctBy { it.id }.take(100)
            val nextUpdates = updates.copy(items = merged, lastCheckedAt = System.currentTimeMillis())
            updates = nextUpdates
            storage.saveUpdates(nextUpdates)
            isCheckingUpdates = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
    ) {
        Scaffold(
            containerColor = p.background,
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HairlineDivider()
                    NavigationBar(
                        containerColor = p.surface,
                        tonalElevation = 0.dp
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = p.accent,
                            selectedTextColor = p.accent,
                            unselectedIconColor = p.inkMuted,
                            unselectedTextColor = p.inkMuted,
                            indicatorColor = p.accentSoft
                        )
                        NavigationBarItem(
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            icon = { Icon(Icons.Outlined.Book, contentDescription = "Library") },
                            label = { Text("Library") },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            icon = { Icon(Icons.Outlined.Update, contentDescription = "Updates") },
                            label = { Text("Updates") },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = tab == 2,
                            onClick = { tab = 2 },
                            icon = { Icon(Icons.Outlined.Explore, contentDescription = "Browse") },
                            label = { Text("Browse") },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = tab == 3,
                            onClick = { tab = 3 },
                            icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                            label = { Text("Settings") },
                            colors = navColors
                        )
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (tab) {
                    0 -> LibraryScreen(
                        library = library,
                        progress = progress,
                        dataSaver = settings.dataSaver,
                        onOpenSeries = { detailSeries = it },
                        onResumeSeries = { s, prog ->
                            val ch = SourceChapter(
                                id = prog.chapterId,
                                number = prog.chapterNumber,
                                title = prog.chapterTitle
                            )
                            readerSession = ReaderSession(s, ch, listOf(ch))
                        },
                        onAddCollection = { col ->
                            if (col !in library.collections) {
                                saveLibraryState(library.copy(collections = library.collections + col))
                            }
                        },
                        onNavigateBrowse = { tab = 2 }
                    )

                    1 -> UpdatesAndDownloadsScreen(
                        updates = updates,
                        isCheckingUpdates = isCheckingUpdates,
                        downloads = downloads,
                        totalStorageBytes = totalStorageBytes,
                        onCheckUpdates = { checkLibraryUpdates() },
                        onOpenUpdate = { entry ->
                            val s = library.series.find { it.id == entry.seriesId }
                            if (s != null) {
                                val ch = SourceChapter(
                                    id = entry.chapterId,
                                    number = entry.chapterNumber,
                                    title = entry.chapterTitle
                                )
                                readerSession = ReaderSession(s, ch, listOf(ch))
                            }
                        },
                        onOpenDownload = { dl ->
                            val s = library.series.find { it.id == dl.seriesId } ?: Series(
                                id = dl.seriesId,
                                sourceId = dl.sourceId,
                                externalId = dl.seriesId.substringAfter(":"),
                                title = dl.seriesTitle,
                                mediaType = dl.mediaType
                            )
                            val ch = SourceChapter(
                                id = dl.chapterId,
                                number = dl.chapterNumber,
                                title = dl.chapterTitle
                            )
                            readerSession = ReaderSession(s, ch, listOf(ch))
                        },
                        onRetryDownload = { dl ->
                            val s = library.series.find { it.id == dl.seriesId } ?: Series(
                                id = dl.seriesId,
                                sourceId = dl.sourceId,
                                externalId = dl.seriesId.substringAfter(":"),
                                title = dl.seriesTitle,
                                mediaType = dl.mediaType
                            )
                            val ch = SourceChapter(
                                id = dl.chapterId,
                                number = dl.chapterNumber,
                                title = dl.chapterTitle
                            )
                            startDownload(s, ch)
                        },
                        onDeleteDownload = { dl -> deleteDownload(dl.seriesId, dl.chapterId) },
                        onPurgeAllDownloads = {
                            downloads = storage.purgeAllDownloads()
                            totalStorageBytes = storage.totalDownloadsSizeBytes()
                        }
                    )

                    2 -> BrowseScreen(
                        libraryIds = libraryIds,
                        sourceHealth = sourceHealth,
                        dataSaver = settings.dataSaver,
                        initialQuery = browseInitialQuery,
                        onConsumedInitialQuery = { browseInitialQuery = "" },
                        onHealthUpdated = { h -> sourceHealth[h.sourceId] = h },
                        onSelectResult = { res ->
                            val id = "${res.sourceId}:${res.externalId}"
                            val existing = library.series.find { it.id == id }
                            detailSeries = existing ?: Series(
                                id = id,
                                sourceId = res.sourceId,
                                externalId = res.externalId,
                                title = res.title,
                                author = res.author,
                                coverUrl = res.coverUrl,
                                synopsis = res.synopsis,
                                status = res.status,
                                mediaType = res.mediaType,
                                tags = res.tags,
                                collections = listOf("Reading")
                            )
                        }
                    )

                    3 -> SettingsAndStatsScreen(
                        storage = storage,
                        settings = settings,
                        library = library,
                        progress = progress,
                        achievements = achievements,
                        totalStorageBytes = totalStorageBytes,
                        sourceHealth = sourceHealth,
                        onUpdateSettings = onUpdateSettings,
                        onHealthUpdated = { h -> sourceHealth[h.sourceId] = h },
                        onDataImported = { lib, prog, ach ->
                            library = lib
                            progress = prog
                            achievements = ach
                        }
                    )
                }
            }
        }

        // Overlay 1: Series Detail (supports both preview & saved series)
        detailSeries?.let { activeSeries ->
            SeriesDetailScreen(
                series = activeSeries,
                isInLibrary = activeSeries.id in libraryIds,
                allCollections = library.collections,
                progress = progress,
                downloads = downloadMap,
                dataSaver = settings.dataSaver,
                onBack = { detailSeries = null },
                onAddToLibrary = { toAdd ->
                    if (toAdd.id !in libraryIds) {
                        val saved = toAdd.copy(addedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
                        saveLibraryState(library.copy(series = library.series + saved))
                        detailSeries = saved
                    }
                },
                onRemoveFromLibrary = { toRemove ->
                    saveLibraryState(library.copy(series = library.series.filterNot { it.id == toRemove.id }))
                },
                onUpdateSeries = { updated ->
                    updateSeriesInLibrary(updated)
                    detailSeries = updated
                },
                onReadChapter = { s, ch, list ->
                    readerSession = ReaderSession(s, ch, list)
                },
                onToggleChapterRead = { s, ch, markRead ->
                    recordChapterProgress(s, ch, if (markRead) 1 else 0, 1, if (markRead) 1f else 0f, markRead)
                },
                onDownloadChapter = { s, ch -> startDownload(s, ch) },
                onDeleteChapterDownload = { s, ch -> deleteDownload(s.id, ch.id) },
                onSearchElsewhere = { title ->
                    detailSeries = null
                    browseInitialQuery = title
                    tab = 2
                }
            )
        }

        // Overlay 2: Full-screen Reader
        readerSession?.let { session ->
            val key = progressKey(session.series.id, session.chapter.id)
            ReaderScreen(
                storage = storage,
                series = session.series,
                initialChapter = session.chapter,
                chapterList = session.chapterList,
                settings = settings,
                initialProgress = progress.items[key],
                onBack = { readerSession = null },
                onProgressChange = { s, ch, pg, total, pct, done ->
                    recordChapterProgress(s, ch, pg, total, pct, done)
                },
                onUpdateSettings = onUpdateSettings
            )
        }
    }
}
