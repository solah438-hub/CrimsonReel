package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object VideoExportUtils {

    fun isLocalFileVideo(video: VideoItem): Boolean {
        return video.uriString.startsWith("file://") ||
            video.sourceType == VideoSourceType.DOWNLOADED.name
    }

    fun isShareableAsFile(video: VideoItem): Boolean {
        return video.sourceType != VideoSourceType.REMOTE_STREAM.name &&
            (video.uriString.startsWith("file://") || video.uriString.startsWith("content://"))
    }

    /**
     * Launches the Android system share sheet for a downloaded/local video file
     * (using FileProvider for private files) or falls back to sharing the link for remote streams.
     */
    fun shareVideo(context: Context, video: VideoItem): Result<Unit> {
        return runCatching {
            if (isShareableAsFile(video)) {
                val shareUri = resolveShareableUri(context, video.uriString)
                    ?: error("Video file could not be found on this device.")
                val mimeType = detectMimeType(context, video.uriString)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    putExtra(Intent.EXTRA_SUBJECT, video.title)
                    putExtra(Intent.EXTRA_TITLE, video.title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, "Share video")
                if (context !is android.app.Activity) {
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } else {
                val link = video.originalUrl ?: video.uriString
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, link)
                    putExtra(Intent.EXTRA_SUBJECT, video.title)
                }
                val chooser = Intent.createChooser(sendIntent, "Share video link")
                if (context !is android.app.Activity) {
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
        }
    }

    /**
     * Shares a completed download file directly by its filesystem path.
     */
    fun shareFilePath(context: Context, filePath: String, title: String): Result<Unit> {
        if (filePath.startsWith("content://")) return shareVideo(context, VideoItem(title = title, uriString = filePath))
        return runCatching {
            val file = File(filePath)
            if (!file.exists()) error("Downloaded file is missing or was moved.")
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val ext = file.extension.lowercase()
            val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/mp4"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TITLE, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share video")
            if (context !is android.app.Activity) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    /**
     * Copies a downloaded/local video into the public Movies/CrimsonReel gallery album
     * using scoped MediaStore on Android 10+ (zero permissions required).
     */
    suspend fun saveVideoToGallery(context: Context, video: VideoItem): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (video.sourceType == VideoSourceType.REMOTE_STREAM.name) {
                    error("Stream-only links must be downloaded before saving to Gallery.")
                }
                val sourceUri = Uri.parse(video.uriString)
                val ext = detectExtension(video.uriString)
                val safeName = sanitizeFileName(video.title) + ".$ext"
                val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/mp4"

                copyToPublicGallery(context, sourceUri, safeName, mimeType)
            }
        }

    suspend fun saveFilePathToGallery(context: Context, filePath: String, title: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (filePath.startsWith("content://")) {
                    val ext = detectExtension(filePath)
                    return@runCatching copyToPublicGallery(context, Uri.parse(filePath), sanitizeFileName(title) + "." + ext, "video/" + ext)
                }
                val file = File(filePath)
                if (!file.exists()) error("Downloaded file is missing or was moved.")
                val ext = file.extension.lowercase().ifBlank { "mp4" }
                val safeName = sanitizeFileName(title) + ".$ext"
                val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/mp4"
                copyToPublicGallery(context, Uri.fromFile(file), safeName, mimeType)
            }
        }

    private fun copyToPublicGallery(
        context: Context,
        sourceUri: Uri,
        displayName: String,
        mimeType: String
    ): String {
        val resolver = context.contentResolver
        val openInput = {
            if (sourceUri.scheme == "file") {
                val f = File(sourceUri.path ?: error("Invalid file path."))
                if (!f.exists()) error("Video file no longer exists on disk.")
                f.inputStream()
            } else {
                resolver.openInputStream(sourceUri) ?: error("Could not read video file.")
            }
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CrimsonReel")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val destUri = resolver.insert(collection, values)
                ?: error("Could not create gallery entry.")
            try {
                openInput().use { input ->
                    resolver.openOutputStream(destUri)?.use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    } ?: error("Could not write to gallery.")
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
                "Saved \"$displayName\" to Gallery (Movies/CrimsonReel)"
            } catch (t: Throwable) {
                resolver.delete(destUri, null, null)
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "CrimsonReel"
            )
            if (!moviesDir.exists() && !moviesDir.mkdirs()) {
                error("Could not create Movies/CrimsonReel folder.")
            }
            var targetFile = File(moviesDir, displayName)
            if (targetFile.exists()) {
                val base = displayName.substringBeforeLast('.')
                val ext = displayName.substringAfterLast('.', "mp4")
                targetFile = File(moviesDir, "${base}_${System.currentTimeMillis()}.$ext")
            }
            openInput().use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(mimeType),
                null
            )
            "Saved \"${targetFile.name}\" to Gallery (Movies/CrimsonReel)"
        }
    }

    private fun resolveShareableUri(context: Context, uriString: String): Uri? {
        val parsed = Uri.parse(uriString)
        return when (parsed.scheme) {
            "content" -> parsed
            "file" -> {
                val file = File(parsed.path ?: return null)
                if (!file.exists()) return null
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            }
            else -> null
        }
    }

    private fun detectMimeType(context: Context, uriString: String): String {
        val uri = Uri.parse(uriString)
        if (uri.scheme == "content") {
            context.contentResolver.getType(uri)?.let { return it }
        }
        val ext = detectExtension(uriString)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/mp4"
    }

    private fun detectExtension(uriString: String): String {
        val clean = uriString.substringBefore('?').substringBefore('#')
        val ext = clean.substringAfterLast('.', "").lowercase()
        return if (ext in setOf("mp4", "mkv", "webm", "mov", "3gp", "m4v", "avi")) ext else "mp4"
    }

    private fun sanitizeFileName(raw: String): String {
        return raw
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(64)
            .ifEmpty { "CrimsonReel_Video" }
    }
}
