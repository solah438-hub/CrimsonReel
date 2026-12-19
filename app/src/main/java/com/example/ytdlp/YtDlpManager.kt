package com.example.ytdlp

import android.content.Context
import android.os.Environment
import com.example.util.FormatUtils
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

enum class YtEngineStatus {
    UNINITIALIZED,
    INITIALIZING,
    READY,
    ERROR
}

data class ResolvedFormat(
    val formatId: String,
    val label: String,
    val ext: String,
    val width: Int,
    val height: Int,
    val directUrl: String?,
    val fileSizeBytes: Long
)

data class ResolvedMediaInfo(
    val sourceUrl: String,
    val title: String,
    val platform: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val bestStreamUrl: String?,
    val width: Int,
    val height: Int,
    val formats: List<ResolvedFormat>
)

fun ResolvedMediaInfo.preferred(limit: Int): ResolvedFormat? {
    val known = formats.filter { it.height > 0 }
    return if (limit <= 0 || known.isEmpty()) formats.firstOrNull()
    else known.filter { it.height <= limit }.maxByOrNull { it.height } ?: known.minByOrNull { it.height }
}

class YtDlpManager(private val context: Context) {

    private val initMutex = Mutex()
    private val _engineStatus = MutableStateFlow(YtEngineStatus.UNINITIALIZED)
    val engineStatus: StateFlow<YtEngineStatus> = _engineStatus.asStateFlow()

    private val _engineError = MutableStateFlow<String?>(null)
    val engineError: StateFlow<String?> = _engineError.asStateFlow()

