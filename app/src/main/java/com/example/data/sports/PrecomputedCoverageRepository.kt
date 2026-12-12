package com.example.data.sports

import android.content.Context
import com.example.data.local.entities.ChannelEntity
import com.example.data.playlist.PlaylistRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.time.Clock
import java.time.Instant

@Serializable
data class MatchedChannelRef(
    val id: String,
    val name: String = ""
)

@Serializable
data class PrecomputedMatchCoverage(
    val eventId: String,
    val homeTeam: String = "",
    val awayTeam: String = "",
    val homeNorm: String = "",
    val awayNorm: String = "",
    val matchDateUtc: String = "",
    val startTimeUtc: String = "",
    val status: String = "UPCOMING",
    val competitionSlug: String = "",
    val liveSoccerTvUrl: String = "",
    val broadcastChannels: List<String> = emptyList(),
    val matchedChannelIds: List<String> = emptyList(),
    val matchedChannelRefs: List<MatchedChannelRef> = emptyList(),
    val coverageSource: String = "",
    val updatedAtUtc: String = "",
    val expiresAtUtc: String = ""
)

@Serializable
data class PrecomputedCoverageDatabase(
    val schemaVersion: Int = 1,
    val generatedAtUtc: String = "",
    val playlistContentSha256: String = "",
    val channelCount: Int = 0,
    val lastRunCloudflareBlocked: Boolean = false,
    val matches: Map<String, PrecomputedMatchCoverage> = emptyMap()
)

data class PrecomputedMatchResolution(
    val matchedChannelIds: List<String> = emptyList(),
    val broadcastChannels: List<String> = emptyList(),
    val trustMatchedIds: Boolean = false,
    val coverageSource: String = ""
)

data class PrecomputedCoverageState(
    val generatedAtUtc: String = "",
    val generatedAtEpochMs: Long = 0L,
    val playlistContentSha256: String = "",
    val channelCount: Int = 0,
    val lastRunCloudflareBlocked: Boolean = false,
    val matchesByEventId: Map<String, PrecomputedMatchCoverage> = emptyMap(),
    val matchesByTeamPair: Map<Pair<String, String>, List<PrecomputedMatchCoverage>> = emptyMap(),
    val lastSyncedAtEpochMs: Long = 0L,
    val isFromDiskCache: Boolean = false
)

/**
 * Loads the precomputed LiveSoccerTV broadcast coverage database bundled in APK assets.
 * Zero network calls; provides offline match-to-broadcaster hints alongside live ESPN & LiveSoccerTV lookups.
 */
