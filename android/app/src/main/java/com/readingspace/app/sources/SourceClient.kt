package com.readingspace.app.sources

import com.readingspace.app.data.ChapterContent
import com.readingspace.app.data.SourceChapter
import com.readingspace.app.data.SourceSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

object SourceClient {
    private val client = OkHttpClient.Builder().build()

    suspend fun search(sourceId: String, query: String): List<SourceSeries> = withContext(Dispatchers.IO) {
        when (sourceId) {
            "mangadex" -> searchMangaDex(query)
            "royalroad" -> searchRoyalRoad(query)
            else -> emptyList()
        }
    }

    private fun searchMangaDex(query: String): List<SourceSeries> {
        val q = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://api.mangadex.org/manga?title=$q&limit=20&translatedLanguage[]=en&includes[]=cover_art")
            .header("User-Agent", "ReadingSpace/2.0 (Android)")
            .build()
        val body = client.newCall(req).execute().body?.string() ?: return emptyList()
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        val list = mutableListOf<SourceSeries>()
        for (i in 0 until data.length()) {
            val item = data.getJSONObject(i)
            val id = item.getString("id")
            val attrs = item.getJSONObject("attributes")
            val titleObj = attrs.getJSONObject("title")
            val title = titleObj.optString("en").ifEmpty { titleObj.keys().asSequence().firstOrNull()?.let { titleObj.optString(it) } ?: "Untitled" }
            var coverFile = ""
            val rels = item.optJSONArray("relationships")
            if (rels != null) {
                for (j in 0 until rels.length()) {
                    val rel = rels.getJSONObject(j)
                    if (rel.optString("type") == "cover_art") {
                        coverFile = rel.optJSONObject("attributes")?.optString("fileName") ?: ""
                    }
                }
            }
            val coverUrl = if (coverFile.isNotEmpty()) "https://uploads.mangadex.org/covers/$id/$coverFile.256.jpg" else ""
            list.add(SourceSeries(id, "mangadex", title, "MangaDex", coverUrl, "manga"))
        }
        return list
    }

    private fun searchRoyalRoad(query: String): List<SourceSeries> {
        val q = URLEncoder.encode(query, "UTF-8")
        val doc = Jsoup.connect("https://www.royalroad.com/fictions/search?title=$q")
            .userAgent("ReadingSpace/2.0 (Android)")
            .get()
        return doc.select(".fiction-list-item").take(20).mapNotNull { el ->
            val link = el.selectFirst(".fiction-title a") ?: return@mapNotNull null
            val href = link.attr("href").trimStart('/')
            val cover = el.selectFirst("img")?.attr("src") ?: ""
            SourceSeries(href, "royalroad", link.text(), "Royal Road", cover, "novel")
        }
    }

    suspend fun getChapters(sourceId: String, externalId: String): List<SourceChapter> = withContext(Dispatchers.IO) {
        if (sourceId == "mangadex") {
            val req = Request.Builder()
                .url("https://api.mangadex.org/manga/$externalId/feed?translatedLanguage[]=en&order[chapter]=desc&limit=100")
                .header("User-Agent", "ReadingSpace/2.0 (Android)")
                .build()
            val body = client.newCall(req).execute().body?.string() ?: return@withContext emptyList()
            val data = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
            val list = mutableListOf<SourceChapter>()
            for (i in 0 until data.length()) {
                val item = data.getJSONObject(i)
                val attrs = item.getJSONObject("attributes")
                list.add(
                    SourceChapter(
                        id = item.getString("id"),
                        number = attrs.optString("chapter", "0"),
                        title = attrs.optString("title", ""),
                        scanlator = "MangaDex"
                    )
                )
            }
            list
        } else {
            val doc = Jsoup.connect("https://www.royalroad.com/$externalId")
                .userAgent("ReadingSpace/2.0 (Android)")
                .get()
            doc.select("#chapters tbody tr a[href]").mapIndexed { idx, a ->
                SourceChapter(a.attr("href"), "${idx + 1}", a.text(), "Royal Road")
            }
        }
    }

    suspend fun getChapterContent(sourceId: String, chapterId: String): ChapterContent = withContext(Dispatchers.IO) {
        if (sourceId == "mangadex") {
            val req = Request.Builder()
                .url("https://api.mangadex.org/at-home/server/$chapterId")
                .header("User-Agent", "ReadingSpace/2.0 (Android)")
                .build()
            val body = client.newCall(req).execute().body?.string() ?: return@withContext ChapterContent("manga")
            val json = JSONObject(body)
            val baseUrl = json.getString("baseUrl")
            val ch = json.getJSONObject("chapter")
            val hash = ch.getString("hash")
            val data = ch.getJSONArray("data")
            val pages = (0 until data.length()).map { "$baseUrl/data/$hash/${data.getString(it)}" }
            ChapterContent("manga", pages = pages)
        } else {
            val doc = Jsoup.connect("https://www.royalroad.com/${chapterId.trimStart('/')}")
                .userAgent("ReadingSpace/2.0 (Android)")
                .get()
            val html = doc.selectFirst(".chapter-inner.chapter-content")?.text() ?: "Unable to parse chapter."
            ChapterContent("novel", htmlContent = html)
        }
    }
}
