package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class VideoSourceType {
    LOCAL_PICKER,
    DOWNLOADED,
    REMOTE_STREAM
}

enum class DownloadStatus {
    RESOLVING,
    QUEUED,
    PAUSED,
    WAITING,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Entity(
    tableName = "videos",
    indices = [
        Index(value = ["uriString"], unique = true),
        Index(value = ["lastPlayedAt"]),
        Index(value = ["addedAt"])
    ]
)
data class VideoItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val uriString: String,
    val originalUrl: String? = null,
    val sourceType: String = VideoSourceType.LOCAL_PICKER.name,
    val sourcePlatform: String? = null, // "Facebook", "TikTok", "Local", "Web"
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val fileSizeBytes: Long = 0L,
    val thumbnailPath: String? = null,
    val lastPositionMs: Long = 0L,
    val isCompleted: Boolean = false,
    val lastPlayedAt: Long = 0L,
    @androidx.room.ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val later: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
) {
    val isVertical: Boolean
        get() = height > width && width > 0

    val isLongVertical: Boolean
        get() = isVertical && durationMs >= 10L * 60L * 1000L // 10+ min vertical stories

    val progressFraction: Float
        get() = if (durationMs > 0L) (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val hasResumePoint: Boolean
        get() = !isCompleted && lastPositionMs > 3_000L && (durationMs == 0L || lastPositionMs < durationMs - 5_000L)
}

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val coverThumbnail: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "videoId"],
    foreignKeys = [
        ForeignKey(
            entity = Playlist::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = VideoItem::class,
            parentColumns = ["id"],
            childColumns = ["videoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["videoId"]),
        Index(value = ["playlistId", "positionIndex"])
    ]
)
data class PlaylistCrossRef(
    val playlistId: Long,
    val videoId: Long,
    val positionIndex: Int
)

@Entity(
    tableName = "download_jobs",
    indices = [Index(value = ["createdAt"])]
)
data class DownloadJob(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceUrl: String,
    val title: String,
    val platform: String = "Web",
    val thumbnailUrl: String? = null,
    val formatId: String? = null,
    val qualityLabel: String = "Best",
    val status: String = DownloadStatus.QUEUED.name,
    val progressPercent: Float = 0f,
    val speedText: String = "",
    val etaText: String = "",
    val errorMessage: String? = null,
    val outputPath: String? = null,
    val targetPlaylistId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class PlaylistSummary(
    val playlist: Playlist,
    val itemCount: Int,
    val totalDurationMs: Long,
    val coverPath: String?
)
