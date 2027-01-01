package com.kotoma.app.sources

import android.content.Context
import coil.request.ImageRequest
import coil.size.Precision
import com.kotoma.app.data.BrowseFilters
import com.kotoma.app.data.ChapterContent
import com.kotoma.app.data.LocalStorage
import com.kotoma.app.data.SourceChapter
import com.kotoma.app.data.SourceHealth
import com.kotoma.app.data.SourceInfo
import com.kotoma.app.data.SourceSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

class SourceException(message: String, val statusCode: Int? = null, cause: Throwable? = null) :
    Exception(message, cause)

object SourceClient {
    const val DEFAULT_MANGA_SOURCE = "weebcentral"
    const val DEFAULT_NOVEL_SOURCE = "novelbuddy"

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val bookTextCache: MutableMap<String, String> = LinkedHashMap()

    private fun readBoundedBody(resp: okhttp3.Response, maxBytes: Int = 4_000_000): String {
        val body = resp.body ?: return ""
        return body.byteStream().use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (total < maxBytes) {
                val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
                if (read <= 0) break
                out.write(buf, 0, read)
                total += read
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun cacheBookText(key: String, text: String) {
        synchronized(bookTextCache) {
            if (bookTextCache.size >= 4) {
                val first = bookTextCache.keys.firstOrNull()
                if (first != null) bookTextCache.remove(first)
            }
            bookTextCache[key] = text
        }
    }

    private fun getCachedBookText(key: String): String? =
        synchronized(bookTextCache) { bookTextCache[key] }

    private fun safeParagraphs(raw: String, maxParaLen: Int = 950): String {
        val lines = raw.replace("\r\n", "\n")
            .split(Regex("\n\\s*\n|\n"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val result = mutableListOf<String>()
        for (line in lines) {
            if (line.length <= maxParaLen) {
                result.add(line)
            } else {
                var idx = 0
                while (idx < line.length) {
                    var end = (idx + maxParaLen).coerceAtMost(line.length)
                    if (end < line.length) {
                        val splitAt = line.lastIndexOf('.', end)
                            .takeIf { it > idx + maxParaLen / 2 }
                            ?: line.lastIndexOf(' ', end).takeIf { it > idx + maxParaLen / 2 }
                            ?: end
                        end = if (splitAt < line.length && (line[splitAt] == '.' || line[splitAt] == ' ')) splitAt + 1 else splitAt
                    }
                    val piece = line.substring(idx, end).trim()
                    if (piece.isNotBlank()) result.add(piece)
                    idx = end
                }
            }
        }
        return result.joinToString("\n\n")
    }

    private val sources: List<SourceInfo> = listOf(
        SourceInfo(
            id = "weebcentral",
            name = "WeebCentral",
            mediaType = "manga",
            baseUrl = "https://weebcentral.com",
            referer = "https://weebcentral.com/",
            language = "EN",
            notes = "Verified primary manga source",
            isDefault = true
        ),
        SourceInfo(
            id = "mangakatana",
            name = "MangaKatana",
            mediaType = "manga",
            baseUrl = "https://mangakatana.com",
            referer = "https://mangakatana.com/",
            language = "EN",
            notes = "Verified fallback manga source"
        ),
        SourceInfo(
            id = "mangapill",
            name = "MangaPill",
            mediaType = "manga",
            baseUrl = "https://mangapill.com",
            referer = "https://mangapill.com/",
            language = "EN",
            notes = "Fast HTML manga and manhwa source"
        ),
        SourceInfo(
            id = "mangahook",
            name = "MangaHook",
            mediaType = "manga",
            baseUrl = "https://www.natomanga.com",
            referer = "https://www.natomanga.com/",
            language = "EN",
            notes = "Natomanga / Mangakakalot fallback"
        ),
        SourceInfo(
            id = "novelbuddy",
            name = "NovelBuddy",
            mediaType = "novel",
            baseUrl = "https://novelbuddy.me",
            referer = "https://novelbuddy.me/",
            language = "EN",
            notes = "Verified English web/light novels",
            isDefault = true
        ),
        SourceInfo(
            id = "freewebnovel",
            name = "FreeWebNovel",
            mediaType = "novel",
            baseUrl = "https://freewebnovel.com",
            referer = "https://freewebnovel.com/",
            language = "EN",
            notes = "Large English light and web novel library"
        ),
        SourceInfo(
            id = "gutendex",
            name = "Gutendex",
            mediaType = "novel",
            baseUrl = "https://gutendex.com",
            referer = "https://gutendex.com/",
            language = "EN",
            notes = "70k+ free English books JSON API"
        ),
        SourceInfo(
            id = "syosetu",
            name = "Syosetu",
            mediaType = "novel",
            baseUrl = "https://ncode.syosetu.com",
            referer = "https://ncode.syosetu.com/",
            language = "JP",
            notes = "Official JSON API + web novel chapters"
        ),
        SourceInfo(
            id = "standardebooks",
            name = "Standard Ebooks",
            mediaType = "novel",
            baseUrl = "https://standardebooks.org",
            referer = "https://standardebooks.org/",
            language = "EN",
            notes = "Curated public domain English ebooks"
        ),
        SourceInfo(
            id = "mangadex",
            name = "MangaDex",
            mediaType = "manga",
            baseUrl = "https://api.mangadex.org",
            referer = "https://mangadex.org/",
            language = "EN",
            notes = "Optional; blocked on some ISPs via SSL"
        ),
        SourceInfo(
            id = "royalroad",
            name = "Royal Road",
            mediaType = "novel",
            baseUrl = "https://www.royalroad.com",
            referer = "https://www.royalroad.com/",
            language = "EN",
            notes = "Optional; often protected by Cloudflare"
        )
    )

    fun listSources(): List<SourceInfo> = sources

    fun getSource(sourceId: String): SourceInfo? = sources.find { it.id == sourceId }

    fun refererForSource(sourceId: String): String =
        getSource(sourceId)?.referer ?: "https://weebcentral.com/"

    fun buildImageRequest(
        context: Context,
        url: String,
        referer: String = "",
        sourceId: String = "",
        dataSaver: Boolean = false,
        maxWidth: Int = 1080,
        maxHeight: Int = 1920
    ): ImageRequest {
        val builder = ImageRequest.Builder(context)
            .crossfade(true)
            .allowRgb565(dataSaver)
            .precision(if (dataSaver) Precision.INEXACT else Precision.AUTOMATIC)

        if (dataSaver) {
            builder.size(maxWidth.coerceIn(240, 960), maxHeight.coerceIn(320, 1440))
        }

        if (url.startsWith("/") || url.startsWith("file://")) {
            val file = File(url.removePrefix("file://"))
            return builder.data(file).build()
        }

        val lower = url.lowercase()
        val resolvedReferer = when {
            referer.isNotBlank() -> referer
            lower.contains("compsci88.com") || lower.contains("planeptune.us") ||
                lower.contains("lowee.us") || lower.contains("leanbox.us") ||
                lower.contains("weebcentral.com") -> "https://weebcentral.com/"
            lower.contains("mangakatana.com") || lower.contains("mkatana") -> "https://mangakatana.com/"
            lower.contains("readdetectiveconan.com") || lower.contains("mangapill.com") -> "https://mangapill.com/"
            lower.contains("mkklcdn") || lower.contains("natomanga") || lower.contains("mangakakalot") -> "https://www.natomanga.com/"
            lower.contains("novelbuddy.me") -> "https://novelbuddy.me/"
            lower.contains("freewebnovel.com") -> "https://freewebnovel.com/"
            lower.contains("mangadex.org") || lower.contains("mangadex.network") -> "https://mangadex.org/"
            lower.contains("standardebooks.org") -> "https://standardebooks.org/"
            lower.contains("royalroad") -> "https://www.royalroad.com/"
            sourceId.isNotBlank() -> refererForSource(sourceId)
            else -> ""
        }

        builder.data(url)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
        if (resolvedReferer.isNotBlank()) {
            builder.addHeader("Referer", resolvedReferer)
        }
        return builder.build()
    }

    private fun executeGet(
        url: String,
        referer: String,
        sourceName: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): Pair<Int, String> {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9,ja;q=0.8")
        if (referer.isNotBlank()) {
            reqBuilder.header("Referer", referer)
        }
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        return try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = readBoundedBody(resp)
                val code = resp.code
                if (code == 403 || code == 503) {
                    val isCf = body.contains("cloudflare", ignoreCase = true) ||
                        body.contains("Just a moment", ignoreCase = true) ||
                        body.contains("cf-ray", ignoreCase = true) ||
                        resp.header("server")?.contains("cloudflare", ignoreCase = true) == true
                    if (isCf) {
                        throw SourceException(
                            "$sourceName is blocked by Cloudflare ($code) on this network. Switch to a verified source like WeebCentral, MangaKatana, NovelBuddy, or Gutendex.",
                            statusCode = code
                        )
                    }
                    throw SourceException("$sourceName returned HTTP $code (access denied).", statusCode = code)
                }
                if (!resp.isSuccessful) {
                    throw SourceException("$sourceName returned HTTP $code.", statusCode = code)
                }
                code to body
            }
        } catch (e: SourceException) {
            throw e
        } catch (e: SSLException) {
            throw SourceException(
                "$sourceName TLS/SSL connection was interrupted by ISP or network filter. Switch to WeebCentral, MangaKatana, NovelBuddy, or Gutendex.",
                cause = e
            )
        } catch (e: Exception) {
            throw SourceException(
                "$sourceName request failed: ${e.message ?: "network error"}",
                cause = e
            )
        }
    }

    suspend fun checkHealth(sourceId: String): SourceHealth = withContext(Dispatchers.IO) {
        val src = getSource(sourceId) ?: return@withContext SourceHealth(
            sourceId = sourceId,
            reachable = false,
            message = "Unknown source"
        )
        val probeUrl = when (sourceId) {
            "weebcentral" -> "https://weebcentral.com/hot-updates"
            "mangakatana" -> "https://mangakatana.com/"
            "mangapill" -> "https://mangapill.com/"
            "mangahook" -> "https://www.natomanga.com/"
            "novelbuddy" -> "https://novelbuddy.me/popular"
            "freewebnovel" -> "https://freewebnovel.com/"
            "gutendex" -> "https://gutendex.com/books/?page=1"
            "syosetu" -> "https://api.syosetu.com/novelapi/api/?out=json&lim=1"
            "standardebooks" -> "https://standardebooks.org/ebooks"
            "mangadex" -> "https://api.mangadex.org/ping"
            "royalroad" -> "https://www.royalroad.com/home"
            else -> src.baseUrl
        }
        val start = System.currentTimeMillis()
        try {
            val (code, _) = executeGet(probeUrl, src.referer, src.name)
            SourceHealth(
                sourceId = sourceId,
                reachable = true,
                statusCode = code,
                latencyMs = System.currentTimeMillis() - start,
                message = "Reachable (HTTP $code)"
            )
        } catch (e: SourceException) {
            SourceHealth(
                sourceId = sourceId,
                reachable = false,
                statusCode = e.statusCode,
                latencyMs = System.currentTimeMillis() - start,
                message = e.message ?: "Unreachable"
            )
        }
    }

    suspend fun getPopular(
        sourceId: String,
        page: Int = 1,
        filters: BrowseFilters = BrowseFilters()
    ): Result<List<SourceSeries>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (sourceId) {
                    "weebcentral" -> searchWeebCentral("", filters, page)
                    "mangakatana" -> popularMangaKatana(page, filters)
                    "mangapill" -> searchMangaPill("", page, filters)
                    "mangahook" -> searchMangaHook("", page)
                    "novelbuddy" -> searchNovelBuddy("", page, filters)
                    "freewebnovel" -> popularFreeWebNovel(page, filters)
                    "gutendex" -> searchGutendex("", page)
                    "syosetu" -> searchSyosetu("", page)
                    "standardebooks" -> searchStandardEbooks("", page)
                    "mangadex" -> popularMangaDex(page, filters)
                    "royalroad" -> popularRoyalRoad(page)
                    else -> throw SourceException("Unsupported source: $sourceId")
                }
            }
        }

