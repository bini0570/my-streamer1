package com.example.ui.channels

import com.example.data.local.entities.ChannelEntity
import java.util.Locale

data class TvBrandCategory(
    val name: String,
    val count: Int
)

data class TvBrandIndex(
    val categories: List<TvBrandCategory>,
    val brandByChannelId: Map<String, String>
) {
    fun brandFor(channel: ChannelEntity): String = brandByChannelId[channel.id] ?: OTHER_BRAND

    companion object {
        const val OTHER_BRAND = "Other"
    }
}

/**
 * Classifies IPTV channels into clean TV network brand categories (e.g. ESPN, TNT Sports,
 * Sky Sports, beIN Sports, SuperSport, DAZN, Fox Sports) instead of raw playlist group titles.
 */
object TvBrandClassifier {

    private data class BrandRule(
        val brandName: String,
        val priority: Int,
        val patterns: List<Regex>
    )

    private fun wordRegex(pattern: String): Regex =
        Regex("""(?<![a-z0-9])(?:$pattern)(?![a-z0-9])""", RegexOption.IGNORE_CASE)

    private val knownBrandRules: List<BrandRule> = listOf(
        // Global & Top Football / Sports Networks (higher priority surfaces these first on ties)
        BrandRule("ESPN", 100, listOf(wordRegex("""espn(?:\s*(?:u|news|deportes|plus|\+|brasil|sur|premium|[0-9]+))?"""))),
        BrandRule("TNT Sports", 99, listOf(wordRegex("""tnt\s*sports?"""), wordRegex("""bt\s*sports?"""), wordRegex("""tnt(?:\s*[0-9]+)?"""))),
        BrandRule("Sky Sports", 98, listOf(wordRegex("""sky\s*sports?"""), wordRegex("""sky\s*(?:calcio|bundesliga|f1|arena|football|premier\s*league|main\s*event)"""))),
        BrandRule("beIN Sports", 97, listOf(wordRegex("""bein(?:\s*(?:sports?|max|xtra|english|premium|connect))?"""))),
        BrandRule("SuperSport", 96, listOf(
            wordRegex("""super\s*sports?"""),
            wordRegex("""ss\s*(?:premier\s*league|football|laliga|la\s*liga|variety|action|blitz|cricket|rugby|motorsport|tennis|grandstand|psl|maximo|espn)""")
        )),
        BrandRule("DAZN", 95, listOf(wordRegex("""dazn"""))),
        BrandRule("Fox Sports", 94, listOf(wordRegex("""fox\s*sports?"""), wordRegex("""fox\s*(?:deportes|soccer)"""), wordRegex("""fs\s*[12]"""))),
        BrandRule("CBS Sports", 93, listOf(wordRegex("""cbs\s*sports?"""), wordRegex("""cbssn"""), wordRegex("""golazo"""))),
        BrandRule("NBC Sports", 92, listOf(wordRegex("""nbc\s*sports?"""), wordRegex("""nbcsn"""), wordRegex("""peacock"""))),
        BrandRule("Premier Sports", 91, listOf(wordRegex("""premier\s*sports?"""))),
        BrandRule("Canal+", 90, listOf(wordRegex("""canal\s*\+"""), wordRegex("""canal\s*plus"""), wordRegex("""canal\s*sport"""))),
        BrandRule("SSC", 89, listOf(wordRegex("""ssc(?:\s*(?:sports?|extra|news|[0-9]+))?"""))),
        BrandRule("AD Sports", 88, listOf(wordRegex("""ad\s*sports?"""), wordRegex("""abu\s*dhabi\s*sports?"""))),
        BrandRule("Alkass", 87, listOf(wordRegex("""al\s*kass"""))),
        BrandRule("Eurosport", 86, listOf(wordRegex("""euro\s*sports?"""))),
        BrandRule("Movistar", 85, listOf(wordRegex("""movistar"""), wordRegex("""m\+\s*(?:liga|deportes|vamos|champions)"""), wordRegex("""laliga\s*tv"""))),
        BrandRule("Sport TV", 84, listOf(wordRegex("""sport\s*tv"""))),
        BrandRule("Star Sports", 83, listOf(wordRegex("""star\s*sports?"""))),
        BrandRule("Sony Sports", 82, listOf(wordRegex("""sony\s*(?:sports?|ten|six|liv)"""))),
        BrandRule("Astro SuperSport", 81, listOf(wordRegex("""astro\s*(?:super\s*sport|arena|cricket|football)"""))),
        BrandRule("TSN", 80, listOf(wordRegex("""tsn(?:\s*[0-9]+)?"""))),
        BrandRule("Sportsnet", 79, listOf(wordRegex("""sportsnet"""))),
        BrandRule("Optus Sport", 78, listOf(wordRegex("""optus\s*sports?"""), wordRegex("""optus"""))),
        BrandRule("Stan Sport", 77, listOf(wordRegex("""stan\s*sports?"""))),
        BrandRule("Setanta Sports", 76, listOf(wordRegex("""setanta"""))),
        BrandRule("Ziggo Sport", 75, listOf(wordRegex("""ziggo"""))),
        BrandRule("Viaplay", 74, listOf(wordRegex("""viaplay"""))),
        BrandRule("Arena Sport", 73, listOf(wordRegex("""arena\s*(?:sport|premium)"""))),
        BrandRule("Eleven Sports", 72, listOf(wordRegex("""eleven\s*sports?"""))),
        BrandRule("Sportdigital", 71, listOf(wordRegex("""sportdigital"""))),
        BrandRule("Nova Sports", 70, listOf(wordRegex("""nova\s*sports?"""))),
        BrandRule("Cosmote Sport", 69, listOf(wordRegex("""cosmote\s*sports?"""))),
        BrandRule("Digi Sport", 68, listOf(wordRegex("""digi\s*sports?"""))),
        BrandRule("Prima Sport", 67, listOf(wordRegex("""prima\s*sports?"""))),
        BrandRule("Polsat Sport", 66, listOf(wordRegex("""polsat\s*sports?"""))),
        BrandRule("Match TV", 65, listOf(wordRegex("""match\s*(?:tv|premier|football|arena|boets|strana)"""), wordRegex("""match!"""))),
        BrandRule("RMC Sport", 64, listOf(wordRegex("""rmc\s*sports?"""))),
        BrandRule("TUDN", 63, listOf(wordRegex("""tudn"""))),
        BrandRule("TyC Sports", 62, listOf(wordRegex("""tyc\s*sports?"""))),
        BrandRule("SporTV", 61, listOf(wordRegex("""sportv"""))),
        BrandRule("DSports", 60, listOf(wordRegex("""dsports?"""), wordRegex("""directv\s*sports?"""))),
        BrandRule("Dubai Sports", 59, listOf(wordRegex("""dubai\s*sports?"""))),
        BrandRule("OnTime Sports", 58, listOf(wordRegex("""on\s*time\s*sports?"""), wordRegex("""ontime\s*sports?"""))),
        BrandRule("Azam Sports", 57, listOf(wordRegex("""azam\s*sports?"""))),
        BrandRule("Willow", 56, listOf(wordRegex("""willow"""))),
        BrandRule("USA Network", 55, listOf(wordRegex("""usa\s*net(?:work)?"""))),
        BrandRule("Paramount+", 54, listOf(wordRegex("""paramount\s*(?:\+|plus)"""))),
        BrandRule("Prime Video", 53, listOf(wordRegex("""prime\s*video"""), wordRegex("""amazon\s*prime"""))),
        BrandRule("Apple TV", 52, listOf(wordRegex("""apple\s*tv"""), wordRegex("""mls\s*season\s*pass"""))),
        BrandRule("BBC", 51, listOf(wordRegex("""bbc(?:\s*(?:one|two|three|four|sport|news|[1-4]))?"""))),
        BrandRule("ITV", 50, listOf(wordRegex("""itv(?:\s*[1-4x])?"""))),
        BrandRule("Channel 4", 49, listOf(wordRegex("""channel\s*4"""))),
        BrandRule("NBA TV", 48, listOf(wordRegex("""nba\s*tv"""))),
        BrandRule("NFL Network", 47, listOf(wordRegex("""nfl\s*(?:network|redzone)"""))),
        BrandRule("MLB Network", 46, listOf(wordRegex("""mlb\s*network"""))),
        BrandRule("NHL Network", 45, listOf(wordRegex("""nhl\s*network"""))),
        BrandRule("UFC", 44, listOf(wordRegex("""ufc"""))),
        BrandRule("F1 TV", 43, listOf(wordRegex("""f1\s*tv"""), wordRegex("""formula\s*1"""))),
        BrandRule("Telemundo", 42, listOf(wordRegex("""telemundo"""))),
        BrandRule("Univision", 41, listOf(wordRegex("""univision"""))),
        BrandRule("ABC", 35, listOf(wordRegex("""abc"""))),
        BrandRule("CBS", 34, listOf(wordRegex("""cbs"""))),
        BrandRule("NBC", 33, listOf(wordRegex("""nbc"""))),
        BrandRule("FOX", 32, listOf(wordRegex("""fox""")))
    )

