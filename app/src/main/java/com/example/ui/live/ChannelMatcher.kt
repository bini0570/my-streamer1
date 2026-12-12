package com.example.ui.live

import com.example.data.epg.EpgIndex
import com.example.data.local.entities.ChannelEntity
import com.example.data.sports.EventStatus
import com.example.data.sports.PrecomputedMatchResolution
import com.example.data.sports.SportEvent
import com.example.data.sports.TeamInfo
import java.text.Normalizer

object ChannelMatcher {

    // Known ESPN & LiveSoccerTV broadcast names/abbreviations -> normalized phrase aliases
    private val aliasMap: Map<String, List<String>> = mapOf(
        // US / Americas
        "fs1" to listOf("fs1", "fox sports 1", "fox sport 1"),
        "fox sports 1" to listOf("fox sports 1", "fox sport 1", "fs1"),
        "fs2" to listOf("fs2", "fox sports 2", "fox sport 2"),
        "fox sports 2" to listOf("fox sports 2", "fox sport 2", "fs2"),
        "fox deportes" to listOf("fox deportes"),
        "espn 1" to listOf("espn 1", "espn"),
        "espn 2" to listOf("espn 2", "espn2"),
        "espn 3" to listOf("espn 3", "espn3"),
        "espn 4" to listOf("espn 4", "espn4"),
        "espnu" to listOf("espnu", "espn u"),
        "espnews" to listOf("espnews", "espn news"),
        "espn deportes" to listOf("espn deportes"),
        "espn plus" to listOf("espn plus"),
        "accn" to listOf("acc network", "acc digital network"),
        "acc network" to listOf("acc network", "acc digital network"),
        "accnx" to listOf("acc network", "acc digital network"),
        "secn" to listOf("sec network"),
        "btn" to listOf("big ten network"),
        "cbssn" to listOf("cbs sports network"),
        "cbs sports golazo" to listOf("cbs sports golazo", "golazo network"),
        "golazo" to listOf("golazo network", "cbs sports golazo"),
        "nbcsn" to listOf("nbc sports", "nbc sport"),
        "usa net" to listOf("usa network"),
        "usa network" to listOf("usa network"),
        "tudn" to listOf("tudn"),
        "telemundo" to listOf("telemundo"),
        "univision" to listOf("univision"),
        "tyc sports" to listOf("tyc sports"),
        "sportv" to listOf("sportv"),
        "tsn 1" to listOf("tsn 1", "tsn sports 1"),
        "tsn 2" to listOf("tsn 2", "tsn sports 2"),
        "tsn 3" to listOf("tsn 3", "tsn sports 3"),
        "tsn 4" to listOf("tsn 4", "tsn sports 4"),
        "tsn 5" to listOf("tsn 5", "tsn sports 5"),
        "sportsnet one" to listOf("sportsnet one", "sn one"),
        "sportsnet world" to listOf("sportsnet world", "sn world"),
        "abc" to listOf("abc"),
        "cbs" to listOf("cbs"),
        "nbc" to listOf("nbc"),
        "fox" to listOf("fox"),
        "paramount plus" to listOf("paramount plus"),
        "peacock" to listOf("peacock"),
        "prime video" to listOf("prime video", "amazon prime"),
        "apple tv plus" to listOf("apple tv"),
        "apple tv" to listOf("apple tv"),

        // UK / Ireland
        "sky sports" to listOf("sky sports", "sky sport"),
        "sky sports premier league" to listOf("sky sports premier league", "sky sport premier league"),
        "sky sports main event" to listOf("sky sports main event", "sky sport main event"),
        "sky sports football" to listOf("sky sports football", "sky sport football"),
        "sky sports arena" to listOf("sky sports arena", "sky sport arena"),
        "sky sports action" to listOf("sky sports action", "sky sport action"),
        "sky sports mix" to listOf("sky sports mix", "sky sport mix"),
        "tnt" to listOf("tnt sports", "tnt"),
        "tnt sports" to listOf("tnt sports", "bt sport"),
        "tnt sports 1" to listOf("tnt sports 1", "tnt sport 1", "bt sport 1"),
        "tnt sports 2" to listOf("tnt sports 2", "tnt sport 2", "bt sport 2"),
        "tnt sports 3" to listOf("tnt sports 3", "tnt sport 3", "bt sport 3"),
        "tnt sports 4" to listOf("tnt sports 4", "tnt sport 4", "bt sport 4"),
        "tnt sports ultimate" to listOf("tnt sports ultimate", "bt sport ultimate"),
        "bt sport 1" to listOf("bt sport 1", "tnt sports 1"),
        "bt sport 2" to listOf("bt sport 2", "tnt sports 2"),
        "bt sport 3" to listOf("bt sport 3", "tnt sports 3"),
        "premier sports 1" to listOf("premier sports 1", "premier sport 1"),
        "premier sports 2" to listOf("premier sports 2", "premier sport 2"),
        "bbc one" to listOf("bbc one", "bbc 1"),
        "bbc two" to listOf("bbc two", "bbc 2"),
        "itv 1" to listOf("itv 1", "itv1"),
        "itv 4" to listOf("itv 4", "itv4"),
        "channel 4" to listOf("channel 4"),

        // MENA / Global beIN & SSC / AD Sports / Alkass
        "bein" to listOf("bein sports", "bein sport"),
        "bein sports" to listOf("bein sports", "bein sport"),
        "bein sports 1" to listOf("bein sports 1", "bein sport 1", "bein sports english 1", "bein sports premium 1"),
        "bein sports 2" to listOf("bein sports 2", "bein sport 2", "bein sports english 2", "bein sports premium 2"),
        "bein sports 3" to listOf("bein sports 3", "bein sport 3", "bein sports english 3", "bein sports premium 3"),
        "bein sports 4" to listOf("bein sports 4", "bein sport 4"),
        "bein sports 5" to listOf("bein sports 5", "bein sport 5"),
        "bein sports 6" to listOf("bein sports 6", "bein sport 6"),
        "bein sports 7" to listOf("bein sports 7", "bein sport 7"),
        "bein sports 8" to listOf("bein sports 8", "bein sport 8"),
        "bein sports 9" to listOf("bein sports 9", "bein sport 9"),
        "bein sports english 1" to listOf("bein sports english 1", "bein sports 1 english", "bein sports 1"),
        "bein sports english 2" to listOf("bein sports english 2", "bein sports 2 english", "bein sports 2"),
        "bein sports en espanol" to listOf("bein sports xtra en espanol", "bein sports en espanol"),
        "bein sports xtra" to listOf("bein sports xtra", "bein sport xtra"),
        "bein sports max 4" to listOf("bein sports max 4", "bein max 4"),
        "ssc 1" to listOf("ssc 1", "ssc sports 1", "ssc sport 1"),
        "ssc 2" to listOf("ssc 2", "ssc sports 2", "ssc sport 2"),
        "ssc 3" to listOf("ssc 3", "ssc sports 3", "ssc sport 3"),
        "ssc extra 1" to listOf("ssc extra 1"),
        "ssc extra 2" to listOf("ssc extra 2"),
        "abu dhabi sports 1" to listOf("abu dhabi sports 1", "ad sports 1", "ad sport 1"),
        "abu dhabi sports 2" to listOf("abu dhabi sports 2", "ad sports 2", "ad sport 2"),
        "ad sports 1" to listOf("ad sports 1", "abu dhabi sports 1"),
        "ad sports 2" to listOf("ad sports 2", "abu dhabi sports 2"),
        "alkass one" to listOf("alkass one", "alkass 1", "al kass 1"),
        "alkass two" to listOf("alkass two", "alkass 2", "al kass 2"),
        "dubai sports 1" to listOf("dubai sports 1", "dubai sport 1"),
        "dubai sports 2" to listOf("dubai sports 2", "dubai sport 2"),

        // Africa (SuperSport / Canal+ Afrique)
        "supersport premier league" to listOf("supersport premier league", "super sport premier league", "ss premier league"),
        "supersport football" to listOf("supersport football", "super sport football", "ss football"),
        "supersport laliga" to listOf("supersport laliga", "supersport la liga", "ss laliga"),
        "supersport grandstand" to listOf("supersport grandstand", "ss grandstand"),
        "supersport variety 1" to listOf("supersport variety 1", "ss variety 1"),
        "supersport variety 2" to listOf("supersport variety 2", "ss variety 2"),
        "supersport variety 3" to listOf("supersport variety 3", "ss variety 3"),
        "supersport variety 4" to listOf("supersport variety 4", "ss variety 4"),
        "supersport psl" to listOf("supersport psl", "ss psl"),
        "supersport maximo 1" to listOf("supersport maximo 1", "ss maximo 1"),

        // Continental Europe
        "dazn" to listOf("dazn"),
        "dazn 1" to listOf("dazn 1"),
        "dazn 2" to listOf("dazn 2"),
        "dazn 3" to listOf("dazn 3"),
        "dazn 4" to listOf("dazn 4"),
        "dazn laliga" to listOf("dazn laliga", "dazn la liga"),
        "movistar laliga" to listOf("movistar laliga", "movistar la liga", "m plus laliga", "m laliga"),
        "m plus laliga" to listOf("movistar laliga", "m plus laliga", "m laliga"),
        "movistar liga de campeones" to listOf("movistar liga de campeones", "m plus liga de campeones"),
        "m plus liga de campeones" to listOf("movistar liga de campeones", "m plus liga de campeones"),
        "laliga tv" to listOf("laliga tv", "la liga tv"),
        "canal plus foot" to listOf("canal plus foot", "canal foot"),
        "canal plus sport" to listOf("canal plus sport", "canal sport"),
        "canal plus sport 360" to listOf("canal plus sport 360", "canal sport 360"),
        "canal plus live 1" to listOf("canal plus live 1", "canal live 1"),
        "canal plus live 2" to listOf("canal plus live 2", "canal live 2"),
        "eurosport 1" to listOf("eurosport 1", "eurosport"),
        "eurosport 2" to listOf("eurosport 2"),
        "sky sport bundesliga 1" to listOf("sky sport bundesliga 1", "sky sports bundesliga 1"),
        "sky sport bundesliga 2" to listOf("sky sport bundesliga 2", "sky sports bundesliga 2"),
        "sky sport top event" to listOf("sky sport top event", "sky sports top event"),
        "sky sport uno" to listOf("sky sport uno"),
        "sky sport calcio" to listOf("sky sport calcio"),
        "arena sport 1" to listOf("arena sport 1", "arenasport 1"),
        "arena sport 2" to listOf("arena sport 2", "arenasport 2"),
        "arena sport 3" to listOf("arena sport 3", "arenasport 3"),
        "arena sport 4" to listOf("arena sport 4", "arenasport 4"),
        "arena sport 5" to listOf("arena sport 5", "arenasport 5"),
        "arena premium 1" to listOf("arena premium 1", "arena sport premium 1"),
        "arena premium 2" to listOf("arena premium 2", "arena sport premium 2"),
        "arena premium 3" to listOf("arena premium 3", "arena sport premium 3"),
        "sport klub 1" to listOf("sport klub 1", "sportklub 1"),
        "sport klub 2" to listOf("sport klub 2", "sportklub 2"),
        "sport klub 3" to listOf("sport klub 3", "sportklub 3"),
        "sport klub 4" to listOf("sport klub 4", "sportklub 4"),
        "sport klub 5" to listOf("sport klub 5", "sportklub 5"),
        "sportklub 1" to listOf("sportklub 1", "sport klub 1"),
        "sportklub 2" to listOf("sportklub 2", "sport klub 2"),
        "sportklub 3" to listOf("sportklub 3", "sport klub 3"),
        "sportklub 4" to listOf("sportklub 4", "sport klub 4"),
        "sportklub 5" to listOf("sportklub 5", "sport klub 5"),
        "sport tv 1" to listOf("sport tv 1", "sporttv 1"),
        "sport tv 2" to listOf("sport tv 2", "sporttv 2"),
        "sport tv 3" to listOf("sport tv 3", "sporttv 3"),
        "sport tv 4" to listOf("sport tv 4", "sporttv 4"),
        "sport tv 5" to listOf("sport tv 5", "sporttv 5"),
        "eleven sports 1" to listOf("eleven sports 1", "eleven sport 1"),
        "eleven sports 2" to listOf("eleven sports 2", "eleven sport 2"),
        "eleven sports 3" to listOf("eleven sports 3", "eleven sport 3"),
        "eleven sports 4" to listOf("eleven sports 4", "eleven sport 4"),
        "setanta sports 1" to listOf("setanta sports 1", "setanta sport 1", "setanta sports eurasia"),
        "setanta sports 2" to listOf("setanta sports 2", "setanta sport 2"),
        "ziggo sport" to listOf("ziggo sport", "ziggo sport select"),
        "ziggo sport voetbal" to listOf("ziggo sport voetbal"),
        "v sport premier league" to listOf("v sport premier league", "vsport premier league"),
        "v sport football" to listOf("v sport football", "vsport football"),
        "viaplay sports 1" to listOf("viaplay sports 1", "viaplay sport 1"),
        "viaplay sports 2" to listOf("viaplay sports 2", "viaplay sport 2"),
        "match tv" to listOf("match tv", "match hd tv"),
        "match football 1" to listOf("match football 1", "ntv futbol 1", "ntv plus football 1"),
        "match football 2" to listOf("match football 2", "ntv futbol 2", "ntv plus football 2"),
        "match football 3" to listOf("match football 3", "ntv futbol 3", "ntv plus football 3"),
        "nova sports 1" to listOf("nova sports 1", "nova sport 1"),
        "cosmote sport 1" to listOf("cosmote sport 1", "cosmote sports 1"),
        "digi sport 1" to listOf("digi sport 1", "digisport 1"),
        "digi sport 2" to listOf("digi sport 2", "digisport 2"),
        "digi sport 3" to listOf("digi sport 3", "digisport 3"),
        "digi sport 4" to listOf("digi sport 4", "digisport 4"),
        "prima sport 1" to listOf("prima sport 1"),
        "prima sport 2" to listOf("prima sport 2"),
        "prima sport 3" to listOf("prima sport 3"),
        "prima sport 4" to listOf("prima sport 4"),
        "max sport 1" to listOf("max sport 1"),
        "max sport 2" to listOf("max sport 2"),
        "max sport 3" to listOf("max sport 3"),
        "max sport 4" to listOf("max sport 4"),
        "spiler 1" to listOf("spiler 1"),
        "spiler 2" to listOf("spiler 2"),
        "belarus 5" to listOf("belarus 5"),
        "polsat sport 1" to listOf("polsat sport 1"),
        "s sport" to listOf("s sport", "s sport 1"),
        "s sport 2" to listOf("s sport 2"),
        "exxen" to listOf("exxen"),
        "trt spor" to listOf("trt spor", "trtspor"),
        "ht spor" to listOf("ht spor", "htspor", "htspor tv", "ht spor tv"),
        "htspor" to listOf("htspor", "ht spor", "htspor tv", "ht spor tv"),
        "bandsports" to listOf("bandsports", "band sports", "band sport"),
        "band sports" to listOf("band sports", "band sport", "bandsports"),
        "si solo calcio" to listOf("si solo calcio", "sportitalia solocalcio", "sportitalia solo calcio", "solocalcio", "solo calcio"),
        "sportitalia solocalcio" to listOf("sportitalia solocalcio", "sportitalia solo calcio", "si solo calcio", "solocalcio"),
        "sportdigital fussball" to listOf("sportdigital fussball", "sportdigital", "sport digital"),
        "sportdigital plus" to listOf("sportdigital plus", "sportdigital", "sport digital"),
        "thmanyah" to listOf("thmanyah", "thamanyah"),

        // Asia / Oceania
        "optus sport 1" to listOf("optus sport 1"),
        "optus sport 2" to listOf("optus sport 2"),
        "stan sport" to listOf("stan sport"),
        "star sports 1" to listOf("star sports 1", "star sport 1"),
        "star sports 2" to listOf("star sports 2", "star sport 2"),
        "star sports select 1" to listOf("star sports select 1", "star sport select 1"),
        "star sports select 2" to listOf("star sports select 2", "star sport select 2"),
        "sony ten 1" to listOf("sony ten 1", "sony sports ten 1"),
        "sony ten 2" to listOf("sony ten 2", "sony sports ten 2"),
        "sony ten 3" to listOf("sony ten 3", "sony sports ten 3"),
        "astro supersport 1" to listOf("astro supersport 1", "astro super sport 1"),
        "astro supersport 2" to listOf("astro supersport 2", "astro super sport 2"),
        "spotv" to listOf("spotv", "spo tv"),
        "spotv 1" to listOf("spotv 1", "spotv1", "spo tv 1"),
        "spotv 2" to listOf("spotv 2", "spotv2", "spo tv 2"),
        "spotv 2 asia" to listOf("spotv 2 asia", "spotv 2", "spotv2"),
        "hub premier 1" to listOf("hub premier 1"),
        "true premier football 1" to listOf("true premier football 1"),
        "true premier football 4" to listOf("true premier football 4", "true premier football hd 4")
    )

