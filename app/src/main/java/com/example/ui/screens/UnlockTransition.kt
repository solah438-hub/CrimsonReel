package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.AppLock

internal fun unlockPhase(progress: Float, start: Float, end: Float): Float =
    ((progress - start) / (end - start)).coerceIn(0f, 1f)

/** Only the public lock surface remains onscreen during the fade. Re-locking cuts off content immediately. */
@Composable
fun UnlockGate(guard: AppLock, reduced: Boolean, content: @Composable () -> Unit) {
    val locked = guard.locked
    val progress = remember(guard.session) { Animatable(if (locked) 0f else 1f) }
    val revealing by remember(progress) { derivedStateOf { progress.value < 1f } }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    LaunchedEffect(locked, progress) {
        if (!locked && progress.value < 1f) {
            // Let the controls disappear before the IME changes the layout.
            if (!reduced) {
                progress.animateTo(0.42f, tween(175, easing = LinearEasing))
            }
            focus.clearFocus(force = true)
            keyboard?.hide()
            progress.animateTo(1f, tween(if (reduced) 120 else 245, easing = LinearEasing))
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Never retain the protected subtree for an exit animation.
        if (!locked) {
            val entrance = if (!revealing || reduced) Modifier else Modifier.graphicsLayer {
                val t = LinearOutSlowInEasing.transform(unlockPhase(progress.value, 0.30f, 1f))
                translationY = 12.dp.toPx() * (1f - t)
                scaleX = 0.985f + 0.015f * t
                scaleY = scaleX
            }
            Box(entrance.fillMaxSize()) { content() }
        }
        if (locked || revealing) {
            val cover = if (locked) Modifier else Modifier.clearAndSetSemantics { }.graphicsLayer {
                val t = if (reduced) progress.value else unlockPhase(progress.value, 0.32f, 0.96f)
                alpha = 1f - FastOutSlowInEasing.transform(t)
            }
            Box(cover.fillMaxSize()) {
                UnlockScreen(guard, progress.asState(), reduced)
            }
        }
        if (!locked && revealing) {
            // Ignore a second tap on the disappearing submit button.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            })
        }
    }
}

@Composable
internal fun UnlockBadge(progress: State<Float>, reduced: Boolean) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.size(56.dp)) {
        val t = if (reduced) 0f else progress.value
        val open = FastOutSlowInEasing.transform(unlockPhase(t, 0f, 0.42f))
        val pulse = LinearOutSlowInEasing.transform(unlockPhase(t, 0.10f, 0.78f))
        val unit = size.width / 56f
        val accent = colors.primary
        drawCircle(accent.copy(alpha = 0.36f * (1f - pulse)), (27f + 16f * pulse) * unit,
            style = Stroke(1.6f * unit))
        drawCircle(colors.primaryContainer, 28f * unit)
        // The left end stays hinged while the right end lifts free of the body.
        val hinge = Offset(21f * unit, 27f * unit)
        val width = 3.2f * unit
        val left = hinge.y - (5f + 4f * open) * unit
        drawLine(accent, hinge, Offset(hinge.x, left), width, StrokeCap.Round)
        drawArc(accent, 180f, 180f, false, Offset(hinge.x, left - 7f * unit),
            Size(14f * unit, 14f * unit), style = Stroke(width, cap = StrokeCap.Round))
        drawLine(accent, Offset(35f * unit, left),
            Offset(35f * unit, left + (5f - 4f * open) * unit), width, StrokeCap.Round)
        drawRoundRect(accent, Offset(17f * unit, 25f * unit), Size(22f * unit, 16f * unit),
            CornerRadius(4f * unit))
        drawCircle(colors.primaryContainer, 2.4f * unit, Offset(28f * unit, 33f * unit))
    }
}
