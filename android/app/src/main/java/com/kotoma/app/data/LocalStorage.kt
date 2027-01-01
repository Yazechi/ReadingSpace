package com.kotoma.app.data

import android.content.Context
import android.net.Uri
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class LocalStorage(private val context: Context) {
    val rootDir: File = File(context.filesDir, "kotoma").apply {
        val legacy = File(context.filesDir, "readingspace")
        if (!exists() && legacy.exists()) {
            legacy.renameTo(this)
        }
        mkdirs()
    }
    val downloadsDir: File = File(rootDir, "downloads").apply { mkdirs() }

    val json: Json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val syncFiles = listOf("library.json", "progress.json", "achievements.json", "settings.json")

    private inline fun <reified T> readJson(fileName: String, default: () -> T): T {
        val file = File(rootDir, fileName)
        return if (file.exists()) {
            runCatching { json.decodeFromString<T>(file.readText()) }.getOrElse { default() }
        } else {
            default()
        }
    }

    private inline fun <reified T> writeJson(fileName: String, data: T) {
        val target = File(rootDir, fileName)
        val tmp = File(rootDir, "$fileName.tmp")
        tmp.writeText(json.encodeToString(data))
        if (!tmp.renameTo(target)) {
            target.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun loadLibrary(): LibraryData {
        val loaded = readJson("library.json") { LibraryData() }
        return if (loaded.collections.isEmpty()) {
            loaded.copy(collections = listOf("Reading", "Completed", "Plan to Read"))
        } else {
            loaded
        }
    }

    fun saveLibrary(data: LibraryData) {
        writeJson("library.json", data.copy(updatedAt = System.currentTimeMillis()))
    }

    fun loadProgress(): ProgressData = readJson("progress.json") { ProgressData() }

    fun saveProgress(data: ProgressData) {
        writeJson("progress.json", data.copy(updatedAt = System.currentTimeMillis()))
    }

    fun loadAchievements(): AchievementsData {
        val loaded = readJson("achievements.json") { AchievementsData() }
        val defaults = defaultAchievements()
        val byId = loaded.unlocked.associateBy { it.id }
        val merged = defaults.map { def ->
            val existing = byId[def.id]
            if (existing != null) def.copy(
                unlockedAt = existing.unlockedAt,
                progress = existing.progress
            ) else def
        }
        return loaded.copy(unlocked = merged)
    }

    fun saveAchievements(data: AchievementsData) {
        writeJson("achievements.json", data.copy(updatedAt = System.currentTimeMillis()))
    }

    fun loadSettings(): SettingsData = readJson("settings.json") { SettingsData() }

    fun saveSettings(data: SettingsData) {
        writeJson("settings.json", data)
    }

    fun loadDownloads(): DownloadsData = readJson("downloads.json") { DownloadsData() }

    fun saveDownloads(data: DownloadsData) {
        writeJson("downloads.json", data.copy(updatedAt = System.currentTimeMillis()))
    }

    fun loadUpdates(): UpdatesData = readJson("updates.json") { UpdatesData() }

    fun saveUpdates(data: UpdatesData) {
        writeJson("updates.json", data)
    }

    fun recordReadingActivity(
        current: AchievementsData,
        chaptersDelta: Int = 0,
        pagesDelta: Int = 0,
        library: LibraryData? = null,
        downloads: DownloadsData? = null
    ): AchievementsData {
        val today = LocalDate.now()
        val last = runCatching { LocalDate.parse(current.lastReadDate) }.getOrNull()
        val newStreak = when {
            last == today -> current.streakDays.coerceAtLeast(1)
            last == today.minusDays(1) -> current.streakDays + 1
            else -> 1
        }
        val chapters = current.chaptersRead + chaptersDelta
        val pages = current.pagesRead + pagesDelta
        val libCount = library?.series?.size ?: 0
        val favCount = library?.series?.count { it.favorite } ?: 0
        val hasManga = if (library?.series?.any { it.mediaType == "manga" } == true) 1 else 0
        val hasNovel = if (library?.series?.any { it.mediaType == "novel" } == true) 1 else 0
        val offlineCount = downloads?.items?.count { it.status == "completed" } ?: 0
        val colCount = library?.collections?.size ?: 0
        val now = System.currentTimeMillis()

        val updatedList = current.unlocked.map { ach ->
            val newProg = when (ach.id) {
                "first_chapter", "chapters_10", "chapters_50", "chapters_100", "chapters_250" -> chapters
                "pages_250", "pages_1000", "pages_5000" -> pages
                "collector_5", "collector_20", "collector_50" -> if (library != null) libCount else ach.progress
                "favorites_5" -> if (library != null) favCount else ach.progress
                "dual_reader" -> if (library != null) (hasManga + hasNovel) else ach.progress
                "offline_5" -> if (downloads != null) offlineCount else ach.progress
                "collections_5" -> if (library != null) colCount else ach.progress
                "streak_3", "streak_7", "streak_30" -> newStreak
                else -> ach.progress
            }.coerceAtMost(ach.target)
            val unlockedAt = if (ach.unlockedAt != null) ach.unlockedAt else if (newProg >= ach.target) now else null
            ach.copy(progress = newProg, unlockedAt = unlockedAt)
        }

        val updated = current.copy(
            chaptersRead = chapters,
            pagesRead = pages,
            streakDays = newStreak,
            lastReadDate = today.toString(),
            unlocked = updatedList,
            updatedAt = now
        )
        saveAchievements(updated)
        return updated
    }

    fun syncCollectionAchievements(
        current: AchievementsData,
        library: LibraryData,
        downloads: DownloadsData
    ): AchievementsData {
        val libCount = library.series.size
        val favCount = library.series.count { it.favorite }
        val hasManga = if (library.series.any { it.mediaType == "manga" }) 1 else 0
        val hasNovel = if (library.series.any { it.mediaType == "novel" }) 1 else 0
        val offlineCount = downloads.items.count { it.status == "completed" }
        val colCount = library.collections.size
        val now = System.currentTimeMillis()
        val updatedList = current.unlocked.map { ach ->
            val newProg = when (ach.id) {
                "collector_5", "collector_20", "collector_50" -> libCount
                "favorites_5" -> favCount
                "dual_reader" -> hasManga + hasNovel
                "offline_5" -> offlineCount
                "collections_5" -> colCount
                else -> ach.progress
            }.coerceAtMost(ach.target)
            val unlockedAt = if (ach.unlockedAt != null) ach.unlockedAt else if (newProg >= ach.target) now else null
            ach.copy(progress = newProg, unlockedAt = unlockedAt)
        }
        val updated = current.copy(unlocked = updatedList, updatedAt = now)
        saveAchievements(updated)
        return updated
    }

    fun imageCacheDir(): File = File(context.cacheDir, "image_cache")

    fun imageCacheSizeBytes(): Long = directorySizeBytes(imageCacheDir())

    fun clearImageCache(): Long {
        val dir = imageCacheDir()
        val size = directorySizeBytes(dir)
        if (dir.exists()) dir.deleteRecursively()
        dir.mkdirs()
        return size
    }

    // ---- Offline Chapter Cache ----

    private fun safeSegment(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
        val hash = digest.take(6).joinToString("") { "%02x".format(it) }
        val clean = raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        return "${clean}_$hash"
    }

    fun chapterCacheDir(seriesId: String, chapterId: String): File {
        return File(File(downloadsDir, safeSegment(seriesId)), safeSegment(chapterId))
    }

    fun saveOfflineChapterContent(
        seriesId: String,
        chapterId: String,
        content: ChapterContent
    ): Long {
        val dir = chapterCacheDir(seriesId, chapterId).apply { mkdirs() }
        val metaFile = File(dir, "content.json")
        metaFile.writeText(json.encodeToString(content.copy(isOffline = true)))
        return directorySizeBytes(dir)
    }

    fun loadOfflineChapterContent(seriesId: String, chapterId: String): ChapterContent? {
        val dir = chapterCacheDir(seriesId, chapterId)
        val metaFile = File(dir, "content.json")
        if (!metaFile.exists()) return null
        return runCatching {
            val parsed = json.decodeFromString<ChapterContent>(metaFile.readText())
            if (parsed.mediaType == "manga") {
                val localPages = parsed.pages.filter { File(it).exists() }
                if (localPages.isEmpty()) null else parsed.copy(pages = localPages, isOffline = true)
            } else {
                if (parsed.htmlContent.isNullOrBlank()) null else parsed.copy(isOffline = true)
            }
        }.getOrNull()
    }

    fun deleteOfflineChapter(seriesId: String, chapterId: String) {
        val dir = chapterCacheDir(seriesId, chapterId)
        if (dir.exists()) dir.deleteRecursively()
        val parent = dir.parentFile
        if (parent != null && parent.isDirectory && parent.listFiles().isNullOrEmpty()) {
            parent.delete()
        }
    }

    fun purgeAllDownloads(): DownloadsData {
        if (downloadsDir.exists()) {
            downloadsDir.deleteRecursively()
        }
        downloadsDir.mkdirs()
        val empty = DownloadsData(items = emptyList(), updatedAt = System.currentTimeMillis())
        saveDownloads(empty)
        return empty
    }

    fun totalDownloadsSizeBytes(): Long = directorySizeBytes(downloadsDir)

    private fun directorySizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { directorySizeBytes(it) } ?: 0L
    }

    // ---- Backup ZIP Export / Import ----

    fun exportBackupToUri(uri: Uri): Result<Int> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            exportBackupToStream(out)
        } ?: error("Unable to open output stream")
    }

    fun exportBackupToStream(outputStream: OutputStream): Int {
        var count = 0
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            for (name in syncFiles + "downloads.json") {
                val f = File(rootDir, name)
                if (f.exists()) {
                    zos.putNextEntry(ZipEntry(name))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                    count++
                }
            }
        }
        return count
    }

    fun importBackupFromUri(uri: Uri): Result<Int> = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            importBackupFromStream(input)
        } ?: error("Unable to open input stream")
    }

    fun importBackupFromStream(inputStream: InputStream): Int {
        val allowed = (syncFiles + "downloads.json").toSet()
        var count = 0
        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = File(entry.name).name
                if (!entry.isDirectory && name in allowed) {
                    val outFile = File(rootDir, name)
                    outFile.outputStream().use { out -> zis.copyTo(out) }
                    count++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return count
    }

    fun buildSyncBundle(settings: SettingsData): SyncBundle = SyncBundle(
        library = loadLibrary(),
        progress = loadProgress(),
        achievements = loadAchievements(),
        exportedAt = System.currentTimeMillis(),
        deviceId = settings.deviceId,
        deviceName = settings.deviceName
    )
}