    private val clubAffixTokens = setOf(
        "fc", "cf", "sc", "ac", "afc", "cfc", "cd", "rc", "rcd", "sv", "as", "ss", "ssc",
        "fk", "nk", "sk", "bk", "ud", "sd", "rb", "vfl", "vfb", "tsv", "fsv", "bsc", "bv",
        "club", "deportivo", "calcio", "if", "ik", "ogc", "osc", "aj", "us", "ca", "ec"
    )

    private val combiningMarksRegex = Regex("""\p{InCombiningDiacriticalMarks}+""")

    private const val PRE_KICKOFF_TOLERANCE_MS = 45 * 60 * 1000L   // 45 min pre-show
    private const val POST_KICKOFF_TOLERANCE_MS = 165 * 60 * 1000L // 2h 45m match window

    /**
     * Strictly matches ONLY M3U channels from the user's currently active playlist:
     * 1. Priority 1: XMLTV / EPG programme guide match (channel's `tvg-id` has a programme
     *    overlapping the fixture kickoff window that names both teams).
     * 2. Priority 2: Official LiveSoccerTV international broadcast coverage + ESPN scheduled
     *    broadcast network name whole-word match against channels in [allChannels].
     *
     * Never invents or returns channels outside [allChannels].
     */
    internal data class PreparedProgramme(
        val startEpochMs: Long,
        val stopEpochMs: Long,
        val normTitle: String,
        val normCombined: String
    )

