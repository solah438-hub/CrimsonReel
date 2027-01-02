package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.example.R
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.util.FormatUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val REPO = "solah438-hub/CrimsonReel"
private val downloadLock = Mutex()
private data class Release(val version: String, val url: String, val size: Long, val digest: String, val notes: List<String>)

internal fun releaseNotes(body: String): List<String> = body.lineSequence()
    .map { it.trim() }
    .filterNot { it.isBlank() || it.startsWith("#") || it.startsWith("SHA-256:", true) ||
        it.startsWith("Install over the previous") || it.startsWith("**Full Changelog") }
    .map { it.removePrefix("- ").removePrefix("* ").removePrefix("• ")
        .replace("**", "").replace("`", "").trim().take(600) }
    .filter { it.isNotEmpty() }.take(40).toList()

internal fun newer(version: String, installed: String): Boolean {
    fun parts(s: String) = s.removePrefix("v").split(".").map { it.toInt() }.also { require(it.size == 3) }
    val base = parts(installed)
    parts(version).forEachIndexed { i, n -> if (base[i] != n) return n > base[i] }
    return false
}

private fun <T> request(url: String, read: (java.io.InputStream) -> T): T {
    val conn = URL(url).openConnection() as HttpsURLConnection
    return try {
        conn.setRequestProperty("User-Agent", "CrimsonReel/" + BuildConfig.VERSION_NAME)
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        check(conn.responseCode == 200) { "GitHub returned HTTP " + conn.responseCode }
        conn.inputStream.use(read)
    } finally { conn.disconnect() }
}

private suspend fun latest() = withContext(Dispatchers.IO) {
    val json = request("https://api.github.com/repos/$REPO/releases/latest") { JSONObject(it.bufferedReader().readText()) }
    val tag = json.getString("tag_name")
    require(tag.matches(Regex("v[0-9]+[.][0-9]+[.][0-9]+")))
    if (!newer(tag, BuildConfig.VERSION_NAME)) return@withContext null
    val assets = json.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.first { it.getString("name") == "CrimsonReel.apk" }
    val url = apk.getString("browser_download_url")
    require(url == "https://github.com/$REPO/releases/download/$tag/CrimsonReel.apk")
    Release(tag.drop(1), url, apk.getLong("size"), apk.getString("digest"), releaseNotes(json.optString("body", "")))
}

@Suppress("DEPRECATION")
private suspend fun download(context: Context, release: Release, progress: (Long) -> Unit) = withContext(Dispatchers.IO) {
    downloadLock.withLock {
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(folder, "update.part")
        val output = File(folder, "CrimsonReel.apk")
        try {
            require(release.size in 1L..500_000_000L)
            val hash = MessageDigest.getInstance("SHA-256")
            var count = 0L
            request(release.url) { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n == -1) break
                        count += n
                        require(count <= release.size)
                        hash.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                        progress(count)
                    }
                }
            }
            check(count == release.size && release.digest == "sha256:" + hash.digest().joinToString("") { "%02x".format(it) })
            check(file.renameTo(output))
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val info = checkNotNull(pm.getPackageArchiveInfo(output.path, flags))
            val installed = pm.getPackageInfo(context.packageName, flags)
            fun signer(pkg: android.content.pm.PackageInfo) = if (Build.VERSION.SDK_INT >= 28)
                pkg.signingInfo!!.apkContentsSigners.single() else pkg.signatures!!.single()
            check(info.packageName == context.packageName && info.versionName == release.version &&
                PackageInfoCompat.getLongVersionCode(info) > PackageInfoCompat.getLongVersionCode(installed) &&
                signer(info) == signer(installed))
            output
        } catch (e: Exception) {
            file.delete()
            output.delete()
            throw e
        }
    }
}

private fun installer(context: Context, file: File): Intent {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

@Composable
fun UpdateNotice() {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<Release?>(null) }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - prefs.getLong("checked", 0) > 86400000L) {
            runCatching { latest() }.onSuccess {
                prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
                notice = it
            }
        }
    }
    notice?.let { release ->
        AlertDialog(onDismissRequest = { notice = null }, title = { Text("Update available") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { UpdatePanelContent(release) } }, confirmButton = { TextButton(onClick = { notice = null }) { Text("Close") } })
    }
}

@Composable
fun UpdatePanel() = UpdatePanelContent(null)