    val downloadsDir by lazy { File(context.filesDir, "downloads/CrimsonReel").apply { mkdirs() } }
    val roots get() = listOfNotNull(downloadsDir, context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)?.resolve("CrimsonReel")).distinct()

    suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (_engineStatus.value == YtEngineStatus.READY) return@withLock true
            _engineStatus.value = YtEngineStatus.INITIALIZING
            _engineError.value = null
            try {
                YoutubeDL.getInstance().init(context)
                runCatching { FFmpeg.getInstance().init(context) }
                _engineStatus.value = YtEngineStatus.READY
                true
            } catch (t: Throwable) {
                _engineError.value = t.localizedMessage ?: "Failed to initialize embedded yt-dlp engine."
                _engineStatus.value = YtEngineStatus.ERROR
                false
            }
        }
    }

    suspend fun fetchInfo(url: String): Result<ResolvedMediaInfo> = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) {
            return@withContext Result.failure(
                IllegalStateException(_engineError.value ?: "yt-dlp engine unavailable.")
            )
        }
        try {
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--socket-timeout", "20")
            }
            val info = YoutubeDL.getInstance().getInfo(request)
            val platform = FormatUtils.detectPlatform(url)
            val rawFormats = info.formats.orEmpty()

            val usableFormats = rawFormats
                .filter { !it.url.isNullOrBlank() && it.vcodec != "none" }
                .sortedByDescending { (it.height) * (it.width.coerceAtLeast(1)) }
                .distinctBy { "${it.height}_${it.ext}" }
                .map { fmt ->
                    val extSafe = fmt.ext ?: "mp4"
                    val label = when {
                        fmt.height > 0 -> "${fmt.height}p ${extSafe.uppercase()}"
                        !fmt.format.isNullOrBlank() -> fmt.format!!
                        else -> extSafe.uppercase()
                    }
                    ResolvedFormat(
                        formatId = fmt.formatId.orEmpty(),
                        label = label,
                        ext = extSafe,
                        width = fmt.width,
                        height = fmt.height,
                        directUrl = fmt.url,
                        fileSizeBytes = fmt.fileSize
                    )
                }

            val bestProgressive = rawFormats.firstOrNull {
                !it.url.isNullOrBlank() && it.vcodec != "none" && it.acodec != "none"
            } ?: rawFormats.firstOrNull { !it.url.isNullOrBlank() && it.vcodec != "none" }

            val directStreamUrl = bestProgressive?.url ?: info.url
            val resolvedWidth = bestProgressive?.width ?: info.formats?.firstOrNull()?.width ?: 0
            val resolvedHeight = bestProgressive?.height ?: info.formats?.firstOrNull()?.height ?: 0

            Result.success(
                ResolvedMediaInfo(
                    sourceUrl = url,
                    title = info.title?.trim().takeUnless { it.isNullOrEmpty() }
                        ?: "$platform Video",
                    platform = platform,
                    thumbnailUrl = info.thumbnail,
                    durationMs = info.duration.toLong().coerceAtLeast(0L) * 1000L,
                    bestStreamUrl = directStreamUrl,
                    width = resolvedWidth,
                    height = resolvedHeight,
                    formats = usableFormats
                )
            )
        } catch (t: Throwable) {
            Result.failure(
                IllegalStateException(humanizeError(t.localizedMessage))
            )
        }
    }

    suspend fun downloadVideo(
        processId: String,
        url: String,
        formatId: String?,
        fileTitle: String,
        multiConnection: Boolean = true,
        concurrentFragments: Int = 8,
        onProgress: (percent: Float, speed: String, etaSec: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) {
            return@withContext Result.failure(
                IllegalStateException(_engineError.value ?: "yt-dlp engine unavailable.")
            )
        }
        try {
            if (!downloadsDir.exists()) downloadsDir.mkdirs()
            val safePrefix = fileTitle
                .replace(Regex("""[^a-zA-Z0-9_\- ]"""), "")
                .trim()
                .take(48)
                .ifEmpty { "clip" }
                .replace(Regex("[ _]+"), "_").trim('_').ifEmpty { "clip" }
            val stamp = processId
            val outputTemplate = "${downloadsDir.absolutePath}/${safePrefix}_$stamp.%(ext)s"
            val safeConnections = concurrentFragments.coerceIn(1, 16)

            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("--continue")
                addOption("--part")
                addOption("--restrict-filenames")
                if (multiConnection && safeConnections > 1) {
                    addOption("--concurrent-fragments", safeConnections.toString())
                    addOption("--http-chunk-size", "10M")
                    addOption("--buffer-size", "16K")
                    addOption("--retries", "5")
                    addOption("--fragment-retries", "5")
                } else {
                    addOption("--retries", "3")
                }
                addOption("-o", outputTemplate)
                if (!formatId.isNullOrBlank()) {
                    addOption("-f", "$formatId+bestaudio/$formatId")
                } else {
                    addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best")
                }
                addOption("--merge-output-format", "mp4")
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                val speed = Regex("""at\s+([^\s]+/s)""").find(line)?.groupValues?.getOrNull(1).orEmpty()
                onProgress(progress.coerceIn(0f, 100f), speed, etaInSeconds)
            }

            val outputFile = downloadsDir.listFiles()
                ?.filter { it.isFile && it.length() > 0 && it.nameWithoutExtension == "${safePrefix}_$stamp" && it.extension.lowercase() in setOf("mp4", "webm", "mkv", "mov", "m4v", "ts", "3gp") }
                ?.maxByOrNull { it.lastModified() }
                ?: return@withContext Result.failure(
                    IllegalStateException("Download completed, but output file could not be located.")
                )

            Result.success(outputFile)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(humanizeError(t.localizedMessage)))
        }
    }

    fun cancelDownload(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    fun getDownloadedSizeBytes(): Long {
        if (!downloadsDir.exists()) return 0L
        return roots.sumOf { root -> root.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
    }

    private fun humanizeError(raw: String?): String {
        val msg = raw.orEmpty()
        return when {
            msg.contains("private", ignoreCase = true) || msg.contains("login", ignoreCase = true) ->
                "This Facebook or TikTok video is private or requires login. Download it manually and add it from Gallery."
            msg.contains("Unsupported URL", ignoreCase = true) ->
                "This link isn't supported directly. Try copying the full video post URL."
            msg.contains("timeout", ignoreCase = true) || msg.contains("network", ignoreCase = true) ->
                "Network timed out while reaching the source. Tap Retry in a moment."
            msg.isNotBlank() -> msg.lines().lastOrNull { it.isNotBlank() }?.take(180) ?: "Failed to process link."
            else -> "Unable to process link with yt-dlp."
        }
    }
}