    internal data class PreparedChannel(
        val channel: ChannelEntity,
        val normName: String,
        val aiAliases: List<String>,
        val trailingNumbers: Set<String>,
        val hasEspnSubChannel: Boolean,
        val programmes: List<PreparedProgramme>
    )

    class PreparedChannelIndex internal constructor(
        internal val preparedAll: List<PreparedChannel>,
        internal val preparedWithEpg: List<PreparedChannel>,
        internal val channelById: Map<String, ChannelEntity>
    ) {
        val isEmpty: Boolean get() = preparedAll.isEmpty()

        companion object {
            val EMPTY = PreparedChannelIndex(emptyList(), emptyList(), emptyMap())
        }
    }

    /**
     * Pre-normalizes every channel name, AI broadcaster alias, trailing channel numbers,
     * and EPG programme index ONCE per playlist/EPG update instead of on every live poll.
     */
    fun buildIndex(
        allChannels: List<ChannelEntity>,
        epgIndex: EpgIndex = EpgIndex.EMPTY,
        aiChannelAliasesByNormName: Map<String, List<String>> = emptyMap()
    ): PreparedChannelIndex {
        if (allChannels.isEmpty()) return PreparedChannelIndex.EMPTY

        val hasEpg = epgIndex.totalProgrammes > 0
        val preparedProgCache = if (hasEpg) {
            HashMap<String, List<PreparedProgramme>>(epgIndex.programmesByChannelKey.size)
        } else {
            emptyMap()
        }

        fun getPreparedProgrammes(ch: ChannelEntity): List<PreparedProgramme> {
            if (!hasEpg) return emptyList()
            val raw = epgIndex.programmesForChannel(ch.tvgId, ch.tvgName)
            if (raw.isEmpty()) return emptyList()
            val cacheKey = "${ch.tvgId.orEmpty()}|${ch.tvgName.orEmpty()}"
            return (preparedProgCache as HashMap).getOrPut(cacheKey) {
                raw.map { prog ->
                    val normTitle = normalize(prog.title)
                    val normCombined = if (prog.description.isNullOrBlank()) {
                        normTitle
                    } else {
                        "$normTitle ${normalize(prog.description)}"
                    }
                    PreparedProgramme(
                        startEpochMs = prog.startEpochMs,
                        stopEpochMs = prog.stopEpochMs,
                        normTitle = normTitle,
                        normCombined = normCombined
                    )
                }
            }
        }

        val preparedAll = ArrayList<PreparedChannel>(allChannels.size)
        val preparedWithEpg = ArrayList<PreparedChannel>()
        for (ch in allChannels) {
            val normName = normalizeChannelName(ch.name)
            val progs = getPreparedProgrammes(ch)
            val rawAiAliases = aiChannelAliasesByNormName[normName].orEmpty()
            val normAiAliases = if (rawAiAliases.isEmpty()) {
                emptyList()
            } else {
                rawAiAliases.map { normalizeChannelName(it) }.filter { it.length >= 3 }.distinct()
            }
            val entry = PreparedChannel(
                channel = ch,
                normName = normName,
                aiAliases = normAiAliases,
                trailingNumbers = extractChannelNumbers(normName),
                hasEspnSubChannel = normName.contains("espn") && espnSubChannelRegex.containsMatchIn(normName),
                programmes = progs
            )
            preparedAll.add(entry)
            if (progs.isNotEmpty()) {
                preparedWithEpg.add(entry)
            }
        }
        val channelById = HashMap<String, ChannelEntity>(preparedAll.size)
        for (pc in preparedAll) {
            channelById[pc.channel.id] = pc.channel
        }
        return PreparedChannelIndex(
            preparedAll = preparedAll,
            preparedWithEpg = preparedWithEpg,
            channelById = channelById
        )
    }

    /**
     * Batch-matches [events] against a pre-built [index] and optional LiveSoccerTV
     * [extraBroadcastChannelsByEventId] + [preferredChannelUrls].
     */
    fun matchAllEventsWithIndex(
        events: List<SportEvent>,
        index: PreparedChannelIndex,
        extraBroadcastChannelsByEventId: Map<String, List<String>> = emptyMap(),
        maxResults: Int = 20,
        enableCompetitionFallback: Boolean = false,
        preferredChannelUrls: List<String> = emptyList(),
        precomputedCoverageByEventId: Map<String, PrecomputedMatchResolution> = emptyMap()
    ): Map<String, List<ChannelEntity>> {
        if (events.isEmpty() || index.isEmpty) return emptyMap()

        val preferredBoostByUrl = if (preferredChannelUrls.isEmpty()) {
            emptyMap()
        } else {
            val map = HashMap<String, Int>(preferredChannelUrls.size)
            preferredChannelUrls.forEachIndexed { idx, url ->
                map.putIfAbsent(url, (32 - idx).coerceAtLeast(12))
            }
            map
        }

        val nowMs = System.currentTimeMillis()
        val broadcastScoreCache = HashMap<Pair<List<String>, Int>, Map<String, Pair<ChannelEntity, Int>>>()
        val result = HashMap<String, List<ChannelEntity>>(events.size)
        for (event in events) {
            val extraBroadcasts = extraBroadcastChannelsByEventId[event.id].orEmpty()
            val precomputed = precomputedCoverageByEventId[event.id]
            val matches = findMatchingPrepared(
                event = event,
                extraBroadcasts = extraBroadcasts,
                precomputed = precomputed,
                preparedAll = index.preparedAll,
                preparedWithEpg = index.preparedWithEpg,
                channelById = index.channelById,
                nowMs = nowMs,
                maxResults = maxResults,
                enableCompetitionFallback = enableCompetitionFallback,
                preferredBoostByUrl = preferredBoostByUrl,
                broadcastScoreCache = broadcastScoreCache
            )
            if (matches.isNotEmpty()) {
                result[event.id] = matches
            }
        }
        return result
    }

    /**
     * Batch-matches a list of [events] against [allChannels], [epgIndex], and optional
     * LiveSoccerTV [extraBroadcastChannelsByEventId] + [aiChannelAliasesByNormName].
     * Safe to invoke on [kotlinx.coroutines.Dispatchers.Default].
     */
    fun matchAllEvents(
        events: List<SportEvent>,
        allChannels: List<ChannelEntity>,
        epgIndex: EpgIndex = EpgIndex.EMPTY,
        extraBroadcastChannelsByEventId: Map<String, List<String>> = emptyMap(),
        maxResults: Int = 20,
        aiChannelAliasesByNormName: Map<String, List<String>> = emptyMap(),
        enableCompetitionFallback: Boolean = false,
        preferredChannelUrls: List<String> = emptyList(),
        precomputedCoverageByEventId: Map<String, PrecomputedMatchResolution> = emptyMap()
    ): Map<String, List<ChannelEntity>> {
        if (events.isEmpty() || allChannels.isEmpty()) return emptyMap()
        val index = buildIndex(
            allChannels = allChannels,
            epgIndex = epgIndex,
            aiChannelAliasesByNormName = aiChannelAliasesByNormName
        )
        return matchAllEventsWithIndex(
            events = events,
            index = index,
            extraBroadcastChannelsByEventId = extraBroadcastChannelsByEventId,
            maxResults = maxResults,
            enableCompetitionFallback = enableCompetitionFallback,
            preferredChannelUrls = preferredChannelUrls,
            precomputedCoverageByEventId = precomputedCoverageByEventId
        )
    }

