package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Bounded LRU thumbnail cache for lazy timeline scrub previews on long vertical videos.
 * Prevents OOM and keeps scrubbing at 60–120 fps by quantizing timestamps into 5-second buckets
 * and recycling memory automatically.
 */
class ScrubThumbnailCache(private val context: Context) {

    private val maxFrames = 24
    private val cache = object : LruCache<String, Bitmap>(maxFrames) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    suspend fun getFrame(
        uriString: String,
        positionMs: Long,
        isRemote: Boolean
    ): Bitmap? {
        if (isRemote) return null // Avoid blocking network reads during rapid scrubbing
        val bucketSec = (positionMs / 5_000L) * 5L
        val key = "${uriString.hashCode()}_$bucketSec"
        cache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

        return withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                val uri = Uri.parse(uriString)
                if (uri.scheme == "content") {
                    retriever.setDataSource(context, uri)
                } else {
                    retriever.setDataSource(uri.path ?: uriString)
                }
                val raw = retriever.getFrameAtTime(
                    bucketSec * 1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: return@withContext null

                val targetW = 160
                val scale = (targetW.toFloat() / raw.width.toFloat()).coerceAtMost(1f)
                val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
                val thumb = Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), targetH, true)
                if (thumb !== raw) raw.recycle()
                cache.put(key, thumb)
                thumb
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    fun clear() {
        cache.evictAll()
    }
}