    private val priorityByBrand: Map<String, Int> =
        knownBrandRules.associate { it.brandName to it.priority }

    private val leadingRegionPrefixRegex = Regex(
        """^(?:\[[^\]]{1,12}\]|\([^)]{1,12}\)|(?:[A-Z]{2,3}|UK|US|USA|CA|AU|ZA|AR|EN|FR|ES|DE|IT|PT|NL|BR|MX|IN|PK|TR|GR|PL|RO|RU|SE|NO|DK|FI|AE|SA|QA|EG|ET|KE|NG|INT|VIP|RAW|HEVC|UHD|FHD|HD|SD|4K)\s*[:|\-/])\s*""",
        RegexOption.IGNORE_CASE
    )

    private val bracketNoiseRegex = Regex("""\[[^\]]*\]|\([^)]*\)""")

    private val trailingNoiseTokens = setOf(
        "hd", "fhd", "uhd", "4k", "8k", "sd", "hevc", "h265", "h264", "raw", "vip",
        "50fps", "60fps", "backup", "bk", "alt", "live", "server", "stream", "feed",
        "uk", "us", "usa", "ca", "au", "za", "ar", "en", "fr", "es", "de", "it", "pt",
        "english", "arabic", "spanish", "french", "german", "italian", "portuguese",
        "east", "west", "plus", "extra", "xtra", "max", "premium", "ultimate", "one",
        "two", "three", "four", "main", "event", "events"
    )

