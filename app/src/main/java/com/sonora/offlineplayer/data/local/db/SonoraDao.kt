package com.sonora.offlineplayer.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SonoraDao {

    // ===== Favorites =====
    @Query("SELECT songId FROM favorites ORDER BY addedAt DESC")
    fun observeFavoriteSongIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun removeFavorite(songId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    suspend fun isFavorite(songId: Long): Boolean

    // ===== Play Statistics =====
    @Query("SELECT * FROM song_stats")
    fun observeAllStats(): Flow<List<SongStatsEntity>>

    @Query("SELECT * FROM song_stats WHERE songId = :songId")
    suspend fun getStatsForSong(songId: Long): SongStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStats(entity: SongStatsEntity)

    @Transaction
    suspend fun incrementPlayCount(songId: Long) {
        val current = getStatsForSong(songId)
        val nextCount = (current?.playCount ?: 0) + 1
        upsertStats(
            SongStatsEntity(
                songId = songId,
                playCount = nextCount,
                lastPlayedAt = System.currentTimeMillis()
            )
        )
    }

    // ===== Metadata Overrides =====
    @Query("SELECT * FROM song_metadata_overrides")
    fun observeAllMetadataOverrides(): Flow<List<SongMetadataOverrideEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadataOverride(entity: SongMetadataOverrideEntity)

    // ===== Manual Track Order =====
    @Query("SELECT * FROM song_custom_order ORDER BY orderNumber ASC")
    fun observeAllCustomOrders(): Flow<List<SongCustomOrderEntity>>

    @Query("SELECT * FROM song_custom_order ORDER BY orderNumber ASC")
    suspend fun getAllCustomOrders(): List<SongCustomOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomOrders(entities: List<SongCustomOrderEntity>)

    @Query("DELETE FROM song_custom_order")
    suspend fun clearAllCustomOrders()

    @Transaction
    suspend fun replaceAllCustomOrders(entities: List<SongCustomOrderEntity>) {
        clearAllCustomOrders()
        if (entities.isNotEmpty()) {
            upsertCustomOrders(entities)
        }
    }

    // ===== Playlists =====
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_songs ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistSongs(): Flow<List<PlaylistSongCrossRef>>

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observePlaylistSongs(playlistId: Long): Flow<List<PlaylistSongCrossRef>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :newName, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistSong(crossRef: PlaylistSongCrossRef): Long

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long)

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAt: Long = System.currentTimeMillis())

    @Transaction
    suspend fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        var nextPos = getMaxPlaylistPosition(playlistId) + 1
        val now = System.currentTimeMillis()
        for (songId in songIds) {
            val inserted = insertPlaylistSong(
                PlaylistSongCrossRef(
                    playlistId = playlistId,
                    songId = songId,
                    position = nextPos,
                    addedAt = now
                )
            )
            if (inserted != -1L) {
                nextPos++
            }
        }
        touchPlaylist(playlistId, now)
    }
}
