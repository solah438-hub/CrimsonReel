package com.example.ui.navigation

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import com.example.data.repo.MediaRepository
import com.example.media.PlayerController
import com.example.ui.components.FloatingPillNavBar
import com.example.ui.components.FloatingSharePanel
import com.example.ui.components.PillNavItem
import com.example.ui.components.TapAnimStyle
import com.example.ui.components.TapAnimatedIcon
import com.example.ui.screens.ImportScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen
import com.example.util.VideoExportUtils
import com.example.viewmodel.ImportViewModel
import com.example.viewmodel.LibraryViewModel
import com.example.viewmodel.PlaylistViewModel
import com.example.viewmodel.SettingsViewModel
import com.example.ytdlp.BackgroundDownloadManager
import com.example.ytdlp.YtDlpManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object Routes {
    const val LIBRARY = "library"
    const val PLAYLISTS = "playlists"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val IMPORT = "import_hub"
    const val SETTINGS = "settings"
    const val PLAYER = "player"

    fun playlistDetail(id: Long) = "playlist/$id"
}

private val pillDestinations = listOf(
    PillNavItem(
        route = Routes.LIBRARY,
        label = "Library",
        selectedIcon = Icons.Rounded.VideoLibrary,
        unselectedIcon = Icons.Outlined.VideoLibrary,
        animStyle = TapAnimStyle.BOUNCE,
        testTag = "nav_library"
    ),
    PillNavItem(
        route = Routes.PLAYLISTS,
        label = "Playlists",
        selectedIcon = Icons.AutoMirrored.Rounded.PlaylistPlay,
        unselectedIcon = Icons.AutoMirrored.Outlined.PlaylistPlay,
        animStyle = TapAnimStyle.NUDGE_RIGHT,
        testTag = "nav_playlists"
    ),
    PillNavItem(
        route = Routes.IMPORT,
        label = "Import",
        selectedIcon = Icons.Rounded.DownloadForOffline,
        unselectedIcon = Icons.Outlined.DownloadForOffline,
        animStyle = TapAnimStyle.NUDGE_DOWN,
        testTag = "nav_import"
    ),
    PillNavItem(
        route = Routes.SETTINGS,
        label = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        animStyle = TapAnimStyle.SPIN_ONCE,
        testTag = "nav_settings"
    )
)

