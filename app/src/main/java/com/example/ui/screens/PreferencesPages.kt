package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.reelApp
import com.example.util.FormatUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.io.File

private data class Category(val name: String, val detail: String, val icon: ImageVector, val color: Long)
private val groups = listOf(
    listOf(Category("Appearance", "Theme, library layout, motion", Icons.Rounded.Palette, 0xffce5171),
        Category("Playback", "Speed, audio, auto-play", Icons.Rounded.PlayArrow, 0xff546fdf),
        Category("Gestures", "Player shortcuts and practice", Icons.Rounded.TouchApp, 0xff9059d5)),
    listOf(Category("Downloads", "Wi-Fi, quality, connections", Icons.Rounded.Download, 0xff138b81),
        Category("Storage", "Video files and cache", Icons.Rounded.Folder, 0xffcc7829)),
    listOf(Category("Security", "App lock, biometrics, PIN, pattern", Icons.Rounded.Lock, 0xff23866e),
        Category("Updates", "CrimsonReel " + com.example.BuildConfig.VERSION_NAME, Icons.Rounded.SystemUpdate, 0xff347dc7))
)

@Composable
fun SettingsHeading(page: String, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(if (page.isEmpty()) 138.dp else 66.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (page.isEmpty()) Arrangement.Center else Arrangement.Start) {
        if (page.isNotEmpty()) IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Settings home") }
        Text(page.ifEmpty { "Settings" }, fontSize = if (page.isEmpty()) 36.sp else 26.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SettingsHome(open: (String) -> Unit) {
    var search by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
        OutlinedTextField(value = search, onValueChange = { search = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), shape = CircleShape,
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Search settings") })
        val matches = groups.map { list -> list.filter { (it.name + " " + it.detail).contains(search.trim(), true) } }
        if (matches.all { it.isEmpty() }) Text("No categories match your search.")
        matches.filter { it.isNotEmpty() }.forEach { group ->
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column {
                    group.forEachIndexed { index, category ->
                        if (index > 0) HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth().clickable { open(category.name) }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp).background(Color(category.color), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(category.icon, null, tint = Color.White, modifier = Modifier.size(23.dp))
                            }
                            Column(Modifier.padding(start = 15.dp).weight(1f)) {
                                Text(category.name, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                Text(category.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(label: String, selected: Int, labels: List<String>, select: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEachIndexed { index, name ->
                FilterChip(selected == index, { select(index) }, label = { Text(name) })
            }
        }
    }
}

@Composable
fun PracticeButton() {
    var show by rememberSaveable { mutableStateOf(false) }
    FilledTonalButton(onClick = { show = true }, modifier = Modifier.fillMaxWidth()) { Text("Practice player gestures") }
    if (show) GesturePractice { show = false }
}

@Composable
fun GesturePractice(done: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var success by rememberSaveable(page) { mutableStateOf(false) }
    val labels = listOf("Double-tap the right half to skip ahead", "Hold to play at twice the speed",
        "Swipe up on the left for brightness", "Swipe up on the right for volume")
    AlertDialog(onDismissRequest = done, title = { Text("Try the controls  ·  " + (page + 1) + "/4") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(labels[page])
                Box(Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .pointerInput(page) {
                        if (page < 2) detectTapGestures(
                            onDoubleTap = { if (page == 0 && it.x > size.width / 2) success = true },
                            onLongPress = { if (page == 1) success = true })
                        else {
                            var correct = false
                            var total = 0f
                            detectVerticalDragGestures(onDragStart = {
                                correct = (it.x < size.width / 2) == (page == 2)
                                total = 0f
                            }) { _, delta ->
                                total += delta
                                if (correct && total < -26.dp.toPx()) success = true
                            }
                        }
                    }, contentAlignment = Alignment.Center) {
                    if (success) Text("Got it!", color = MaterialTheme.colorScheme.tertiary)
                    else Icon(if (page < 2) Icons.Rounded.TouchApp else Icons.Rounded.ArrowUpward, null,
                        Modifier.offset(x = when(page) { 0, 3 -> 60.dp; 2 -> (-60).dp; else -> 0.dp }).size(42.dp),
                        tint = MaterialTheme.colorScheme.primary)
                }
                Text("Practice here without changing playback. Replay this guide in Settings › Gestures.", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { Button(onClick = { if (page == 3) done() else page++ }) {
            Text(if (page == 3) "Finish" else "Next")
        } }, dismissButton = { TextButton(onClick = done) { Text("Skip") } })
}

private data class ManagedFile(val file: File, val bytes: Long, val title: String, val videoId: Long?, val jobs: List<Long>, val document: Uri? = null)

@Composable
fun StorageFiles(refresh: () -> Unit) {
    val app = reelApp()
    var files by remember { mutableStateOf<List<ManagedFile>?>(null) }
    var target by remember { mutableStateOf<ManagedFile?>(null) }
    var error by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(revision) {
        refresh()
        files = withContext(Dispatchers.IO) {
            val videos = app.repository.allVideos.first().associateBy { it.uriString }
            val jobs = app.repository.allDownloads.first()
            val active = jobs.filter { it.status != "COMPLETED" }.map { "_crimson_dl_" + it.id + "_" + it.createdAt + "." }
            val privateFiles = app.ytDlpManager.roots.flatMap { it.listFiles().orEmpty().toList() }.filter { file ->
                file.isFile && file.extension.lowercase() in setOf("mp4","mkv","mov","webm","ts","3gp","m4v") &&
                    active.none { file.name.contains(it) }
            }.map { file ->
                val video = videos[Uri.fromFile(file).toString()]
                ManagedFile(file, file.length(), video?.title ?: file.name, video?.id,
                    jobs.filter { it.outputPath == file.absolutePath }.map { it.id })
            }
            val documents = videos.values.filter { it.sourceType == "DOWNLOADED" && it.uriString.startsWith("content://") }.map { video ->
                ManagedFile(File("document_" + video.id), video.fileSizeBytes, video.title, video.id,
                    jobs.filter { it.outputPath == video.uriString }.map { it.id }, Uri.parse(video.uriString))
            }
            (privateFiles + documents).sortedByDescending { it.bytes }
        }
    }
    Column {
        Text("Downloaded files", style = MaterialTheme.typography.titleLarge)
        Text("Largest first · App storage and selected folders", style = MaterialTheme.typography.bodySmall)
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
        if (files == null) LinearProgressIndicator()
        if (files?.isEmpty() == true) Text("No downloaded videos")
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
            items(files.orEmpty(), key = { it.file.absolutePath }) { row ->
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(row.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(FormatUtils.formatBytes(row.bytes), color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { target = row }) { Icon(Icons.Rounded.DeleteOutline, "Delete " + row.title) }
                }
            }
        }
    }
    target?.let { row ->
        AlertDialog(onDismissRequest = { target = null }, title = { Text("Delete downloaded file?") },
            text = { Text(row.title + " (" + FormatUtils.formatBytes(row.bytes) + ") will be permanently deleted from its folder, your library and playlists. Gallery copies stay intact.") },
            dismissButton = { TextButton(onClick = { target = null }) { Text("Cancel") } },
            confirmButton = { TextButton(onClick = {
                target = null
                scope.launch {
                    error = withContext(Dispatchers.IO + NonCancellable) {
                        runCatching {
                            if (row.document != null) {
                                check(android.provider.DocumentsContract.deleteDocument(app.contentResolver, row.document))
                            } else {
                                check(app.ytDlpManager.roots.any { row.file.canonicalFile.parentFile == it.canonicalFile })
                                check(row.file.length() == row.bytes && row.file.delete())
                            }
                            row.videoId?.let { app.repository.deleteVideos(listOf(it)) }
                            row.jobs.forEach { app.repository.deleteDownloadJob(it) }
                        }.exceptionOrNull()?.let { "Could not complete deletion. Refresh storage." }.orEmpty()
                    }
                    revision++
                }
            }) { Text("Delete file") } })
    }
}
