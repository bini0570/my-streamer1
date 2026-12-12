package com.example.data.epg

import android.content.Context
import android.os.Process
import com.example.data.local.entities.ChannelEntity
import com.example.data.local.entities.PlaylistEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Fetches, stream-parses, and caches XMLTV (.xml / .xml.gz) EPG guides strictly for channels
 * present in the user's currently active M3U playlist.
 */
class EpgRepository(
    private val context: Context,
    httpClient: OkHttpClient
) {
    private val epgClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val syncMutex = Mutex()

    private val _epgIndex = MutableStateFlow(EpgIndex.EMPTY)
    val epgIndex: StateFlow<EpgIndex> = _epgIndex.asStateFlow()

    private var lastSyncedSignature: String? = null

    fun clearInMemory() {
        lastSyncedSignature = null
        _epgIndex.value = EpgIndex.EMPTY
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles { file ->
            file.name.startsWith(CACHE_PREFIX) && file.name.endsWith(".json")
        }?.forEach { it.delete() }
        clearInMemory()
    }

    /**
     * Syncs XMLTV guides for [activePlaylist] using both any user-configured [customEpgUrl]
     * and the playlist header's `url-tvg` / `x-tvg-url`.
     * Uses a 2-hour disk cache unless [forceRefresh] is true.
     */
    suspend fun syncForPlaylist(
        activePlaylist: PlaylistEntity?,
        activeChannels: List<ChannelEntity>,
        customEpgUrl: String?,
        forceRefresh: Boolean = false
    ) {
        if (activePlaylist == null || activeChannels.isEmpty()) {
            clearInMemory()
            return
        }

        val urls = (EpgKeyNormalizer.splitUrlList(customEpgUrl) +
            EpgKeyNormalizer.splitUrlList(activePlaylist.epgUrl)).distinct()

        if (urls.isEmpty()) {
            lastSyncedSignature = "${activePlaylist.id}|none"
            _epgIndex.value = EpgIndex(sourceUrls = emptyList())
            return
        }

        val signature = "${activePlaylist.id}|${activePlaylist.checksumSha256}|${urls.joinToString(",")}"
        val nowMs = System.currentTimeMillis()
        val current = _epgIndex.value

        if (!forceRefresh &&
            lastSyncedSignature == signature &&
            current.fetchedAtEpochMs != null &&
            (nowMs - current.fetchedAtEpochMs) < CACHE_TTL_MS
        ) {
            return
        }

        // Hydrate from disk cache immediately if fresh enough
        if (!forceRefresh) {
            val cached = withContext(Dispatchers.IO) { readCache(activePlaylist.id, signature) }
            if (cached != null) {
                val built = buildIndex(
                    programmes = cached.programmes,
                    urls = urls,
                    fetchedAtMs = cached.fetchedAtEpochMs,
                    isSyncing = false,
                    errorMessage = null
                )
                _epgIndex.value = built
                lastSyncedSignature = signature
                if ((nowMs - cached.fetchedAtEpochMs) < CACHE_TTL_MS) {
                    return
                }
            }
        }

        if (!syncMutex.tryLock()) return
        try {
            // On large mixed IPTV playlists, filter EPG strictly to sports-relevant channels
            // (movies/news/kids/series don't carry live Football/UFC). Falls back to all channels
            // when a playlist is already compact or has no obvious sports labels.
            val targetChannels = selectSportsChannels(activeChannels)
            val allowedKeys = LinkedHashSet<String>(targetChannels.size * 2)
            for (ch in targetChannels) {
                allowedKeys.addAll(EpgKeyNormalizer.candidateKeys(ch.tvgId, ch.tvgName))
            }

            if (allowedKeys.isEmpty()) {
                _epgIndex.value = EpgIndex(
                    sourceUrls = urls,
                    fetchedAtEpochMs = nowMs,
                    isSyncing = false,
                    errorMessage = "Active playlist channels have no tvg-id attributes."
                )
                lastSyncedSignature = signature
                return
            }

            _epgIndex.value = _epgIndex.value.copy(
                sourceUrls = urls,
                isSyncing = true,
                errorMessage = null
            )

            val windowStartMs = nowMs - PAST_WINDOW_MS
            val windowEndMs = nowMs + FUTURE_WINDOW_MS

            val seenKeys = HashSet<String>(512)
            val accumulated = ArrayList<EpgProgramme>(512)
            var successCount = 0
            var firstError: String? = null

            // Download & parse 1 guide at a time at low background CPU priority so UI scrolling
            // stays smooth with minimal GC pauses. Emit matches progressively after each guide.
            for (url in urls) {
                val result = withContext(Dispatchers.IO) {
                    val prevPriority = Process.getThreadPriority(Process.myTid())
                    runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
                    try {
                        fetchAndParseSingle(url, allowedKeys, windowStartMs, windowEndMs)
                    } finally {
                        runCatching { Process.setThreadPriority(prevPriority) }
                    }
                }
                result.onSuccess { list ->
                    successCount++
                    var addedAny = false
                    for (item in list) {
                        val dedupeKey = "${item.channelKey}|${item.startEpochMs}|${item.title}"
                        if (seenKeys.add(dedupeKey)) {
                            accumulated.add(item)
                            addedAny = true
                        }
                    }
                    if (addedAny) {
                        val snapshotList = accumulated.sortedBy { it.startEpochMs }
                        _epgIndex.value = buildIndex(
                            programmes = snapshotList,
                            urls = urls,
                            fetchedAtMs = System.currentTimeMillis(),
                            isSyncing = true,
                            errorMessage = null
                        )
                    }
                }.onFailure { err ->
                    if (firstError == null) {
                        firstError = err.message
                    }
                }
                yield()
            }

            if (successCount > 0) {
                val merged = accumulated.sortedBy { it.startEpochMs }
                val fetchedAt = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    writeCache(
                        playlistId = activePlaylist.id,
                        payload = CachedEpgPayload(
                            playlistId = activePlaylist.id,
                            sourceSignature = signature,
                            fetchedAtEpochMs = fetchedAt,
                            programmes = merged
                        )
                    )
                }
                lastSyncedSignature = signature
                val failedCount = urls.size - successCount
                _epgIndex.value = buildIndex(
                    programmes = merged,
                    urls = urls,
                    fetchedAtMs = fetchedAt,
                    isSyncing = false,
                    errorMessage = if (failedCount > 0 && merged.isEmpty()) {
                        "$failedCount EPG feed(s) could not be reached."
                    } else null
                )
            } else {
                _epgIndex.value = _epgIndex.value.copy(
                    sourceUrls = urls,
                    isSyncing = false,
                    errorMessage = firstError ?: "Could not download XMLTV guide."
                )
            }
        } finally {
            syncMutex.unlock()
        }
    }

    private fun fetchAndParseSingle(
        url: String,
        allowedKeys: Set<String>,
        windowStartMs: Long,
        windowEndMs: Long
    ): Result<List<EpgProgramme>> = runCatching {
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; SportSky) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .get()
            .build()

        epgClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} from EPG host.")
            }
            val body = response.body ?: throw IllegalStateException("Empty EPG response.")
            body.byteStream().use { stream ->
                XmltvParser.parseStream(
                    rawStream = stream,
                    allowedChannelKeys = allowedKeys,
                    windowStartMs = windowStartMs,
                    windowEndMs = windowEndMs
                )
            }
        }
    }

    private fun buildIndex(
        programmes: List<EpgProgramme>,
        urls: List<String>,
        fetchedAtMs: Long,
        isSyncing: Boolean,
        errorMessage: String?
    ): EpgIndex {
        val grouped = programmes.groupBy { it.channelKey }
        return EpgIndex(
            programmesByChannelKey = grouped,
            totalProgrammes = programmes.size,
            matchedChannelCount = grouped.size,
            sourceUrls = urls,
            fetchedAtEpochMs = fetchedAtMs,
            isSyncing = isSyncing,
            errorMessage = errorMessage
        )
    }

    private fun cacheFileFor(playlistId: String): File {
        val safeId = playlistId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.cacheDir, "$CACHE_PREFIX$safeId.json")
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun readCache(playlistId: String, expectedSignature: String): CachedEpgPayload? {
        val file = cacheFileFor(playlistId)
        if (!file.exists()) return null
        return runCatching {
            BufferedInputStream(FileInputStream(file), 32 * 1024).use { input ->
                val payload = json.decodeFromStream<CachedEpgPayload>(input)
                if (payload.sourceSignature == expectedSignature) payload else null
            }
        }.getOrNull()
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun writeCache(playlistId: String, payload: CachedEpgPayload) {
        runCatching {
            val file = cacheFileFor(playlistId)
            BufferedOutputStream(FileOutputStream(file), 32 * 1024).use { output ->
                json.encodeToStream(payload, output)
            }
        }
    }

    private fun selectSportsChannels(channels: List<ChannelEntity>): List<ChannelEntity> {
        // Small playlists (<= 250 channels) are already fast enough to check completely
        if (channels.size <= 250) return channels
        val filtered = channels.filter { ch ->
            val hay = "${ch.groupTitle} ${ch.name}".lowercase()
            SPORTS_KEYWORDS.any { kw -> hay.contains(kw) }
        }
        return if (filtered.isNotEmpty()) filtered else channels
    }

    companion object {
        private const val CACHE_PREFIX = "epg_cache_"
        private const val CACHE_TTL_MS = 12 * 60 * 60 * 1000L      // 12 hours
        private const val PAST_WINDOW_MS = 3 * 60 * 60 * 1000L     // 3 hours ago
        private const val FUTURE_WINDOW_MS = 54 * 60 * 60 * 1000L  // Next ~2 days

        private val SPORTS_KEYWORDS = listOf(
            "sport", "espn", "bein", "sky", "tnt", "bt ", "dazn", "fox", "fs1", "fs2",
            "cbs", "nbc", "usa", "abc", "tsn", "ufc", "mma", "fight", "ppv", "boxing",
            "football", "soccer", "premier", "la liga", "laliga", "serie a", "bundesliga",
            "champions", "arena", "canal", "eleven", "movistar", "setanta", "supersport",
            "astro", "optus", "stan", "viaplay", "ziggo", "eurosport", "nova", "cosmote",
            "sportv", "tyc", "tudn", "univision", "telemundo", "peacock", "paramount",
            "gol", "liga", "5live", "5gold", "5plus", "5stars", "5max", "one ", "charlton",
            "polsat", "digi", "prima", "orange", "fubo", "star", "sony", "willow"
        )
    }
}
