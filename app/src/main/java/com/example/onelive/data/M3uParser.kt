package com.example.onelive.data

import java.security.MessageDigest
import java.util.Locale

data class ParsedM3uChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String?,
    val groupTitle: String,
    val countryCode: String,
    val tvgId: String,
    val tvgName: String,
    val headersMap: Map<String, String>,
    val brandTag: String,
    val isWebFeed: Boolean
)

object M3uParser {
    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    fun isWebPageFeedUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("dailymotion.com/") ||
            lower.contains("youtube.com/") ||
            lower.contains("youtu.be/") ||
            lower.contains("twitch.tv/")
    }

    fun parse(content: String, playlistId: String): List<ParsedM3uChannel> {
        val result = ArrayList<ParsedM3uChannel>(512)
        val seenKeys = HashSet<String>(512)

        var pendingName = ""
        var pendingTvgId = ""
        var pendingTvgName = ""
        var pendingLogo: String? = null
        var pendingGroup = ""
        var pendingCountry = ""
        val pendingHeaders = LinkedHashMap<String, String>()

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> Unit

                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    pendingName = ""
                    pendingTvgId = ""
                    pendingTvgName = ""
                    pendingLogo = null
                    pendingGroup = ""
                    pendingCountry = ""

                    val commaIdx = findTitleCommaIndex(line)
                    val headerPart = if (commaIdx >= 0) line.substring(0, commaIdx) else line
                    pendingName = if (commaIdx >= 0) line.substring(commaIdx + 1).trim() else ""

                    attrRegex.findAll(headerPart).forEach { m ->
                        val key = m.groupValues[1].lowercase(Locale.US)
                        val value = m.groupValues[2].trim()
                        when (key) {
                            "tvg-id" -> pendingTvgId = value
                            "tvg-name" -> pendingTvgName = value
                            "tvg-logo" -> pendingLogo = value.ifBlank { null }
                            "group-title" -> pendingGroup = value
                            "tvg-country" -> pendingCountry = value.uppercase(Locale.US)
                        }
                    }
                    if (pendingName.isBlank()) {
                        pendingName = pendingTvgName.ifBlank { "Live Channel" }
                    }
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':', "").trim()
                    val eqIdx = opt.indexOf('=')
                    if (eqIdx > 0) {
                        val k = opt.substring(0, eqIdx).trim().lowercase(Locale.US)
                        val v = opt.substring(eqIdx + 1).trim()
                        if (v.isNotEmpty()) {
                            when (k) {
                                "http-user-agent" -> pendingHeaders["User-Agent"] = v
                                "http-referrer", "http-referer" -> pendingHeaders["Referer"] = v
                                "http-origin" -> pendingHeaders["Origin"] = v
                            }
                        }
                    }
                }

                line.startsWith("#") -> Unit

                else -> {
                    val (cleanUrl, inlineHeaders) = splitPipeHeaders(line)
                    if (cleanUrl.startsWith("http://", ignoreCase = true) ||
                        cleanUrl.startsWith("https://", ignoreCase = true) ||
                        cleanUrl.startsWith("rtsp://", ignoreCase = true) ||
                        cleanUrl.startsWith("rtmp://", ignoreCase = true)
                    ) {
                        val mergedHeaders = LinkedHashMap<String, String>(pendingHeaders)
                        mergedHeaders.putAll(inlineHeaders)

                        val channelName = pendingName.ifBlank { extractNameFromUrl(cleanUrl) }
                        val dedupeKey = "$playlistId|$cleanUrl"
                        if (seenKeys.add(dedupeKey)) {
                            val group = resolveDisplayGroup(
                                explicitGroup = pendingGroup,
                                country = pendingCountry,
                                name = channelName
                            )
                            result += ParsedM3uChannel(
                                id = stableId("${playlistId}_$cleanUrl"),
                                name = channelName,
                                streamUrl = cleanUrl,
                                logoUrl = pendingLogo,
                                groupTitle = group,
                                countryCode = pendingCountry,
                                tvgId = pendingTvgId,
                                tvgName = pendingTvgName.ifBlank { channelName },
                                headersMap = mergedHeaders,
                                brandTag = detectNetworkBrand(channelName, pendingCountry),
                                isWebFeed = isWebPageFeedUrl(cleanUrl)
                            )
                        }
                    }
                    pendingName = ""
                    pendingHeaders.clear()
                }
            }
        }
        return result
    }

    private fun findTitleCommaIndex(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun splitPipeHeaders(rawUrl: String): Pair<String, Map<String, String>> {
        val pipeIdx = rawUrl.indexOf('|')
        if (pipeIdx <= 0) return rawUrl to emptyMap()
        val url = rawUrl.substring(0, pipeIdx).trim()
        val headerSpec = rawUrl.substring(pipeIdx + 1).trim()
        val map = LinkedHashMap<String, String>()
        headerSpec.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val rawK = pair.substring(0, eq).trim().lowercase(Locale.US)
                val v = pair.substring(eq + 1).trim()
                if (v.isNotEmpty()) {
                    when (rawK) {
                        "user-agent", "ua" -> map["User-Agent"] = v
                        "referer", "referrer" -> map["Referer"] = v
                        "origin" -> map["Origin"] = v
                        "cookie" -> map["Cookie"] = v
                    }
                }
            }
        }
        return url to map
    }

    private fun extractNameFromUrl(url: String): String {
        val last = url.substringAfterLast('/').substringBefore('?').substringBefore('.')
        return last.ifBlank { "Live Stream" }
    }

    private fun resolveDisplayGroup(explicitGroup: String, country: String, name: String): String {
        if (explicitGroup.isNotBlank() && !explicitGroup.equals("Sports", ignoreCase = true)) {
            return explicitGroup
        }
        val brand = detectNetworkBrand(name, country)
        if (brand != "Sports World") return brand
        if (country.isNotBlank()) return "Region · $country"
        return explicitGroup.ifBlank { "Live TV" }
    }

    fun detectNetworkBrand(name: String, countryCode: String): String {
        val lower = name.lowercase(Locale.US)
        return when {
            lower.contains("sky sports") || lower.contains("sky sport") -> "Sky Sports"
            lower.contains("bein") -> "beIN Sports"
            lower.contains("tnt sports") || lower.contains("bt sport") -> "TNT Sports"
            lower.contains("espn") -> "ESPN"
            lower.contains("dazn") -> "DAZN"
            lower.contains("supersport") -> "SuperSport"
            lower.contains("canal+") || lower.contains("canal plus") -> "Canal+"
            lower.contains("arena sport") -> "Arena Sport"
            lower.contains("sport tv") || lower.contains("sporttv") -> "Sport TV"
            lower.contains("movistar") || lower.contains("vamos") -> "Movistar"
            lower.contains("pluto") -> "Pluto TV"
            lower.contains("fifa+") || lower.contains("fifa plus") -> "FIFA+"
            lower.contains("nbc") || lower.contains("peacock") || lower.contains("cbs") ||
                lower.contains("fox") || lower.contains("usa network") || lower.contains("fs1") -> "US Networks"
            lower.contains("tv") && (lower.contains("fc") || lower.contains("united") ||
                lower.contains("madrid") || lower.contains("barça") || lower.contains("chelsea") ||
                lower.contains("arsenal") || lower.contains("inter") || lower.contains("milan") ||
                lower.contains("liverpool") || lower.contains("benfica") || lower.contains("porto")) -> "Club TV"
            countryCode == "US" -> "USA"
            countryCode in setOf("GB", "UK", "IE") -> "UK & IE"
            countryCode == "IT" -> "Italy"
            countryCode == "ES" -> "Spain"
            countryCode == "FR" -> "France"
            countryCode == "DE" -> "Germany"
            countryCode in setOf("SA", "AE", "QA", "EG", "MA", "KW", "BH") -> "MENA"
            else -> "Sports World"
        }
    }

    fun stableId(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
