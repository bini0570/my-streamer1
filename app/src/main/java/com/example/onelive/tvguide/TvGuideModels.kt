package com.example.onelive.tvguide

import java.util.Locale

enum class TvGuideSource(val displayName: String, val url: String, val region: String) {
    LIVE_SOCCER_TV("LiveSoccerTV", "https://www.livesoccertv.com/schedules/", "Global"),
    LIVE_ON_SAT("LiveOnSat", "https://liveonsat.com/2day.php", "Satellite & MENA"),
    LIVE_FOOTBALL_ON_TV("Live-FootballOnTV", "https://www.live-footballontv.com/", "UK & Ireland"),
    FUTBOL_EN_LA_TV("FutbolEnLaTV", "https://www.futbolenlatv.es/", "Spain & Latin"),
    FUSSBALLGUCKEN("Fussballgucken", "https://www.fussballgucken.info/", "Germany & Austria"),
    TV_MATCHEN("TVMatchen", "https://www.tvmatchen.nu/fotboll", "Nordics")
}

data class ScrapedMatchChannels(
    val matchKey: String,
    val homeTeam: String,
    val awayTeam: String,
    val channels: List<String>,
    val source: TvGuideSource
)

data class SavedGuideEntry(
    val matchKey: String,
    val homeTeam: String,
    val awayTeam: String,
    val channels: List<String>,
    val sources: List<String>
)

data class TvGuideDiff(
    val addedMatches: Int = 0,
    val updatedMatches: Int = 0,
    val totalChannels: Int = 0
) {
    val hasChanges: Boolean get() = addedMatches > 0 || updatedMatches > 0
}

data class TvGuideUiState(
    val savedMatchCount: Int = 0,
    val savedChannelCount: Int = 0,
    val lastSyncedEpochMs: Long = 0L,
    val activeSourceCount: Int = 0,
    val isSyncing: Boolean = false,
    val pendingDiff: TvGuideDiff? = null,
    val statusMessage: String? = null
)

object TeamNameNormalizer {
    private val noiseWords = setOf(
        "fc", "cf", "sc", "ac", "afc", "rc", "cd", "ud", "sd", "fk", "sk",
        "bk", "if", "nk", "as", "ss", "sv", "tsg", "vfl", "vfb", "rb", "ssc",
        "club", "de", "la", "el", "al"
    )

    fun normalize(raw: String): String {
        val cleaned = raw.lowercase(Locale.US)
            .replace("&amp;", " ")
            .replace("ü", "u").replace("ä", "a").replace("ö", "o")
            .replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o").replace("ú", "u")
            .replace("ñ", "n").replace("ç", "c").replace("ø", "o").replace("å", "a")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .trim()
        val tokens = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() && it !in noiseWords }
        return if (tokens.isNotEmpty()) tokens.joinToString(" ") else cleaned
    }

    fun matchKey(home: String, away: String): String {
        val h = normalize(home)
        val a = normalize(away)
        return "$h||$a"
    }

    fun splitVersusTitle(title: String): Pair<String, String>? {
        val clean = decodeHtml(title).trim()
        val separators = listOf(" vs. ", " vs ", " v ", " - ", " – ")
        for (sep in separators) {
            val idx = clean.indexOf(sep, ignoreCase = true)
            if (idx > 1 && idx + sep.length < clean.length - 1) {
                val h = clean.substring(0, idx).trim()
                val a = clean.substring(idx + sep.length).trim()
                if (h.length >= 2 && a.length >= 2) return h to a
            }
        }
        return null
    }

    fun decodeHtml(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&#x27;", "'")
            .replace("&apos;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace("&ndash;", "-")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
