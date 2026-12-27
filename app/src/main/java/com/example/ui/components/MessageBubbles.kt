package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MediaCodecHelper
import com.example.data.formatDuration
import com.example.data.formatFileSize
import com.example.model.ChatMessage
import com.example.model.MessageType
import com.example.model.QUICK_REACTIONS
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CloveAmberLight
import com.example.ui.theme.LocalChatFontScale
import com.example.ui.theme.LocalHapticsEnabled
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.SearchHighlightDark
import com.example.ui.theme.SearchHighlightLight
import com.example.ui.viewmodel.AudioPlaybackUi
import kotlin.math.roundToInt

private val URL_LINK_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MessageBubbleItem(
    message: ChatMessage,
    currentUserId: String,
    isMine: Boolean,
    isGroup: Boolean,
    pendingSync: Boolean,
    isSeen: Boolean,
    isPinned: Boolean,
    isBookmarked: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    searchQuery: String,
    isActiveSearchMatch: Boolean,
    playback: AudioPlaybackUi,
    onImageClick: (Bitmap, String) -> Unit,
    isFileLoading: Boolean = false,
    onOpenFile: () -> Unit = {},
    onVotePoll: (Int) -> Unit = {},
    onToggleVoice: () -> Unit,
    onSeekVoice: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onReplyClick: (String) -> Unit,
    onSwipeReply: () -> Unit,
    onReactionTap: (String) -> Unit,
    onToggleSelect: () -> Unit,
    onToggleBookmark: () -> Unit = {},
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isDark = LocalIsDarkTheme.current
    val fontScale = LocalChatFontScale.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val maxSwipePx = with(density) { 64.dp.toPx() }
    val triggerSwipePx = with(density) { 42.dp.toPx() }
    var dragOffset by remember(message.id) { mutableFloatStateOf(0f) }
    var hapticFired by remember(message.id) { mutableStateOf(false) }
    val animatedOffset by animateFloatAsState(targetValue = dragOffset, label = "swipe_reply")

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
    val linkColor = if (isMine) Color(0xFFFFE082) else MaterialTheme.colorScheme.primary
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 18.dp else 4.dp,
        bottomEnd = if (isMine) 4.dp else 18.dp
    )
    val border = when {
        isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        isActiveSearchMatch -> BorderStroke(2.5.dp, MaterialTheme.colorScheme.secondary)
        isPinned && !message.deleted -> BorderStroke(1.5.dp, CloveAmberLight)
        !isMine && !message.deleted -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        else -> null
    }
    val scaledBodyStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = MaterialTheme.typography.bodyLarge.fontSize * fontScale,
        lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * fontScale
    )

    val rowBg = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(rowBg)
            .let { base ->
                if (!message.deleted && !selectionMode) {
                    base.pointerInput(message.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragOffset >= triggerSwipePx) onSwipeReply()
                                dragOffset = 0f
                                hapticFired = false
                            },
                            onDragCancel = {
                                dragOffset = 0f
                                hapticFired = false
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                val next = (dragOffset + dragAmount).coerceIn(0f, maxSwipePx)
                                dragOffset = next
                                if (next >= triggerSwipePx && !hapticFired) {
                                    hapticFired = true
                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        )
                    }
                } else base
            }
            .let { base ->
                if (selectionMode) base.clickable(onClick = onToggleSelect) else base
            }
    ) {
        if (animatedOffset > 8f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp)
                    .alpha((animatedOffset / triggerSwipePx).coerceIn(0f, 1f))
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Reply,
                    contentDescription = strings.replyLabel,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val bubbleMaxWidth = (maxWidth * 0.76f).coerceIn(196.dp, 460.dp)
            val bubbleMinWidth = if (maxWidth < 340.dp) 88.dp else 104.dp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                    .padding(horizontal = 12.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (selectionMode) Arrangement.Start else {
                    if (isMine) Arrangement.End else Arrangement.Start
                }
            ) {
                if (selectionMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Not selected",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp).size(24.dp)
                    )
                }



                Column(
                    modifier = if (selectionMode) Modifier.weight(1f) else Modifier.weight(1f, fill = false),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        color = bubbleColor,
                        contentColor = contentColor,
                        shape = bubbleShape,
                        border = border,
                        tonalElevation = if (!isMine && !message.deleted) 1.dp else 0.dp,
                        modifier = Modifier
                            .widthIn(min = bubbleMinWidth, max = bubbleMaxWidth)
                            .clip(bubbleShape)
                            .combinedClickable(
                                onClick = { if (selectionMode) onToggleSelect() },
                                onLongClick = {
                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (selectionMode) onToggleSelect() else onLongPress()
                                }
                            )
                            .testTag("message_bubble_${message.id}")
                    ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (message.parsedType == MessageType.IMAGE && !message.deleted) 6.dp else 12.dp,
                            vertical = if (message.parsedType == MessageType.IMAGE && !message.deleted) 6.dp else 8.dp
                        )
                    ) {
                        if (isGroup && !isMine && !message.deleted) {
                            Text(
                                text = message.senderName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(
                                    start = if (message.parsedType == MessageType.IMAGE) 4.dp else 0.dp,
                                    bottom = 2.dp
                                )
                            )
                        }

                        if (!message.deleted && message.forwarded) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(
                                    start = if (message.parsedType == MessageType.IMAGE) 4.dp else 0.dp,
                                    bottom = 3.dp
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Forward,
                                    contentDescription = null,
                                    tint = metaColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = strings.forwardedLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                    color = metaColor
                                )
                            }
                        }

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
                                        style = scaledBodyStyle.copy(fontStyle = FontStyle.Italic),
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
                                            .clickable {
                                                if (selectionMode) onToggleSelect() else onImageClick(bitmap, message.text)
                                            }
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
                                        text = formatRichText(
                                            text = message.text,
                                            query = searchQuery,
                                            highlightBg = if (isDark) SearchHighlightDark else SearchHighlightLight,
                                            highlightInk = Color.Black,
                                            linkColor = linkColor
                                        ),
                                        style = scaledBodyStyle,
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

                            message.parsedType == MessageType.FILE -> {
                                FileMessageContent(
                                    message = message,
                                    isMine = isMine,
                                    isLoading = isFileLoading,
                                    contentColor = contentColor,
                                    metaColor = metaColor,
                                    searchQuery = searchQuery,
                                    isDark = isDark,
                                    linkColor = linkColor,
                                    onOpenFile = { if (selectionMode) onToggleSelect() else onOpenFile() }
                                )
                            }

                            message.parsedType == MessageType.POLL -> {
                                PollMessageContent(
                                    message = message,
                                    currentUserId = currentUserId,
                                    isMine = isMine,
                                    selectionMode = selectionMode,
                                    contentColor = contentColor,
                                    metaColor = metaColor,
                                    searchQuery = searchQuery,
                                    isDark = isDark,
                                    onVote = { idx -> if (selectionMode) onToggleSelect() else onVotePoll(idx) }
                                )
                            }

                            else -> {
                                Text(
                                    text = formatRichText(
                                        text = message.text,
                                        query = searchQuery,
                                        highlightBg = if (isDark) SearchHighlightDark else SearchHighlightLight,
                                        highlightInk = Color.Black,
                                        linkColor = linkColor
                                    ),
                                    style = scaledBodyStyle,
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
                                    imageVector = Icons.Rounded.Bookmark,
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
                    FlowRow(
                        modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                modifier = Modifier.clickable {
                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onReactionTap(emoji)
                                }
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
        modifier = Modifier.widthIn(min = 176.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier
                .minimumInteractiveComponentSize()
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
private fun FileMessageContent(
    message: ChatMessage,
    isMine: Boolean,
    isLoading: Boolean,
    contentColor: Color,
    metaColor: Color,
    searchQuery: String,
    isDark: Boolean,
    linkColor: Color,
    onOpenFile: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fileName = message.fileName?.ifBlank { "Document" } ?: "Document"
    val ext = fileName.substringAfterLast('.', "").uppercase().take(5).ifBlank {
        message.fileMimeType?.substringAfterLast('/')?.uppercase()?.take(5) ?: "FILE"
    }
    val sizeLabel = message.fileSizeBytes?.takeIf { it > 0L }?.let(::formatFileSize).orEmpty()
    val cardBg = if (isMine) contentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
    val iconTint = if (isMine) contentColor else MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            color = cardBg,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .widthIn(min = 176.dp)
                .fillMaxWidth()
                .clickable(onClick = onOpenFile)
                .testTag("file_message_${message.id}")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isMine) contentColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = fileName,
                            tint = iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = contentColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (isMine) contentColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = ext,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = contentColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        val metaText = sizeLabel.ifBlank { "Document" }
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.labelSmall,
                            color = metaColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = iconTint
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = strings.openDocument,
                        tint = metaColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        if (message.text.isNotBlank()) {
            Text(
                text = formatRichText(
                    text = message.text,
                    query = searchQuery,
                    highlightBg = if (isDark) SearchHighlightDark else SearchHighlightLight,
                    highlightInk = Color.Black,
                    linkColor = linkColor
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor
            )
        }
    }
}

@Composable
private fun PollMessageContent(
    message: ChatMessage,
    currentUserId: String,
    isMine: Boolean,
    selectionMode: Boolean,
    contentColor: Color,
    metaColor: Color,
    searchQuery: String,
    isDark: Boolean,
    onVote: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val options = message.pollOptions
    val votes = message.pollVotes
    val totalVotes = votes.size
    val myVoteIndex = votes[currentUserId]?.toInt()
    val hasVoted = myVoteIndex != null
    val isQuiz = message.isQuiz
    val correctIndex = message.pollCorrectIndex?.toInt()
    val showResults = hasVoted || (isMine && !isQuiz && totalVotes > 0)
    val correctGreen = Color(0xFF1B8A4E)
    val wrongRed = MaterialTheme.colorScheme.error

    Column(
        modifier = Modifier.widthIn(min = 196.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isQuiz) Icons.Rounded.Quiz else Icons.Rounded.Poll,
                contentDescription = null,
                tint = if (isMine) CloveAmberLight else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isQuiz) "QUIZ" else "POLL",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = metaColor
            )
        }

        Text(
            text = formatRichText(
                text = message.text,
                query = searchQuery,
                highlightBg = if (isDark) SearchHighlightDark else SearchHighlightLight,
                highlightInk = Color.Black,
                linkColor = if (isMine) Color(0xFFFFE082) else MaterialTheme.colorScheme.primary
            ),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor
        )

        options.forEachIndexed { idx, optionLabel ->
            val count = votes.values.count { it.toInt() == idx }
            val frac = if (totalVotes > 0) count.toFloat() / totalVotes.toFloat() else 0f
            val pct = (frac * 100f).roundToInt()
            val isMyChoice = myVoteIndex == idx
            val isCorrectOption = isQuiz && correctIndex == idx
            val isWrongOption = isQuiz && hasVoted && !isCorrectOption
            val isMyWrongChoice = isWrongOption && isMyChoice

            val borderColor = when {
                isQuiz && hasVoted && isCorrectOption -> correctGreen
                isMyWrongChoice -> wrongRed
                isWrongOption -> wrongRed.copy(alpha = 0.52f)
                isMyChoice -> if (isMine) CloveAmberLight else MaterialTheme.colorScheme.primary
                else -> if (isMine) contentColor.copy(alpha = 0.28f) else MaterialTheme.colorScheme.outlineVariant
            }
            val fillBg = when {
                isQuiz && hasVoted && isCorrectOption -> correctGreen.copy(alpha = if (isMine) 0.42f else 0.24f)
                isMyWrongChoice -> wrongRed.copy(alpha = if (isMine) 0.35f else 0.18f)
                isWrongOption -> wrongRed.copy(alpha = if (isMine) 0.18f else 0.08f)
                isMyChoice -> if (isMine) contentColor.copy(alpha = 0.28f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                else -> if (isMine) contentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isMine) contentColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(
                    width = if (isMyChoice || (isQuiz && hasVoted && isCorrectOption)) 1.5.dp else 1.dp,
                    color = borderColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = selectionMode || !hasVoted) { onVote(idx) }
                    .testTag("poll_option_${message.id}_$idx")
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (showResults) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .fillMaxWidth(frac.coerceIn(0f, 1f))
                                .background(fillBg)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val indicatorIcon = when {
                            isQuiz && hasVoted && isCorrectOption -> Icons.Rounded.CheckCircle
                            isWrongOption -> Icons.Rounded.Close
                            isMyChoice -> Icons.Rounded.CheckCircle
                            else -> Icons.Rounded.RadioButtonUnchecked
                        }
                        val indicatorTint = when {
                            isQuiz && hasVoted && isCorrectOption -> if (isMine) Color(0xFFB9F6CA) else correctGreen
                            isMyWrongChoice -> if (isMine) Color(0xFFFFCDD2) else wrongRed
                            isWrongOption -> if (isMine) Color(0xFFFFCDD2).copy(alpha = 0.72f) else wrongRed.copy(alpha = 0.70f)
                            isMyChoice -> if (isMine) CloveAmberLight else MaterialTheme.colorScheme.primary
                            else -> metaColor
                        }
                        Icon(
                            imageVector = indicatorIcon,
                            contentDescription = when {
                                isQuiz && hasVoted && isCorrectOption -> "Correct answer"
                                isWrongOption -> "Wrong answer"
                                else -> null
                            },
                            tint = indicatorTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = optionLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isMyChoice) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = contentColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (showResults) {
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = contentColor
                            )
                        }
                    }
                }
            }
        }

        if (isQuiz && hasVoted && !message.pollExplanation.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isMine) contentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        text = strings.correctBadge + if (correctIndex != null && correctIndex in options.indices) {
                            ": ${options[correctIndex]}"
                        } else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isMine) Color(0xFFB9F6CA) else correctGreen
                    )
                    Text(
                        text = message.pollExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor
                    )
                }
            }
        }

        val votesSummary = if (hasVoted) {
            "$totalVotes ${strings.votesLabel} · ${strings.pollResponseRecorded}"
        } else {
            "$totalVotes ${strings.votesLabel}"
        }
        Text(
            text = votesSummary,
            style = MaterialTheme.typography.labelSmall,
            color = metaColor
        )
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
    onForward: () -> Unit,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleBookmark: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    seenByLabel: String? = null,
    onShowReadReceipts: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            if (!message.deleted) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                .minimumInteractiveComponentSize()
                                .size(42.dp)
                                .clickable {
                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDismiss(); onReact(emoji)
                                }
                                .testTag("react_$emoji")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (onShowReadReceipts != null && !seenByLabel.isNullOrBlank()) {
                    ListItem(
                        headlineContent = { Text(seenByLabel) },
                        leadingContent = { Icon(Icons.Rounded.DoneAll, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable { onDismiss(); onShowReadReceipts() }.testTag("action_read_receipts")
                    )
                }

                ListItem(
                    headlineContent = { Text(strings.replyLabel) },
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null) },
                    modifier = Modifier.clickable { onDismiss(); onReply() }.testTag("action_reply_message")
                )

                ListItem(
                    headlineContent = { Text(strings.forwardAction) },
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = null) },
                    modifier = Modifier.clickable { onDismiss(); onForward() }.testTag("action_forward_message")
                )

                ListItem(
                    headlineContent = { Text(strings.selectAction) },
                    leadingContent = { Icon(Icons.Outlined.CheckBox, contentDescription = null) },
                    modifier = Modifier.clickable { onDismiss(); onSelect() }.testTag("action_select_message")
                )

                ListItem(
                    headlineContent = { Text(if (isPinned) strings.unpin else strings.pinAnswer) },
                    leadingContent = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                    modifier = Modifier.clickable { onDismiss(); onTogglePin() }.testTag("action_pin_message")
                )

                ListItem(
                    headlineContent = { Text(if (isBookmarked) strings.removeNote else strings.saveNote) },
                    leadingContent = {
                        Icon(
                            if (isBookmarked) Icons.Rounded.BookmarkRemove else Icons.Outlined.BookmarkAdd,
                            contentDescription = null
                        )
                    },
                    modifier = Modifier.clickable { onDismiss(); onToggleBookmark() }.testTag("action_bookmark_message")
                )
            }

            if (isMine && !message.deleted && message.parsedType != MessageType.VOICE && message.parsedType != MessageType.POLL) {
                ListItem(
                    headlineContent = { Text(strings.edit) },
                    leadingContent = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    modifier = Modifier.clickable { onDismiss(); onEdit() }.testTag("action_edit_message")
                )
            }

            if (!message.deleted && message.text.isNotBlank()) {
                ListItem(
                    headlineContent = { Text(strings.copy) },
                    leadingContent = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    modifier = Modifier.clickable { onDismiss(); onCopy() }.testTag("action_copy_message")
                )
            }

            ListItem(
                headlineContent = {
                    Text(
                        text = if (isMine) strings.delete else strings.deleteForMe,
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingContent = {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                modifier = Modifier.clickable { onDismiss(); onDelete() }.testTag("action_delete_message")
            )
        }
    }
}

