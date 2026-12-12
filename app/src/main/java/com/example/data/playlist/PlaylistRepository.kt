package com.example.data.playlist

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.entities.ChannelEntity
import com.example.data.local.entities.PlaylistEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Locale

data class CustomPlaylistLoadUiState(
    val isLoading: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

data class PlaylistSyncReport(
    val playlistName: String,
    val channelCount: Int,
    val fileCount: Int = 1,
    val skippedMalformed: Int = 0,
    val skippedDuplicates: Int = 0,
    val contentSha256: String = ""
)

class PlaylistRepository(
    private val database: AppDatabase,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val context: Context? = null
) {
    private val playlistDao = database.playlistDao()
    private val channelDao = database.channelDao()
    private val syncMutex = Mutex()

    private val _customPlaylistLoadState = MutableStateFlow(CustomPlaylistLoadUiState())
    val customPlaylistLoadState: StateFlow<CustomPlaylistLoadUiState> = _customPlaylistLoadState.asStateFlow()

    val activePlaylist: Flow<PlaylistEntity?> = playlistDao.observeActivePlaylist()

    val customPlaylists: Flow<List<PlaylistEntity>> = playlistDao.observeCustomPlaylists()

    val activeChannels: Flow<List<ChannelEntity>> = channelDao.observeAllActiveChannels()

    suspend fun hasAnyChannels(): Boolean = withContext(Dispatchers.IO) {
        channelDao.getTotalChannelCount() > 0
    }

    /**
     * Seeds the hardcoded built-in `.m3u` playlists from `assets/playlists/` into Room
     * once (or updates them when the APK asset checksum changes) so channels are immediately
     * available offline without any network request. Custom playlists remain untouched.
     */
    suspend fun ensureBundledPlaylistLoaded(): Boolean = withContext(Dispatchers.IO) {
        val assetManager = context?.assets ?: return@withContext false
        syncMutex.withLock {
            val assetFiles = runCatching {
                assetManager.list(BUNDLED_PLAYLISTS_ASSET_DIR)
                    .orEmpty()
                    .filter { isPlaylistFilename(it) }
                    .sortedBy { it.lowercase(Locale.US) }
            }.getOrDefault(emptyList())

            if (assetFiles.isEmpty()) return@withContext false

            val contentChunks = ArrayList<Pair<String, ByteArray>>(assetFiles.size)
            for (fileName in assetFiles) {
                val bytes = runCatching {
                    assetManager.open("$BUNDLED_PLAYLISTS_ASSET_DIR/$fileName").use { it.readBytes() }
                }.getOrNull() ?: continue
                if (bytes.isNotEmpty()) {
                    contentChunks.add(fileName.lowercase(Locale.US) to bytes)
                }
            }
            if (contentChunks.isEmpty()) return@withContext false

            val sha256 = computeContentSha256(contentChunks)
            val existingBundled = playlistDao.getById(PlaylistEntity.BUNDLED_BUILTIN_ID)
            val existingBundledCount = if (existingBundled != null) {
                channelDao.getChannelCountForPlaylist(PlaylistEntity.BUNDLED_BUILTIN_ID)
            } else {
                0
            }
            if (existingBundled != null && existingBundledCount > 0 && existingBundled.checksumSha256 == sha256) {
                if (!existingBundled.isActive) {
                    playlistDao.upsert(existingBundled.copy(isActive = true))
                }
                return@withContext false
            }

            val parsedPlaylists = ArrayList<ParsedPlaylist>(contentChunks.size)
            for ((_, bytes) in contentChunks) {
                val parsed = ByteArrayInputStream(bytes).use { stream -> M3UParser.parse(stream) }
                if (parsed.channels.isNotEmpty()) {
                    parsedPlaylists.add(parsed)
                }
            }
            if (parsedPlaylists.isEmpty()) return@withContext false

            val combined = mergeParsedPlaylists(parsedPlaylists)
            if (combined.channels.isEmpty()) return@withContext false

            val existingChannels = if (existingBundledCount > 0) {
                channelDao.getChannelsForPlaylist(PlaylistEntity.BUNDLED_BUILTIN_ID)
            } else {
                emptyList()
            }
            val favoriteUrls = existingChannels.filter { it.isFavorite }.mapTo(HashSet()) { it.streamUrl }
            val lastPlayedByUrl = existingChannels.mapNotNull { ch ->
                ch.lastPlayedAtEpochMs?.let { ch.streamUrl to it }
            }.toMap()

            val entities = combined.channels.mapIndexed { index, ch ->
                ChannelEntity(
                    id = M3UParser.stableChannelId(PlaylistEntity.BUNDLED_BUILTIN_ID, ch.streamUrl),
                    playlistId = PlaylistEntity.BUNDLED_BUILTIN_ID,
                    name = ch.name,
                    streamUrl = ch.streamUrl,
                    logoUrl = ch.logoUrl,
                    groupTitle = ch.groupTitle,
                    tvgId = ch.tvgId,
                    tvgName = ch.tvgName,
                    headersJson = M3UParser.encodeHeaders(ch.headers),
                    sortOrder = index,
                    isOffline = false,
                    isFavorite = ch.streamUrl in favoriteUrls,
                    lastPlayedAtEpochMs = lastPlayedByUrl[ch.streamUrl]
                )
            }
            val playlistEntity = PlaylistEntity(
                id = PlaylistEntity.BUNDLED_BUILTIN_ID,
                name = BUILTIN_PLAYLIST_NAME,
                sourceType = PlaylistEntity.SOURCE_BUNDLED,
                sourceLabel = "Built-in",
                checksumSha256 = sha256,
                assetVersion = 1,
                epgUrl = combined.epgUrl,
                channelCount = entities.size,
                isActive = true,
                importedAtEpochMs = System.currentTimeMillis()
            )
            database.withTransaction {
                playlistDao.upsert(playlistEntity)
                channelDao.deleteByPlaylistId(PlaylistEntity.BUNDLED_BUILTIN_ID)
                insertChannelsChunked(entities)
            }
            true
        }
    }

    /**
     * Downloads, parses, and permanently saves a user-provided `.m3u` or `.m3u8` link in Room
     * alongside the built-in channels until the user removes it or uninstalls the app.
     */
    suspend fun loadCustomM3uUrl(rawUrl: String): Result<PlaylistSyncReport> = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            val err = IllegalArgumentException("Enter an M3U or M3U8 link first.")
            _customPlaylistLoadState.value = CustomPlaylistLoadUiState(errorMessage = err.message)
            return@withContext Result.failure(err)
        }
        val normalizedUrl = normalizePlaylistUrl(trimmed)
        if (!normalizedUrl.startsWith("http://", ignoreCase = true) &&
            !normalizedUrl.startsWith("https://", ignoreCase = true)
        ) {
            val err = IllegalArgumentException("Link must start with http:// or https://")
            _customPlaylistLoadState.value = CustomPlaylistLoadUiState(errorMessage = err.message)
            return@withContext Result.failure(err)
        }

        _customPlaylistLoadState.value = CustomPlaylistLoadUiState(isLoading = true)

        syncMutex.withLock {
            val result = runCatching {
                val bytes = downloadRawBytes(
                    url = normalizedUrl,
                    maxBytes = MAX_COMBINED_PLAYLIST_BYTES
                )
                if (bytes.isEmpty()) {
                    throw IllegalStateException("The M3U/M3U8 link returned empty content.")
                }

                val parsed = ByteArrayInputStream(bytes).use { stream -> M3UParser.parse(stream) }
                val effectiveParsed = if (parsed.channels.isNotEmpty()) {
                    parsed
                } else {
                    val bodyText = bytes.toString(Charsets.UTF_8)
                    val looksLikeHlsStream = bodyText.contains("#EXT-X-", ignoreCase = true) ||
                        normalizedUrl.contains(".m3u8", ignoreCase = true)
                    if (!looksLikeHlsStream) {
                        throw IllegalStateException("No valid channels found in this M3U/M3U8 link.")
                    }
                    val fallbackName = deriveStreamTitleFromUrl(normalizedUrl)
                    ParsedPlaylist(
                        title = fallbackName,
                        epgUrl = null,
                        channels = listOf(
                            ParsedChannel(
                                name = fallbackName,
                                streamUrl = normalizedUrl,
                                logoUrl = null,
                                groupTitle = "Custom Streams",
                                tvgId = null,
                                tvgName = fallbackName,
                                headers = emptyMap(),
                                sortOrder = 0
                            )
                        ),
                        skippedMalformedCount = 0,
                        skippedDuplicateCount = 0
                    )
                }

                val playlistId = "custom_m3u_${sha256Hex(normalizedUrl.toByteArray(Charsets.UTF_8)).take(16)}"
                val existingChannels = channelDao.getChannelsForPlaylist(playlistId)
                val favoriteUrls = existingChannels.filter { it.isFavorite }.mapTo(HashSet()) { it.streamUrl }
                val lastPlayedByUrl = existingChannels.mapNotNull { ch ->
                    ch.lastPlayedAtEpochMs?.let { ch.streamUrl to it }
                }.toMap()

                val entities = effectiveParsed.channels.mapIndexed { index, ch ->
                    ChannelEntity(
                        id = M3UParser.stableChannelId(playlistId, ch.streamUrl),
                        playlistId = playlistId,
                        name = ch.name,
                        streamUrl = ch.streamUrl,
                        logoUrl = ch.logoUrl,
                        groupTitle = ch.groupTitle,
                        tvgId = ch.tvgId,
                        tvgName = ch.tvgName,
                        headersJson = M3UParser.encodeHeaders(ch.headers),
                        sortOrder = index,
                        isOffline = false,
                        isFavorite = ch.streamUrl in favoriteUrls,
                        lastPlayedAtEpochMs = lastPlayedByUrl[ch.streamUrl]
                    )
                }

                val fileName = normalizedUrl.substringAfterLast('/').substringBefore('?').ifBlank { "custom.m3u" }
                val contentSha256 = computeContentSha256(listOf(fileName to bytes))
                val displayName = effectiveParsed.title?.takeIf { it.isNotBlank() }
                    ?: deriveStreamTitleFromUrl(normalizedUrl)

                val playlistEntity = PlaylistEntity(
                    id = playlistId,
                    name = displayName,
                    sourceType = PlaylistEntity.SOURCE_CUSTOM_URL,
                    sourceLabel = normalizedUrl,
                    checksumSha256 = contentSha256,
                    assetVersion = 1,
                    epgUrl = effectiveParsed.epgUrl,
                    channelCount = entities.size,
                    isActive = true,
                    importedAtEpochMs = System.currentTimeMillis()
                )

                database.withTransaction {
                    playlistDao.upsert(playlistEntity)
                    channelDao.deleteByPlaylistId(playlistId)
                    insertChannelsChunked(entities)
                }

                PlaylistSyncReport(
                    playlistName = displayName,
                    channelCount = entities.size,
                    fileCount = 1,
                    skippedMalformed = effectiveParsed.skippedMalformedCount,
                    skippedDuplicates = effectiveParsed.skippedDuplicateCount,
                    contentSha256 = contentSha256
                )
            }

            result.fold(
                onSuccess = { report ->
                    _customPlaylistLoadState.value = CustomPlaylistLoadUiState(
                        isLoading = false,
                        successMessage = "Saved ${report.channelCount} channels from ${report.playlistName}",
                        errorMessage = null
                    )
                    Result.success(report)
                },
                onFailure = { err ->
                    val friendly = when (err) {
                        is java.net.UnknownHostException, is java.net.SocketTimeoutException ->
                            "Network error while loading link. Check the URL and connection."
                        else -> err.message?.takeIf { it.isNotBlank() } ?: "Could not load M3U/M3U8 link."
                    }
                    _customPlaylistLoadState.value = CustomPlaylistLoadUiState(
                        isLoading = false,
                        successMessage = null,
                        errorMessage = friendly
                    )
                    Result.failure(err)
                }
            )
        }
    }

    suspend fun removeCustomPlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            database.withTransaction {
                channelDao.deleteByPlaylistId(playlistId)
                playlistDao.deleteById(playlistId)
            }
            _customPlaylistLoadState.value = CustomPlaylistLoadUiState()
        }
    }

    fun clearCustomPlaylistMessage() {
        _customPlaylistLoadState.value = _customPlaylistLoadState.value.copy(
            successMessage = null,
            errorMessage = null
        )
    }

    private fun deriveStreamTitleFromUrl(url: String): String {
        val rawSegment = url.substringAfterLast('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
        return rawSegment.takeIf { it.length >= 2 } ?: "Custom M3U Playlist"
    }

    private fun downloadRawBytes(url: String, maxBytes: Long): ByteArray {
        val request = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Cache-Control", "no-cache, no-store, must-revalidate")
            .header("Pragma", "no-cache")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        return httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Server returned HTTP ${response.code} for $url")
            }
            val body = response.body ?: throw IllegalStateException("Empty response from $url")
            readBoundedBytes(input = body.byteStream(), maxBytes = maxBytes)
        }
    }

    private suspend fun insertChannelsChunked(entities: List<ChannelEntity>) {
        if (entities.isEmpty()) return
        val chunkSize = 500
        for (start in entities.indices step chunkSize) {
            val end = minOf(start + chunkSize, entities.size)
            channelDao.insertAll(entities.subList(start, end))
        }
    }

    private fun readBoundedBytes(input: java.io.InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Playlist size exceeds 50 MB limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    suspend fun markChannelPlayed(channelId: String) = withContext(Dispatchers.IO) {
        channelDao.markPlayed(channelId, System.currentTimeMillis())
    }

    suspend fun markChannelOffline(channelId: String, isOffline: Boolean) = withContext(Dispatchers.IO) {
        channelDao.updateOfflineStatus(channelId, isOffline)
    }

    suspend fun toggleFavoriteChannel(channelId: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        channelDao.setFavorite(channelId, isFavorite)
    }

    companion object {
        const val BUILTIN_PLAYLIST_NAME = "Bini Stream Live TV"
        private const val BUNDLED_PLAYLISTS_ASSET_DIR = "playlists"
        private const val MAX_COMBINED_PLAYLIST_BYTES = 50L * 1024L * 1024L
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; BiniStream) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val GITHUB_BLOB_REGEX = Regex(
            "^https?://(?:www\\.)?github\\.com/([^/]+)/([^/]+)/(?:blob|raw)/(.+)$",
            RegexOption.IGNORE_CASE
        )

        fun isPlaylistFilename(name: String): Boolean {
            val lower = name.trim().lowercase(Locale.US)
            return lower.endsWith(".m3u") || lower.endsWith(".m3u8")
        }

        fun mergeParsedPlaylists(playlists: List<ParsedPlaylist>): ParsedPlaylist {
            val seenUrls = HashSet<String>(512)
            val mergedChannels = ArrayList<ParsedChannel>(512)
            var totalMalformed = 0
            var totalDuplicates = 0
            var firstTitle: String? = null
            var firstEpgUrl: String? = null

            for (playlist in playlists) {
                if (firstTitle == null && !playlist.title.isNullOrBlank()) {
                    firstTitle = playlist.title
                }
                if (firstEpgUrl == null && !playlist.epgUrl.isNullOrBlank()) {
                    firstEpgUrl = playlist.epgUrl
                }
                totalMalformed += playlist.skippedMalformedCount
                totalDuplicates += playlist.skippedDuplicateCount

                for (ch in playlist.channels) {
                    if (seenUrls.add(ch.streamUrl)) {
                        mergedChannels.add(ch.copy(sortOrder = mergedChannels.size))
                    } else {
                        totalDuplicates++
                    }
                }
            }

            return ParsedPlaylist(
                title = firstTitle,
                epgUrl = firstEpgUrl,
                channels = mergedChannels,
                skippedMalformedCount = totalMalformed,
                skippedDuplicateCount = totalDuplicates
            )
        }

        fun computeContentSha256(fileChunks: List<Pair<String, ByteArray>>): String {
            val digest = MessageDigest.getInstance("SHA-256")
            fileChunks.sortedBy { it.first.lowercase(Locale.US) }.forEach { (path, bytes) ->
                digest.update(path.lowercase(Locale.US).toByteArray(Charsets.UTF_8))
                digest.update(0.toByte())
                digest.update(bytes)
                digest.update(0.toByte())
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun sha256Hex(bytes: ByteArray): String {
            return MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
        }

        fun normalizePlaylistUrl(url: String): String {
            val trimmed = url.trim()
            val match = GITHUB_BLOB_REGEX.matchEntire(trimmed) ?: return trimmed
            val owner = match.groupValues[1]
            val repo = match.groupValues[2]
            val branchAndPath = match.groupValues[3]
            return "https://raw.githubusercontent.com/$owner/$repo/$branchAndPath"
        }
    }
}
