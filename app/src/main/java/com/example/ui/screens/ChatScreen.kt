package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Topic
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MediaCodecHelper
import com.example.data.formatFileSize
import com.example.model.BookmarkItem
import java.io.File
import com.example.model.ChatFilter
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationStatus
import com.example.model.MessageUiItem
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.ChatComposerBar
import com.example.ui.components.CreatePollDialog
import com.example.ui.components.DateDividerChip
import com.example.ui.components.DeleteMessageDialog
import com.example.ui.components.DocumentPreviewDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ForwardMessageDialog
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MessageActionsSheet
import com.example.ui.components.MessageBubbleItem
import com.example.ui.components.PhotoMarkupDialog
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.RoleBadge
import com.example.ui.components.SubjectPickerDialog
import com.example.ui.components.SubjectTagPill
import com.example.ui.components.UserAvatar
import com.example.ui.components.canPreviewDocumentInApp
import com.example.ui.components.formatDateDivider
import com.example.ui.components.formatLastSeen
import com.example.ui.components.formatRelativeTime
import com.example.ui.components.isSameDay
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.DraftPrefs
import com.example.ui.viewmodel.ConversationViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface ChatListItem {
    val key: String
    data class DateHeader(val label: String, override val key: String) : ChatListItem
    data class MessageRow(val uiItem: MessageUiItem, override val key: String) : ChatListItem
}

