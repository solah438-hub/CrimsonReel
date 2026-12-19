package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.DownloadJob
import com.example.data.db.DownloadStatus
import com.example.ui.components.AnimatedIconButton
import com.example.ui.components.PlatformBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TapAnimStyle
import com.example.ui.components.VideoThumbnail
import com.example.util.FormatUtils
import com.example.viewmodel.ImportUiState
import com.example.ytdlp.DownloadNotificationHelper
import com.example.ytdlp.ResolvedFormat
import com.example.ytdlp.ResolvedMediaInfo
import com.example.ytdlp.YtEngineStatus

@Suppress("DEPRECATION")
@Composable
fun ImportScreen(
    uiState: ImportUiState,
    onUrlChange: (String) -> Unit,
    onCustomTitleChange: (String) -> Unit,
    onFetchInfo: () -> Unit,
    onSelectFormat: (ResolvedFormat?) -> Unit,
    onSelectPlaylist: (Long?) -> Unit,
    onStreamNow: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: (Long) -> Unit,
    onRetryDownload: (DownloadJob) -> Unit,
    onClearFinished: () -> Unit,
    onWarmupEngine: () -> Unit,
    onShareDownload: (DownloadJob) -> Unit,
    onSaveDownloadToGallery: (DownloadJob) -> Unit,
    multiConnectionBadge: String? = null,
    modifier: Modifier = Modifier
) {
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val options = com.example.reelApp().options
    val downloads = uiState.downloads
    val history = downloads.filter { it.status == "COMPLETED" }
    val current = downloads.filterNot { it.status == "COMPLETED" }
    var pendingDownload by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        if (pendingDownload) {
            pendingDownload = false
            onDownload()
        }
    }
    fun startDownloadWithNotificationCheck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DownloadNotificationHelper.canPostNotifications(context)
        ) {
            pendingDownload = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onDownload()
        }
    }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp + navBarBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.import_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Paste or share a Facebook or TikTok video link",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Visual Hero Card with embedded engine status pill
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_import_banner_1797660780730),
                        contentDescription = "Remote link streaming illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.58f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.15f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        val (statusColor, statusLabel) = when (uiState.engineStatus) {
                            YtEngineStatus.READY -> MaterialTheme.colorScheme.tertiary to stringResource(R.string.import_engine_ready)
                            YtEngineStatus.INITIALIZING -> MaterialTheme.colorScheme.primary to stringResource(R.string.import_engine_init)
                            YtEngineStatus.ERROR -> MaterialTheme.colorScheme.error to "Engine setup error"
                            YtEngineStatus.UNINITIALIZED -> MaterialTheme.colorScheme.secondary to "yt-dlp ready on demand"
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = statusColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (!multiConnectionBadge.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = multiConnectionBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Column {
                            Text(
                                text = "Stream or Save Offline",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Tip: Use Share → CrimsonReel inside TikTok or Facebook.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(0.8f)
                            )
                        }
                    }
                }
            }
        }

        // URL Input & Action Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uiState.urlInput,
                    onValueChange = onUrlChange,
                    placeholder = { Text(stringResource(R.string.import_link_hint)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (uiState.urlInput.isNotEmpty()) {
                            AnimatedIconButton(
                                onClick = { onUrlChange("") },
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear URL",
                                animStyle = TapAnimStyle.TILT,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            AnimatedIconButton(
                                onClick = {
                                    val clipText = clipboard.getText()?.text.orEmpty()
                                    if (clipText.isNotBlank()) {
                                        onUrlChange(FormatUtils.extractFirstUrl(clipText) ?: clipText)
                                    }
                                },
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = "Paste link",
                                animStyle = TapAnimStyle.NUDGE_DOWN,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("paste_link_button")
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_url_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { keyboard?.hide(); onFetchInfo() },
                        enabled = !uiState.isResolving && uiState.urlInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fetch_link_button")
                    ) {
                        if (uiState.isResolving) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Resolving…")
                        } else {
                            Text(stringResource(R.string.import_fetch))
                        }
                    }

                    if (uiState.engineStatus != YtEngineStatus.READY && uiState.engineStatus != YtEngineStatus.INITIALIZING) {
                        OutlinedButton(
                            onClick = onWarmupEngine,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("warmup_engine_button")
                        ) {
                            Text("Init Engine")
                        }
                    }
                }
            }
        }

        // Error Banner
        item {
            AnimatedVisibility(visible = uiState.errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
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
                            text = uiState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Resolved Video Preview Card
        uiState.resolvedMedia?.let { info ->
            item {
                ResolvedMediaCard(
                    info = info,
                    customTitle = uiState.customTitle,
                    onCustomTitleChange = onCustomTitleChange,
                    selectedFormat = uiState.selectedFormat,
                    playlists = uiState.playlists.map { it.playlist.id to it.playlist.name },
                    selectedPlaylistId = uiState.targetPlaylistId,
                    onSelectFormat = onSelectFormat,
                    onSelectPlaylist = onSelectPlaylist,
                    onStreamNow = onStreamNow,
                    onDownload = ::startDownloadWithNotificationCheck
                )
            }
        }

        // Downloads Queue Section
        if (uiState.downloads.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.import_downloads_header),
                    actionLabel = if (uiState.downloads.any {
                            it.status == DownloadStatus.COMPLETED.name ||
                                it.status == DownloadStatus.FAILED.name ||
                                it.status == DownloadStatus.CANCELLED.name
                        }
                    ) "Clear Done" else null,
                    onActionClick = onClearFinished
                )
            }

            items(
                items = current,
                key = { it.id }
            ) { job ->
                DownloadJobCard(
                    job = job,
                    modifier = Modifier.animateItem(),
                    onCancel = { onCancelDownload(job.id) },
                    onRetry = { onRetryDownload(job) },
                    onShare = { onShareDownload(job) },
                    onSaveToGallery = { onSaveDownloadToGallery(job) }
                )
            }
        }

        if (history.isNotEmpty()) {
            item(key = "history") {
                SectionHeader(title = "Completed (" + history.size + ")",
                    actionLabel = if (options.history == 1) "Collapse" else "Show",
                    onActionClick = { options.history = 1 - options.history })
            }
            if (options.history == 1) items(history, key = { it.id }) { job ->
                DownloadJobCard(job, { }, { }, { onShareDownload(job) }, { onSaveDownloadToGallery(job) })
            }
        }
        item {
            Text(
                text = stringResource(R.string.import_engine_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun ResolvedMediaCard(
    info: ResolvedMediaInfo,
    customTitle: String,
    onCustomTitleChange: (String) -> Unit,
    selectedFormat: ResolvedFormat?,
    playlists: List<Pair<Long, String>>,
    selectedPlaylistId: Long?,
    onSelectFormat: (ResolvedFormat?) -> Unit,
    onSelectPlaylist: (Long?) -> Unit,
    onStreamNow: () -> Unit,
    onDownload: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("resolved_media_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VideoThumbnail(
                    model = info.thumbnailUrl,
                    contentDescription = info.title,
                    modifier = Modifier
                        .size(width = 92.dp, height = 68.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    PlatformBadge(text = info.platform)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = info.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (info.durationMs > 0L) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = FormatUtils.formatDuration(info.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = customTitle,
                onValueChange = onCustomTitleChange,
                label = { Text("Custom title (optional)") },
                placeholder = { Text(info.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                trailingIcon = {
                    if (customTitle.isNotEmpty()) {
                        AnimatedIconButton(
                            onClick = { onCustomTitleChange("") },
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear custom title",
                            animStyle = TapAnimStyle.TILT,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_custom_title_input")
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
                            onClick = { onSelectFormat(fmt) },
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

            if (playlists.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Add to playlist (optional)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedPlaylistId == null,
                            onClick = { onSelectPlaylist(null) },
                            label = { Text("Library Only", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    items(playlists) { (pid, name) ->
                        FilterChip(
                            selected = selectedPlaylistId == pid,
                            onClick = { onSelectPlaylist(pid) },
                            label = { Text(name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onStreamNow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stream_now_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_stream_now),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("download_video_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_download))
                }
            }
        }
    }
}

@Composable
private fun DownloadJobCard(
    job: DownloadJob,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onShare: () -> Unit,
    onSaveToGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val app = com.example.reelApp()
    val progress = androidx.compose.animation.core.animateFloatAsState(
        targetValue = (job.progressPercent / 100f).coerceIn(0f, 1f),
        animationSpec = androidx.compose.animation.core.tween(190, easing = androidx.compose.animation.core.LinearEasing),
        label = "Download progress"
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    val statusText = when (job.status) {
                        "PAUSED" -> "Paused · " + job.progressPercent.toInt() + "%"
                        "WAITING" -> if (app.options.wifi == 1) "Waiting for Wi-Fi" else "Waiting for internet"
                        DownloadStatus.QUEUED.name -> "Queued • ${job.qualityLabel}"
                        DownloadStatus.DOWNLOADING.name -> buildString {
                            append("${job.progressPercent.toInt()}%")
                            if (job.speedText.isNotBlank()) append(" • ${job.speedText}")
                            if (job.etaText.isNotBlank()) append(" • ETA ${job.etaText}")
                        }
                        DownloadStatus.COMPLETED.name -> "Saved to Library • ${job.platform}"
                        DownloadStatus.FAILED.name -> job.errorMessage ?: "Download failed"
                        DownloadStatus.CANCELLED.name -> "Cancelled"
                        else -> job.status
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (job.status) {
                            DownloadStatus.COMPLETED.name -> MaterialTheme.colorScheme.tertiary
                            DownloadStatus.FAILED.name -> MaterialTheme.colorScheme.error
                            DownloadStatus.DOWNLOADING.name -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (job.status) {
                    "PAUSED", "WAITING", DownloadStatus.QUEUED.name, DownloadStatus.DOWNLOADING.name -> {
                        val paused = job.status == "PAUSED"
                        androidx.compose.material3.TextButton(onClick = {
                            if (paused) onRetry() else app.downloadManager.pauseDownload(job.id)
                        }) { Text(if (paused) "Resume" else "Pause") }
                        AnimatedIconButton(
                            onClick = onCancel,
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cancel download",
                            animStyle = TapAnimStyle.TILT,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DownloadStatus.FAILED.name, DownloadStatus.CANCELLED.name -> {
                        AnimatedIconButton(
                            onClick = onRetry,
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Retry download",
                            animStyle = TapAnimStyle.SPIN_ONCE,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    DownloadStatus.COMPLETED.name -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!job.outputPath.isNullOrBlank()) {
                                AnimatedIconButton(
                                    onClick = onSaveToGallery,
                                    imageVector = Icons.Outlined.SaveAlt,
                                    contentDescription = "Save to gallery",
                                    animStyle = TapAnimStyle.NUDGE_DOWN,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    iconSize = 20.dp,
                                    modifier = Modifier.testTag("download_save_gallery_${job.id}")
                                )
                                AnimatedIconButton(
                                    onClick = onShare,
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Share downloaded video",
                                    animStyle = TapAnimStyle.BOUNCE,
                                    tint = MaterialTheme.colorScheme.primary,
                                    iconSize = 20.dp,
                                    modifier = Modifier.testTag("download_share_${job.id}")
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Completed",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(12.dp).size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (job.status == DownloadStatus.DOWNLOADING.name || job.status == DownloadStatus.QUEUED.name) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress.value },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }
        }
    }
}
