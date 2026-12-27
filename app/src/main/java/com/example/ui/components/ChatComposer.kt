package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.EncodedFile
import com.example.data.EncodedImage
import com.example.data.MediaCodecHelper
import com.example.data.formatFileSize
import com.example.model.ChatMessage
import com.example.model.MessageType
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalChatFontScale
import com.example.ui.theme.LocalHapticsEnabled
import com.example.ui.viewmodel.RecordingUi

@Composable
fun ChatComposerBar(
    text: String,
    editingMessage: ChatMessage?,
    replyingToMessage: ChatMessage?,
    pendingImage: EncodedImage?,
    pendingFile: EncodedFile? = null,
    isPreparingMedia: Boolean,
    isSending: Boolean,
    recording: RecordingUi,
    onTextChanged: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFile: () -> Unit = {},
    onCreatePoll: () -> Unit = {},
    onMarkupPendingImage: (Bitmap) -> Unit,
    onClearPendingImage: () -> Unit,
    onClearPendingFile: () -> Unit = {},
    onCancelEditing: () -> Unit,
    onCancelReplying: () -> Unit,
    onSend: () -> Unit,
    onStartRecording: () -> Unit,
    onTogglePauseRecording: () -> Unit,
    onToggleLockRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onSendRecording: () -> Unit,
    modifier: Modifier = Modifier,
    applyNavigationBarPadding: Boolean = true
) {
    val strings = LocalAppStrings.current
    val fontScale = LocalChatFontScale.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current
    var showAttachMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { if (applyNavigationBarPadding) it.navigationBarsPadding() else it }
            .imePadding(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Reply banner
            AnimatedVisibility(visible = replyingToMessage != null && editingMessage == null) {
                replyingToMessage?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.replyingTo} ${msg.senderName}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = when {
                                    msg.text.isNotBlank() -> msg.text
                                    msg.parsedType == MessageType.IMAGE -> strings.filterPhotos
                                    msg.parsedType == MessageType.FILE -> msg.fileName ?: strings.filterFiles
                                    msg.parsedType == MessageType.POLL -> strings.filterPolls
                                    else -> strings.filterVoice
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onCancelReplying,
                            modifier = Modifier.testTag("cancel_reply_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.cancel,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // Editing banner
            AnimatedVisibility(visible = editingMessage != null) {
                editingMessage?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f))
                            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.editingMessage,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = msg.text.ifBlank {
                                    if (msg.parsedType == MessageType.FILE) msg.fileName ?: "Document caption"
                                    else "Photo caption"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onCancelEditing,
                            modifier = Modifier.testTag("cancel_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.cancel,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Attached media (photo or file) preview strip
            AnimatedVisibility(visible = pendingImage != null || pendingFile != null || isPreparingMedia) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isPreparingMedia) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Preparing attachment…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else if (pendingImage != null) {
                        val previewBitmap = remember(pendingImage.base64) {
                            MediaCodecHelper.decodeImage(
                                "pending_preview_${pendingImage.base64.hashCode()}",
                                pendingImage.base64
                            )
                        }
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = strings.photoAttached,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.photoAttached,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = strings.photoCaptionHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (previewBitmap != null) {
                            FilledTonalButton(
                                onClick = { onMarkupPendingImage(previewBitmap) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("markup_photo_button")
                            ) {
                                Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = strings.markupPhoto,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onClearPendingImage,
                            modifier = Modifier.testTag("clear_pending_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.clear,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    } else if (pendingFile != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pendingFile.fileName,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatFileSize(pendingFile.sizeBytes)} · Add description below",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onClearPendingFile,
                            modifier = Modifier.testTag("clear_pending_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.clear,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (recording.isRecording) {
                VoiceRecordingRow(
                    recording = recording,
                    onTogglePause = {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePauseRecording()
                    },
                    onToggleLock = {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleLockRecording()
                    },
                    onCancel = onCancelRecording,
                    onSend = {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSendRecording()
                    }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (editingMessage == null) {
                        Box {
                            IconButton(
                                onClick = { showAttachMenu = true },
                                enabled = !isPreparingMedia && !isSending,
                                modifier = Modifier.testTag("attach_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Attach",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.cameraCapture) },
                                    leadingIcon = { Icon(Icons.Rounded.PhotoCamera, contentDescription = null) },
                                    onClick = { showAttachMenu = false; onTakePhoto() },
                                    modifier = Modifier.testTag("menu_take_photo")
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.pickGallery) },
                                    leadingIcon = { Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null) },
                                    onClick = { showAttachMenu = false; onPickPhoto() },
                                    modifier = Modifier.testTag("menu_pick_photo")
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.attachFile) },
                                    leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null) },
                                    onClick = { showAttachMenu = false; onPickFile() },
                                    modifier = Modifier.testTag("menu_attach_file")
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.createPoll) },
                                    leadingIcon = { Icon(Icons.Rounded.Poll, contentDescription = null) },
                                    onClick = { showAttachMenu = false; onCreatePoll() },
                                    modifier = Modifier.testTag("menu_create_poll")
                                )
                            }
                        }
                        IconButton(
                            onClick = onTakePhoto,
                            enabled = !isPreparingMedia && !isSending,
                            modifier = Modifier.testTag("camera_capture_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = strings.cameraCapture,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            if (text.isEmpty()) {
                                Text(
                                    text = when {
                                        pendingImage != null -> strings.photoCaptionHint
                                        pendingFile != null -> "Add description… (optional)"
                                        editingMessage != null -> strings.editingMessage
                                        else -> strings.messageHint
                                    },
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = MaterialTheme.typography.bodyLarge.fontSize * fontScale
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = text,
                                onValueChange = { if (it.length <= 2000) onTextChanged(it) },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = MaterialTheme.typography.bodyLarge.fontSize * fontScale,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                maxLines = 5,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth().testTag("chat_message_input")
                            )
                        }
                    }

                    Spacer(Modifier.width(4.dp))

                    val canEditEmptyCaption = editingMessage?.parsedType == MessageType.IMAGE ||
                        editingMessage?.parsedType == MessageType.FILE
                    val canSend = text.isNotBlank() || pendingImage != null || pendingFile != null || canEditEmptyCaption
                    if (canSend || editingMessage != null) {
                        FilledIconButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSend()
                            },
                            enabled = !isSending && canSend,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (editingMessage != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.size(48.dp).testTag("send_message_button")
                        ) {
                            if (isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (editingMessage != null) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = if (editingMessage != null) strings.save else "Send"
                                )
                            }
                        }
                    } else {
                        FilledIconButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStartRecording()
                            },
                            enabled = !isSending && !isPreparingMedia,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier.size(48.dp).testTag("record_voice_button")
                        ) {
                            Icon(imageVector = Icons.Rounded.Mic, contentDescription = strings.recordingVoice)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceRecordingRow(
    recording: RecordingUi,
    onTogglePause: () -> Unit,
    onToggleLock: () -> Unit,
    onCancel: () -> Unit,
    onSend: () -> Unit
) {
    val strings = LocalAppStrings.current
    val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_alpha"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f))
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = onCancel,
            modifier = Modifier.testTag("cancel_recording_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = strings.cancel,
                tint = MaterialTheme.colorScheme.error
            )
        }

        Box(
            modifier = Modifier
                .size(10.dp)
                .alpha(if (recording.isPaused) 1f else dotAlpha)
                .clip(CircleShape)
                .background(if (recording.isPaused) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
        )

        Column(horizontalAlignment = Alignment.Start) {
            Text(
                text = com.example.data.formatDuration(recording.elapsedSec),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            if (recording.isPaused) {
                Text(
                    text = strings.recordingPaused,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val bars = if (recording.liveBars.isEmpty()) listOf(18) else recording.liveBars
            bars.forEach { amp ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((4 + amp * 0.2f).dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (recording.isPaused) MaterialTheme.colorScheme.outline
                            else MaterialTheme.colorScheme.error.copy(alpha = 0.78f)
                        )
                )
            }
        }

        IconButton(
            onClick = onTogglePause,
            modifier = Modifier.testTag("pause_resume_recording_button")
        ) {
            Icon(
                imageVector = if (recording.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = if (recording.isPaused) strings.resumeRec else strings.pauseRec,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        IconButton(
            onClick = onToggleLock,
            modifier = Modifier.testTag("lock_recording_button")
        ) {
            Icon(
                imageVector = if (recording.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = strings.lockRec,
                tint = if (recording.isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        FilledIconButton(
            onClick = onSend,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier.size(48.dp).testTag("send_recording_button")
        ) {
            Icon(imageVector = Icons.AutoMirrored.Rounded.Send, contentDescription = "Send voice message")
        }
    }
}
