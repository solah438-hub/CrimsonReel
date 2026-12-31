package com.example.viewmodel

import com.example.data.repo.eraseDownload
import com.example.data.repo.isManagedDownload
import com.example.ytdlp.preferred
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.CrimsonReelApp
import com.example.data.db.DownloadJob
import com.example.data.db.DownloadStatus
import com.example.data.db.Playlist
import com.example.data.db.PlaylistSummary
import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import com.example.data.prefs.UserPreferences
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.repo.MediaRepository
import com.example.media.MediaCacheManager
import com.example.media.VideoMetadataHelper
import com.example.util.FormatUtils
import com.example.util.VideoExportUtils
import com.example.ytdlp.BackgroundDownloadManager
import com.example.ytdlp.ResolvedFormat
import com.example.ytdlp.ResolvedMediaInfo
import com.example.ytdlp.YtDlpManager
import com.example.ytdlp.YtEngineStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    LATER("Watch Later"),
    IN_PROGRESS("In Progress"),
    VERTICAL_LONG("Vertical Long"),
    DOWNLOADED("Downloaded"),
    STREAMS("Streams")
}

enum class LibrarySort(val label: String) {
    RECENT_ADDED("Recently Added"),
    LAST_PLAYED("Last Played"),
    DURATION_DESC("Longest First"),
    TITLE_ASC("Title A–Z")
}

data class LibraryUiState(
    val videos: List<VideoItem> = emptyList(),
    val continueWatching: List<VideoItem> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val selectedSort: LibrarySort = LibrarySort.RECENT_ADDED,
    val searchQuery: String = "",
    val selectedVideoIds: Set<Long> = emptySet(),
    val isImporting: Boolean = false,
    val feedbackMessage: String? = null
)

