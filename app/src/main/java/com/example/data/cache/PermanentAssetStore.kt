package com.example.data.cache

import android.content.Context
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.sports.SportEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Permanent on-device icon request builder & disk-aware prefetcher.
 * Backed by Coil's persistent DiskCache located inside `filesDir/permanent_icon_vault`
 * (immune to Android OS temporary cache eviction, with `respectCacheHeaders(false)`).
 *
 * Once a TV channel icon, team crest, league badge, or player photo is downloaded once,
 * it is saved permanently on disk and retrieved locally without re-downloading.
 */
object PermanentIconRequests {

    private val VOLATILE_QUERY_KEYS = setOf(
        "_",
        "cb",
        "nocache",
        "t",
        "ts",
        "timestamp",
        "rand",
        "random"
    )

    /**
     * Produces a stable cache key for an icon URL by trimming whitespace and stripping
     * transient cache-busting / tracking query parameters while keeping meaningful params
     * (such as width/height/token/id).
     */
    fun normalizeIconCacheKey(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        val qIdx = trimmed.indexOf('?')
        if (qIdx < 0) return trimmed

        return runCatching {
            val uri = URI(trimmed)
            val rawQuery = uri.rawQuery ?: return@runCatching trimmed
            val kept = rawQuery.split('&')
                .filter { it.isNotBlank() }
                .filterNot { part ->
                    val key = part.substringBefore('=').lowercase(Locale.US)
                    key in VOLATILE_QUERY_KEYS || key.startsWith("utm_")
                }
            val base = trimmed.substring(0, qIdx)
            if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
        }.getOrDefault(trimmed)
    }

    fun buildPermanentIconRequest(
        context: Context,
        url: String,
        sizePx: Int,
        crossfade: Boolean = false
    ): ImageRequest {
        val key = normalizeIconCacheKey(url)
        return ImageRequest.Builder(context)
            .data(url.trim())
            .diskCacheKey(key)
            .memoryCacheKey("${key}_$sizePx")
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(crossfade)
            .size(sizePx)
            .build()
    }

    /**
     * Enqueues only icons that are NOT already saved in the permanent disk vault,
     * avoiding redundant network work while guaranteeing smooth zero-pop-in scrolling.
     */
    suspend fun prefetchPermanentIcons(
        context: Context,
        urls: Collection<String>,
        sizePx: Int,
        maxToEnqueue: Int = 28
    ) = withContext(Dispatchers.IO) {
        if (urls.isEmpty()) return@withContext
        val appContext = context.applicationContext
        val loader = appContext.imageLoader
        val diskCache = loader.diskCache
        var enqueued = 0

        for (rawUrl in urls) {
            if (enqueued >= maxToEnqueue) break
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) continue
            val key = normalizeIconCacheKey(trimmed)
            val alreadySavedOnDisk = runCatching {
                diskCache?.openSnapshot(key)?.use { true } == true
            }.getOrDefault(false)
            if (alreadySavedOnDisk) continue

            loader.enqueue(
                buildPermanentIconRequest(
                    context = appContext,
                    url = trimmed,
                    sizePx = sizePx,
                    crossfade = false
                )
            )
            enqueued++
        }
    }
}

@Serializable
data class SavedCompetitionMeta(
    val competitionName: String,
    val leagueSlug: String? = null
)

@Serializable
data class PermanentSportsRegistrySnapshot(
    val schemaVersion: Int = 1,
    val teamLogosById: Map<String, String> = emptyMap(),
    val teamLogosByNormName: Map<String, String> = emptyMap(),
    val competitionByEventId: Map<String, SavedCompetitionMeta> = emptyMap()
)

/**
 * Permanent local registry in `filesDir/permanent_sports_registry.json` that remembers
 * stable team crest URLs and resolved competition identities across app restarts.
 * Even when lightweight live polls omit a team crest URL or return a generic competition
 * label, SportSky immediately restores the permanent team icon and league metadata locally.
 */