@Composable
fun CrimsonReelRoot(
    libraryVm: LibraryViewModel,
    playlistVm: PlaylistViewModel,
    importVm: ImportViewModel,
    settingsVm: SettingsViewModel,
    playerController: PlayerController,
    ytDlpManager: YtDlpManager,
    downloadManager: BackgroundDownloadManager,
    repository: MediaRepository,
    sharedLinkEvent: String?,
    onSharedLinkConsumed: () -> Unit,
    openVideoIdEvent: Long? = null,
    onOpenVideoIdConsumed: () -> Unit = {},
    openRouteEvent: String? = null,
    onOpenRouteConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val reduced = com.example.reelApp().options.reduced == 1
    val isPlayerRoute = currentRoute == Routes.PLAYER

    val libraryState by libraryVm.uiState.collectAsStateWithLifecycle()
    val playlistsState by playlistVm.uiState.collectAsStateWithLifecycle()
    val importState by importVm.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inAppShareText by remember { mutableStateOf<String?>(null) }

    val selectedTabIndex = when (currentRoute) {
        Routes.LIBRARY -> 0
        Routes.PLAYLISTS, Routes.PLAYLIST_DETAIL -> 1
        Routes.IMPORT -> 2
        Routes.SETTINGS -> 3
        else -> 0
    }

    // Show floating share panel if a shared link arrives directly inside MainActivity
    LaunchedEffect(sharedLinkEvent) {
        if (!sharedLinkEvent.isNullOrBlank()) {
            inAppShareText = sharedLinkEvent
            onSharedLinkConsumed()
        }
    }

    // Open downloaded/streamed video directly when tapping a notification or Stream action
    LaunchedEffect(openVideoIdEvent) {
        val vidId = openVideoIdEvent ?: return@LaunchedEffect
        onOpenVideoIdConsumed()
        val video = withContext(Dispatchers.IO) { repository.getVideoById(vidId) }
        if (video != null) {
            playerController.startQueue(listOf(video), 0, video.title)
            navController.navigate(Routes.PLAYER) { launchSingleTop = true }
        }
    }

    // Route notification taps to the requested tab
    LaunchedEffect(openRouteEvent) {
        val route = openRouteEvent ?: return@LaunchedEffect
        onOpenRouteConsumed()
        if (route in setOf(Routes.LIBRARY, Routes.PLAYLISTS, Routes.IMPORT, Routes.SETTINGS)) {
            navController.navigate(route) {
                popUpTo(Routes.LIBRARY) { saveState = true }
                launchSingleTop = true
                restoreState = route != Routes.SETTINGS
            }
        }
    }

    // Launch stream immediately when ImportScreen creates a remote stream item
    LaunchedEffect(importState.pendingStreamVideo) {
        val streamItem = importState.pendingStreamVideo ?: return@LaunchedEffect
        importVm.consumePendingStream()
        playerController.startQueue(listOf(streamItem), 0, "Remote Stream")
        navController.navigate(Routes.PLAYER) { launchSingleTop = true }
    }

    // Surface non-blocking feedback toasts across tabs
    LaunchedEffect(libraryState.feedbackMessage) {
        libraryState.feedbackMessage?.let {
            snackbarHostState.showSnackbar(it)
            libraryVm.clearFeedback()
        }
    }
    LaunchedEffect(playlistsState.feedbackMessage) {
        playlistsState.feedbackMessage?.let {
            snackbarHostState.showSnackbar(it)
            playlistVm.clearFeedback()
        }
    }
    LaunchedEffect(importState.feedbackMessage) {
        importState.feedbackMessage?.let {
            snackbarHostState.showSnackbar(it)
            importVm.clearFeedback()
        }
    }
    LaunchedEffect(settingsState.feedbackMessage) {
        settingsState.feedbackMessage?.let {
            snackbarHostState.showSnackbar(it)
            settingsVm.clearFeedback()
        }
    }

    fun launchPlayer(queue: List<VideoItem>, startIndex: Int, title: String?) {
        playerController.startQueue(queue, startIndex, title)
        navController.navigate(Routes.PLAYER) { launchSingleTop = true }
    }

    fun navigateTopTab(route: String) {
        if (currentRoute == route) return
        navController.navigate(route) {
            popUpTo(Routes.LIBRARY) { saveState = true }
            launchSingleTop = true
            restoreState = route != Routes.SETTINGS
        }
    }

    // Travel just far enough to make the relationship between tabs clear.
    fun rank(route: String?) = when (route) {
        Routes.LIBRARY -> 0
        Routes.PLAYLISTS -> 1
        Routes.PLAYLIST_DETAIL -> 2
        Routes.IMPORT -> 3
        Routes.SETTINGS -> 4
        else -> 0
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp && !isPlayerRoute

        // Full-bleed content layer (renders behind the transparent floating pill nav!)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isPlayerRoute) Modifier else Modifier.windowInsetsPadding(WindowInsets.statusBars))
        ) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    pillDestinations.forEachIndexed { index, dest ->
                        val selected = index == selectedTabIndex
                        var tapCount by remember { mutableIntStateOf(0) }
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                tapCount++
                                navigateTopTab(dest.route)
                            },
                            icon = {
                                TapAnimatedIcon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label,
                                    animStyle = dest.animStyle,
                                    triggerCount = tapCount,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.LIBRARY,
                    enterTransition = {
                        val from = initialState.destination.route
                        val to = targetState.destination.route
                        val direction = rank(to).compareTo(rank(from))
                        if (reduced || from == Routes.PLAYER) fadeIn(tween(150))
                        else slideInHorizontally(tween(230)) { direction * it / 15 } +
                            fadeIn(tween(170, delayMillis = 30))
                    },
                    exitTransition = {
                        val from = initialState.destination.route
                        val to = targetState.destination.route
                        val direction = rank(to).compareTo(rank(from))
                        if (reduced || to == Routes.PLAYER) fadeOut(tween(140))
                        else slideOutHorizontally(tween(155)) { -direction * it / 24 } +
                            fadeOut(tween(110))
                    }
                ) {
                    composable(Routes.LIBRARY) {
                        LibraryScreen(
                            uiState = libraryState,
                            onPickVideos = { uris -> libraryVm.importPickedUris(uris) },
                            onOpenPlayer = { queue, idx, title -> launchPlayer(queue, idx, title) },
                            onNavigateToImport = { navigateTopTab(Routes.IMPORT) },
                            onFilterSelected = libraryVm::setFilter,
                            onSortSelected = libraryVm::setSort,
                            onSearchChanged = libraryVm::setSearchQuery,
                            onToggleSelect = libraryVm::toggleSelection,
                            onClearSelection = libraryVm::clearSelection,
                            onSelectAll = libraryVm::selectAll,
                            onBatch = libraryVm::batch,
                            onAddToPlaylist = libraryVm::addVideosToPlaylist,
                            onCreatePlaylistAndAdd = libraryVm::createPlaylistAndAdd,
                            onDeleteVideos = libraryVm::deleteVideos,
                            onRenameVideo = libraryVm::renameVideo,
                            onResetPosition = libraryVm::resetVideoPosition,
                            onShareVideo = { video ->
                                VideoExportUtils.shareVideo(context, video).onFailure { err ->
                                    libraryVm.showFeedback(err.message ?: "Unable to share video.")
                                }
                            },
                            onSaveToGallery = libraryVm::saveVideoToGallery
                        )
                    }

                    composable(Routes.PLAYLISTS) {
                        PlaylistsScreen(
                            uiState = playlistsState,
                            onCreatePlaylist = playlistVm::createPlaylist,
                            onOpenPlaylist = { pid ->
                                playlistVm.openPlaylist(pid)
                                navController.navigate(Routes.playlistDetail(pid))
                            },
                            onDeletePlaylist = playlistVm::deletePlaylist
                        )
                    }

                    composable(
                        route = Routes.PLAYLIST_DETAIL,
                        arguments = listOf(navArgument("playlistId") { type = NavType.LongType })
                    ) { entry ->
                        val pid = entry.arguments?.getLong("playlistId") ?: 0L
                        LaunchedEffect(pid) { playlistVm.openPlaylist(pid) }
                        PlaylistDetailScreen(
                            uiState = playlistsState,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = { vids, idx, name -> launchPlayer(vids, idx, name) },
                            onAddVideos = playlistVm::addVideos,
                            onRemoveVideo = playlistVm::removeVideo,
                            onMoveItem = playlistVm::moveItem
                        )
                    }

                    composable(Routes.IMPORT) {
                        ImportScreen(
                            uiState = importState,
                            onUrlChange = importVm::setUrlInput,
                            onCustomTitleChange = importVm::setCustomTitle,
                            onFetchInfo = { importVm.fetchLinkInfo() },
                            onSelectFormat = importVm::selectFormat,
                            onSelectPlaylist = importVm::selectTargetPlaylist,
                            onStreamNow = importVm::streamResolvedMedia,
                            onDownload = importVm::startDownload,
                            onCancelDownload = importVm::cancelDownload,
                            onRetryDownload = importVm::retryDownload,
                            onClearFinished = importVm::clearFinishedDownloads,
                            onWarmupEngine = importVm::warmupEngine,
                            onShareDownload = { job ->
                                val path = job.outputPath
                                if (path.isNullOrBlank()) {
                                    importVm.showFeedback("Downloaded file path is unavailable.")
                                } else {
                                    VideoExportUtils.shareFilePath(context, path, job.title).onFailure { err ->
                                        importVm.showFeedback(err.message ?: "Unable to share video.")
                                    }
                                }
                            },
                            onSaveDownloadToGallery = importVm::saveDownloadToGallery,
                            multiConnectionBadge = if (settingsState.prefs.multiConnectionDownloads && settingsState.prefs.downloadConnections > 1) {
                                "${settingsState.prefs.downloadConnections}× Fast"
                            } else null
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            uiState = settingsState,
                            onRefreshStats = settingsVm::refreshStorageStats,
                            onAutoPlayChanged = settingsVm::setAutoPlayNext,
                            onHwDecodingChanged = settingsVm::setHwDecoding,
                            onHold2xChanged = settingsVm::setHoldFor2x,
                            onBvGesturesChanged = settingsVm::setBvGestures,
                            onVSeekDefaultChanged = settingsVm::setVSeekDefault,
                            onDefaultSpeedChanged = settingsVm::setDefaultSpeed,
                            onDoubleTapSeekChanged = settingsVm::setDoubleTapSeek,
                            onCacheLimitChanged = settingsVm::setCacheLimitMb,
                            onGestureSensitivityChanged = settingsVm::setGestureSensitivity,
                            onMultiConnectionChanged = settingsVm::setMultiConnectionDownloads,
                            onDownloadConnectionsChanged = settingsVm::setDownloadConnections,
                            onVolumeBoostChanged = settingsVm::setVolumeBoostPercent,
                            onAudioSyncChanged = settingsVm::setAudioSyncDelayMs,
                            onClearCache = settingsVm::clearStreamCache,
                            onResetPositions = settingsVm::resetAllPositions,
                            onInitEngine = settingsVm::initEngine
                        )
                    }

                    composable(
                        route = Routes.PLAYER,
                        enterTransition = {
                            if (reduced) fadeIn(tween(90)) else slideInVertically(
                                animationSpec = tween(290, easing = FastOutSlowInEasing),
                                initialOffsetY = { (it * 0.055f).toInt() }
                            ) + scaleIn(
                                animationSpec = tween(290, easing = FastOutSlowInEasing),
                                initialScale = 0.975f
                            ) + fadeIn(tween(220))
                        },
                        exitTransition = {
                            if (reduced) fadeOut(tween(90)) else slideOutVertically(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                targetOffsetY = { (it * 0.05f).toInt() }
                            ) + scaleOut(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                targetScale = 0.975f
                            ) + fadeOut(tween(190))
                        },
                        popEnterTransition = {
                            fadeIn(tween(200))
                        },
                        popExitTransition = {
                            if (reduced) fadeOut(tween(90)) else slideOutVertically(
                                animationSpec = tween(250, easing = FastOutSlowInEasing),
                                targetOffsetY = { (it * 0.06f).toInt() }
                            ) + scaleOut(
                                animationSpec = tween(250, easing = FastOutSlowInEasing),
                                targetScale = 0.975f
                            ) + fadeOut(tween(200))
                        }
                    ) {
                        PlayerScreen(
                            playerController = playerController,
                            prefs = settingsState.prefs,
                            onClose = { navController.popBackStack() },
                            onVolumeBoostChanged = settingsVm::setVolumeBoostPercent,
                            onAudioSyncChanged = settingsVm::setAudioSyncDelayMs
                        )
                    }
                }
            }
        }

        // Themed Midnight Slate + Soft Crimson in-app notification pill
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 18.dp, end = 18.dp, bottom = if (!isPlayerRoute && !useRail) 90.dp else 18.dp)
                .zIndex(9f)
        ) { snackbarData ->
            val message = snackbarData.visuals.message
            val isError = message.contains("fail", ignoreCase = true) ||
                message.contains("unable", ignoreCase = true) ||
                message.contains("error", ignoreCase = true) ||
                message.contains("unavailable", ignoreCase = true) ||
                message.contains("missing", ignoreCase = true)
            val accentColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val actionLabel = snackbarData.visuals.actionLabel
                    if (actionLabel != null) {
                        TextButton(onClick = { snackbarData.performAction() }) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = accentColor
                            )
                        }
                    }
                }
            }
        }

        // Transparent-surround Floating Pill Nav Bar overlaid on top of all scrolling content
        androidx.compose.animation.AnimatedVisibility(
            visible = !isPlayerRoute && !useRail,
            modifier = Modifier.align(Alignment.BottomCenter).zIndex(10f),
            enter = if (reduced) fadeIn(tween(90)) else fadeIn(tween(165)) + slideInVertically(tween(220)) { it / 3 },
            exit = if (reduced) fadeOut(tween(90)) else fadeOut(tween(100)) + slideOutVertically(tween(145)) { it / 3 }
        ) {
            FloatingPillNavBar(
                items = pillDestinations,
                selectedIndex = selectedTabIndex,
                onSelect = { dest -> navigateTopTab(dest.route) }
            )
        }

        // In-app Floating Share Panel fallback if a share intent arrives at MainActivity
        inAppShareText?.let { shared ->
            FloatingSharePanel(
                sharedText = shared,
                ytDlpManager = ytDlpManager,
                playlists = playlistsState.summaries,
                onStartBackgroundDownload = { info, customTitle, format, playlistId ->
                    downloadManager.enqueueDownload(
                        info = info,
                        customTitle = customTitle,
                        format = format,
                        targetPlaylistId = playlistId
                    )
                    inAppShareText = null
                },
                onStreamNow = { info, customTitle, format, playlistId ->
                    val finalTitle = customTitle.trim().ifEmpty { info.title }
                    val chosenUrl = format?.directUrl ?: info.bestStreamUrl
                    if (chosenUrl.isNullOrBlank()) {
                        importVm.showFeedback("No direct stream URL available. Try downloading instead.")
                        return@FloatingSharePanel
                    }
                    scope.launch(Dispatchers.IO) {
                        val existing = repository.getVideoByUri(chosenUrl)
                        val videoId = existing?.id ?: repository.insertVideo(
                            VideoItem(
                                title = finalTitle,
                                uriString = chosenUrl,
                                originalUrl = info.sourceUrl,
                                sourceType = VideoSourceType.REMOTE_STREAM.name,
                                sourcePlatform = info.platform,
                                durationMs = info.durationMs,
                                width = format?.width ?: info.width,
                                height = format?.height ?: info.height,
                                thumbnailPath = info.thumbnailUrl
                            )
                        )
                        if (playlistId != null && videoId > 0L) {
                            repository.addVideosToPlaylist(playlistId, listOf(videoId))
                        }
                        val saved = if (videoId > 0L) repository.getVideoById(videoId) else existing
                        withContext(Dispatchers.Main) {
                            inAppShareText = null
                            if (saved != null) {
                                launchPlayer(listOf(saved), 0, "Remote Stream")
                            }
                        }
                    }
                },
                onCreatePlaylist = { name ->
                    withContext(Dispatchers.IO) {
                        repository.createPlaylist(name)
                    }
                },
                onDismiss = { inAppShareText = null },
                modifier = Modifier.zIndex(20f)
            )
        }
    }
}