class LibraryViewModel(
    private val appContext: Context,
    private val repository: MediaRepository
) : ViewModel() {

    private val _filter = MutableStateFlow(LibraryFilter.ALL)
    private val _sort = MutableStateFlow(LibrarySort.RECENT_ADDED)
    private val _search = MutableStateFlow("")
    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _isImporting = MutableStateFlow(false)
    private val _feedback = MutableStateFlow<String?>(null)

    private val library = combine(repository.allVideos, _filter, _sort, _search) { videos, filter, sort, search ->
        val q = search.trim().lowercase()
        val filtered = videos
            .filter { video ->
                val matchesFilter = when (filter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.FAVORITES -> video.favorite
                    LibraryFilter.LATER -> video.later
                    LibraryFilter.IN_PROGRESS -> video.hasResumePoint
                    LibraryFilter.VERTICAL_LONG -> video.isLongVertical || (video.isVertical && video.durationMs >= 180_000L)
                    LibraryFilter.DOWNLOADED -> video.sourceType == VideoSourceType.DOWNLOADED.name ||
                        video.sourceType == VideoSourceType.LOCAL_PICKER.name
                    LibraryFilter.STREAMS -> video.sourceType == VideoSourceType.REMOTE_STREAM.name
                }
                val matchesSearch = q.isEmpty() ||
                    video.title.lowercase().contains(q) ||
                    (video.sourcePlatform?.lowercase()?.contains(q) == true)
                matchesFilter && matchesSearch
            }
            .let { list ->
                when (sort) {
                    LibrarySort.RECENT_ADDED -> list
                    LibrarySort.LAST_PLAYED -> list.sortedByDescending { it.lastPlayedAt }
                    LibrarySort.DURATION_DESC -> list.sortedByDescending { it.durationMs }
                    LibrarySort.TITLE_ASC -> list.sortedBy { it.title.lowercase() }
                }
            }

        LibraryUiState(
            videos = filtered,
            continueWatching = videos.filter { it.hasResumePoint }.sortedByDescending { it.lastPlayedAt },
            selectedFilter = filter,
            selectedSort = sort,
            searchQuery = search
        )
    }.flowOn(Dispatchers.Default)

    val uiState = combine(library, repository.playlistSummaries, _selectedIds, _isImporting, _feedback) {
        base, playlists, ids, importing, message ->
        base.copy(playlists = playlists, selectedVideoIds = ids, isImporting = importing, feedbackMessage = message)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun selectAll() { _selectedIds.value = uiState.value.videos.map { it.id }.toSet() }

    fun batch(ids: List<Long>, action: String) {
        val dao = (appContext.applicationContext as CrimsonReelApp).database.videoDao()
        viewModelScope.launch(Dispatchers.IO) {
            ids.chunked(800).forEach {
                when (action) {
                    "favorite", "unfavorite" -> dao.favorites(it, action == "favorite")
                    "later", "unlater" -> dao.watchLater(it, action == "later")
                    "reset" -> dao.resetSelected(it)
                }
            }
            clearSelection()
            _feedback.value = "Updated " + ids.size + if (ids.size == 1) " video" else " videos"
        }
    }

    fun setFilter(filter: LibraryFilter) { clearSelection(); _filter.value = filter }
    fun setSort(sort: LibrarySort) { _sort.value = sort }
    fun setSearchQuery(query: String) { _search.value = query }
    fun clearFeedback() { _feedback.value = null }

    fun toggleSelection(videoId: Long) {
        _selectedIds.update { current ->
            if (videoId in current) current - videoId else current + videoId
        }
    }

    fun clearSelection() { _selectedIds.value = emptySet() }

    fun importPickedUris(uris: List<Uri>, targetPlaylistId: Long? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _isImporting.value = true
            var addedCount = 0
            val playlistVideoIds = mutableListOf<Long>()

            uris.forEach { uri ->
                // Best-effort persistable read permission for SAF & Photo Picker URIs
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }

                val uriStr = uri.toString()
                val existing = repository.getVideoByUri(uriStr)
                if (existing != null) {
                    playlistVideoIds.add(existing.id)
                    return@forEach
                }

                val placeholder = VideoItem(
                    title = FormatUtils.cleanTitleFromFileName(uri.lastPathSegment),
                    uriString = uriStr,
                    sourceType = VideoSourceType.LOCAL_PICKER.name,
                    sourcePlatform = "Local"
                )
                val insertedId = repository.insertVideo(placeholder)
                if (insertedId > 0L) {
                    addedCount++
                    playlistVideoIds.add(insertedId)
                    val meta = VideoMetadataHelper.extractLocalMetadata(appContext, uri, uriStr)
                    repository.updateVideoMetadata(
                        videoId = insertedId,
                        durationMs = meta.durationMs,
                        width = meta.width,
                        height = meta.height,
                        sizeBytes = meta.fileSizeBytes,
                        thumbnailPath = meta.thumbnailPath
                    )
                    if (meta.title.isNotBlank() && meta.title != "Untitled Video") {
                        repository.getVideoById(insertedId)?.let { fresh ->
                            repository.renameVideo(fresh, meta.title)
                        }
                    }
                }
            }

            if (targetPlaylistId != null && playlistVideoIds.isNotEmpty()) {
                repository.addVideosToPlaylist(targetPlaylistId, playlistVideoIds)
            }

            _isImporting.value = false
            _feedback.value = when {
                addedCount > 0 -> "Added $addedCount video${if (addedCount > 1) "s" else ""} to library"
                else -> "Selected video${if (uris.size > 1) "s are" else " is"} already in your library"
            }
        }
    }

    fun addVideosToPlaylist(playlistId: Long, videoIds: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addVideosToPlaylist(playlistId, videoIds)
            _selectedIds.value = emptySet()
            _feedback.value = "Added to playlist"
        }
    }

    fun createPlaylistAndAdd(name: String, videoIds: List<Long>) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val pid = repository.createPlaylist(name)
            if (videoIds.isNotEmpty()) {
                repository.addVideosToPlaylist(pid, videoIds)
            }
            _selectedIds.value = emptySet()
            _feedback.value = "Created playlist \"$name\""
        }
    }

    fun deleteVideos(targets: List<VideoItem>, erase: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val app = appContext.applicationContext as CrimsonReelApp
            val (downloads, libraryOnly) = targets.partition { erase && it.isManagedDownload() }
            val failed = mutableSetOf<Long>()
            if (libraryOnly.isNotEmpty()) repository.deleteVideos(libraryOnly.map { it.id })
            for (video in downloads) {
                try {
                    if (repository.getVideoById(video.id)?.uriString != video.uriString) continue
                    app.eraseDownload(video)
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failed += video.id
                }
            }
            _selectedIds.value = failed
            _feedback.value = when {
                failed.isNotEmpty() -> "Could not delete " + failed.size + " file(s). Entries kept. Check folder access."
                downloads.isEmpty() -> "Removed from library. Files kept on device."
                else -> "Removed from library and deleted " + downloads.size + " downloaded file(s)."
            }
        }
    }

    fun renameVideo(video: VideoItem, newTitle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.renameVideo(video, newTitle)
        }
    }

    fun resetVideoPosition(videoId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.resetPosition(videoId)
            _feedback.value = "Playback position reset"
        }
    }

    fun saveVideoToGallery(video: VideoItem) {
        viewModelScope.launch {
            _feedback.value = "Saving \"${video.title}\" to Gallery…"
            val result = VideoExportUtils.saveVideoToGallery(appContext, video)
            _feedback.value = result.getOrElse { it.message ?: "Failed to save video to Gallery." }
        }
    }

    fun showFeedback(message: String) {
        _feedback.value = message
    }
}

