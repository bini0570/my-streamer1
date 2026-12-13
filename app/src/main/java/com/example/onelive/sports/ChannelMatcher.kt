package com.example.onelive.sports

import com.example.onelive.data.ChannelEntity
import com.example.onelive.tvguide.SavedGuideEntry
import com.example.onelive.tvguide.TeamNameNormalizer
import java.util.Locale

object SmartChannelMatcher {

    fun resolveGuideForMatch(
        match: LiveMatch,
        guideByKey: Map<String, SavedGuideEntry>
    ): SavedGuideEntry? {
        if (guideByKey.isEmpty()) return null
        val exactKey = TeamNameNormalizer.matchKey(match.home.name, match.away.name)
        guideByKey[exactKey]?.let { return it }

        val homeToks = tokensOf(match.home.name)
        val awayToks = tokensOf(match.away.name)
        if (homeToks.isEmpty() || awayToks.isEmpty()) return null

        for (entry in guideByKey.values) {
            val eh = tokensOf(entry.homeTeam)
            val ea = tokensOf(entry.awayTeam)
            if (teamsMatch(homeToks, eh) && teamsMatch(awayToks, ea)) {
                return entry
            }
        }
        return null
    }

    fun matchAll(
        matches: List<LiveMatch>,
        channels: List<ChannelEntity>,
        guideByKey: Map<String, SavedGuideEntry> = emptyMap()
    ): Map<String, List<ChannelEntity>> {
        if (matches.isEmpty() || channels.isEmpty()) return emptyMap()
        val playable = channels.filter { !it.isOffline && !it.isWebFeed }
        val result = HashMap<String, List<ChannelEntity>>(matches.size)

        val normalizedChannels = playable.map { ch ->
            ch to normalize("${ch.name} ${ch.tvgName} ${ch.brandTag}")
        }

        for (m in matches) {
            val guideEntry = resolveGuideForMatch(m, guideByKey)
            val allBroadcasters = (m.broadcastNames + guideEntry?.channels.orEmpty()).distinct()
            val keywords = buildKeywords(m, allBroadcasters)
            if (keywords.isEmpty()) continue

            val matched = ArrayList<Pair<ChannelEntity, Int>>(12)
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
                    .take(12)
            }
        }
        return result
    }

    private fun buildKeywords(match: LiveMatch, broadcasters: List<String>): List<Pair<String, Int>> {
        val list = ArrayList<Pair<String, Int>>(16)
        for (raw in broadcasters) {
            val n = normalize(raw)
            if (n.length < 3) continue
            list += n to 12

            // Expand regional TV guide network aliases to match M3U channel names
            when {
                n.contains("supersport") || n.contains("dstv") -> {
                    list += "supersport" to 8
                }
                n.contains("sky sports") || n.contains("sky sport") -> {
                    list += "sky sports" to 7
                    list += "sky sport" to 6
                }
                n.contains("tnt sports") || n.contains("bt sport") -> {
                    list += "tnt sports" to 8
                }
                n.contains("bein") -> {
                    list += "bein sports" to 8
                    list += "bein" to 5
                }
                n.contains("dazn") -> {
                    list += "dazn" to 8
                }
                n.contains("movistar") || n.contains("laliga tv") -> {
                    list += "movistar" to 8
                    list += "laliga" to 6
                }
                n.contains("canal") -> {
                    list += "canal+" to 8
                    list += "canal plus" to 7
                }
                n.contains("arena sport") -> {
                    list += "arena sport" to 8
                }
                n.contains("sport tv") || n.contains("sporttv") -> {
                    list += "sport tv" to 8
                }
                n.contains("viaplay") || n.contains("v sport") -> {
                    list += "viaplay" to 8
                    list += "v sport" to 6
                }
                n.contains("espn") -> {
                    list += "espn" to 8
                }
                n.contains("peacock") || n.contains("usa network") || n.contains("nbc") -> {
                    list += "nbc" to 6
                    list += "usa network" to 6
                }
                n.contains("paramount") || n.contains("cbs") -> {
                    list += "cbs" to 7
                }
                n.contains("premier sports") -> {
                    list += "premier sports" to 8
                }
                n.contains("ziggo") -> list += "ziggo" to 8
                n.contains("eleven") -> list += "eleven" to 7
                n.contains("cosmote") -> list += "cosmote" to 8
                n.contains("nova sports") -> list += "nova" to 6
                n.contains("ssc") -> list += "ssc" to 8
                n.contains("polsat") -> list += "polsat" to 8
                n.contains("setanta") -> list += "setanta" to 8
            }
        }

        // Fallback regional rules only when broadcasters were sparse
        if (list.isEmpty()) {
            val slugLower = match.leagueSlug.lowercase(Locale.US)
            when {
                slugLower == "eng.1" -> {
                    list += "sky sports premier" to 6
                    list += "tnt sports" to 5
                    list += "supersport premier" to 5
                }
                slugLower == "uefa.champions" -> {
                    list += "tnt sports" to 6
                    list += "bein sports" to 5
                    list += "canal+" to 4
                }
                slugLower == "esp.1" -> {
                    list += "dazn laliga" to 6
                    list += "movistar" to 5
                }
                slugLower == "ita.1" -> list += "dazn" to 5
                slugLower == "ger.1" -> list += "sky sport bundesliga" to 6
                slugLower == "fra.1" -> list += "dazn" to 5
                slugLower == "nba" -> {
                    list += "nba tv" to 7
                    list += "espn" to 6
                }
            }
        }

        val homeKey = normalize(match.home.name)
        val awayKey = normalize(match.away.name)
        if (homeKey.length >= 4) list += "$homeKey tv" to 8
        if (awayKey.length >= 4) list += "$awayKey tv" to 8
        return list.distinctBy { it.first }
    }

    private fun tokensOf(name: String): Set<String> {
        return TeamNameNormalizer.normalize(name)
            .split(' ')
            .filter { it.length >= 3 }
            .toSet()
    }

    private fun teamsMatch(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return a.intersect(b).isNotEmpty()
    }

    private fun normalize(input: String): String {
        return input.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9+ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
