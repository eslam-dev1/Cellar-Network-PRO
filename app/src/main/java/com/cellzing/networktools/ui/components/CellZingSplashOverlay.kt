package com.cellzing.networktools.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun CellZingSplashOverlay(
    onSplashFinished: () -> Unit
) {
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(2400L)
        visible = false
        onSplashFinished()
    }

    if (!visible) return

    val infiniteTransition = rememberInfiniteTransition(label = "splash_wave_anim")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val neonGreen = Color(0xFF00FFA3)
    val electricCyan = Color(0xFF00E5FF)
    val obsidianBg = Color(0xFF040914)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(obsidianBg, Color(0xFF0B172A), obsidianBg)
                )
            )
            .clickable(onClick = {
                visible = false
                onSplashFinished()
            }),
        contentAlignment = Alignment.Center
    ) {
        // Animated Signal Waves Canvas Background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            val centerY = height * 0.42f

            // Pulsing radar circles
            val maxRadius = width * 0.45f * pulseScale
            drawCircle(
                color = electricCyan.copy(alpha = 0.12f),
                radius = maxRadius,
                center = Offset(width / 2f, centerY),
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = neonGreen.copy(alpha = 0.08f),
                radius = maxRadius * 0.7f,
                center = Offset(width / 2f, centerY),
                style = Stroke(width = 2.dp.toPx())
            )

            // Moving Signal Wave 1 (Electric Cyan)
            val path1 = Path().apply {
                val step = 10f
                var x = 0f
                moveTo(x, centerY)
                while (x <= width) {
                    val y = centerY + sin((x / 50f) + wavePhase) * 35f
                    lineTo(x, y)
                    x += step
                }
            }
            drawPath(
                path = path1,
                color = electricCyan.copy(alpha = 0.8f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )

            // Moving Signal Wave 2 (Neon Green)
            val path2 = Path().apply {
                val step = 10f
                var x = 0f
                moveTo(x, centerY + 20f)
                while (x <= width) {
                    val y = (centerY + 20f) + sin((x / 40f) - wavePhase * 1.2f) * 25f
                    lineTo(x, y)
                    x += step
                }
            }
            drawPath(
                path = path2,
                color = neonGreen.copy(alpha = 0.7f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Foreground Branding Column
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(electricCyan.copy(alpha = 0.35f), Color.Transparent)
                        ),
                        shape = androidx.compose.foundation.shape.CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CellTower,
                    contentDescription = null,
                    tint = neonGreen,
                    modifier = Modifier.size(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = androidx.compose.ui.res.stringResource(com.cellzing.networktools.R.string.app_name),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 38.sp,
                    letterSpacing = 1.5.sp
                ),
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = androidx.compose.ui.res.stringResource(com.cellzing.networktools.R.string.splash_tagline),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    letterSpacing = 0.5.sp
                ),
                color = electricCyan
            )
        }
    }
}
