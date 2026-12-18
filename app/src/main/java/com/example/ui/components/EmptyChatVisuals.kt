package com.example.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAskMeColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class AmbientParticle(
    val xBase: Float,
    val yBase: Float,
    val speedX: Float,
    val speedY: Float,
    val radiusDp: Float,
    val phase: Float,
    val colorIndex: Int
)

private data class AmbientWaveSpec(
    val yFraction: Float,
    val ampFraction: Float,
    val speed: Float,
    val phaseOffset: Float,
    val glowDp: Float,
    val coreDp: Float,
    val primaryIdx: Int,
    val secondaryIdx: Int
)

@Composable
fun EmptyChatVisuals(
    modifier: Modifier = Modifier
) {
    val askMeColors = LocalAskMeColors.current
    val isDark = askMeColors.isDark
    val density = LocalDensity.current

    val timeState = remember { mutableFloatStateOf(0f) }
    var effectsReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(64L)
        effectsReady = true
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                timeState.floatValue = (frameNanos - startNanos) / 1_000_000_000f
            }
            delay(18L)
        }
    }

    val waves = remember {
        listOf(
            AmbientWaveSpec(0.24f, 0.055f, 0.38f, 0.0f, 44f, 1.5f, 0, 1),
            AmbientWaveSpec(0.50f, 0.068f, -0.30f, 1.8f, 52f, 1.7f, 1, 2),
            AmbientWaveSpec(0.76f, 0.052f, 0.34f, 3.6f, 42f, 1.4f, 2, 0)
        )
    }

    val particles = remember {
        List(22) { idx ->
            val h1 = ((idx * 67 + 13) % 100) / 100f
            val h2 = ((idx * 43 + 29) % 100) / 100f
            val h3 = ((idx * 89 + 7) % 100) / 100f
            AmbientParticle(
                xBase = h1,
                yBase = h2,
                speedX = (h3 - 0.5f) * 0.035f,
                speedY = -0.018f - h3 * 0.024f,
                radiusDp = if (idx % 5 == 0) 5.5f + h3 * 5f else 1.6f + h3 * 2.2f,
                phase = idx * 0.83f,
                colorIndex = idx % 3
            )
        }
    }

    val wavePath = remember { Path() }

    val glowStrokes = remember(density, waves) {
        with(density) {
            waves.map { Stroke(width = it.glowDp.dp.toPx(), cap = StrokeCap.Round) }
        }
    }
    val coreStrokes = remember(density, waves) {
        with(density) {
            waves.map { Stroke(width = it.coreDp.dp.toPx(), cap = StrokeCap.Round) }
        }
    }

    val cyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val violet = if (isDark) Color(0xFF8B5CF6) else Color(0xFF6366F1)
    val teal = if (isDark) Color(0xFF14B8A6) else Color(0xFF0D9488)
    val palette = remember(isDark) { listOf(cyan, violet, teal) }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .testTag("empty_chat_animation")
            .drawWithCache {
                val w = size.width
                val h = size.height
                val minDim = size.minDimension
                val alphaScale = if (isDark) 1f else 0.45f

                val orb1Radius = minDim * 0.85f
                val orb2Radius = minDim * 0.82f
                val orb3Radius = minDim * 0.80f
                val orb1Brush = Brush.radialGradient(
                    colors = listOf(
                        cyan.copy(alpha = 0.20f * alphaScale),
                        cyan.copy(alpha = 0.06f * alphaScale),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = orb1Radius
                )
                val orb2Brush = Brush.radialGradient(
                    colors = listOf(
                        violet.copy(alpha = 0.18f * alphaScale),
                        violet.copy(alpha = 0.05f * alphaScale),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = orb2Radius
                )
                val orb3Brush = Brush.radialGradient(
                    colors = listOf(
                        teal.copy(alpha = 0.16f * alphaScale),
                        teal.copy(alpha = 0.05f * alphaScale),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = orb3Radius
                )

                val waveGlowBrushes = waves.map { spec ->
                    val c1 = palette[spec.primaryIdx]
                    val c2 = palette[spec.secondaryIdx]
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            c1.copy(alpha = 0.10f * alphaScale),
                            c2.copy(alpha = 0.14f * alphaScale),
                            c1.copy(alpha = 0.09f * alphaScale),
                            Color.Transparent
                        ),
                        startX = 0f,
                        endX = w
                    )
                }

                val waveCoreBrushes = waves.map { spec ->
                    val c1 = palette[spec.primaryIdx]
                    val c2 = palette[spec.secondaryIdx]
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            c1.copy(alpha = 0.28f * alphaScale),
                            Color.White.copy(alpha = 0.20f * alphaScale),
                            c2.copy(alpha = 0.25f * alphaScale),
                            Color.Transparent
                        ),
                        startX = 0f,
                        endX = w
                    )
                }

                val particleBokehBrushes = palette.map { pColor ->
                    Brush.radialGradient(
                        colors = listOf(
                            pColor.copy(alpha = 0.34f),
                            pColor.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = Offset.Zero,
                        radius = 30.dp.toPx()
                    )
                }

                onDrawBehind {
                    if (!effectsReady) return@onDrawBehind
                    val t = timeState.floatValue
                    val effectFade = (t / 0.30f).coerceIn(0f, 1f)
                    if (effectFade <= 0.01f) return@onDrawBehind

                    // 1. Full-screen gently drifting ambient gradient orbs
                    val orb1 = Offset(w * (0.25f + 0.18f * cos(t * 0.22f)), h * (0.22f + 0.12f * sin(t * 0.18f)))
                    val orb2 = Offset(w * (0.76f + 0.16f * sin(t * 0.19f + 1.2f)), h * (0.50f + 0.14f * cos(t * 0.16f)))
                    val orb3 = Offset(w * (0.35f + 0.20f * cos(t * 0.17f + 2.8f)), h * (0.80f + 0.10f * sin(t * 0.21f)))

                    translate(left = orb1.x, top = orb1.y) {
                        drawCircle(brush = orb1Brush, radius = orb1Radius, center = Offset.Zero, alpha = effectFade)
                    }
                    translate(left = orb2.x, top = orb2.y) {
                        drawCircle(brush = orb2Brush, radius = orb2Radius, center = Offset.Zero, alpha = effectFade)
                    }
                    translate(left = orb3.x, top = orb3.y) {
                        drawCircle(brush = orb3Brush, radius = orb3Radius, center = Offset.Zero, alpha = effectFade)
                    }

                    // 2. Smooth full-width flowing light waves distributed top-to-bottom
                    val steps = 40
                    waves.forEachIndexed { idx, spec ->
                        wavePath.reset()
                        val baseY = h * spec.yFraction
                        val amp = h * spec.ampFraction
                        val phase = t * spec.speed + spec.phaseOffset

                        for (step in 0..steps) {
                            val progress = step / steps.toFloat()
                            val x = progress * w
                            val w1 = sin(progress * 2.0f * PI.toFloat() + phase)
                            val w2 = cos(progress * 3.4f * PI.toFloat() - phase * 0.7f) * 0.40f
                            val y = baseY + (w1 + w2) * amp
                            if (step == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                        }

                        drawPath(
                            path = wavePath,
                            brush = waveGlowBrushes[idx],
                            alpha = effectFade,
                            style = glowStrokes[idx]
                        )

                        drawPath(
                            path = wavePath,
                            brush = waveCoreBrushes[idx],
                            alpha = effectFade,
                            style = coreStrokes[idx]
                        )
                    }

                    // 3. Soft drifting particles & bokeh spread across the full screen
                    particles.forEachIndexed { idx, p ->
                        val normX = ((p.xBase + t * p.speedX) % 1f + 1f) % 1f
                        val normY = ((p.yBase + t * p.speedY) % 1f + 1f) % 1f
                        val swayX = 0.025f * sin(t * 0.45f + p.phase)
                        val px = (normX + swayX) * w
                        val py = normY * h

                        val edgeFade = (sin(normY * PI.toFloat())).coerceIn(0f, 1f)
                        val twinkle = 0.40f + 0.60f * (0.5f + 0.5f * sin(t * 1.6f + p.phase))
                        val alpha = edgeFade * twinkle * alphaScale * effectFade
                        val radiusPx = p.radiusDp.dp.toPx()
                        val pColor = palette[p.colorIndex]

                        if (idx % 5 == 0) {
                            translate(left = px, top = py) {
                                drawCircle(
                                    brush = particleBokehBrushes[p.colorIndex],
                                    radius = radiusPx * 2.8f,
                                    center = Offset.Zero,
                                    alpha = alpha
                                )
                            }
                        } else {
                            drawCircle(
                                color = pColor.copy(alpha = alpha * 0.28f),
                                radius = radiusPx * 2.0f,
                                center = Offset(px, py)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = alpha * 0.75f),
                                radius = radiusPx * 0.7f,
                                center = Offset(px, py)
                            )
                        }
                    }
                }
            }
    )
}