    suspend fun search(
        sourceId: String,
        query: String,
        page: Int = 1,
        filters: BrowseFilters = BrowseFilters()
    ): Result<List<SourceSeries>> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext getPopular(sourceId, page, filters)
            runCatching {
                when (sourceId) {
                    "weebcentral" -> searchWeebCentral(query, filters, page)
                    "mangakatana" -> searchMangaKatana(query, page, filters)
                    "mangapill" -> searchMangaPill(query, page, filters)
                    "mangahook" -> searchMangaHook(query, page)
                    "novelbuddy" -> searchNovelBuddy(query, page, filters)
                    "freewebnovel" -> searchFreeWebNovel(query, page, filters)
                    "gutendex" -> searchGutendex(query, page)
                    "syosetu" -> searchSyosetu(query, page)
                    "standardebooks" -> searchStandardEbooks(query, page)
                    "mangadex" -> searchMangaDex(query, page, filters)
                    "royalroad" -> searchRoyalRoad(query, page)
                    else -> throw SourceException("Unsupported source: $sourceId")
                }
            }
        }

    suspend fun enrichSeries(series: SourceSeries): Result<SourceSeries> = withContext(Dispatchers.IO) {
        runCatching {
            when (series.sourceId) {
                "weebcentral" -> enrichWeebCentral(series)
                "mangakatana" -> enrichMangaKatana(series)
                "mangapill" -> enrichMangaPill(series)
                "novelbuddy" -> enrichNovelBuddy(series)
                "freewebnovel" -> enrichFreeWebNovel(series)
                "standardebooks" -> enrichStandardEbooks(series)
                else -> series
            }
        }
    }

    suspend fun getChapters(sourceId: String, externalId: String): Result<List<SourceChapter>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (sourceId) {
                    "weebcentral" -> chaptersWeebCentral(externalId)
                    "mangakatana" -> chaptersMangaKatana(externalId)
                    "mangapill" -> chaptersMangaPill(externalId)
                    "mangahook" -> chaptersMangaHook(externalId)
                    "novelbuddy" -> chaptersNovelBuddy(externalId)
                    "freewebnovel" -> chaptersFreeWebNovel(externalId)
                    "gutendex" -> chaptersGutendex(externalId)
                    "syosetu" -> chaptersSyosetu(externalId)
                    "standardebooks" -> chaptersStandardEbooks(externalId)
                    "mangadex" -> chaptersMangaDex(externalId)
                    "royalroad" -> chaptersRoyalRoad(externalId)
                    else -> throw SourceException("Unsupported source: $sourceId")
                }
            }
        }

    suspend fun getChapterContent(
        sourceId: String,
        chapterId: String,
        dataSaver: Boolean = false
    ): Result<ChapterContent> = withContext(Dispatchers.IO) {
        runCatching {
            when (sourceId) {
                "weebcentral" -> contentWeebCentral(chapterId)
                "mangakatana" -> contentMangaKatana(chapterId)
                "mangapill" -> contentMangaPill(chapterId)
                "mangahook" -> contentMangaHook(chapterId)
                "novelbuddy" -> contentNovelBuddy(chapterId)
                "freewebnovel" -> contentFreeWebNovel(chapterId)
                "gutendex" -> contentGutendex(chapterId)
                "syosetu" -> contentSyosetu(chapterId)
                "standardebooks" -> contentStandardEbooks(chapterId)
                "mangadex" -> contentMangaDex(chapterId, dataSaver)
                "royalroad" -> contentRoyalRoad(chapterId)
                else -> throw SourceException("Unsupported source: $sourceId")
            }
        }
    }

    suspend fun downloadChapterToCache(
        storage: LocalStorage,
        seriesId: String,
        sourceId: String,
        chapterId: String,
        dataSaver: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): Result<Pair<Int, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val content = getChapterContent(sourceId, chapterId, dataSaver).getOrThrow()
            val dir = storage.chapterCacheDir(seriesId, chapterId).apply { mkdirs() }
            if (content.mediaType == "manga") {
                if (content.pages.isEmpty()) throw SourceException("Chapter has no pages to download.")
                val localPaths = mutableListOf<String>()
                val referer = refererForSource(sourceId)
                content.pages.forEachIndexed { idx, url ->
                    val ext = url.substringBefore("?").substringAfterLast(".", "jpg").let {
                        if (it.length in 2..4 && it.all { c -> c.isLetterOrDigit() }) it else "jpg"
                    }
                    val file = File(dir, "page_${idx.toString().padStart(3, '0')}.$ext")
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .header("Referer", referer)
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw SourceException("Failed to download page ${idx + 1} (HTTP ${resp.code})")
                        }
                        resp.body?.byteStream()?.use { input ->
                            file.outputStream().use { out -> input.copyTo(out) }
                        } ?: throw SourceException("Empty response for page ${idx + 1}")
                    }
                    localPaths.add(file.absolutePath)
                    onProgress((idx + 1).toFloat() / content.pages.size.toFloat())
                }
                val bytes = storage.saveOfflineChapterContent(
                    seriesId,
                    chapterId,
                    ChapterContent(mediaType = "manga", pages = localPaths, isOffline = true)
                )
                localPaths.size to bytes
            } else {
                val text = content.htmlContent.orEmpty()
                if (text.isBlank()) throw SourceException("Chapter text is empty.")
                onProgress(0.8f)
                val bytes = storage.saveOfflineChapterContent(
                    seriesId,
                    chapterId,
                    ChapterContent(mediaType = "novel", htmlContent = text, isOffline = true)
                )
                onProgress(1f)
                1 to bytes
            }
        }
    }

    // ==================== 1. WEEBCENTRAL (MANGA, VERIFIED) ====================

    private fun extractWeebCentralId(href: String): String {
        val m = Regex("/series/([^/?#]+)").find(href)
        return m?.groupValues?.get(1) ?: href.trim('/')
    }

    private fun extractBestImage(el: org.jsoup.nodes.Element?): String {
        if (el == null) return ""
        val img = el.selectFirst("img")
        val raw = img?.attr("src").orEmpty()
            .ifBlank { img?.attr("data-src").orEmpty() }
            .ifBlank { el.selectFirst("source")?.attr("srcset")?.substringBefore(" ").orEmpty() }
        return normalizeUrl("https://weebcentral.com", raw)
    }

    private fun popularWeebCentral(): List<SourceSeries> {
        val (_, html) = executeGet(
            "https://weebcentral.com/search/data?sort=Popularity&order=Descending&display_mode=Full+Display",
            "https://weebcentral.com/",
            "WeebCentral"
        )
        val doc = Jsoup.parse(html, "https://weebcentral.com")
        val seen = HashSet<String>()
        val results = mutableListOf<SourceSeries>()
        for (article in doc.select("article")) {
            val link = article.selectFirst("a[href*=\"/series/\"]") ?: continue
            val id = extractWeebCentralId(link.attr("href"))
            if (!seen.add(id)) continue
            val img = article.selectFirst("img")
            val title = img?.attr("alt")?.removeSuffix(" cover")?.trim()
                ?.ifBlank { article.selectFirst(".line-clamp-1, .text-ellipsis, .truncate, h3, h2")?.text()?.trim() }
                ?.ifBlank { link.text().trim() }
                .orEmpty()
            val cleanTitle = if (title.isBlank()) id else title
            val cover = extractBestImage(article)
            results.add(
                SourceSeries(
                    externalId = id,
                    sourceId = "weebcentral",
                    title = cleanTitle,
                    author = "WeebCentral",
                    coverUrl = cover,
                    status = "ongoing",
                    mediaType = "manga"
                )
            )
        }
        return if (results.isNotEmpty()) results.take(30) else searchWeebCentral("one")
    }

    private fun searchWeebCentral(
        query: String,
        filters: BrowseFilters = BrowseFilters(),
        page: Int = 1
    ): List<SourceSeries> {
        val sortParam = when (filters.sort.lowercase()) {
            "latest" -> "Latest Updates"
            "newest" -> "Recently Added"
            "alphabet" -> "Alphabet"
            else -> if (query.isBlank()) "Popularity" else "Best Match"
        }
        val offset = (page.coerceAtLeast(1) - 1) * 32
        val params = StringBuilder("https://weebcentral.com/search/data?display_mode=Full+Display&offset=$offset")
        params.append("&sort=").append(URLEncoder.encode(sortParam, "UTF-8"))
        if (query.isBlank()) params.append("&order=Descending")
        else params.append("&text=").append(URLEncoder.encode(query.trim(), "UTF-8"))
        if (filters.comicType.isNotBlank()) {
            params.append("&included_type=").append(URLEncoder.encode(filters.comicType, "UTF-8"))
        }
        if (filters.status.isNotBlank()) {
            val mapped = when (filters.status.lowercase()) {
                "ongoing" -> "Ongoing"
                "completed", "complete" -> "Complete"
                "hiatus" -> "Hiatus"
                "canceled", "cancelled" -> "Canceled"
                else -> filters.status
            }
            params.append("&included_status=").append(URLEncoder.encode(mapped, "UTF-8"))
        }
        if (filters.genre.isNotBlank()) {
            params.append("&included_tag=").append(URLEncoder.encode(filters.genre, "UTF-8"))
        }
        val (_, html) = executeGet(
            params.toString(),
            "https://weebcentral.com/",
            "WeebCentral"
        )
        val doc = Jsoup.parse(html, "https://weebcentral.com")
        val seen = HashSet<String>()
        val results = mutableListOf<SourceSeries>()
        for (article in doc.select("article")) {
            val link = article.selectFirst("a[href*=\"/series/\"]") ?: continue
            val id = extractWeebCentralId(link.attr("href"))
            if (!seen.add(id)) continue
            val title = article.selectFirst("a.link-hover, .line-clamp-1, .text-lg, .font-semibold")?.text()
                ?.ifBlank { link.attr("title") }
                ?.ifBlank { article.selectFirst("img")?.attr("alt") }
                ?.ifBlank { link.text() }
                ?.trim()
                .orEmpty()
            val cover = extractBestImage(article)
            val tags = article.select("strong:contains(Tag) ~ span, .badge").map { it.text().trim() }
                .filter { it.isNotBlank() && it.length < 28 }.distinct().take(6)
            val status = article.text().let {
                when {
                    it.contains("Complete", ignoreCase = true) -> "completed"
                    it.contains("Hiatus", ignoreCase = true) -> "hiatus"
                    else -> "ongoing"
                }
            }
            val author = article.select("a[href*=\"/search?author=\"]").joinToString(", ") { it.text().trim() }
                .ifBlank { "WeebCentral" }
            results.add(
                SourceSeries(
                    externalId = id,
                    sourceId = "weebcentral",
                    title = title.ifBlank { id },
                    author = author,
                    coverUrl = cover,
                    status = status,
                    mediaType = "manga",
                    tags = tags
                )
            )
        }
        return results.take(30)
    }

    private fun enrichWeebCentral(series: SourceSeries): SourceSeries {
        val (_, html) = executeGet(
            "https://weebcentral.com/series/${series.externalId}",
            "https://weebcentral.com/",
            "WeebCentral"
        )
        val doc = Jsoup.parse(html, "https://weebcentral.com")
        val synopsis = doc.selectFirst("p.whitespace-pre-line")?.text()?.trim()
            ?.ifBlank { doc.selectFirst("section p")?.text()?.trim() }
            .orEmpty()
        val author = doc.select("a[href*=\"author=\"]").joinToString(", ") { it.text().trim() }
            .ifBlank { series.author }
        val tags = doc.select("a[href*=\"included_tag=\"]").map { it.text().trim() }
            .filter { it.isNotBlank() }.distinct().take(8)
        val cover = doc.selectFirst("picture img")?.attr("src")?.let { normalizeUrl("https://weebcentral.com", it) }
            ?.ifBlank { series.coverUrl } ?: series.coverUrl
        return series.copy(
            author = author,
            coverUrl = cover,
            synopsis = synopsis.ifBlank { series.synopsis },
            tags = tags.ifEmpty { series.tags }
        )
    }

    private fun chaptersWeebCentral(externalId: String): List<SourceChapter> {
        val id = extractWeebCentralId(externalId)
        val (_, html) = executeGet(
            "https://weebcentral.com/series/$id/full-chapter-list",
            "https://weebcentral.com/series/$id",
            "WeebCentral"
        )
        val doc = Jsoup.parse(html, "https://weebcentral.com")
        val chapters = mutableListOf<SourceChapter>()
        for (a in doc.select("a[href*=\"/chapters/\"]")) {
            val href = a.attr("href")
            val chId = Regex("/chapters/([^/?#]+)").find(href)?.groupValues?.get(1) ?: continue
            val rawLabel = a.selectFirst("span.grow span")?.text()
                ?.ifBlank { a.text() }
                ?.trim()
                .orEmpty()
            val num = Regex("(\\d+(?:\\.\\d+)?)").find(rawLabel)?.groupValues?.get(1) ?: "${chapters.size + 1}"
            val time = a.selectFirst("time")?.attr("datetime")?.substringBefore("T").orEmpty()
            chapters.add(
                SourceChapter(
                    id = chId,
                    number = num,
                    title = rawLabel.replace(Regex("\\s+"), " "),
                    publishedAt = time,
                    scanlator = "WeebCentral",
                    externalUrl = normalizeUrl("https://weebcentral.com", href)
                )
            )
        }
        return chapters
    }

    private fun contentWeebCentral(chapterId: String): ChapterContent {
        val id = Regex("/chapters/([^/?#]+)").find(chapterId)?.groupValues?.get(1) ?: chapterId.trim('/')
        val (_, html) = executeGet(
            "https://weebcentral.com/chapters/$id/images?is_prev=False&current_page=1&reading_style=long_strip",
            "https://weebcentral.com/chapters/$id",
            "WeebCentral"
        )
        val doc = Jsoup.parse(html, "https://weebcentral.com")
        val pages = doc.select("section img, img").mapNotNull { img ->
            val src = img.attr("src").ifBlank { img.attr("data-src") }.trim()
            if (src.startsWith("http") && !src.contains("/static/")) src else null
        }.distinct()
        return ChapterContent(mediaType = "manga", pages = pages)
    }

    // ==================== 2. MANGAKATANA (MANGA, VERIFIED) ====================

    private fun popularMangaKatana(page: Int, filters: BrowseFilters = BrowseFilters()): List<SourceSeries> {
        val p = page.coerceAtLeast(1)
        val url = if (filters.genre.isNotBlank()) {
            val slug = filters.genre.trim().lowercase().replace(' ', '-')
            if (p > 1) "https://mangakatana.com/genre/$slug/page/$p" else "https://mangakatana.com/genre/$slug"
        } else {
            "https://mangakatana.com/manga/page/$p?filter=1&include_mode=and&chapters=1&order=latest"
        }
        val (_, html) = executeGet(url, "https://mangakatana.com/", "MangaKatana")
        val list = parseMangaKatanaList(html)
        return if (filters.status.isNotBlank()) {
            val target = if (filters.status.equals("complete", true)) "completed" else filters.status.lowercase()
            list.filter { it.status.lowercase().contains(target) }
        } else list
    }

    private fun searchMangaKatana(query: String, page: Int, filters: BrowseFilters = BrowseFilters()): List<SourceSeries> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val url = if (page <= 1) {
            "https://mangakatana.com/?search=$q&search_by=book_name"
        } else {
            "https://mangakatana.com/page/$page?search=$q&search_by=book_name"
        }
        val (_, html) = executeGet(url, "https://mangakatana.com/", "MangaKatana")
        val list = parseMangaKatanaList(html)
        if (list.isNotEmpty()) return list

        // Direct redirect to single manga page
        val doc = Jsoup.parse(html, "https://mangakatana.com")
        val singleTitle = doc.selectFirst(".info .heading")?.text()?.trim() ?: return emptyList()
        val canonical = doc.selectFirst("link[rel=canonical]")?.attr("href").orEmpty()
        val extId = canonical.substringAfter("mangakatana.com/").trim('/')
        val cover = doc.selectFirst(".cover img")?.attr("src").orEmpty()
        return if (extId.isNotBlank()) {
            listOf(
                SourceSeries(
                    externalId = extId,
                    sourceId = "mangakatana",
                    title = singleTitle,
                    author = "MangaKatana",
                    coverUrl = normalizeUrl("https://mangakatana.com", cover),
                    mediaType = "manga"
                )
            )
        } else emptyList()
    }

    private fun parseMangaKatanaList(html: String): List<SourceSeries> {
        val doc = Jsoup.parse(html, "https://mangakatana.com")
        return doc.select("#book_list .item").mapNotNull { item ->
            val link = item.selectFirst(".title a") ?: return@mapNotNull null
            val href = normalizeUrl("https://mangakatana.com", link.attr("href"))
            val extId = href.substringAfter("mangakatana.com/").trim('/')
            if (extId.isBlank()) return@mapNotNull null
            val img = item.selectFirst(".wrap_img img")
            val cover = normalizeUrl(
                "https://mangakatana.com",
                img?.attr("src").orEmpty().ifBlank { img?.attr("data-src").orEmpty() }
            )
            val synopsis = item.selectFirst(".summary")?.text()?.trim().orEmpty()
            val status = item.selectFirst(".status")?.text()?.trim()?.lowercase().orEmpty().ifBlank { "ongoing" }
            val tags = item.select(".genres a").map { it.text().trim() }.filter { it.isNotBlank() }.take(6)
            SourceSeries(
                externalId = extId,
                sourceId = "mangakatana",
                title = link.text().trim(),
                author = "MangaKatana",
                coverUrl = cover,
                synopsis = synopsis,
                status = status,
                mediaType = "manga",
                tags = tags
            )
        }.take(30)
    }

    private fun enrichMangaKatana(series: SourceSeries): SourceSeries {
        val (_, html) = executeGet(
            "https://mangakatana.com/${series.externalId.trimStart('/')}",
            "https://mangakatana.com/",
            "MangaKatana"
        )
        val doc = Jsoup.parse(html, "https://mangakatana.com")
        val synopsis = doc.selectFirst(".summary p")?.text()?.trim().orEmpty()
        val author = doc.select(".author").joinToString(", ") { it.text().trim() }.ifBlank { series.author }
        val status = doc.selectFirst(".value.status")?.text()?.trim()?.lowercase().orEmpty().ifBlank { series.status }
        val tags = doc.select(".genres a").map { it.text().trim() }.filter { it.isNotBlank() }.take(8)
        return series.copy(
            author = author,
            synopsis = synopsis.ifBlank { series.synopsis },
            status = status,
            tags = tags.ifEmpty { series.tags }
        )
    }

    private fun chaptersMangaKatana(externalId: String): List<SourceChapter> {
        val path = externalId.trimStart('/')
        val (_, html) = executeGet(
            "https://mangakatana.com/$path",
            "https://mangakatana.com/",
            "MangaKatana"
        )
        val doc = Jsoup.parse(html, "https://mangakatana.com")
        val rows = doc.select(".chapters table tr")
        return rows.mapIndexedNotNull { idx, tr ->
            val a = tr.selectFirst(".chapter a") ?: return@mapIndexedNotNull null
            val href = normalizeUrl("https://mangakatana.com", a.attr("href"))
            val chId = href.substringAfter("mangakatana.com/").trim('/')
            val title = a.text().trim()
            val num = Regex("(\\d+(?:\\.\\d+)?)").find(title)?.groupValues?.get(1) ?: "${rows.size - idx}"
            val date = tr.selectFirst(".update_time")?.text()?.trim().orEmpty()
            SourceChapter(
                id = chId,
                number = num,
                title = title,
                publishedAt = date,
                scanlator = "MangaKatana",
                externalUrl = href
            )
        }
    }

    private fun contentMangaKatana(chapterId: String): ChapterContent {
        val path = chapterId.trimStart('/')
        val (_, html) = executeGet(
            "https://mangakatana.com/$path",
            "https://mangakatana.com/",
            "MangaKatana"
        )
        val pages = mutableListOf<String>()
        // MangaKatana embeds image URLs in JS var thzq=[...] or var ytaw=[...]
        val jsMatch = Regex("var\\s+(?:thzq|ytaw|uhtz)\\s*=\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL)
            .find(html)
        if (jsMatch != null) {
            Regex("['\"](https?://[^'\"]+)['\"]").findAll(jsMatch.groupValues[1]).forEach { m ->
                pages.add(m.groupValues[1])
            }
        }
        if (pages.isEmpty()) {
            val doc = Jsoup.parse(html, "https://mangakatana.com")
            doc.select("#imgs .wrap_img img, .wrap_img img").forEach { img ->
                val src = img.attr("data-src").ifBlank { img.attr("src") }.trim()
                if (src.startsWith("http")) pages.add(src)
            }
        }
        return ChapterContent(mediaType = "manga", pages = pages.distinct())
    }

    // ==================== 3. NOVELBUDDY (ENGLISH NOVELS, VERIFIED NEXT.JS + API) ====================

    private fun extractNextData(html: String): JSONObject? {
        val doc = Jsoup.parse(html, "https://novelbuddy.me")
        val script = doc.selectFirst("script#__NEXT_DATA__")?.data() ?: return null
        return runCatching { JSONObject(script).optJSONObject("props")?.optJSONObject("pageProps") }.getOrNull()
    }

    private fun parseNovelBuddyItem(item: JSONObject): SourceSeries? {
        val url = item.optString("url").trimStart('/')
        val title = item.optString("name")
        if (url.isBlank() || title.isBlank()) return null
        val tagsArr = item.optJSONArray("genres")
        val tags = mutableListOf<String>()
        if (tagsArr != null) {
            for (i in 0 until minOf(tagsArr.length(), 6)) {
                val g = tagsArr.opt(i)
                val name = when (g) {
                    is JSONObject -> g.optString("name")
                    else -> g?.toString().orEmpty()
                }
                if (name.isNotBlank()) tags.add(name)
            }
        }
        val isMtl = item.optBoolean("isMtl", false) ||
            item.optBoolean("isAi", false) ||
            tags.any { it.equals("mtl", true) || it.contains("ai-generated", true) } ||
            item.optString("summary").contains("machine translated", true) ||
            item.optString("summary").contains("ai-generated", true)
        return SourceSeries(
            externalId = url,
            sourceId = "novelbuddy",
            title = title,
            author = "NovelBuddy",
            coverUrl = item.optString("cover"),
            synopsis = item.optString("summary"),
            status = item.optString("status", "ongoing"),
            mediaType = "novel",
            tags = tags,
            isMtl = isMtl
        )
    }

    private fun popularNovelBuddy(page: Int): List<SourceSeries> {
        return searchNovelBuddy("", page, BrowseFilters())
    }

    private fun searchNovelBuddy(
        query: String,
        page: Int,
        filters: BrowseFilters = BrowseFilters()
    ): List<SourceSeries> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val url = StringBuilder("https://novelbuddy.me/search?q=$q&page=${page.coerceAtLeast(1)}")
        if (filters.status.isNotBlank()) {
            val st = when (filters.status.lowercase()) {
                "complete", "completed" -> "completed"
                "canceled", "cancelled" -> "cancelled"
                else -> filters.status.lowercase()
            }
            url.append("&status=").append(URLEncoder.encode(st, "UTF-8"))
        }
        if (filters.genre.isNotBlank()) {
            val slug = filters.genre.trim().lowercase().replace(' ', '-')
            url.append("&genres=").append(URLEncoder.encode(slug, "UTF-8"))
        }
        if (filters.sort.isNotBlank()) {
            val s = if (filters.sort == "alphabet") "alphabetical" else filters.sort
            url.append("&sort=").append(URLEncoder.encode(s, "UTF-8"))
        }
        val (_, html) = executeGet(
            url.toString(),
            "https://novelbuddy.me/",
            "NovelBuddy"
        )
        val pp = extractNextData(html) ?: return emptyList()
        val arr = pp.optJSONArray("ssrItems") ?: return emptyList()
        val results = mutableListOf<SourceSeries>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val parsed = parseNovelBuddyItem(obj) ?: continue
            if (filters.excludeAiMtl && parsed.isMtl) continue
            if (filters.status.isNotBlank()) {
                val target = if (filters.status.equals("complete", true)) "completed" else filters.status.lowercase()
                if (!parsed.status.lowercase().contains(target)) continue
            }
            if (filters.genre.isNotBlank() && parsed.tags.none { it.contains(filters.genre, true) }) continue
            results.add(parsed)
        }
        return results
    }

    private fun enrichNovelBuddy(series: SourceSeries): SourceSeries {
        val path = series.externalId.trimStart('/')
        val (_, html) = executeGet(
            "https://novelbuddy.me/$path",
            "https://novelbuddy.me/",
            "NovelBuddy"
        )
        val item = extractNextData(html)?.optJSONObject("initialManga") ?: return series
        return parseNovelBuddyItem(item) ?: series
    }

    private fun chaptersNovelBuddy(externalId: String): List<SourceChapter> {
        val slugPart = externalId.trimStart('/').removePrefix("titles/").substringBefore('/')
        val hsid = slugPart.substringBefore('-')
        val (_, body) = executeGet(
            "https://api.novelbuddy.me/titles/$hsid/chapters?limit=200",
            "https://novelbuddy.me/",
            "NovelBuddy"
        )
        val arr = JSONObject(body).optJSONObject("data")?.optJSONArray("chapters") ?: return emptyList()
        val list = mutableListOf<SourceChapter>()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            val chUrl = c.optString("url").trimStart('/')
            val name = c.optString("name", "Chapter")
            val num = c.optDouble("number", 0.0).let { n -> if (n % 1.0 == 0.0) n.toInt().toString() else n.toString() }
            list.add(
                SourceChapter(
                    id = chUrl,
                    number = num,
                    title = name,
                    publishedAt = c.optString("updated_at"),
                    scanlator = "NovelBuddy",
                    externalUrl = "https://novelbuddy.me/$chUrl"
                )
            )
        }
        return list
    }

    private fun contentNovelBuddy(chapterId: String): ChapterContent {
        val path = chapterId.trimStart('/')
        val (_, html) = executeGet(
            "https://novelbuddy.me/$path",
            "https://novelbuddy.me/",
            "NovelBuddy"
        )
        val ch = extractNextData(html)?.optJSONObject("initialChapter")
        val raw = ch?.optString("content").orEmpty()
        val text = if (raw.isBlank()) {
            "Unable to extract chapter text from NovelBuddy."
        } else {
            val doc = Jsoup.parse(raw)
            doc.select("script, style, iframe, nav").remove()
            val paras = doc.select("p").map { it.text().trim() }.filter { it.isNotBlank() }
            val joined = if (paras.isNotEmpty()) paras.joinToString("\n\n") else doc.text().trim()
            safeParagraphs(joined)
        }
        return ChapterContent(mediaType = "novel", htmlContent = text)
    }

    // ==================== 4. GUTENDEX (FREE ENGLISH BOOKS JSON API, VERIFIED) ====================

    private fun searchGutendex(query: String, page: Int): List<SourceSeries> {
        val p = page.coerceAtLeast(1)
        val url = if (query.isBlank()) {
            "https://gutendex.com/books/?page=$p&languages=en"
        } else {
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            "https://gutendex.com/books/?page=$p&languages=en&search=$q"
        }
        val (_, body) = executeGet(url, "https://gutendex.com/", "Gutendex")
        val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
        val list = mutableListOf<SourceSeries>()
        for (i in 0 until results.length()) {
            val book = results.getJSONObject(i)
            val id = book.getInt("id").toString()
            val title = book.optString("title", "Untitled")
            val authorsArr = book.optJSONArray("authors") ?: JSONArray()
            val author = if (authorsArr.length() > 0) {
                authorsArr.getJSONObject(0).optString("name", "Public Domain")
            } else "Public Domain"
            val formats = book.optJSONObject("formats") ?: JSONObject()
            val cover = formats.optString("image/jpeg", "")
            val subjects = book.optJSONArray("subjects") ?: JSONArray()
            val tags = (0 until minOf(subjects.length(), 4)).map { subjects.optString(it) }
                .map { it.substringBefore(" -- ").trim() }
                .filter { it.isNotBlank() && it.length < 32 }
            val synopsis = book.optJSONArray("summaries")?.optString(0).orEmpty()
                .ifBlank { "Public domain book available from Project Gutenberg via Gutendex." }
            list.add(
                SourceSeries(
                    externalId = id,
                    sourceId = "gutendex",
                    title = title,
                    author = author,
                    coverUrl = cover,
                    synopsis = synopsis,
                    status = "completed",
                    mediaType = "novel",
                    tags = tags
                )
            )
        }
        return list
    }

    private fun chaptersGutendex(externalId: String): List<SourceChapter> {
        val (_, body) = executeGet(
            "https://gutendex.com/books/$externalId/",
            "https://gutendex.com/",
            "Gutendex"
        )
        val book = JSONObject(body)
        val formats = book.optJSONObject("formats") ?: JSONObject()
        val textUrl = formats.optString("text/plain; charset=utf-8")
            .ifBlank { formats.optString("text/plain; charset=us-ascii") }
            .ifBlank { formats.optString("text/plain") }
            .ifBlank { formats.optString("text/html") }
        if (textUrl.isBlank()) throw SourceException("No readable text format found for book #$externalId.")

        // Provide 8 clean reading sections (offsets) so users can resume chapter by chapter
        val encoded = URLEncoder.encode(textUrl, "UTF-8")
        return (1..8).map { part ->
            SourceChapter(
                id = "$externalId|$part|$encoded",
                number = part.toString(),
                title = "Part $part of 8",
                publishedAt = "Public Domain",
                scanlator = "Gutendex",
                externalUrl = textUrl
            )
        }
    }

    private fun contentGutendex(chapterId: String): ChapterContent {
        val parts = chapterId.split("|", limit = 3)
        if (parts.size < 3) throw SourceException("Invalid Gutendex chapter id.")
        val bookId = parts[0]
        val partNum = parts[1].toIntOrNull()?.coerceIn(1, 8) ?: 1
        val textUrl = java.net.URLDecoder.decode(parts[2], "UTF-8")
        val clean = getCachedBookText("gutendex:$bookId") ?: run {
            val (_, raw) = executeGet(textUrl, "https://gutendex.com/", "Gutendex")
            val parsed = if (textUrl.endsWith(".htm") || textUrl.endsWith(".html") || raw.contains("<html", ignoreCase = true)) {
                val doc = Jsoup.parse(raw)
                doc.select("script, style, svg, nav").remove()
                doc.select("p").map { it.text().trim() }.filter { it.isNotBlank() }.joinToString("\n\n")
                    .ifBlank { doc.body().text().trim() }
            } else {
                raw.substringAfter("*** START OF", raw).substringAfter("***", raw)
                    .substringBefore("*** END OF")
                    .replace("\r\n", "\n")
                    .trim()
            }
            cacheBookText("gutendex:$bookId", parsed)
            parsed
        }
        val chunkSize = (clean.length / 8).coerceAtLeast(1)
        val start = (partNum - 1) * chunkSize
        val end = if (partNum == 8) clean.length else (partNum * chunkSize).coerceAtMost(clean.length)
        val slice = if (start < clean.length) safeParagraphs(clean.substring(start, end).trim()) else ""
        return ChapterContent(mediaType = "novel", htmlContent = slice.ifBlank { "End of book." })
    }

    // ==================== 5. SYOSETU (JP WEB NOVELS JSON API, VERIFIED) ====================

    private fun searchSyosetu(query: String, page: Int): List<SourceSeries> {
        val offset = ((page.coerceAtLeast(1) - 1) * 20) + 1
        val qPart = if (query.isNotBlank()) "&word=${URLEncoder.encode(query.trim(), "UTF-8")}" else "&order=hyoka"
        val url = "https://api.syosetu.com/novelapi/api/?out=json&lim=20&st=$offset$qPart"
        val (_, body) = executeGet(url, "https://ncode.syosetu.com/", "Syosetu")
        val arr = JSONArray(body)
        val list = mutableListOf<SourceSeries>()
        // Skip index 0 which is {"allcount": N}
        for (i in 1 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val ncode = obj.optString("ncode").lowercase()
            if (ncode.isBlank()) continue
            val title = obj.optString("title", ncode)
            val author = obj.optString("writer", "Syosetu")
            val synopsis = obj.optString("story", "")
            val status = if (obj.optInt("end", 1) == 0) "completed" else "ongoing"
            val keyword = obj.optString("keyword", "")
            val tags = keyword.split(" ", "　").map { it.trim() }.filter { it.isNotBlank() }.take(5)
            list.add(
                SourceSeries(
                    externalId = ncode,
                    sourceId = "syosetu",
                    title = title,
                    author = author,
                    coverUrl = "",
                    synopsis = synopsis,
                    status = status,
                    mediaType = "novel",
                    tags = tags
                )
            )
        }
        return list
    }

    private fun chaptersSyosetu(externalId: String): List<SourceChapter> {
        val ncode = externalId.lowercase().trim('/')
        val (_, html) = executeGet(
            "https://ncode.syosetu.com/$ncode/",
            "https://ncode.syosetu.com/",
            "Syosetu"
        )
        val doc = Jsoup.parse(html, "https://ncode.syosetu.com")
        val items = doc.select(".p-eplist__sublist, .novel_sublist2")
        if (items.isNotEmpty()) {
            return items.mapIndexedNotNull { idx, el ->
                val a = el.selectFirst("a[href]") ?: return@mapIndexedNotNull null
                val href = normalizeUrl("https://ncode.syosetu.com", a.attr("href"))
                val chPath = href.substringAfter("ncode.syosetu.com/").trim('/')
                val date = el.selectFirst(".p-eplist__update, .long_update")?.text()?.trim().orEmpty()
                SourceChapter(
                    id = chPath,
                    number = "${idx + 1}",
                    title = a.text().trim(),
                    publishedAt = date,
                    scanlator = "Syosetu",
                    externalUrl = href
                )
            }
        }
        // Short story (single chapter)
        return listOf(
            SourceChapter(
                id = "$ncode/1",
                number = "1",
                title = doc.selectFirst(".p-novel__title, .novel_title")?.text()?.trim() ?: "Story",
                scanlator = "Syosetu",
                externalUrl = "https://ncode.syosetu.com/$ncode/"
            )
        )
    }

    private fun contentSyosetu(chapterId: String): ChapterContent {
        val path = chapterId.trim('/')
        val url = "https://ncode.syosetu.com/$path/"
        val (_, html) = executeGet(url, "https://ncode.syosetu.com/", "Syosetu")
        val doc = Jsoup.parse(html, "https://ncode.syosetu.com")
        val bodyEl = doc.selectFirst(".p-novel__text, #novel_honbun")
        val text = if (bodyEl != null) {
            bodyEl.select("p").map { it.text().trim() }.filter { it.isNotBlank() }.joinToString("\n\n")
                .ifBlank { bodyEl.text().trim() }
        } else {
            "Unable to parse Syosetu chapter."
        }
        return ChapterContent(mediaType = "novel", htmlContent = text)
    }

    // ==================== 6. STANDARD EBOOKS (ENGLISH PUBLIC DOMAIN, VERIFIED) ====================

    private fun searchStandardEbooks(query: String, page: Int): List<SourceSeries> {
        val p = page.coerceAtLeast(1)
        val url = if (query.isBlank()) {
            "https://standardebooks.org/ebooks?page=$p"
        } else {
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            "https://standardebooks.org/ebooks?query=$q&page=$p"
        }
        val (_, html) = executeGet(url, "https://standardebooks.org/", "Standard Ebooks")
        val doc = Jsoup.parse(html, "https://standardebooks.org")
        val items = doc.select("ol.ebooks-list li[typeof*=Book], ol.ebooks-list li")
        return items.mapNotNull { li ->
            val link = li.selectFirst("p a[href*=\"/ebooks/\"], a[property=url]") ?: return@mapNotNull null
            val href = normalizeUrl("https://standardebooks.org", link.attr("href"))
            val extId = href.substringAfter("standardebooks.org/").trim('/')
            if (extId.isBlank() || !extId.startsWith("ebooks/")) return@mapNotNull null
            val title = li.selectFirst("[property=schema:name], p a")?.text()?.trim().orEmpty()
            val author = li.selectFirst("[property=schema:author], .author a, p.author")?.text()?.trim()
                .orEmpty().ifBlank { "Standard Ebooks" }
            val img = li.selectFirst("img")
            val cover = normalizeUrl(
                "https://standardebooks.org",
                img?.attr("src").orEmpty().ifBlank { img?.attr("srcset")?.substringBefore(" ").orEmpty() }
            )
            SourceSeries(
                externalId = extId,
                sourceId = "standardebooks",
                title = title.ifBlank { extId.substringAfterLast("/") },
                author = author,
                coverUrl = cover,
                synopsis = "Curated public domain edition from Standard Ebooks.",
                status = "completed",
                mediaType = "novel"
            )
        }.take(24)
    }

    private fun enrichStandardEbooks(series: SourceSeries): SourceSeries {
        val (_, html) = executeGet(
            "https://standardebooks.org/${series.externalId.trimStart('/')}",
            "https://standardebooks.org/",
            "Standard Ebooks"
        )
        val doc = Jsoup.parse(html, "https://standardebooks.org")
        val desc = doc.selectFirst("#description")?.text()?.trim().orEmpty()
        val tags = doc.select("ul.tags li a").map { it.text().trim() }.filter { it.isNotBlank() }.take(6)
        return series.copy(
            synopsis = desc.ifBlank { series.synopsis },
            tags = tags.ifEmpty { series.tags }
        )
    }

    private fun chaptersStandardEbooks(externalId: String): List<SourceChapter> {
        val path = externalId.trimStart('/')
        return (1..8).map { part ->
            SourceChapter(
                id = "$path|$part",
                number = part.toString(),
                title = "Part $part of 8",
                publishedAt = "Public Domain",
                scanlator = "Standard Ebooks",
                externalUrl = "https://standardebooks.org/$path/text/single-page"
            )
        }
    }

    private fun contentStandardEbooks(chapterId: String): ChapterContent {
        val path = chapterId.substringBefore("|").trimStart('/')
        val part = chapterId.substringAfter("|", "1").toIntOrNull()?.coerceIn(1, 8) ?: 1
        val joined = getCachedBookText("se:$path") ?: run {
            val (_, html) = executeGet(
                "https://standardebooks.org/$path/text/single-page",
                "https://standardebooks.org/$path",
                "Standard Ebooks"
            )
            val doc = Jsoup.parse(html, "https://standardebooks.org")
            doc.select("script, style, svg, nav, header, footer").remove()
            val paras = doc.select("section p, article p, main p")
                .map { it.text().trim() }
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
            cacheBookText("se:$path", paras)
            paras
        }
        val chunkSize = (joined.length / 8).coerceAtLeast(1)
        val start = (part - 1) * chunkSize
        val end = if (part == 8) joined.length else (part * chunkSize).coerceAtMost(joined.length)
        val slice = if (start < joined.length) safeParagraphs(joined.substring(start, end).trim()) else ""
        return ChapterContent(
            mediaType = "novel",
            htmlContent = slice.ifBlank { "Unable to parse edition text." }
        )
    }

    // ==================== 7. MANGADEX (OPTIONAL, ISP/SSL DIAGNOSTICS) ====================

    private fun popularMangaDex(page: Int, filters: BrowseFilters = BrowseFilters()): List<SourceSeries> {
        val offset = (page.coerceAtLeast(1) - 1) * 20
        val url = StringBuilder(
            "https://api.mangadex.org/manga?limit=20&offset=$offset&order[followedCount]=desc&includes[]=cover_art&contentRating[]=safe&contentRating[]=suggestive"
        )
        appendMangaDexFilters(url, filters)
        val (_, body) = executeGet(url.toString(), "https://mangadex.org/", "MangaDex")
        return parseMangaDexList(body)
    }

    private fun searchMangaDex(query: String, page: Int, filters: BrowseFilters = BrowseFilters()): List<SourceSeries> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val offset = (page.coerceAtLeast(1) - 1) * 20
        val url = StringBuilder("https://api.mangadex.org/manga?title=$q&limit=20&offset=$offset&includes[]=cover_art")
        appendMangaDexFilters(url, filters)
        val (_, body) = executeGet(url.toString(), "https://mangadex.org/", "MangaDex")
        return parseMangaDexList(body)
    }

    private fun appendMangaDexFilters(url: StringBuilder, filters: BrowseFilters) {
        when (filters.comicType.lowercase()) {
            "manga" -> url.append("&originalLanguage[]=ja")
            "manhwa" -> url.append("&originalLanguage[]=ko")
            "manhua" -> url.append("&originalLanguage[]=zh&originalLanguage[]=zh-hk")
        }
        if (filters.status.isNotBlank()) {
            val st = when (filters.status.lowercase()) {
                "complete", "completed" -> "completed"
                "canceled", "cancelled" -> "cancelled"
                else -> filters.status.lowercase()
            }
            url.append("&status[]=").append(st)
        }
    }

    private fun parseMangaDexList(body: String): List<SourceSeries> {
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        val list = mutableListOf<SourceSeries>()
        for (i in 0 until data.length()) {
            val item = data.getJSONObject(i)
            val id = item.getString("id")
            val attrs = item.getJSONObject("attributes")
            val titleObj = attrs.getJSONObject("title")
            val title = titleObj.optString("en").ifBlank {
                titleObj.keys().asSequence().firstOrNull()?.let { titleObj.optString(it) } ?: "Untitled"
            }
            val descObj = attrs.optJSONObject("description")
            val synopsis = descObj?.optString("en").orEmpty()
            var coverFile = ""
            val rels = item.optJSONArray("relationships")
            if (rels != null) {
                for (j in 0 until rels.length()) {
                    val rel = rels.getJSONObject(j)
                    if (rel.optString("type") == "cover_art") {
                        coverFile = rel.optJSONObject("attributes")?.optString("fileName").orEmpty()
                    }
                }
            }
            val coverUrl = if (coverFile.isNotBlank()) "https://uploads.mangadex.org/covers/$id/$coverFile.256.jpg" else ""
            list.add(
                SourceSeries(
                    externalId = id,
                    sourceId = "mangadex",
                    title = title,
                    author = "MangaDex",
                    coverUrl = coverUrl,
                    synopsis = synopsis,
                    status = attrs.optString("status", "ongoing"),
                    mediaType = "manga"
                )
            )
        }
        return list
    }

    private fun chaptersMangaDex(externalId: String): List<SourceChapter> {
        val (_, body) = executeGet(
            "https://api.mangadex.org/manga/$externalId/feed?translatedLanguage[]=en&order[chapter]=desc&limit=100",
            "https://mangadex.org/",
            "MangaDex"
        )
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        val list = mutableListOf<SourceChapter>()
        for (i in 0 until data.length()) {
            val item = data.getJSONObject(i)
            val attrs = item.getJSONObject("attributes")
            list.add(
                SourceChapter(
                    id = item.getString("id"),
                    number = attrs.optString("chapter", "0"),
                    title = attrs.optString("title", ""),
                    publishedAt = attrs.optString("publishAt", "").substringBefore("T"),
                    scanlator = "MangaDex"
                )
            )
        }
        return list
    }

    private fun contentMangaDex(chapterId: String, dataSaver: Boolean): ChapterContent {
        val (_, body) = executeGet(
            "https://api.mangadex.org/at-home/server/$chapterId",
            "https://mangadex.org/",
            "MangaDex"
        )
        val obj = JSONObject(body)
        val baseUrl = obj.getString("baseUrl")
        val ch = obj.getJSONObject("chapter")
        val hash = ch.getString("hash")
        val folder = if (dataSaver) "data-saver" else "data"
        val key = if (dataSaver) "dataSaver" else "data"
        val data = ch.getJSONArray(key)
        val pages = (0 until data.length()).map { "$baseUrl/$folder/$hash/${data.getString(it)}" }
        return ChapterContent(mediaType = "manga", pages = pages)
    }

    // ==================== 8. ROYAL ROAD (OPTIONAL, CF DIAGNOSTICS) ====================

    private fun popularRoyalRoad(page: Int): List<SourceSeries> {
        val (_, html) = executeGet(
            "https://www.royalroad.com/fictions/best-rated?page=${page.coerceAtLeast(1)}",
            "https://www.royalroad.com/",
            "Royal Road"
        )
        return parseRoyalRoadList(html)
    }

    private fun searchRoyalRoad(query: String, page: Int): List<SourceSeries> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val (_, html) = executeGet(
            "https://www.royalroad.com/fictions/search?title=$q&page=${page.coerceAtLeast(1)}",
            "https://www.royalroad.com/",
            "Royal Road"
        )
        return parseRoyalRoadList(html)
    }

    private fun parseRoyalRoadList(html: String): List<SourceSeries> {
        val doc = Jsoup.parse(html, "https://www.royalroad.com")
        return doc.select(".fiction-list-item").take(20).mapNotNull { el ->
            val link = el.selectFirst(".fiction-title a") ?: return@mapNotNull null
            val href = link.attr("href").trimStart('/')
            val cover = el.selectFirst("img")?.attr("src").orEmpty()
            SourceSeries(
                externalId = href,
                sourceId = "royalroad",
                title = link.text().trim(),
                author = "Royal Road",
                coverUrl = cover,
                mediaType = "novel"
            )
        }
    }

    private fun chaptersRoyalRoad(externalId: String): List<SourceChapter> {
        val (_, html) = executeGet(
            "https://www.royalroad.com/${externalId.trimStart('/')}",
            "https://www.royalroad.com/",
            "Royal Road"
        )
        val doc = Jsoup.parse(html, "https://www.royalroad.com")
        return doc.select("#chapters tbody tr a[href]").mapIndexed { idx, a ->
            SourceChapter(
                id = a.attr("href").trimStart('/'),
                number = "${idx + 1}",
                title = a.text().trim(),
                scanlator = "Royal Road"
            )
        }
    }

    private fun contentRoyalRoad(chapterId: String): ChapterContent {
        val (_, html) = executeGet(
            "https://www.royalroad.com/${chapterId.trimStart('/')}",
            "https://www.royalroad.com/",
            "Royal Road"
        )
        val doc = Jsoup.parse(html, "https://www.royalroad.com")
        val text = doc.selectFirst(".chapter-inner.chapter-content")
            ?.select("p")?.joinToString("\n\n") { it.text().trim() }
            .orEmpty().ifBlank { "Unable to parse chapter." }
        return ChapterContent(mediaType = "novel", htmlContent = text)
    }

    // ==================== 9. MANGAPILL (MANGA/MANHWA) ====================

    private fun searchMangaPill(query: String, page: Int, filters: BrowseFilters = BrowseFilters()): List<SourceSeries> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val url = StringBuilder("https://mangapill.com/search?q=$q&page=${page.coerceAtLeast(1)}")
        if (filters.comicType.isNotBlank()) {
            url.append("&type=").append(URLEncoder.encode(filters.comicType.lowercase(), "UTF-8"))
        }
        if (filters.status.isNotBlank()) {
            val mapped = when (filters.status.lowercase()) {
                "ongoing" -> "publishing"
                "completed", "complete" -> "finished"
                "hiatus" -> "on+hiatus"
                "canceled", "cancelled" -> "discontinued"
                else -> ""
            }
            if (mapped.isNotBlank()) url.append("&status=").append(mapped)
        }
        if (filters.genre.isNotBlank()) {
            url.append("&genre=").append(URLEncoder.encode(filters.genre, "UTF-8"))
        }
        val (_, html) = executeGet(url.toString(), "https://mangapill.com/", "MangaPill")
        val doc = Jsoup.parse(html, "https://mangapill.com")
        val seen = HashSet<String>()
        val results = mutableListOf<SourceSeries>()
        for (card in doc.select("div.grid > div, div.my-3 > div")) {
            val link = card.selectFirst("a[href^=\"/manga/\"]") ?: continue
            val ext = link.attr("href").trimStart('/')
            if (ext.isBlank() || !seen.add(ext)) continue
            val img = card.selectFirst("img")
            val cover = img?.attr("data-src").orEmpty().ifBlank { img?.attr("src").orEmpty() }
            val title = card.selectFirst("div.font-black, div.leading-tight, div.text-secondary")?.text()?.trim()
                ?.ifBlank { img?.attr("alt")?.trim() }
                .orEmpty().ifBlank { ext.substringAfterLast('/').replace('-', ' ') }
            results.add(
                SourceSeries(
                    externalId = ext,
                    sourceId = "mangapill",
                    title = title,
                    author = "MangaPill",
                    coverUrl = normalizeUrl("https://mangapill.com", cover),
                    status = "ongoing",
                    mediaType = "manga"
                )
            )
        }
        return results.take(36)
    }

    private fun enrichMangaPill(series: SourceSeries): SourceSeries {
        val (_, html) = executeGet("https://mangapill.com/${series.externalId.trimStart('/')}", "https://mangapill.com/", "MangaPill")
        val doc = Jsoup.parse(html, "https://mangapill.com")
        val synopsis = doc.select("p.text-sm").map { it.text().trim() }.firstOrNull { it.length > 30 }.orEmpty()
        val tags = doc.select("a[href*=\"genre=\"]").map { it.text().trim() }.filter { it.isNotBlank() }.distinct().take(8)
        return series.copy(synopsis = synopsis.ifBlank { series.synopsis }, tags = tags.ifEmpty { series.tags })
    }

    private fun chaptersMangaPill(externalId: String): List<SourceChapter> {
        val (_, html) = executeGet("https://mangapill.com/${externalId.trimStart('/')}", "https://mangapill.com/", "MangaPill")
        val doc = Jsoup.parse(html, "https://mangapill.com")
        val seen = HashSet<String>()
        return doc.select("#chapters a[href^=\"/chapters/\"], a[href^=\"/chapters/\"]").mapNotNull { a ->
            val href = a.attr("href").trimStart('/')
            if (href.isBlank() || !seen.add(href)) return@mapNotNull null
            val title = a.text().trim()
            val num = Regex("(\\d+(?:\\.\\d+)?)").find(title)?.groupValues?.get(1) ?: "${seen.size}"
            SourceChapter(id = href, number = num, title = title, scanlator = "MangaPill")
        }
    }

    private fun contentMangaPill(chapterId: String): ChapterContent {
        val (_, html) = executeGet("https://mangapill.com/${chapterId.trimStart('/')}", "https://mangapill.com/", "MangaPill")
        val doc = Jsoup.parse(html, "https://mangapill.com")
        val pages = doc.select("chapter-page img, picture img, img.js-page").mapNotNull { img ->
            val src = img.attr("data-src").ifBlank { img.attr("src") }.trim()
            if (src.startsWith("http")) src else null
        }.distinct()
        return ChapterContent(mediaType = "manga", pages = pages)
    }

    // ==================== 10. MANGAHOOK / NATOMANGA ====================

    private fun searchMangaHook(query: String, page: Int): List<SourceSeries> {
        val q = query.trim().replace(' ', '_')
        val url = if (q.isBlank()) "https://www.natomanga.com/genre/all" else "https://www.natomanga.com/search/story/${URLEncoder.encode(q, "UTF-8")}"
        val (_, html) = executeGet(url, "https://www.natomanga.com/", "MangaHook")
        val doc = Jsoup.parse(html, "https://www.natomanga.com")
        return doc.select(".story_item, .list-truyen-item-wrap").take(24).mapNotNull { el ->
            val link = el.selectFirst(".story_name a, h3 a") ?: return@mapNotNull null
            val ext = normalizeUrl("https://www.natomanga.com", link.attr("href"))
                .substringAfter("natomanga.com/").trim('/')
            val cover = el.selectFirst("img")?.attr("src").orEmpty()
            SourceSeries(
                externalId = ext,
                sourceId = "mangahook",
                title = link.text().trim(),
                author = "MangaHook",
                coverUrl = cover,
                mediaType = "manga"
            )
        }
    }

    private fun chaptersMangaHook(externalId: String): List<SourceChapter> {
        val url = if (externalId.startsWith("http")) externalId else "https://www.natomanga.com/${externalId.trimStart('/')}"
        val (_, html) = executeGet(url, "https://www.natomanga.com/", "MangaHook")
        val doc = Jsoup.parse(html, "https://www.natomanga.com")
        return doc.select(".chapter-list .row a, .row-content-chapter a").mapIndexed { idx, a ->
            SourceChapter(
                id = a.attr("href"),
                number = "${idx + 1}",
                title = a.text().trim(),
                scanlator = "MangaHook"
            )
        }
    }

    private fun contentMangaHook(chapterId: String): ChapterContent {
        val url = if (chapterId.startsWith("http")) chapterId else "https://www.natomanga.com/${chapterId.trimStart('/')}"
        val (_, html) = executeGet(url, "https://www.natomanga.com/", "MangaHook")
        val doc = Jsoup.parse(html, "https://www.natomanga.com")
        val pages = doc.select(".vung-doc img, .container-chapter-reader img").mapNotNull { img ->
            val src = img.attr("data-src").ifBlank { img.attr("src") }.trim()
            if (src.startsWith("http")) src else null
        }.distinct()
        return ChapterContent(mediaType = "manga", pages = pages)
    }

    // ==================== 11. FREEWEBNOVEL (ENGLISH LIGHT/WEB NOVELS) ====================

    private fun popularFreeWebNovel(page: Int, filters: BrowseFilters = BrowseFilters()): List<SourceSeries> {
        val p = page.coerceAtLeast(1)
        val url = when {
            filters.genre.isNotBlank() -> "https://freewebnovel.com/genre/${filters.genre.trim().lowercase().replace(' ', '-')}/$p"
            filters.sort == "latest" -> "https://freewebnovel.com/sort/latest-release/$p"
            else -> "https://freewebnovel.com/sort/most-popular/$p"
        }
        val (_, html) = executeGet(url, "https://freewebnovel.com/", "FreeWebNovel")
        return parseFreeWebNovelList(html, filters)
    }

    private fun searchFreeWebNovel(query: String, page: Int, filters: BrowseFilters = BrowseFilters()): List<SourceSeries> {
        if (query.isBlank()) return popularFreeWebNovel(page, filters)
        val body = okhttp3.FormBody.Builder().add("searchkey", query.trim()).build()
        val req = Request.Builder()
            .url("https://freewebnovel.com/search")
            .header("User-Agent", USER_AGENT)
            .header("Referer", "https://freewebnovel.com/")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            val html = readBoundedBody(resp)
            if (resp.code == 403 || resp.code == 503 || html.contains("Just a moment...", true)) {
                throw SourceException("FreeWebNovel is protected by Cloudflare (${resp.code}). Use NovelBuddy or Gutendex.")
            }
            return parseFreeWebNovelList(html, filters)
        }
    }

    private fun parseFreeWebNovelList(html: String, filters: BrowseFilters): List<SourceSeries> {
        val doc = Jsoup.parse(html, "https://freewebnovel.com")
        val seen = HashSet<String>()
        return doc.select(".li-row, .list-novel .row").mapNotNull { row ->
            val link = row.selectFirst("h3.tit a, .novel-title a, a[href^=\"/novel/\"]") ?: return@mapNotNull null
            val ext = normalizeUrl("https://freewebnovel.com", link.attr("href"))
                .substringAfter("freewebnovel.com/").trim('/').removeSuffix(".html")
            if (ext.isBlank() || !seen.add(ext)) return@mapNotNull null
            val title = link.attr("title").ifBlank { link.text() }.trim()
            val rawCover = row.selectFirst("img")?.let { it.attr("data-src").ifBlank { it.attr("src") } }.orEmpty()
            val status = if (row.text().contains("completed", true) || row.text().contains("full", true)) "completed" else "ongoing"
            if (filters.status.isNotBlank()) {
                val target = if (filters.status.equals("complete", true)) "completed" else filters.status.lowercase()
                if (!status.contains(target)) return@mapNotNull null
            }
            SourceSeries(
                externalId = ext,
                sourceId = "freewebnovel",
                title = title,
                author = "FreeWebNovel",
                coverUrl = normalizeUrl("https://freewebnovel.com", rawCover),
                status = status,
                mediaType = "novel"
            )
        }.take(24)
    }

    private fun enrichFreeWebNovel(series: SourceSeries): SourceSeries {
        val slug = series.externalId.trim('/').removeSuffix(".html")
        val (_, html) = executeGet("https://freewebnovel.com/$slug.html", "https://freewebnovel.com/", "FreeWebNovel")
        val doc = Jsoup.parse(html, "https://freewebnovel.com")
        val synopsis = doc.select(".inner p").map { it.text().trim() }.filter { it.isNotBlank() }.joinToString("\n\n")
        val author = doc.selectFirst("a[href*=\"/author/\"]")?.text()?.trim().orEmpty().ifBlank { series.author }
        val tags = doc.select("a[href*=\"/genre/\"]").map { it.text().trim() }.filter { it.isNotBlank() }.distinct().take(8)
        return series.copy(author = author, synopsis = synopsis.ifBlank { series.synopsis }, tags = tags.ifEmpty { series.tags })
    }

    private fun chaptersFreeWebNovel(externalId: String): List<SourceChapter> {
        val slug = externalId.trim('/').removeSuffix(".html")
        val (_, html) = executeGet("https://freewebnovel.com/$slug.html", "https://freewebnovel.com/", "FreeWebNovel")
        val doc = Jsoup.parse(html, "https://freewebnovel.com")
        val seen = HashSet<String>()
        return doc.select("#idData li a, ul.ul-list5 li a").mapNotNull { a ->
            val href = a.attr("href").trimStart('/')
            if (href.isBlank() || !seen.add(href)) return@mapNotNull null
            val title = a.text().trim()
            val num = Regex("(\\d+(?:\\.\\d+)?)").find(title)?.groupValues?.get(1) ?: "${seen.size}"
            SourceChapter(id = href, number = num, title = title, scanlator = "FreeWebNovel")
        }
    }

    private fun contentFreeWebNovel(chapterId: String): ChapterContent {
        val url = if (chapterId.startsWith("http")) chapterId else "https://freewebnovel.com/${chapterId.trimStart('/')}"
        val (_, html) = executeGet(url, "https://freewebnovel.com/", "FreeWebNovel")
        val doc = Jsoup.parse(html, "https://freewebnovel.com")
        val container = doc.selectFirst("#article, .txt") ?: throw SourceException("Could not parse FreeWebNovel chapter.")
        container.select("script, style, iframe, ins").remove()
        val paras = container.select("p").map { it.text().trim() }.filter { it.isNotBlank() }
        val text = if (paras.isNotEmpty()) paras.joinToString("\n\n") else container.text().trim()
        return ChapterContent(mediaType = "novel", htmlContent = safeParagraphs(text))
    }

    private fun normalizeUrl(base: String, raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> ""
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$base$trimmed"
            else -> "$base/$trimmed"
        }
    }
}
