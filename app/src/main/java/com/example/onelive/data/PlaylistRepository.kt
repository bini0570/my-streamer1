package com.example.onelive.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

sealed interface PlaylistImportResult {
    data class Success(val playlistName: String, val channelCount: Int) : PlaylistImportResult
    data class Error(val message: String) : PlaylistImportResult
}

class PlaylistRepository(
    context: Context,
    database: OneLiveDatabase,
    private val httpClient: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val playlistDao = database.playlistDao()
    private val channelDao = database.channelDao()
    private val seedMutex = Mutex()

    fun observePlaylists(): Flow<List<PlaylistEntity>> = playlistDao.observePlaylists()

    fun observeChannels(includeBuiltIn: Boolean, hideWebFeeds: Boolean): Flow<List<ChannelEntity>> =
        channelDao.observeChannels(includeBuiltIn, hideWebFeeds)

    suspend fun ensureBuiltInPlaylistLoaded() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            val existing = playlistDao.getPlaylist(PlaylistEntity.BUILT_IN_ID)
            if (existing != null && existing.channelCount > 0) return@withLock

            val m3uText = runCatching {
                appContext.assets.open("playlists/Sports.m3u").bufferedReader().use { it.readText() }
            }.getOrNull() ?: return@withLock

            val existingFavs = channelDao.getFavoriteChannelIds().toHashSet()
            val parsed = M3uParser.parse(m3uText, PlaylistEntity.BUILT_IN_ID)
            val entities = parsed.mapIndexed { idx, p ->
                ChannelEntity(
                    id = p.id,
                    playlistId = PlaylistEntity.BUILT_IN_ID,
                    name = p.name,
                    streamUrl = p.streamUrl,
                    logoUrl = p.logoUrl,
                    groupTitle = p.groupTitle,
                    countryCode = p.countryCode,
                    tvgId = p.tvgId,
                    tvgName = p.tvgName,
                    brandTag = p.brandTag,
                    headersJson = ChannelEntity.encodeHeaders(p.headersMap),
                    isWebFeed = p.isWebFeed,
                    isFavorite = p.id in existingFavs,
                    sortOrder = idx
                )
            }
            channelDao.replacePlaylistChannels(PlaylistEntity.BUILT_IN_ID, entities)
            playlistDao.upsertPlaylist(
                PlaylistEntity(
                    id = PlaylistEntity.BUILT_IN_ID,
                    name = "Built-in Sports M3U",
                    sourceUrl = null,
                    isBuiltIn = true,
                    channelCount = entities.size,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun importPlaylistUrl(rawUrl: String): PlaylistImportResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext PlaylistImportResult.Error("Enter a valid http:// or https:// .m3u / .m3u8 URL")
        }

        val playlistId = "custom_" + M3uParser.stableId(url)
        val existingFavs = channelDao.getFavoriteChannelIds().toHashSet()

        val bodyText = try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "OneLive/1.0 (Android)")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext PlaylistImportResult.Error("HTTP ${resp.code} while downloading playlist")
                }
                resp.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            return@withContext PlaylistImportResult.Error(e.message ?: "Network error loading playlist")
        }

        val parsed = if (bodyText.contains("#EXTINF", ignoreCase = true)) {
            M3uParser.parse(bodyText, playlistId)
        } else if (url.contains(".m3u8", ignoreCase = true) || bodyText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            val singleName = url.substringAfterLast('/').substringBefore('?').substringBefore('.').ifBlank { "Live Stream" }
            listOf(
                ParsedM3uChannel(
                    id = M3uParser.stableId("${playlistId}_$url"),
                    name = singleName,
                    streamUrl = url,
                    logoUrl = null,
                    groupTitle = "Custom Streams",
                    countryCode = "",
                    tvgId = "",
                    tvgName = singleName,
                    headersMap = emptyMap(),
                    brandTag = M3uParser.detectNetworkBrand(singleName, ""),
                    isWebFeed = M3uParser.isWebPageFeedUrl(url)
                )
            )
        } else {
            emptyList()
        }

        if (parsed.isEmpty()) {
            return@withContext PlaylistImportResult.Error("No playable channels found at this URL")
        }

        val friendlyName = url.substringAfterLast('/').substringBefore('?').ifBlank { "Custom M3U" }
        val entities = parsed.mapIndexed { idx, p ->
            ChannelEntity(
                id = p.id,
                playlistId = playlistId,
                name = p.name,
                streamUrl = p.streamUrl,
                logoUrl = p.logoUrl,
                groupTitle = p.groupTitle,
                countryCode = p.countryCode,
                tvgId = p.tvgId,
                tvgName = p.tvgName,
                brandTag = p.brandTag,
                headersJson = ChannelEntity.encodeHeaders(p.headersMap),
                isWebFeed = p.isWebFeed,
                isFavorite = p.id in existingFavs,
                sortOrder = idx
            )
        }
        channelDao.replacePlaylistChannels(playlistId, entities)
        playlistDao.upsertPlaylist(
            PlaylistEntity(
                id = playlistId,
                name = friendlyName,
                sourceUrl = url,
                isBuiltIn = false,
                channelCount = entities.size,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        PlaylistImportResult.Success(friendlyName, entities.size)
    }

    suspend fun removePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        if (playlistId == PlaylistEntity.BUILT_IN_ID) return@withContext
        channelDao.deleteByPlaylist(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun toggleFavorite(channelId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        channelDao.setFavorite(channelId, favorite)
    }

    suspend fun markOffline(channelId: String, offline: Boolean) = withContext(Dispatchers.IO) {
        channelDao.setOffline(channelId, offline)
    }
}
