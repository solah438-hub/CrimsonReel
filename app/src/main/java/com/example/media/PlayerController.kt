package com.example.media

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import com.example.data.prefs.UserPreferences
import com.example.data.repo.MediaRepository
import com.example.ytdlp.DownloadNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val queue: List<VideoItem> = emptyList(),
    val currentIndex: Int = -1,
    val currentVideo: VideoItem? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val baseSpeed: Float = 1.0f,
    val isHold2xActive: Boolean = false,
    val isControlsLocked: Boolean = false,
    val isFillMode: Boolean = false,
    val swipeGesturesEnabled: Boolean = true,
    val verticalSeekMode: Boolean = false,
    val autoPlayNext: Boolean = true,
    val volumeBoostPercent: Int = 100,
    val audioSyncDelayMs: Int = 0,
    val upNextCountdownSec: Int? = null,
    val errorMessage: String? = null,
    val activePlaylistName: String? = null
) {
    val activeSpeed: Float
        get() = if (isHold2xActive) 2.0f else baseSpeed

    val nextVideo: VideoItem?
        get() = if (currentIndex >= 0 && currentIndex + 1 < queue.size) queue[currentIndex + 1] else null

    val previousVideo: VideoItem?
        get() = if (currentIndex > 0 && currentIndex < queue.size) queue[currentIndex - 1] else null

    val isCurrentRemote: Boolean
        get() = currentVideo?.sourceType == VideoSourceType.REMOTE_STREAM.name
}

/**
 * Single reusable hardware-accelerated Media3 ExoPlayer controller engineered for
 * multi-hour vertical videos: strict buffer caps, LRU segment caching, automatic
 * position checkpointing, hold-to-2x speed, and playlist auto-play sequencing.
 */