    /**
     * Resolves a single channel's canonical brand name when it matches a known network,
     * or returns a cleaned fallback brand candidate for grouping.
     */
    fun detectKnownBrand(channelName: String, tvgId: String? = null): String? {
        val cleanedName = stripLeadingPrefixes(channelName)
        for (rule in knownBrandRules) {
            if (rule.patterns.any { it.containsMatchIn(cleanedName) }) {
                return rule.brandName
            }
        }
        val cleanTvgId = tvgId?.trim().orEmpty()
        if (cleanTvgId.isNotEmpty()) {
            val normalizedId = cleanTvgId
                .substringBefore('.')
                .replace(Regex("""[_\-]+"""), " ")
            for (rule in knownBrandRules) {
                if (rule.patterns.any { it.containsMatchIn(normalizedId) }) {
                    return rule.brandName
                }
            }
        }
        return null
    }

    /**
     * Builds the full TV brand category index for [channels].
     * - Known TV brands always get their own brand chip.
     * - Unknown/regional brands get their own chip whenever at least 2 channels share that brand root.
     * - Remaining ungrouped singletons are collected under [TvBrandIndex.OTHER_BRAND] at the end.
     */
    fun buildBrandIndex(channels: List<ChannelEntity>): TvBrandIndex {
        if (channels.isEmpty()) {
            return TvBrandIndex(emptyList(), emptyMap())
        }

        val knownByChannelId = HashMap<String, String>(channels.size)
        val fallbackByChannelId = HashMap<String, String>()
        val fallbackCounts = HashMap<String, Int>()
        val fallbackDisplay = HashMap<String, String>()

        for (ch in channels) {
            val known = detectKnownBrand(ch.name, ch.tvgId)
            if (known != null) {
                knownByChannelId[ch.id] = known
            } else {
                val candidate = extractFallbackBrand(ch.name)
                if (candidate != null) {
                    val key = candidate.lowercase(Locale.US)
                    fallbackByChannelId[ch.id] = key
                    fallbackCounts[key] = (fallbackCounts[key] ?: 0) + 1
                    fallbackDisplay.putIfAbsent(key, candidate)
                }
            }
        }

        val resolvedByChannelId = HashMap<String, String>(channels.size)
        val countsByBrand = LinkedHashMap<String, Int>()

        for (ch in channels) {
            val brand = knownByChannelId[ch.id]
                ?: fallbackByChannelId[ch.id]?.let { key ->
                    if ((fallbackCounts[key] ?: 0) >= 2) fallbackDisplay[key] else null
                }
                ?: TvBrandIndex.OTHER_BRAND
            resolvedByChannelId[ch.id] = brand
            countsByBrand[brand] = (countsByBrand[brand] ?: 0) + 1
        }

        val sortedCategories = countsByBrand.entries
            .map { (name, count) -> TvBrandCategory(name = name, count = count) }
            .sortedWith(
                compareBy<TvBrandCategory> { it.name == TvBrandIndex.OTHER_BRAND }
                    .thenByDescending { it.count }
                    .thenByDescending { priorityByBrand[it.name] ?: 0 }
                    .thenBy { it.name.lowercase(Locale.US) }
            )

        return TvBrandIndex(
            categories = sortedCategories,
            brandByChannelId = resolvedByChannelId
        )
    }

