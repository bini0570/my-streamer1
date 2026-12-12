package com.example.data.epg

import kotlinx.serialization.Serializable

@Serializable
data class EpgProgramme(
    val channelKey: String,
    val title: String,
    val description: String? = null,
    val startEpochMs: Long,
    val stopEpochMs: Long
)

@Serializable
internal data class CachedEpgPayload(
    val playlistId: String,
    val sourceSignature: String,
    val fetchedAtEpochMs: Long,
    val programmes: List<EpgProgramme>
)

data class EpgIndex(
    val programmesByChannelKey: Map<String, List<EpgProgramme>> = emptyMap(),
    val totalProgrammes: Int = 0,
    val matchedChannelCount: Int = 0,
    val sourceUrls: List<String> = emptyList(),
    val fetchedAtEpochMs: Long? = null,
    val isSyncing: Boolean = false,
    val errorMessage: String? = null
) {
    fun programmesForChannel(tvgId: String?, tvgName: String?): List<EpgProgramme> {
        if (programmesByChannelKey.isEmpty()) return emptyList()
        val keys = EpgKeyNormalizer.candidateKeys(tvgId, tvgName)
        if (keys.isEmpty()) return emptyList()
        if (keys.size == 1) return programmesByChannelKey[keys[0]].orEmpty()
        val combined = ArrayList<EpgProgramme>()
        for (k in keys) {
            programmesByChannelKey[k]?.let { combined.addAll(it) }
        }
        return combined
    }

    fun currentProgrammeForChannel(
        tvgId: String?,
        tvgName: String?,
        nowEpochMs: Long = System.currentTimeMillis()
    ): EpgProgramme? {
        val list = programmesForChannel(tvgId, tvgName)
        if (list.isEmpty()) return null
        return list.firstOrNull { nowEpochMs in it.startEpochMs..it.stopEpochMs }
    }

    companion object {
        val EMPTY = EpgIndex()
    }
}

object EpgKeyNormalizer {
    private val qualitySuffixRegex = Regex("""@(?:sd|hd|fhd|uhd|4k|8k|lq|hq|hevc|plus)$""", RegexOption.IGNORE_CASE)

    fun normalize(raw: String?): String? {
        val trimmed = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return trimmed
    }

    fun candidateKeys(tvgId: String?, tvgName: String? = null): List<String> {
        val result = LinkedHashSet<String>(3)
        normalize(tvgId)?.let { norm ->
            result.add(norm)
            val stripped = norm.replace(qualitySuffixRegex, "").trim()
            if (stripped.isNotEmpty()) result.add(stripped)
        }
        normalize(tvgName)?.let { norm ->
            result.add(norm)
            val stripped = norm.replace(qualitySuffixRegex, "").trim()
            if (stripped.isNotEmpty()) result.add(stripped)
        }
        return result.toList()
    }

    fun splitUrlList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',', '\n', '\r', ';')
            .map { it.trim() }
            .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            .distinct()
    }
}