@Composable
fun DeleteMessageDialog(
    isMine: Boolean = true,
    alreadySoftDeleted: Boolean,
    onDeleteForEveryone: () -> Unit,
    onDeleteForMe: () -> Unit = {},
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
                    text = when {
                        !isMine -> "Remove this message just for you? Other people in the chat will still see it."
                        alreadySoftDeleted -> "Remove this deleted notice for you or permanently from the conversation?"
                        else -> strings.deleteMessageBody
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (isMine && !alreadySoftDeleted) {
                    Button(
                        onClick = onDeleteForEveryone,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().testTag("confirm_delete_for_everyone")
                    ) {
                        Text(strings.deleteForEveryone)
                    }
                    OutlinedButton(
                        onClick = onDeleteForMe,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().testTag("confirm_delete_for_me")
                    ) {
                        Text(strings.deleteForMe)
                    }
                    OutlinedButton(
                        onClick = onDeletePermanently,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().testTag("confirm_delete_permanently")
                    ) {
                        Text(strings.deletePermanently)
                    }
                } else if (!isMine) {
                    Button(
                        onClick = onDeleteForMe,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().testTag("confirm_delete_for_me")
                    ) {
                        Text(strings.deleteForMe)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDeleteForMe,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().testTag("confirm_delete_for_me")
                    ) {
                        Text(strings.deleteForMe)
                    }
                }
            }
        },
        confirmButton = {
            if (isMine && alreadySoftDeleted) {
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
    isBookmarked: Boolean? = null,
    onToggleBookmark: (() -> Unit)? = null,
    onSaveToDevice: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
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

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 12.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onSaveToDevice != null) {
                    IconButton(
                        onClick = onSaveToDevice,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            .testTag("fullscreen_save_device_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = strings.saveFileAction,
                            tint = Color.White
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close photo", tint = Color.White)
                }
            }

            if (caption.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.68f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                        .widthIn(max = 560.dp)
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

private fun formatRichText(
    text: String,
    query: String,
    highlightBg: Color,
    highlightInk: Color,
    linkColor: Color
): AnnotatedString = buildAnnotatedString {
    append(text)
    // Auto-link URLs
    URL_LINK_REGEX.findAll(text).forEach { match ->
        addLink(
            url = LinkAnnotation.Url(
                url = match.value,
                styles = TextLinkStyles(
                    style = SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.Medium
                    )
                )
            ),
            start = match.range.first,
            end = match.range.last + 1
        )
    }
    // Search highlight
    if (query.isNotBlank()) {
        val lowerText = text.lowercase()
        val lowerQuery = query.lowercase()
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
