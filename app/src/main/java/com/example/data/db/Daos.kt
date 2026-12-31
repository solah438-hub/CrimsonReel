package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM videos WHERE sourceType = 'DOWNLOADED' AND uriString LIKE 'content://%'")
    suspend fun treeDownloadBytes(): Long

    @Query("UPDATE videos SET favorite = :enabled WHERE id IN (:ids)")
    suspend fun favorites(ids: List<Long>, enabled: Boolean)

    @Query("UPDATE videos SET later = :enabled WHERE id IN (:ids)")
    suspend fun watchLater(ids: List<Long>, enabled: Boolean)

    @Query("UPDATE videos SET lastPositionMs = 0, isCompleted = 0, lastPlayedAt = 0 WHERE id IN (:ids)")
    suspend fun resetSelected(ids: List<Long>)

    @Query("SELECT * FROM videos ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<VideoItem>>

    @Query("SELECT * FROM videos ORDER BY addedAt DESC")
    suspend fun getAllOnce(): List<VideoItem>

    @Query("SELECT * FROM videos WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): VideoItem?

    @Query("SELECT * FROM videos WHERE uriString = :uri LIMIT 1")
    suspend fun getByUri(uri: String): VideoItem?

    @Query("SELECT * FROM videos WHERE lastPlayedAt > 0 AND isCompleted = 0 ORDER BY lastPlayedAt DESC LIMIT 1")
    fun observeLastActive(): Flow<VideoItem?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(video: VideoItem): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplace(video: VideoItem): Long

    @Update
    suspend fun update(video: VideoItem)

    @Query(
        """
        UPDATE videos
        SET lastPositionMs = :positionMs,
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            isCompleted = :completed,
            lastPlayedAt = :playedAt
        WHERE id = :videoId
        """
    )
    suspend fun updatePlaybackPosition(
        videoId: Long,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean,
        playedAt: Long
    )

    @Query(
        """
        UPDATE videos
        SET durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            width = CASE WHEN :width > 0 THEN :width ELSE width END,
            height = CASE WHEN :height > 0 THEN :height ELSE height END,
            fileSizeBytes = CASE WHEN :sizeBytes > 0 THEN :sizeBytes ELSE fileSizeBytes END,
            thumbnailPath = COALESCE(:thumbnailPath, thumbnailPath)
        WHERE id = :videoId
        """
    )
    suspend fun updateMetadata(
        videoId: Long,
        durationMs: Long,
        width: Int,
        height: Int,
        sizeBytes: Long,
        thumbnailPath: String?
    )

    @Query("UPDATE videos SET lastPositionMs = 0, isCompleted = 0, lastPlayedAt = 0")
    suspend fun resetAllPositions()

    @Query("UPDATE videos SET lastPositionMs = 0, isCompleted = 0 WHERE id = :videoId")
    suspend fun resetPosition(videoId: Long)

    @Query("DELETE FROM videos WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM videos WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<Playlist>>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    fun observePlaylist(id: Long): Flow<Playlist?>

    @Query(
        """
        SELECT v.* FROM videos v
        INNER JOIN playlist_items pi ON pi.videoId = v.id
        WHERE pi.playlistId = :playlistId
        ORDER BY pi.positionIndex ASC
        """
    )
    fun observePlaylistVideos(playlistId: Long): Flow<List<VideoItem>>

    @Query(
        """
        SELECT v.* FROM videos v
        INNER JOIN playlist_items pi ON pi.videoId = v.id
        WHERE pi.playlistId = :playlistId
        ORDER BY pi.positionIndex ASC
        """
    )
    suspend fun getPlaylistVideosOnce(playlistId: Long): List<VideoItem>

    @Query("SELECT COALESCE(MAX(positionIndex), -1) FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun getMaxIndex(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Update
    suspend fun updatePlaylist(playlist: Playlist)

    @Query("UPDATE playlists SET updatedAt = :timestamp WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(ref: PlaylistCrossRef): Long

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: Long)

    @Query("UPDATE playlist_items SET positionIndex = :index WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun updatePosition(playlistId: Long, videoId: Long, index: Int)

    @Query("SELECT playlistId, videoId, positionIndex FROM playlist_items ORDER BY positionIndex ASC")
    fun observeAllCrossRefs(): Flow<List<PlaylistCrossRef>>

    @Transaction
    suspend fun reorderPlaylist(playlistId: Long, orderedVideoIds: List<Long>) {
        orderedVideoIds.forEachIndexed { idx, vid ->
            updatePosition(playlistId, vid, idx)
        }
        touchPlaylist(playlistId)
    }
}

@Dao
interface DownloadJobDao {
    @Query("DELETE FROM download_jobs WHERE outputPath = :path AND status = 'COMPLETED'")
    suspend fun forgetFile(path: String)

    @Query("SELECT * FROM download_jobs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadJob>>

    @Query("SELECT * FROM download_jobs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadJob?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(job: DownloadJob): Long

    @Query(
        """
        UPDATE download_jobs
        SET status = :status,
            progressPercent = :progress,
            speedText = :speedText,
            etaText = :etaText,
            errorMessage = :errorMessage,
            outputPath = COALESCE(:outputPath, outputPath)
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        progress: Float,
        speedText: String = "",
        etaText: String = "",
        errorMessage: String? = null,
        outputPath: String? = null
    )

    @Query("DELETE FROM download_jobs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM download_jobs WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}
