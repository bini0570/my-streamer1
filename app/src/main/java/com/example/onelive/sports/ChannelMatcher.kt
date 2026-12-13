package com.example.onelive.sports

import com.example.onelive.data.ChannelEntity
import java.util.Locale

object SmartChannelMatcher {

    fun matchAll(
        matches: List<LiveMatch>,
        channels: List<ChannelEntity>
    ): Map<String, List<ChannelEntity>> {
        if (matches.isEmpty() || channels.isEmpty()) return emptyMap()
        val playable = channels.filter { !it.isOffline }
        val result = HashMap<String, List<ChannelEntity>>(matches.size)

        val normalizedChannels = playable.map { ch ->
            ch to normalize("${ch.name} ${ch.tvgName} ${ch.brandTag}")
        }

        for (m in matches) {
            val keywords = buildKeywords(m)
            if (keywords.isEmpty()) continue
            val matched = ArrayList<Pair<ChannelEntity, Int>>(6)
            for ((ch, chNorm) in normalizedChannels) {
                var score = 0
                for ((kw, weight) in keywords) {
                    if (chNorm.contains(kw)) {
                        score += weight
                    }
                }
                if (score > 0) {
                    matched += ch to score
                }
            }
            if (matched.isNotEmpty()) {
                result[m.id] = matched
                    .sortedWith(
                        compareByDescending<Pair<ChannelEntity, Int>> { it.first.isFavorite }
                            .thenByDescending { it.second }
                            .thenBy { it.first.sortOrder }
                    )
                    .map { it.first }
                    .take(8)
            }
        }
        return result
    }

    private fun buildKeywords(match: LiveMatch): List<Pair<String, Int>> {
        val list = ArrayList<Pair<String, Int>>(8)
        for (raw in match.broadcastNames) {
            val n = normalize(raw)
            if (n.length >= 3) {
                list += n to 10
                when {
                    n.contains("peacock") || n.contains("usa") || n.contains("nbc") -> {
                        list += "nbc" to 6
                        list += "sky sports" to 4
                    }
                    n.contains("espn") -> list += "espn" to 8
                    n.contains("paramount") || n.contains("cbs") -> {
                        list += "cbs" to 7
                        list += "tnt sports" to 5
                    }
                    n.contains("bein") -> list += "bein" to 9
                }
            }
        }

        // Fallback regional broadcaster mapping by league
        val leagueLower = match.leagueName.lowercase(Locale.US)
        val slugLower = match.leagueSlug.lowercase(Locale.US)
        when {
            slugLower == "eng.1" || leagueLower.contains("premier league") -> {
                list += "sky sports premier" to 6
                list += "sky sports main" to 5
                list += "tnt sports" to 5
                list += "supersport premier" to 5
                list += "bein sports" to 4
            }
            slugLower == "uefa.champions" || leagueLower.contains("champions league") -> {
                list += "tnt sports" to 6
                list += "bein sports" to 5
                list += "canal+" to 4
                list += "dazn" to 4
                list += "movistar" to 4
            }
            slugLower == "esp.1" || leagueLower.contains("la liga") -> {
                list += "dazn laliga" to 6
                list += "movistar" to 5
                list += "espn" to 4
                list += "bein" to 4
            }
            slugLower == "ita.1" || leagueLower.contains("serie a") -> {
                list += "dazn" to 5
                list += "tnt sports" to 4
                list += "inter tv" to 3
            }
            slugLower == "ger.1" || leagueLower.contains("bundesliga") -> {
                list += "sky sport bundesliga" to 6
                list += "dazn" to 4
                list += "espn" to 4
            }
            slugLower == "nba" || leagueLower == "nba" -> {
                list += "nba tv" to 7
                list += "espn" to 6
                list += "tnt" to 5
                list += "bein" to 4
            }
        }

        val homeKey = normalize(match.home.name)
        val awayKey = normalize(match.away.name)
        if (homeKey.length >= 4) list += "$homeKey tv" to 8
        if (awayKey.length >= 4) list += "$awayKey tv" to 8
        return list.distinctBy { it.first }
    }

    private fun normalize(input: String): String {
        return input.lowercase(Locale.US).replace(Regex("[^a-z0-9+ ]"), " ").replace(Regex("\\s+"), " ").trim()
    }
}
