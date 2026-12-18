package com.example.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAskMeColors
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private data class WarpStreakStar(
    val dirX: Float,
    val dirY: Float,
    val zSeed: Float,
    val zSpeed: Float,
    val sizeDp: Float,
    val phase: Float,
    val colorGroup: Int
)

private data class GyroPlaneSpec(
    val radiusFraction: Float,
    val flatnessBase: Float,
    val flatnessAmp: Float,
    val baseAngleDeg: Float,
    val precessionSpeed: Float,
    val nodeSpeed: Float,
    val phase: Float
)

private data class PrismFacetSpec(
    val orbitRadiusFrac: Float,
    val angleOffset: Float,
    val orbitSpeed: Float,
    val spinSpeed: Float,
    val sizeDp: Float,
    val colorIdx: Int
)

@Composable
fun CinematicAuthBackground(
    modifier: Modifier = Modifier
) {
    val askMeColors = LocalAskMeColors.current
    val isDark = askMeColors.isDark
    val density = LocalDensity.current

    val timeSecondsState = remember { mutableFloatStateOf(0f) }
    var effectsReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(64L)
        effectsReady = true
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                timeSecondsState.floatValue = (frameNanos - startNanos) / 1_000_000_000f
            }
            delay(18L)
        }
    }

    val warpStars = remember {
        List(38) { idx ->
            val angle = idx * 2.3999632f // Golden-angle spiral distribution
            val radialSpread = 0.22f + (((idx * 53 + 17) % 100) / 100f) * 0.95f
            val h1 = ((idx * 71 + 29) % 100) / 100f
            WarpStreakStar(
                dirX = cos(angle) * radialSpread,
                dirY = sin(angle) * radialSpread,
                zSeed = 0.10f + (idx / 38f) * 0.90f,
                zSpeed = 0.055f + h1 * 0.065f,
                sizeDp = 1.0f + h1 * 1.8f,
                phase = idx * 0.61f,
                colorGroup = idx % 4
            )
        }
    }

    val gyroPlanes = remember {
        listOf(
            GyroPlaneSpec(0.34f, 0.34f, 0.12f, -24f, 6.5f, 0.85f, 0.0f),
            GyroPlaneSpec(0.45f, 0.28f, 0.10f, 34f, -5.0f, -0.65f, 1.7f),
            GyroPlaneSpec(0.56f, 0.38f, 0.11f, 82f, 4.0f, 0.50f, 3.2f),
            GyroPlaneSpec(0.68f, 0.22f, 0.08f, -62f, -3.2f, -0.42f, 4.9f)
        )
    }

    val prismFacets = remember {
        listOf(
            PrismFacetSpec(0.28f, 0.4f, 0.18f, 22f, 16f, 0),
            PrismFacetSpec(0.42f, 2.1f, -0.14f, -18f, 20f, 1),
            PrismFacetSpec(0.51f, 3.8f, 0.12f, 26f, 14f, 2),
            PrismFacetSpec(0.36f, 5.1f, -0.16f, -24f, 18f, 0),
            PrismFacetSpec(0.60f, 1.2f, 0.10f, 15f, 22f, 1),
            PrismFacetSpec(0.48f, 4.5f, -0.11f, 20f, 15f, 2)
        )
    }

    val prismPath = remember { Path() }
    val logoLeftPath = remember { Path() }
    val logoRightPath = remember { Path() }

    // Pre-cached strokes
    val coronaGlowStroke = remember(density) { with(density) { Stroke(width = 16.dp.toPx()) } }
    val coronaCoreStroke = remember(density) { with(density) { Stroke(width = 2.4.dp.toPx()) } }
    val innerRimStroke = remember(density) { with(density) { Stroke(width = 1.dp.toPx()) } }
    val gyroGlowStroke = remember(density) { with(density) { Stroke(width = 9.dp.toPx()) } }
    val gyroCoreStroke = remember(density) { with(density) { Stroke(width = 1.5.dp.toPx()) } }
    val prismEdgeStroke = remember(density) { with(density) { Stroke(width = 1.dp.toPx()) } }

    // High-range cosmic prism palette
    val electricCyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val iceWhite = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val indigoPulse = if (isDark) Color(0xFF6366F1) else Color(0xFF4F46E5)
    val plasmaMagenta = if (isDark) Color(0xFFEC4899) else Color(0xFFDB2777)
    val solarGold = if (isDark) Color(0xFFF59E0B) else Color(0xFFD97706)
    val logoPrimaryTint = askMeColors.accent
    val logoSecondaryTint = if (isDark) Color(0xFF7DD3FC) else MaterialTheme.colorScheme.primary

    val deepBackdropBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF02040A),
                    Color(0xFF060C1F),
                    Color(0xFF040712),
                    Color(0xFF010206)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFF0F9FF),
                    Color(0xFFE0F2FE),
                    Color(0xFFF8FAFC)
                )
            )
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val minDim = size.minDimension
                val alphaScale = if (isDark) 1f else 0.55f
                val heroCenter = Offset(w * 0.5f, h * 0.34f)
                val baseCoronaRadius = minDim * 0.175f

                val gyroGlowBrushes = List(2) { parity ->
                    val primaryColor = if (parity == 0) electricCyan else plasmaMagenta
                    val secondaryColor = if (parity == 0) indigoPulse else electricCyan
                    Brush.sweepGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.16f * alphaScale),
                            secondaryColor.copy(alpha = 0.04f * alphaScale),
                            primaryColor.copy(alpha = 0.22f * alphaScale),
                            secondaryColor.copy(alpha = 0.05f * alphaScale),
                            primaryColor.copy(alpha = 0.16f * alphaScale)
                        ),
                        center = heroCenter
                    )
                }

                val gyroCoreBrushes = List(2) { parity ->
                    val primaryColor = if (parity == 0) electricCyan else plasmaMagenta
                    val secondaryColor = if (parity == 0) indigoPulse else electricCyan
                    Brush.sweepGradient(
                        colors = listOf(
                            iceWhite.copy(alpha = 0.68f * alphaScale),
                            primaryColor.copy(alpha = 0.35f * alphaScale),
                            secondaryColor.copy(alpha = 0.14f * alphaScale),
                            primaryColor.copy(alpha = 0.55f * alphaScale),
                            iceWhite.copy(alpha = 0.68f * alphaScale)
                        ),
                        center = heroCenter
                    )
                }

                val haloLeftRadius = minDim * 0.90f
                val haloRightRadius = minDim * 0.84f
                val haloLeftBrush = Brush.radialGradient(
                    colors = listOf(
                        indigoPulse.copy(alpha = 0.24f * alphaScale),
                        electricCyan.copy(alpha = 0.09f * alphaScale),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = haloLeftRadius
                )
                val haloRightBrush = Brush.radialGradient(
                    colors = listOf(
                        plasmaMagenta.copy(alpha = 0.18f * alphaScale),
                        indigoPulse.copy(alpha = 0.07f * alphaScale),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = haloRightRadius
                )

                val coronaOuterHaloBrush = Brush.radialGradient(
                    colors = listOf(
                        electricCyan.copy(alpha = 0.34f * alphaScale),
                        indigoPulse.copy(alpha = 0.20f * alphaScale),
                        plasmaMagenta.copy(alpha = 0.08f * alphaScale),
                        Color.Transparent
                    ),
                    center = heroCenter,
                    radius = baseCoronaRadius * 2.5f
                )

                val coronaGlowBrush = Brush.sweepGradient(
                    colors = listOf(
                        electricCyan.copy(alpha = 0.50f * alphaScale),
                        iceWhite.copy(alpha = 0.80f * alphaScale),
                        plasmaMagenta.copy(alpha = 0.55f * alphaScale),
                        indigoPulse.copy(alpha = 0.40f * alphaScale),
                        solarGold.copy(alpha = 0.38f * alphaScale),
                        electricCyan.copy(alpha = 0.50f * alphaScale)
                    ),
                    center = heroCenter
                )

                val coronaCoreBrush = Brush.sweepGradient(
                    colors = listOf(
                        electricCyan.copy(alpha = 0.95f * alphaScale),
                        Color.White.copy(alpha = 0.98f * alphaScale),
                        plasmaMagenta.copy(alpha = 0.90f * alphaScale),
                        indigoPulse.copy(alpha = 0.80f * alphaScale),
                        solarGold.copy(alpha = 0.85f * alphaScale),
                        electricCyan.copy(alpha = 0.95f * alphaScale)
                    ),
                    center = heroCenter
                )

                val eclipseCoreBrush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(
                            Color(0xFF010207),
                            Color(0xFF030712),
                            Color(0xFF07152D).copy(alpha = 0.92f)
                        )
                    } else {
                        listOf(
                            Color(0xFFFFFFFF),
                            Color(0xFFE0F2FE).copy(alpha = 0.92f)
                        )
                    },
                    center = heroCenter,
                    radius = baseCoronaRadius * 0.96f
                )

                val baseLogoSize = baseCoronaRadius * 1.15f
                val logoInnerGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        electricCyan.copy(alpha = 0.14f * alphaScale),
                        Color.Transparent
                    ),
                    center = heroCenter,
                    radius = baseLogoSize * 0.65f
                )
                val logoBrush = Brush.linearGradient(
                    colors = listOf(logoSecondaryTint, logoPrimaryTint),
                    start = Offset(heroCenter.x - baseLogoSize * 0.5f, heroCenter.y - baseLogoSize * 0.5f),
                    end = Offset(heroCenter.x + baseLogoSize * 0.5f, heroCenter.y + baseLogoSize * 0.5f)
                )

                val bottomVignetteBrush = if (isDark) {
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.56f to Color.Transparent,
                        0.82f to Color(0x9902040A),
                        1.0f to Color(0xEE010206)
                    )
                } else {
                    null
                }

                onDrawBehind {
                    val t = timeSecondsState.floatValue
                    val effectsEnabled = effectsReady
                    val effectFade = if (effectsEnabled) (t / 0.35f).coerceIn(0f, 1f) else 0f

                    // 1. High-Contrast Deep Atmospheric Backdrop
                    drawRect(brush = deepBackdropBrush)

                    if (effectsEnabled && effectFade > 0.01f) {
                        // 2. Wide Chromatic Horizon Nebula Wash (Off-center high-dynamic-range lighting)
                        val haloLeft = Offset(
                            w * (0.18f + 0.08f * cos(t * 0.25f)),
                            h * (0.24f + 0.06f * sin(t * 0.20f))
                        )
                        val haloRight = Offset(
                            w * (0.84f + 0.07f * sin(t * 0.22f)),
                            h * (0.42f + 0.07f * cos(t * 0.18f))
                        )

                        translate(left = haloLeft.x, top = haloLeft.y) {
                            drawCircle(
                                brush = haloLeftBrush,
                                radius = haloLeftRadius,
                                center = Offset.Zero,
                                alpha = effectFade
                            )
                        }
                        translate(left = haloRight.x, top = haloRight.y) {
                            drawCircle(
                                brush = haloRightBrush,
                                radius = haloRightRadius,
                                center = Offset.Zero,
                                alpha = effectFade
                            )
                        }

                        // 3. 3D Perspective Warp-Streak Starfield radiating from the singularity
                        warpStars.forEach { star ->
                            val rawZ = (star.zSeed - t * star.zSpeed) % 1f
                            val z = if (rawZ <= 0.06f) rawZ + 0.94f else rawZ
                            val zPrev = (z + 0.055f).coerceAtMost(1.0f)

                            val scaleNow = 0.42f / z
                            val scalePrev = 0.42f / zPrev

                            val sx = heroCenter.x + star.dirX * (w * 0.55f) * scaleNow
                            val sy = heroCenter.y + star.dirY * (h * 0.48f) * scaleNow
                            val tx = heroCenter.x + star.dirX * (w * 0.55f) * scalePrev
                            val ty = heroCenter.y + star.dirY * (h * 0.48f) * scalePrev

                            val fadeIn = ((1f - z) * 1.6f).coerceIn(0f, 1f)
                            val fadeNear = (z * 5.5f).coerceIn(0f, 1f)
                            val twinkle = 0.55f + 0.45f * sin(t * 2.2f + star.phase)
                            val alpha = fadeIn * fadeNear * twinkle * alphaScale * effectFade

                            if (sx in -60f..(w + 60f) && sy in -60f..(h + 60f)) {
                                val streakColor = when (star.colorGroup) {
                                    0 -> iceWhite
                                    1 -> electricCyan
                                    2 -> indigoPulse
                                    else -> plasmaMagenta
                                }
                                val strokeW = (star.sizeDp * (0.4f + scaleNow * 0.35f)).coerceAtMost(3.2f).dp.toPx()

                                drawLine(
                                    color = streakColor.copy(alpha = alpha * 0.52f),
                                    start = Offset(tx, ty),
                                    end = Offset(sx, sy),
                                    strokeWidth = strokeW,
                                    cap = StrokeCap.Round
                                )

                                drawCircle(
                                    color = iceWhite.copy(alpha = alpha * 0.90f),
                                    radius = strokeW * 0.65f,
                                    center = Offset(sx, sy)
                                )
                            }
                        }

                        // 4. 3D Tilted Gyroscopic Orbital Planes + Riding Energy Satellites
                        gyroPlanes.forEachIndexed { idx, plane ->
                            val rx = minDim * plane.radiusFraction
                            val flatness = plane.flatnessBase + plane.flatnessAmp * sin(t * 0.35f + plane.phase)
                            val ry = rx * flatness
                            val rotDeg = (plane.baseAngleDeg + t * plane.precessionSpeed) % 360f
                            val topLeft = Offset(heroCenter.x - rx, heroCenter.y - ry)
                            val ovalSize = Size(rx * 2f, ry * 2f)

                            val parity = idx % 2
                            val primaryColor = if (parity == 0) electricCyan else plasmaMagenta

                            rotate(degrees = rotDeg, pivot = heroCenter) {
                                drawOval(
                                    brush = gyroGlowBrushes[parity],
                                    topLeft = topLeft,
                                    size = ovalSize,
                                    alpha = effectFade,
                                    style = gyroGlowStroke
                                )

                                drawOval(
                                    brush = gyroCoreBrushes[parity],
                                    topLeft = topLeft,
                                    size = ovalSize,
                                    alpha = effectFade,
                                    style = gyroCoreStroke
                                )

                                val theta = t * plane.nodeSpeed + plane.phase
                                val nodeCenter = Offset(
                                    x = heroCenter.x + cos(theta) * rx,
                                    y = heroCenter.y + sin(theta) * ry
                                )
                                val nodeR = 3.2.dp.toPx()
                                drawCircle(
                                    color = primaryColor.copy(alpha = 0.24f * alphaScale * effectFade),
                                    radius = nodeR * 3.4f,
                                    center = nodeCenter
                                )
                                drawCircle(
                                    color = iceWhite.copy(alpha = 0.95f * effectFade),
                                    radius = nodeR * 0.85f,
                                    center = nodeCenter
                                )
                            }
                        }
                    }

                    // 5. High-Range Solar / Neural Eclipse Corona at Singularity Center
                    val coronaRadius = minDim * (0.175f + 0.012f * sin(t * 1.4f))

                    // Deep HDR outer flare halo
                    drawCircle(
                        brush = coronaOuterHaloBrush,
                        radius = coronaRadius * 2.5f,
                        center = heroCenter
                    )

                    if (effectsEnabled && effectFade > 0.01f) {
                        // Rotating chromatic plasma rim
                        rotate(degrees = (t * 14f) % 360f, pivot = heroCenter) {
                            drawCircle(
                                brush = coronaGlowBrush,
                                radius = coronaRadius,
                                center = heroCenter,
                                alpha = effectFade,
                                style = coronaGlowStroke
                            )

                            drawCircle(
                                brush = coronaCoreBrush,
                                radius = coronaRadius,
                                center = heroCenter,
                                alpha = effectFade,
                                style = coronaCoreStroke
                            )
                        }
                    }

                    // High-contrast dark eclipse core (or soft pearl core in light mode) for dramatic HDR depth
                    drawCircle(
                        brush = eclipseCoreBrush,
                        radius = coronaRadius * 0.94f,
                        center = heroCenter
                    )
                    drawCircle(
                        color = electricCyan.copy(alpha = 0.30f * alphaScale),
                        radius = coronaRadius * 0.92f,
                        center = heroCenter,
                        style = innerRimStroke
                    )

                    // Ask Me emblem centered inside the eclipse black circle
                    val logoSize = coronaRadius * 1.15f
                    val logoLeft = heroCenter.x - logoSize * 0.5f
                    val logoTop = heroCenter.y - logoSize * 0.5f
                    fun lx(v: Float) = logoLeft + (v / 24f) * logoSize
                    fun ly(v: Float) = logoTop + (v / 24f) * logoSize

                    logoLeftPath.reset()
                    logoLeftPath.moveTo(lx(8.88f), ly(5.77f))
                    logoLeftPath.lineTo(lx(16.18f), ly(18.23f))
                    logoLeftPath.lineTo(lx(14.38f), ly(18.23f))
                    logoLeftPath.lineTo(lx(8.88f), ly(8.64f))
                    logoLeftPath.lineTo(lx(3.39f), ly(18.23f))
                    logoLeftPath.lineTo(lx(1.5f), ly(18.23f))
                    logoLeftPath.close()

                    logoRightPath.reset()
                    logoRightPath.moveTo(lx(15.16f), ly(5.77f))
                    logoRightPath.lineTo(lx(22.5f), ly(18.23f))
                    logoRightPath.lineTo(lx(20.65f), ly(18.23f))
                    logoRightPath.lineTo(lx(15.16f), ly(8.64f))
                    logoRightPath.lineTo(lx(9.66f), ly(18.23f))
                    logoRightPath.lineTo(lx(7.82f), ly(18.23f))
                    logoRightPath.close()

                    drawCircle(
                        brush = logoInnerGlowBrush,
                        radius = logoSize * 0.65f,
                        center = heroCenter
                    )
                    drawPath(path = logoLeftPath, brush = logoBrush)
                    drawPath(path = logoRightPath, brush = logoBrush)

                    if (effectsEnabled && effectFade > 0.01f) {
                        // 6. Floating Translucent Geometric Prism Shards
                        prismFacets.forEachIndexed { idx, facet ->
                            val orbitA = facet.angleOffset + t * facet.orbitSpeed
                            val fx = heroCenter.x + cos(orbitA) * (minDim * facet.orbitRadiusFrac)
                            val fy = heroCenter.y + sin(orbitA) * (minDim * facet.orbitRadiusFrac * 0.78f)
                            val s = facet.sizeDp.dp.toPx()
                            val shardCenter = Offset(fx, fy)
                            val shardColor = when (facet.colorIdx) {
                                0 -> electricCyan
                                1 -> plasmaMagenta
                                else -> indigoPulse
                            }
                            val shimmer = (0.45f + 0.55f * sin(t * 1.4f + idx)).coerceIn(0f, 1f) * alphaScale * effectFade

                            prismPath.reset()
                            prismPath.moveTo(fx, fy - s)
                            prismPath.lineTo(fx + s * 0.72f, fy)
                            prismPath.lineTo(fx, fy + s)
                            prismPath.lineTo(fx - s * 0.72f, fy)
                            prismPath.close()

                            rotate(degrees = (t * facet.spinSpeed + idx * 35f) % 360f, pivot = shardCenter) {
                                drawPath(
                                    path = prismPath,
                                    color = shardColor.copy(alpha = 0.08f * shimmer)
                                )
                                drawPath(
                                    path = prismPath,
                                    color = shardColor.copy(alpha = 0.48f * shimmer),
                                    style = prismEdgeStroke
                                )
                            }
                        }
                    }

                    // 7. Bottom & Outer Cinematic Vignette so bottom branding stays razor-legible
                    if (bottomVignetteBrush != null) {
                        drawRect(brush = bottomVignetteBrush)
                    }
                }
            }
    )
}
