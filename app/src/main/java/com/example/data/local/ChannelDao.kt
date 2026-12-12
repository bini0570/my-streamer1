package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entities.ChannelEntity
import kotlinx.coroutines.flow.Flow

data class ChannelGroupSummary(
    val groupTitle: String,
    val channelCount: Int
)

@Dao
interface ChannelDao {
    @Query(
        """
        SELECT c.* FROM channels c
        INNER JOIN playlists p ON c.playlistId = p.id
        WHERE p.isActive = 1
        ORDER BY CASE WHEN p.sourceType = 'CUSTOM_URL' THEN 0 ELSE 1 END,
                 p.importedAtEpochMs DESC,
                 c.sortOrder ASC
        """
    )
    fun observeAllActiveChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY sortOrder ASC")
    fun observeChannelsForPlaylist(playlistId: String): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY sortOrder ASC")
    suspend fun getChannelsForPlaylist(playlistId: String): List<ChannelEntity>

    @Query(
        """
        SELECT groupTitle, COUNT(*) AS channelCount
        FROM channels
        WHERE playlistId = :playlistId
        GROUP BY groupTitle
        ORDER BY MIN(sortOrder) ASC
        """
    )
    fun observeGroupSummaries(playlistId: String): Flow<List<ChannelGroupSummary>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistId = :playlistId
          AND lastPlayedAtEpochMs IS NOT NULL
        ORDER BY lastPlayedAtEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeRecentChannels(playlistId: String, limit: Int = 10): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistId = :playlistId
          AND (name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%')
        ORDER BY sortOrder ASC
        """
    )
    fun searchChannels(playlistId: String, query: String): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE id = :channelId LIMIT 1")
    suspend fun getChannelById(channelId: String): ChannelEntity?

    @Query("SELECT COUNT(*) FROM channels")
    suspend fun getTotalChannelCount(): Int

    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId")
    suspend fun getChannelCountForPlaylist(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylistId(playlistId: String)

    @Query("UPDATE channels SET lastPlayedAtEpochMs = :timestampMs, isOffline = 0 WHERE id = :channelId")
    suspend fun markPlayed(channelId: String, timestampMs: Long)

    @Query("UPDATE channels SET isOffline = :isOffline WHERE id = :channelId")
    suspend fun updateOfflineStatus(channelId: String, isOffline: Boolean)

    @Query("UPDATE channels SET isOffline = 0 WHERE playlistId = :playlistId")
    suspend fun clearOfflineFlags(playlistId: String)

    @Query("UPDATE channels SET isFavorite = :isFavorite WHERE id = :channelId")
    suspend fun setFavorite(channelId: String, isFavorite: Boolean)
}
