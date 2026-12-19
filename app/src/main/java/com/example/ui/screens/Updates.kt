package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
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
private data class Release(val version: String, val url: String, val size: Long, val digest: String)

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
    Release(tag.drop(1), url, apk.getLong("size"), apk.getString("digest"))
}

@Suppress("DEPRECATION")
private suspend fun download(context: Context, release: Release, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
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
                        progress(count.toFloat() / release.size)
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

private fun install(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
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
            text = { UpdatePanelContent(release) }, confirmButton = { TextButton(onClick = { notice = null }) { Text("Close") } })
    }
}

@Composable
fun UpdatePanel() = UpdatePanelContent(null)

@Composable
private fun UpdatePanelContent(initial: Release?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf(initial) }
    var message by remember { mutableStateOf("Checks GitHub Releases once a day on launch.") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var ready by remember { mutableStateOf<File?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("CrimsonReel " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.titleLarge)
        release?.let { Text("Available  ·  " + it.version + "  ·  " + FormatUtils.formatBytes(it.size)) }
        Text(message)
        if (busy) LinearProgressIndicator(progress = { progress })
        Button(enabled = !busy, onClick = {
            scope.launch {
                busy = true
                try {
                    val target = release
                    if (target == null) {
                        message = "Checking GitHub…"
                        release = latest()
                        message = if (release == null) "You're up to date." else "Android will ask before installation."
                    } else if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                        message = "Allow installs from CrimsonReel, then return and tap Download."
                        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
                    } else {
                        message = "Downloading and verifying…"
                        val apk = ready?.takeIf { it.exists() } ?: download(context, target) { progress = it }
                        ready = apk
                        message = "Verified. Confirm installation in Android."
                        install(context, apk)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    message = "Update unavailable. Check your connection or try again later."
                } finally { busy = false }
            }
        }) { Text(if (release == null) "Check for updates" else if (ready == null) "Download update" else "Install update") }
    }
}
