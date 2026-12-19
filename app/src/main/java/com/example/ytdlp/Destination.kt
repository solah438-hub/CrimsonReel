package com.example.ytdlp

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

// yt-dlp needs a seekable filesystem path. Publish the finished file through SAF only after merging.
internal fun publishDownload(context: Context, file: File, destination: String): Uri {
    if (destination.isEmpty()) return Uri.fromFile(file)
    val tree = Uri.parse(destination)
    val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val resolver = context.contentResolver
    var created: Uri? = null
    try {
        val type = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "video/mp4"
        val uri = checkNotNull(DocumentsContract.createDocument(resolver, parent, type, file.name))
        created = uri
        val copied = file.inputStream().use { input ->
            checkNotNull(resolver.openOutputStream(uri, "w")).use { input.copyTo(it, 128 * 1024) }
        }
        check(copied == file.length())
        return uri
    } catch (e: Exception) {
        created?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        throw IllegalStateException("Cannot write to the selected folder. Choose another in Settings › Downloads and retry.", e)
    }
}
