package com.example.data.sports

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Clock
import java.time.ZoneId
import java.util.Locale

@Serializable
data class SavedTvGuideEntry(
    val eventId: String,
    val matchDateIso: String = "",
    val homeTeam: String = "",
    val awayTeam: String = "",
    val startTimeEpochMs: Long = 0L,
    val channels: List<String> = emptyList(),
    val updatedAtEpochMs: Long = 0L
)

@Serializable
data class SavedTvGuideDatabase(
    val schemaVersion: Int = LiveSoccerTvGuideStore.SCHEMA_VERSION,
    val savedDateIso: String = "",
    val lastFetchedEpochMs: Long = 0L,
    val lastCheckedEpochMs: Long = 0L,
    val lastUpdatedEpochMs: Long = 0L,
    val entriesByEventId: Map<String, SavedTvGuideEntry> = emptyMap()
)

enum class TvGuideUpdateStatus {
    IDLE,
    CHECKING,
    UPDATE_AVAILABLE,
    UPDATING,
    UP_TO_DATE,
    FAILED
}

data class TvGuideDiffSummary(
    val addedMatches: Int = 0,
    val updatedMatches: Int = 0,
    val removedMatches: Int = 0,
    val addedChannels: Int = 0,
    val removedChannels: Int = 0
) {
    val hasChanges: Boolean
        get() = addedMatches > 0 || updatedMatches > 0 || removedMatches > 0 ||
            addedChannels > 0 || removedChannels > 0

    val totalChangedMatches: Int
        get() = addedMatches + updatedMatches + removedMatches
}

data class PendingTvGuidePatch(
    val diff: TvGuideDiffSummary,
    val targetDateIso: String,
    val checkedAtEpochMs: Long,
    val upserts: Map<String, SavedTvGuideEntry>,
    val removedEventIds: Set<String>
)

data class TvGuideUpdateUiState(
    val status: TvGuideUpdateStatus = TvGuideUpdateStatus.IDLE,
    val savedDateIso: String = "",
    val savedMatchCount: Int = 0,
    val savedChannelCount: Int = 0,
    val lastCheckedEpochMs: Long = 0L,
    val lastUpdatedEpochMs: Long = 0L,
    val diff: TvGuideDiffSummary? = null,
    val isBannerDismissed: Boolean = false,
    val errorMessage: String? = null
) {
    val shouldShowBanner: Boolean
        get() = status == TvGuideUpdateStatus.UPDATE_AVAILABLE &&
            !isBannerDismissed &&
            diff?.hasChanges == true
}

/**
 * Persists LiveSoccerTV broadcaster TV guide data locally across app restarts and supports
 * once-per-day website checks with non-destructive incremental updates:
 *
 * - Opening the app on the same day after saving uses the local store directly without
 *   re-fetching or prompting.
 * - Checking LiveSoccerTV compares website channels against saved entries and stages a diff.
 * - Applying an update adds/updates/removes only the changed matches and broadcasters while
 *   keeping all existing integrated TV channels intact.
 */
