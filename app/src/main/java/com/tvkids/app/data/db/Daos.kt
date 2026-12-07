package com.tvkids.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaSourceDao {
    @Query("SELECT * FROM media_sources ORDER BY id ASC")
    fun observeAll(): Flow<List<MediaSourceEntity>>

    @Query("SELECT * FROM media_sources ORDER BY id ASC")
    suspend fun getAll(): List<MediaSourceEntity>

    @Query("SELECT * FROM media_sources WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MediaSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(source: MediaSourceEntity): Long

    @Update
    suspend fun update(source: MediaSourceEntity)

    @Delete
    suspend fun delete(source: MediaSourceEntity)

    @Query("UPDATE media_sources SET lastScannedAt = :timestamp WHERE id = :sourceId")
    suspend fun updateLastScanned(sourceId: Long, timestamp: Long)
}

@Dao
interface ShowDao {
    @Query("SELECT * FROM shows ORDER BY lastWatchedAt DESC, title ASC")
    fun observeAll(): Flow<List<ShowEntity>>

    @Query("SELECT * FROM shows WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT 12")
    fun observeRecentlyWatched(): Flow<List<ShowEntity>>

    @Query("SELECT * FROM shows WHERE category = :category ORDER BY title ASC")
    fun observeByCategory(category: String): Flow<List<ShowEntity>>

    @Query("SELECT * FROM shows WHERE id = :showId LIMIT 1")
    fun observeById(showId: Long): Flow<ShowEntity?>

    @Query("SELECT * FROM shows WHERE id = :showId LIMIT 1")
    suspend fun getById(showId: Long): ShowEntity?

    @Query("SELECT * FROM shows WHERE sourceId = :sourceId")
    suspend fun getBySourceId(sourceId: Long): List<ShowEntity>

    @Query("SELECT * FROM shows WHERE sourceId = :sourceId AND folderPath = :folderPath LIMIT 1")
    suspend fun findBySourceAndFolder(sourceId: Long, folderPath: String): ShowEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(show: ShowEntity): Long

    @Update
    suspend fun update(show: ShowEntity)

    @Delete
    suspend fun delete(show: ShowEntity)

    @Query("UPDATE shows SET lastWatchedAt = :timestamp, lastWatchedEpisodeId = :episodeId WHERE id = :showId")
    suspend fun updateWatchState(showId: Long, timestamp: Long, episodeId: Long)
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes WHERE showId = :showId ORDER BY episodeNumber ASC, fileName ASC")
    fun observeByShow(showId: Long): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE showId = :showId ORDER BY episodeNumber ASC, fileName ASC")
    suspend fun getByShow(showId: Long): List<EpisodeEntity>

    @Query("SELECT * FROM episodes WHERE id = :episodeId LIMIT 1")
    suspend fun getById(episodeId: Long): EpisodeEntity?

    @Query("SELECT * FROM episodes WHERE showId = :showId AND filePath = :filePath LIMIT 1")
    suspend fun findByShowAndPath(showId: Long, filePath: String): EpisodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(episode: EpisodeEntity): Long

    @Update
    suspend fun update(episode: EpisodeEntity)

    @Delete
    suspend fun delete(episode: EpisodeEntity)

    @Query(
        "UPDATE episodes SET positionMs = :positionMs, durationMs = :durationMs, " +
            "isCompleted = :isCompleted, lastWatchedAt = :timestamp WHERE id = :episodeId"
    )
    suspend fun updateProgress(
        episodeId: Long,
        positionMs: Long,
        durationMs: Long,
        isCompleted: Boolean,
        timestamp: Long
    )
}

@Dao
interface WatchStatsDao {
    @Query("SELECT * FROM watch_stats WHERE dateKey = :dateKey LIMIT 1")
    fun observeByDate(dateKey: String): Flow<WatchStatsEntity?>

    @Query("SELECT * FROM watch_stats WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getByDate(dateKey: String): WatchStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stats: WatchStatsEntity)

    @Query("DELETE FROM watch_stats WHERE dateKey = :dateKey")
    suspend fun clearDate(dateKey: String)
}