@OptIn(UnstableApi::class)
class PlayerController(
    private val context: Context,
    private val repository: MediaRepository,
    private val cacheManager: MediaCacheManager,
    val scrubThumbnailCache: ScrubThumbnailCache
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var _exoPlayer: ExoPlayer? = null
    val exoPlayer: ExoPlayer?
        get() = _exoPlayer

    private var currentPrefs: UserPreferences = UserPreferences()
    private var progressJob: Job? = null
    private var countdownJob: Job? = null
    private var lastCheckpointTime = 0L
    private var lastPersistedSignature = ""
    private var isSeekingUser = false

    @Volatile
    private var audioSyncDelayMs: Int = 0
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    /**
     * Shifts the reported audio clock position so users can dial out Bluetooth latency
     * (-500 ms to +500 ms) live with zero rebuffering or extra PCM buffers.
     */
    private inner class AudioSyncSink(delegate: AudioSink) : ForwardingAudioSink(delegate) {
        override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
            val rawUs = super.getCurrentPositionUs(sourceEnded)
            if (rawUs == AudioSink.CURRENT_POSITION_NOT_SET) return rawUs
            val offsetUs = audioSyncDelayMs * 1000L
            return (rawUs + offsetUs).coerceAtLeast(0L)
        }
    }

    fun applyPreferences(prefs: UserPreferences) {
        val boostChanged = currentPrefs.volumeBoostPercent != prefs.volumeBoostPercent
        val syncChanged = currentPrefs.audioSyncDelayMs != prefs.audioSyncDelayMs
        currentPrefs = prefs
        if (boostChanged) {
            applyVolumeBoost(prefs.volumeBoostPercent)
        }
        if (syncChanged) {
            audioSyncDelayMs = prefs.audioSyncDelayMs.coerceIn(-500, 500)
        }
        _uiState.update {
            it.copy(
                autoPlayNext = prefs.autoPlayNext,
                volumeBoostPercent = if (boostChanged) prefs.volumeBoostPercent.coerceIn(100, 200) else it.volumeBoostPercent,
                audioSyncDelayMs = if (syncChanged) prefs.audioSyncDelayMs.coerceIn(-500, 500) else it.audioSyncDelayMs
            )
        }
    }

    private fun ensurePlayer(isRemote: Boolean): ExoPlayer {
        val existing = _exoPlayer
        if (existing != null) return existing

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val defaultSink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
                return AudioSyncSink(defaultSink)
            }
        }.apply {
            setEnableDecoderFallback(true)
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        }

        // Memory-safe load control for 1–2 hour vertical files:
        // Keep forward buffer lean (15–30s) and back buffer tiny (5s) so RAM stays flat.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 10_000,
                /* maxBufferMs = */ 28_000,
                /* bufferForPlaybackMs = */ 1_200,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500
            )
            .setBackBuffer(5_000, /* retainBackBufferFromKeyframe = */ false)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val trackSelector = DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setTunnelingEnabled(false)
                    .setForceLowestBitrate(false)
            )
        }

        val dataSourceFactory = cacheManager.buildDataSourceFactory(currentPrefs.cacheLimitMb, isRemote)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                player.addListener(playerListener)
                _exoPlayer = player
                attachLoudnessEnhancer(player.audioSessionId)
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachLoudnessEnhancer(audioSessionId)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                DownloadNotificationHelper.cancelContinueWatching(context)
            } else {
                persistPositionNow(completed = false)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = _exoPlayer ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _uiState.update { it.copy(isBuffering = true, isEnded = false) }
                }
                Player.STATE_READY -> {
                    val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isEnded = false,
                            durationMs = dur,
                            errorMessage = null
                        )
                    }
                    syncDurationIfMissing(dur)
                }
                Player.STATE_ENDED -> {
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            isEnded = true,
                            positionMs = it.durationMs
                        )
                    }
                    persistPositionNow(completed = true)
                    maybeStartUpNextCountdown()
                }
                Player.STATE_IDLE -> {
                    _uiState.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _uiState.update {
                    it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val friendly = when {
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                    "Connection lost while loading stream. Check your network and tap Retry."
                error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                    "Remote link expired or blocked. Re-fetch the link from Import."
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                    "Hardware decoder unavailable for this codec."
                else -> "Unable to play video (${error.errorCodeName})."
            }
            _uiState.update {
                it.copy(isBuffering = false, isPlaying = false, errorMessage = friendly)
            }
            persistPositionNow(completed = false)
        }
    }

    fun startQueue(
        queue: List<VideoItem>,
        startIndex: Int,
        playlistName: String? = null,
        restartFromBeginning: Boolean = false
    ) {
        if (queue.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, queue.lastIndex)
        cancelCountdown()
        if (_uiState.value.currentVideo != null && _exoPlayer != null) {
            persistPositionNow(completed = false)
        }
        lastPersistedSignature = ""

        val target = queue[safeIdx]
        val isRemote = target.sourceType == VideoSourceType.REMOTE_STREAM.name
        val baseSpeed = currentPrefs.defaultSpeed

        val boost = currentPrefs.volumeBoostPercent.coerceIn(100, 200)
        val syncMs = currentPrefs.audioSyncDelayMs.coerceIn(-500, 500)
        audioSyncDelayMs = syncMs

        _uiState.update {
            PlayerUiState(
                queue = queue,
                currentIndex = safeIdx,
                currentVideo = target,
                baseSpeed = baseSpeed,
                autoPlayNext = currentPrefs.autoPlayNext,
                volumeBoostPercent = boost,
                audioSyncDelayMs = syncMs,
                swipeGesturesEnabled = true,
                verticalSeekMode = currentPrefs.verticalSwipeSeekDefault,
                durationMs = target.durationMs,
                activePlaylistName = playlistName
            )
        }
        applyVolumeBoost(boost)

        playVideoInternal(target, restartFromBeginning, isRemote)
    }

    private fun playVideoInternal(video: VideoItem, restart: Boolean, isRemote: Boolean) {
        val player = ensurePlayer(isRemote)
        val uri = Uri.parse(video.uriString)
        val dataSourceFactory = cacheManager.buildDataSourceFactory(currentPrefs.cacheLimitMb, isRemote)
        val mediaSource = DefaultMediaSourceFactory(dataSourceFactory)
            .createMediaSource(MediaItem.fromUri(uri))

        val startPos = if (!restart && video.hasResumePoint) {
            video.lastPositionMs
        } else 0L

        player.setMediaSource(mediaSource, startPos)
        player.playbackParameters = PlaybackParameters(_uiState.value.activeSpeed)
        player.prepare()
        player.playWhenReady = true

        _uiState.update {
            it.copy(
                currentVideo = video,
                positionMs = startPos,
                durationMs = video.durationMs,
                isEnded = false,
                isBuffering = true,
                errorMessage = null,
                upNextCountdownSec = null
            )
        }
        startProgressTicker()
    }

    fun togglePlayPause() {
        val player = _exoPlayer ?: return
        if (_uiState.value.isEnded) {
            player.seekTo(0L)
            player.play()
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun pause() {
        _exoPlayer?.pause()
        persistPositionNow(completed = false)
    }

    /**
     * Non-blocking close path: pauses playback and persists timestamp asynchronously
     * once so exiting the player screen feels instantaneous with zero frame drop.
     */
    fun prepareForExit() {
        cancelCountdown()
        progressJob?.cancel()
        progressJob = null
        setHold2xActive(false)
        _exoPlayer?.playWhenReady = false
        persistPositionNow(completed = false)
    }

    fun showContinueWatchingIfPaused() {
        val state = _uiState.value
        val video = state.currentVideo ?: return
        if (video.id <= 0L || state.isEnded) return
        val pos = _exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: state.positionMs
        val dur = _exoPlayer?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: state.durationMs
        val nearEnd = dur > 10_000L && pos >= dur - 2_000L
        if (!state.isPlaying && pos >= 1_000L && !nearEnd) {
            DownloadNotificationHelper.postContinueWatching(
                context = context,
                videoId = video.id,
                title = video.title,
                positionMs = pos,
                durationMs = dur
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val player = _exoPlayer ?: return
        val maxDur = _uiState.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, maxDur)
        player.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped, isEnded = false) }
        persistPositionNow(completed = false)
    }

    fun seekBy(deltaMs: Long) {
        val cur = _exoPlayer?.currentPosition ?: _uiState.value.positionMs
        seekTo(cur + deltaMs)
    }

    fun beginUserScrub() {
        isSeekingUser = true
    }

    fun finishUserScrub(targetMs: Long) {
        isSeekingUser = false
        seekTo(targetMs)
    }

    fun setBaseSpeed(speed: Float) {
        val safe = speed.coerceIn(0.5f, 3.0f)
        _uiState.update { it.copy(baseSpeed = safe) }
        applyActiveSpeed()
    }

    fun setHold2xActive(active: Boolean) {
        if (!currentPrefs.holdFor2xSpeed && active) return
        if (_uiState.value.isHold2xActive == active) return
        _uiState.update { it.copy(isHold2xActive = active) }
        applyActiveSpeed()
    }

    private fun applyActiveSpeed() {
        _exoPlayer?.playbackParameters = PlaybackParameters(_uiState.value.activeSpeed)
    }

    fun setVolumeBoostPercent(percent: Int) {
        val safe = percent.coerceIn(100, 200)
        _uiState.update { it.copy(volumeBoostPercent = safe) }
        applyVolumeBoost(safe)
    }

    fun setAudioSyncDelayMs(delayMs: Int) {
        val safe = delayMs.coerceIn(-500, 500)
        audioSyncDelayMs = safe
        _uiState.update { it.copy(audioSyncDelayMs = safe) }
    }

    private fun attachLoudnessEnhancer(sessionId: Int) {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) return
        if (sessionId == currentAudioSessionId && loudnessEnhancer != null) {
            applyVolumeBoost(_uiState.value.volumeBoostPercent)
            return
        }
        releaseLoudnessEnhancer()
        currentAudioSessionId = sessionId
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(sessionId)
            applyVolumeBoost(_uiState.value.volumeBoostPercent)
        }
    }

    private fun applyVolumeBoost(percent: Int) {
        val safe = percent.coerceIn(100, 200)
        val enhancer = loudnessEnhancer ?: return
        val gainMb = ((safe - 100) / 100f * 1200f).toInt()
        runCatching {
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = safe > 100
        }
    }

    private fun releaseLoudnessEnhancer() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        currentAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    fun toggleLockControls() {
        _uiState.update { it.copy(isControlsLocked = !it.isControlsLocked) }
    }

    fun toggleFillMode() {
        _uiState.update { it.copy(isFillMode = !it.isFillMode) }
    }

    fun toggleSwipeGestures() {
        _uiState.update { current ->
            val nextEnabled = !current.swipeGesturesEnabled
            current.copy(
                swipeGesturesEnabled = nextEnabled,
                verticalSeekMode = if (nextEnabled) current.verticalSeekMode else false
            )
        }
    }

    fun toggleVerticalSeekMode() {
        _uiState.update { current ->
            if (!current.swipeGesturesEnabled) {
                current.copy(swipeGesturesEnabled = true, verticalSeekMode = true)
            } else {
                current.copy(verticalSeekMode = !current.verticalSeekMode)
            }
        }
    }

    fun toggleAutoPlayNext() {
        _uiState.update { it.copy(autoPlayNext = !it.autoPlayNext) }
        if (!_uiState.value.autoPlayNext) cancelCountdown()
    }

    fun playNext(): Boolean {
        val state = _uiState.value
        val nextIdx = state.currentIndex + 1
        if (nextIdx >= state.queue.size) return false
        cancelCountdown()
        persistPositionNow(completed = state.isEnded)
        val freshNextId = state.queue[nextIdx].id
        scope.launch {
            val freshNext = repository.getVideoById(freshNextId) ?: state.queue[nextIdx]
            _uiState.update { it.copy(currentIndex = nextIdx, currentVideo = freshNext, isHold2xActive = false) }
            playVideoInternal(
                freshNext,
                restart = false,
                isRemote = freshNext.sourceType == VideoSourceType.REMOTE_STREAM.name
            )
        }
        return true
    }

    fun playPrevious(): Boolean {
        val state = _uiState.value
        if (state.positionMs > 4_000L) {
            seekTo(0L)
            return true
        }
        val prevIdx = state.currentIndex - 1
        if (prevIdx < 0) return false
        cancelCountdown()
        persistPositionNow(completed = false)
        val prevId = state.queue[prevIdx].id
        scope.launch {
            val freshPrev = repository.getVideoById(prevId) ?: state.queue[prevIdx]
            _uiState.update { it.copy(currentIndex = prevIdx, currentVideo = freshPrev, isHold2xActive = false) }
            playVideoInternal(
                freshPrev,
                restart = false,
                isRemote = freshPrev.sourceType == VideoSourceType.REMOTE_STREAM.name
            )
        }
        return true
    }

    fun jumpToQueueIndex(index: Int) {
        val state = _uiState.value
        if (index !in state.queue.indices) return
        cancelCountdown()
        persistPositionNow(completed = false)
        val item = state.queue[index]
        scope.launch {
            val fresh = repository.getVideoById(item.id) ?: item
            _uiState.update { it.copy(currentIndex = index, currentVideo = fresh, isHold2xActive = false) }
            playVideoInternal(
                fresh,
                restart = false,
                isRemote = fresh.sourceType == VideoSourceType.REMOTE_STREAM.name
            )
        }
    }

    fun retryCurrent() {
        val cur = _uiState.value.currentVideo ?: return
        playVideoInternal(
            cur,
            restart = false,
            isRemote = cur.sourceType == VideoSourceType.REMOTE_STREAM.name
        )
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _uiState.update { it.copy(upNextCountdownSec = null) }
    }

    private fun maybeStartUpNextCountdown() {
        val state = _uiState.value
        if (!state.autoPlayNext || state.nextVideo == null) return
        countdownJob?.cancel()
        countdownJob = scope.launch {
            for (sec in 3 downTo 1) {
                _uiState.update { it.copy(upNextCountdownSec = sec) }
                delay(1_000L)
            }
            _uiState.update { it.copy(upNextCountdownSec = null) }
            playNext()
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = _exoPlayer
                if (player != null && !isSeekingUser) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val buf = player.bufferedPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: _uiState.value.durationMs
                    _uiState.update {
                        it.copy(
                            positionMs = pos,
                            bufferedPositionMs = buf,
                            durationMs = dur
                        )
                    }
                    val now = System.currentTimeMillis()
                    if (player.isPlaying && now - lastCheckpointTime >= 2_000L) {
                        lastCheckpointTime = now
                        persistPositionNow(completed = false)
                    }
                }
                delay(250L)
            }
        }
    }

    private fun syncDurationIfMissing(durationMs: Long) {
        val video = _uiState.value.currentVideo ?: return
        if (durationMs <= 0L || video.durationMs > 0L) return
        scope.launch(Dispatchers.IO) {
            repository.updateVideoMetadata(
                videoId = video.id,
                durationMs = durationMs,
                width = _uiState.value.videoWidth,
                height = _uiState.value.videoHeight,
                sizeBytes = 0L,
                thumbnailPath = null
            )
        }
    }

    fun persistPositionNow(completed: Boolean) {
        val video = _uiState.value.currentVideo ?: return
        if (video.id <= 0L) return
        val pos = _exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _uiState.value.positionMs
        val dur = (_exoPlayer?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: _uiState.value.durationMs)
        val autoDone = completed || (dur > 10_000L && pos >= dur - 2_000L)
        val sig = "${video.id}_${pos / 500L}_$autoDone"
        if (sig == lastPersistedSignature && !completed) return
        lastPersistedSignature = sig
        scope.launch(Dispatchers.IO) {
            repository.savePlaybackPosition(
                videoId = video.id,
                positionMs = if (autoDone) dur else pos,
                durationMs = dur,
                completed = autoDone
            )
        }
    }

    fun stopAndRelease() {
        persistPositionNow(completed = false)
        cancelCountdown()
        progressJob?.cancel()
        progressJob = null
        releaseLoudnessEnhancer()
        _exoPlayer?.let { player ->
            player.removeListener(playerListener)
            player.stop()
            player.clearMediaItems()
            player.release()
        }
        _exoPlayer = null
        scrubThumbnailCache.clear()
        _uiState.update { it.copy(isPlaying = false, isHold2xActive = false, isBuffering = false) }
    }
}
