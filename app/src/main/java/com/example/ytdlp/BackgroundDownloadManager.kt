package com.example.ytdlp

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.data.db.DownloadJob
import com.example.data.db.DownloadStatus
import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import com.example.data.repo.MediaRepository
import com.example.media.VideoMetadataHelper
import com.example.util.FormatUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Application-scoped download coordinator so yt-dlp downloads continue seamlessly in the
 * background when SharePanelActivity closes or when the user switches tabs/apps,
 * posting ongoing progress and completion notifications.
 */
class BackgroundDownloadManager(
    private val appContext: Context,
    private val repository: MediaRepository,
    private val ytDlpManager: YtDlpManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val network = appContext.getSystemService(ConnectivityManager::class.java)
    private val options get() = (appContext as com.example.CrimsonReelApp).options
    private val retries = mutableMapOf<Long, Int>()
    private val pending = setOf("QUEUED", "WAITING", "DOWNLOADING", "RESOLVING")

    fun monitor() {
        network.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) = reconcile()
            override fun onAvailable(network: Network) = reconcile()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = reconcile()
        })
        reconcile()
    }

    private fun allowed(): Boolean {
        val caps = network.getNetworkCapabilities(network.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            (options.wifi == 0 || caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
    }

    fun reconcile() {
        scope.launch {
            lock.withLock {
                val online = allowed()
                repository.allDownloads.first().filter { it.status in pending }.forEach { row ->
                    if (!online) {
                        if (row.status != "WAITING") stopLocked(row, "WAITING")
                    } else if (!activeJobs.containsKey(row.id)) launchLocked(row)
                }
            }
        }
    }

    private fun process(row: DownloadJob) = "crimson_dl_"+row.id+"_"+row.createdAt

    private suspend fun stopLocked(row: DownloadJob, status: String) {
        retries.remove(row.id)
        val worker = activeJobs.remove(row.id)
        worker?.cancel()
        repository.updateDownloadJob(row.id, status, row.progressPercent)
        if (worker != null) {
            // A request may still be starting inside native code. Never overlap two writers.
            while (!worker.isCompleted) {
                ytDlpManager.cancelDownload(process(row))
                delay(100)
            }
        }
        if (activeJobs.isEmpty()) DownloadService.stop(appContext)
    }

    @Volatile
    private var multiConnectionEnabled: Boolean = true

    @Volatile
    private var downloadConnections: Int = 8

    private val _feedbackEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val feedbackEvents: SharedFlow<String> = _feedbackEvents.asSharedFlow()

    fun applyDownloadPreferences(multiConnection: Boolean, connections: Int) {
        multiConnectionEnabled = multiConnection
        downloadConnections = connections.coerceIn(1, 16)
    }

    fun enqueueDownload(
        info: ResolvedMediaInfo,
        customTitle: String,
        format: ResolvedFormat?,
        targetPlaylistId: Long?
    ) {
        val finalTitle = customTitle.trim().ifEmpty { info.title }
        scope.launch {
            repository.createDownloadJob(
                DownloadJob(
                    sourceUrl = info.sourceUrl,
                    title = finalTitle,
                    platform = info.platform,
                    thumbnailUrl = info.thumbnailUrl,
                    formatId = format?.formatId,
                    qualityLabel = format?.label ?: "Best MP4",
                    status = DownloadStatus.QUEUED.name,
                    targetPlaylistId = targetPlaylistId
                )
            )
            _feedbackEvents.tryEmit("Queued "+finalTitle)
            reconcile()
        }
    }

    fun retryDownload(job: DownloadJob) {
        scope.launch {
            lock.withLock {
                val row = repository.getDownloadJob(job.id) ?: return@withLock
                if (row.status in setOf("PAUSED","FAILED","CANCELLED","WAITING")) {
                    repository.updateDownloadJob(row.id, "QUEUED", row.progressPercent)
                }
            }
            reconcile()
        }
    }

    fun pauseDownload(id: Long) = change(id, "PAUSED")
    fun cancelDownload(jobId: Long) = change(jobId, "CANCELLED")

    private fun change(id: Long, status: String) {
        scope.launch {
            lock.withLock {
                val row = repository.getDownloadJob(id) ?: return@withLock
                if (row.status in pending || row.status == "PAUSED") stopLocked(row, status)
            }
        }
    }

    private suspend fun launchLocked(row: DownloadJob) {
        val jobId = row.id
        val processId = process(row)
        val title = row.title
        val platform = row.platform
        val url = row.sourceUrl
        val formatId = row.formatId
        val targetPlaylistId = row.targetPlaylistId
        repository.updateDownloadJob(jobId, "DOWNLOADING", row.progressPercent)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val owner = currentCoroutineContext().job
            try {
                val useMulti = multiConnectionEnabled && downloadConnections > 1
                val connections = if (useMulti) downloadConnections else 1

                DownloadService.startOrUpdate(
                    context = appContext,
                    source = platform,
                    title = title,
                    progressPercent = 0f,
                    activeCount = activeJobs.size.coerceAtLeast(1),
                    detailText = if (useMulti) "Starting ${connections}× download…" else "Starting download…"
                )

                var lastDbWrite = 0L
                var lastNotifyWrite = 0L

                val result = ytDlpManager.downloadVideo(
                    processId = processId,
                    url = url,
                    formatId = formatId,
                    fileTitle = title,
                    multiConnection = useMulti,
                    concurrentFragments = connections
                ) { percent, speed, etaSec ->
                    if (!owner.isActive) return@downloadVideo
                    val now = System.currentTimeMillis()
                    val etaStr = if (etaSec > 0L) FormatUtils.formatDuration(etaSec * 1000L) else ""
                    if (now - lastDbWrite > 350L) {
                        lastDbWrite = now
                        scope.launch {
                            lock.withLock {
                                if (activeJobs[jobId] !== owner) return@withLock
                                repository.updateDownloadJob(
                                    id = jobId,
                                    status = DownloadStatus.DOWNLOADING.name,
                                    progress = percent,
                                    speedText = speed,
                                    etaText = etaStr
                                )
                            }
                        }
                    }
                    if (now - lastNotifyWrite > 650L) {
                        lastNotifyWrite = now
                        val detail = buildString {
                            append("${percent.toInt()}%")
                            if (speed.isNotBlank()) append(" • $speed")
                            if (useMulti) append(" • ${connections}×")
                            if (etaStr.isNotBlank()) append(" • ETA $etaStr")
                        }
                        DownloadNotificationHelper.postProgress(
                            context = appContext,
                            source = platform,
                            title = title,
                            progressPercent = percent,
                            activeCount = activeJobs.size.coerceAtLeast(1),
                            detailText = detail
                        )
                    }
                }

                lock.withLock {
                    if (activeJobs[jobId] !== owner) return@withLock
                    result.onSuccess { file: File ->
                        retries.remove(jobId)
                        val uri = publishDownload(appContext, file, options.folder)
                        val uriStr = uri.toString()
                        val meta = VideoMetadataHelper.extractLocalMetadata(appContext, uri, uriStr)
                        val vidId = repository.insertVideo(
                            VideoItem(
                                title = title,
                                uriString = uriStr,
                                originalUrl = url,
                                sourceType = VideoSourceType.DOWNLOADED.name,
                                sourcePlatform = platform,
                                durationMs = meta.durationMs,
                                width = meta.width,
                                height = meta.height,
                                fileSizeBytes = file.length(),
                                thumbnailPath = meta.thumbnailPath
                            )
                        )
                        if (targetPlaylistId != null && vidId > 0L && repository.observePlaylist(targetPlaylistId).first() != null) {
                            repository.addVideosToPlaylist(targetPlaylistId, listOf(vidId))
                        }
                        repository.updateDownloadJob(
                            id = jobId,
                            status = DownloadStatus.COMPLETED.name,
                            progress = 100f,
                            outputPath = if (uri.scheme == "content") uriStr else file.absolutePath
                        )
                        if (uri.scheme == "content") file.delete()
                        _feedbackEvents.tryEmit("Saved \"$title\" to Library")
                        DownloadNotificationHelper.postCompleted(
                            context = appContext,
                            jobId = jobId,
                            videoId = vidId,
                            title = title,
                            platform = platform
                        )
                    }.onFailure { err ->
                        val current = repository.getDownloadJob(jobId)
                        val attempt = retries[jobId] ?: 0
                        val temporary = listOf("connection", "timed out", "network", "temporary failure", "incomplete read", "http error 50")
                            .any { err.message.orEmpty().contains(it, true) }
                        if (!allowed()) {
                            repository.updateDownloadJob(jobId, "WAITING", current?.progressPercent ?: 0f)
                        } else if (temporary && attempt < 3) {
                            retries[jobId] = attempt + 1
                            repository.updateDownloadJob(jobId, "WAITING", current?.progressPercent ?: 0f,
                                errorMessage = "Connection interrupted · retry " + (attempt + 1) + " of 3")
                            scope.launch {
                                delay(10000L shl attempt)
                                reconcile()
                            }
                        } else if (current?.status != DownloadStatus.CANCELLED.name) {
                            retries.remove(jobId)
                            val errorMsg = err.message ?: "Download failed."
                            repository.updateDownloadJob(
                                id = jobId,
                                status = DownloadStatus.FAILED.name,
                                progress = current?.progressPercent ?: 0f,
                                errorMessage = errorMsg
                            )
                            DownloadNotificationHelper.postFailed(
                                context = appContext,
                                jobId = jobId,
                                title = title,
                                error = errorMsg
                            )
                        }
                    }

                    activeJobs.remove(jobId)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                lock.withLock {
                    if (activeJobs.remove(jobId, owner)) {
                        repository.updateDownloadJob(jobId, "FAILED", row.progressPercent, errorMessage = error.message)
                    }
                }
            } finally {
                if (activeJobs.isEmpty()) DownloadService.stop(appContext)
            }
        }
        activeJobs[jobId] = job
        job.start()
    }
}