    fun findMatchingChannels(
        event: SportEvent,
        allChannels: List<ChannelEntity>,
        epgIndex: EpgIndex = EpgIndex.EMPTY,
        extraBroadcastChannels: List<String> = emptyList(),
        maxResults: Int = 20,
        aiChannelAliasesByNormName: Map<String, List<String>> = emptyMap(),
        enableCompetitionFallback: Boolean = false,
        preferredChannelUrls: List<String> = emptyList()
    ): List<ChannelEntity> {
        if (allChannels.isEmpty()) return emptyList()
        val extraMap = if (extraBroadcastChannels.isNotEmpty()) {
            mapOf(event.id to extraBroadcastChannels)
        } else {
            emptyMap()
        }
        return matchAllEvents(
            events = listOf(event),
            allChannels = allChannels,
            epgIndex = epgIndex,
            extraBroadcastChannelsByEventId = extraMap,
            maxResults = maxResults,
            aiChannelAliasesByNormName = aiChannelAliasesByNormName,
            enableCompetitionFallback = enableCompetitionFallback,
            preferredChannelUrls = preferredChannelUrls
        )[event.id].orEmpty()
    }

    private fun findMatchingPrepared(
        event: SportEvent,
        extraBroadcasts: List<String>,
        precomputed: PrecomputedMatchResolution?,
        preparedAll: List<PreparedChannel>,
        preparedWithEpg: List<PreparedChannel>,
        channelById: Map<String, ChannelEntity>,
        nowMs: Long,
        maxResults: Int,
        enableCompetitionFallback: Boolean,
        preferredBoostByUrl: Map<String, Int> = emptyMap(),
        broadcastScoreCache: MutableMap<Pair<List<String>, Int>, Map<String, Pair<ChannelEntity, Int>>>? = null
    ): List<ChannelEntity> {
        // Unlink TV completely for finished/cancelled matches
        if (event.status == EventStatus.FINISHED || event.status == EventStatus.CANCELLED) return emptyList()

        val scoreByChannelId = LinkedHashMap<String, Pair<ChannelEntity, Int>>()
        val homePhrases = if (event.homeTeam != null && event.awayTeam != null) buildTeamPhrases(event.homeTeam) else emptyList()
        val awayPhrases = if (event.homeTeam != null && event.awayTeam != null) buildTeamPhrases(event.awayTeam) else emptyList()

        // 1. XMLTV / EPG Guide matching (highest confidence: score 100+)
        if (preparedWithEpg.isNotEmpty() && homePhrases.isNotEmpty() && awayPhrases.isNotEmpty()) {
            val kickoffMs = event.startTimeUtc.toEpochMilli()
            val windowStart = kickoffMs - PRE_KICKOFF_TOLERANCE_MS
            val windowEnd = kickoffMs + POST_KICKOFF_TOLERANCE_MS

            for (pc in preparedWithEpg) {
                val bestEpgScore = scorePreparedProgrammes(
                    programmes = pc.programmes,
                    event = event,
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    nowMs = nowMs,
                    homePhrases = homePhrases,
                    awayPhrases = awayPhrases
                )
                if (bestEpgScore > 0) {
                    val finalScore = bestEpgScore + if (!pc.channel.isOffline) 2 else 0
                    scoreByChannelId[pc.channel.id] = pc.channel to finalScore
                }
            }
        }

        // 1b. Direct M3U PPV/Event channel name matching (e.g. "Live: Arsenal vs Chelsea")
        if (homePhrases.isNotEmpty() && awayPhrases.isNotEmpty()) {
            for (pc in preparedAll) {
                val chNorm = pc.normName
                if (chNorm.length < 7) continue
                if (matchesAnyPhrase(chNorm, homePhrases) && matchesAnyPhrase(chNorm, awayPhrases)) {
                    val eventScore = 95 + if (!pc.channel.isOffline) 2 else 0
                    val existing = scoreByChannelId[pc.channel.id]
                    if (existing == null || eventScore > existing.second) {
                        scoreByChannelId[pc.channel.id] = pc.channel to eventScore
                    }
                }
            }
        }

        // 2a. Precomputed channel IDs fast-path when active playlist SHA matches
        //     Every ID is still verified against channelById so deleted/missing channels are never shown.
        if (precomputed != null && precomputed.trustMatchedIds && precomputed.matchedChannelIds.isNotEmpty()) {
            var verifiedCount = 0
            precomputed.matchedChannelIds.forEachIndexed { idx, channelId ->
                val ch = channelById[channelId] ?: return@forEachIndexed
                val base = (44 - idx.coerceAtMost(20)) + if (!ch.isOffline) 2 else 0
                val existing = scoreByChannelId[ch.id]
                if (existing == null || base > existing.second) {
                    scoreByChannelId[ch.id] = ch to base
                }
                verifiedCount++
            }
            if (verifiedCount > 0 && extraBroadcasts.isEmpty()) {
                return rankMatchedChannels(
                    entries = scoreByChannelId.values,
                    preferredBoostByUrl = preferredBoostByUrl,
                    limit = maxResults
                )
            }
        }

        // 2b. LiveSoccerTV + Precomputed + ESPN scheduled broadcast network matching (score 15..55)
        val combinedBroadcasts = buildList {
            addAll(event.broadcastChannels)
            if (precomputed != null && precomputed.broadcastChannels.isNotEmpty()) {
                addAll(precomputed.broadcastChannels)
            }
            if (extraBroadcasts.isNotEmpty()) {
                addAll(extraBroadcasts)
            }
        }.distinct()

        if (combinedBroadcasts.isNotEmpty()) {
            scoreBroadcastListCached(
                rawBroadcasts = combinedBroadcasts,
                preparedAll = preparedAll,
                scoreByChannelId = scoreByChannelId,
                scoreOffset = 0,
                cache = broadcastScoreCache
            )
        }

        // 4. Official Competition Broadcaster Rights Fallback (instant local Watch availability
        //    before slow network TV lookups complete or when external TV sites are blocked)
        if (scoreByChannelId.isEmpty() && enableCompetitionFallback) {
            val fallbackBroadcasters = resolveCompetitionFallbackBroadcasters(event)
            if (fallbackBroadcasters.isNotEmpty()) {
                scoreBroadcastListCached(
                    rawBroadcasts = fallbackBroadcasters,
                    preparedAll = preparedAll,
                    scoreByChannelId = scoreByChannelId,
                    scoreOffset = -20,
                    cache = broadcastScoreCache
                )
                if (scoreByChannelId.isNotEmpty()) {
                    return rankMatchedChannels(
                        entries = scoreByChannelId.values,
                        preferredBoostByUrl = preferredBoostByUrl,
                        limit = minOf(maxResults, MAX_COMPETITION_FALLBACK_RESULTS)
                    )
                }
            }
        }

        if (scoreByChannelId.isEmpty()) return emptyList()
        return rankMatchedChannels(
            entries = scoreByChannelId.values,
            preferredBoostByUrl = preferredBoostByUrl,
            limit = maxResults
        )
    }

    private fun rankMatchedChannels(
        entries: Collection<Pair<ChannelEntity, Int>>,
        preferredBoostByUrl: Map<String, Int>,
        limit: Int
    ): List<ChannelEntity> {
        return entries
            .sortedByDescending { (ch, baseScore) ->
                val prefBoost = if (preferredBoostByUrl.isEmpty()) 0 else {
                    val raw = preferredBoostByUrl[ch.streamUrl] ?: 0
                    if (raw > 0 && ch.isOffline) raw / 3 else raw
                }
                val favBoost = if (ch.isFavorite && !ch.isOffline) 6 else 0
                baseScore + prefBoost + favBoost
            }
            .map { it.first }
            .take(limit)
    }

    private fun scoreBroadcastListCached(
        rawBroadcasts: List<String>,
        preparedAll: List<PreparedChannel>,
        scoreByChannelId: LinkedHashMap<String, Pair<ChannelEntity, Int>>,
        scoreOffset: Int,
        cache: MutableMap<Pair<List<String>, Int>, Map<String, Pair<ChannelEntity, Int>>>?
    ) {
        if (cache == null) {
            scoreBroadcastList(rawBroadcasts, preparedAll, scoreByChannelId, scoreOffset)
            return
        }
        val key = rawBroadcasts to scoreOffset
        val cached = cache[key] ?: run {
            val fresh = LinkedHashMap<String, Pair<ChannelEntity, Int>>()
            scoreBroadcastList(rawBroadcasts, preparedAll, fresh, scoreOffset)
            cache[key] = fresh
            fresh
        }
        if (cached.isEmpty()) return
        for ((id, entry) in cached) {
            val existing = scoreByChannelId[id]
            if (existing == null || entry.second > existing.second) {
                scoreByChannelId[id] = entry
            }
        }
    }

