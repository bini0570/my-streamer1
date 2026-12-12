package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.data.local.entities.ChannelEntity
import com.example.ui.live.ChannelMatcher
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.util.Locale

@Serializable
private data class CachedAiAliasStore(
    val playlistChecksum: String = "",
    val aliasesByNormName: Map<String, List<String>> = emptyMap()
)

/**
 * Silent background AI M3U channel-name mapper powered by free-tier Gemini models via Firebase AI Logic.
 *
 * - Reads ONLY sanitized M3U channel display names (never stream URLs or credentials).
 * - Maps messy/abbreviated/regional M3U names (e.g. "UK SKY SP PL VIP", "AR BN MAX 1", "M+ LdC 2")
 *   to canonical TV sports broadcaster names and caches them locally per playlist checksum.
 * - Runs lazily once per playlist update and degrades silently on offline/transient errors so
 *   EPG + ESPN + LiveSoccerTV rule matching never stalls or breaks.
 */
class AiChannelMapper(
    private val context: Context
) {
    private val indexMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cacheFile: File get() = File(context.filesDir, CACHE_FILENAME)

    @Volatile
    private var indexedChecksum: String? = null

    @Volatile
    private var cacheLoadedFromDisk = false

    @Volatile
    private var lastTransientFailureEpochMs: Long = 0L

    private val _aliasesByNormChannelName = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val aliasesByNormChannelName: StateFlow<Map<String, List<String>>> =
        _aliasesByNormChannelName.asStateFlow()

    private val mappingSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "mappings" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "sourceName" to Schema.string(
                                description = "Exact normalized channel input name provided in the prompt"
                            ),
                            "broadcasters" to Schema.array(
                                items = Schema.string(),
                                description = "Canonical lowercase TV sports broadcaster names (e.g. 'sky sports premier league', 'bein sports 1', 'tnt sports 2')"
                            )
                        )
                    ),
                    description = "Only sports/football TV channels whose broadcaster identity can be mapped accurately"
                )
            )
        )
    }

    private val mapperSystemInstruction by lazy {
        content {
            text(
                "You normalize messy IPTV/M3U TV channel names into canonical lowercase sports broadcaster names " +
                    "so live football match schedules (ESPN & LiveSoccerTV) match accurately. " +
                    "Preserve exact channel numbers (e.g. 'bein sports 1', 'tnt sports 2', 'arena sport 3', 'dazn 1'). " +
                    "Expand abbreviations like 'sp'/'sptv'->'sport tv', 'ss'->'supersport', 'bn'->'bein sports', " +
                    "'m plus ldc'/'m ldc'->'movistar liga de campeones', 'sky sp pl'->'sky sports premier league', " +
                    "'ad sports'->'abu dhabi sports', 'bt sport'->'tnt sports'. " +
                    "If a channel is clearly not sports (movies, kids, news, music, entertainment), omit it. Never invent numbers."
            )
        }
    }

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = mappingSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Primary free-tier Gemini model (requires ThinkingLevel.LOW; MINIMAL fails with HTTP 400)
    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createConfig(ThinkingLevel.LOW),
            systemInstruction = mapperSystemInstruction
        )
    }

    // Automatic free-tier fallback model for transient overload / quota / latency spikes
    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createConfig(ThinkingLevel.MINIMAL),
            systemInstruction = mapperSystemInstruction
        )
    }

    suspend fun loadCacheIfPresent() = withContext(Dispatchers.IO) {
        if (cacheLoadedFromDisk) return@withContext
        val loaded = runCatching {
            if (!cacheFile.exists()) return@runCatching null
            json.decodeFromString<CachedAiAliasStore>(cacheFile.readText())
        }.getOrNull()
        cacheLoadedFromDisk = true
        if (loaded != null && loaded.aliasesByNormName.isNotEmpty()) {
            indexedChecksum = loaded.playlistChecksum.takeIf { it.isNotBlank() }
            _aliasesByNormChannelName.value = loaded.aliasesByNormName
        }
    }

    suspend fun ensureIndexed(
        playlistChecksum: String?,
        channels: List<ChannelEntity>,
        onProgressFraction: ((Float) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        if (channels.isEmpty()) return@withContext
        val effectiveChecksum = playlistChecksum?.takeIf { it.isNotBlank() }
            ?: computeFallbackChannelSignature(channels)

        loadCacheIfPresent()
        if (indexedChecksum == effectiveChecksum) {
            onProgressFraction?.invoke(1f)
            return@withContext
        }
        val now = System.currentTimeMillis()
        if ((now - lastTransientFailureEpochMs) < FAILURE_COOLDOWN_MS) {
            return@withContext
        }

        indexMutex.withLock {
            loadCacheIfPresent()
            if (indexedChecksum == effectiveChecksum) {
                onProgressFraction?.invoke(1f)
                return@withLock
            }
            if ((System.currentTimeMillis() - lastTransientFailureEpochMs) < FAILURE_COOLDOWN_MS) {
                return@withLock
            }

            val candidates = selectSportsChannelCandidates(channels)
            if (candidates.isEmpty()) {
                indexedChecksum = effectiveChecksum
                onProgressFraction?.invoke(1f)
                return@withLock
            }

            val batches = candidates.chunked(BATCH_SIZE).take(MAX_BATCHES_PER_PLAYLIST)
            val resolvedMap = LinkedHashMap<String, List<String>>(_aliasesByNormChannelName.value)
            var anyBatchSucceeded = false
            var hitUpstreamOutage = false

            for ((idx, batch) in batches.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (idx > 0) {
                    delay(BATCH_PACING_DELAY_MS)
                }
                when (val outcome = mapBatchWithFallback(batch)) {
                    is BatchOutcome.Success -> {
                        if (outcome.mappings.isNotEmpty()) {
                            anyBatchSucceeded = true
                            resolvedMap.putAll(outcome.mappings)
                            _aliasesByNormChannelName.value = resolvedMap.toMap()
                        }
                    }
                    BatchOutcome.TransientFailure -> {
                        hitUpstreamOutage = true
                        lastTransientFailureEpochMs = System.currentTimeMillis()
                        break
                    }
                    BatchOutcome.PermanentFailure -> {
                        lastTransientFailureEpochMs = System.currentTimeMillis()
                        break
                    }
                }
                onProgressFraction?.invoke(((idx + 1).toFloat() / batches.size.toFloat()).coerceIn(0f, 1f))
            }

            if (anyBatchSucceeded || !hitUpstreamOutage) {
                if (anyBatchSucceeded) {
                    indexedChecksum = effectiveChecksum
                    saveCacheToDisk(effectiveChecksum, resolvedMap)
                }
            }
        }
    }

    private sealed interface BatchOutcome {
        data class Success(val mappings: Map<String, List<String>>) : BatchOutcome
        data object TransientFailure : BatchOutcome
        data object PermanentFailure : BatchOutcome
    }

    private suspend fun mapBatchWithFallback(
        batch: List<Pair<String, String?>>
    ): BatchOutcome {
        val prompt = buildString {
            appendLine("Map each normalized M3U channel name to canonical lowercase sports TV broadcaster names.")
            appendLine("Channels (format: sourceName | group):")
            for ((normName, group) in batch) {
                if (group.isNullOrBlank()) {
                    appendLine("- $normName")
                } else {
                    appendLine("- $normName | $group")
                }
            }
        }

        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                BatchOutcome.Success(emptyMap())
            } else {
                BatchOutcome.Success(parseMappingsJson(rawJson, batch.map { it.first }.toSet()))
            }
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "AI channel mapping timed out; keeping rule/EPG matching", e)
            BatchOutcome.TransientFailure
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isTransientAiFailure(e)) {
                Log.w(TAG, "AI channel mapping temporarily unavailable (${e.message}); falling back to EPG/rules")
                BatchOutcome.TransientFailure
            } else {
                Log.e(TAG, "AI channel mapping failed: ${e.message}", e)
                BatchOutcome.PermanentFailure
            }
        }
    }

    private fun parseMappingsJson(
        rawJson: String,
        allowedSources: Set<String>
    ): Map<String, List<String>> {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return emptyMap()
        val mappingsArray = root["mappings"] as? JsonArray ?: return emptyMap()
        val out = LinkedHashMap<String, List<String>>()

        for (el in mappingsArray) {
            val obj = el as? JsonObject ?: continue
            val rawSource = (obj["sourceName"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val normSource = ChannelMatcher.normalizeChannelName(rawSource)
                .ifBlank { rawSource.lowercase(Locale.US) }
            if (normSource.isBlank()) continue
            if (normSource !in allowedSources && rawSource !in allowedSources) continue

            val key = if (normSource in allowedSources) normSource else rawSource
            val broadcastersArr = obj["broadcasters"] as? JsonArray ?: continue
            val cleanedBroadcasters = broadcastersArr.mapNotNull { bEl ->
                val rawB = (bEl as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val normB = ChannelMatcher.normalizeChannelName(rawB)
                normB.takeIf { it.length >= 3 }
            }.distinct()

            if (cleanedBroadcasters.isNotEmpty()) {
                out[key] = cleanedBroadcasters
            }
        }
        return out
    }

    private fun selectSportsChannelCandidates(channels: List<ChannelEntity>): List<Pair<String, String?>> {
        val uniqueByNorm = LinkedHashMap<String, Pair<String, String?>>()
        val sportsFirst = ArrayList<Pair<String, String?>>()
        val generalFallback = ArrayList<Pair<String, String?>>()

        for (ch in channels) {
            val norm = ChannelMatcher.normalizeChannelName(ch.name)
            if (norm.length < 3 || uniqueByNorm.containsKey(norm)) continue
            // Deterministic rules already match exact broadcaster aliases; send only ambiguous/messy names to AI
            if (ChannelMatcher.hasKnownDirectAlias(norm)) continue

            val group = ch.groupTitle?.trim()?.takeIf { it.isNotBlank() }
            val groupLower = group?.lowercase(Locale.US).orEmpty()
            val hasSportsHintInName = SPORTS_HINT_TOKENS.any { token -> norm.contains(token) }
            if (!hasSportsHintInName && NON_SPORTS_GROUP_TOKENS.any { nonSport -> nonSport in groupLower }) {
                continue
            }

            val entry = norm to group
            uniqueByNorm[norm] = entry

            val combinedLower = "$norm $groupLower"
            if (hasSportsHintInName || SPORTS_HINT_TOKENS.any { token -> combinedLower.contains(token) }) {
                sportsFirst.add(entry)
            } else {
                generalFallback.add(entry)
            }
        }

        val maxItems = BATCH_SIZE * MAX_BATCHES_PER_PLAYLIST
        return if (sportsFirst.isNotEmpty()) {
            val merged = ArrayList<Pair<String, String?>>(minOf(uniqueByNorm.size, maxItems))
            merged.addAll(sportsFirst.take(maxItems))
            if (merged.size < maxItems && uniqueByNorm.size <= maxItems) {
                merged.addAll(generalFallback.take(maxItems - merged.size))
            }
            merged
        } else {
            uniqueByNorm.values.take(maxItems)
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error (${e.message}); falling back to gemini-3.5-flash-lite")
        }

        delay(RETRY_BACKOFF_FIRST_MS)
        currentCoroutineContext().ensureActive()

        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            delay(RETRY_BACKOFF_SECOND_MS)
            currentCoroutineContext().ensureActive()
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Fallback model hit transient error (${e.message}); retrying once after backoff")
            delay(RETRY_BACKOFF_SECOND_MS)
            currentCoroutineContext().ensureActive()
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        val message = e.message.orEmpty().lowercase(Locale.US)
        if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        if (e is RequestTimeoutException || e is QuotaExceededException || e is UnknownException) {
            return true
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun saveCacheToDisk(checksum: String, aliases: Map<String, List<String>>) {
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = CachedAiAliasStore(
                    playlistChecksum = checksum,
                    aliasesByNormName = aliases
                )
                val encoded = json.encodeToString(payload)
                val tmp = File(context.filesDir, "$CACHE_FILENAME.tmp")
                tmp.writeText(encoded)
                if (!tmp.renameTo(cacheFile)) {
                    cacheFile.writeText(encoded)
                    tmp.delete()
                }
            }
        }
    }

    private fun computeFallbackChannelSignature(channels: List<ChannelEntity>): String {
        val sample = channels.take(100).joinToString("|") { it.name }
        return "${channels.size}:${sample.hashCode()}"
    }

    companion object {
        private const val TAG = "AiChannelMapper"
        private const val CACHE_FILENAME = "ai_channel_aliases_v1.json"
        private const val PRIMARY_TIMEOUT_MS = 20_000L
        private const val FALLBACK_TIMEOUT_MS = 18_000L
        private const val RETRY_BACKOFF_FIRST_MS = 1_200L
        private const val RETRY_BACKOFF_SECOND_MS = 2_500L
        private const val BATCH_PACING_DELAY_MS = 1_500L
        private const val FAILURE_COOLDOWN_MS = 2L * 60L * 1000L
        private const val BATCH_SIZE = 75
        private const val MAX_BATCHES_PER_PLAYLIST = 2

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
            "try again"
        )

        private val NON_SPORTS_GROUP_TOKENS = listOf(
            "movie", "vod", "series", "cinema", "kids", "cartoon", "music",
            "radio", "documentary", "docu", "adult", "xxx", "24/7", "24x7"
        )

        private val SPORTS_HINT_TOKENS = listOf(
            "sport", "sptv", "soccer", "foot", "fut", "bein", "bn", "sky", "tnt", "bt",
            "espn", "fox", "fs1", "fs2", "dazn", "supersport", "ss ", "canal", "movistar",
            "m+", "m ", "ldc", "laliga", "liga", "premier", "arena", "ssc", "ad ", "alkass",
            "kass", "tsn", "setanta", "ziggo", "viaplay", "vsport", "v sport", "eurosport",
            "cosmote", "nova", "digi", "prima", "polsat", "eleven", "match", "ntv", "trt",
            "exxen", "optus", "stan", "star ", "sony", "astro", "peacock", "paramount",
            "golazo", "cbs", "nbc", "tudn", "univision", "telemundo", "tyc", "ppv", "event",
            "live", "max", "extra", "xtra", "uae", "dubai", "shahid", "tod"
        )
    }
}
