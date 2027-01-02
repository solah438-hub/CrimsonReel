package com.example.ui.theme

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.R
import com.example.reelApp
import kotlin.math.sin
import kotlin.random.Random

internal const val AURORA = 4

@Composable
internal fun Modifier.pageBackground(): Modifier =
    if (reelApp().options.theme == AURORA) this else background(MaterialTheme.colorScheme.background)

@Composable
internal fun AuroraBackdrop(coast: Boolean, animate: Boolean) {
    val fade = animateFloatAsState(if (coast) 1f else 0f,
        if (animate) tween(850, easing = FastOutSlowInEasing) else snap(), label = "Aurora coast")
    Box(Modifier.fillMaxSize()) {
        AsyncImage(R.drawable.aurora_peak, null, Modifier.fillMaxSize(),
            alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
        AsyncImage(R.drawable.aurora_coast, null, Modifier.fillMaxSize().graphicsLayer { alpha = fade.value },
            alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
        if (animate) SkyLights()
        val ink = MaterialTheme.colorScheme.background
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to ink.copy(alpha = .59f), .21f to ink.copy(alpha = .44f),
            .47f to ink.copy(alpha = .76f), 1f to ink
        )))
    }
}

@Composable
private fun SkyLights() {
    val phase = rememberInfiniteTransition(label = "Aurora sky").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(24000, easing = LinearEasing)), label = "Sky cycle")
    val stars = remember {
        val random = Random(125)
        List(42) { Offset(random.nextFloat(), random.nextFloat() * .16f) }
    }
    val glow = remember {
        Brush.radialGradient(listOf(Color(0x757affc6), Color.Transparent),
            center = Offset.Zero, radius = 1f)
    }
    // Only the sky layer redraws. Keep lists and the two decoded illustrations out of the frame loop.
    Canvas(Modifier.fillMaxWidth().fillMaxHeight(.36f).graphicsLayer {}) {
        val t = phase.value
        val width = size.width
        val height = size.height
        val wave = minOf(width, height * 1.6f)
        translate(width * (.48f + .33f * sin(t)), height * (.29f + .08f * sin(2f * t))) {
            scaleGlow(glow, wave * .44f, height * .20f)
        }
        stars.forEachIndexed { i, star ->
            val intensity = .54f + .43f * sin(t * (3 + i % 5) + i * 1.7f)
            drawCircle(Color.White, (.55f + .55f * intensity).dp.toPx(),
                Offset(star.x * width, star.y * height / .36f), alpha = intensity)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.scaleGlow(brush: Brush, x: Float, y: Float) {
    scale(x, y, Offset.Zero) { drawCircle(brush, 1f, Offset.Zero) }
}
