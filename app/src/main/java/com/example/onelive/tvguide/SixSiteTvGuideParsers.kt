package com.example.onelive.tvguide

import java.util.Locale

object SixSiteTvGuideParsers {

    fun parseBySource(source: TvGuideSource, html: String): List<ScrapedMatchChannels> {
        if (html.isBlank()) return emptyList()
        return when (source) {
            TvGuideSource.LIVE_SOCCER_TV -> parseLiveSoccerTv(html)
            TvGuideSource.LIVE_ON_SAT -> parseLiveOnSat(html)
            TvGuideSource.LIVE_FOOTBALL_ON_TV -> parseLiveFootballOnTv(html)
            TvGuideSource.FUTBOL_EN_LA_TV -> parseFutbolEnLaTv(html)
            TvGuideSource.FUSSBALLGUCKEN -> parseFussballgucken(html)
            TvGuideSource.TV_MATCHEN -> parseTvMatchen(html)
        }
    }

    // 1. LiveSoccerTV: <tr ... class="matchrow" ... data-has-tv="1"> ... match-name-col <a>Team A vs Team B</a> ... mchannels <a>Channel</a>
    fun parseLiveSoccerTv(html: String): List<ScrapedMatchChannels> {
        val out = ArrayList<ScrapedMatchChannels>(120)
        val anchorRegex = Regex("""<div[^>]*class="match-name-col"[^>]*>.*?<a[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val chRegex = Regex("""<a[^>]*href="/channels/[^"]*"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        var idx = html.indexOf("data-has-tv=\"1\"")
        while (idx >= 0) {
            val end = html.indexOf("</tr>", idx).takeIf { it > idx } ?: break
            val row = html.substring(idx, end)
            val titleRaw = anchorRegex.find(row)?.groupValues?.getOrNull(1).orEmpty()
            val pair = TeamNameNormalizer.splitVersusTitle(titleRaw)
            if (pair != null) {
                val channels = chRegex.findAll(row)
                    .map { TeamNameNormalizer.decodeHtml(it.groupValues[1]) }
                    .filter { it.length >= 2 }
                    .distinct()
                    .toList()
                if (channels.isNotEmpty()) {
                    out += ScrapedMatchChannels(
                        matchKey = TeamNameNormalizer.matchKey(pair.first, pair.second),
                        homeTeam = pair.first,
                        awayTeam = pair.second,
                        channels = channels,
                        source = TvGuideSource.LIVE_SOCCER_TV
                    )
                }
            }
            idx = html.indexOf("data-has-tv=\"1\"", end)
        }
        return out
    }

    // 2. LiveOnSat: #ffd379 fixture bar "Home v Away" + chan_col links
    fun parseLiveOnSat(html: String): List<ScrapedMatchChannels> {
        val out = ArrayList<ScrapedMatchChannels>(120)
        val marker = "background-color:#ffd379"
        val chRegex = Regex("""class\s*=\s*["']?chan_live_(?:not_)?free["']?[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val altChRegex = Regex("""<td[^>]*class\s*=\s*["']?chan_col["']?[^>]*>.*?<a[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        var idx = html.indexOf(marker)
        while (idx >= 0) {
            val gt = html.indexOf('>', idx).takeIf { it > idx } ?: break
            val closeDiv = html.indexOf("</div>", gt).takeIf { it > gt } ?: break
            val matchTitle = TeamNameNormalizer.decodeHtml(html.substring(gt + 1, closeDiv))
            val pair = TeamNameNormalizer.splitVersusTitle(matchTitle)

            val nextIdx = html.indexOf(marker, closeDiv)
            val blockEnd = if (nextIdx > closeDiv) minOf(nextIdx, closeDiv + 8_000) else minOf(html.length, closeDiv + 8_000)
            if (pair != null && blockEnd > closeDiv) {
                val block = html.substring(closeDiv, blockEnd)
                val found = (chRegex.findAll(block) + altChRegex.findAll(block))
                    .map { TeamNameNormalizer.decodeHtml(it.groupValues[1]) }
                    .filter { it.length >= 2 && !it.startsWith("<") }
                    .distinct()
                    .toList()
                if (found.isNotEmpty()) {
                    out += ScrapedMatchChannels(
                        matchKey = TeamNameNormalizer.matchKey(pair.first, pair.second),
                        homeTeam = pair.first,
                        awayTeam = pair.second,
                        channels = found,
                        source = TvGuideSource.LIVE_ON_SAT
                    )
                }
            }
            idx = nextIdx
        }
        return out
    }

    // 3. Live-FootballOnTV: <div class="fixture"> ... fixture__teams ... channel-pill
    fun parseLiveFootballOnTv(html: String): List<ScrapedMatchChannels> {
        val out = ArrayList<ScrapedMatchChannels>(80)
        val teamsRegex = Regex("""class="fixture__teams"[^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val pillRegex = Regex("""class="channel-pill"[^>]*>(.*?)</span>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        val marker = "<div class=\"fixture\">"
        var idx = html.indexOf(marker)
        while (idx >= 0) {
            val next = html.indexOf(marker, idx + marker.length)
            val end = if (next > idx) minOf(next, idx + 2_500) else minOf(html.length, idx + 2_500)
            val block = html.substring(idx, end)
            val rawTitle = teamsRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()
            val pair = TeamNameNormalizer.splitVersusTitle(rawTitle)
            if (pair != null) {
                val channels = pillRegex.findAll(block)
                    .map { TeamNameNormalizer.decodeHtml(it.groupValues[1]) }
                    .filter { it.length >= 2 }
                    .distinct()
                    .toList()
                if (channels.isNotEmpty()) {
                    out += ScrapedMatchChannels(
                        matchKey = TeamNameNormalizer.matchKey(pair.first, pair.second),
                        homeTeam = pair.first,
                        awayTeam = pair.second,
                        channels = channels,
                        source = TvGuideSource.LIVE_FOOTBALL_ON_TV
                    )
                }
            }
            idx = next
        }
        return out
    }

    // 4. FutbolEnLaTV: <td class="canales"> ... <meta itemprop="name" content="Home - Away"/> ... <ul class="listaCanales"> <li title="Channel">
    fun parseFutbolEnLaTv(html: String): List<ScrapedMatchChannels> {
        val out = ArrayList<ScrapedMatchChannels>(100)
        val nameRegex = Regex("""itemprop="name"\s+content="([^"]+)"""", RegexOption.IGNORE_CASE)
        val chTitleRegex = Regex("""<li[^>]*title="([^"]+)"[^>]*>""", RegexOption.IGNORE_CASE)

        val marker = "class=\"canales\""
        var idx = html.indexOf(marker)
        while (idx >= 0) {
            val end = html.indexOf("</tr>", idx).takeIf { it > idx } ?: minOf(html.length, idx + 3_000)
            val block = html.substring(idx, end)
            val matchName = nameRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()
            val pair = TeamNameNormalizer.splitVersusTitle(matchName)
            val ulIdx = block.indexOf("listaCanales")
            if (pair != null && ulIdx >= 0) {
                val ulBlock = block.substring(ulIdx)
                val channels = chTitleRegex.findAll(ulBlock)
                    .map { TeamNameNormalizer.decodeHtml(it.groupValues[1]) }
                    .map { it.replace(Regex("""\([^)]*\)$"""), "").trim() }
                    .filter { it.length >= 2 && !it.contains("Ver en directo", true) }
                    .distinct()
                    .toList()
                if (channels.isNotEmpty()) {
                    out += ScrapedMatchChannels(
                        matchKey = TeamNameNormalizer.matchKey(pair.first, pair.second),
                        homeTeam = pair.first,
                        awayTeam = pair.second,
                        channels = channels,
                        source = TvGuideSource.FUTBOL_EN_LA_TV
                    )
                }
            }
            idx = html.indexOf(marker, end)
        }
        return out
    }

    // 5. Fussballgucken: id="match-..." ... team-home <a> ... team-guest <a> ... <a href="/sender/...">Channel</a>
    fun parseFussballgucken(html: String): List<ScrapedMatchChannels> {
        val out = ArrayList<ScrapedMatchChannels>(80)
        val homeRegex = Regex("""team-home[^>]*>.*?<a[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val awayRegex = Regex("""team-guest[^>]*>.*?<a[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val chRegex = Regex("""href="/sender/[^"]*"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        val marker = "id=\"match-"
        var idx = html.indexOf(marker)
        while (idx >= 0) {
            val next = html.indexOf(marker, idx + marker.length)
            val end = if (next > idx) minOf(next, idx + 3_500) else minOf(html.length, idx + 3_500)
            val block = html.substring(idx, end)
            val home = TeamNameNormalizer.decodeHtml(homeRegex.find(block)?.groupValues?.getOrNull(1).orEmpty())
            val away = TeamNameNormalizer.decodeHtml(awayRegex.find(block)?.groupValues?.getOrNull(1).orEmpty())
            if (home.isNotBlank() && away.isNotBlank()) {
                val channels = chRegex.findAll(block)
                    .map { TeamNameNormalizer.decodeHtml(it.groupValues[1]) }
                    .filter { it.length >= 2 }
                    .distinct()
                    .toList()
                if (channels.isNotEmpty()) {
                    out += ScrapedMatchChannels(
                        matchKey = TeamNameNormalizer.matchKey(home, away),
                        homeTeam = home,
                        awayTeam = away,
                        channels = channels,
                        source = TvGuideSource.FUSSBALLGUCKEN
                    )
                }
            }
            idx = next
        }
        return out
    }

    // 6. TVMatchen: rt-teams__name + match-details-channels-rt aria-label="Channel"
    fun parseTvMatchen(html: String): List<ScrapedMatchChannels> {
        val out = ArrayList<ScrapedMatchChannels>(80)
        val teamsRegex = Regex("""class="rt-teams__name"[^>]*>(.*?)</span>\s*</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val chRegex = Regex("""class="rt-channel-link"[^>]*aria-label="([^"]+)"""", RegexOption.IGNORE_CASE)

        val marker = "class=\"rt-teams__line\""
        var idx = html.indexOf(marker)
        while (idx >= 0) {
            val next = html.indexOf(marker, idx + marker.length)
            val end = if (next > idx) minOf(next, idx + 4_500) else minOf(html.length, idx + 4_500)
            val block = html.substring(idx, end)
            val rawTeams = teamsRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()
            val pair = TeamNameNormalizer.splitVersusTitle(rawTeams)
            if (pair != null) {
                val channels = chRegex.findAll(block)
                    .map { TeamNameNormalizer.decodeHtml(it.groupValues[1]) }
                    .filter { it.length >= 2 }
                    .distinct()
                    .toList()
                if (channels.isNotEmpty()) {
                    out += ScrapedMatchChannels(
                        matchKey = TeamNameNormalizer.matchKey(pair.first, pair.second),
                        homeTeam = pair.first,
                        awayTeam = pair.second,
                        channels = channels,
                        source = TvGuideSource.TV_MATCHEN
                    )
                }
            }
            idx = next
        }
        return out
    }
}
