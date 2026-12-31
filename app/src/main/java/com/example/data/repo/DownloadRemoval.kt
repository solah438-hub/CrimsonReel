package com.example.data.repo

import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import com.example.CrimsonReelApp
import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import java.io.File

internal fun VideoItem.isManagedDownload(): Boolean =
    sourceType == VideoSourceType.DOWNLOADED.name &&
        (uriString.startsWith("file://") || uriString.startsWith("content://"))

internal fun checkedDownload(file: File, roots: List<File>, bytes: Long): File {
    require(file.isFile && file.canonicalFile.name == file.name)
    require(roots.any { it.canonicalFile == file.canonicalFile.parentFile })
    require(bytes <= 0 || file.length() == bytes)
    return file
}

// Called on the IO dispatcher. A failed removal leaves the library entry available for retry.
internal suspend fun CrimsonReelApp.eraseDownload(video: VideoItem) {
    require(video.isManagedDownload())
    val uri = Uri.parse(video.uriString)
    val path = when (uri.scheme) {
        "file" -> {
            val file = checkedDownload(File(requireNotNull(uri.path)), ytDlpManager.roots, video.fileSizeBytes)
            check(file.delete())
            file.absolutePath
        }
        "content" -> {
            require(DocumentsContract.isTreeUri(uri) && DocumentsContract.isDocumentUri(this, uri))
            require(DocumentsContract.getDocumentId(uri) != DocumentsContract.getTreeDocumentId(uri))
            val size = android.provider.OpenableColumns.SIZE
            contentResolver.query(uri, arrayOf(size), null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(size)
                if (cursor.moveToFirst() && column >= 0 && !cursor.isNull(column)) {
                    require(video.fileSizeBytes <= 0L || cursor.getLong(column) == video.fileSizeBytes)
                }
            }
            check(DocumentsContract.deleteDocument(contentResolver, uri))
            video.uriString
        }
        else -> error("Unsupported download location")
    }
    database.withTransaction {
        database.downloadJobDao().forgetFile(path)
        repository.deleteVideos(listOf(video.id))
    }
}
