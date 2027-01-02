@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.provider.Settings
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.DoNotTouch
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.prefs.UserPreferences
import com.example.media.PlayerController
import com.example.ui.components.AnimatedIconButton
import com.example.ui.components.TapAnimStyle
import com.example.ui.components.TapAnimatedIcon
import com.example.ui.components.VideoThumbnail
import com.example.util.FormatUtils
import com.example.util.VideoExportUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DragMode {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK
}

@androidx.annotation.OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    playerController: PlayerController,
    prefs: UserPreferences,
    onClose: () -> Unit,
    onSwipeSeekChanged: (Boolean) -> Unit,
    onVerticalSeekChanged: (Boolean) -> Unit,
    onVolumeBoostChanged: (Int) -> Unit = {},
    onAudioSyncChanged: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by playerController.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    val options = com.example.reelApp().options
    if (options.tutorial == 1) {
        LaunchedEffect(Unit) { playerController.pause() }
        GesturePractice {
            options.tutorial = 0
            if (!playerController.uiState.value.isPlaying) playerController.togglePlayPause()
        }
    }
    var showControls by remember { mutableStateOf(true) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    // Gesture HUD states
    var activeDragMode by remember { mutableStateOf(DragMode.NONE) }
    var hudBrightness by remember { mutableFloatStateOf(0.5f) }
    var hudVolume by remember { mutableFloatStateOf(0.5f) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var scrubFineLabel by remember { mutableStateOf<String?>(null) }
    var scrubBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var thumbJob by remember { mutableStateOf<Job?>(null) }
    var lastBadge by remember { mutableStateOf("") }
    var brightnessHud by remember { mutableStateOf(false) }
    var doubleTapBadge by remember { mutableStateOf<String?>(null) }
    var doubleTapClearJob by remember { mutableStateOf<Job?>(null) }
    var singleTapJob by remember { mutableStateOf<Job?>(null) }
    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }

    fun requestScrubFrame(targetMs: Long) {
        val video = uiState.currentVideo ?: return
        thumbJob?.cancel()
        thumbJob = scope.launch {
            val bmp = playerController.scrubThumbnailCache.getFrame(
                uriString = video.uriString,
                positionMs = targetMs,
                isRemote = uiState.isCurrentRemote
            )
            scrubBitmap = bmp
        }
    }

    var hasExited by remember { mutableStateOf(false) }

    fun exitPlayer() {
        if (hasExited) return
        hasExited = true
        singleTapJob?.cancel()
        doubleTapClearJob?.cancel()
        thumbJob?.cancel()
        playerController.prepareForExit()
        onClose()
    }

    BackHandler { exitPlayer() }

    val guard = com.example.reelApp().appLock
    if (!hasExited && options.tutorial != 1 && !uiState.isPlaying &&
        options.pauseMinutes > 0 && uiState.upNextCountdownSec == null) {
        androidx.compose.runtime.key(uiState.currentVideo?.id, uiState.positionMs) {
            PauseTimeout(options.pauseMinutes, guard.enabled, onResume = {
                if (!hasExited) playerController.resumePlayback()
            }, onClose = { exitPlayer() }) {
                if (playerController.exoPlayer?.isPlaying != true && !hasExited) {
                    exitPlayer()
                    guard.lockAfterInactivity()
                }
            }
        }
    }

    val controlledPlayer = playerController.exoPlayer
    if (!hasExited && options.tutorial != 1 && controlledPlayer != null) {
        androidx.lifecycle.compose.LifecycleStartEffect(controlledPlayer, activity) {
            val previousStream = activity?.volumeControlStream
            activity?.volumeControlStream = AudioManager.STREAM_MUSIC
            val controls = com.example.media.HeadsetControls(
                context, controlledPlayer, playerController::cancelCountdown
            )
            onStopOrDispose {
                controls.close()
                if (previousStream != null) activity.volumeControlStream = previousStream
            }
        }
    }

    // Immersive dark system bars + keep screen on during playback
    DisposableEffect(activity) {
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            singleTapJob?.cancel()
            doubleTapClearJob?.cancel()
            thumbJob?.cancel()
            if (!hasExited) {
                playerController.prepareForExit()
            }
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                val lp = window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
            }
        }
    }

    // Save position & show Continue Watching notification when leaving the app while paused
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                playerController.persistPositionNow(completed = false)
                if (event == Lifecycle.Event.ON_STOP) {
                    val wasPausedBeforeStop = !playerController.uiState.value.isPlaying
                    playerController.pause()
                    if (wasPausedBeforeStop) {
                        playerController.showContinueWatchingIfPaused()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep media controls visible whenever playback is paused or ended
    LaunchedEffect(uiState.isPlaying, uiState.isEnded, uiState.isControlsLocked) {
        if ((!uiState.isPlaying || uiState.isEnded) && !uiState.isControlsLocked) {
            showControls = true
        }
    }

    // Auto-hide controls cleanly only while actively playing
    LaunchedEffect(showControls, uiState.isPlaying, activeDragMode, showSpeedMenu, showQueueSheet, showAudioSheet) {
        if (showControls && uiState.isPlaying && activeDragMode == DragMode.NONE && !showSpeedMenu && !showQueueSheet && !showAudioSheet) {
            delay(3_500L)
            showControls = false
        }
    }

    // Keep the player at window size so the overlay can crop and transform it without remeasuring.
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .pointerInput(
                uiState.isControlsLocked,
                prefs.swipeSeekEnabled,
                prefs.verticalSwipeSeekDefault,
                uiState.durationMs,
                prefs.brightnessVolumeGestures,
                prefs.holdFor2xSpeed,
                prefs.doubleTapSeekSeconds,
                prefs.gestureSensitivity
            ) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTime = System.currentTimeMillis()
                    val startX = down.position.x
                    val startY = down.position.y
                    val width = containerSize.width.toFloat().coerceAtLeast(1f)
                    val height = containerSize.height.toFloat().coerceAtLeast(1f)
                    val touchSlop = viewConfiguration.touchSlop
                    val longPressTimeout = 360L

                    var moved = false
                    var holdTriggered = false
                    var mode = DragMode.NONE
                    var cumulativeDeltaX = 0f
                    var cumulativeDeltaY = 0f
                    val initialPosMs = playerController.uiState.value.positionMs
                    val initialVolIdx = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val initialVolume = (initialVolIdx.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
                    var lastAppliedVolIdx = initialVolIdx
                    val initialBrightness = activity?.window?.attributes?.screenBrightness
                        ?.takeIf { it in 0.01f..1.0f }
                        ?: runCatching {
                            val raw = Settings.System.getInt(
                                context.contentResolver,
                                Settings.System.SCREEN_BRIGHTNESS
                            )
                            (raw / 255f).coerceIn(0.01f, 1.0f)
                        }.getOrDefault(0.5f)
                    val sensitivity = prefs.gestureSensitivity.coerceIn(0.5f, 2.0f)
                    val bvRangePx = (height * 0.58f).coerceAtLeast(220f) / sensitivity

                    val holdJob = if (!uiState.isControlsLocked && prefs.holdFor2xSpeed) {
                        scope.launch {
                            delay(longPressTimeout)
                            if (!moved && mode == DragMode.NONE) {
                                holdTriggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerController.setHold2xActive(true)
                            }
                        }
                    } else null

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                break
                            }

                            val step = change.positionChange()
                            cumulativeDeltaX += step.x
                            cumulativeDeltaY += step.y

                            if (!moved && (abs(cumulativeDeltaX) > touchSlop || abs(cumulativeDeltaY) > touchSlop)) {
                                if (!holdTriggered) {
                                    moved = true
                                    holdJob?.cancel()
                                    if (!uiState.isControlsLocked) {
                                        val absX = abs(cumulativeDeltaX)
                                        val absY = abs(cumulativeDeltaY)
                                        val isHorizontal = absX > absY * 1.2f
                                        val isVertical = absY > absX * 1.15f
                                        val xFrac = startX / width
                                        mode = when {
                                            // Left/Right vertical swipes stay active even when Seek Swipe is OFF
                                            isVertical && prefs.brightnessVolumeGestures && xFrac < 0.34f -> {
                                                hudBrightness = initialBrightness
                                                DragMode.BRIGHTNESS
                                            }
                                            isVertical && prefs.brightnessVolumeGestures && xFrac > 0.66f -> {
                                                hudVolume = initialVolume
                                                DragMode.VOLUME
                                            }
                                            // Volume and brightness remain independent of swipe seeking.
                                            !prefs.swipeSeekEnabled -> DragMode.NONE
                                            isHorizontal -> DragMode.SEEK
                                            prefs.verticalSwipeSeekDefault && isVertical -> DragMode.SEEK
                                            else -> DragMode.NONE
                                        }
                                        if (mode != DragMode.NONE) {
                                            activeDragMode = mode
                                            if (mode != DragMode.SEEK) brightnessHud = mode == DragMode.BRIGHTNESS
                                            if (mode == DragMode.SEEK) {
                                                playerController.beginUserScrub()
                                                seekPreviewMs = initialPosMs
                                                seekDeltaMs = 0L
                                            }
                                        }
                                    }
                                }
                            }

                            if (mode != DragMode.NONE && !uiState.isControlsLocked) {
                                change.consume()
                                when (mode) {
                                    DragMode.BRIGHTNESS -> {
                                        val nextB = (initialBrightness + (-cumulativeDeltaY / bvRangePx))
                                            .coerceIn(0.01f, 1.0f)
                                        hudBrightness = nextB
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = nextB
                                            win.attributes = lp
                                        }
                                    }
                                    DragMode.VOLUME -> {
                                        val nextV = (initialVolume + (-cumulativeDeltaY / bvRangePx))
                                            .coerceIn(0f, 1f)
                                        hudVolume = nextV
                                        val targetIdx = (nextV * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                        if (targetIdx != lastAppliedVolIdx) {
                                            lastAppliedVolIdx = targetIdx
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0)
                                        }
                                    }
                                    DragMode.SEEK -> {
                                        val dur = uiState.durationMs.coerceAtLeast(1_000L)
                                        // Smooth dynamic span: longer clips scale up slightly for comfortable 1–2hr traversal
                                        val baseSpanMs = if (dur >= 30L * 60L * 1000L) 180_000L else 90_000L
                                        val rawAxis = if (prefs.verticalSwipeSeekDefault && abs(cumulativeDeltaY) >= abs(cumulativeDeltaX)) {
                                            -cumulativeDeltaY / height
                                        } else {
                                            cumulativeDeltaX / width
                                        }
                                        val deltaMs = (rawAxis * baseSpanMs * prefs.gestureSensitivity).toLong()
                                        val nextPos = (initialPosMs + deltaMs).coerceIn(0L, dur)
                                        seekDeltaMs = nextPos - initialPosMs
                                        seekPreviewMs = nextPos
                                        requestScrubFrame(nextPos)
                                    }
                                    DragMode.NONE -> Unit
                                }
                            }
                        }
                    } finally {
                        holdJob?.cancel()
                        if (holdTriggered) {
                            playerController.setHold2xActive(false)
                        }
                        if (mode == DragMode.SEEK) {
                            playerController.finishUserScrub(seekPreviewMs)
                            thumbJob?.cancel()
                            scrubBitmap = null
                        }
                        activeDragMode = DragMode.NONE

                        // Handle Tap vs Double-Tap Seek without flashing controls on double-tap
                        if (!moved && !holdTriggered && System.currentTimeMillis() - downTime < longPressTimeout) {
                            val now = System.currentTimeMillis()
                            val isDouble = now - lastTapTime < 280L && abs(startX - lastTapX) < width * 0.35f
                            if (isDouble && !uiState.isControlsLocked) {
                                singleTapJob?.cancel()
                                lastTapTime = 0L
                                val stepMs = prefs.doubleTapSeekSeconds * 1000L
                                if (startX < width * 0.45f) {
                                    playerController.seekBy(-stepMs)
                                    doubleTapBadge = "−${prefs.doubleTapSeekSeconds}s"
                                } else if (startX > width * 0.55f) {
                                    playerController.seekBy(stepMs)
                                    doubleTapBadge = "+${prefs.doubleTapSeekSeconds}s"
                                } else {
                                    playerController.togglePlayPause()
                                }
                                doubleTapClearJob?.cancel()
                                doubleTapClearJob = scope.launch {
                                    delay(700L)
                                    lastBadge = doubleTapBadge.orEmpty()
                                    doubleTapBadge = null
                                }
                            } else {
                                lastTapTime = now
                                lastTapX = startX
                                singleTapJob?.cancel()
                                singleTapJob = scope.launch {
                                    delay(280L)
                                    val liveState = playerController.uiState.value
                                    showControls = if (!liveState.isPlaying || liveState.isEnded) true else !showControls
                                }
                            }
                        }
                    }
                }
            }
    ) {
        // TextureView participates in Compose transforms and rounded clipping.
        val player = playerController.exoPlayer
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    (android.view.LayoutInflater.from(ctx).inflate(com.example.R.layout.player_texture, null) as PlayerView).apply {
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    view.resizeMode = if (uiState.isFillMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Buffering Spinner
        AnimatedVisibility(
            visible = uiState.isBuffering && activeDragMode == DragMode.NONE && uiState.errorMessage == null,
            enter = fadeIn(tween(125)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp)
            )
        }

        // Hold-for-2x Speed Floating Pill
        AnimatedVisibility(
            visible = uiState.isHold2xActive,
            enter = fadeIn(tween(100)) + scaleIn(tween(160), initialScale = 0.90f),
            exit = fadeOut(tween(125)) + scaleOut(tween(125), targetScale = 0.96f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .padding(top = 20.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("hold_2x_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.player_speed_hold),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        // Double-Tap Seek Pill
        AnimatedVisibility(
            visible = doubleTapBadge != null,
            enter = fadeIn(tween(100)) + scaleIn(tween(160), initialScale = 0.90f),
            exit = fadeOut(tween(125)) + scaleOut(tween(125), targetScale = 0.96f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val badge = doubleTapBadge ?: lastBadge
                    val isBack = badge.startsWith("−")
                    Icon(
                        imageVector = if (isBack) Icons.Rounded.FastRewind else Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Brightness / Volume Vertical Gesture HUD Pill
        AnimatedVisibility(
            visible = activeDragMode == DragMode.BRIGHTNESS || activeDragMode == DragMode.VOLUME,
            enter = fadeIn(tween(125)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val isBright = brightnessHud
            val level = if (isBright) hudBrightness else hudVolume
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isBright -> Icons.Rounded.Brightness6
                            level <= 0.01f -> Icons.AutoMirrored.Rounded.VolumeOff
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(level)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Text(
                        text = "${(level * 100).roundToInt().coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.width(38.dp)
                    )
                }
            }
        }

        // Scrub Preview Thumbnail + Timestamp Overlay (for 1–2hr smooth seeking)
        AnimatedVisibility(
            visible = activeDragMode == DragMode.SEEK,
            enter = fadeIn(tween(125)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                scrubBitmap?.let { bmp ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                        shadowElevation = 8.dp,
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Scrub frame preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 160.dp, height = 96.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${FormatUtils.formatDuration(seekPreviewMs)} / ${FormatUtils.formatDuration(uiState.durationMs)}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = FormatUtils.formatSignedDelta(seekDeltaMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            scrubFineLabel?.let { label ->
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Error State Banner
        uiState.errorMessage?.let { errMsg ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { playerController.retryCurrent() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_retry))
                        }
                        TextButton(onClick = { exitPlayer() }) {
                            Text("Close")
                        }
                    }
                }
            }
        }

        // Up Next Auto-Play Countdown Pill
        AnimatedVisibility(
            visible = uiState.upNextCountdownSec != null && uiState.nextVideo != null,
            enter = fadeIn(tween(125)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                .padding(end = 16.dp, bottom = 104.dp)
        ) {
            val next = uiState.nextVideo
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.width(170.dp)) {
                        Text(
                            text = "${stringResource(R.string.player_up_next)} in ${uiState.upNextCountdownSec}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = next?.title.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = { playerController.cancelCountdown() }) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { playerController.playNext() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(stringResource(R.string.player_skip_now))
                    }
                }
            }
        }

        // Full HUD Controls Overlay
        AnimatedVisibility(
            visible = showControls && !uiState.isControlsLocked,
            enter = fadeIn(tween(125)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Scrim + Top Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.85f),
                                    Color.Transparent
                                )
                            )
                        )
                        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedIconButton(
                            onClick = { exitPlayer() },
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            animStyle = TapAnimStyle.NUDGE_LEFT,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("player_back_button")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.currentVideo?.title.orEmpty(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Speed Picker
                        Box {
                            Surface(
                                onClick = { showSpeedMenu = true },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = FormatUtils.formatSpeed(uiState.activeSpeed),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (uiState.activeSpeed != 1.0f) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showSpeedMenu,
                                onDismissRequest = { showSpeedMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f).forEach { spd ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = FormatUtils.formatSpeed(spd),
                                                color = if (uiState.baseSpeed == spd) {
                                                    MaterialTheme.colorScheme.primary
                                                } else MaterialTheme.colorScheme.onBackground
                                            )
                                        },
                                        onClick = {
                                            playerController.setBaseSpeed(spd)
                                            showSpeedMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        uiState.currentVideo?.let { current ->
                            AnimatedIconButton(
                                onClick = {
                                    VideoExportUtils.shareVideo(context, current).onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Unable to share video.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share video",
                                animStyle = TapAnimStyle.BOUNCE,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.testTag("player_share_button")
                            )
                        }

                        AnimatedIconButton(
                            onClick = { playerController.toggleFillMode() },
                            imageVector = Icons.Rounded.AspectRatio,
                            contentDescription = "Toggle Fit or Fill",
                            animStyle = TapAnimStyle.PULSE,
                            tint = if (uiState.isFillMode) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("player_aspect_button")
                        )

                        AnimatedIconButton(
                            onClick = { showQueueSheet = true },
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Open queue",
                            animStyle = TapAnimStyle.NUDGE_UP,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("player_queue_button")
                        )
                    }
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    AnimatedIconButton(
                        onClick = { playerController.playPrevious() },
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous video",
                        animStyle = TapAnimStyle.NUDGE_LEFT,
                        enabled = uiState.previousVideo != null || uiState.positionMs > 4_000L,
                        tint = MaterialTheme.colorScheme.onBackground,
                        iconSize = 30.dp,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("player_prev_button")
                    )

                    AnimatedIconButton(
                        onClick = { playerController.togglePlayPause() },
                        imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                        animStyle = TapAnimStyle.BOUNCE,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        iconSize = 40.dp,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.94f))
                            .testTag("player_play_pause_button")
                    )

                    AnimatedIconButton(
                        onClick = { playerController.playNext() },
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next video",
                        animStyle = TapAnimStyle.NUDGE_RIGHT,
                        enabled = uiState.nextVideo != null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        iconSize = 30.dp,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("player_next_button")
                    )
                }

                // Bottom Scrim + Timeline + Quick Mode Pills
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                        .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    // Precision Timeline Scrub Bar with Buffered Range & Fine-Scrub
                    PrecisionScrubBar(
                        positionMs = if (activeDragMode == DragMode.SEEK) seekPreviewMs else uiState.positionMs,
                        bufferedMs = uiState.bufferedPositionMs,
                        durationMs = uiState.durationMs,
                        onScrubStart = {
                            activeDragMode = DragMode.SEEK
                            playerController.beginUserScrub()
                            seekPreviewMs = uiState.positionMs
                            seekDeltaMs = 0L
                        },
                        onScrubUpdate = { nextMs, fineLabel ->
                            seekDeltaMs = nextMs - uiState.positionMs
                            seekPreviewMs = nextMs
                            scrubFineLabel = fineLabel
                            requestScrubFrame(nextMs)
                        },
                        onScrubFinish = { targetMs ->
                            activeDragMode = DragMode.NONE
                            scrubFineLabel = null
                            thumbJob?.cancel()
                            scrubBitmap = null
                            playerController.finishUserScrub(targetMs)
                        }
                    )

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = prefs.swipeSeekEnabled,
                                onClick = { onSwipeSeekChanged(!prefs.swipeSeekEnabled) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (prefs.swipeSeekEnabled) {
                                            Icons.Rounded.Swipe
                                        } else {
                                            Icons.Rounded.DoNotTouch
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (prefs.swipeSeekEnabled) "Swipe seek ON" else "Swipe seek OFF",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("player_swipes_toggle")
                            )

                            if (prefs.swipeSeekEnabled) {
                                FilterChip(
                                    selected = prefs.verticalSwipeSeekDefault,
                                    onClick = { onVerticalSeekChanged(!prefs.verticalSwipeSeekDefault) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapVert,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (prefs.verticalSwipeSeekDefault) {
                                                stringResource(R.string.player_vertical_seek_on)
                                            } else {
                                                stringResource(R.string.player_vertical_seek_off)
                                            },
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("player_vertical_seek_toggle")
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val audioModified = uiState.volumeBoostPercent > 100 || uiState.audioSyncDelayMs != 0
                            AnimatedIconButton(
                                onClick = { showAudioSheet = true },
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Volume boost and Bluetooth audio sync",
                                animStyle = TapAnimStyle.PULSE,
                                tint = if (audioModified) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.testTag("player_audio_button")
                            )

                            AnimatedIconButton(
                                onClick = { playerController.toggleLockControls() },
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = "Lock player controls",
                                animStyle = TapAnimStyle.TILT,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.testTag("player_lock_button")
                            )
                        }
                    }
                }
            }
        }

        // Locked Controls Floating Unlock Chip
        AnimatedVisibility(
            visible = uiState.isControlsLocked && showControls,
            enter = fadeIn(tween(125)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                .padding(bottom = 28.dp)
        ) {
            Surface(
                onClick = { playerController.toggleLockControls() },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("player_unlock_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Locked • Tap to unlock",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
    }

    // In-Player Queue & Auto-Play Sheet
    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Up Next Queue",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Auto-play",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = uiState.autoPlayNext,
                            onCheckedChange = { playerController.toggleAutoPlayNext() }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(uiState.queue) { idx, item ->
                        val isCurrent = idx == uiState.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    playerController.jumpToQueueIndex(idx)
                                    showQueueSheet = false
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VideoThumbnail(
                                model = item.thumbnailPath ?: item.uriString,
                                contentDescription = item.title,
                                modifier = Modifier
                                    .size(width = 64.dp, height = 42.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = FormatUtils.formatDuration(item.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Now playing",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Audio Boost & Bluetooth Sync Sheet
    if (showAudioSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Audio Boost & Sync",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(
                        onClick = {
                            playerController.setVolumeBoostPercent(100)
                            playerController.setAudioSyncDelayMs(0)
                            onVolumeBoostChanged(100)
                            onAudioSyncChanged(0)
                        },
                        modifier = Modifier.testTag("player_audio_reset_button")
                    ) {
                        Text("Reset", color = MaterialTheme.colorScheme.primary)
                    }
                }

                // Volume Boost
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Volume Boost",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Text(
                            text = "${uiState.volumeBoostPercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (uiState.volumeBoostPercent > 150) MaterialTheme.colorScheme.error
                            else if (uiState.volumeBoostPercent > 100) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = uiState.volumeBoostPercent.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(100, 200)
                            playerController.setVolumeBoostPercent(snapped)
                        },
                        onValueChangeFinished = {
                            onVolumeBoostChanged(uiState.volumeBoostPercent)
                        },
                        valueRange = 100f..200f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.testTag("player_volume_boost_slider")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(100, 125, 150, 200).forEach { pct ->
                            FilterChip(
                                selected = uiState.volumeBoostPercent == pct,
                                onClick = {
                                    playerController.setVolumeBoostPercent(pct)
                                    onVolumeBoostChanged(pct)
                                },
                                label = { Text("$pct%", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                    if (uiState.volumeBoostPercent > 150) {
                        Text(
                            text = "High boost may cause distortion on some speakers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Bluetooth Audio Sync
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Bluetooth Audio Sync",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        val sign = if (uiState.audioSyncDelayMs > 0) "+" else ""
                        Text(
                            text = "${sign}${uiState.audioSyncDelayMs} ms",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (uiState.audioSyncDelayMs != 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Shift negative (−) when Bluetooth audio lags behind video.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = uiState.audioSyncDelayMs.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 10f).roundToInt() * 10).coerceIn(-500, 500)
                            playerController.setAudioSyncDelayMs(snapped)
                        },
                        onValueChangeFinished = {
                            onAudioSyncChanged(uiState.audioSyncDelayMs)
                        },
                        valueRange = -500f..500f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.testTag("player_audio_sync_slider")
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        listOf(-50, -10, 0, 10, 50).forEach { delta ->
                            val label = when {
                                delta == 0 -> "0 ms"
                                delta > 0 -> "+${delta}ms"
                                else -> "${delta}ms"
                            }
                            FilterChip(
                                selected = delta == 0 && uiState.audioSyncDelayMs == 0,
                                onClick = {
                                    val next = if (delta == 0) 0 else (uiState.audioSyncDelayMs + delta).coerceIn(-500, 500)
                                    playerController.setAudioSyncDelayMs(next)
                                    onAudioSyncChanged(next)
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/**
 * Custom Canvas timeline scrub bar displaying buffered cache range, crimson watched progress,
 * and dynamic upward fine-scrub precision for 1–2 hour vertical stories.
 */
@Composable
private fun PrecisionScrubBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    onScrubStart: () -> Unit,
    onScrubUpdate: (targetMs: Long, fineLabel: String?) -> Unit,
    onScrubFinish: (targetMs: Long) -> Unit
) {
    val safeDur = durationMs.coerceAtLeast(1L)
    val playedFrac = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    val bufferedFrac = (bufferedMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

    val trackBg = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)
    val bufferColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.42f)
    val primaryColor = MaterialTheme.colorScheme.primary

    var barWidth by remember { mutableFloatStateOf(1f) }
    var dragCurrentMs by remember { mutableLongStateOf(positionMs) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = FormatUtils.formatDuration(positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = FormatUtils.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(2.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .onSizeChanged { barWidth = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val frac = (offset.x / barWidth).coerceIn(0f, 1f)
                            dragCurrentMs = (frac * safeDur).toLong()
                            onScrubStart()
                            onScrubUpdate(dragCurrentMs, null)
                        },
                        onDragEnd = { onScrubFinish(dragCurrentMs) },
                        onDragCancel = { onScrubFinish(dragCurrentMs) },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            // Sliding finger above the bar switches smoothly into fine-scrub mode
                            val yOffset = -change.position.y
                            val (sensitivity, label) = when {
                                yOffset > 140f -> 0.12f to "FINE SCRUB (0.1×)"
                                yOffset > 65f -> 0.35f to "PRECISION (0.35×)"
                                else -> 1.0f to null
                            }
                            val deltaMs = (dragAmount / barWidth * safeDur * sensitivity).toLong()
                            dragCurrentMs = (dragCurrentMs + deltaMs).coerceIn(0L, safeDur)
                            onScrubUpdate(dragCurrentMs, label)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
            ) {
                val trackH = 4.dp.toPx()
                val cy = size.height / 2f
                val top = cy - trackH / 2f

                // Track background
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH / 2f)
                )

                // Buffered cache segments
                drawRoundRect(
                    color = bufferColor,
                    topLeft = Offset(0f, top),
                    size = Size(size.width * bufferedFrac, trackH),
                    cornerRadius = CornerRadius(trackH / 2f)
                )

                // Watched Soft Crimson progress
                drawRoundRect(
                    color = primaryColor,
                    topLeft = Offset(0f, top),
                    size = Size(size.width * playedFrac, trackH),
                    cornerRadius = CornerRadius(trackH / 2f)
                )

                // Interactive Thumb
                drawCircle(
                    color = primaryColor,
                    radius = 7.dp.toPx(),
                    center = Offset(size.width * playedFrac, cy)
                )
            }
        }
    }
}