@Composable
private fun UpdatePanelContent(initial: Release?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current
    val reduced = com.example.reelApp().options.reduced == 1
    val installedNotes = remember {
        context.resources.openRawResource(R.raw.changelog).bufferedReader().use { releaseNotes(it.readText()) }
    }
    var release by remember { mutableStateOf(initial) }
    var stage by remember { mutableStateOf(if (initial == null) Stage.Checking else Stage.Available) }
    var error by remember { mutableStateOf<String?>(null) }
    var received by remember { mutableLongStateOf(0L) }
    var ready by remember { mutableStateOf<File?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Android replaces this process after a successful update. A return is not proof of success.
        stage = if (ready != null) Stage.Ready else if (release != null) Stage.Available else Stage.Current
    }

    suspend fun checkRelease() {
        stage = Stage.Checking
        error = null
        try {
            release = latest()
            stage = if (release == null) Stage.Current else Stage.Available
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            stage = Stage.Offline
        }
    }
    LaunchedEffect(Unit) { if (initial == null) checkRelease() }

    fun update() {
        if (stage.busy) return
        scope.launch {
            val target = release ?: return@launch checkRelease()
            error = null
            try {
                if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                    error = "Allow installs from CrimsonReel, then return and try again."
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + context.packageName)))
                    return@launch
                }
                val apk = ready?.takeIf { it.exists() } ?: run {
                    ready = null
                    received = 0L
                    stage = Stage.Downloading
                    download(context, target) { bytes ->
                        received = bytes
                        if (bytes == target.size) stage = Stage.Verifying
                    }.also { ready = it }
                }
                stage = Stage.Opening
                if (!reduced) delay(450)
                owner.lifecycle.withResumed { launcher.launch(installer(context, apk)) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = when (stage) {
                    Stage.Verifying -> "Couldn’t verify this update. Download it again."
                    Stage.Opening -> "Couldn’t open the installer. Try again."
                    Stage.Downloading -> "Download stopped. Check your connection and available storage."
                    else -> "Allow installs from CrimsonReel in Android settings."
                }
                stage = if (ready != null) Stage.Ready else Stage.Available
            }
        }
    }

    val target = release
    val fraction = if (target == null || target.size <= 0) 0f else
        (received.toDouble() / target.size).toFloat().coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                UpdateEmblem(stage, fraction, reduced)
                Text(stage.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(when (stage) {
                    Stage.Downloading -> FormatUtils.formatBytes(received) + " of " + FormatUtils.formatBytes(target!!.size)
                    Stage.Verifying -> "Checking the file and signing certificate"
                    Stage.Opening -> "Confirm the update in Android"
                    Stage.Offline -> "Check your connection and try again"
                    else -> if (target != null) "Version "+target.version+"  ·  "+FormatUtils.formatBytes(target.size)
                        else "CrimsonReel "+BuildConfig.VERSION_NAME
                }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                Button(onClick = ::update, enabled = !stage.busy, modifier = Modifier.fillMaxWidth()) {
                    Text(when {
                        stage.busy -> stage.action
                        ready != null -> "Install update"
                        target != null -> "Download update"
                        else -> "Check for updates"
                    })
                }
            }
        }
        if (target != null) {
            Changes("What’s new · "+target.version, target.notes)
        }
        if (initial == null) {
            Changes("Installed · "+BuildConfig.VERSION_NAME, installedNotes)
            Text("CrimsonReel also checks GitHub Releases once a day on launch.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}

private enum class Stage(val title: String, val action: String = "") {
    Checking("Checking for updates", "Checking…"),
    Current("You’re up to date"),
    Offline("Can’t reach GitHub"),
    Available("Update available"),
    Downloading("Downloading update", "Downloading…"),
    Verifying("Verifying update", "Verifying…"),
    Opening("Opening installer", "Waiting for Android…"),
    Ready("Ready to install");

    val busy get() = action.isNotEmpty()
}

@Composable
private fun UpdateEmblem(stage: Stage, fraction: Float, reduced: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    val progress by animateFloatAsState(fraction, if (reduced) snap() else tween(180), label = "APK progress")
    Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(76.dp)) {}
        if (stage == Stage.Downloading) {
            CircularProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxSize(),
                color = color, trackColor = color.copy(alpha = 0.15f))
        } else if (stage.busy && !reduced) {
            CircularProgressIndicator(Modifier.fillMaxSize(), color = color)
        }
        AnimatedContent(stage, transitionSpec = {
            if (reduced) fadeIn(tween(60)) togetherWith fadeOut(tween(60))
            else (scaleIn(initialScale = 0.72f) + fadeIn(tween(200))) togetherWith
                (scaleOut(targetScale = 1.12f) + fadeOut(tween(130)))
        }, contentAlignment = Alignment.Center, label = "Update status") { state ->
            val tint = MaterialTheme.colorScheme.onPrimaryContainer
            if (state == Stage.Downloading) {
                Text((fraction * 100).toInt().toString()+"%", color = tint, style = MaterialTheme.typography.titleMedium)
            } else {
                Icon(when (state) {
                    Stage.Current -> Icons.Rounded.Check
                    Stage.Offline -> Icons.Rounded.CloudOff
                    Stage.Available -> Icons.Rounded.Download
                    Stage.Verifying -> Icons.Rounded.VerifiedUser
                    Stage.Opening, Stage.Ready -> Icons.Rounded.InstallMobile
                    else -> Icons.Rounded.Sync
                }, null, tint = tint, modifier = Modifier.size(34.dp))
            }
        }
    }
}

@Composable
private fun Changes(title: String, notes: List<String>) {
    SettingsGroupCard(title) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (notes.isEmpty()) Text("No release notes were published.")
            notes.forEach { note ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("•", color = MaterialTheme.colorScheme.primary)
                    Text(note, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