class LiveSoccerTvGuideStore(
    private val context: Context,
    private val clock: Clock = Clock.systemUTC()
) {
    private val storeMutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val storeFile: File
        get() = File(context.filesDir, STORE_FILENAME)

    @Volatile
    private var loadedFromDisk = false

    @Volatile
    private var currentDb = SavedTvGuideDatabase()

    @Volatile
    private var pendingPatch: PendingTvGuidePatch? = null

    private val _uiState = MutableStateFlow(TvGuideUpdateUiState())
    val uiState: StateFlow<TvGuideUpdateUiState> = _uiState.asStateFlow()

    suspend fun loadIfNeeded(): Map<String, List<String>> = withContext(Dispatchers.IO) {
        if (loadedFromDisk) return@withContext currentDb.toChannelsMap()
        storeMutex.withLock {
            if (loadedFromDisk) return@withLock currentDb.toChannelsMap()
            val nowMs = clock.millis()
            val decoded = runCatching {
                if (!storeFile.exists()) null
                else json.decodeFromString<SavedTvGuideDatabase>(storeFile.readText())
            }.getOrNull()

            if (decoded != null && decoded.schemaVersion == SCHEMA_VERSION) {
                val retained = decoded.entriesByEventId.filterValues { entry ->
                    entry.channels.isNotEmpty() && !isBeyondHardRetention(entry, nowMs)
                }
                currentDb = decoded.copy(entriesByEventId = retained)
                if (retained.size != decoded.entriesByEventId.size) {
                    writeToDiskLocked(currentDb)
                }
            }
            loadedFromDisk = true
            publishUiStateLocked(status = TvGuideUpdateStatus.IDLE)
            currentDb.toChannelsMap()
        }
    }

    fun hasSavedEntries(): Boolean = currentDb.entriesByEventId.isNotEmpty()

    fun shouldAutoSyncToday(todayIso: String, nowEpochMs: Long = clock.millis()): Boolean {
        return Companion.shouldAutoSyncToday(currentDb, todayIso, nowEpochMs)
    }

    suspend fun markChecking() {
        storeMutex.withLock {
            publishUiStateLocked(status = TvGuideUpdateStatus.CHECKING, errorMessage = null)
        }
    }

    suspend fun markCheckFailed(message: String? = null) {
        storeMutex.withLock {
            val nextStatus = if (pendingPatch != null) {
                TvGuideUpdateStatus.UPDATE_AVAILABLE
            } else {
                TvGuideUpdateStatus.FAILED
            }
            publishUiStateLocked(status = nextStatus, errorMessage = message)
        }
    }

    /**
     * Records an initial or incremental batch of fetched LiveSoccerTV entries:
     * - If the store currently has NO saved entries, saves everything immediately so today's
     *   games get TV channels integrated without extra prompts.
     * - If the store ALREADY has saved entries, computes an incremental diff against the
     *   incoming website snapshot; only surfaces [TvGuideUpdateStatus.UPDATE_AVAILABLE] when
     *   website changes actually exist.
     */
    suspend fun processFetchedSnapshot(
        incomingByEventId: Map<String, SavedTvGuideEntry>,
        activeTodayEventIds: Set<String>,
        todayIso: String,
        nowEpochMs: Long = clock.millis(),
        announceUpToDate: Boolean = false
    ): Map<String, List<String>> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            if (!loadedFromDisk) {
                // Ensure we never overwrite disk state before initial load
                val existing = runCatching {
                    if (storeFile.exists()) json.decodeFromString<SavedTvGuideDatabase>(storeFile.readText()) else null
                }.getOrNull()
                if (existing != null && existing.schemaVersion == SCHEMA_VERSION) {
                    currentDb = existing
                }
                loadedFromDisk = true
            }

            if (currentDb.entriesByEventId.isEmpty()) {
                val cleaned = incomingByEventId.filterValues { it.channels.isNotEmpty() }
                currentDb = SavedTvGuideDatabase(
                    savedDateIso = todayIso,
                    lastFetchedEpochMs = if (cleaned.isNotEmpty()) nowEpochMs else currentDb.lastFetchedEpochMs,
                    lastCheckedEpochMs = nowEpochMs,
                    lastUpdatedEpochMs = if (cleaned.isNotEmpty()) nowEpochMs else currentDb.lastUpdatedEpochMs,
                    entriesByEventId = cleaned
                )
                pendingPatch = null
                writeToDiskLocked(currentDb)
                publishUiStateLocked(status = TvGuideUpdateStatus.IDLE)
                return@withLock currentDb.toChannelsMap()
            }

            val patch = computeIncrementalPatch(
                currentDb = currentDb,
                incomingByEventId = incomingByEventId,
                activeEventIds = activeTodayEventIds,
                todayIso = todayIso,
                nowEpochMs = nowEpochMs
            )

            if (!patch.diff.hasChanges) {
                pendingPatch = null
                currentDb = currentDb.copy(
                    savedDateIso = todayIso,
                    lastCheckedEpochMs = nowEpochMs
                )
                writeToDiskLocked(currentDb)
                publishUiStateLocked(
                    status = if (announceUpToDate) TvGuideUpdateStatus.UP_TO_DATE else TvGuideUpdateStatus.IDLE,
                    errorMessage = null
                )
            } else {
                pendingPatch = patch
                currentDb = currentDb.copy(
                    savedDateIso = todayIso,
                    lastCheckedEpochMs = nowEpochMs
                )
                writeToDiskLocked(currentDb)
                publishUiStateLocked(
                    status = TvGuideUpdateStatus.UPDATE_AVAILABLE,
                    diff = patch.diff,
                    isBannerDismissed = false,
                    errorMessage = null
                )
            }
            currentDb.toChannelsMap()
        }
    }

    /**
     * Applies only the pending additions, broadcaster updates, and expired removals onto the
     * saved TV guide without clearing existing integrated TV channels or starting over.
     */
    suspend fun applyPendingUpdate(nowEpochMs: Long = clock.millis()): Map<String, List<String>> =
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                val patch = pendingPatch ?: return@withLock currentDb.toChannelsMap()
                publishUiStateLocked(status = TvGuideUpdateStatus.UPDATING, diff = patch.diff)
                val updated = applyIncrementalPatch(currentDb, patch, nowEpochMs)
                currentDb = updated
                pendingPatch = null
                writeToDiskLocked(currentDb)
                publishUiStateLocked(
                    status = TvGuideUpdateStatus.UP_TO_DATE,
                    diff = null,
                    isBannerDismissed = false,
                    errorMessage = null
                )
                currentDb.toChannelsMap()
            }
        }

    /**
     * Smoothly saves a single on-demand match's broadcasters without altering any other saved entry.
     */
    suspend fun upsertSingleEntry(
        entry: SavedTvGuideEntry,
        todayIso: String,
        nowEpochMs: Long = clock.millis()
    ): Map<String, List<String>> = withContext(Dispatchers.IO) {
        if (entry.channels.isEmpty()) return@withContext currentDb.toChannelsMap()
        storeMutex.withLock {
            val nextEntries = LinkedHashMap(currentDb.entriesByEventId)
            val existing = nextEntries[entry.eventId]
            val mergedChannels = ((existing?.channels.orEmpty()) + entry.channels).distinct()
            if (existing == null || mergedChannels != existing.channels) {
                nextEntries[entry.eventId] = entry.copy(
                    channels = mergedChannels,
                    updatedAtEpochMs = nowEpochMs
                )
                currentDb = currentDb.copy(
                    savedDateIso = currentDb.savedDateIso.ifBlank { todayIso },
                    lastFetchedEpochMs = if (currentDb.lastFetchedEpochMs == 0L) nowEpochMs else currentDb.lastFetchedEpochMs,
                    lastUpdatedEpochMs = nowEpochMs,
                    entriesByEventId = nextEntries
                )
                writeToDiskLocked(currentDb)
                publishUiStateLocked(status = _uiState.value.status)
            }
            currentDb.toChannelsMap()
        }
    }

    fun dismissBanner() {
        _uiState.value = _uiState.value.copy(isBannerDismissed = true)
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            pendingPatch = null
            currentDb = SavedTvGuideDatabase()
            loadedFromDisk = true
            runCatching { if (storeFile.exists()) storeFile.delete() }
            publishUiStateLocked(status = TvGuideUpdateStatus.IDLE)
        }
    }

    private fun publishUiStateLocked(
        status: TvGuideUpdateStatus,
        diff: TvGuideDiffSummary? = pendingPatch?.diff,
        isBannerDismissed: Boolean = _uiState.value.isBannerDismissed,
        errorMessage: String? = null
    ) {
        val uniqueChannels = currentDb.entriesByEventId.values
            .flatMap { it.channels }
            .map { it.lowercase(Locale.US) }
            .toSet()
            .size
        _uiState.value = TvGuideUpdateUiState(
            status = status,
            savedDateIso = currentDb.savedDateIso,
            savedMatchCount = currentDb.entriesByEventId.size,
            savedChannelCount = uniqueChannels,
            lastCheckedEpochMs = currentDb.lastCheckedEpochMs,
            lastUpdatedEpochMs = currentDb.lastUpdatedEpochMs,
            diff = diff,
            isBannerDismissed = isBannerDismissed,
            errorMessage = errorMessage
        )
    }

    private fun writeToDiskLocked(db: SavedTvGuideDatabase) {
        runCatching {
            val encoded = json.encodeToString(db)
            val tmp = File(context.filesDir, "$STORE_FILENAME.tmp")
            tmp.writeText(encoded)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(encoded)
                tmp.delete()
            }
        }
    }

    companion object {
        const val SCHEMA_VERSION = 1
        private const val STORE_FILENAME = "livesoccertv_tv_guide_store.json"
        const val DAILY_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private const val MATCH_EXPIRY_AFTER_KICKOFF_MS = 6L * 60L * 60L * 1000L
        private const val ENTRY_MAX_RETENTION_MS = 36L * 60L * 60L * 1000L

        fun SavedTvGuideDatabase.toChannelsMap(): Map<String, List<String>> =
            entriesByEventId.mapValues { it.value.channels }

        fun shouldAutoSyncToday(
            db: SavedTvGuideDatabase,
            todayIso: String,
            nowEpochMs: Long
        ): Boolean {
            if (db.entriesByEventId.isEmpty()) return true
            if (db.savedDateIso != todayIso) return true
            if (db.lastCheckedEpochMs <= 0L) return true
            return (nowEpochMs - db.lastCheckedEpochMs) >= DAILY_CHECK_INTERVAL_MS
        }

        fun buildEntriesFromEvents(
            coverageByEventId: Map<String, List<String>>,
            events: List<SportEvent>,
            zone: ZoneId,
            nowEpochMs: Long
        ): Map<String, SavedTvGuideEntry> {
            if (coverageByEventId.isEmpty()) return emptyMap()
            val eventsById = events.associateBy { it.id }
            val out = LinkedHashMap<String, SavedTvGuideEntry>(coverageByEventId.size)
            for ((eventId, rawChannels) in coverageByEventId) {
                val channels = rawChannels.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                if (channels.isEmpty()) continue
                val ev = eventsById[eventId]
                val matchDateIso = ev?.startTimeUtc?.atZone(zone)?.toLocalDate()?.toString().orEmpty()
                out[eventId] = SavedTvGuideEntry(
                    eventId = eventId,
                    matchDateIso = matchDateIso,
                    homeTeam = ev?.homeTeam?.name.orEmpty(),
                    awayTeam = ev?.awayTeam?.name.orEmpty(),
                    startTimeEpochMs = ev?.startTimeUtc?.toEpochMilli() ?: 0L,
                    channels = channels,
                    updatedAtEpochMs = nowEpochMs
                )
            }
            return out
        }

        /**
         * Computes a non-destructive incremental diff:
         * - Removes only expired/old matches that are no longer active today.
         * - Keeps active existing matches untouched if absent from a partial website fetch.
         * - Updates existing active matches in place when LiveSoccerTV adds or removes channels.
         * - Adds newly discovered matches and broadcasters from LiveSoccerTV.
         */
        fun computeIncrementalPatch(
            currentDb: SavedTvGuideDatabase,
            incomingByEventId: Map<String, SavedTvGuideEntry>,
            activeEventIds: Set<String>,
            todayIso: String,
            nowEpochMs: Long
        ): PendingTvGuidePatch {
            val upserts = LinkedHashMap<String, SavedTvGuideEntry>()
            val removedEventIds = LinkedHashSet<String>()
            var addedMatches = 0
            var updatedMatches = 0
            var addedChannels = 0
            var removedChannels = 0

            for ((eventId, curEntry) in currentDb.entriesByEventId) {
                val incoming = incomingByEventId[eventId]
                if (incoming != null && incoming.channels.isNotEmpty()) {
                    val curNorm = curEntry.channels.map { it.trim().lowercase(Locale.US) }.toSet()
                    val incNorm = incoming.channels.map { it.trim().lowercase(Locale.US) }.toSet()
                    if (curNorm != incNorm) {
                        val added = (incNorm - curNorm).size
                        val removed = (curNorm - incNorm).size
                        addedChannels += added
                        removedChannels += removed
                        updatedMatches += 1
                        upserts[eventId] = incoming.copy(updatedAtEpochMs = nowEpochMs)
                    }
                    continue
                }

                // Do not remove active today matches even if a partial fetch omitted them.
                if (eventId !in activeEventIds && isExpiredEntry(curEntry, todayIso, nowEpochMs)) {
                    removedEventIds.add(eventId)
                }
            }

            for ((eventId, incoming) in incomingByEventId) {
                if (eventId in currentDb.entriesByEventId) continue
                if (incoming.channels.isEmpty()) continue
                addedMatches += 1
                addedChannels += incoming.channels.size
                upserts[eventId] = incoming.copy(updatedAtEpochMs = nowEpochMs)
            }

            val diff = TvGuideDiffSummary(
                addedMatches = addedMatches,
                updatedMatches = updatedMatches,
                removedMatches = removedEventIds.size,
                addedChannels = addedChannels,
                removedChannels = removedChannels
            )
            return PendingTvGuidePatch(
                diff = diff,
                targetDateIso = todayIso,
                checkedAtEpochMs = nowEpochMs,
                upserts = upserts,
                removedEventIds = removedEventIds
            )
        }

        fun applyIncrementalPatch(
            currentDb: SavedTvGuideDatabase,
            patch: PendingTvGuidePatch,
            nowEpochMs: Long
        ): SavedTvGuideDatabase {
            val nextEntries = LinkedHashMap(currentDb.entriesByEventId)
            patch.removedEventIds.forEach { nextEntries.remove(it) }
            for ((eventId, entry) in patch.upserts) {
                nextEntries[eventId] = entry
            }
            return currentDb.copy(
                savedDateIso = patch.targetDateIso,
                lastFetchedEpochMs = nowEpochMs,
                lastCheckedEpochMs = nowEpochMs,
                lastUpdatedEpochMs = nowEpochMs,
                entriesByEventId = nextEntries
            )
        }

        private fun isExpiredEntry(
            entry: SavedTvGuideEntry,
            todayIso: String,
            nowEpochMs: Long
        ): Boolean {
            if (entry.startTimeEpochMs > 0L) {
                return nowEpochMs > (entry.startTimeEpochMs + MATCH_EXPIRY_AFTER_KICKOFF_MS)
            }
            if (entry.matchDateIso.isNotBlank() && todayIso.isNotBlank()) {
                return entry.matchDateIso < todayIso
            }
            return (nowEpochMs - entry.updatedAtEpochMs) > MATCH_EXPIRY_AFTER_KICKOFF_MS
        }

        private fun isBeyondHardRetention(entry: SavedTvGuideEntry, nowEpochMs: Long): Boolean {
            val refMs = maxOf(entry.startTimeEpochMs, entry.updatedAtEpochMs)
            return refMs > 0L && (nowEpochMs - refMs) > ENTRY_MAX_RETENTION_MS
        }
    }
}
