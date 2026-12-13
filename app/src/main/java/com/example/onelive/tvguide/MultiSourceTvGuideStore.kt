package com.example.onelive.tvguide

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MultiSourceTvGuideStore(
    context: Context,
    private val httpClient: OkHttpClient
) {
    private val guideFile = File(context.applicationContext.filesDir, "onelive_global_tv_guide.json")

    private val _guideByKey = MutableStateFlow<Map<String, SavedGuideEntry>>(emptyMap())
    val guideByKey: StateFlow<Map<String, SavedGuideEntry>> = _guideByKey.asStateFlow()

    private val _uiState = MutableStateFlow(TvGuideUiState())
    val uiState: StateFlow<TvGuideUiState> = _uiState.asStateFlow()

    private var stagedCandidateMap: Map<String, SavedGuideEntry>? = null

    init {
        loadFromDisk()
    }

    fun loadFromDisk() {
        if (!guideFile.exists()) return
        runCatching {
            val root = JSONObject(guideFile.readText())
            val lastSync = root.optLong("lastSyncedEpochMs", 0L)
            val entriesObj = root.optJSONObject("entries") ?: JSONObject()
            val map = LinkedHashMap<String, SavedGuideEntry>(entriesObj.length())
            val keys = entriesObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = entriesObj.optJSONObject(key) ?: continue
                val channels = jsonToList(obj.optJSONArray("channels"))
                val sources = jsonToList(obj.optJSONArray("sources"))
                map[key] = SavedGuideEntry(
                    matchKey = key,
                    homeTeam = obj.optString("home"),
                    awayTeam = obj.optString("away"),
                    channels = channels,
                    sources = sources
                )
            }
            _guideByKey.value = map
            _uiState.value = _uiState.value.copy(
                savedMatchCount = map.size,
                savedChannelCount = map.values.sumOf { it.channels.size },
                lastSyncedEpochMs = lastSync,
                activeSourceCount = map.values.flatMap { it.sources }.distinct().size
            )
        }
    }

    /**
     * Auto-syncs once every 24h when saved guide is missing or stale.
     * Existing matches are never discarded; updates add newly discovered channels incrementally.
     */
    suspend fun ensureDailyGuideSynced() = withContext(Dispatchers.IO) {
        val last = _uiState.value.lastSyncedEpochMs
        val stale = last == 0L || (System.currentTimeMillis() - last > 24L * 3600L * 1000L)
        if (_guideByKey.value.isEmpty() || stale) {
            syncAllSites(applyImmediately = true)
        }
    }

    suspend fun syncAllSites(applyImmediately: Boolean = true) = withContext(Dispatchers.IO) {
        _uiState.value = _uiState.value.copy(isSyncing = true, statusMessage = null)
        val merged = fetchAndMergeAllSites()
        if (merged.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                isSyncing = false,
                statusMessage = "Could not reach TV guide websites right now."
            )
            return@withContext
        }

        val current = _guideByKey.value
        val diff = computeDiff(current, merged)
        if (applyImmediately || current.isEmpty()) {
            val combined = mergeIncremental(current, merged)
            persistToDisk(combined, System.currentTimeMillis())
            _uiState.value = _uiState.value.copy(
                savedMatchCount = combined.size,
                savedChannelCount = combined.values.sumOf { it.channels.size },
                lastSyncedEpochMs = System.currentTimeMillis(),
                activeSourceCount = combined.values.flatMap { it.sources }.distinct().size,
                isSyncing = false,
                pendingDiff = null,
                statusMessage = "Synced ${merged.size} matches across 6 global guides"
            )
        } else if (diff.hasChanges) {
            stagedCandidateMap = merged
            _uiState.value = _uiState.value.copy(
                isSyncing = false,
                pendingDiff = diff,
                statusMessage = "+${diff.addedMatches} new · ${diff.updatedMatches} updated matches found"
            )
        } else {
            _uiState.value = _uiState.value.copy(
                isSyncing = false,
                pendingDiff = null,
                statusMessage = "All 6 TV guides are up to date"
            )
        }
    }

    fun applyPendingDiff() {
        val staged = stagedCandidateMap ?: return
        val combined = mergeIncremental(_guideByKey.value, staged)
        stagedCandidateMap = null
        persistToDisk(combined, System.currentTimeMillis())
        _uiState.value = _uiState.value.copy(
            savedMatchCount = combined.size,
            savedChannelCount = combined.values.sumOf { it.channels.size },
            lastSyncedEpochMs = System.currentTimeMillis(),
            activeSourceCount = combined.values.flatMap { it.sources }.distinct().size,
            pendingDiff = null,
            statusMessage = "Updated TV guide (+${combined.size} total saved matches)"
        )
    }

    private suspend fun fetchAndMergeAllSites(): Map<String, SavedGuideEntry> = coroutineScope {
        val perSite = TvGuideSource.entries.map { src ->
            async {
                val html = downloadHtml(src.url)
                if (html != null) SixSiteTvGuideParsers.parseBySource(src, html) else emptyList()
            }
        }.awaitAll().flatten()

        val merged = LinkedHashMap<String, SavedGuideEntry>(perSite.size)
        for (item in perSite) {
            val prev = merged[item.matchKey]
            if (prev == null) {
                merged[item.matchKey] = SavedGuideEntry(
                    matchKey = item.matchKey,
                    homeTeam = item.homeTeam,
                    awayTeam = item.awayTeam,
                    channels = item.channels,
                    sources = listOf(item.source.displayName)
                )
            } else {
                val combinedCh = (prev.channels + item.channels).distinct()
                val combinedSrc = (prev.sources + item.source.displayName).distinct()
                merged[item.matchKey] = prev.copy(channels = combinedCh, sources = combinedSrc)
            }
        }
        merged
    }

    private fun mergeIncremental(
        existing: Map<String, SavedGuideEntry>,
        incoming: Map<String, SavedGuideEntry>
    ): Map<String, SavedGuideEntry> {
        val out = LinkedHashMap<String, SavedGuideEntry>(existing.size + incoming.size)
        out.putAll(existing)
        for ((key, item) in incoming) {
            val prev = out[key]
            out[key] = if (prev == null) {
                item
            } else {
                prev.copy(
                    channels = (prev.channels + item.channels).distinct(),
                    sources = (prev.sources + item.sources).distinct()
                )
            }
        }
        return out
    }

    private fun computeDiff(
        existing: Map<String, SavedGuideEntry>,
        incoming: Map<String, SavedGuideEntry>
    ): TvGuideDiff {
        var added = 0
        var updated = 0
        for ((key, inc) in incoming) {
            val prev = existing[key]
            if (prev == null) {
                added++
            } else if (!prev.channels.containsAll(inc.channels)) {
                updated++
            }
        }
        return TvGuideDiff(added, updated, incoming.values.sumOf { it.channels.size })
    }

    private fun persistToDisk(map: Map<String, SavedGuideEntry>, syncedAtMs: Long) {
        _guideByKey.value = map
        runCatching {
            val entriesObj = JSONObject()
            for ((k, v) in map) {
                val obj = JSONObject().apply {
                    put("home", v.homeTeam)
                    put("away", v.awayTeam)
                    put("channels", JSONArray(v.channels))
                    put("sources", JSONArray(v.sources))
                }
                entriesObj.put(k, obj)
            }
            val root = JSONObject().apply {
                put("lastSyncedEpochMs", syncedAtMs)
                put("entries", entriesObj)
            }
            guideFile.writeText(root.toString())
        }
    }

    private fun downloadHtml(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    private fun jsonToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    }
}
