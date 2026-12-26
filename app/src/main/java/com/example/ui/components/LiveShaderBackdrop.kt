package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import kotlin.math.cos
import kotlin.math.sin

private data class FireflySeed(val x: Float, val y: Float, val radius: Float, val speed: Float, val phase: Float, val color: Color)

/**
 * Lightweight, GPU-accelerated "live shader nature" background designed for 60fps smoothness
 * even on low-end Android devices. When [liveEnabled] is false, renders as a zero-overhead static backdrop.
 */
@Composable
fun LiveShaderBackdrop(
    drawableRes: Int,
    liveEnabled: Boolean,
    dimPercent: Int,
    modifier: Modifier = Modifier,
    customFilePath: String? = null,
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(drawableRes) else null
    val dimAlpha = (dimPercent.coerceIn(15, 85) / 100f)
    val accent = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val imageModel: Any = remember(drawableRes, customFilePath) {
        val file = customFilePath?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
        if (file != null && file.exists() && file.length() > 0L) file else drawableRes
    }

    val fireflies = remember(accent) {
        listOf(
            FireflySeed(0.14f, 0.28f, 3.0f, 1.0f, 0.2f, Color(0xFFFFE599)),
            FireflySeed(0.28f, 0.56f, 2.2f, 1.3f, 1.4f, accent.copy(alpha = 0.9f)),
            FireflySeed(0.42f, 0.34f, 2.5f, 0.8f, 2.6f, Color(0xFFFFE08A)),
            FireflySeed(0.61f, 0.24f, 2.0f, 1.2f, 3.8f, Color(0xFFFFF3CC)),
            FireflySeed(0.77f, 0.48f, 3.2f, 0.9f, 4.9f, accent.copy(alpha = 0.85f)),
            FireflySeed(0.86f, 0.32f, 2.3f, 1.1f, 0.9f, Color(0xFFFFE599)),
            FireflySeed(0.22f, 0.72f, 2.8f, 0.7f, 2.1f, Color(0xFFFFD873)),
            FireflySeed(0.55f, 0.65f, 2.2f, 1.4f, 5.2f, accent.copy(alpha = 0.75f)),
            FireflySeed(0.72f, 0.76f, 2.6f, 0.95f, 1.7f, Color(0xFFFFE599)),
            FireflySeed(0.35f, 0.18f, 1.9f, 1.15f, 4.1f, Color(0xFFFFFFFF)),
        )
    }

    val driftProgress: Float
    val moteProgress: Float
    if (liveEnabled) {
        val transition = rememberInfiniteTransition(label = "shader_live_bg")
        val d by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ken_burns_drift",
        )
        val m by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "firefly_phase",
        )
        driftProgress = d
        moteProgress = m
    } else {
        driftProgress = 0.5f
        moteProgress = 0f
    }

    Box(modifier = modifier.fillMaxSize()) {
        AsyncImage(
            model = imageModel,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = if (liveEnabled) 1.04f + (driftProgress * 0.05f) else 1f
                    scaleX = scale
                    scaleY = scale
                    translationX = if (liveEnabled) (driftProgress - 0.5f) * 24f else 0f
                    translationY = if (liveEnabled) (0.5f - driftProgress) * 14f else 0f
                },
        )

        if (liveEnabled) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                for (f in fireflies) {
                    val t = moteProgress * f.speed + f.phase
                    val px = (f.x * w) + sin(t) * 22f
                    val py = (f.y * h) + cos(t * 0.8f) * 18f
                    val alpha = (0.28f + 0.52f * ((sin(t * 1.4f) + 1f) * 0.5f)).coerceIn(0f, 1f)
                    drawCircle(
                        color = f.color.copy(alpha = alpha * 0.35f),
                        radius = f.radius * 3.4f,
                        center = Offset(px, py),
                    )
                    drawCircle(
                        color = f.color.copy(alpha = alpha),
                        radius = f.radius,
                        center = Offset(px, py),
                    )
                }
            }
        }

        // Clean atmospheric scrim keeping text crisp and readable
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = (dimAlpha * 0.9f).coerceAtMost(0.85f)),
                        0.32f to Color.Black.copy(alpha = dimAlpha * 0.35f),
                        0.68f to Color.Black.copy(alpha = dimAlpha * 0.55f),
                        1.0f to Color.Black.copy(alpha = (dimAlpha * 1.25f).coerceAtMost(0.92f)),
                    )
                )
        )
    }
}
