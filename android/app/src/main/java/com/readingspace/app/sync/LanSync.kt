package com.readingspace.app.sync

import com.readingspace.app.data.AchievementsData
import com.readingspace.app.data.ChapterProgress
import com.readingspace.app.data.LibraryData
import com.readingspace.app.data.LocalStorage
import com.readingspace.app.data.PeerDevice
import com.readingspace.app.data.ProgressData
import com.readingspace.app.data.Series
import com.readingspace.app.data.SettingsData
import com.readingspace.app.data.SyncBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

data class SyncResult(
    val ok: Boolean,
    val message: String,
    val seriesAdded: Int = 0,
    val progressUpdated: Int = 0,
    val library: LibraryData? = null,
    val progress: ProgressData? = null,
    val achievements: AchievementsData? = null
)

object LanSync {
    const val DISCOVERY_PORT = 48291
    const val DEFAULT_SYNC_PORT = 48292

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun discoverPeers(
        selfDeviceId: String,
        selfDeviceName: String,
        timeoutMs: Long = 2800L
    ): List<PeerDevice> = withContext(Dispatchers.IO) {
        val peers = LinkedHashMap<String, PeerDevice>()
        val announce = JSONObject()
            .put("app", "readingspace")
            .put("deviceId", selfDeviceId)
            .put("deviceName", selfDeviceName)
            .put("port", DEFAULT_SYNC_PORT)
            .toString()
            .toByteArray(Charsets.UTF_8)

        runCatching {
            DatagramSocket().use { sender ->
                sender.broadcast = true
                sender.send(
                    DatagramPacket(
                        announce,
                        announce.size,
                        InetAddress.getByName("255.255.255.255"),
                        DISCOVERY_PORT
                    )
                )
            }
        }

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket(DISCOVERY_PORT).apply {
                reuseAddress = true
                soTimeout = 450
            }
            val buffer = ByteArray(2048)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val obj = JSONObject(text)
                    if (obj.optString("app") == "readingspace") {
                        val id = obj.optString("deviceId")
                        if (id.isNotBlank() && id != selfDeviceId) {
                            val name = obj.optString("deviceName", "Desktop")
                            val port = obj.optInt("port", DEFAULT_SYNC_PORT)
                            val ip = packet.address.hostAddress ?: continue
                            peers[id] = PeerDevice(id, name, ip, port)
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // continue until deadline
                } catch (_: Exception) {
                    // ignore malformed datagram
                }
            }
        } catch (_: Exception) {
            // port busy or restricted network
        } finally {
            socket?.close()
        }
        peers.values.toList()
    }

    suspend fun syncWithPeer(
        storage: LocalStorage,
        settings: SettingsData,
        ip: String,
        port: Int = DEFAULT_SYNC_PORT
    ): SyncResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        if (cleanIp.isEmpty()) {
            return@withContext SyncResult(false, "Enter a peer IP address first.")
        }
        val baseUrl = if (cleanIp.contains(":")) "http://$cleanIp" else "http://$cleanIp:$port"

        val localLibrary = storage.loadLibrary()
        val localProgress = storage.loadProgress()
        val localAchievements = storage.loadAchievements()

        val remoteBundle = try {
            val exportReq = Request.Builder()
                .url("$baseUrl/sync/export")
                .header("User-Agent", "ReadingSpace/2.0 (Android)")
                .get()
                .build()
            http.newCall(exportReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext SyncResult(false, "Peer responded with HTTP ${resp.code}.")
                }
                val raw = resp.body?.string().orEmpty()
                parseBundle(raw)
            }
        } catch (e: Exception) {
            return@withContext SyncResult(
                false,
                "Could not reach $baseUrl: ${e.message ?: "connection failed"}"
            )
        }

        val (mergedLibrary, addedSeries) = mergeLibrary(localLibrary, remoteBundle.library)
        val (mergedProgress, updatedProgress) = mergeProgress(localProgress, remoteBundle.progress)
        val mergedAchievements = mergeAchievements(localAchievements, remoteBundle.achievements)

        storage.saveLibrary(mergedLibrary)
        storage.saveProgress(mergedProgress)
        storage.saveAchievements(mergedAchievements)

        val pushBundle = SyncBundle(
            library = mergedLibrary,
            progress = mergedProgress,
            achievements = mergedAchievements,
            exportedAt = System.currentTimeMillis(),
            deviceId = settings.deviceId,
            deviceName = settings.deviceName
        )

        val pushStatus = runCatching {
            val payload = json.encodeToString(pushBundle)
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url("$baseUrl/sync/merge")
                .header("User-Agent", "ReadingSpace/2.0 (Android)")
                .post(payload)
                .build()
            http.newCall(req).execute().use { resp -> resp.isSuccessful }
        }.getOrDefault(false)

        val summary = if (pushStatus) {
            "Synced with $baseUrl ($addedSeries series added, $updatedProgress progress entries updated)."
        } else {
            "Pulled from $baseUrl ($addedSeries series added, $updatedProgress progress entries updated). Push merge endpoint unavailable."
        }

        SyncResult(
            ok = true,
            message = summary,
            seriesAdded = addedSeries,
            progressUpdated = updatedProgress,
            library = mergedLibrary,
            progress = mergedProgress,
            achievements = mergedAchievements
        )
    }

    private fun parseBundle(raw: String): SyncBundle {
        // Primary v3 contract: direct SyncBundle JSON
        runCatching {
            val direct = json.decodeFromString<SyncBundle>(raw)
            if (direct.library.series.isNotEmpty() || direct.progress.items.isNotEmpty() || raw.contains("exportedAt")) {
                return direct
            }
        }
        // Fallback v2 contract: {"library": "{...}", "progress": "{...}"}
        val obj = JSONObject(raw)
        val libRaw = obj.opt("library")
        val progRaw = obj.opt("progress")
        val achRaw = obj.opt("achievements")

        val lib = when (libRaw) {
            is String -> runCatching { json.decodeFromString<LibraryData>(libRaw) }.getOrDefault(LibraryData())
            is JSONObject -> runCatching { json.decodeFromString<LibraryData>(libRaw.toString()) }.getOrDefault(LibraryData())
            else -> LibraryData()
        }
        val prog = when (progRaw) {
            is String -> runCatching { json.decodeFromString<ProgressData>(progRaw) }.getOrDefault(ProgressData())
            is JSONObject -> runCatching { json.decodeFromString<ProgressData>(progRaw.toString()) }.getOrDefault(ProgressData())
            else -> ProgressData()
        }
        val ach = when (achRaw) {
            is String -> runCatching { json.decodeFromString<AchievementsData>(achRaw) }.getOrDefault(AchievementsData())
            is JSONObject -> runCatching { json.decodeFromString<AchievementsData>(achRaw.toString()) }.getOrDefault(AchievementsData())
            else -> AchievementsData()
        }
        return SyncBundle(library = lib, progress = prog, achievements = ach)
    }

    private fun mergeLibrary(local: LibraryData, remote: LibraryData): Pair<LibraryData, Int> {
        val map = LinkedHashMap<String, Series>()
        var added = 0
        for (s in local.series) map[s.id] = s
        for (s in remote.series) {
            val existing = map[s.id]
            if (existing == null) {
                map[s.id] = s
                added++
            } else if (s.updatedAt > existing.updatedAt) {
                map[s.id] = s
            }
        }
        val collections = (local.collections + remote.collections).distinct().ifEmpty {
            listOf("Reading", "Completed", "Plan to Read")
        }
        return LibraryData(
            series = map.values.toList(),
            collections = collections,
            updatedAt = maxOf(local.updatedAt, remote.updatedAt, System.currentTimeMillis())
        ) to added
    }

    private fun mergeProgress(local: ProgressData, remote: ProgressData): Pair<ProgressData, Int> {
        val map = LinkedHashMap<String, ChapterProgress>()
        var updated = 0
        for ((k, v) in local.items) map[k] = v
        for ((k, v) in remote.items) {
            val existing = map[k]
            if (existing == null || v.updatedAt > existing.updatedAt) {
                map[k] = v
                updated++
            }
        }
        val history = (remote.history + local.history).distinct().take(100)
        return ProgressData(
            items = map,
            history = history,
            updatedAt = maxOf(local.updatedAt, remote.updatedAt, System.currentTimeMillis())
        ) to updated
    }

    private fun mergeAchievements(local: AchievementsData, remote: AchievementsData): AchievementsData {
        val byId = (local.unlocked + remote.unlocked).groupBy { it.id }
        val mergedList = byId.values.map { list ->
            list.reduce { a, b ->
                a.copy(
                    progress = maxOf(a.progress, b.progress),
                    unlockedAt = listOfNotNull(a.unlockedAt, b.unlockedAt).minOrNull()
                )
            }
        }
        return AchievementsData(
            chaptersRead = maxOf(local.chaptersRead, remote.chaptersRead),
            pagesRead = maxOf(local.pagesRead, remote.pagesRead),
            streakDays = maxOf(local.streakDays, remote.streakDays),
            lastReadDate = maxOf(local.lastReadDate, remote.lastReadDate),
            unlocked = mergedList.ifEmpty { local.unlocked },
            updatedAt = maxOf(local.updatedAt, remote.updatedAt, System.currentTimeMillis())
        )
    }
}
