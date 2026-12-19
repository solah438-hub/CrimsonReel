package com.example.ui.components

import com.example.ytdlp.preferred
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.PlaylistSummary
import com.example.util.FormatUtils
import com.example.ytdlp.DownloadNotificationHelper
import com.example.ytdlp.ResolvedFormat
import com.example.ytdlp.ResolvedMediaInfo
import com.example.ytdlp.YtDlpManager
import kotlinx.coroutines.launch

/**
 * Floating bottom overlay panel triggered when a Facebook, TikTok, or video link is shared
 * to CrimsonReel. Automatically fetches link metadata, lets the user customize title, quality,
 * and destination playlist, then starts a background download with completion notifications.
 */
@Composable
fun FloatingSharePanel(
    sharedText: String,
    ytDlpManager: YtDlpManager,
    playlists: List<PlaylistSummary>,
    onStartBackgroundDownload: (
        info: ResolvedMediaInfo,
        customTitle: String,
        selectedFormat: ResolvedFormat?,
        targetPlaylistId: Long?
    ) -> Unit,
    onStreamNow: (
        info: ResolvedMediaInfo,
        customTitle: String,
        selectedFormat: ResolvedFormat?,
        targetPlaylistId: Long?
    ) -> Unit,
    onCreatePlaylist: suspend (String) -> Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val extractedUrl = remember(sharedText) {
        FormatUtils.extractFirstUrl(sharedText) ?: sharedText.trim()
    }
    var urlText by remember(extractedUrl) { mutableStateOf(extractedUrl) }
    var isResolving by remember { mutableStateOf(true) }
    var resolvedInfo by remember { mutableStateOf<ResolvedMediaInfo?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var customTitle by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf<ResolvedFormat?>(null) }
    var targetPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showCreatePlaylistRow by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var isCreatingPlaylist by remember { mutableStateOf(false) }
    var pendingDownloadAfterPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val info = resolvedInfo
        if (pendingDownloadAfterPermission && info != null) {
            pendingDownloadAfterPermission = false
            onStartBackgroundDownload(info, customTitle, selectedFormat, targetPlaylistId)
        }
    }

    fun fetchMetadata(targetUrl: String) {
        val clean = targetUrl.trim()
        if (clean.isBlank() || !(clean.startsWith("http://") || clean.startsWith("https://"))) {
            isResolving = false
            errorMessage = "No valid video URL found in the shared text."
            return
        }
        scope.launch {
            isResolving = true
            errorMessage = null
            resolvedInfo = null
            val result = ytDlpManager.fetchInfo(clean)
            isResolving = false
            result.onSuccess { info ->
                resolvedInfo = info
                customTitle = info.title
                selectedFormat = info.preferred((context.applicationContext as com.example.CrimsonReelApp).options.quality)
            }.onFailure { err ->
                errorMessage = err.message ?: "Failed to fetch link details."
            }
        }
    }

    LaunchedEffect(extractedUrl) {
        fetchMetadata(extractedUrl)
    }

    fun triggerBackgroundDownload() {
        val info = resolvedInfo ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DownloadNotificationHelper.canPostNotifications(context)
        ) {
            pendingDownloadAfterPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onStartBackgroundDownload(info, customTitle, selectedFormat, targetPlaylistId)
        }
    }

    val reduced = com.example.reelApp().options.reduced == 1
    val reveal = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, tween(240, easing = LinearOutSlowInEasing))
    }
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = reveal.value }
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.9f)),
            shadowElevation = 24.dp,
            modifier = Modifier
                .graphicsLayer { translationY = (1f - reveal.value) * 32.dp.toPx() }
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                    onClick = { /* consume taps inside panel */ }
                )
                .testTag("floating_share_panel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )

                Spacer(Modifier.height(10.dp))

                // Panel header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Save Shared Video",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Downloads in background & notifies when done",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    AnimatedIconButton(
                        onClick = onDismiss,
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close share panel",
                        animStyle = TapAnimStyle.TILT,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("share_panel_close_button")
                    )
                }

                Spacer(Modifier.height(12.dp))

                when {
                    isResolving -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 26.dp, horizontal = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "Fetching video details…",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.height(6.dp))
                                PlatformBadge(text = FormatUtils.detectPlatform(urlText))
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = urlText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    errorMessage != null -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = urlText,
                            onValueChange = { urlText = it },
                            label = { Text("Video URL") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Link, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Close")
                            }
                            Button(
                                onClick = { fetchMetadata(urlText) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }
                    }

                    resolvedInfo != null -> {
                        val info = resolvedInfo!!
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VideoThumbnail(
                                model = info.thumbnailUrl,
                                contentDescription = info.title,
                                modifier = Modifier
                                    .size(width = 92.dp, height = 68.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PlatformBadge(text = info.platform)
                                    if (info.durationMs > 0L) {
                                        Text(
                                            text = FormatUtils.formatDuration(info.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = info.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        OutlinedTextField(
                            value = customTitle,
                            onValueChange = { customTitle = it },
                            label = { Text("Custom name (optional)") },
                            placeholder = {
                                Text(info.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            singleLine = true,
                            trailingIcon = {
                                if (customTitle.isNotEmpty()) {
                                    AnimatedIconButton(
                                        onClick = { customTitle = "" },
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Clear custom name",
                                        animStyle = TapAnimStyle.TILT,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("share_panel_custom_title_input")
                        )

                        if (info.formats.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Quality",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(info.formats) { fmt ->
                                    val selected = selectedFormat?.formatId == fmt.formatId
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedFormat = fmt },
                                        label = {
                                            Text(
                                                text = if (fmt.fileSizeBytes > 0L) {
                                                    "${fmt.label} • ${FormatUtils.formatBytes(fmt.fileSizeBytes)}"
                                                } else fmt.label,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Playlist (optional)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = targetPlaylistId == null && !showCreatePlaylistRow,
                                    onClick = {
                                        targetPlaylistId = null
                                        showCreatePlaylistRow = false
                                    },
                                    label = {
                                        Text("Library Only", style = MaterialTheme.typography.labelSmall)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                            item {
                                FilterChip(
                                    selected = showCreatePlaylistRow,
                                    onClick = { showCreatePlaylistRow = !showCreatePlaylistRow },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text("New", style = MaterialTheme.typography.labelSmall)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("share_panel_new_playlist_chip")
                                )
                            }
                            items(playlists) { summary ->
                                FilterChip(
                                    selected = targetPlaylistId == summary.playlist.id,
                                    onClick = {
                                        targetPlaylistId = summary.playlist.id
                                        showCreatePlaylistRow = false
                                    },
                                    label = {
                                        Text(summary.playlist.name, style = MaterialTheme.typography.labelSmall)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }

                        if (showCreatePlaylistRow) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newPlaylistName,
                                    onValueChange = { newPlaylistName = it },
                                    placeholder = { Text("New playlist name…") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("share_panel_new_playlist_input")
                                )
                                Button(
                                    onClick = {
                                        val cleanName = newPlaylistName.trim()
                                        if (cleanName.isNotEmpty() && !isCreatingPlaylist) {
                                            isCreatingPlaylist = true
                                            scope.launch {
                                                val createdId = onCreatePlaylist(cleanName)
                                                isCreatingPlaylist = false
                                                if (createdId > 0L) {
                                                    targetPlaylistId = createdId
                                                    newPlaylistName = ""
                                                    showCreatePlaylistRow = false
                                                }
                                            }
                                        }
                                    },
                                    enabled = newPlaylistName.isNotBlank() && !isCreatingPlaylist,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("share_panel_create_playlist_button")
                                ) {
                                    Text("Create")
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onStreamNow(info, customTitle, selectedFormat, targetPlaylistId)
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(0.85f)
                                    .testTag("share_panel_stream_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Stream",
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            Button(
                                onClick = { triggerBackgroundDownload() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1.15f)
                                    .testTag("share_panel_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Download")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
