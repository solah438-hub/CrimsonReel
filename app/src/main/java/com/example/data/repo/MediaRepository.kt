package com.example.data.repo

import com.example.data.db.DownloadJob
import com.example.data.db.DownloadJobDao
import com.example.data.db.Playlist
import com.example.data.db.PlaylistCrossRef
import com.example.data.db.PlaylistDao
import com.example.data.db.PlaylistSummary
import com.example.data.db.VideoDao
import com.example.data.db.VideoItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class MediaRepository(
    private val videoDao: VideoDao,
    private val playlistDao: PlaylistDao,
    private val downloadJobDao: DownloadJobDao
) {
    suspend fun treeDownloadBytes() = videoDao.treeDownloadBytes()

    val allVideos: Flow<List<VideoItem>> = videoDao.observeAll()
    val lastActiveVideo: Flow<VideoItem?> = videoDao.observeLastActive()
    val allDownloads: Flow<List<DownloadJob>> = downloadJobDao.observeAll()
    val allPlaylists: Flow<List<Playlist>> = playlistDao.observePlaylists()

    val playlistSummaries: Flow<List<PlaylistSummary>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllCrossRefs(),
        videoDao.observeAll()
    ) { playlists, refs, videos ->
        val videoMap = videos.associateBy { it.id }
        val refsByPlaylist = refs.groupBy { it.playlistId }
        playlists.map { playlist ->
            val items = refsByPlaylist[playlist.id]
                .orEmpty()
                .sortedBy { it.positionIndex }
                .mapNotNull { videoMap[it.videoId] }
            PlaylistSummary(
                playlist = playlist,
                itemCount = items.size,
                totalDurationMs = items.sumOf { it.durationMs },
                coverPath = playlist.coverThumbnail ?: items.firstOrNull()?.thumbnailPath
                    ?: items.firstOrNull()?.uriString
            )
        }
    }

    fun observePlaylist(playlistId: Long): Flow<Playlist?> = playlistDao.observePlaylist(playlistId)

    fun observePlaylistVideos(playlistId: Long): Flow<List<VideoItem>> =
        playlistDao.observePlaylistVideos(playlistId)

    suspend fun getVideoById(id: Long): VideoItem? = videoDao.getById(id)

    suspend fun getVideoByUri(uri: String): VideoItem? = videoDao.getByUri(uri)

    suspend fun insertVideo(video: VideoItem): Long = videoDao.insertIgnore(video)

    suspend fun upsertVideo(video: VideoItem): Long = videoDao.insertReplace(video)

    suspend fun updateVideoMetadata(
        videoId: Long,
        durationMs: Long,
        width: Int,
        height: Int,
        sizeBytes: Long,
        thumbnailPath: String?
    ) = videoDao.updateMetadata(videoId, durationMs, width, height, sizeBytes, thumbnailPath)

    suspend fun savePlaybackPosition(
        videoId: Long,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean
    ) {
        videoDao.updatePlaybackPosition(
            videoId = videoId,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            completed = completed,
            playedAt = System.currentTimeMillis()
        )
    }

    suspend fun resetAllPositions() = videoDao.resetAllPositions()

    suspend fun resetPosition(videoId: Long) = videoDao.resetPosition(videoId)

    suspend fun deleteVideos(ids: List<Long>) { ids.chunked(800).forEach { videoDao.deleteByIds(it) } }

    suspend fun renameVideo(video: VideoItem, newTitle: String) {
        videoDao.update(video.copy(title = newTitle.trim().ifEmpty { video.title }))
    }

    suspend fun createPlaylist(name: String, description: String = ""): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insertPlaylist(
            Playlist(
                name = name.trim(),
                description = description.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun renamePlaylist(playlist: Playlist, newName: String, newDesc: String) {
        playlistDao.updatePlaylist(
            playlist.copy(
                name = newName.trim().ifEmpty { playlist.name },
                description = newDesc.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePlaylist(playlistId: Long) = playlistDao.deletePlaylist(playlistId)

    suspend fun addVideosToPlaylist(playlistId: Long, videoIds: List<Long>) {
        var nextIndex = playlistDao.getMaxIndex(playlistId) + 1
        videoIds.forEach { vid ->
            val inserted = playlistDao.insertCrossRef(
                PlaylistCrossRef(playlistId = playlistId, videoId = vid, positionIndex = nextIndex)
            )
            if (inserted != -1L) nextIndex++
        }
        playlistDao.touchPlaylist(playlistId)
    }

    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: Long) {
        playlistDao.removeVideoFromPlaylist(playlistId, videoId)
        playlistDao.touchPlaylist(playlistId)
    }

    suspend fun reorderPlaylist(playlistId: Long, orderedVideoIds: List<Long>) {
        playlistDao.reorderPlaylist(playlistId, orderedVideoIds)
    }

    suspend fun getPlaylistVideosOnce(playlistId: Long): List<VideoItem> =
        playlistDao.getPlaylistVideosOnce(playlistId)

    suspend fun createDownloadJob(job: DownloadJob): Long = downloadJobDao.insert(job)

    suspend fun getDownloadJob(id: Long): DownloadJob? = downloadJobDao.getById(id)

    suspend fun updateDownloadJob(
        id: Long,
        status: String,
        progress: Float,
        speedText: String = "",
        etaText: String = "",
        errorMessage: String? = null,
        outputPath: String? = null
    ) = downloadJobDao.updateProgress(id, status, progress, speedText, etaText, errorMessage, outputPath)

    suspend fun deleteDownloadJob(id: Long) = downloadJobDao.deleteById(id)

    suspend fun clearFinishedDownloads() = downloadJobDao.clearFinished()
}