data class PlaylistsUiState(
    val summaries: List<PlaylistSummary> = emptyList(),
    val allVideos: List<VideoItem> = emptyList(),
    val activePlaylist: Playlist? = null,
    val activePlaylistVideos: List<VideoItem> = emptyList(),
    val feedbackMessage: String? = null
)

class PlaylistViewModel(private val repository: MediaRepository) : ViewModel() {

    private val _activePlaylistId = MutableStateFlow<Long?>(null)
    private val _activePlaylist = MutableStateFlow<Playlist?>(null)
    private val _activeVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    private val _feedback = MutableStateFlow<String?>(null)
    private var detailJobs: MutableList<Job> = mutableListOf()

    val uiState: StateFlow<PlaylistsUiState> = combine(
        repository.playlistSummaries,
        repository.allVideos,
        _activePlaylist,
        _activeVideos,
        _feedback
    ) { summaries, videos, active, activeVideos, msg ->
        PlaylistsUiState(
            summaries = summaries,
            allVideos = videos,
            activePlaylist = active,
            activePlaylistVideos = activeVideos,
            feedbackMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlaylistsUiState()
    )

    fun openPlaylist(playlistId: Long) {
        if (_activePlaylistId.value == playlistId) return
        _activePlaylistId.value = playlistId
        detailJobs.forEach { it.cancel() }
        detailJobs.clear()
        detailJobs += viewModelScope.launch {
            repository.observePlaylist(playlistId).collect { _activePlaylist.value = it }
        }
        detailJobs += viewModelScope.launch {
            repository.observePlaylistVideos(playlistId).collect { _activeVideos.value = it }
        }
    }

    fun createPlaylist(name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.createPlaylist(name, description)
            _feedback.value = "Created \"$name\""
        }
    }

    fun renamePlaylist(playlist: Playlist, name: String, description: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.renamePlaylist(playlist, name, description)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deletePlaylist(playlistId)
            _feedback.value = "Playlist deleted"
        }
    }

    fun addVideos(playlistId: Long, videoIds: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addVideosToPlaylist(playlistId, videoIds)
            _feedback.value = "Playlist updated"
        }
    }

    fun removeVideo(playlistId: Long, videoId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeVideoFromPlaylist(playlistId, videoId)
        }
    }

    fun moveItem(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val current = _activeVideos.value.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        _activeVideos.value = current
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderPlaylist(playlistId, current.map { it.id })
        }
    }

    fun clearFeedback() { _feedback.value = null }
}

