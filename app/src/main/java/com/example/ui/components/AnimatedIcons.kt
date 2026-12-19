@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ripple
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * AnimateUI-inspired micro-interaction styles that trigger strictly on touch/tap
 * (zero idle looping) using spring physics on the GPU graphicsLayer.
 */
enum class TapAnimStyle {
    BOUNCE,
    TILT,
    SPIN_ONCE,
    NUDGE_DOWN,
    NUDGE_UP,
    NUDGE_LEFT,
    NUDGE_RIGHT,
    PULSE
}

@Composable
fun TapAnimatedIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    animStyle: TapAnimStyle = TapAnimStyle.BOUNCE,
    triggerCount: Int = 0,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    size: Dp = 24.dp
) {
    val impulse = remember { Animatable(0f) }
    val turn = remember { Animatable(0f) }
    val reduced = com.example.reelApp().options.reduced == 1
    LaunchedEffect(triggerCount, reduced) {
        if (reduced) {
            impulse.snapTo(0f)
            turn.snapTo(0f)
            return@LaunchedEffect
        }
        if (triggerCount == 0) return@LaunchedEffect
        launch {
            impulse.animateTo(1f, tween(66))
            impulse.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f))
        }
        if (animStyle == TapAnimStyle.SPIN_ONCE) {
            turn.animateTo(360f, tween(360))
            turn.snapTo(0f)
        }
    }

    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val amount = impulse.value
                val delta = 3.dp.toPx() * amount
                scaleX = 1f + amount * if (animStyle == TapAnimStyle.PULSE) 0.10f else -0.11f
                scaleY = scaleX
                rotationZ = if (animStyle == TapAnimStyle.TILT) -12f * amount else turn.value
                translationX = when (animStyle) {
                    TapAnimStyle.NUDGE_LEFT -> -delta
                    TapAnimStyle.NUDGE_RIGHT -> delta
                    else -> 0f
                }
                translationY = when (animStyle) {
                    TapAnimStyle.NUDGE_UP -> -delta
                    TapAnimStyle.NUDGE_DOWN -> delta
                    TapAnimStyle.BOUNCE -> -delta * 0.5f
                    else -> 0f
                }
            }
    )
}

/**
 * Accessible 48dp touch-target IconButton wrapper with tap-only AnimateUI-style spring animation.
 */
@Composable
fun AnimatedIconButton(
    onClick: () -> Unit,
    imageVector: ImageVector,
    contentDescription: String?,
    animStyle: TapAnimStyle = TapAnimStyle.BOUNCE,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    iconSize: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    var tapCount by remember { mutableIntStateOf(0) }
    val resolvedTint = if (enabled) tint else tint.copy(alpha = 0.38f)

    IconButton(
        onClick = {
            tapCount++
            onClick()
        },
        enabled = enabled,
        modifier = modifier
    ) {
        TapAnimatedIcon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            animStyle = animStyle,
            triggerCount = tapCount,
            tint = resolvedTint,
            size = iconSize
        )
    }
}

data class PillNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val animStyle: TapAnimStyle,
    val testTag: String
)

/**
 * Animated floating pill navigation bar designed to overlay transparently on top of
 * full-bleed scrolling screens, featuring a sliding active capsule and tap-only icon animations.
 */
@Composable
fun FloatingPillNavBar(
    items: List<PillNavItem>,
    selectedIndex: Int,
    onSelect: (PillNavItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduced = com.example.reelApp().options.reduced == 1
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.97f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.78f)),
            shadowElevation = 14.dp,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(6.dp)
            ) {
                val slotWidth = maxWidth / items.size.coerceAtLeast(1)
                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * safeIndex,
                    animationSpec = if (reduced) tween(0) else spring(
                        dampingRatio = 0.86f,
                        stiffness = 540f
                    ),
                    label = "pill_indicator_offset"
                )

                // Sliding active pill capsule behind the selected tab
                Box(
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(indicatorOffset.roundToPx(), 0) }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = index == safeIndex
                        var tapCount by remember { mutableIntStateOf(0) }
                        val interactionSource = remember { MutableInteractionSource() }

                        val emphasis = animateFloatAsState(
                            if (selected) 1f else 0f, tween(if (reduced) 0 else 185), label = "Tab emphasis"
                        )
                        val iconTint by animateColorAsState(
                            if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            tween(160), label = "Tab tint"
                        )
                        Box(
                            modifier = Modifier.weight(1f).fillMaxHeight()
                                .clip(CircleShape)
                                .selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true),
                                    onClick = {
                                        tapCount++
                                        onSelect(item)
                                    }
                                )
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            TapAnimatedIcon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                animStyle = item.animStyle,
                                triggerCount = tapCount,
                                tint = iconTint,
                                size = 23.dp,
                                modifier = Modifier.graphicsLayer {
                                    translationY = -8.dp.toPx() * emphasis.value
                                }
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clearAndSetSemantics { }.graphicsLayer {
                                    alpha = emphasis.value
                                    translationY = (16f - 3f * emphasis.value).dp.toPx()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
