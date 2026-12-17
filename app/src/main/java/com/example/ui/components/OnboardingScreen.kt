package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAskMeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private data class QuestionTopic(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val tintColor: Color
)

@Composable
fun OnboardingScreen(
    onFinishOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val askMeColors = LocalAskMeColors.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val timeSecondsState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        delay(180L)
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                timeSecondsState.floatValue = (frameNanos - startNanos) / 1_000_000_000f
            }
            delay(18L)
        }
    }

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch {
            pagerState.animateScrollToPage(pagerState.currentPage - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("onboarding_pager")
            ) { page ->
                when (page) {
                    0 -> OnboardingQuestionsPage(
                        timeSeconds = { timeSecondsState.floatValue }
                    )
                    1 -> OnboardingMediaPage(
                        timeSeconds = { timeSecondsState.floatValue }
                    )
                    else -> OnboardingWelcomePage(
                        timeSeconds = { timeSecondsState.floatValue },
                        onStartClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onFinishOnboarding()
                        }
                    )
                }
            }

            // Bottom manual-swipe indicator & hint
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 6.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { index ->
                        val isSelected = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (isSelected) 26.dp else 8.dp,
                            animationSpec = tween(220),
                            label = "indicator_width_$index"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                askMeColors.accent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f)
                            },
                            animationSpec = tween(220),
                            label = "indicator_color_$index"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                if (pagerState.currentPage < 2) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Swipe to continue",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = askMeColors.accent.copy(alpha = 0.85f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun OnboardingQuestionsPage(
    timeSeconds: () -> Float
) {
    val askMeColors = LocalAskMeColors.current
    val isDark = askMeColors.isDark

    val topics = remember(isDark, askMeColors.accent) {
        listOf(
            QuestionTopic(
                icon = Icons.Rounded.Calculate,
                title = "Math & Science",
                description = "Step-by-step equations, proofs, and clear explanations",
                tintColor = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
            ),
            QuestionTopic(
                icon = Icons.Rounded.Code,
                title = "Coding & Tech",
                description = "Multi-language syntax-highlighted code and debugging",
                tintColor = if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
            ),
            QuestionTopic(
                icon = Icons.Rounded.AutoAwesome,
                title = "Prompt Engineering",
                description = "Craft, refine, and structure stronger AI prompts",
                tintColor = if (isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
            ),
            QuestionTopic(
                icon = Icons.Rounded.Schedule,
                title = "Live Time & Location",
                description = "Real-time clock and place-aware local answers",
                tintColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
            ),
            QuestionTopic(
                icon = Icons.Rounded.Lightbulb,
                title = "General Knowledge",
                description = "Everyday questions, writing help, and fast summaries",
                tintColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
            )
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            QuestionsConstellationVisual(
                timeSeconds = timeSeconds,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Ask Every Kind of Question",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Get direct, concise answers across math, code, prompts, live context, and everyday knowledge.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                topics.forEach { topic ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.48f else 0.65f),
                        border = BorderStroke(1.dp, askMeColors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(topic.tintColor.copy(alpha = 0.16f), RoundedCornerShape(11.dp))
                                    .border(1.dp, topic.tintColor.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = topic.icon,
                                    contentDescription = null,
                                    tint = topic.tintColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = topic.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = topic.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingMediaPage(
    timeSeconds: () -> Float
) {
    val askMeColors = LocalAskMeColors.current
    val isDark = askMeColors.isDark
    val supportedTint = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    val infoTint = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MediaScannerVisual(
                timeSeconds = timeSeconds,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                shape = CircleShape,
                color = askMeColors.accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, askMeColors.accent.copy(alpha = 0.35f))
            ) {
                Text(
                    text = "VISUAL UNDERSTANDING",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = askMeColors.accent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Analyze Photos & Videos",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Upload images or video clips to get clear information and answers about what is inside.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = supportedTint.copy(alpha = if (isDark) 0.11f else 0.08f),
                border = BorderStroke(1.dp, supportedTint.copy(alpha = 0.38f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(supportedTint.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = supportedTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Upload & Analyze Media",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Supported",
                                tint = supportedTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Attach photos or videos from your device to read text, inspect problems, identify objects, and summarize scenes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = infoTint.copy(alpha = if (isDark) 0.10f else 0.08f),
                border = BorderStroke(1.dp, infoTint.copy(alpha = 0.38f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(infoTint.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = infoTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No Photo or Video Generation",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Ask Me analyzes your uploaded photos and videos and replies with text and code only — it cannot generate new photos or videos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingWelcomePage(
    timeSeconds: () -> Float,
    onStartClick: () -> Unit
) {
    val askMeColors = LocalAskMeColors.current
    val isDark = askMeColors.isDark

    Box(modifier = Modifier.fillMaxSize()) {
        // Matching full-page ambient visuals
        WelcomeAuroraVisual(
            timeSeconds = timeSeconds,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top: Welcome header
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = CircleShape,
                color = askMeColors.accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, askMeColors.accent.copy(alpha = 0.35f))
            ) {
                Text(
                    text = "YOU'RE ALL SET",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = askMeColors.accent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Welcome",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            // Centre: Logo, Title, Caption
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .background(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        askMeColors.accentContainer.copy(alpha = 0.95f),
                                        askMeColors.accent.copy(alpha = 0.22f)
                                    )
                                ),
                                shape = CircleShape
                            )
                            .border(
                                width = 1.5.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isDark) 0.48f else 0.75f),
                                        askMeColors.accent.copy(alpha = 0.7f),
                                        Color(0xFF6366F1).copy(alpha = 0.45f)
                                    )
                                ),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AskMeLogo(
                            contentDescription = "Ask Me logo",
                            modifier = Modifier.size(58.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "Ask Me",
                        style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "anything",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium),
                        color = askMeColors.accent,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Bottom: "Click Start to ask questions" + Start button
            Text(
                text = "Click Start to ask questions",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onStartClick,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = askMeColors.accent,
                    contentColor = if (isDark) Color(0xFF04121E) else Color.White
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("onboarding_start_button")
            ) {
                Text(
                    text = "Start",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun QuestionsConstellationVisual(
    timeSeconds: () -> Float,
    modifier: Modifier = Modifier
) {
    val askMeColors = LocalAskMeColors.current
    val isDark = askMeColors.isDark
    val density = LocalDensity.current

    val cyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val indigo = if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
    val magenta = if (isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
    val emerald = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    val amber = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)

    val ringStroke = remember(density) { with(density) { Stroke(width = 1.4.dp.toPx()) } }
    val arcStroke = remember(density) { with(density) { Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round) } }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = if (isDark) {
                        listOf(Color(0xFF071124), Color(0xFF0B162D), Color(0xFF060D1D))
                    } else {
                        listOf(Color(0xFFE0F2FE), Color(0xFFEDE9FE), Color(0xFFF0FDF4))
                    }
                )
            )
            .border(1.dp, askMeColors.subtleBorder, RoundedCornerShape(24.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w * 0.5f, h * 0.5f)
            val t = timeSeconds()
            val alphaScale = if (isDark) 1f else 0.78f

            // Ambient radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cyan.copy(alpha = 0.26f * alphaScale),
                        indigo.copy(alpha = 0.12f * alphaScale),
                        Color.Transparent
                    ),
                    center = center,
                    radius = h * 0.85f
                ),
                radius = h * 0.85f,
                center = center
            )

            // Concentric orbital rings
            drawCircle(
                color = cyan.copy(alpha = 0.25f * alphaScale),
                radius = h * 0.28f,
                center = center,
                style = ringStroke
            )
            drawCircle(
                color = indigo.copy(alpha = 0.22f * alphaScale),
                radius = h * 0.43f,
                center = center,
                style = ringStroke
            )

            // 5 Category satellite nodes orbiting gently
            val nodeColors = listOf(cyan, indigo, magenta, emerald, amber)
            val baseAngles = listOf(-0.4f, 0.85f, 2.05f, 3.35f, 4.6f)
            nodeColors.forEachIndexed { idx, col ->
                val angle = baseAngles[idx] + t * (if (idx % 2 == 0) 0.22f else -0.18f)
                val rx = w * (0.28f + (idx % 2) * 0.11f)
                val ry = h * (0.28f + ((idx + 1) % 2) * 0.09f)
                val nodePos = Offset(
                    x = center.x + cos(angle) * rx,
                    y = center.y + sin(angle) * ry
                )

                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(cyan.copy(alpha = 0.12f * alphaScale), col.copy(alpha = 0.48f * alphaScale)),
                        start = center,
                        end = nodePos
                    ),
                    start = center,
                    end = nodePos,
                    strokeWidth = 1.6.dp.toPx()
                )

                val nodeRadius = (7f + 1.5f * sin(t * 2f + idx)).dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(col.copy(alpha = 0.50f * alphaScale), Color.Transparent),
                        center = nodePos,
                        radius = nodeRadius * 2.2f
                    ),
                    radius = nodeRadius * 2.2f,
                    center = nodePos
                )
                drawCircle(
                    color = col.copy(alpha = 0.92f),
                    radius = nodeRadius * 0.65f,
                    center = nodePos
                )
            }

            // Rotating arc around center hub
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(cyan, magenta, indigo, cyan),
                    center = center
                ),
                startAngle = (t * 42f) % 360f,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = Offset(center.x - h * 0.19f, center.y - h * 0.19f),
                size = Size(h * 0.38f, h * 0.38f),
                style = arcStroke
            )
        }

        // Center emblem
        Box(
            modifier = Modifier
                .size(52.dp)
                .align(Alignment.Center)
                .background(
                    color = if (isDark) Color(0xFF0A162C) else Color.White,
                    shape = CircleShape
                )
                .border(1.5.dp, cyan.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            AskMeLogo(
                contentDescription = null,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun MediaScannerVisual(
    timeSeconds: () -> Float,
    modifier: Modifier = Modifier
) {
    val askMeColors = LocalAskMeColors.current
    val isDark = askMeColors.isDark
    val density = LocalDensity.current

    val cyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val emerald = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    val indigo = if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)

    val cardStroke = remember(density) { with(density) { Stroke(width = 1.5.dp.toPx()) } }
    val bracketStroke = remember(density) { with(density) { Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round) } }
    val mountainPath = remember { Path() }
    val playPath = remember { Path() }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = if (isDark) {
                        listOf(Color(0xFF061320), Color(0xFF091B2E), Color(0xFF070E1D))
                    } else {
                        listOf(Color(0xFFE0F2FE), Color(0xFFECFDF5), Color(0xFFEFF6FF))
                    }
                )
            )
            .border(1.dp, askMeColors.subtleBorder, RoundedCornerShape(24.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val t = timeSeconds()
            val alphaScale = if (isDark) 1f else 0.85f

            val cardW = (w * 0.30f).coerceAtMost(132.dp.toPx())
            val cardH = cardW * 0.78f
            val cardY = h * 0.18f
            val gap = 16.dp.toPx()
            val photoX = w * 0.5f - cardW - gap * 0.5f
            val videoX = w * 0.5f + gap * 0.5f

            // Photo frame
            drawRoundRect(
                color = if (isDark) Color(0xFF0F223D) else Color.White,
                topLeft = Offset(photoX, cardY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx())
            )
            drawRoundRect(
                color = cyan.copy(alpha = 0.5f * alphaScale),
                topLeft = Offset(photoX, cardY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = cardStroke
            )
            // Mountain + Sun inside photo frame
            drawCircle(
                color = Color(0xFFFBBF24).copy(alpha = 0.85f),
                radius = cardH * 0.11f,
                center = Offset(photoX + cardW * 0.72f, cardY + cardH * 0.28f)
            )
            mountainPath.reset()
            mountainPath.moveTo(photoX + cardW * 0.14f, cardY + cardH * 0.80f)
            mountainPath.lineTo(photoX + cardW * 0.42f, cardY + cardH * 0.40f)
            mountainPath.lineTo(photoX + cardW * 0.60f, cardY + cardH * 0.62f)
            mountainPath.lineTo(photoX + cardW * 0.74f, cardY + cardH * 0.48f)
            mountainPath.lineTo(photoX + cardW * 0.88f, cardY + cardH * 0.80f)
            mountainPath.close()
            drawPath(path = mountainPath, color = cyan.copy(alpha = 0.55f))

            // Video frame
            drawRoundRect(
                color = if (isDark) Color(0xFF131D3B) else Color.White,
                topLeft = Offset(videoX, cardY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx())
            )
            drawRoundRect(
                color = indigo.copy(alpha = 0.55f * alphaScale),
                topLeft = Offset(videoX, cardY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = cardStroke
            )
            // Play circle & triangle inside video frame
            val playCenter = Offset(videoX + cardW * 0.5f, cardY + cardH * 0.5f)
            drawCircle(
                color = emerald.copy(alpha = 0.24f),
                radius = cardH * 0.24f,
                center = playCenter
            )
            playPath.reset()
            val pr = cardH * 0.13f
            playPath.moveTo(playCenter.x - pr * 0.45f, playCenter.y - pr * 0.85f)
            playPath.lineTo(playCenter.x + pr * 0.95f, playCenter.y)
            playPath.lineTo(playCenter.x - pr * 0.45f, playCenter.y + pr * 0.85f)
            playPath.close()
            drawPath(path = playPath, color = emerald.copy(alpha = 0.92f))

            // Animated horizontal AI scanline across the photo + video frames
            val scanFraction = 0.5f + 0.5f * sin(t * 2.1f)
            val scanY = cardY + cardH * scanFraction
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, cyan, emerald, Color.Transparent),
                    startX = photoX - 12.dp.toPx(),
                    endX = videoX + cardW + 12.dp.toPx()
                ),
                start = Offset(photoX - 10.dp.toPx(), scanY),
                end = Offset(videoX + cardW + 10.dp.toPx(), scanY),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Corner scanner brackets around both frames
            val bx1 = photoX - 10.dp.toPx()
            val bx2 = videoX + cardW + 10.dp.toPx()
            val by1 = cardY - 8.dp.toPx()
            val by2 = cardY + cardH + 8.dp.toPx()
            val cornerLen = 12.dp.toPx()
            // Top-left
            drawLine(cyan, Offset(bx1, by1 + cornerLen), Offset(bx1, by1), bracketStroke.width, StrokeCap.Round)
            drawLine(cyan, Offset(bx1, by1), Offset(bx1 + cornerLen, by1), bracketStroke.width, StrokeCap.Round)
            // Top-right
            drawLine(cyan, Offset(bx2 - cornerLen, by1), Offset(bx2, by1), bracketStroke.width, StrokeCap.Round)
            drawLine(cyan, Offset(bx2, by1), Offset(bx2, by1 + cornerLen), bracketStroke.width, StrokeCap.Round)
            // Bottom-left
            drawLine(emerald, Offset(bx1, by2 - cornerLen), Offset(bx1, by2), bracketStroke.width, StrokeCap.Round)
            drawLine(emerald, Offset(bx1, by2), Offset(bx1 + cornerLen, by2), bracketStroke.width, StrokeCap.Round)
            // Bottom-right
            drawLine(emerald, Offset(bx2 - cornerLen, by2), Offset(bx2, by2), bracketStroke.width, StrokeCap.Round)
            drawLine(emerald, Offset(bx2, by2), Offset(bx2, by2 - cornerLen), bracketStroke.width, StrokeCap.Round)

            // Extracted text-output bars below the scanner
            val outY = by2 + 20.dp.toPx()
            val outW = cardW * 1.45f
            val outX = w * 0.5f - outW * 0.5f
            val barH = 6.dp.toPx()
            drawRoundRect(
                color = cyan.copy(alpha = 0.42f * alphaScale),
                topLeft = Offset(outX, outY),
                size = Size(outW, barH),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawRoundRect(
                color = indigo.copy(alpha = 0.35f * alphaScale),
                topLeft = Offset(outX, outY + 12.dp.toPx()),
                size = Size(outW * 0.72f, barH),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
        }
    }
}

@Composable
private fun WelcomeAuroraVisual(
    timeSeconds: () -> Float,
    modifier: Modifier = Modifier
) {
    val askMeColors = LocalAskMeColors.current
    val isDark = askMeColors.isDark
    val density = LocalDensity.current

    val cyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val indigo = if (isDark) Color(0xFF6366F1) else Color(0xFF4F46E5)
    val magenta = if (isDark) Color(0xFFEC4899) else Color(0xFFDB2777)

    val ribbonStroke = remember(density) { with(density) { Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round) } }
    val ringStroke = remember(density) { with(density) { Stroke(width = 1.1.dp.toPx()) } }
    val wavePath = remember { Path() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val minDim = size.minDimension
        val center = Offset(w * 0.5f, h * 0.48f)
        val t = timeSeconds()
        val alphaScale = if (isDark) 1f else 0.55f

        // Center atmospheric glow behind emblem
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    cyan.copy(alpha = 0.22f * alphaScale),
                    indigo.copy(alpha = 0.14f * alphaScale),
                    magenta.copy(alpha = 0.06f * alphaScale),
                    Color.Transparent
                ),
                center = center,
                radius = minDim * 0.68f
            ),
            radius = minDim * 0.68f,
            center = center
        )

        // Pulsing orbital halos
        listOf(0.24f, 0.35f, 0.46f).forEachIndexed { idx, frac ->
            val pulse = 1f + 0.03f * sin(t * 1.4f + idx)
            drawCircle(
                color = (if (idx % 2 == 0) cyan else indigo).copy(alpha = (0.28f - idx * 0.06f) * alphaScale),
                radius = minDim * frac * pulse,
                center = center,
                style = ringStroke
            )
        }

        // Smooth aurora waves across top & bottom
        val waveCenters = listOf(h * 0.22f, h * 0.74f)
        waveCenters.forEachIndexed { idx, baseY ->
            wavePath.reset()
            val steps = 36
            for (i in 0..steps) {
                val frac = i / steps.toFloat()
                val x = frac * w
                val y = baseY +
                    sin(frac * 6.2f + t * 0.65f + idx * 1.8f) * (h * 0.025f) +
                    cos(frac * 3.4f - t * 0.4f) * (h * 0.014f)
                if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            drawPath(
                path = wavePath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        (if (idx == 0) cyan else magenta).copy(alpha = 0.32f * alphaScale),
                        indigo.copy(alpha = 0.28f * alphaScale),
                        Color.Transparent
                    )
                ),
                style = ribbonStroke
            )
        }

        // Drifting starlight particles
        for (i in 0 until 16) {
            val angle = i * 2.39996f + t * 0.08f
            val dist = minDim * (0.18f + (i % 5) * 0.09f)
            val px = center.x + cos(angle) * dist
            val py = center.y + sin(angle * 1.15f) * dist * 1.15f
            val twinkle = 0.4f + 0.6f * sin(t * 1.9f + i)
            drawCircle(
                color = (if (i % 3 == 0) magenta else cyan).copy(alpha = 0.55f * twinkle * alphaScale),
                radius = (1.6f + (i % 3) * 0.8f).dp.toPx(),
                center = Offset(px, py)
            )
        }
    }
}
