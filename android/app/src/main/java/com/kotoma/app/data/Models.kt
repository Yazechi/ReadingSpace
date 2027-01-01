package com.kotoma.app.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class ReaderOverride(
    val mode: String? = null,
    val fontSize: Int? = null,
    val lineHeight: Float? = null,
    val novelTheme: String? = null,
    val fontFamily: String? = null
)

@Serializable
data class Series(
    val id: String,
    val sourceId: String,
    val externalId: String,
    val title: String,
    val author: String = "",
    val coverUrl: String = "",
    val synopsis: String = "",
    val status: String = "ongoing",
    val mediaType: String = "manga", // "manga" | "novel"
    val tags: List<String> = emptyList(),
    val collections: List<String> = listOf("Reading"),
    val favorite: Boolean = false,
    val unreadCount: Int = 0,
    val totalChapters: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val readerOverride: ReaderOverride? = null
)

@Serializable
data class ChapterProgress(
    val seriesId: String,
    val chapterId: String,
    val chapterNumber: String = "0",
    val chapterTitle: String = "",
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val scrollPercent: Float = 0f,
    val completed: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class LibraryData(
    val series: List<Series> = emptyList(),
    val collections: List<String> = listOf("Reading", "Completed", "Plan to Read"),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class ProgressData(
    val items: Map<String, ChapterProgress> = emptyMap(),
    val history: List<String> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val unlockedAt: Long? = null,
    val progress: Int = 0,
    val target: Int = 1
)

@Serializable
data class AchievementsData(
    val chaptersRead: Int = 0,
    val pagesRead: Int = 0,
    val streakDays: Int = 0,
    val lastReadDate: String = "",
    val unlocked: List<Achievement> = defaultAchievements(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class SettingsData(
    val theme: String = "obsidian", // "obsidian" | "daylight" | "dusk-slate" | "warm-paper"
    val defaultMangaMode: String = "paged-rtl", // "paged-rtl" | "paged-ltr" | "webtoon"
    val defaultNovelMode: String = "novel-scroll",
    val novelFontSize: Int = 18,
    val novelLineHeight: Float = 1.65f,
    val novelFontFamily: String = "serif", // "serif" | "sans" | "mono"
    val novelCanvasTheme: String = "warm-paper", // "daylight" | "warm-paper" | "dusk-slate" | "oled-ink"
    val incognito: Boolean = false,
    val deviceId: String = UUID.randomUUID().toString(),
    val deviceName: String = "Android",
    val dataSaver: Boolean = false,
    val lastSyncPeerIp: String = "",
    val lastSyncPeerPort: Int = 48292,
    val lastSyncAt: Long = 0L
)

@Serializable
data class SourceInfo(
    val id: String,
    val name: String,
    val mediaType: String, // "manga" | "novel"
    val baseUrl: String,
    val referer: String,
    val language: String = "EN",
    val notes: String = "",
    val isDefault: Boolean = false
)

@Serializable
data class SourceHealth(
    val sourceId: String,
    val reachable: Boolean,
    val statusCode: Int? = null,
    val latencyMs: Long = 0L,
    val message: String = "",
    val checkedAt: Long = System.currentTimeMillis()
)

@Serializable
data class SourceSeries(
    val externalId: String,
    val sourceId: String,
    val title: String,
    val author: String = "",
    val coverUrl: String = "",
    val synopsis: String = "",
    val status: String = "ongoing",
    val mediaType: String = "manga",
    val tags: List<String> = emptyList(),
    val isMtl: Boolean = false,
    val comicType: String? = null
)

@Serializable
data class BrowseFilters(
    val comicType: String = "",     // "" | "Manga" | "Manhwa" | "Manhua" | "OEL"
    val status: String = "",        // "" | "ongoing" | "completed" | "hiatus" | "canceled"
    val genre: String = "",         // "" | genre name
    val sort: String = "popular",   // "popular" | "latest" | "newest" | "alphabet"
    val excludeAiMtl: Boolean = false
)

@Serializable
data class SourceChapter(
    val id: String,
    val number: String,
    val title: String = "",
    val publishedAt: String = "",
    val scanlator: String = "",
    val externalUrl: String? = null
)

@Serializable
data class ChapterContent(
    val mediaType: String,
    val pages: List<String> = emptyList(),
    val htmlContent: String? = null,
    val isOffline: Boolean = false
)

@Serializable
data class DownloadItem(
    val id: String, // "{seriesId}::{chapterId}"
    val seriesId: String,
    val seriesTitle: String,
    val sourceId: String,
    val mediaType: String,
    val chapterId: String,
    val chapterNumber: String,
    val chapterTitle: String,
    val status: String = "queued", // "queued" | "downloading" | "completed" | "failed"
    val progress: Float = 0f,
    val pageCount: Int = 0,
    val sizeBytes: Long = 0L,
    val error: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class DownloadsData(
    val items: List<DownloadItem> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class UpdateEntry(
    val id: String,
    val seriesId: String,
    val seriesTitle: String,
    val coverUrl: String,
    val sourceId: String,
    val mediaType: String,
    val chapterId: String,
    val chapterNumber: String,
    val chapterTitle: String,
    val foundAt: Long = System.currentTimeMillis()
)

@Serializable
data class UpdatesData(
    val items: List<UpdateEntry> = emptyList(),
    val lastCheckedAt: Long = 0L
)

@Serializable
data class PeerDevice(
    val deviceId: String,
    val deviceName: String,
    val ip: String,
    val port: Int = 48292
)

@Serializable
data class SyncBundle(
    val library: LibraryData = LibraryData(),
    val progress: ProgressData = ProgressData(),
    val achievements: AchievementsData = AchievementsData(),
    val exportedAt: Long = System.currentTimeMillis(),
    val deviceId: String = "",
    val deviceName: String = ""
)

fun defaultAchievements(): List<Achievement> = listOf(
    Achievement(
        id = "first_chapter",
        title = "First Bookmark",
        description = "Finish your first chapter.",
        progress = 0,
        target = 1
    ),
    Achievement(
        id = "chapters_10",
        title = "Ten Chapters Deep",
        description = "Complete 10 chapters across manga or novels.",
        progress = 0,
        target = 10
    ),
    Achievement(
        id = "chapters_50",
        title = "Shelf Regular",
        description = "Complete 50 chapters.",
        progress = 0,
        target = 50
    ),
    Achievement(
        id = "chapters_100",
        title = "Centurion Reader",
        description = "Complete 100 chapters.",
        progress = 0,
        target = 100
    ),
    Achievement(
        id = "chapters_250",
        title = "Archivist",
        description = "Complete 250 chapters.",
        progress = 0,
        target = 250
    ),
    Achievement(
        id = "pages_250",
        title = "Page Turner",
        description = "Read 250 manga pages.",
        progress = 0,
        target = 250
    ),
    Achievement(
        id = "pages_1000",
        title = "Thousand Panels",
        description = "Read 1,000 manga pages.",
        progress = 0,
        target = 1000
    ),
    Achievement(
        id = "pages_5000",
        title = "Panel Master",
        description = "Read 5,000 manga pages.",
        progress = 0,
        target = 5000
    ),
    Achievement(
        id = "collector_5",
        title = "Curator",
        description = "Add 5 series to your library.",
        progress = 0,
        target = 5
    ),
    Achievement(
        id = "collector_20",
        title = "Librarian",
        description = "Add 20 series to your library.",
        progress = 0,
        target = 20
    ),
    Achievement(
        id = "collector_50",
        title = "Grand Shelf",
        description = "Add 50 series to your library.",
        progress = 0,
        target = 50
    ),
    Achievement(
        id = "favorites_5",
        title = "Inner Circle",
        description = "Favorite 5 series in your library.",
        progress = 0,
        target = 5
    ),
    Achievement(
        id = "dual_reader",
        title = "Both Worlds",
        description = "Save both a manga and a light novel.",
        progress = 0,
        target = 2
    ),
    Achievement(
        id = "offline_5",
        title = "Offline Ready",
        description = "Download 5 chapters for offline reading.",
        progress = 0,
        target = 5
    ),
    Achievement(
        id = "collections_5",
        title = "Shelf Organizer",
        description = "Maintain 5 collections.",
        progress = 0,
        target = 5
    ),
    Achievement(
        id = "streak_3",
        title = "Three-Day Flow",
        description = "Read on 3 consecutive days.",
        progress = 0,
        target = 3
    ),
    Achievement(
        id = "streak_7",
        title = "Seven-Day Habit",
        description = "Read on 7 consecutive days.",
        progress = 0,
        target = 7
    ),
    Achievement(
        id = "streak_30",
        title = "Unbroken Habit",
        description = "Read on 30 consecutive days.",
        progress = 0,
        target = 30
    )
)

fun progressKey(seriesId: String, chapterId: String): String = "$seriesId:$chapterId"

fun downloadKey(seriesId: String, chapterId: String): String = "$seriesId::$chapterId"
