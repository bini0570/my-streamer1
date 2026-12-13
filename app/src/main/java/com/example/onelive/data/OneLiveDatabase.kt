package com.example.onelive.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isBuiltIn DESC, updatedAtMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getPlaylist(id: String): PlaylistEntity?

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)
}

@Dao
interface ChannelDao {
    @Query(
        """
        SELECT * FROM channels
        WHERE (:includeBuiltIn = 1 OR playlistId != '${PlaylistEntity.BUILT_IN_ID}')
          AND (:hideWebFeeds = 0 OR isWebFeed = 0)
        ORDER BY isFavorite DESC, isOffline ASC, sortOrder ASC, name COLLATE NOCASE ASC
        """
    )
    fun observeChannels(includeBuiltIn: Boolean, hideWebFeeds: Boolean): Flow<List<ChannelEntity>>

    @Query("SELECT id FROM channels WHERE isFavorite = 1")
    suspend fun getFavoriteChannelIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: String)

    @Query("UPDATE channels SET isFavorite = :favorite WHERE id = :channelId")
    suspend fun setFavorite(channelId: String, favorite: Boolean)

    @Query("UPDATE channels SET isOffline = :offline WHERE id = :channelId")
    suspend fun setOffline(channelId: String, offline: Boolean)

    @Transaction
    suspend fun replacePlaylistChannels(playlistId: String, channels: List<ChannelEntity>) {
        deleteByPlaylist(playlistId)
        channels.chunked(500).forEach { batch ->
            insertAll(batch)
        }
    }
}

@Database(
    entities = [PlaylistEntity::class, ChannelEntity::class],
    version = 2,
    exportSchema = false
)
abstract class OneLiveDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun channelDao(): ChannelDao

    companion object {
        @Volatile
        private var instance: OneLiveDatabase? = null

        fun getInstance(context: Context): OneLiveDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OneLiveDatabase::class.java,
                    "onelive_db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}
