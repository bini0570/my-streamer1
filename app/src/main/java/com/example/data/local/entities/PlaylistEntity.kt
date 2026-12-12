package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sourceType: String, // "BUNDLED" or "CUSTOM_URL"
    val sourceLabel: String,
    val checksumSha256: String,
    val assetVersion: Int,
    val epgUrl: String?,
    val channelCount: Int,
    val isActive: Boolean,
    val importedAtEpochMs: Long
) {
    companion object {
        const val BUNDLED_BUILTIN_ID = "bundled_builtin_playlist"
        const val SOURCE_BUNDLED = "BUNDLED"
        const val SOURCE_CUSTOM_URL = "CUSTOM_URL"
    }
}
