package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import com.example.data.db.VideoItem
import kotlin.math.roundToInt

/** Keep the actual clicked image separate from other copies of the same video in the carousel. */
class VideoOrigin(val video: VideoItem) {
    var coordinates: LayoutCoordinates? = null
    fun bounds(): Rect? = coordinates?.takeIf { it.isAttached }?.boundsInRoot()
        ?.takeIf { it.width > 24f && it.height > 24f }
}

class PlayerMotion {
    var pending: VideoOrigin? = null
    var source: VideoOrigin? = null
    fun begin(video: VideoItem?) {
        source = pending?.takeIf { it.video.id == video?.id && it.bounds() != null }
        pending = null
    }
}

val LocalPlayerMotion = staticCompositionLocalOf { PlayerMotion() }

@Composable
fun rememberOrigin(video: VideoItem) = remember(video.id) { VideoOrigin(video) }

fun Modifier.origin(anchor: VideoOrigin) = onGloballyPositioned { anchor.coordinates = it }

private class RevealShape(private val bounds: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(bounds, CornerRadius(radius)))
}

private fun Size.frame(source: Rect, fraction: Float): Rect =
    lerp(source, Rect(Offset.Zero, this), fraction)

/** Only the overlay animates. Library and video always measure at their final viewport size. */
@Composable
fun PlayerOverlay(
    visible: Boolean,
    motion: PlayerMotion,
    reduced: Boolean,
    currentId: () -> Long?,
    player: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible, modifier = Modifier.fillMaxSize().zIndex(15f),
        enter = EnterTransition.None, exit = ExitTransition.None
    ) {
        val anchor = motion.source
        val origin = remember(visible, anchor) { anchor?.bounds()?.takeIf { anchor.video.id == currentId() } }
        val morph = origin != null && !reduced
        val amount = transition.animateFloat(transitionSpec = {
            if (!morph) tween(145)
            else if (targetState == EnterExitState.Visible) tween(430, easing = CubicBezierEasing(0.2f, 0f, 0.06f, 1f))
            else tween(360, easing = CubicBezierEasing(0.33f, 0f, 0.16f, 1f))
        }, label = "Video expansion") { if (it == EnterExitState.Visible) 1f else 0f }

        if (!morph || origin == null || anchor == null) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = amount.value }) { player() }
        } else {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = amount.value * 0.52f }.background(Color.Black))
            Box(Modifier.fillMaxSize().graphicsLayer {
                val t = amount.value
                clip = t < 1f
                if (clip) shape = RevealShape(size.frame(origin, t), 14.dp.toPx() * (1f - t))
            }.background(Color.Black)) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val t = amount.value
                    val frame = size.frame(origin, t)
                    val zoom = maxOf(frame.width / size.width, frame.height / size.height)
                    scaleX = zoom
                    scaleY = zoom
                    translationX = frame.center.x - size.width / 2f
                    translationY = frame.center.y - size.height / 2f
                }) { player() }
                // Crop the same image to the interpolated window, never stretch it.
                val showCover by remember { derivedStateOf { amount.value < 1f } }
                if (showCover) {
                    val video = anchor.video
                    VideoThumbnail(video.thumbnailPath ?: video.uriString, video.title,
                        Modifier.layout { measurable, constraints ->
                            val width = constraints.maxWidth
                            val height = constraints.maxHeight
                            val rect = Size(width.toFloat(), height.toFloat()).frame(origin, amount.value)
                            val child = measurable.measure(Constraints.fixed(rect.width.roundToInt(), rect.height.roundToInt()))
                            layout(width, height) { child.place(rect.left.roundToInt(), rect.top.roundToInt()) }
                        }.graphicsLayer {
                            alpha = ((1f - amount.value) / 0.35f).coerceIn(0f, 1f)
                        })
                }
            }
        }
    }
}
