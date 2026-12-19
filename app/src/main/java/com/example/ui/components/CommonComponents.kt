package com.example.ui.components

import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.data.db.VideoItem
import com.example.data.db.VideoSourceType
import com.example.util.FormatUtils

@Composable
fun VideoThumbnail(
    model: Any?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    frameMillis: Long = 1000L
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        if (model != null && model.toString().isNotBlank()) {
            AsyncImage(
                model = remember(context, model, frameMillis) { ImageRequest.Builder(context)
                    .data(model)
                    .videoFrameMillis(frameMillis)
                    .crossfade(false)
                    .build() },
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.WatchOverlay(video: VideoItem) {
    if (video.durationMs > 0L) {
        Text(
            text = FormatUtils.formatDuration(video.durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp)
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f), RoundedCornerShape(5.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
    if (video.lastPositionMs > 0L || video.isCompleted) {
        val fraction = if (video.isCompleted) 1f else video.progressFraction
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f))) {
            Box(Modifier.fillMaxWidth(fraction).height(3.dp)
                .background(if (video.isCompleted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary))
        }
    }
}

internal fun VideoItem.watchLabel(): String = when {
    isCompleted -> "Done"
    lastPositionMs > 0L -> FormatUtils.formatDuration(lastPositionMs)
    fileSizeBytes > 0L -> FormatUtils.formatBytes(fileSizeBytes)
    else -> sourcePlatform ?: "Local"
}

@Composable
private fun WatchDetails(video: VideoItem, compact: Boolean) {
    val inProgress = !video.isCompleted && video.lastPositionMs > 0L
    val label = video.watchLabel()
    val progress = if (inProgress && video.durationMs > 0L) {
        (video.progressFraction * 100).toInt().coerceAtMost(99).toString() + "%"
    } else null
    val color = when {
        video.isCompleted -> MaterialTheme.colorScheme.tertiary
        inProgress -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(Modifier.padding(horizontal = if (compact) 5.dp else 8.dp).padding(bottom = 8.dp)) {
        Text(
            text = if (inProgress && !compact) "Resume $label" else label,
            style = MaterialTheme.typography.labelSmall,
            color = color, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val secondary = progress?.let { if (compact) it else "$it watched" }
            ?: if (video.fileSizeBytes > 0L && video.isCompleted) FormatUtils.formatBytes(video.fileSizeBytes)
            else video.sourcePlatform.orEmpty()
        Text(secondary.takeUnless { it == label }.orEmpty(), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoLibraryCard(
    video: VideoItem,
    isSelected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenuClick: () -> Unit,
    listMode: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val motion = LocalPlayerMotion.current
    val anchor = rememberOrigin(video)
    val open = {
        if (!selectionMode) motion.pending = anchor
        onClick()
        motion.pending = null
    }
    if (listMode || compact) {
        val tint = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
        Surface(modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = open, onLongClick = onLongClick)
            .testTag("video_card_${video.id}"), color = tint) {
            val details: @Composable () -> Unit = {
                Text(video.title, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = if (compact) 5.dp else 8.dp, vertical = 6.dp))
                WatchDetails(video, compact)
            }
            val menu: @Composable () -> Unit = {
                IconButton(onClick = onMenuClick) {
                    // Only the 26 dp glyph backing is visible. Keep the full 48 dp touch target.
                    val backing = if (compact) Modifier.size(26.dp)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.58f), CircleShape)
                        .padding(3.dp) else Modifier.size(20.dp)
                    Icon(Icons.Rounded.MoreVert, "Video options", modifier = backing,
                        tint = MaterialTheme.colorScheme.onBackground)
                }
            }
            val preview: @Composable (Modifier) -> Unit = { bounds ->
                Box(bounds) {
                    VideoThumbnail(video.thumbnailPath ?: video.uriString, video.title, Modifier.origin(anchor).fillMaxSize())
                    WatchOverlay(video)
                    if (selectionMode) {
                        Icon(if (isSelected) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                            if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp)
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.75f), CircleShape))
                    } else if (compact) Box(Modifier.align(Alignment.TopEnd)) { menu() }
                }
            }
            if (listMode) Row(verticalAlignment = Alignment.CenterVertically) {
                preview(Modifier.size(100.dp, 88.dp).clip(RoundedCornerShape(12.dp)))
                Column(Modifier.weight(1f)) { details() }
                if (!selectionMode) menu()
            } else Column {
                preview(Modifier.fillMaxWidth().aspectRatio(0.78f))
                details()
            }
        }
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = com.example.reelApp().options.reduced == 1
    val scale = animateFloatAsState(
        if (pressed && !reduced) 0.975f else 1f,
        if (pressed) tween(80) else spring(dampingRatio = 0.8f, stiffness = 640f),
        label = "Card pressure"
    )
    val borderColor by animateColorAsState(if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.70f)
    }, tween(150), label = "Selection outline")

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = animateColorAsState(if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }, tween(150), label = "Selection fill").value,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .combinedClickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(),
                onClick = open, onLongClick = onLongClick)
            .testTag("video_card_${video.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            ) {
                VideoThumbnail(
                    model = video.thumbnailPath ?: video.uriString,
                    contentDescription = video.title,
                    modifier = Modifier.origin(anchor).fillMaxSize()
                )

                // Soft bottom vignette for crisp badge readability
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    androidx.compose.ui.graphics.Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.86f)
                                )
                            )
                        )
                )

                // Source platform tag top-left
                val sourceLabel = when {
                    video.sourceType == VideoSourceType.REMOTE_STREAM.name -> "STREAM"
                    !video.sourcePlatform.isNullOrBlank() && video.sourcePlatform != "Local" ->
                        video.sourcePlatform.uppercase()
                    video.isLongVertical -> "LONG 9:16"
                    video.isVertical -> "9:16"
                    else -> null
                }
                if (sourceLabel != null) {
                    Surface(
                        color = if (video.sourceType == VideoSourceType.REMOTE_STREAM.name) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
                        },
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (video.sourceType == VideoSourceType.REMOTE_STREAM.name) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                // Selection checkmark
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else if (video.isCompleted) {
                    Surface(
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "DONE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                WatchOverlay(video)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (video.lastPositionMs > 0L && !video.isCompleted) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Resume ${video.watchLabel()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        } else if (video.fileSizeBytes > 0L) {
                            Text(
                                text = FormatUtils.formatBytes(video.fileSizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = video.sourcePlatform ?: "Local",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                AnimatedIconButton(
                    onClick = onMenuClick,
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Video options",
                    animStyle = TapAnimStyle.TILT,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    iconSize = 20.dp,
                    modifier = Modifier.testTag("video_menu_${video.id}")
                )
            }
        }
    }
}

@Composable
fun PlatformBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onActionClick != null) {
            Surface(
                onClick = onActionClick,
                color = androidx.compose.ui.graphics.Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
