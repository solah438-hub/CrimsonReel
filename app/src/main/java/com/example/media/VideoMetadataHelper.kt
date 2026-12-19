package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class LocalVideoMeta(
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val thumbnailPath: String?
)

object VideoMetadataHelper {

    suspend fun extractLocalMetadata(
        context: Context,
        uri: Uri,
        cacheKey: String
    ): LocalVideoMeta = withContext(Dispatchers.IO) {
        var displayName: String? = null
        var fileSize = 0L

        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                        if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                    }
                }
            }
        } else if (uri.scheme == "file" || uri.path != null) {
            val file = File(uri.path ?: "")
            if (file.exists()) {
                displayName = file.name
                fileSize = file.length()
            }
        }

        var durationMs = 0L
        var width = 0
        var height = 0
        var thumbPath: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "content") {
                retriever.setDataSource(context, uri)
            } else {
                val path = uri.path ?: uri.toString()
                retriever.setDataSource(path)
            }

            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0

            if (rotation == 90 || rotation == 270) {
                width = rawH
                height = rawW
            } else {
                width = rawW
                height = rawH
            }

            val targetTimeUs = if (durationMs > 2_000L) {
                (durationMs * 1000L / 10L).coerceAtMost(30_000_000L)
            } else 0L

            val frame = retriever.getFrameAtTime(
                targetTimeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            )
            if (frame != null) {
                thumbPath = saveThumbnail(context, frame, cacheKey)
                frame.recycle()
            }
        } catch (_: Throwable) {
            // Leave metadata graceful on unreadable/corrupt containers
        } finally {
            runCatching { retriever.release() }
        }

        LocalVideoMeta(
            title = FormatUtils.cleanTitleFromFileName(displayName ?: uri.lastPathSegment),
            durationMs = durationMs,
            width = width,
            height = height,
            fileSizeBytes = fileSize,
            thumbnailPath = thumbPath
        )
    }

    private fun saveThumbnail(context: Context, source: Bitmap, cacheKey: String): String? {
        return runCatching {
            val dir = File(context.filesDir, "thumbnails")
            if (!dir.exists()) dir.mkdirs()

            val maxDim = 480
            val scale = minOf(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height, 1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else source

            val safeName = cacheKey.hashCode().toUInt().toString(16)
            val outFile = File(dir, "thumb_$safeName.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, fos)
            }
            if (scaled !== source) scaled.recycle()
            outFile.absolutePath
        }.getOrNull()
    }
}