class PrecomputedCoverageRepository(
    private val context: Context,
    private val clock: Clock = Clock.systemUTC()
) {
    private val loadMutex = Mutex()

    private val _coverageState = MutableStateFlow(PrecomputedCoverageState())
    val coverageState: StateFlow<PrecomputedCoverageState> = _coverageState.asStateFlow()

    @Volatile
    private var initialLoaded = false

    suspend fun loadInitialCoverage() = withContext(Dispatchers.IO) {
        if (initialLoaded && _coverageState.value.generatedAtEpochMs > 0L) return@withContext
        loadMutex.withLock {
            if (initialLoaded && _coverageState.value.generatedAtEpochMs > 0L) return@withLock
            val nowMs = clock.millis()

            val assetState = runCatching {
                context.assets.open(BUNDLED_ASSET_FILENAME).bufferedReader(Charsets.UTF_8).use { reader ->
                    parseDatabase(reader.readText(), nowMs)?.copy(isFromDiskCache = false)
                }
            }.getOrNull()

            if (assetState != null) {
                _coverageState.value = assetState
            }
            initialLoaded = true
        }
    }

    fun hasFreshLiveSoccerTvCoverage(event: SportEvent, nowEpochMs: Long = clock.millis()): Boolean {
        val entry = findMatchCoverage(event, _coverageState.value, nowEpochMs) ?: return false
        return entry.coverageSource.equals(SOURCE_LIVESOCCERTV, ignoreCase = true) &&
            entry.broadcastChannels.isNotEmpty()
    }

    fun hasActivePrecomputedCoverage(): Boolean {
        val state = _coverageState.value
        return state.generatedAtEpochMs > 0L && state.matchesByEventId.isNotEmpty()
    }

    companion object {
        const val SCHEMA_VERSION = 1
        const val SOURCE_LIVESOCCERTV = "LIVESOCCERTV"
        private const val BUNDLED_ASSET_FILENAME = "precomputed_coverage.json"
        private const val MATCH_EXPIRY_AFTER_KICKOFF_MS = 6L * 60L * 60L * 1000L
        private const val RESCHEDULE_FALLBACK_WINDOW_MS = 48L * 60L * 60L * 1000L

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
        private val combiningMarksRegex = Regex("""\p{InCombiningDiacriticalMarks}+""")
        private val nonAlphaNumRegex = Regex("""[^a-z0-9\s]""")
        private val multiSpaceRegex = Regex("""\s+""")

        fun normalizeTeamName(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
            val ascii = combiningMarksRegex.replace(decomposed, "")
            return ascii
                .lowercase()
                .replace("+", " plus ")
                .replace("&", " and ")
                .replace(nonAlphaNumRegex, " ")
                .replace(multiSpaceRegex, " ")
                .trim()
        }

        fun parseDatabase(
            jsonText: String,
            nowEpochMs: Long = System.currentTimeMillis()
        ): PrecomputedCoverageState? {
            if (jsonText.isBlank()) return null
            val db = runCatching { json.decodeFromString<PrecomputedCoverageDatabase>(jsonText) }.getOrNull()
                ?: return null
            if (db.schemaVersion != SCHEMA_VERSION) return null

            val generatedMs = parseIsoEpochMs(db.generatedAtUtc) ?: 0L
            val validMatches = LinkedHashMap<String, PrecomputedMatchCoverage>(db.matches.size)
            for ((key, rawEntry) in db.matches) {
                val eventId = rawEntry.eventId.ifBlank { key }.trim()
                if (eventId.isEmpty()) continue
                if (isEntryExpiredOrFinished(rawEntry, nowEpochMs, isEventLive = false)) continue

                val homeNorm = rawEntry.homeNorm.ifBlank { normalizeTeamName(rawEntry.homeTeam) }
                val awayNorm = rawEntry.awayNorm.ifBlank { normalizeTeamName(rawEntry.awayTeam) }
                val normalized = rawEntry.copy(
                    eventId = eventId,
                    homeNorm = homeNorm,
                    awayNorm = awayNorm
                )
                if (normalized.broadcastChannels.isEmpty() && normalized.matchedChannelIds.isEmpty()) continue
                validMatches[eventId] = normalized
            }

            return buildStateFromMatches(
                generatedAtUtc = db.generatedAtUtc,
                generatedAtEpochMs = generatedMs,
                playlistContentSha256 = db.playlistContentSha256,
                channelCount = db.channelCount,
                lastRunCloudflareBlocked = db.lastRunCloudflareBlocked,
                matches = validMatches
            )
        }

        fun pickNewerValidState(
            diskState: PrecomputedCoverageState?,
            assetState: PrecomputedCoverageState?
        ): PrecomputedCoverageState? {
            if (diskState == null) return assetState
            if (assetState == null) return diskState
            // Prefer whichever snapshot has the newer timestamp; if equal, prefer non-empty matches
            return when {
                diskState.generatedAtEpochMs > assetState.generatedAtEpochMs -> diskState
                assetState.generatedAtEpochMs > diskState.generatedAtEpochMs -> assetState
                diskState.matchesByEventId.size >= assetState.matchesByEventId.size -> diskState
                else -> assetState
            }
        }

        /**
         * Merges an incoming coverage snapshot onto the active local state:
         * - Prunes finished/cancelled/expired entries cleanly.
         * - Preserves previously valid non-expired matches if the incoming snapshot had
         *   `lastRunCloudflareBlocked == true` and omitted them, or if an existing entry has
         *   richer LiveSoccerTV channels than an empty/degraded entry.
         */
        fun mergeWithExisting(
            current: PrecomputedCoverageState,
            incoming: PrecomputedCoverageState,
            nowEpochMs: Long = System.currentTimeMillis()
        ): PrecomputedCoverageState {
            val merged = LinkedHashMap<String, PrecomputedMatchCoverage>(incoming.matchesByEventId.size)

            for ((eventId, incEntry) in incoming.matchesByEventId) {
                if (isEntryExpiredOrFinished(incEntry, nowEpochMs, isEventLive = false)) continue
                val prevEntry = current.matchesByEventId[eventId]
                val resolved = if (
                    prevEntry != null &&
                    !isEntryExpiredOrFinished(prevEntry, nowEpochMs, isEventLive = false) &&
                    prevEntry.coverageSource.equals(SOURCE_LIVESOCCERTV, ignoreCase = true) &&
                    prevEntry.broadcastChannels.isNotEmpty() &&
                    (!incEntry.coverageSource.equals(SOURCE_LIVESOCCERTV, ignoreCase = true) ||
                        incEntry.broadcastChannels.isEmpty())
                ) {
                    // Never downgrade previously valid LiveSoccerTV coverage
                    incEntry.copy(
                        liveSoccerTvUrl = prevEntry.liveSoccerTvUrl.ifBlank { incEntry.liveSoccerTvUrl },
                        broadcastChannels = (prevEntry.broadcastChannels + incEntry.broadcastChannels).distinct(),
                        coverageSource = prevEntry.coverageSource
                    )
                } else {
                    incEntry
                }
                merged[eventId] = resolved
            }

            // Preserve active non-expired coverage omitted during a Cloudflare-blocked remote run
            if (incoming.lastRunCloudflareBlocked && current.matchesByEventId.isNotEmpty()) {
                for ((eventId, prevEntry) in current.matchesByEventId) {
                    if (eventId in merged) continue
                    if (isEntryExpiredOrFinished(prevEntry, nowEpochMs, isEventLive = false)) continue
                    merged[eventId] = prevEntry
                }
            }

            return buildStateFromMatches(
                generatedAtUtc = incoming.generatedAtUtc,
                generatedAtEpochMs = incoming.generatedAtEpochMs,
                playlistContentSha256 = incoming.playlistContentSha256,
                channelCount = incoming.channelCount,
                lastRunCloudflareBlocked = incoming.lastRunCloudflareBlocked,
                matches = merged
            )
        }

        fun findMatchCoverage(
            event: SportEvent,
            state: PrecomputedCoverageState,
            nowEpochMs: Long = System.currentTimeMillis()
        ): PrecomputedMatchCoverage? {
            if (event.status == EventStatus.FINISHED || event.status == EventStatus.CANCELLED) {
                return null
            }
            if (state.matchesByEventId.isEmpty()) return null

            val isLive = event.status == EventStatus.LIVE
            val exact = state.matchesByEventId[event.id]
            if (exact != null && !isEntryExpiredOrFinished(exact, nowEpochMs, isLive)) {
                return exact
            }

            // Fallback lookup for postponed/rescheduled fixtures or provider ID shifts via normalized team names
            val homeCandidates = buildNormalizedTeamCandidates(event.homeTeam)
            val awayCandidates = buildNormalizedTeamCandidates(event.awayTeam)
            if (homeCandidates.isEmpty() || awayCandidates.isEmpty()) return null

            val eventKickoffMs = event.startTimeUtc.toEpochMilli()
            var bestEntry: PrecomputedMatchCoverage? = null
            var bestDeltaMs = Long.MAX_VALUE

            for (h in homeCandidates) {
                for (a in awayCandidates) {
                    val candidates = state.matchesByTeamPair[h to a].orEmpty()
                    for (candidate in candidates) {
                        if (isEntryExpiredOrFinished(candidate, nowEpochMs, isLive)) continue
                        val candidateKickoffMs = parseIsoEpochMs(candidate.startTimeUtc) ?: 0L
                        val deltaMs = if (candidateKickoffMs > 0L) {
                            kotlin.math.abs(eventKickoffMs - candidateKickoffMs)
                        } else {
                            0L
                        }
                        if (deltaMs <= RESCHEDULE_FALLBACK_WINDOW_MS && deltaMs < bestDeltaMs) {
                            bestDeltaMs = deltaMs
                            bestEntry = candidate
                        }
                    }
                }
            }
            return bestEntry
        }

        fun buildResolutionsForEvents(
            events: List<SportEvent>,
            state: PrecomputedCoverageState,
            activePlaylistSha256: String?,
            nowEpochMs: Long = System.currentTimeMillis()
        ): Map<String, PrecomputedMatchResolution> {
            if (events.isEmpty() || state.matchesByEventId.isEmpty()) return emptyMap()
            val checksumMatches = !activePlaylistSha256.isNullOrBlank() &&
                activePlaylistSha256 == state.playlistContentSha256

            val out = HashMap<String, PrecomputedMatchResolution>(events.size)
            for (event in events) {
                val entry = findMatchCoverage(event, state, nowEpochMs) ?: continue
                if (entry.broadcastChannels.isEmpty() && entry.matchedChannelIds.isEmpty()) continue
                val trustIds = checksumMatches && entry.matchedChannelIds.isNotEmpty()
                out[event.id] = PrecomputedMatchResolution(
                    matchedChannelIds = if (trustIds) entry.matchedChannelIds else emptyList(),
                    broadcastChannels = entry.broadcastChannels,
                    trustMatchedIds = trustIds,
                    coverageSource = entry.coverageSource
                )
            }
            return out
        }

        private fun buildStateFromMatches(
            generatedAtUtc: String,
            generatedAtEpochMs: Long,
            playlistContentSha256: String,
            channelCount: Int,
            lastRunCloudflareBlocked: Boolean,
            matches: Map<String, PrecomputedMatchCoverage>
        ): PrecomputedCoverageState {
            val byPair = HashMap<Pair<String, String>, MutableList<PrecomputedMatchCoverage>>(matches.size)
            for (entry in matches.values) {
                if (entry.homeNorm.isNotBlank() && entry.awayNorm.isNotBlank()) {
                    byPair.getOrPut(entry.homeNorm to entry.awayNorm) { ArrayList(1) }.add(entry)
                }
            }
            return PrecomputedCoverageState(
                generatedAtUtc = generatedAtUtc,
                generatedAtEpochMs = generatedAtEpochMs,
                playlistContentSha256 = playlistContentSha256,
                channelCount = channelCount,
                lastRunCloudflareBlocked = lastRunCloudflareBlocked,
                matchesByEventId = matches,
                matchesByTeamPair = byPair
            )
        }

        private fun buildNormalizedTeamCandidates(team: TeamInfo?): List<String> {
            if (team == null) return emptyList()
            val out = LinkedHashSet<String>(2)
            normalizeTeamName(team.name).takeIf { it.length >= 2 }?.let { out.add(it) }
            normalizeTeamName(team.shortName).takeIf { it.length >= 2 }?.let { out.add(it) }
            return out.toList()
        }

        private fun isEntryExpiredOrFinished(
            entry: PrecomputedMatchCoverage,
            nowEpochMs: Long,
            isEventLive: Boolean
        ): Boolean {
            val statusUpper = entry.status.trim().uppercase()
            if (statusUpper == "FINISHED" || statusUpper == "CANCELLED") return true
            if (isEventLive) return false

            val expiresMs = parseIsoEpochMs(entry.expiresAtUtc)
            if (expiresMs != null && nowEpochMs > expiresMs) {
                return statusUpper != "LIVE"
            }
            val startMs = parseIsoEpochMs(entry.startTimeUtc)
            if (startMs != null && nowEpochMs > (startMs + MATCH_EXPIRY_AFTER_KICKOFF_MS)) {
                return statusUpper != "LIVE"
            }
            return false
        }

        private fun parseIsoEpochMs(iso: String?): Long? {
            if (iso.isNullOrBlank()) return null
            return runCatching { Instant.parse(iso.trim()).toEpochMilli() }.getOrNull()
        }

        private fun hasMeaningfulDiff(
            current: PrecomputedCoverageState,
            next: PrecomputedCoverageState
        ): Boolean {
            return current.playlistContentSha256 != next.playlistContentSha256 ||
                current.generatedAtUtc != next.generatedAtUtc ||
                current.matchesByEventId != next.matchesByEventId
        }
    }
}