data class ImportUiState(
    val urlInput: String = "",
    val isResolving: Boolean = false,
    val resolvedMedia: ResolvedMediaInfo? = null,
    val customTitle: String = "",
    val selectedFormat: ResolvedFormat? = null,
    val targetPlaylistId: Long? = null,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null,
    val engineStatus: YtEngineStatus = YtEngineStatus.UNINITIALIZED,
    val engineError: String? = null,
    val downloads: List<DownloadJob> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val pendingStreamVideo: VideoItem? = null
)

class ImportViewModel(
    private val appContext: Context,
    private val repository: MediaRepository,
    private val ytDlpManager: YtDlpManager,
    private val downloadManager: BackgroundDownloadManager
) : ViewModel() {

    private val _urlInput = MutableStateFlow("")
    private val _isResolving = MutableStateFlow(false)
    private val _resolved = MutableStateFlow<ResolvedMediaInfo?>(null)
    private val _customTitle = MutableStateFlow("")
    private val _selectedFormat = MutableStateFlow<ResolvedFormat?>(null)
    private val _targetPlaylistId = MutableStateFlow<Long?>(null)
    private val _error = MutableStateFlow<String?>(null)
    private val _feedback = MutableStateFlow<String?>(null)
    private val _pendingStream = MutableStateFlow<VideoItem?>(null)

    init {
        viewModelScope.launch {
            downloadManager.feedbackEvents.collect { msg ->
                _feedback.value = msg
            }
        }
    }

    private data class ImportFormState(
        val url: String,
        val resolving: Boolean,
        val resolved: ResolvedMediaInfo?,
        val customTitle: String,
        val selectedFormat: ResolvedFormat?,
        val targetPlaylistId: Long?,
        val error: String?,
        val feedback: String?,
        val pendingStream: VideoItem?
    )

    private val formFlow = combine(
        _urlInput, _isResolving, _resolved, _selectedFormat, _targetPlaylistId
    ) { url, res, info, fmt, pid ->
        ImportFormState(url, res, info, "", fmt, pid, null, null, null)
    }.combine(
        combine(_customTitle, _error, _feedback, _pendingStream) { title, e, f, p ->
            listOf(title, e, f, p)
        }
    ) { base, extras ->
        base.copy(
            customTitle = extras[0] as String,
            error = extras[1] as String?,
            feedback = extras[2] as String?,
            pendingStream = extras[3] as VideoItem?
        )
    }

    val uiState: StateFlow<ImportUiState> = combine(
        formFlow,
        ytDlpManager.engineStatus,
        ytDlpManager.engineError,
        repository.allDownloads,
        repository.playlistSummaries
    ) { form, engStatus, engErr, downloads, playlists ->
        ImportUiState(
            urlInput = form.url,
            isResolving = form.resolving,
            resolvedMedia = form.resolved,
            customTitle = form.customTitle,
            selectedFormat = form.selectedFormat,
            targetPlaylistId = form.targetPlaylistId,
            errorMessage = form.error,
            feedbackMessage = form.feedback,
            engineStatus = engStatus,
            engineError = engErr,
            downloads = downloads,
            playlists = playlists,
            pendingStreamVideo = form.pendingStream
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ImportUiState()
    )

    fun setUrlInput(url: String) {
        _urlInput.value = url
        _error.value = null
    }

    fun acceptSharedText(rawText: String) {
        val url = FormatUtils.extractFirstUrl(rawText) ?: rawText.trim()
        if (url.isNotEmpty()) {
            _urlInput.value = url
            fetchLinkInfo(url)
        }
    }

    fun setCustomTitle(title: String) { _customTitle.value = title }
    fun selectFormat(format: ResolvedFormat?) { _selectedFormat.value = format }
    fun selectTargetPlaylist(playlistId: Long?) { _targetPlaylistId.value = playlistId }
    fun clearError() { _error.value = null }
    fun clearFeedback() { _feedback.value = null }
    fun consumePendingStream() { _pendingStream.value = null }

    fun fetchLinkInfo(overrideUrl: String? = null) {
        val url = (overrideUrl ?: _urlInput.value).trim()
        if (url.isBlank() || !(url.startsWith("http://") || url.startsWith("https://"))) {
            _error.value = "Please paste a valid Facebook, TikTok, or video URL starting with https://"
            return
        }
        viewModelScope.launch {
            _isResolving.value = true
            _error.value = null
            _resolved.value = null
            _customTitle.value = ""
            val result = ytDlpManager.fetchInfo(url)
            _isResolving.value = false
            result.onSuccess { info ->
                _resolved.value = info
                _customTitle.value = info.title
                _selectedFormat.value = info.preferred((appContext.applicationContext as com.example.CrimsonReelApp).options.quality)
            }.onFailure { err ->
                _error.value = err.message ?: "Failed to resolve video metadata."
            }
        }
    }

    fun streamResolvedMedia() {
        val info = _resolved.value ?: return
        val finalTitle = _customTitle.value.trim().ifEmpty { info.title }
        val chosenUrl = _selectedFormat.value?.directUrl ?: info.bestStreamUrl
        if (chosenUrl.isNullOrBlank()) {
            _error.value = "No direct stream URL available. Try downloading locally instead."
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val existing = repository.getVideoByUri(chosenUrl)
            val videoId = existing?.id ?: repository.insertVideo(
                VideoItem(
                    title = finalTitle,
                    uriString = chosenUrl,
                    originalUrl = info.sourceUrl,
                    sourceType = VideoSourceType.REMOTE_STREAM.name,
                    sourcePlatform = info.platform,
                    durationMs = info.durationMs,
                    width = _selectedFormat.value?.width ?: info.width,
                    height = _selectedFormat.value?.height ?: info.height,
                    thumbnailPath = info.thumbnailUrl
                )
            )
            val targetPid = _targetPlaylistId.value
            if (targetPid != null && videoId > 0L) {
                repository.addVideosToPlaylist(targetPid, listOf(videoId))
            }
            val saved = if (videoId > 0L) repository.getVideoById(videoId) else existing
            if (saved != null) {
                _pendingStream.value = saved
            }
        }
    }

    fun startDownload() {
        val info = _resolved.value ?: return
        val finalTitle = _customTitle.value.trim().ifEmpty { info.title }
        val fmt = _selectedFormat.value
        val targetPlaylistId = _targetPlaylistId.value
        downloadManager.enqueueDownload(
            info = info,
            customTitle = finalTitle,
            format = fmt,
            targetPlaylistId = targetPlaylistId
        )
        _resolved.value = null
        _customTitle.value = ""
        _urlInput.value = ""
    }

    fun retryDownload(job: DownloadJob) {
        downloadManager.retryDownload(job)
    }

    fun cancelDownload(jobId: Long) {
        downloadManager.cancelDownload(jobId)
    }

    fun saveDownloadToGallery(job: DownloadJob) {
        val path = job.outputPath
        if (path.isNullOrBlank()) {
            _feedback.value = "Downloaded file path is unavailable."
            return
        }
        viewModelScope.launch {
            _feedback.value = "Saving \"${job.title}\" to Gallery…"
            val result = VideoExportUtils.saveFilePathToGallery(appContext, path, job.title)
            _feedback.value = result.getOrElse { it.message ?: "Failed to save video to Gallery." }
        }
    }

    fun showFeedback(message: String) {
        _feedback.value = message
    }

    fun clearFinishedDownloads() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearFinishedDownloads()
        }
    }

    fun warmupEngine() {
        viewModelScope.launch { ytDlpManager.ensureInitialized() }
    }
}

