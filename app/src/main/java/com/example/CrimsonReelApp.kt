package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.db.CrimsonReelDatabase
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.repo.MediaRepository
import com.example.media.MediaCacheManager
import com.example.media.PlayerController
import com.example.media.ScrubThumbnailCache
import com.example.ytdlp.BackgroundDownloadManager
import com.example.ytdlp.DownloadNotificationHelper
import com.example.ytdlp.YtDlpManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CrimsonReelApp : Application(), ImageLoaderFactory {

    val appLock by lazy { AppLock(this) }
    val options by lazy { Options(this) }

    lateinit var database: CrimsonReelDatabase
        private set
    lateinit var repository: MediaRepository
        private set
    lateinit var preferencesRepository: UserPreferencesRepository
        private set
    lateinit var cacheManager: MediaCacheManager
        private set
    lateinit var scrubThumbnailCache: ScrubThumbnailCache
        private set
    lateinit var playerController: PlayerController
        private set
    lateinit var ytDlpManager: YtDlpManager
        private set
    lateinit var downloadManager: BackgroundDownloadManager
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        DownloadNotificationHelper.ensureChannels(this)
        database = CrimsonReelDatabase.getInstance(this)
        repository = MediaRepository(
            videoDao = database.videoDao(),
            playlistDao = database.playlistDao(),
            downloadJobDao = database.downloadJobDao()
        )
        preferencesRepository = UserPreferencesRepository(this)
        cacheManager = MediaCacheManager(this)
        scrubThumbnailCache = ScrubThumbnailCache(this)
        playerController = PlayerController(
            context = this,
            repository = repository,
            cacheManager = cacheManager,
            scrubThumbnailCache = scrubThumbnailCache
        )
        ytDlpManager = YtDlpManager(this)
        downloadManager = BackgroundDownloadManager(
            appContext = this,
            repository = repository,
            ytDlpManager = ytDlpManager
        )

        downloadManager.monitor()

        // Keep PlayerController & BackgroundDownloadManager synced reactively with user preferences
        appScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                playerController.applyPreferences(prefs)
                downloadManager.applyDownloadPreferences(
                    multiConnection = prefs.multiConnectionDownloads,
                    connections = prefs.downloadConnections
                )
            }
        }
    }

    /**
     * Memory-optimized Coil ImageLoader with VideoFrameDecoder and strict cache ceilings
     * so long vertical libraries never trigger OOM crashes.
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_thumb_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