    private fun scoreBroadcastList(
        rawBroadcasts: List<String>,
        preparedAll: List<PreparedChannel>,
        scoreByChannelId: LinkedHashMap<String, Pair<ChannelEntity, Int>>,
        scoreOffset: Int
    ) {
        val searchPhrases = rawBroadcasts
            .flatMap { raw -> expandAliases(normalizeChannelName(raw)) }
            .filter { it.length >= 3 && it !in genericBlockedPhrases }
            .distinct()

        if (searchPhrases.isEmpty()) return

        for (pc in preparedAll) {
            val chNorm = pc.normName
            if (chNorm.isEmpty()) continue

            val isBeinTurkeyChannel = chNorm.contains("bein") &&
                (chNorm.contains("turk") || chNorm.contains("turkey") || chNorm.contains("turkiye"))

            var bestScore = 0
            for (phrase in searchPhrases) {
                val phraseNumbers = extractChannelNumbers(phrase)
                var matchedOnRule = false

                val directMatchPos = matchPhrasePosition(chNorm, phrase)
                if (directMatchPos != PhraseMatchPos.NONE) {
                    val blockedByRegion = isBeinTurkeyChannel &&
                        !phrase.contains("turk") && !phrase.contains("turkey") && !phrase.contains("turkiye")

                    // LiveSoccerTV often lists bare "beIN Sports English" for MENA English 1;
                    // do not blindly pull in English 2 / English 3 unless explicitly listed.
                    val blockedByBeinEnglishNumber = phrase == "bein sports english" &&
                        pc.trailingNumbers.isNotEmpty() &&
                        "1" !in pc.trailingNumbers

                    val blockedBySub = (phrase == "espn" && pc.hasEspnSubChannel) ||
                        (phrase == "cbs" && (chNorm.contains("golazo") || chNorm.contains("hq"))) ||
                        (phrase == "fox" && (chNorm.contains("deportes") || chNorm.contains("news") || chNorm.contains("sports"))) ||
                        (phrase == "sky sports" && chNorm.contains("news"))

                    val blockedByNumber = phraseNumbers.isNotEmpty() &&
                        pc.trailingNumbers.isNotEmpty() &&
                        phraseNumbers.none { it in pc.trailingNumbers }

                    if (!blockedByRegion && !blockedByBeinEnglishNumber && !blockedBySub && !blockedByNumber) {
                        val baseScore = when (directMatchPos) {
                            PhraseMatchPos.EXACT -> 42
                            PhraseMatchPos.PREFIX -> 26 + phrase.length.coerceAtMost(14)
                            PhraseMatchPos.CONTAINS -> 15 + phrase.length.coerceAtMost(12)
                            PhraseMatchPos.NONE -> 0
                        }
                        val score = (baseScore + scoreOffset).coerceAtLeast(1)
                        if (score > bestScore) bestScore = score
                        matchedOnRule = true
                    }
                }

                // Priority 3: Silent AI-mapped broadcaster alias match when messy M3U name didn't match directly
                if (!matchedOnRule && pc.aiAliases.isNotEmpty()) {
                    for (aiAlias in pc.aiAliases) {
                        val aiMatchPos = matchPhrasePosition(aiAlias, phrase)
                        if (aiMatchPos == PhraseMatchPos.NONE) continue
                        if (isBeinTurkeyChannel && !phrase.contains("turk") && !phrase.contains("turkey") && !phrase.contains("turkiye")) continue
                        val aliasHasEspnSub = aiAlias.contains("espn") && espnSubChannelRegex.containsMatchIn(aiAlias)
                        if (phrase == "espn" && aliasHasEspnSub) continue
                        if (phrase == "cbs" && (aiAlias.contains("golazo") || aiAlias.contains("hq"))) continue
                        if (phrase == "fox" && (aiAlias.contains("deportes") || aiAlias.contains("news") || aiAlias.contains("sports"))) continue
                        if (phrase == "sky sports" && aiAlias.contains("news")) continue

                        val aliasNumbers = extractChannelNumbers(aiAlias)
                        if (phrase == "bein sports english" && aliasNumbers.isNotEmpty() && "1" !in aliasNumbers) continue
                        if (phraseNumbers.isNotEmpty() && aliasNumbers.isNotEmpty()) {
                            if (phraseNumbers.none { it in aliasNumbers }) continue
                        } else if (phraseNumbers.isNotEmpty() && pc.trailingNumbers.isNotEmpty()) {
                            if (phraseNumbers.none { it in pc.trailingNumbers }) continue
                        }

                        val baseAiScore = when (aiMatchPos) {
                            PhraseMatchPos.EXACT -> 38
                            PhraseMatchPos.PREFIX -> 24 + phrase.length.coerceAtMost(12)
                            PhraseMatchPos.CONTAINS -> 14 + phrase.length.coerceAtMost(10)
                            PhraseMatchPos.NONE -> 0
                        }
                        val aiScore = (baseAiScore + scoreOffset).coerceAtLeast(1)
                        if (aiScore > bestScore) bestScore = aiScore
                    }
                }
            }

            if (bestScore > 0) {
                if (!pc.channel.isOffline) bestScore += 2
                val existing = scoreByChannelId[pc.channel.id]
                if (existing == null || bestScore > existing.second) {
                    scoreByChannelId[pc.channel.id] = pc.channel to bestScore
                }
            }
        }
    }

    private fun scorePreparedProgrammes(
        programmes: List<PreparedProgramme>,
        event: SportEvent,
        windowStart: Long,
        windowEnd: Long,
        nowMs: Long,
        homePhrases: List<String>,
        awayPhrases: List<String>
    ): Int {
        var best = 0
        for (prog in programmes) {
            val overlapsKickoff = prog.stopEpochMs >= windowStart && prog.startEpochMs <= windowEnd
            val overlapsLiveNow = event.status == EventStatus.LIVE &&
                prog.startEpochMs <= nowMs && prog.stopEpochMs >= nowMs
            if (!overlapsKickoff && !overlapsLiveNow) continue

            val homeInTitle = matchesAnyPhrase(prog.normTitle, homePhrases)
            val awayInTitle = matchesAnyPhrase(prog.normTitle, awayPhrases)
            val score = if (homeInTitle && awayInTitle) {
                120
            } else {
                val homeInAll = homeInTitle || matchesAnyPhrase(prog.normCombined, homePhrases)
                val awayInAll = awayInTitle || matchesAnyPhrase(prog.normCombined, awayPhrases)
                if (homeInAll && awayInAll) 105 else 0
            }

            if (score > best) best = score
        }
        return best
    }

    private fun buildTeamPhrases(team: TeamInfo): List<String> {
        val phrases = LinkedHashSet<String>()
        for (raw in listOf(team.name, team.shortName)) {
            val norm = normalize(raw)
            if (norm.length >= 3) {
                phrases.add(norm)
            }
            val strippedTokens = norm.split(' ')
                .filter { it.isNotEmpty() && it !in clubAffixTokens }
            val stripped = strippedTokens.joinToString(" ")
            if (stripped.length >= 3) {
                phrases.add(stripped)
            }
        }
        return phrases.sortedByDescending { it.length }
    }

    private fun matchesAnyPhrase(haystack: String, phrases: List<String>): Boolean {
        for (phrase in phrases) {
            if (containsWordPhrase(haystack, phrase)) return true
        }
        return false
    }

    private enum class PhraseMatchPos { NONE, CONTAINS, PREFIX, EXACT }

    /**
     * Matches [phrase] against [haystack] on whole-word boundaries, with a safe
     * token-boundary space-insensitive fallback for compound broadcaster names
     * (e.g. "bandsports" <-> "band sports", "ht spor" <-> "htspor tv", "solo calcio" <-> "solocalcio").
     * Never matches inside the middle of a token.
     */
    private fun matchPhrasePosition(haystack: String, phrase: String): PhraseMatchPos {
        if (phrase.isEmpty() || haystack.isEmpty()) return PhraseMatchPos.NONE
        if (haystack == phrase) return PhraseMatchPos.EXACT
        if (haystack.startsWith("$phrase ")) return PhraseMatchPos.PREFIX
        if (containsWordPhrase(haystack, phrase)) return PhraseMatchPos.CONTAINS

        // Safe token-boundary compact fallback for >= 6-char compound names
        val phraseCompact = phrase.replace(" ", "")
        if (phraseCompact.length < 6) return PhraseMatchPos.NONE
        val tokens = haystack.split(' ')
        val targetLen = phraseCompact.length
        for (start in tokens.indices) {
            var accLen = 0
            val sb = StringBuilder(targetLen + 8)
            for (end in start until tokens.size) {
                val tok = tokens[end]
                accLen += tok.length
                if (accLen > targetLen) break
                sb.append(tok)
                if (accLen == targetLen) {
                    if (sb.toString() == phraseCompact) {
                        return when {
                            start == 0 && end == tokens.lastIndex -> PhraseMatchPos.EXACT
                            start == 0 -> PhraseMatchPos.PREFIX
                            else -> PhraseMatchPos.CONTAINS
                        }
                    }
                    break
                }
            }
        }
        return PhraseMatchPos.NONE
    }

