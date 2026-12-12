package com.example.data.epg

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.GZIPInputStream

/**
 * Low-memory, title-only streaming XMLTV pull parser (supports plain .xml and .xml.gz).
 * - Uses Android's native Expat-backed XmlPullParser for minimal GC pressure.
 * - Immediately skips <channel> elements, non-matching <programme> elements, and heavy tags
 *   like <desc>, <credits>, <icon>, and <category>.
 * - Uses a fast zero-regex timestamp parser for standard XMLTV dates.
 */
object XmltvParser {

    fun parseStream(
        rawStream: InputStream,
        allowedChannelKeys: Set<String>,
        windowStartMs: Long,
        windowEndMs: Long
    ): List<EpgProgramme> {
        if (allowedChannelKeys.isEmpty()) return emptyList()

        val buffered = if (rawStream.markSupported()) {
            rawStream
        } else {
            BufferedInputStream(rawStream, 32 * 1024)
        }
        val xmlStream = unwrapGzipIfNeeded(buffered)

        val parser = Xml.newPullParser().apply {
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false) }
            setInput(xmlStream, "UTF-8")
        }

        val results = ArrayList<EpgProgramme>(256)
        var eventType = parser.eventType

        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                val tagName = parser.name
                if (tagName.equals("programme", ignoreCase = true)) {
                    val chRaw = parser.getAttributeValue(null, "channel")
                    val matchedKey = if (chRaw != null) {
                        findAllowedKey(chRaw, allowedChannelKeys)
                    } else null

                    if (matchedKey == null) {
                        skipElement(parser)
                        eventType = parser.next()
                        continue
                    }

                    val startMs = parseXmltvTimestamp(parser.getAttributeValue(null, "start"))
                    if (startMs == null) {
                        skipElement(parser)
                        eventType = parser.next()
                        continue
                    }
                    val stopMs = parseXmltvTimestamp(parser.getAttributeValue(null, "stop"))
                        ?: (startMs + DEFAULT_PROGRAMME_DURATION_MS)

                    if (stopMs < windowStartMs || startMs > windowEndMs) {
                        skipElement(parser)
                        eventType = parser.next()
                        continue
                    }

                    // Matching programme inside time window — read ONLY <title> and <sub-title>
                    var title: String? = null
                    var subTitle: String? = null
                    var innerEvent = parser.next()
                    while (!(innerEvent == XmlPullParser.END_TAG && parser.name.equals("programme", ignoreCase = true)) &&
                        innerEvent != XmlPullParser.END_DOCUMENT
                    ) {
                        if (innerEvent == XmlPullParser.START_TAG) {
                            val child = parser.name
                            when {
                                title == null && child.equals("title", ignoreCase = true) -> {
                                    title = parser.nextText().trim().takeIf { it.isNotEmpty() }
                                }
                                subTitle == null && child.equals("sub-title", ignoreCase = true) -> {
                                    subTitle = parser.nextText().trim().takeIf { it.isNotEmpty() }
                                }
                                else -> skipElement(parser)
                            }
                        }
                        innerEvent = parser.next()
                    }

                    if (title != null) {
                        val combinedTitle = if (subTitle != null && !title.contains(subTitle, ignoreCase = true)) {
                            "$title: $subTitle"
                        } else {
                            title
                        }
                        results.add(
                            EpgProgramme(
                                channelKey = matchedKey,
                                title = combinedTitle,
                                description = null,
                                startEpochMs = startMs,
                                stopEpochMs = stopMs
                            )
                        )
                    }
                } else if (tagName.equals("channel", ignoreCase = true)) {
                    skipElement(parser)
                }
            }
            eventType = parser.next()
        }

        return results
    }

    private fun findAllowedKey(rawChannel: String, allowedKeys: Set<String>): String? {
        val norm = rawChannel.trim().lowercase()
        if (norm.isEmpty()) return null
        if (norm in allowedKeys) return norm
        val atIdx = norm.lastIndexOf('@')
        if (atIdx > 0) {
            val stripped = norm.substring(0, atIdx).trim()
            if (stripped in allowedKeys) return stripped
        }
        return null
    }

    private fun skipElement(parser: XmlPullParser) {
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }

    /**
     * Fast zero-regex parser for XMLTV timestamps:
     * - "20261208200000 +0000"
     * - "20261208220000 +0200"
     * - "20261208200000 Z"
     * - "20261208200000" (assumed UTC)
     */
    fun parseXmltvTimestamp(raw: String?): Long? {
        if (raw == null) return null
        val len = raw.length
        var start = 0
        while (start < len && raw[start] == ' ') start++
        if (len - start < 14) {
            return runCatching { Instant.parse(raw.trim()).toEpochMilli() }.getOrNull()
        }

        val year = parseDigits(raw, start, 4) ?: return null
        val month = parseDigits(raw, start + 4, 2) ?: return null
        val day = parseDigits(raw, start + 6, 2) ?: return null
        val hour = parseDigits(raw, start + 8, 2) ?: return null
        val minute = parseDigits(raw, start + 10, 2) ?: return null
        val second = parseDigits(raw, start + 12, 2) ?: return null

        var offsetSeconds = 0
        var i = start + 14
        while (i < len && raw[i] == ' ') i++
        if (i < len) {
            val signChar = raw[i]
            if ((signChar == '+' || signChar == '-') && i + 5 <= len) {
                val offH = parseDigits(raw, i + 1, 2)
                val offM = parseDigits(raw, i + 3, 2)
                if (offH != null && offM != null) {
                    val total = offH * 3600 + offM * 60
                    offsetSeconds = if (signChar == '-') -total else total
                }
            }
        }

        return runCatching {
            val ldt = LocalDateTime.of(year, month, day, hour, minute, second)
            ldt.toEpochSecond(ZoneOffset.ofTotalSeconds(offsetSeconds)) * 1000L
        }.getOrNull()
    }

    private fun parseDigits(s: String, start: Int, count: Int): Int? {
        var value = 0
        for (k in 0 until count) {
            val c = s[start + k]
            if (c < '0' || c > '9') return null
            value = value * 10 + (c - '0')
        }
        return value
    }

    private fun unwrapGzipIfNeeded(stream: InputStream): InputStream {
        stream.mark(2)
        val b0 = stream.read()
        val b1 = stream.read()
        stream.reset()
        return if (b0 == 0x1F && b1 == 0x8B) {
            GZIPInputStream(stream, 32 * 1024)
        } else {
            stream
        }
    }

    private const val DEFAULT_PROGRAMME_DURATION_MS = 2 * 60 * 60 * 1000L
}
