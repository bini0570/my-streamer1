package com.example.data.playlist

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest

data class ParsedChannel(
    val name: String,
    val streamUrl: String,
    val logoUrl: String?,
    val groupTitle: String,
    val tvgId: String?,
    val tvgName: String?,
    val headers: Map<String, String>,
    val sortOrder: Int
)

data class ParsedPlaylist(
    val title: String?,
    val epgUrl: String?,
    val channels: List<ParsedChannel>,
    val skippedMalformedCount: Int,
    val skippedDuplicateCount: Int
)

object M3UParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"""")
    private val supportedSchemes = setOf("http", "https", "rtmp", "rtmps", "rtsp", "mms", "mmsh")

    fun parse(inputStream: InputStream): ParsedPlaylist {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
        return parseLines(reader.lineSequence())
    }

    fun parse(
        inputStream: InputStream,
        totalBytes: Long,
        onFraction: (Float) -> Unit
    ): ParsedPlaylist {
        if (totalBytes <= 0L) {
            return parse(inputStream)
        }
        val counting = object : FilterInputStream(inputStream) {
            private var bytesRead = 0L
            private var lastPercent = -1

            private fun notifyDelta(count: Int) {
                if (count <= 0) return
                bytesRead += count
                val pct = ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100)
                if (pct != lastPercent) {
                    lastPercent = pct
                    onFraction(pct / 100f)
                }
            }

            override fun read(): Int {
                val b = super.read()
                if (b != -1) notifyDelta(1)
                return b
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val n = super.read(b, off, len)
                if (n > 0) notifyDelta(n)
                return n
            }
        }
        val reader = BufferedReader(InputStreamReader(counting, Charsets.UTF_8), 16 * 1024)
        return parseLines(reader.lineSequence())
    }

    fun parseText(content: String): ParsedPlaylist {
        return parseLines(content.lineSequence())
    }

    fun parseLines(lines: Sequence<String>): ParsedPlaylist {
        var playlistTitle: String? = null
        var epgUrl: String? = null

        var pendingName: String? = null
        var pendingTvgId: String? = null
        var pendingTvgName: String? = null
        var pendingLogo: String? = null
        var pendingGroup: String? = null
        val pendingHeaders = linkedMapOf<String, String>()

        val seenUrls = HashSet<String>()
        val channels = ArrayList<ParsedChannel>(256)
        var skippedMalformed = 0
        var skippedDuplicate = 0
        var sortOrder = 0

        fun resetPending() {
            pendingName = null
            pendingTvgId = null
            pendingTvgName = null
            pendingLogo = null
            pendingGroup = null
            pendingHeaders.clear()
        }

        for (rawLine in lines) {
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    val attrs = extractAttributes(line)
                    epgUrl = attrs["url-tvg"]?.takeIf { it.isNotBlank() }
                        ?: attrs["x-tvg-url"]?.takeIf { it.isNotBlank() }
                }

                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    playlistTitle = line.substringAfter(':').trim().takeIf { it.isNotBlank() }
                }

                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val attrs = extractAttributes(line)
                    pendingTvgId = attrs["tvg-id"]?.trim()?.takeIf { it.isNotBlank() }
                    pendingTvgName = attrs["tvg-name"]?.trim()?.takeIf { it.isNotBlank() }
                    pendingLogo = sanitizeUrl(attrs["tvg-logo"])
                    pendingGroup = normalizeGroupTitle(attrs["group-title"])

                    // Extract user-agent/referrer/origin if placed as EXTINF attributes
                    (attrs["http-user-agent"] ?: attrs["user-agent"])
                        ?.let(::stripWrappingQuotes)
                        ?.takeIf { it.isNotBlank() }
                        ?.let { pendingHeaders["User-Agent"] = it }
                    (attrs["http-referrer"] ?: attrs["http-referer"] ?: attrs["referer"])
                        ?.let(::stripWrappingQuotes)
                        ?.takeIf { it.isNotBlank() }
                        ?.let { pendingHeaders["Referer"] = it }
                    (attrs["http-origin"] ?: attrs["origin"])
                        ?.let(::stripWrappingQuotes)
                        ?.takeIf { it.isNotBlank() }
                        ?.let { pendingHeaders["Origin"] = it }

                    // Robustly extract display title after the last unquoted comma
                    // (handles malformed lines containing extra commas inside metadata)
                    pendingName = extractExtInfTitle(line)
                        ?.takeIf { it.isNotBlank() }
                        ?: pendingTvgName
                }

                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grp = normalizeGroupTitle(line.substringAfter(':'))
                    if (pendingGroup.isNullOrBlank()) {
                        pendingGroup = grp
                    }
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    parseExtVlcOpt(line.substringAfter(':').trim(), pendingHeaders)
                }

                line.startsWith("#EXTHTTP:", ignoreCase = true) -> {
                    parseExtHttp(line.substringAfter(':').trim(), pendingHeaders)
                }

                line.startsWith("#") -> {
                    // Ignore unknown/comment directives safely
                }

                else -> {
                    val (cleanUrl, pipeHeaders) = splitPipeHeaders(line)
                    if (!isValidStreamUrl(cleanUrl)) {
                        skippedMalformed++
                        resetPending()
                        continue
                    }

                    if (!seenUrls.add(cleanUrl)) {
                        skippedDuplicate++
                        resetPending()
                        continue
                    }

                    val mergedHeaders = linkedMapOf<String, String>()
                    mergedHeaders.putAll(pendingHeaders)
                    mergedHeaders.putAll(pipeHeaders)

                    val channelName = pendingName
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: deriveFallbackName(cleanUrl, sortOrder + 1)

                    val group = pendingGroup?.takeIf { it.isNotBlank() } ?: "Uncategorized"

                    channels.add(
                        ParsedChannel(
                            name = channelName,
                            streamUrl = cleanUrl,
                            logoUrl = pendingLogo,
                            groupTitle = group,
                            tvgId = pendingTvgId,
                            tvgName = pendingTvgName,
                            headers = mergedHeaders,
                            sortOrder = sortOrder++
                        )
                    )
                    resetPending()
                }
            }
        }

        return ParsedPlaylist(
            title = playlistTitle,
            epgUrl = epgUrl,
            channels = channels,
            skippedMalformedCount = skippedMalformed,
            skippedDuplicateCount = skippedDuplicate
        )
    }

    fun encodeHeaders(headers: Map<String, String>): String {
        if (headers.isEmpty()) return "{}"
        return runCatching { json.encodeToString(headers) }.getOrDefault("{}")
    }

    fun decodeHeaders(headersJson: String): Map<String, String> {
        if (headersJson.isBlank() || headersJson == "{}") return emptyMap()
        return runCatching {
            val obj = json.parseToJsonElement(headersJson) as? JsonObject ?: return emptyMap()
            obj.mapNotNull { (k, v) ->
                val value = v.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }
                if (value != null) k to value else null
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun stableChannelId(playlistId: String, streamUrl: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$playlistId|$streamUrl".toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun extractAttributes(line: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        for (match in attrRegex.findAll(line)) {
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2].trim()
            if (value.isNotEmpty()) {
                map[key] = value
            }
        }
        return map
    }

    private fun extractExtInfTitle(line: String): String? {
        // Walk characters tracking quotes; record the last comma outside quotes.
        // If quotes are imbalanced (malformed line like line 58), fall back to lastIndexOf(',').
        var inQuotes = false
        var lastUnquotedComma = -1
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) lastUnquotedComma = i
            }
        }
        val splitIdx = if (!inQuotes && lastUnquotedComma >= 0) {
            lastUnquotedComma
        } else {
            line.lastIndexOf(',')
        }
        if (splitIdx < 0 || splitIdx >= line.length - 1) return null
        return line.substring(splitIdx + 1).trim()
    }

    private fun parseExtVlcOpt(opt: String, target: MutableMap<String, String>) {
        val eqIdx = opt.indexOf('=')
        if (eqIdx <= 0) return
        val key = opt.substring(0, eqIdx).trim().lowercase()
        val value = stripWrappingQuotes(opt.substring(eqIdx + 1))
        if (value.isEmpty()) return
        when (key) {
            "http-user-agent", "user-agent" -> target["User-Agent"] = value
            "http-referrer", "http-referer", "referer" -> target["Referer"] = value
            "http-origin", "origin" -> target["Origin"] = value
            "http-cookie", "cookie" -> target["Cookie"] = value
        }
    }

    private fun parseExtHttp(rawJson: String, target: MutableMap<String, String>) {
        runCatching {
            val element = json.parseToJsonElement(rawJson) as? JsonObject ?: return
            for ((k, v) in element) {
                val value = stripWrappingQuotes(v.jsonPrimitive.contentOrNull.orEmpty())
                if (value.isNotEmpty()) {
                    target[normalizeHeaderName(k.trim())] = value
                }
            }
        }
    }

    private fun splitPipeHeaders(rawUrl: String): Pair<String, Map<String, String>> {
        val pipeIdx = rawUrl.indexOf('|')
        if (pipeIdx < 0) return sanitizeStreamUrl(rawUrl) to emptyMap()
        val baseUrl = sanitizeStreamUrl(rawUrl.substring(0, pipeIdx))
        val headerPart = rawUrl.substring(pipeIdx + 1).trim()
        val headers = linkedMapOf<String, String>()
        headerPart.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = pair.substring(0, eq).trim()
                val rawVal = pair.substring(eq + 1).trim()
                val decoded = runCatching {
                    URLDecoder.decode(rawVal.replace("+", "%2B"), "UTF-8")
                }.getOrDefault(rawVal)
                val v = stripWrappingQuotes(decoded)
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    headers[normalizeHeaderName(k)] = v
                }
            }
        }
        return baseUrl to headers
    }

    private fun normalizeHeaderName(key: String): String = when (key.lowercase()) {
        "user-agent", "http-user-agent" -> "User-Agent"
        "referer", "referrer", "http-referer", "http-referrer" -> "Referer"
        "origin", "http-origin" -> "Origin"
        "cookie", "http-cookie" -> "Cookie"
        "authorization" -> "Authorization"
        else -> key
    }

    private fun stripWrappingQuotes(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2) {
            val first = trimmed.first()
            val last = trimmed.last()
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return trimmed.substring(1, trimmed.length - 1).trim()
            }
        }
        return trimmed
    }

    private fun sanitizeStreamUrl(raw: String): String {
        return raw.trim()
            .trim('\uFEFF', '\u200B', '"', '\'')
            .trim()
    }

    private fun normalizeGroupTitle(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return if (parts.isEmpty()) null else parts.joinToString(" · ")
    }

    private fun sanitizeUrl(raw: String?): String? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) trimmed else null
    }

    private fun isValidStreamUrl(url: String): Boolean {
        if (url.length < 8 || url.any { it.isWhitespace() }) return false
        return runCatching {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase() ?: return false
            val authority = uri.host?.takeIf { it.isNotBlank() }
                ?: uri.rawAuthority?.takeIf { it.isNotBlank() }
            scheme in supportedSchemes && authority != null
        }.getOrDefault(
            url.startsWith("http://", ignoreCase = true) ||
                url.startsWith("https://", ignoreCase = true)
        )
    }

    private fun deriveFallbackName(url: String, index: Int): String {
        val segment = url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
        return segment.takeIf { it.isNotBlank() && it.length <= 40 } ?: "Channel $index"
    }
}
