package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.reelApp
import java.io.File

@Composable
fun FolderChooser(firstRun: Boolean = false) {
    val app = reelApp()
    val options = app.options
    if (firstRun && options.folderChosen == 1) return
    var error by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching {
            app.contentResolver.takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            check(app.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission })
            options.folder = uri.toString()
            options.folderChosen = 1
            error = ""
        }.onFailure { error = "Choose a writable subfolder such as Movies/CrimsonReel." }
    }
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (options.folder.isEmpty()) "App storage" else
                DocumentsContract.getTreeDocumentId(Uri.parse(options.folder)).substringAfter(':').ifEmpty { "Selected folder" },
                style = MaterialTheme.typography.titleMedium)
            Text("Choose where new videos are saved. Existing videos stay where they are. App storage is removed on uninstall.",
                style = MaterialTheme.typography.bodyMedium)
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            Button(onClick = { picker.launch(null) }) { Text("Choose folder") }
            TextButton(onClick = { options.folder = ""; options.folderChosen = 1; error = "" }) {
                Text("Use app storage")
            }
        }
    }
    if (firstRun) AlertDialog(onDismissRequest = {}, title = { Text("Download folder") },
        text = body, confirmButton = {})
    else Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp)) {
            Text("Download folder", color = MaterialTheme.colorScheme.primary)
            body()
        }
    }
}
