package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MediaCodecHelper
import com.example.data.formatDuration
import com.example.model.ChatMessage
import com.example.model.MessageType
import com.example.model.QUICK_REACTIONS
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CloveAmberLight
import com.example.ui.theme.SearchHighlightDark
import com.example.ui.theme.SearchHighlightLight
import com.example.ui.viewmodel.AudioPlaybackUi

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubbleItem(
    message: ChatMessage,
    currentUserId: String,
    isMine: Boolean,
    pendingSync: Boolean,
    isSeen: Boolean,
    isPinned: Boolean,
    isBookmarked: Boolean,
    searchQuery: String,
    isActiveSearchMatch: Boolean,
    playback: AudioPlaybackUi,
    onImageClick: (Bitmap, String) -> Unit,
    onToggleVoice: () -> Unit,
    onSeekVoice: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onReplyClick: (String) -> Unit,
    onReactionTap: (String) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isDark = isSystemInDarkTheme()
    val bubbleColor = when {
        message.deleted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        isMine -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        message.deleted -> MaterialTheme.colorScheme.onSurfaceVariant
        isMine -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val metaColor = when {
        message.deleted -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        isMine -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 18.dp else 4.dp,
        bottomEnd = if (isMine) 4.dp else 18.dp
    )
    val border = when {
        isActiveSearchMatch -> BorderStroke(2.5.dp, MaterialTheme.colorScheme.secondary)
        isPinned && !message.deleted -> BorderStroke(1.5.dp, CloveAmberLight)
        !isMine && !message.deleted -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        else -> null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bubbleColor,
            contentColor = contentColor,
            shape = bubbleShape,
            border = border,
            tonalElevation = if (!isMine && !message.deleted) 1.dp else 0.dp,
            modifier = Modifier
                .widthIn(min = 104.dp, max = 308.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPress
                )
                .testTag("message_bubble_${message.id}")
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = if (message.parsedType == MessageType.IMAGE && !message.deleted) 6.dp else 12.dp,
                    vertical = if (message.parsedType == MessageType.IMAGE && !message.deleted) 6.dp else 8.dp
                )
            ) {
                // Quoted reply preview
                if (!message.deleted && message.hasReply) {
                    val replyBg = if (isMine) {
                        contentColor.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    }
                    val replyBar = if (isMine) CloveAmberLight else MaterialTheme.colorScheme.primary
                    Surface(
                        color = replyBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = if (message.parsedType == MessageType.IMAGE) 4.dp else 0.dp,
                                end = if (message.parsedType == MessageType.IMAGE) 4.dp else 0.dp,
                                bottom = 6.dp
                            )
                            .clickable { message.replyToMessageId?.let(onReplyClick) }
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(replyBar)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = message.replyToSenderName.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = message.replyToPreview.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = contentColor.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                when {
                    message.deleted -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.messageDeleted,
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = contentColor
                            )
                        }
                    }

                    message.parsedType == MessageType.IMAGE -> {
                        val bitmap = remember(message.id, message.imageData) {
                            MediaCodecHelper.decodeImage(message.id, message.imageData)
                        }
                        if (bitmap != null) {
                            val ratio = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat())
                                .coerceIn(0.65f, 1.75f)
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = message.text.ifBlank { "Photo of work" },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                                    .heightIn(max = 260.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable { onImageClick(bitmap, message.text) }
                                    .testTag("image_message_${message.id}")
                            )
                        } else {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.BrokenImage, contentDescription = null)
                                Text("Photo unavailable", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        if (message.text.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = highlightQuery(
                                    text = message.text,
                                    query = searchQuery,
                                    highlightBg = if (isDark) SearchHighlightDark else SearchHighlightLight,
                                    highlightInk = Color.Black
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = contentColor,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                    }

                    message.parsedType == MessageType.VOICE -> {
                        VoiceMessageContent(
                            message = message,
                            isMine = isMine,
                            contentColor = contentColor,
                            metaColor = metaColor,
                            playback = playback,
                            onToggleVoice = onToggleVoice,
                            onSeekVoice = onSeekVoice,
                            onCycleSpeed = onCycleSpeed
                        )
                    }

                    else -> {
                        Text(
                            text = highlightQuery(
                                text = message.text,
                                query = searchQuery,
                                highlightBg = if (isDark) SearchHighlightDark else SearchHighlightLight,
                                highlightInk = Color.Black
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = contentColor
                        )
                    }
                }

                Spacer(Modifier.height(3.dp))

                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(
                            horizontal = if (message.parsedType == MessageType.IMAGE && !message.deleted) 6.dp else 0.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isPinned && !message.deleted) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = CloveAmberLight,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (isBookmarked && !message.deleted) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkRemove,
                            contentDescription = "Saved",
                            tint = metaColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (message.edited && !message.deleted) {
                        Text(
                            text = strings.messageEdited,
                            style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                            color = metaColor
                        )
                    }
                    Text(
                        text = formatMessageTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = metaColor
                    )
                    if (isMine && !message.deleted) {
                        when {
                            pendingSync -> Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = "Sending",
                                tint = metaColor,
                                modifier = Modifier.size(13.dp)
                            )
                            isSeen -> Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = "Seen",
                                tint = CloveAmberLight,
                                modifier = Modifier.size(14.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Sent",
                                tint = metaColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Reaction pills below bubble
        if (!message.deleted && message.reactions.isNotEmpty()) {
            val grouped = remember(message.reactions) {
                message.reactions.values.groupingBy { it }.eachCount()
            }
            Row(
                modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                grouped.forEach { (emoji, count) ->
                    val iReacted = message.reactions[currentUserId] == emoji
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (iReacted) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (iReacted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.clickable { onReactionTap(emoji) }
                    ) {
                        Text(
                            text = if (count > 1) "$emoji $count" else emoji,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceMessageContent(
    message: ChatMessage,
    isMine: Boolean,
    contentColor: Color,
    metaColor: Color,
    playback: AudioPlaybackUi,
    onToggleVoice: () -> Unit,
    onSeekVoice: (Float) -> Unit,
    onCycleSpeed: () -> Unit
) {
    val isThisActive = playback.activeMessageId == message.id
    val isPlaying = isThisActive && playback.isPlaying
    val progress = if (isThisActive) playback.progress else 0f
    val totalSec = (message.audioDurationSec ?: 0L).toInt().coerceAtLeast(1)
    val displaySec = if (isThisActive && playback.durationMs > 0) {
        (playback.positionMs / 1000).coerceIn(0, totalSec)
    } else totalSec

    val bars = remember(message.waveform) {
        if (message.waveform.isNotEmpty()) {
            message.waveform.map { it.toInt().coerceIn(14, 100) }
        } else {
            List(24) { idx -> 20 + ((idx * 19) % 62) }
        }
    }
    val playBtnBg = if (isMine) contentColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer
    val playBtnTint = if (isMine) contentColor else MaterialTheme.colorScheme.primary
    val activeBarColor = if (isMine) contentColor else MaterialTheme.colorScheme.primary
    val inactiveBarColor = if (isMine) contentColor.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = Modifier.widthIn(min = 216.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier
                .size(44.dp)
                .clickable(onClick = onToggleVoice)
                .testTag("voice_play_${message.id}"),
            shape = CircleShape,
            color = playBtnBg
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = playBtnTint,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(message.id, isThisActive) {
                        detectTapGestures { offset ->
                            if (isThisActive && size.width > 0) {
                                onSeekVoice((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.5.dp)
            ) {
                bars.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / bars.lastIndex.coerceAtLeast(1).toFloat()
                    val played = frac <= progress && progress > 0f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((6 + (amp * 0.22f)).dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (played) activeBarColor else inactiveBarColor)
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDuration(displaySec),
                    style = MaterialTheme.typography.labelSmall,
                    color = metaColor
                )
                if (isThisActive) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = contentColor.copy(alpha = 0.16f),
                        modifier = Modifier.clickable(onClick = onCycleSpeed)
                    ) {
                        Text(
                            text = if (playback.speed == 1.0f) "1x" else "${playback.speed}x",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = contentColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DateDividerChip(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(50),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    message: ChatMessage,
    currentUserId: String,
    isMine: Boolean,
    isPinned: Boolean,
    isBookmarked: Boolean,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleBookmark: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            if (!message.deleted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QUICK_REACTIONS.forEach { emoji ->
                        val selected = message.reactions[currentUserId] == emoji
                        Surface(
                            shape = CircleShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clickable { onDismiss(); onReact(emoji) }
                                .testTag("react_$emoji")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ListItem(
                    headlineContent = { Text(strings.replyLabel) },
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null) },
                    modifier = Modifier
                        .clickable { onDismiss(); onReply() }
                        .testTag("action_reply_message")
                )

                ListItem(
                    headlineContent = { Text(if (isPinned) strings.unpin else strings.pinAnswer) },
                    leadingContent = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                    modifier = Modifier
                        .clickable { onDismiss(); onTogglePin() }
                        .testTag("action_pin_message")
                )

                ListItem(
                    headlineContent = { Text(if (isBookmarked) strings.removeNote else strings.saveNote) },
                    leadingContent = {
                        Icon(
                            if (isBookmarked) Icons.Rounded.BookmarkRemove else Icons.Outlined.BookmarkAdd,
                            contentDescription = null
                        )
                    },
                    modifier = Modifier
                        .clickable { onDismiss(); onToggleBookmark() }
                        .testTag("action_bookmark_message")
                )
            }

            if (isMine && !message.deleted && message.parsedType != MessageType.VOICE) {
                ListItem(
                    headlineContent = { Text(strings.edit) },
                    leadingContent = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    modifier = Modifier
                        .clickable { onDismiss(); onEdit() }
                        .testTag("action_edit_message")
                )
            }

            if (!message.deleted && message.text.isNotBlank()) {
                ListItem(
                    headlineContent = { Text(strings.copy) },
                    leadingContent = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    modifier = Modifier
                        .clickable { onDismiss(); onCopy() }
                        .testTag("action_copy_message")
                )
            }

            if (isMine) {
                ListItem(
                    headlineContent = {
                        Text(text = strings.delete, color = MaterialTheme.colorScheme.error)
                    },
                    leadingContent = {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier
                        .clickable { onDismiss(); onDelete() }
                        .testTag("action_delete_message")
                )
            }
        }
    }
}

@Composable
fun DeleteMessageDialog(
    alreadySoftDeleted: Boolean,
    onDeleteForEveryone: () -> Unit,
    onDeletePermanently: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.deleteMessageTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (alreadySoftDeleted) {
                        "Remove this deleted notice permanently from the conversation?"
                    } else {
                        strings.deleteMessageBody
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!alreadySoftDeleted) {
                    Button(
                        onClick = onDeleteForEveryone,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_delete_for_everyone")
                    ) {
                        Text(strings.deleteForEveryone)
                    }
                    OutlinedButton(
                        onClick = onDeletePermanently,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_delete_permanently")
                    ) {
                        Text(strings.deletePermanently)
                    }
                }
            }
        },
        confirmButton = {
            if (alreadySoftDeleted) {
                Button(
                    onClick = onDeletePermanently,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_permanently")
                ) {
                    Text(strings.deletePermanently)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun FullScreenImageDialog(
    bitmap: Bitmap,
    caption: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = caption.ifBlank { "Shared work photo" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) offset + pan else Offset.Zero
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 44.dp, end = 16.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close photo",
                    tint = Color.White
                )
            }

            if (caption.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.68f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 32.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}

private fun highlightQuery(
    text: String,
    query: String,
    highlightBg: Color,
    highlightInk: Color
): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    val lowerText = text.lowercase()
    val lowerQuery = query.lowercase()
    return buildAnnotatedString {
        append(text)
        var startIndex = 0
        while (startIndex < lowerText.length) {
            val found = lowerText.indexOf(lowerQuery, startIndex)
            if (found < 0) break
            addStyle(
                style = SpanStyle(
                    background = highlightBg,
                    color = highlightInk,
                    fontWeight = FontWeight.SemiBold
                ),
                start = found,
                end = found + lowerQuery.length
            )
            startIndex = found + lowerQuery.length
        }
    }
}
