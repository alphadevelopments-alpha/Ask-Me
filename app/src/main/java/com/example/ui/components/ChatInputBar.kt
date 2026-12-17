package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.MediaAttachmentHelper
import com.example.data.local.ChatAttachment
import com.example.ui.theme.LocalAskMeColors
import com.example.voice.VoiceCaptureMode
import com.example.voice.VoiceUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatInputBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    pendingAttachments: List<ChatAttachment>,
    isAttachingMedia: Boolean,
    isStreaming: Boolean,
    voiceState: VoiceUiState,
    onSendClick: () -> Unit,
    onStopClick: () -> Unit,
    onMicClick: () -> Unit,
    onStopVoiceCapture: (Boolean) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onPickPhotos: () -> Unit,
    onOpenCamera: () -> Unit,
    onPickVideos: () -> Unit,
    modifier: Modifier = Modifier
) {
    val askMeColors = LocalAskMeColors.current
    val haptic = LocalHapticFeedback.current
    var showAttachSheet by remember { mutableStateOf(false) }

    val canSend = !isStreaming &&
        !isAttachingMedia &&
        !voiceState.isCapturing &&
        (inputText.isNotBlank() || pendingAttachments.isNotEmpty())

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = askMeColors.elevatedSurface,
            border = BorderStroke(1.dp, askMeColors.subtleBorder),
            tonalElevation = 2.dp,
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                // Live Voice Capture Indicator Bar
                AnimatedVisibility(
                    visible = voiceState.isCapturing,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    VoiceCaptureBanner(
                        voiceState = voiceState,
                        onCancel = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onStopVoiceCapture(true)
                        },
                        onConfirm = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStopVoiceCapture(false)
                        }
                    )
                }

                // Pending Attachment Previews
                AnimatedVisibility(
                    visible = pendingAttachments.isNotEmpty() || isAttachingMedia,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(pendingAttachments, key = { it.id }) { attachment ->
                            PendingAttachmentPreview(
                                attachment = attachment,
                                onRemove = { onRemoveAttachment(attachment.id) }
                            )
                        }
                        if (isAttachingMedia) {
                            item {
                                Surface(
                                    modifier = Modifier.size(72.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.dp,
                                            color = askMeColors.accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // "+" Attachment Button
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAttachSheet = true
                        },
                        enabled = !isStreaming,
                        modifier = Modifier.testTag("attach_media_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Attach photo, camera, or video",
                            tint = if (isStreaming) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }

                    // Multi-line Text Field
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "Ask Me anything...",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = onInputChange,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(askMeColors.accent),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences
                            ),
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_input_field")
                        )
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    // Voice Microphone Button
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onMicClick()
                        },
                        enabled = !isStreaming,
                        modifier = Modifier.testTag("voice_mic_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (voiceState.isCapturing) {
                                        askMeColors.accentContainer
                                    } else {
                                        Color.Transparent
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (voiceState.isCapturing) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                contentDescription = if (voiceState.isCapturing) "Stop voice input" else "Voice input",
                                tint = when {
                                    isStreaming -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    voiceState.isCapturing -> askMeColors.accent
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    // Dynamic Send / Stop Button
                    AnimatedContent(
                        targetState = isStreaming,
                        label = "send_stop_button"
                    ) { streaming ->
                        if (streaming) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStopClick()
                                },
                                modifier = Modifier.testTag("stop_generating_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = "Stop generating",
                                        tint = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    if (canSend) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSendClick()
                                    }
                                },
                                enabled = canSend,
                                modifier = Modifier.testTag("send_message_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (canSend) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send message",
                                        tint = if (canSend) {
                                            MaterialTheme.colorScheme.surface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Add media to analyze",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Ask Me analyzes photos and videos and responds with text and code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AttachmentOptionTile(
                        title = "Photos",
                        icon = Icons.Rounded.PhotoLibrary,
                        onClick = {
                            showAttachSheet = false
                            onPickPhotos()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_photos_option")
                    )
                    AttachmentOptionTile(
                        title = "Camera",
                        icon = Icons.Rounded.CameraAlt,
                        onClick = {
                            showAttachSheet = false
                            onOpenCamera()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_camera_option")
                    )
                    AttachmentOptionTile(
                        title = "Videos",
                        icon = Icons.Rounded.VideoLibrary,
                        onClick = {
                            showAttachSheet = false
                            onPickVideos()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_videos_option")
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AttachmentOptionTile(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val askMeColors = LocalAskMeColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, askMeColors.subtleBorder),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Column(
            modifier = Modifier.padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = askMeColors.accent,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PendingAttachmentPreview(
    attachment: ChatAttachment,
    onRemove: () -> Unit
) {
    val askMeColors = LocalAskMeColors.current
    Box(modifier = Modifier.size(76.dp)) {
        Surface(
            modifier = Modifier
                .size(72.dp)
                .align(Alignment.BottomStart),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, askMeColors.subtleBorder),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (attachment.isAudio) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(askMeColors.accentContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Pending voice note",
                            tint = askMeColors.accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                } else if (!attachment.isVideo) {
                    AsyncImage(
                        model = File(attachment.localPath),
                        contentDescription = "Pending photo attachment",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF111827)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = "Pending video attachment",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                if ((attachment.isVideo || attachment.isAudio) && attachment.durationMs != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = MediaAttachmentHelper.formatDuration(attachment.durationMs),
                            style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }

        // Remove badge with accessible 48dp touch area via IconButton
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .testTag("remove_attachment_button")
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove attachment",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceCaptureBanner(
    voiceState: VoiceUiState,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val askMeColors = LocalAskMeColors.current
    val level = voiceState.audioLevel.coerceIn(0.08f, 1f)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = askMeColors.accentContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, askMeColors.accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Animated 5-bar voice level indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(22.dp)
            ) {
                val multipliers = listOf(0.45f, 0.85f, 1f, 0.75f, 0.5f)
                multipliers.forEachIndexed { idx, mult ->
                    val targetHeight by animateDpAsState(
                        targetValue = (6f + 16f * level * mult).dp,
                        animationSpec = tween(durationMillis = 90 + idx * 15),
                        label = "voice_bar_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(targetHeight)
                            .clip(RoundedCornerShape(2.dp))
                            .background(askMeColors.accent)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (voiceState.captureMode == VoiceCaptureMode.AUDIO_CLIP) {
                        "Recording voice message..."
                    } else {
                        "Listening..."
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = askMeColors.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                if (voiceState.liveTranscript.isNotBlank()) {
                    Text(
                        text = voiceState.liveTranscript,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_voice_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel voice input",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_voice_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Finish voice input",
                    tint = askMeColors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

