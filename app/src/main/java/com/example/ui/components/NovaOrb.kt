package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun NovaOrb(
    size: Dp,
    isLive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "nova_orb")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_spin"
    )
    val breatheScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isLive) 1.07f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isLive) 950 else 2800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breathe"
    )

    val sweepColors = listOf(
        Color(0xFF4C2FBF),
        Color(0xFFA78BFA),
        Color(0xFF6D4AE8),
        Color(0xFFD8CCFF),
        Color(0xFF5B3FD6),
        Color(0xFF8B5CF6),
        Color(0xFF3F25A8),
        Color(0xFFB9A5FF),
        Color(0xFF4C2FBF)
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = breatheScale
                scaleY = breatheScale
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Soft outer aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x667C5CE0),
                        Color(0x228B5CF6),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 1.25f
                ),
                radius = radius * 1.25f,
                center = center
            )

            // Rotating aurora core
            rotate(degrees = angle, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = sweepColors,
                        center = center
                    ),
                    radius = radius * 0.88f,
                    center = center
                )
            }

            // Inner 3D shading
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0x44321996),
                        Color(0x8820106B)
                    ),
                    center = Offset(center.x + radius * 0.25f, center.y + radius * 0.3f),
                    radius = radius * 1.15f
                ),
                radius = radius * 0.88f,
                center = center
            )

            // Top-left glass specular highlight
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xD9FFFFFF),
                        Color(0x33FFFFFF),
                        Color.Transparent
                    ),
                    center = Offset(center.x - radius * 0.34f, center.y - radius * 0.36f),
                    radius = radius * 0.55f
                ),
                radius = radius * 0.88f,
                center = center
            )
        }
    }
}