data class SettingsUiState(
    val prefs: UserPreferences = UserPreferences(),
    val cacheBytes: Long = 0L,
    val downloadsBytes: Long = 0L,
    val engineStatus: YtEngineStatus = YtEngineStatus.UNINITIALIZED,
    val engineError: String? = null,
    val feedbackMessage: String? = null
)

class SettingsViewModel(
    private val prefsRepo: UserPreferencesRepository,
    private val mediaRepo: MediaRepository,
    private val cacheManager: MediaCacheManager,
    private val ytDlpManager: YtDlpManager
) : ViewModel() {

    private val _cacheBytes = MutableStateFlow(0L)
    private val _downloadsBytes = MutableStateFlow(0L)
    private val _feedback = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsRepo.preferences,
        _cacheBytes,
        _downloadsBytes,
        ytDlpManager.engineStatus,
        ytDlpManager.engineError
    ) { prefs, cache, dls, eng, err ->
        SettingsUiState(
            prefs = prefs,
            cacheBytes = cache,
            downloadsBytes = dls,
            engineStatus = eng,
            engineError = err
        )
    }.combine(_feedback) { base, msg -> base.copy(feedbackMessage = msg) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SettingsUiState()
        )

    init {
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheBytes.value = cacheManager.getCacheSizeBytes()
            _downloadsBytes.value = ytDlpManager.getDownloadedSizeBytes() + mediaRepo.treeDownloadBytes()
        }
    }

    fun setAutoPlayNext(v: Boolean) = viewModelScope.launch { prefsRepo.setAutoPlayNext(v) }
    fun setDefaultSpeed(s: Float) = viewModelScope.launch { prefsRepo.setDefaultSpeed(s) }
    fun setDoubleTapSeek(sec: Int) = viewModelScope.launch { prefsRepo.setDoubleTapSeekSeconds(sec) }
    fun setHoldFor2x(v: Boolean) = viewModelScope.launch { prefsRepo.setHoldFor2xSpeed(v) }
    fun setBvGestures(v: Boolean) = viewModelScope.launch { prefsRepo.setBrightnessVolumeGestures(v) }
    fun setSwipeSeek(v: Boolean) = viewModelScope.launch { prefsRepo.setSwipeSeekEnabled(v) }
    fun setVSeekDefault(v: Boolean) = viewModelScope.launch { prefsRepo.setVerticalSwipeSeekDefault(v) }
    fun setHwDecoding(v: Boolean) = viewModelScope.launch { prefsRepo.setHardwareDecodingPriority(v) }
    fun setCacheLimitMb(mb: Int) = viewModelScope.launch {
        prefsRepo.setCacheLimitMb(mb)
        cacheManager.ensureCache(mb)
        refreshStorageStats()
    }
    fun setGestureSensitivity(v: Float) = viewModelScope.launch { prefsRepo.setGestureSensitivity(v) }
    fun setMultiConnectionDownloads(v: Boolean) = viewModelScope.launch { prefsRepo.setMultiConnectionDownloads(v) }
    fun setDownloadConnections(connections: Int) = viewModelScope.launch { prefsRepo.setDownloadConnections(connections) }
    fun setVolumeBoostPercent(percent: Int) = viewModelScope.launch { prefsRepo.setVolumeBoostPercent(percent) }
    fun setAudioSyncDelayMs(delayMs: Int) = viewModelScope.launch { prefsRepo.setAudioSyncDelayMs(delayMs) }

    fun clearStreamCache() {
        viewModelScope.launch(Dispatchers.IO) {
            cacheManager.clearCache()
            refreshStorageStats()
            _feedback.value = "Stream cache cleared"
        }
    }

    fun resetAllPositions() {
        viewModelScope.launch(Dispatchers.IO) {
            mediaRepo.resetAllPositions()
            _feedback.value = "All resume positions reset"
        }
    }

    fun initEngine() {
        viewModelScope.launch {
            val ok = ytDlpManager.ensureInitialized()
            _feedback.value = if (ok) "yt-dlp engine ready" else "Engine initialization failed"
        }
    }

    fun clearFeedback() { _feedback.value = null }
}

class CrimsonReelViewModelFactory(private val app: CrimsonReelApp) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(LibraryViewModel::class.java) ->
                LibraryViewModel(app, app.repository) as T
            modelClass.isAssignableFrom(PlaylistViewModel::class.java) ->
                PlaylistViewModel(app.repository) as T
            modelClass.isAssignableFrom(ImportViewModel::class.java) ->
                ImportViewModel(app, app.repository, app.ytDlpManager, app.downloadManager) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                SettingsViewModel(app.preferencesRepository, app.repository, app.cacheManager, app.ytDlpManager) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