class PermanentSportsRegistry(
    private val storageFile: File
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val loaded = AtomicBoolean(false)
    private val dirty = AtomicBoolean(false)

    private val teamLogosById = ConcurrentHashMap<String, String>()
    private val teamLogosByNormName = ConcurrentHashMap<String, String>()
    private val competitionByEventId = ConcurrentHashMap<String, SavedCompetitionMeta>()

    @Volatile
    private var lastPersistMs: Long = 0L

    constructor(context: Context) : this(File(context.applicationContext.filesDir, REGISTRY_FILENAME))

    fun loadIfNeeded() {
        if (!loaded.compareAndSet(false, true)) return
        if (!storageFile.exists()) return
        runCatching {
            val decoded = json.decodeFromString<PermanentSportsRegistrySnapshot>(storageFile.readText())
            teamLogosById.putAll(decoded.teamLogosById)
            teamLogosByNormName.putAll(decoded.teamLogosByNormName)
            competitionByEventId.putAll(decoded.competitionByEventId)
        }
    }

    fun recordEvents(events: List<SportEvent>) {
        loadIfNeeded()
        for (ev in events) {
            if (!isGenericCompetition(ev.competitionName, ev.leagueSlug)) {
                val meta = SavedCompetitionMeta(ev.competitionName.trim(), ev.leagueSlug?.trim()?.ifBlank { null })
                val prev = competitionByEventId.put(ev.id, meta)
                if (prev != meta) {
                    dirty.set(true)
                }
            }
            ev.homeTeam?.let { recordTeam(it.id, it.name, it.shortName, it.logoUrl) }
            ev.awayTeam?.let { recordTeam(it.id, it.name, it.shortName, it.logoUrl) }
        }
    }

    private fun recordTeam(id: String, name: String, shortName: String, logoUrl: String?) {
        val cleanLogo = logoUrl?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) } ?: return
        val cleanId = id.trim()
        if (cleanId.isNotEmpty() && teamLogosById.put(cleanId, cleanLogo) != cleanLogo) {
            dirty.set(true)
        }
        val normName = normalizeTeamKey(name)
        if (normName.isNotEmpty() && teamLogosByNormName.put(normName, cleanLogo) != cleanLogo) {
            dirty.set(true)
        }
        val normShort = normalizeTeamKey(shortName)
        if (normShort.length >= 4 && teamLogosByNormName.putIfAbsent(normShort, cleanLogo) == null) {
            dirty.set(true)
        }
    }

    fun lookupTeamLogo(teamId: String?, teamName: String?, shortName: String? = null): String? {
        loadIfNeeded()
        val cleanId = teamId?.trim().orEmpty()
        if (cleanId.isNotEmpty()) {
            teamLogosById[cleanId]?.let { return it }
        }
        val normName = normalizeTeamKey(teamName.orEmpty())
        if (normName.isNotEmpty()) {
            teamLogosByNormName[normName]?.let { return it }
        }
        val normShort = normalizeTeamKey(shortName.orEmpty())
        if (normShort.length >= 4) {
            teamLogosByNormName[normShort]?.let { return it }
        }
        return null
    }

    fun lookupCompetition(eventId: String): SavedCompetitionMeta? {
        loadIfNeeded()
        return competitionByEventId[eventId]
    }

    fun enrichEvent(event: SportEvent): SportEvent {
        loadIfNeeded()
        var updated = event
        if (isGenericCompetition(updated.competitionName, updated.leagueSlug)) {
            competitionByEventId[updated.id]?.let { saved ->
                updated = updated.copy(
                    competitionName = saved.competitionName,
                    leagueSlug = saved.leagueSlug ?: updated.leagueSlug
                )
            }
        }
        val home = updated.homeTeam
        if (home != null && home.logoUrl.isNullOrBlank()) {
            lookupTeamLogo(home.id, home.name, home.shortName)?.let { savedLogo ->
                updated = updated.copy(homeTeam = home.copy(logoUrl = savedLogo))
            }
        }
        val away = updated.awayTeam
        if (away != null && away.logoUrl.isNullOrBlank()) {
            lookupTeamLogo(away.id, away.name, away.shortName)?.let { savedLogo ->
                updated = updated.copy(awayTeam = away.copy(logoUrl = savedLogo))
            }
        }
        return updated
    }

    suspend fun persistIfDirty(force: Boolean = false, nowMs: Long = System.currentTimeMillis()) {
        if (!dirty.get()) return
        if (!force && (nowMs - lastPersistMs) < PERSIST_THROTTLE_MS) return
        if (!dirty.compareAndSet(true, false)) return
        lastPersistMs = nowMs

        val boundedCompetitions = if (competitionByEventId.size > MAX_COMPETITION_ENTRIES) {
            competitionByEventId.entries.toList().takeLast(MAX_COMPETITION_ENTRIES).associate { it.key to it.value }
        } else {
            HashMap(competitionByEventId)
        }
        val boundedLogosById = if (teamLogosById.size > MAX_TEAM_LOGO_ENTRIES) {
            teamLogosById.entries.toList().takeLast(MAX_TEAM_LOGO_ENTRIES).associate { it.key to it.value }
        } else {
            HashMap(teamLogosById)
        }
        val boundedLogosByName = if (teamLogosByNormName.size > MAX_TEAM_LOGO_ENTRIES) {
            teamLogosByNormName.entries.toList().takeLast(MAX_TEAM_LOGO_ENTRIES).associate { it.key to it.value }
        } else {
            HashMap(teamLogosByNormName)
        }

        val payload = PermanentSportsRegistrySnapshot(
            teamLogosById = boundedLogosById,
            teamLogosByNormName = boundedLogosByName,
            competitionByEventId = boundedCompetitions
        )

        withContext(Dispatchers.IO) {
            runCatching {
                storageFile.parentFile?.mkdirs()
                val encoded = json.encodeToString(payload)
                val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
                tmp.writeText(encoded)
                if (!tmp.renameTo(storageFile)) {
                    storageFile.writeText(encoded)
                    tmp.delete()
                }
            }
        }
    }

    companion object {
        private const val REGISTRY_FILENAME = "permanent_sports_registry.json"
        private const val PERSIST_THROTTLE_MS = 20_000L
        private const val MAX_TEAM_LOGO_ENTRIES = 2_500
        private const val MAX_COMPETITION_ENTRIES = 1_200

        internal fun normalizeTeamKey(raw: String): String {
            return raw.trim()
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
        }

        private fun isGenericCompetition(competitionName: String, leagueSlug: String?): Boolean {
            val normName = competitionName.trim()
            val normSlug = leagueSlug?.trim()?.lowercase(Locale.US).orEmpty()
            return normName.isBlank() ||
                normName.equals("International Football", ignoreCase = true) ||
                normName.equals("Football", ignoreCase = true) ||
                normName.equals("All Soccer", ignoreCase = true) ||
                (normSlug == "all" && normName.equals("International Football", ignoreCase = true))
        }
    }
}