private val OnlineGreen = Color(0xFF1B8A4E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ConversationViewModel,
    senderName: String,
    allConversations: List<Conversation>,
    directoryUsers: List<UserProfile>,
    showBackButton: Boolean,
    onDraftChanged: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val convState by viewModel.conversationState.collectAsStateWithLifecycle()
    val otherProfile by viewModel.otherUserProfileState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarksState.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val editingMessage by viewModel.editingMessage.collectAsStateWithLifecycle()
    val replyingToMessage by viewModel.replyingToMessage.collectAsStateWithLifecycle()
    val selectedMessageIds by viewModel.selectedMessageIds.collectAsStateWithLifecycle()
    val pendingImage by viewModel.pendingImage.collectAsStateWithLifecycle()
    val isPreparingMedia by viewModel.isPreparingMedia.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val isLoadingFileMessageId by viewModel.isLoadingFileMessageId.collectAsStateWithLifecycle()
    val searchOpen by viewModel.searchOpen.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val messageFilter by viewModel.messageFilter.collectAsStateWithLifecycle()
    val activeMatchIndex by viewModel.activeMatchIndex.collectAsStateWithLifecycle()
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var messagePendingDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var fileActionTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var previewDocumentTarget by remember { mutableStateOf<Pair<File, ChatMessage>?>(null) }
    var readReceiptsMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    var forwardCandidates by remember { mutableStateOf<List<ChatMessage>?>(null) }
    var fullScreenImage by remember { mutableStateOf<Pair<Bitmap, String>?>(null) }
    var markupBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showSubjectPicker by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showChatInfo by remember { mutableStateOf(false) }
    var showCreatePollDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var unseenWhileScrolledUp by remember { mutableIntStateOf(0) }
    var prevVisibleCount by remember { mutableIntStateOf(-1) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val listState = rememberLazyListState()
    val selectionMode = selectedMessageIds.isNotEmpty()
    val canScrollDown by remember { derivedStateOf { listState.canScrollForward } }

    // Periodically refresh relative presence/typing timestamps
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    // Load saved draft when opening conversation
    LaunchedEffect(viewModel.conversationId) {
        val draft = DraftPrefs.loadDraft(context, viewModel.conversationId)
        if (draft.isNotBlank()) {
            viewModel.loadInitialDraft(draft)
        }
    }

    LaunchedEffect(canScrollDown) {
        if (!canScrollDown) {
            unseenWhileScrolledUp = 0
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachImage(context, uri)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.attachAndSendFile(context, uri, senderName)
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val src = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && src != null) {
            scope.launch {
                MediaCodecHelper.copyFileToUri(context, src, destUri)
                    .onSuccess { viewModel.showMessage("Saved to device") }
                    .onFailure { err -> viewModel.showMessage(err.localizedMessage ?: "Could not save document.") }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) viewModel.attachImage(context, uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaCodecHelper.createCameraCaptureUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            viewModel.showMessage(strings.cameraPermissionNeeded)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVoiceRecording()
        else viewModel.showMessage(strings.micPermissionNeeded)
    }

    BackHandler(enabled = showChatInfo || selectionMode || searchOpen || showBackButton) {
        when {
            showChatInfo -> showChatInfo = false
            selectionMode -> viewModel.clearSelection()
            searchOpen -> viewModel.toggleSearch()
            else -> onBack()
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    val conversation = (convState as? UiState.Success)?.data
    val isGroup = conversation?.isGroup == true
    val otherUid = conversation?.otherUid(viewModel.currentUserId).orEmpty()
    val otherName = conversation?.otherName(viewModel.currentUserId) ?: "Chat"
    val otherRole = conversation?.otherRole(viewModel.currentUserId) ?: UserRole.TUTOR
    val subjectTag = conversation?.subjectTag.orEmpty()
    val isSolved = conversation?.parsedStatus == ConversationStatus.SOLVED
    val isBlocked = !isGroup && blockedUsers.any { it.blockedUid == otherUid }
    val isPinnedChat = conversation?.isPinnedBy(viewModel.currentUserId) == true
    val isMutedChat = conversation?.isMutedBy(viewModel.currentUserId) == true
    val isArchivedChat = conversation?.isArchivedBy(viewModel.currentUserId) == true
    val otherLastReadAt = conversation?.otherLastReadAt(viewModel.currentUserId)
    val clearedMs = conversation?.clearedAtFor(viewModel.currentUserId)?.toDate()?.time
    val typingNames = remember(conversation?.typing, nowMs) {
        conversation?.typingNames(viewModel.currentUserId, nowMs).orEmpty()
    }

    val allUiMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val visibleUiMessages = remember(allUiMessages, clearedMs) {
        if (clearedMs == null) allUiMessages
        else allUiMessages.filter { item ->
            val msgMs = item.message.createdAt?.toDate()?.time
            msgMs == null || msgMs > clearedMs
        }
    }
    val hasPendingWrites = remember(visibleUiMessages) { visibleUiMessages.any { it.pendingSync } }

    // Mark conversation read whenever opened or new incoming message arrives
    val incomingCount = remember(visibleUiMessages) {
        visibleUiMessages.count { it.message.senderId != viewModel.currentUserId }
    }
    LaunchedEffect(conversation?.id, incomingCount) {
        if (conversation != null) {
            val unread = conversation.unreadCountFor(viewModel.currentUserId)
            if (unread > 0 || incomingCount >= 0) {
                viewModel.markRead()
            }
        }
    }

    val filteredItems = remember(visibleUiMessages, messageFilter) {
        visibleUiMessages.filter { ConversationViewModel.matchesFilter(it.message, messageFilter) }
    }

    val chatRows = remember(filteredItems) {
        buildList {
            filteredItems.forEachIndexed { index, item ->
                val prev = filteredItems.getOrNull(index - 1)
                if (prev == null || !isSameDay(prev.message.createdAt, item.message.createdAt)) {
                    add(
                        ChatListItem.DateHeader(
                            label = formatDateDivider(item.message.createdAt),
                            key = "hdr_${item.message.id}"
                        )
                    )
                }
                add(ChatListItem.MessageRow(item, item.message.id))
            }
        }
    }

    val matchingMessageIds = remember(filteredItems, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else filteredItems
            .filter { ConversationViewModel.matchesQuery(it.message, searchQuery) }
            .map { it.message.id }
    }
    val safeMatchIndex = if (matchingMessageIds.isEmpty()) 0
    else activeMatchIndex.coerceIn(0, matchingMessageIds.lastIndex)
    val activeMatchMessageId = matchingMessageIds.getOrNull(safeMatchIndex)

    // Auto-scroll on initial load or when at bottom; otherwise increment badge count
    LaunchedEffect(chatRows.size, searchQuery) {
        if (searchQuery.isNotBlank() || chatRows.isEmpty()) {
            prevVisibleCount = visibleUiMessages.size
            return@LaunchedEffect
        }
        val newCount = visibleUiMessages.size
        val delta = if (prevVisibleCount >= 0) newCount - prevVisibleCount else 0
        if (prevVisibleCount < 0 || !listState.canScrollForward ||
            visibleUiMessages.lastOrNull()?.message?.senderId == viewModel.currentUserId
        ) {
            listState.animateScrollToItem(chatRows.lastIndex)
            unseenWhileScrolledUp = 0
        } else if (delta > 0) {
            unseenWhileScrolledUp += delta
        }
        prevVisibleCount = newCount
    }

    LaunchedEffect(activeMatchMessageId, chatRows.size) {
        if (activeMatchMessageId != null) {
            val rowIdx = chatRows.indexOfFirst { it is ChatListItem.MessageRow && it.uiItem.message.id == activeMatchMessageId }
            if (rowIdx >= 0) listState.animateScrollToItem(rowIdx)
        }
    }

    val scrollToMessage: (String) -> Unit = { targetId ->
        val idx = chatRows.indexOfFirst { it is ChatListItem.MessageRow && it.uiItem.message.id == targetId }
        if (idx >= 0) {
            scope.launch { listState.animateScrollToItem(idx) }
        }
    }

    val bookmarkedSet = remember(bookmarks, conversation?.id) {
        bookmarks.map { it.id }.toSet()
    }

    val inChatFilters = remember {
        listOf(ChatFilter.ALL, ChatFilter.PHOTOS, ChatFilter.VOICE, ChatFilter.FILES, ChatFilter.POLLS, ChatFilter.TEXT)
    }

    if (showChatInfo && conversation != null) {
        ChatInfoScreen(
            conversation = conversation,
            otherProfile = otherProfile,
            directoryUsers = directoryUsers,
            messages = visibleUiMessages.map { it.message },
            currentUserId = viewModel.currentUserId,
            isBlocked = isBlocked,
            onTogglePin = { viewModel.setConversationPin(!isPinnedChat) },
            onToggleMute = { viewModel.setConversationMute(!isMutedChat) },
            onToggleArchive = { viewModel.setConversationArchive(!isArchivedChat) },
            onClearChat = { showClearChatDialog = true },
            onReport = { showReportDialog = true },
            onToggleBlock = { viewModel.setUserBlocked(otherUid, otherName, !isBlocked) },
            onAddMember = viewModel::addMemberToGroup,
            onRemoveMember = viewModel::removeMemberFromGroup,
            onCodeCopied = { msg -> viewModel.showMessage(msg) },
            isLoadingFileMessageId = isLoadingFileMessageId,
            onOpenFile = { msg -> fileActionTarget = msg },
            onUpdateGroupDetails = viewModel::updateGroupDetails,
            onSetMemberAdmin = viewModel::setGroupMemberAdmin,
            onRegenerateInvite = viewModel::regenerateInviteCode,
            onRevokeInvite = viewModel::revokeInviteCode,
            onLeaveGroup = {
                viewModel.leaveGroup(onLeft = {
                    showChatInfo = false
                    onBack()
                })
            },
            onBack = { showChatInfo = false }
        )
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    if (selectionMode) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            navigationIcon = {
                                IconButton(
                                    onClick = viewModel::clearSelection,
                                    modifier = Modifier.testTag("close_selection_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                                }
                            },
                            title = {
                                Text(
                                    text = "${selectedMessageIds.size} selected",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            },
                            actions = {
                                IconButton(
                                    onClick = viewModel::bulkSaveSelected,
                                    modifier = Modifier.testTag("bulk_save_button")
                                ) {
                                    Icon(Icons.Outlined.BookmarkAdd, contentDescription = strings.saveNote)
                                }
                                IconButton(
                                    onClick = { forwardCandidates = viewModel.selectedMessages() },
                                    modifier = Modifier.testTag("bulk_forward_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = strings.forwardAction)
                                }
                                IconButton(
                                    onClick = viewModel::bulkDeleteSelected,
                                    modifier = Modifier.testTag("bulk_delete_button")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete)
                                }
                            }
                        )
                    } else {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            navigationIcon = {
                                if (showBackButton) {
                                    IconButton(
                                        onClick = onBack,
                                        modifier = Modifier.testTag("chat_back_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                    }
                                }
                            },
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .clickable(enabled = conversation != null) { showChatInfo = true }
                                        .testTag("open_chat_info_header")
                                ) {
                                    UserAvatar(
                                        name = otherName,
                                        role = otherRole,
                                        photoUrl = if (!isGroup) otherProfile?.photoUrl else null,
                                        size = 40.dp
                                    )
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = otherName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subtitleText: String
                                        val subtitleColor: Color
                                        when {
                                            typingNames.isNotEmpty() -> {
                                                subtitleText = if (isGroup) {
                                                    "${typingNames.joinToString(", ")} ${strings.typingLabel}"
                                                } else strings.typingLabel
                                                subtitleColor = MaterialTheme.colorScheme.primary
                                            }
                                            isGroup -> {
                                                subtitleText = "${conversation?.participantUids?.size ?: 0} ${strings.membersTab.lowercase()}"
                                                subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            else -> {
                                                val presence = formatLastSeen(
                                                    otherProfile?.lastSeenAt,
                                                    strings.onlineNow,
                                                    strings.lastSeenPrefix
                                                )
                                                subtitleText = presence.ifBlank { otherRole.label }
                                                subtitleColor = if (otherProfile?.isRecentlyActive() == true) OnlineGreen
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        }
                                        Text(
                                            text = subtitleText,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontStyle = if (typingNames.isNotEmpty()) FontStyle.Italic else FontStyle.Normal,
                                                fontWeight = if (typingNames.isNotEmpty() || otherProfile?.isRecentlyActive() == true) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            color = subtitleColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { viewModel.toggleSearch() },
                                    modifier = Modifier.testTag("toggle_chat_search_button")
                                ) {
                                    Icon(
                                        imageVector = if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = strings.searchMessagesHint
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { showMoreMenu = true },
                                        modifier = Modifier.testTag("chat_more_menu_button")
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                                    }
                                    DropdownMenu(
                                        expanded = showMoreMenu,
                                        onDismissRequest = { showMoreMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(strings.chatInfo) },
                                            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                            onClick = { showMoreMenu = false; showChatInfo = true }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isSolved) strings.reopenQuestion else strings.markSolved) },
                                            leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
                                            onClick = { showMoreMenu = false; viewModel.toggleSolvedStatus() }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Change subject") },
                                            leadingIcon = { Icon(Icons.Rounded.Topic, contentDescription = null) },
                                            onClick = { showMoreMenu = false; showSubjectPicker = true }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isPinnedChat) strings.unpinChat else strings.pinChat) },
                                            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                                            onClick = { showMoreMenu = false; viewModel.setConversationPin(!isPinnedChat) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isMutedChat) strings.unmuteChat else strings.muteChat) },
                                            leadingIcon = {
                                                Icon(
                                                    if (isMutedChat) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = { showMoreMenu = false; viewModel.setConversationMute(!isMutedChat) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isArchivedChat) strings.unarchiveChat else strings.archiveChat) },
                                            leadingIcon = {
                                                Icon(
                                                    if (isArchivedChat) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = { showMoreMenu = false; viewModel.setConversationArchive(!isArchivedChat) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.clearChat) },
                                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                                            onClick = { showMoreMenu = false; showClearChatDialog = true }
                                        )
                                        if (!isGroup) {
                                            DropdownMenuItem(
                                                text = { Text(strings.reportUser) },
                                                leadingIcon = { Icon(Icons.Rounded.Report, contentDescription = null) },
                                                onClick = { showMoreMenu = false; showReportDialog = true }
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = if (isBlocked) strings.unblockUser else strings.blockUser,
                                                        color = if (isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Rounded.Block,
                                                        contentDescription = null,
                                                        tint = if (isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    showMoreMenu = false
                                                    viewModel.setUserBlocked(otherUid, otherName, !isBlocked)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    }

                    // Status & Subject pill strip
                    if (!selectionMode && conversation != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = if (isSolved) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .clickable { viewModel.toggleSolvedStatus() }
                                    .testTag("toggle_solved_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isSolved) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isSolved) strings.statusSolved else strings.statusOpen,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isSolved) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            if (subjectTag.isNotBlank()) {
                                SubjectTagPill(
                                    subject = subjectTag,
                                    modifier = Modifier.clickable { showSubjectPicker = true }
                                )
                            }
                            if (isMutedChat) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = strings.muteChat,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            if (isPinnedChat) {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    contentDescription = strings.pinChat,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // Offline / syncing banner
                    AnimatedVisibility(visible = hasPendingWrites) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CloudQueue,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.offlineSyncNotice,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    // Pinned best answer banner
                    val pinnedId = conversation?.pinnedMessageId
                    AnimatedVisibility(visible = !pinnedId.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                .clickable { pinnedId?.let(scrollToMessage) }
                                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.pinnedAnswer} · ${conversation?.pinnedMessageSender.orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = conversation?.pinnedMessageText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { viewModel.pinOrUnpinMessage(null) }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = strings.unpin,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Collapsible In-Chat Search & Media Filter Bar
                    AnimatedVisibility(
                        visible = searchOpen,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = viewModel::onSearchQueryChanged,
                                        placeholder = { Text(strings.searchMessagesHint) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(50),
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                        trailingIcon = {
                                            if (searchQuery.isNotEmpty()) {
                                                IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                                    Icon(Icons.Rounded.Close, contentDescription = strings.clear)
                                                }
                                            }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.background,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.background
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("in_chat_search_input")
                                    )
                                    if (searchQuery.isNotBlank()) {
                                        Text(
                                            text = if (matchingMessageIds.isEmpty()) "0"
                                            else "${safeMatchIndex + 1}/${matchingMessageIds.size}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(horizontal = 4.dp)
                                                .testTag("search_match_count")
                                        )
                                        IconButton(
                                            onClick = { viewModel.stepSearchMatch(-1, matchingMessageIds.size) },
                                            enabled = matchingMessageIds.isNotEmpty()
                                        ) {
                                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                                        }
                                        IconButton(
                                            onClick = { viewModel.stepSearchMatch(1, matchingMessageIds.size) },
                                            enabled = matchingMessageIds.isNotEmpty()
                                        ) {
                                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                                        }
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(inChatFilters) { filter ->
                                        val label = when (filter) {
                                            ChatFilter.ALL -> strings.filterAll
                                            ChatFilter.PHOTOS -> strings.filterPhotos
                                            ChatFilter.VOICE -> strings.filterVoice
                                            ChatFilter.FILES -> strings.filterFiles
                                            ChatFilter.POLLS -> strings.filterPolls
                                            ChatFilter.TEXT -> strings.filterText
                                            else -> filter.label
                                        }
                                        FilterChip(
                                            selected = messageFilter == filter,
                                            onClick = { viewModel.onMessageFilterChanged(filter) },
                                            label = { Text(label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            },
            bottomBar = {
                if (isBlocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.blockedBanner,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.setUserBlocked(otherUid, otherName, false) }) {
                                Text(strings.unblockUser)
                            }
                        }
                    }
                } else {
                    ChatComposerBar(
                        text = composerText,
                        editingMessage = editingMessage,
                        replyingToMessage = replyingToMessage,
                        pendingImage = pendingImage,
                        isPreparingMedia = isPreparingMedia,
                        isSending = isSending,
                        recording = recording,
                        onTextChanged = { text ->
                            viewModel.onComposerChanged(text)
                            if (editingMessage == null) {
                                DraftPrefs.saveDraft(context, viewModel.conversationId, text)
                                onDraftChanged()
                            }
                        },
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onTakePhoto = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val uri = MediaCodecHelper.createCameraCaptureUri(context)
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        onPickFile = {
                            filePickerLauncher.launch(arrayOf("*/*"))
                        },
                        onCreatePoll = { showCreatePollDialog = true },
                        onMarkupPendingImage = { bmp -> markupBitmap = bmp },
                        onClearPendingImage = viewModel::clearPendingImage,
                        onCancelEditing = viewModel::cancelEditing,
                        onCancelReplying = viewModel::cancelReplying,
                        onSend = {
                            viewModel.submitComposer(senderName) {
                                DraftPrefs.clearDraft(context, viewModel.conversationId)
                                onDraftChanged()
                            }
                        },
                        onStartRecording = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) viewModel.startVoiceRecording()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onTogglePauseRecording = viewModel::togglePauseRecording,
                        onToggleLockRecording = viewModel::toggleLockRecording,
                        onCancelRecording = viewModel::cancelVoiceRecording,
                        onSendRecording = { viewModel.sendVoiceRecording(senderName) }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                when (messagesState) {
                    is UiState.Loading -> LoadingStateView()
                    is UiState.Error -> ErrorStateView((messagesState as UiState.Error).message)
                    is UiState.Success -> {
                        if (chatRows.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Outlined.Forum,
                                title = if (messageFilter != ChatFilter.ALL) strings.noMatchesTitle else "Say Habari!",
                                subtitle = if (messageFilter != ChatFilter.ALL) strings.noMatchesSubtitle
                                else "Ask a question, snap a photo of your notebook, draw circles on it, or send a voice note."
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("messages_list"),
                                contentPadding = PaddingValues(top = 10.dp, bottom = 72.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                itemsIndexed(chatRows, key = { _, item -> item.key }) { _, item ->
                                    when (item) {
                                        is ChatListItem.DateHeader -> DateDividerChip(item.label)
                                        is ChatListItem.MessageRow -> {
                                            val msg = item.uiItem.message
                                            val isMine = msg.senderId == viewModel.currentUserId
                                            val bmId = BookmarkItem.deterministicId(viewModel.conversationId, msg.id)
                                            val isSeen = isMine && otherLastReadAt != null && msg.createdAt != null &&
                                                otherLastReadAt.seconds >= msg.createdAt.seconds
                                            MessageBubbleItem(
                                                message = msg,
                                                currentUserId = viewModel.currentUserId,
                                                isMine = isMine,
                                                isGroup = isGroup,
                                                pendingSync = item.uiItem.pendingSync,
                                                isSeen = isSeen,
                                                isPinned = conversation?.pinnedMessageId == msg.id,
                                                isBookmarked = bmId in bookmarkedSet,
                                                selectionMode = selectionMode,
                                                isSelected = msg.id in selectedMessageIds,
                                                searchQuery = searchQuery,
                                                isActiveSearchMatch = msg.id == activeMatchMessageId,
                                                playback = playback,
                                                onImageClick = { bitmap, caption ->
                                                    fullScreenImage = bitmap to caption
                                                },
                                                isFileLoading = isLoadingFileMessageId == msg.id,
                                                onOpenFile = {
                                                    fileActionTarget = msg
                                                },
                                                onVotePoll = { optionIndex ->
                                                    viewModel.voteOnPoll(msg, optionIndex)
                                                },
                                                onToggleVoice = { viewModel.toggleVoicePlayback(msg.id, msg.audioData) },
                                                onSeekVoice = { frac -> viewModel.seekVoice(msg.id, frac) },
                                                onCycleSpeed = viewModel::cyclePlaybackSpeed,
                                                onReplyClick = scrollToMessage,
                                                onSwipeReply = { viewModel.startReplying(msg) },
                                                onReactionTap = { emoji -> viewModel.toggleReaction(msg, emoji) },
                                                onToggleSelect = { viewModel.toggleSelection(msg.id) },
                                                onLongPress = { selectedMessageForActions = msg }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Scroll-to-bottom FAB with new-message count badge
                AnimatedVisibility(
                    visible = canScrollDown && chatRows.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 14.dp)
                ) {
                    BadgedBox(
                        badge = {
                            if (unseenWhileScrolledUp > 0) {
                                Badge {
                                    Text(if (unseenWhileScrolledUp > 99) "99+" else unseenWhileScrolledUp.toString())
                                }
                            }
                        }
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                scope.launch {
                                    if (chatRows.isNotEmpty()) {
                                        listState.animateScrollToItem(chatRows.lastIndex)
                                    }
                                    unseenWhileScrolledUp = 0
                                }
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("scroll_to_bottom_fab")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Scroll to latest message"
                            )
                        }
                    }
                }
            }
        }
    }

    selectedMessageForActions?.let { msg ->
        val isMine = msg.senderId == viewModel.currentUserId
        val bmId = BookmarkItem.deterministicId(viewModel.conversationId, msg.id)
        val totalOthers = ((conversation?.participantUids?.size ?: 1) - 1).coerceAtLeast(0)
        val seenCount = if (isGroup && conversation != null && !msg.deleted) {
            conversation.membersWhoRead(viewModel.currentUserId, msg.createdAt).size
        } else 0
        val seenLabel = if (isGroup && !msg.deleted && totalOthers > 0) {
            "${strings.seenByAction} ($seenCount / $totalOthers)"
        } else null
        MessageActionsSheet(
            message = msg,
            currentUserId = viewModel.currentUserId,
            isMine = isMine,
            isPinned = conversation?.pinnedMessageId == msg.id,
            isBookmarked = bmId in bookmarkedSet,
            onReact = { emoji -> viewModel.toggleReaction(msg, emoji) },
            onReply = { viewModel.startReplying(msg) },
            onForward = { forwardCandidates = listOf(msg) },
            onSelect = { viewModel.startSelecting(msg.id) },
            onTogglePin = {
                viewModel.pinOrUnpinMessage(if (conversation?.pinnedMessageId == msg.id) null else msg)
            },
            onToggleBookmark = { viewModel.toggleBookmark(msg) },
            onEdit = { viewModel.startEditing(msg) },
            onCopy = {
                clipboard.setText(AnnotatedString(msg.text))
                viewModel.showMessage("Copied")
            },
            onDelete = { messagePendingDelete = msg },
            onDismiss = { selectedMessageForActions = null },
            seenByLabel = seenLabel,
            onShowReadReceipts = if (isGroup && !msg.deleted) {
                { readReceiptsMessage = msg }
            } else null
        )
    }

    forwardCandidates?.let { msgs ->
        val targets = allConversations.filter { it.id != viewModel.conversationId }
        ForwardMessageDialog(
            conversations = targets,
            currentUserId = viewModel.currentUserId,
            messageCount = msgs.size,
            onSelectConversation = { target ->
                forwardCandidates = null
                viewModel.forwardMessages(msgs, target, senderName)
            },
            onDismiss = { forwardCandidates = null }
        )
    }

    messagePendingDelete?.let { msg ->
        DeleteMessageDialog(
            alreadySoftDeleted = msg.deleted,
            onDeleteForEveryone = {
                viewModel.deleteForEveryone(msg)
                messagePendingDelete = null
            },
            onDeletePermanently = {
                viewModel.deletePermanently(msg)
                messagePendingDelete = null
            },
            onDismiss = { messagePendingDelete = null }
        )
    }

    if (showClearChatDialog) {
        AlertDialog(
            onDismissRequest = { showClearChatDialog = false },
            title = { Text(strings.clearChat) },
            text = { Text(strings.clearChatConfirm) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearChatDialog = false
                        viewModel.clearChatForMe()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_chat_button")
                ) {
                    Text(strings.clearChat)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    fullScreenImage?.let { (bitmap, caption) ->
        FullScreenImageDialog(bitmap = bitmap, caption = caption, onDismiss = { fullScreenImage = null })
    }

    markupBitmap?.let { bmp ->
        PhotoMarkupDialog(
            sourceBitmap = bmp,
            onSave = { flattened ->
                markupBitmap = null
                viewModel.attachAnnotatedBitmap(flattened)
            },
            onDismiss = { markupBitmap = null }
        )
    }

    if (showSubjectPicker) {
        SubjectPickerDialog(
            title = "Select Q&A Subject",
            currentSubject = subjectTag,
            onSelect = { selected ->
                viewModel.updateSubjectTag(selected)
                showSubjectPicker = false
            },
            onDismiss = { showSubjectPicker = false }
        )
    }

    if (showReportDialog && otherUid.isNotBlank() && !isGroup) {
        ReportUserDialog(
            userName = otherName,
            onSubmit = { reason, details ->
                showReportDialog = false
                viewModel.submitReport(otherUid, otherName, reason, details)
            },
            onDismiss = { showReportDialog = false }
        )
    }

    if (showCreatePollDialog) {
        CreatePollDialog(
            onCreate = { question, options, correctIndex, explanation ->
                showCreatePollDialog = false
                viewModel.sendPoll(senderName, question, options, correctIndex, explanation)
            },
            onDismiss = { showCreatePollDialog = false }
        )
    }

    fileActionTarget?.let { msg ->
        val fileName = msg.fileName?.ifBlank { "document" } ?: "document"
        val sizeText = msg.fileSizeBytes?.takeIf { it > 0L }?.let(::formatFileSize).orEmpty()
        AlertDialog(
            onDismissRequest = { fileActionTarget = null },
            title = {
                Text(
                    text = fileName,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (sizeText.isNotBlank()) {
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    if (canPreviewDocumentInApp(fileName, msg.fileMimeType)) {
                        ListItem(
                            headlineContent = { Text(strings.previewFileAction) },
                            leadingContent = {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            },
                            modifier = Modifier
                                .clickable {
                                    fileActionTarget = null
                                    viewModel.prepareSharedFile(context, msg) { file ->
                                        previewDocumentTarget = file to msg
                                    }
                                }
                                .testTag("doc_action_preview")
                        )
                    }
                    ListItem(
                        headlineContent = { Text(strings.openFileAction) },
                        leadingContent = {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                        },
                        modifier = Modifier
                            .clickable {
                                fileActionTarget = null
                                viewModel.prepareSharedFile(context, msg) { file ->
                                    MediaCodecHelper.openCachedFile(
                                        context = context,
                                        file = file,
                                        fileName = fileName,
                                        rawMimeType = msg.fileMimeType
                                    ).onFailure { err ->
                                        viewModel.showMessage(err.localizedMessage ?: "Could not open file.")
                                    }
                                }
                            }
                            .testTag("doc_action_open")
                    )
                    ListItem(
                        headlineContent = { Text(strings.saveFileAction) },
                        leadingContent = {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                        },
                        modifier = Modifier
                            .clickable {
                                fileActionTarget = null
                                viewModel.prepareSharedFile(context, msg) { file ->
                                    pendingSaveFile = file
                                    saveDocumentLauncher.launch(fileName)
                                }
                            }
                            .testTag("doc_action_save")
                    )
                    ListItem(
                        headlineContent = { Text(strings.shareFileAction) },
                        leadingContent = {
                            Icon(Icons.Rounded.Share, contentDescription = null)
                        },
                        modifier = Modifier
                            .clickable {
                                fileActionTarget = null
                                viewModel.prepareSharedFile(context, msg) { file ->
                                    MediaCodecHelper.shareCachedFile(
                                        context = context,
                                        file = file,
                                        fileName = fileName,
                                        rawMimeType = msg.fileMimeType
                                    ).onFailure { err ->
                                        viewModel.showMessage(err.localizedMessage ?: "Could not share file.")
                                    }
                                }
                            }
                            .testTag("doc_action_share")
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { fileActionTarget = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    previewDocumentTarget?.let { (file, msg) ->
        val fileName = msg.fileName?.ifBlank { "document" } ?: "document"
        DocumentPreviewDialog(
            file = file,
            fileName = fileName,
            mimeType = msg.fileMimeType,
            fileSizeBytes = msg.fileSizeBytes,
            onOpenExternal = {
                MediaCodecHelper.openCachedFile(
                    context = context,
                    file = file,
                    fileName = fileName,
                    rawMimeType = msg.fileMimeType
                ).onFailure { err ->
                    viewModel.showMessage(err.localizedMessage ?: "Could not open file.")
                }
            },
            onSave = {
                pendingSaveFile = file
                saveDocumentLauncher.launch(fileName)
            },
            onShare = {
                MediaCodecHelper.shareCachedFile(
                    context = context,
                    file = file,
                    fileName = fileName,
                    rawMimeType = msg.fileMimeType
                ).onFailure { err ->
                    viewModel.showMessage(err.localizedMessage ?: "Could not share file.")
                }
            },
            onDismiss = { previewDocumentTarget = null }
        )
    }

    readReceiptsMessage?.let { msg ->
        val conv = conversation
        if (conv != null) {
            val readers = conv.membersWhoRead(viewModel.currentUserId, msg.createdAt)
            val readerIds = readers.map { it.first }.toSet()
            val unreadUids = conv.participantUids.filter { it != viewModel.currentUserId && it != msg.senderId && it !in readerIds }
            AlertDialog(
                onDismissRequest = { readReceiptsMessage = null },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.DoneAll, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.readReceiptsTitle)
                    }
                },
                text = {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Text(
                                text = "${strings.readBySection} (${readers.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (readers.isEmpty()) {
                            item {
                                Text(
                                    text = "No one has read this message yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(readers, key = { "read_${it.first}" }) { (uid, ts) ->
                                val name = conv.participantNames[uid] ?: "Member"
                                val role = UserRole.fromKey(conv.participantRoles[uid])
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    UserAvatar(name = name, role = role, size = 34.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(formatRelativeTime(ts), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    RoleBadge(role = role)
                                }
                            }
                        }
                        if (unreadUids.isNotEmpty()) {
                            item {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    text = "${strings.notReadYetSection} (${unreadUids.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(unreadUids, key = { "unread_$it" }) { uid ->
                                val name = conv.participantNames[uid] ?: "Member"
                                val role = UserRole.fromKey(conv.participantRoles[uid])
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    UserAvatar(name = name, role = role, size = 34.dp)
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { readReceiptsMessage = null }) {
                        Text(strings.cancel)
                    }
                }
            )
        }
    }
}