    private fun stripLeadingPrefixes(raw: String): String {
        var text = raw.trim()
        repeat(3) {
            val stripped = leadingRegionPrefixRegex.replace(text, "").trim()
            if (stripped == text) return@repeat
            text = stripped
        }
        return text
    }

    internal fun extractFallbackBrand(rawName: String): String? {
        var text = stripLeadingPrefixes(rawName)
        text = bracketNoiseRegex.replace(text, " ")
        // Skip live-event placeholder names like "Arsenal vs Chelsea"
        if (Regex("""\bvs\.?\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            return null
        }
        text = text.replace(Regex("""[|/:•]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (text.isBlank()) return null

        val rawTokens = text.split(' ').filter { it.isNotBlank() }.toMutableList()
        // Drop trailing numbers and quality/region tags
        while (rawTokens.isNotEmpty()) {
            val lastLower = rawTokens.last().lowercase(Locale.US).trimEnd('+', '-')
            val isNumeric = lastLower.all { it.isDigit() }
            if (isNumeric || lastLower in trailingNoiseTokens) {
                rawTokens.removeAt(rawTokens.lastIndex)
            } else {
                break
            }
        }
        if (rawTokens.isEmpty()) return null

        // Keep at most 2 concise words for a clean brand chip (e.g. "Azam Sports", "SABC Sport")
        val concise = rawTokens.take(2).joinToString(" ").trim()
        if (concise.length < 2 || concise.length > 22) return null
        if (concise.all { it.isDigit() }) return null
        return concise
    }
}
