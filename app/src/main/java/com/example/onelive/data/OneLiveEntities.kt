package com.example.onelive.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sourceUrl: String?,
    val isBuiltIn: Boolean,
    val channelCount: Int,
    val updatedAtMs: Long
) {
    companion object {
        const val BUILT_IN_ID = "built_in_sports_m3u"
    }
}

@Entity(tableName = "channels")
data class ChannelEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String?,
    val groupTitle: String,
    val countryCode: String,
    val tvgId: String,
    val tvgName: String,
    val brandTag: String,
    val headersJson: String,
    val isWebFeed: Boolean = false,
    val isFavorite: Boolean = false,
    val isOffline: Boolean = false,
    val sortOrder: Int = 0
) {
    fun decodeHeaders(): Map<String, String> {
        if (headersJson.isBlank() || headersJson == "{}") return emptyMap()
        return runCatching {
            Json.decodeFromString<Map<String, String>>(headersJson)
        }.getOrDefault(emptyMap())
    }

    companion object {
        fun encodeHeaders(map: Map<String, String>): String {
            if (map.isEmpty()) return "{}"
            return Json.encodeToString(map)
        }
    }
}
