package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MediaCodecHelper
import com.example.data.VoicePlayer
import com.example.data.formatDuration
import com.example.data.formatFileSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.MessageType
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.RoleBadge
import com.example.ui.components.SubjectTagPill
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatLastSeen
import com.example.ui.components.formatRelativeTime
import com.example.ui.i18n.LocalAppStrings

private val URL_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatInfoScreen(
    conversation: Conversation,
    otherProfile: UserProfile?,
    directoryUsers: List<UserProfile>,
    messages: List<ChatMessage>,
    currentUserId: String,
    isBlocked: Boolean,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleArchive: () -> Unit,
    onClearChat: () -> Unit,
    onReport: () -> Unit,
    onToggleBlock: () -> Unit,
    onAddMember: (UserProfile) -> Unit,
    onRemoveMember: (String) -> Unit,
    onCodeCopied: (String) -> Unit,
    isLoadingFileMessageId: String? = null,
    onOpenFile: (ChatMessage) -> Unit = {},
    onUpdateGroupDetails: (String, String) -> Unit = { _, _ -> },
    onSetMemberAdmin: (String, Boolean) -> Unit = { _, _ -> },
    onRegenerateInvite: () -> Unit = {},
    onRevokeInvite: () -> Unit = {},
    onLeaveGroup: () -> Unit = {},
    embeddedInSplitPane: Boolean = false,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val voicePlayer = remember(context) { VoicePlayer(context.applicationContext) }
    var activeVoiceId by remember { mutableStateOf<String?>(null) }
    var isVoicePlaying by remember { mutableStateOf(false) }
    var voiceProgress by remember { mutableFloatStateOf(0f) }
    var voicePollJob by remember { mutableStateOf<Job?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var fullScreenImage by remember { mutableStateOf<Pair<Bitmap, String>?>(null) }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showEditGroupDialog by remember { mutableStateOf(false) }
    var showLeaveGroupDialog by remember { mutableStateOf(false) }
    var openMemberMenuUid by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            voicePollJob?.cancel()
            voicePlayer.stop()
        }
    }

    val isGroup = conversation.isGroup
    val isAdmin = conversation.isAdmin(currentUserId)
    val pinned = conversation.isPinnedBy(currentUserId)
    val muted = conversation.isMutedBy(currentUserId)
    val archived = conversation.isArchivedBy(currentUserId)

    val photos = remember(messages) {
        messages.filter { !it.deleted && it.parsedType == MessageType.IMAGE && !it.imageData.isNullOrBlank() }
    }
    val voices = remember(messages) {
        messages.filter { !it.deleted && it.parsedType == MessageType.VOICE && !it.audioData.isNullOrBlank() }
    }
    val files = remember(messages) {
        messages.filter { !it.deleted && it.parsedType == MessageType.FILE }
    }
    val links = remember(messages) {
        messages.filter { !it.deleted && it.text.isNotBlank() }
            .flatMap { msg ->
                URL_REGEX.findAll(msg.text).map { match -> Triple(match.value, msg.senderName, msg.createdAt) }
            }
            .distinctBy { it.first }
    }

    val tabs = remember(isGroup, strings) {
        if (isGroup) {
            listOf(strings.filterPhotos, strings.filterVoice, strings.filterFiles, strings.linksTab, strings.membersTab)
        } else {
            listOf(strings.filterPhotos, strings.filterVoice, strings.filterFiles, strings.linksTab)
        }
    }

    Scaffold(
        contentWindowInsets = if (embeddedInSplitPane) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            TopAppBar(
                windowInsets = if (embeddedInSplitPane) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
                title = { Text(strings.chatInfo) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_info_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isGroup && isAdmin) {
                        IconButton(
                            onClick = { showEditGroupDialog = true },
                            modifier = Modifier.testTag("edit_group_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = strings.editGroup)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val photoCols = if (maxWidth >= 560.dp) 4 else 3
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UserAvatar(
                        name = conversation.otherName(currentUserId),
                        role = conversation.otherRole(currentUserId),
                        photoUrl = if (!isGroup) otherProfile?.photoUrl else null,
                        size = 82.dp
                    )
                    Text(
                        text = conversation.otherName(currentUserId),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isGroup) {
                            RoleBadge(role = conversation.otherRole(currentUserId))
                        }
                        if (conversation.subjectTag.isNotBlank()) {
                            SubjectTagPill(conversation.subjectTag)
                        }
                    }

                    if (isGroup) {
                        Text(
                            text = "${conversation.participantUids.size} ${strings.membersTab.lowercase()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (conversation.groupDescription.isNotBlank()) {
                            Text(
                                text = conversation.groupDescription,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (otherProfile != null) {
                        val presence = formatLastSeen(otherProfile.lastSeenAt, strings.onlineNow, strings.lastSeenPrefix)
                        if (presence.isNotBlank()) {
                            Text(
                                text = presence,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = if (otherProfile.isRecentlyActive()) Color(0xFF1B8A4E) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (otherProfile.officeHours.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(otherProfile.officeHours, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (isGroup && (conversation.inviteCode.isNotBlank() || isAdmin)) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (conversation.inviteCode.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(strings.inviteCodeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                        Text(
                                            text = conversation.inviteCode,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    TextButton(onClick = {
                                        clipboard.setText(AnnotatedString(conversation.inviteCode))
                                        onCodeCopied(strings.codeCopied)
                                    }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.copyCode)
                                    }
                                }
                                if (isAdmin) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        TextButton(
                                            onClick = onRegenerateInvite,
                                            modifier = Modifier.testTag("regenerate_invite_button")
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.regenerateCode, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        TextButton(
                                            onClick = onRevokeInvite,
                                            modifier = Modifier.testTag("revoke_invite_button")
                                        ) {
                                            Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.revokeCode, color = MaterialTheme.colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = strings.inviteRevokedLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    TextButton(
                                        onClick = onRegenerateInvite,
                                        modifier = Modifier.testTag("generate_invite_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.generateCode)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Actions
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        InfoQuickAction(
                            icon = Icons.Rounded.PushPin,
                            label = if (pinned) strings.unpin else "Pin",
                            active = pinned,
                            onClick = onTogglePin
                        )
                        InfoQuickAction(
                            icon = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            label = if (muted) "Muted" else "Mute",
                            active = muted,
                            onClick = onToggleMute
                        )
                        InfoQuickAction(
                            icon = Icons.Rounded.Archive,
                            label = if (archived) "Unarch" else "Archive",
                            active = archived,
                            onClick = onToggleArchive
                        )
                        InfoQuickAction(
                            icon = Icons.Rounded.DeleteSweep,
                            label = "Clear",
                            active = false,
                            isDestructive = true,
                            onClick = onClearChat
                        )
                    }
                }
            }

            if (!isGroup) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f).clickable(onClick = onReport)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Report, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = strings.reportUser,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f).clickable(onClick = onToggleBlock)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isBlocked) strings.unblockUser else strings.blockUser,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    OutlinedButton(
                        onClick = { showLeaveGroupDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("leave_group_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.leaveGroup)
                    }
                }
            }

            item {
                Spacer(Modifier.height(10.dp))
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
                    edgePadding = 12.dp
                ) {
                    tabs.forEachIndexed { idx, label ->
                        val count = when (idx) {
                            0 -> photos.size
                            1 -> voices.size
                            2 -> files.size
                            3 -> links.size
                            else -> conversation.participantUids.size
                        }
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text("$label ($count)", maxLines = 1) },
                            modifier = Modifier.testTag("chat_info_tab_$idx")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            when (selectedTab) {
                0 -> {
                    if (photos.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("No shared photos yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        val rows = photos.chunked(photoCols)
                        items(rows) { rowPhotos ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowPhotos.forEach { msg ->
                                    val bmp = remember(msg.id, msg.imageData) {
                                        MediaCodecHelper.decodeImage(msg.id, msg.imageData)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable { if (bmp != null) fullScreenImage = bmp to msg.text }
                                    ) {
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = msg.text.ifBlank { "Shared photo" },
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                                repeat(photoCols - rowPhotos.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (voices.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("No voice messages yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        items(voices, key = { it.id }) { msg ->
                            val isThisVoiceActive = activeVoiceId == msg.id
                            val isPlaying = isThisVoiceActive && isVoicePlaying
                            val progress = if (isThisVoiceActive) voiceProgress else 0f
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val audio = msg.audioData ?: return@clickable
                                                val playing = voicePlayer.playOrToggle(
                                                    messageId = msg.id,
                                                    base64Audio = audio,
                                                    speed = 1.0f,
                                                    onPrepared = {
                                                        activeVoiceId = msg.id
                                                        isVoicePlaying = true
                                                        voiceProgress = 0f
                                                    },
                                                    onComplete = {
                                                        voicePollJob?.cancel()
                                                        activeVoiceId = null
                                                        isVoicePlaying = false
                                                        voiceProgress = 0f
                                                    },
                                                    onError = { err ->
                                                        voicePollJob?.cancel()
                                                        activeVoiceId = null
                                                        isVoicePlaying = false
                                                        onCodeCopied(err)
                                                    }
                                                )
                                                isVoicePlaying = playing
                                                if (playing) {
                                                    activeVoiceId = msg.id
                                                    voicePollJob?.cancel()
                                                    voicePollJob = scope.launch {
                                                        while (isActive && voicePlayer.isPlaying(msg.id)) {
                                                            voiceProgress = voicePlayer.currentProgress(msg.id)
                                                            delay(120L)
                                                        }
                                                    }
                                                } else {
                                                    voicePollJob?.cancel()
                                                }
                                            }
                                            .testTag("chat_info_voice_play_${msg.id}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause" else "Play",
                                                tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(msg.senderName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${formatDuration((msg.audioDurationSec ?: 0L).toInt())} · ${formatRelativeTime(msg.createdAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }

                2 -> {
                    if (files.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("No shared files yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        items(files, key = { it.id }) { msg ->
                            val fileName = msg.fileName?.ifBlank { "Document" } ?: "Document"
                            val ext = fileName.substringAfterLast('.', "").uppercase().take(5).ifBlank {
                                msg.fileMimeType?.substringAfterLast('/')?.uppercase()?.take(5) ?: "FILE"
                            }
                            val sizeLabel = msg.fileSizeBytes?.takeIf { it > 0L }?.let(::formatFileSize).orEmpty()
                            val isLoading = isLoadingFileMessageId == msg.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenFile(msg) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("chat_info_file_${msg.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Description,
                                            contentDescription = fileName,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = fileName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = ext,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                        val meta = buildString {
                                            if (sizeLabel.isNotBlank()) append("$sizeLabel · ")
                                            append("${msg.senderName} · ${formatRelativeTime(msg.createdAt)}")
                                        }
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = strings.openDocument,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }

                3 -> {
                    if (links.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("No shared links yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        items(links, key = { it.first }) { (url, sender, ts) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        runCatching { uriHandler.openUri(url) }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(url, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("$sender · ${formatRelativeTime(ts)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }

                4 -> {
                    if (isAdmin) {
                        item {
                            TextButton(
                                onClick = { showAddMemberDialog = true },
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.addMember)
                            }
                        }
                    }
                    items(conversation.participantUids, key = { it }) { uid ->
                        val name = conversation.participantNames[uid] ?: "Member"
                        val role = UserRole.fromKey(conversation.participantRoles[uid])
                        val memberIsAdmin = conversation.isAdmin(uid)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            UserAvatar(name = name, role = role, size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (uid == currentUserId) "$name (You)" else name, style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    RoleBadge(role = role)
                                    if (memberIsAdmin) {
                                        SubjectTagPill(strings.groupAdmin)
                                    }
                                }
                            }
                            if (isAdmin && uid != currentUserId) {
                                Box {
                                    IconButton(
                                        onClick = { openMemberMenuUid = uid },
                                        modifier = Modifier.testTag("member_actions_$uid")
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Member actions")
                                    }
                                    DropdownMenu(
                                        expanded = openMemberMenuUid == uid,
                                        onDismissRequest = { openMemberMenuUid = null }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(if (memberIsAdmin) strings.demoteAdmin else strings.promoteAdmin) },
                                            leadingIcon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null) },
                                            onClick = {
                                                openMemberMenuUid = null
                                                onSetMemberAdmin(uid, !memberIsAdmin)
                                            }
                                        )
                                        if (conversation.participantUids.size > 2) {
                                            DropdownMenuItem(
                                                text = { Text(strings.removeMember, color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.PersonRemove, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                                },
                                                onClick = {
                                                    openMemberMenuUid = null
                                                    onRemoveMember(uid)
                                                }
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
        }
    }

    if (showAddMemberDialog) {
        val candidates = directoryUsers.filter { it.uid !in conversation.participantUids }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text(strings.addMember) },
            text = {
                if (candidates.isEmpty()) {
                    Text("Everyone from the directory is already in this group.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(candidates, key = { it.uid }) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showAddMemberDialog = false
                                        onAddMember(user)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                UserAvatar(user.displayName, user.parsedRole, user.photoUrl, size = 38.dp)
                                Column {
                                    Text(user.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(user.parsedRole.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showEditGroupDialog) {
        var nameInput by remember(conversation.groupName) { mutableStateOf(conversation.groupName) }
        var descInput by remember(conversation.groupDescription) { mutableStateOf(conversation.groupDescription) }
        AlertDialog(
            onDismissRequest = { showEditGroupDialog = false },
            title = { Text(strings.editGroup) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 80) nameInput = it },
                        label = { Text("Group name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_group_name_input")
                    )
                    OutlinedTextField(
                        value = descInput,
                        onValueChange = { if (it.length <= 200) descInput = it },
                        label = { Text(strings.groupDescHint) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("edit_group_desc_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditGroupDialog = false
                        onUpdateGroupDetails(nameInput, descInput)
                    },
                    enabled = nameInput.isNotBlank(),
                    modifier = Modifier.testTag("save_group_details_button")
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditGroupDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showLeaveGroupDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveGroupDialog = false },
            title = { Text(strings.leaveGroupTitle) },
            text = { Text(strings.leaveGroupBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveGroupDialog = false
                        onLeaveGroup()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_leave_group_button")
                ) {
                    Text(strings.leaveGroup)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveGroupDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    fullScreenImage?.let { (bmp, caption) ->
        FullScreenImageDialog(
            bitmap = bmp,
            caption = caption,
            onSaveToDevice = {
                scope.launch {
                    MediaCodecHelper.saveBitmapToGallery(
                        context = context.applicationContext,
                        bitmap = bmp,
                        nameHint = caption.ifBlank { "Mwalimu_Shared_Photo" }
                    )
                        .onSuccess { onCodeCopied(strings.savedToDeviceLabel) }
                        .onFailure { onCodeCopied(it.localizedMessage ?: "Could not save photo.") }
                }
            },
            onDismiss = { fullScreenImage = null }
        )
    }
}

@Composable
private fun InfoQuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        isDestructive -> MaterialTheme.colorScheme.error
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