    private fun containsWordPhrase(haystack: String, phrase: String): Boolean {
        if (phrase.isEmpty() || haystack.length < phrase.length) return false
        var startIndex = 0
        while (true) {
            val idx = haystack.indexOf(phrase, startIndex)
            if (idx == -1) return false
            val leftOk = idx == 0 || haystack[idx - 1] == ' '
            val end = idx + phrase.length
            val rightOk = end == haystack.length || haystack[end] == ' '
            if (leftOk && rightOk) return true
            startIndex = idx + 1
        }
    }

    private fun expandAliases(normalized: String): List<String> {
        if (normalized.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        aliasMap[normalized]?.let { out.addAll(it) }
        out.add(normalized)

        // Automatic singular/plural "sports" <-> "sport" expansion for international networks
        if (normalized.contains(" sports")) {
            out.add(normalized.replace(" sports", " sport"))
        } else if (normalized.contains(" sport")) {
            out.add(normalized.replace(" sport", " sports"))
        }

        // Handle "bein sports mena 1" / "bein sports hd 1" -> "bein sports 1"
        val beinNumMatch = beinLooseNumberRegex.find(normalized)
        if (beinNumMatch != null) {
            val num = beinNumMatch.groupValues[1]
            out.add("bein sports $num")
            out.add("bein sport $num")
        }

        // Strip trailing country suffixes on regional networks where LiveSoccerTV appends the country
        // (e.g. "digi sport 3 romania" -> "digi sport 3", "eleven sports 2 poland" -> "eleven sports 2")
        val strippedCountry = trailingCountrySuffixRegex.replace(normalized, "").trim()
        if (strippedCountry != normalized &&
            strippedCountry.length >= 4 &&
            countryStrippableNetworkPrefixes.any { prefix -> strippedCountry.startsWith(prefix) }
        ) {
            out.add(strippedCountry)
            aliasMap[strippedCountry]?.let { out.addAll(it) }
            if (strippedCountry.contains(" sports")) {
                out.add(strippedCountry.replace(" sports", " sport"))
            } else if (strippedCountry.contains(" sport")) {
                out.add(strippedCountry.replace(" sport", " sports"))
            }
        }

        // Expand regional ESPN names ("espn 2 colombia" -> "espn 2 latin america colombia")
        val latamEspn = espnLatamCountryRegex.matchEntire(normalized)
        if (latamEspn != null) {
            val num = latamEspn.groupValues[1].trim()
            val country = latamEspn.groupValues[2].trim()
            if (num.isNotEmpty()) {
                out.add("espn $num latin america $country")
            } else {
                out.add("espn latin america $country")
            }
        }

        return out.toList()
    }

    private fun resolveCompetitionFallbackBroadcasters(event: SportEvent): List<String> {
        val slug = event.leagueSlug?.trim()?.lowercase().orEmpty()
        if (slug.isNotEmpty()) {
            competitionFallbackBySlug[slug]?.let { return it }
        }
        val compNorm = normalize(event.competitionName)
        return when {
            compNorm.contains("la liga 2") || compNorm.contains("laliga 2") || compNorm.contains("segunda division") -> competitionFallbackBySlug["esp.2"].orEmpty()
            compNorm.contains("la liga") || compNorm.contains("laliga") -> competitionFallbackBySlug["esp.1"].orEmpty()
            compNorm.contains("women") && compNorm.contains("super league") -> competitionFallbackBySlug["eng.w.1"].orEmpty()
            compNorm.contains("premier league") && compNorm.contains("egypt") -> competitionFallbackBySlug["egy.1"].orEmpty()
            compNorm.contains("premier league") && !compNorm.contains("russia") -> competitionFallbackBySlug["eng.1"].orEmpty()
            compNorm.contains("championship") -> competitionFallbackBySlug["eng.2"].orEmpty()
            compNorm.contains("league one") -> competitionFallbackBySlug["eng.3"].orEmpty()
            compNorm.contains("league two") -> competitionFallbackBySlug["eng.4"].orEmpty()
            compNorm.contains("women") && compNorm.contains("champions league") -> competitionFallbackBySlug["uefa.wchampions"].orEmpty()
            compNorm.contains("afc") && compNorm.contains("champions") -> competitionFallbackBySlug["afc.champions"].orEmpty()
            compNorm.contains("caf") && compNorm.contains("champions") -> competitionFallbackBySlug["caf.champions"].orEmpty()
            compNorm.contains("caf") && compNorm.contains("confed") -> competitionFallbackBySlug["caf.confed"].orEmpty()
            compNorm.contains("concacaf") && compNorm.contains("champions") -> competitionFallbackBySlug["concacaf.champions"].orEmpty()
            compNorm.contains("champions league") -> competitionFallbackBySlug["uefa.champions"].orEmpty()
            compNorm.contains("europa conference") || compNorm.contains("conference league") -> competitionFallbackBySlug["uefa.europa.conf"].orEmpty()
            compNorm.contains("europa league") -> competitionFallbackBySlug["uefa.europa"].orEmpty()
            compNorm.contains("nations league") -> competitionFallbackBySlug["uefa.nations"].orEmpty()
            compNorm.contains("euro qual") || compNorm.contains("uefa euro") -> competitionFallbackBySlug["uefa.euro"].orEmpty()
            compNorm.contains("serie b") -> competitionFallbackBySlug["ita.2"].orEmpty()
            compNorm.contains("coppa italia") -> competitionFallbackBySlug["ita.coppa_italia"].orEmpty()
            compNorm.contains("serie a") && !compNorm.contains("brazil") && !compNorm.contains("brasileir") -> competitionFallbackBySlug["ita.1"].orEmpty()
            compNorm.contains("2 bundesliga") -> competitionFallbackBySlug["ger.2"].orEmpty()
            compNorm.contains("dfb pokal") -> competitionFallbackBySlug["ger.dfb_pokal"].orEmpty()
            compNorm.contains("bundesliga") -> competitionFallbackBySlug["ger.1"].orEmpty()
            compNorm.contains("ligue 2") -> competitionFallbackBySlug["fra.2"].orEmpty()
            compNorm.contains("coupe de france") -> competitionFallbackBySlug["fra.coupe_de_france"].orEmpty()
            compNorm.contains("ligue 1") -> competitionFallbackBySlug["fra.1"].orEmpty()
            compNorm.contains("copa del rey") -> competitionFallbackBySlug["esp.copa_del_rey"].orEmpty()
            compNorm.contains("supercopa") -> competitionFallbackBySlug["esp.super_cup"].orEmpty()
            compNorm.contains("fa cup") -> competitionFallbackBySlug["eng.fa"].orEmpty()
            compNorm.contains("carabao") || compNorm.contains("efl cup") -> competitionFallbackBySlug["eng.league_cup"].orEmpty()
            compNorm.contains("saudi") -> competitionFallbackBySlug["ksa.1"].orEmpty()
            compNorm.contains("scottish") -> competitionFallbackBySlug["sco.1"].orEmpty()
            compNorm.contains("belgian") || compNorm.contains("jupiler") -> competitionFallbackBySlug["bel.1"].orEmpty()
            compNorm.contains("super lig") || compNorm.contains("turkish") -> competitionFallbackBySlug["tur.1"].orEmpty()
            compNorm.contains("eredivisie") -> competitionFallbackBySlug["ned.1"].orEmpty()
            compNorm.contains("primeira liga") || compNorm.contains("liga portugal") -> competitionFallbackBySlug["por.1"].orEmpty()
            compNorm.contains("liga mx") -> competitionFallbackBySlug["mex.1"].orEmpty()
            compNorm.contains("mls") || compNorm.contains("major league soccer") -> competitionFallbackBySlug["usa.1"].orEmpty()
            compNorm.contains("libertadores") -> competitionFallbackBySlug["conmebol.libertadores"].orEmpty()
            compNorm.contains("sudamericana") -> competitionFallbackBySlug["conmebol.sudamericana"].orEmpty()
            compNorm.contains("copa america") -> competitionFallbackBySlug["conmebol.america"].orEmpty()
            compNorm.contains("afcon") || compNorm.contains("africa cup") -> competitionFallbackBySlug["caf.nations"].orEmpty()
            compNorm.contains("club world cup") -> competitionFallbackBySlug["fifa.cwc"].orEmpty()
            compNorm.contains("world cup") -> competitionFallbackBySlug["fifa.world"].orEmpty()
            else -> emptyList()
        }
    }

    private fun extractChannelNumbers(normalized: String): Set<String> {
        val nums = HashSet<String>()
        channelNumberRegex.findAll(normalized).forEach { match ->
            val n = match.value
            // Skip TV/year/resolution numbers like 24, 360, 1080, 720, 2026
            if (n.length == 1 || (n.length == 2 && n.toIntOrNull() in 1..19)) {
                nums.add(n)
            }
        }
        return nums
    }

    private const val MAX_COMPETITION_FALLBACK_RESULTS = 8

    private val competitionFallbackBySlug: Map<String, List<String>> = mapOf(
        "esp.1" to listOf(
            "beIN Sports 1", "beIN Sports English 1", "Movistar LaLiga", "DAZN LaLiga",
            "SuperSport LaLiga", "Digi Sport 1", "Digi Sport 2", "Digi Sport 3",
            "Prima Sport 1", "Prima Sport 2", "Prima Sport 3",
            "Max Sport 4", "Spiler 2", "Belarus 5", "Eleven Sports 1", "Eleven Sports 2",
            "ESPN2 Colombia", "ESPN Deportes", "Premier Sports 1", "LaLiga TV"
        ),
        "esp.2" to listOf("LaLiga TV", "Movistar LaLiga", "DAZN 1", "ESPN Deportes", "Digi Sport 2"),
        "esp.super_cup" to listOf("Movistar LaLiga", "SSC 1", "beIN Sports 1", "ESPN Deportes"),
        "eng.1" to listOf(
            "Sky Sports Premier League", "Sky Sports Main Event", "TNT Sports 1",
            "beIN Sports 1", "beIN Sports English 1", "SuperSport Premier League",
            "SuperSport Football", "Canal+ Foot", "Setanta Sports 1", "Setanta Sports 2",
            "Spiler 1", "Prima Sport 1", "Digi Sport 1", "V Sport Premier League",
            "USA Network", "NBC Sports", "Optus Sport 1"
        ),
        "eng.2" to listOf(
            "Sky Sports Football", "Sky Sports Main Event", "beIN Sports 1",
            "beIN Sports English 1", "SuperSport Football", "CBS Sports Golazo"
        ),
        "eng.3" to listOf("Sky Sports Football", "beIN Sports 1", "CBS Sports Golazo"),
        "eng.4" to listOf("Sky Sports Football", "CBS Sports Golazo"),
        "eng.w.1" to listOf("Sky Sports Football", "BBC One", "TNT Sports 1", "DAZN 1"),
        "uefa.champions" to listOf(
            "TNT Sports 1", "TNT Sports 2", "beIN Sports 1", "beIN Sports 2",
            "beIN Sports English 1", "Movistar Liga de Campeones", "Canal+ Foot",
            "SuperSport Premier League", "SuperSport Football", "Digi Sport 1", "Digi Sport 2",
            "Prima Sport 1", "Prima Sport 2", "Max Sport 3", "Max Sport 4",
            "Arena Sport 1", "Arena Sport 2", "CBS Sports Golazo", "Sky Sport Uno"
        ),
        "uefa.europa" to listOf(
            "TNT Sports 1", "TNT Sports 2", "beIN Sports 1", "beIN Sports English 1",
            "SuperSport Football", "Digi Sport 1", "Digi Sport 2", "Prima Sport 1",
            "Max Sport 3", "Arena Sport 1", "CBS Sports Golazo", "Sky Sport Calcio"
        ),
        "uefa.europa.conf" to listOf(
            "TNT Sports 2", "beIN Sports 1", "beIN Sports English 1", "SuperSport Football",
            "Digi Sport 2", "Prima Sport 2", "Max Sport 3", "Arena Sport 1", "CBS Sports Golazo"
        ),
        "uefa.wchampions" to listOf("DAZN 1", "TNT Sports 1", "beIN Sports 1", "SuperSport Football"),
        "uefa.nations" to listOf(
            "beIN Sports 1", "beIN Sports English 1", "SuperSport Premier League",
            "SuperSport Football", "Fox Sports 1", "Digi Sport 1", "ITV 1", "BBC One"
        ),
        "uefa.euro" to listOf(
            "beIN Sports 1", "beIN Sports English 1", "BBC One", "ITV 1",
            "Fox Sports 1", "SuperSport Premier League", "SuperSport Football"
        ),
        "uefa.euroq" to listOf(
            "beIN Sports 1", "beIN Sports English 1", "Fox Sports 1",
            "SuperSport Football", "Digi Sport 1", "Premier Sports 1"
        ),
        "ita.1" to listOf(
            "DAZN 1", "Sky Sport Calcio", "Sky Sport Uno", "TNT Sports 1",
            "beIN Sports 1", "SuperSport Football", "Digi Sport 1", "Digi Sport 2",
            "Prima Sport 1", "Prima Sport 2", "Max Sport 3", "Match4", "Arena4",
            "Eleven Sports 1", "Eleven Sports 2", "CBS Sports Golazo", "Fox Deportes"
        ),
        "ita.2" to listOf("DAZN 1", "Sky Sport Calcio", "Fox Deportes"),
        "ita.coppa_italia" to listOf("Premier Sports 1", "CBS Sports Golazo", "DAZN 1", "AD Sports 1"),
        "ger.1" to listOf(
            "Sky Sport Bundesliga 1", "Sky Sport Bundesliga 2", "Sky Sports Football",
            "beIN Sports 1", "SuperSport Football", "Digi Sport 1", "Prima Sport 1",
            "Arena4", "Match4", "Eleven Sports 1", "Eleven Sports 2", "ESPN"
        ),
        "ger.2" to listOf("Sky Sport Bundesliga 1", "Sky Sport Bundesliga 2", "ESPN"),
        "ger.dfb_pokal" to listOf("Premier Sports 1", "ESPN", "SuperSport Football", "beIN Sports 1"),
        "fra.1" to listOf(
            "DAZN 1", "beIN Sports 1", "beIN Sports English 1", "SuperSport Football",
            "Eleven Sports 1", "Eleven Sports 2", "Arena Sport 1", "Digi Sport 2", "Prima Sport 2"
        ),
        "fra.2" to listOf("beIN Sports 1", "beIN Sports 2", "Fox Sports 2"),
        "fra.coupe_de_france" to listOf("beIN Sports 1", "Fox Sports 1", "Fox Deportes"),
        "esp.copa_del_rey" to listOf(
            "Movistar LaLiga", "Teledeporte", "SSC 1", "beIN Sports 1",
            "Digi Sport 1", "Prima Sport 1", "Max Sport 4", "ESPN Deportes"
        ),
        "eng.fa" to listOf(
            "BBC One", "ITV 1", "TNT Sports 1", "beIN Sports 1", "beIN Sports English 1",
            "SuperSport Premier League", "SuperSport Football", "Spiler 1", "Digi Sport 1", "ESPN"
        ),
        "eng.league_cup" to listOf(
            "Sky Sports Football", "Sky Sports Main Event", "beIN Sports 1",
            "beIN Sports English 1", "SuperSport Premier League", "Digi Sport 1", "CBS Sports Golazo"
        ),
        "sco.1" to listOf("Sky Sports Football", "Premier Sports 1", "CBS Sports Golazo", "beIN Sports 1"),
        "sco.tennents" to listOf("BBC One", "Premier Sports 1", "Sky Sports Football"),
        "sco.cis" to listOf("Premier Sports 1", "Sky Sports Football"),
        "bel.1" to listOf("DAZN 1", "Eleven Sports 1", "ESPN"),
        "por.1" to listOf(
            "Sport TV 1", "Sport TV 2", "Ring", "beIN Sports 1", "Golazo Network"
        ),
        "ned.1" to listOf(
            "ESPN", "ESPN 2", "Ziggo Sport", "Max Sport 1", "beIN Sports 1"
        ),
        "ned.cup" to listOf("ESPN", "Ziggo Sport", "beIN Sports 1"),
        "tur.1" to listOf(
            "beIN Sports 1 Turk", "beIN Sports 1", "Digi Sport 1"
        ),
        "ksa.1" to listOf(
            "Thmanyah", "SSC 1", "SSC 2", "Fox Sports 1", "Fox Sports 2", "Fox Deportes",
            "BandSports", "HT Spor", "SI Solo Calcio", "DAZN 1", "Spotv"
        ),
        "usa.1" to listOf(
            "Fox Sports 1", "Fox Deportes", "Apple TV", "TSN 1"
        ),
        "mex.1" to listOf("TUDN", "Univision", "Fox Deportes", "Telemundo"),
        "arg.1" to listOf(
            "TNT Sports Argentina", "ESPN", "TyC Sports", "Fox Sports"
        ),
        "bra.1" to listOf(
            "SporTV", "ESPN", "Fox Deportes"
        ),
        "conmebol.libertadores" to listOf(
            "ESPN", "ESPN 2", "Fox Sports 1", "beIN Sports 1", "beIN Sports XTRA"
        ),
        "conmebol.sudamericana" to listOf(
            "ESPN", "ESPN 2", "beIN Sports 1", "beIN Sports XTRA"
        ),
        "conmebol.america" to listOf(
            "Fox Sports 1", "TUDN", "Univision", "Premier Sports 1", "beIN Sports 1"
        ),
        "concacaf.champions" to listOf("Fox Sports 1", "Fox Sports 2", "TUDN", "ESPN"),
        "afc.champions" to listOf("beIN Sports 1", "SSC 1", "AD Sports 1", "Alkass One"),
        "caf.champions" to listOf(
            "beIN Sports 1", "beIN Sports English 1", "SuperSport Football", "SuperSport Variety 4"
        ),
        "caf.confed" to listOf("beIN Sports 1", "SuperSport Football", "SuperSport Variety 4"),
        "caf.nations" to listOf(
            "beIN Sports 1", "beIN Sports English 1", "SuperSport Premier League",
            "SuperSport Football", "Sky Sports Football"
        ),
        "egy.1" to listOf("ON Time Sports 1", "beIN Sports 1", "AD Sports 1"),
        "rsa.1" to listOf("SuperSport PSL", "SuperSport Football", "SuperSport Variety 4"),
        "fifa.cwc" to listOf("DAZN 1", "TNT Sports 1", "Channel 4", "beIN Sports 1", "SuperSport Football"),
        "fifa.world" to listOf(
            "beIN Sports 1", "beIN Sports English 1", "Fox Sports 1", "Telemundo",
            "BBC One", "ITV 1", "SuperSport Premier League", "SuperSport Football"
        )
    )

    private val countryStrippableNetworkPrefixes = listOf(
        "digi sport", "prima sport", "eleven sport", "sportklub", "sport klub",
        "nova sport", "arena sport", "setanta sport", "max sport", "cytavision",
        "polsat sport", "cosmote sport", "match football", "v sport", "sport tv"
    )

    private val trailingCountrySuffixRegex = Regex(
        """\s+(?:romania|poland|croatia|bulgaria|hungary|czechia|czech\s+republic|cz|slovakia|sk|serbia|slovenia|bosnia|greece|cyprus|belarus|ukraine|georgia|estonia|latvia|lithuania|armenia|azerbaijan|moldova|portugal|italy|italia|spain|france|germany|austria|switzerland|belgium|netherlands|turkey|turkiye|nordic|scandinavia|uk|ireland|australia|thailand|mena|arabia|roa|africa)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val espnLatamCountryRegex = Regex(
        """^espn(?:\s+([1-7]))?\s+(colombia|argentina|chile|ecuador|peru|uruguay|bolivia|paraguay|venezuela|mexico|sur|norte|caribbean)$""",
        RegexOption.IGNORE_CASE
    )

    private val genericBlockedPhrases = setOf(
        "tv", "live", "app", "web", "sport", "sports", "football", "soccer", "plus", "hd", "fhd",
        "megogo", "tod", "vix", "bluu", "zap", "migu", "fancode", "oneplay", "disney"
    )

    private val espnSubChannelRegex = Regex("""\bespn\s*[2-9]\b""")
    private val beinLooseNumberRegex = Regex("""\bbein\s+sports?\s+(?:mena|arabia|hd|max|english|french|fr|ar|en|premium)\s+(\d{1,2})\b""")
    private val channelNumberRegex = Regex("""\b\d{1,2}\b""")
    private val parenResRegex = Regex("""\((?:\d{3,4}[pi]|hd|fhd|uhd|sd|4k|not\s*24/7|geo[^)]*|backup[^)]*)\)""", RegexOption.IGNORE_CASE)
    private val bracketTagRegex = Regex("""\[[^]]*]""")
    private val countryPrefixRegex = Regex("""^(?:(?:vip|uk|us|usa|ar|fr|de|es|pt|it|tr|nl|za|ca|au|in|mena|int|eu|gr|ro|pl|ru|br)\s*[:|\-]\s*)+""", RegexOption.IGNORE_CASE)
    private val qualityTokenRegex = Regex("""\b(?:fhd|uhd|hd|sd|4k|8k|hevc|raw|50fps|60fps|1080p|720p|480p|backup|vip)\b""", RegexOption.IGNORE_CASE)
    private val fusedLettersDigitRegex = Regex("""([a-z]{3,}|tv|sk|ss)(\d{1,2})\b""")
    private val nonAlphaNumRegex = Regex("""[^a-z0-9\s]""")
    private val multiSpaceRegex = Regex("""\s+""")

    private fun stripNoiseTags(name: String): String = name
        .replace(parenResRegex, " ")
        .replace(bracketTagRegex, " ")
        .replace(countryPrefixRegex, "")

    private val knownAliasPhrases: List<String> by lazy {
        (aliasMap.keys + aliasMap.values.flatten()).distinct()
    }

    internal fun hasKnownDirectAlias(normChannelName: String): Boolean {
        if (normChannelName.isBlank()) return false
        return knownAliasPhrases.any { phrase ->
            containsWordPhrase(normChannelName, phrase)
        }
    }

    internal fun normalizeChannelName(raw: String): String {
        val cleaned = stripNoiseTags(raw)
        val base = normalize(cleaned)
            .replace(qualityTokenRegex, " ")
            .replace(fusedLettersDigitRegex) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            .replace(multiSpaceRegex, " ")
            .trim()
        return base
    }

    private fun normalize(raw: String): String {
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

    data class TodayStreamingChannelsSummary(
        val channels: List<ChannelEntity> = emptyList(),
        val matchLabelsByChannelId: Map<String, String> = emptyMap()
    )

    /**
     * Collects the deduplicated list of active playlist channels currently matched to today's
     * live and upcoming fixtures (excluding unrelated channels, finished games, and tomorrow's games),
     * along with a concise fixture summary label per channel.
     */
    fun collectTodayGameStreamingChannels(
        liveEvents: List<SportEvent>,
        upcomingTodayEvents: List<SportEvent>,
        matchedChannelsByEventId: Map<String, List<ChannelEntity>>,
        activeChannels: List<ChannelEntity>
    ): TodayStreamingChannelsSummary {
        if (activeChannels.isEmpty() || (liveEvents.isEmpty() && upcomingTodayEvents.isEmpty())) {
            return TodayStreamingChannelsSummary()
        }

        val activeById = activeChannels.associateBy { it.id }
        val channelsById = LinkedHashMap<String, ChannelEntity>()
        val titlesByChannelId = LinkedHashMap<String, LinkedHashSet<String>>()

        val todayEvents = (liveEvents + upcomingTodayEvents)
            .asSequence()
            .filter { it.status != EventStatus.FINISHED && it.status != EventStatus.CANCELLED }
            .distinctBy { it.id }

        for (event in todayEvents) {
            val matched = matchedChannelsByEventId[event.id].orEmpty()
            if (matched.isEmpty()) continue

            val rawFixtureTitle = if (event.homeTeam != null && event.awayTeam != null) {
                val home = event.homeTeam.name.ifBlank { event.homeTeam.shortName }.trim()
                val away = event.awayTeam.name.ifBlank { event.awayTeam.shortName }.trim()
                if (home.isNotBlank() && away.isNotBlank()) "$home vs $away" else event.title
            } else {
                event.title
            }.trim()
            val formattedTitle = if (event.status == EventStatus.LIVE && rawFixtureTitle.isNotBlank()) {
                "LIVE · $rawFixtureTitle"
            } else {
                rawFixtureTitle
            }

            for (ch in matched) {
                val freshChannel = activeById[ch.id] ?: continue
                channelsById.putIfAbsent(freshChannel.id, freshChannel)
                if (formattedTitle.isNotBlank()) {
                    titlesByChannelId.getOrPut(freshChannel.id) { LinkedHashSet() }.add(formattedTitle)
                }
            }
        }

        if (channelsById.isEmpty()) {
            return TodayStreamingChannelsSummary()
        }

        val labels = HashMap<String, String>(titlesByChannelId.size)
        for ((channelId, titles) in titlesByChannelId) {
            val firstTitle = titles.firstOrNull() ?: continue
            labels[channelId] = if (titles.size > 1) {
                "$firstTitle (+${titles.size - 1})"
            } else {
                firstTitle
            }
        }

        return TodayStreamingChannelsSummary(
            channels = channelsById.values.toList(),
            matchLabelsByChannelId = labels
        )
    }
}
