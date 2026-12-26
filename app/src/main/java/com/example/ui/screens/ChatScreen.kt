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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Topic
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MediaCodecHelper
import com.example.model.BookmarkItem
import com.example.model.ChatFilter
import com.example.model.ChatMessage
import com.example.model.ConversationStatus
import com.example.model.MessageUiItem
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.components.ChatComposerBar
import com.example.ui.components.DateDividerChip
import com.example.ui.components.DeleteMessageDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MessageActionsSheet
import com.example.ui.components.MessageBubbleItem
import com.example.ui.components.PhotoMarkupDialog
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.SubjectPickerDialog
import com.example.ui.components.SubjectTagPill
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDateDivider
import com.example.ui.components.isSameDay
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.ConversationViewModel
import kotlinx.coroutines.launch

private sealed interface ChatListItem {
    val key: String
    data class DateHeader(val label: String, override val key: String) : ChatListItem
    data class MessageRow(val uiItem: MessageUiItem, override val key: String) : ChatListItem
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ConversationViewModel,
    senderName: String,
    showBackButton: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val convState by viewModel.conversationState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarksState.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val editingMessage by viewModel.editingMessage.collectAsStateWithLifecycle()
    val replyingToMessage by viewModel.replyingToMessage.collectAsStateWithLifecycle()
    val pendingImage by viewModel.pendingImage.collectAsStateWithLifecycle()
    val isPreparingMedia by viewModel.isPreparingMedia.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val searchOpen by viewModel.searchOpen.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val messageFilter by viewModel.messageFilter.collectAsStateWithLifecycle()
    val activeMatchIndex by viewModel.activeMatchIndex.collectAsStateWithLifecycle()
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var messagePendingDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var fullScreenImage by remember { mutableStateOf<Pair<Bitmap, String>?>(null) }
    var markupBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showSubjectPicker by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val listState = rememberLazyListState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachImage(context, uri)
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

    BackHandler(enabled = searchOpen || showBackButton) {
        if (searchOpen) viewModel.toggleSearch() else onBack()
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    val conversation = (convState as? UiState.Success)?.data
    val otherUid = conversation?.otherUid(viewModel.currentUserId).orEmpty()
    val otherName = conversation?.otherName(viewModel.currentUserId) ?: "Chat"
    val otherRole = conversation?.otherRole(viewModel.currentUserId) ?: UserRole.TUTOR
    val subjectTag = conversation?.subjectTag.orEmpty()
    val isSolved = conversation?.parsedStatus == ConversationStatus.SOLVED
    val isBlocked = blockedUsers.any { it.blockedUid == otherUid }
    val otherLastReadAt = conversation?.otherLastReadAt(viewModel.currentUserId)

    val allUiMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val hasPendingWrites = remember(allUiMessages) { allUiMessages.any { it.pendingSync } }

    // Mark conversation read whenever opened or new incoming message arrives
    val incomingCount = remember(allUiMessages) {
        allUiMessages.count { it.message.senderId != viewModel.currentUserId }
    }
    LaunchedEffect(conversation?.id, incomingCount) {
        if (conversation != null) {
            val unread = conversation.unreadCountFor(viewModel.currentUserId)
            if (unread > 0 || incomingCount >= 0) {
                viewModel.markRead()
            }
        }
    }

    val filteredItems = remember(allUiMessages, messageFilter) {
        allUiMessages.filter { ConversationViewModel.matchesFilter(it.message, messageFilter) }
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

    LaunchedEffect(chatRows.size, searchQuery) {
        if (searchQuery.isBlank() && chatRows.isNotEmpty()) {
            listState.animateScrollToItem(chatRows.lastIndex)
        }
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

    val inChatFilters = remember { listOf(ChatFilter.ALL, ChatFilter.PHOTOS, ChatFilter.VOICE, ChatFilter.TEXT) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            UserAvatar(name = otherName, role = otherRole, size = 40.dp)
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = otherName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    // Clickable Open / Solved badge
                                    Surface(
                                        color = if (isSolved) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier
                                            .clickable { viewModel.toggleSolvedStatus() }
                                            .testTag("toggle_solved_chip")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            if (isSolved) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                            Text(
                                                text = if (isSolved) strings.statusSolved else strings.statusOpen,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (isSolved) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                }
                                            )
                                        }
                                    }
                                    if (subjectTag.isNotBlank()) {
                                        SubjectTagPill(
                                            subject = subjectTag,
                                            modifier = Modifier.clickable { showSubjectPicker = true }
                                        )
                                    }
                                }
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
                )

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
                    onTextChanged = viewModel::onComposerChanged,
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
                    onMarkupPendingImage = { bmp -> markupBitmap = bmp },
                    onClearPendingImage = viewModel::clearPendingImage,
                    onCancelEditing = viewModel::cancelEditing,
                    onCancelReplying = viewModel::cancelReplying,
                    onSend = { viewModel.submitComposer(senderName) },
                    onStartRecording = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) viewModel.startVoiceRecording()
                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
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
                            contentPadding = PaddingValues(vertical = 10.dp),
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
                                            pendingSync = item.uiItem.pendingSync,
                                            isSeen = isSeen,
                                            isPinned = conversation?.pinnedMessageId == msg.id,
                                            isBookmarked = bmId in bookmarkedSet,
                                            searchQuery = searchQuery,
                                            isActiveSearchMatch = msg.id == activeMatchMessageId,
                                            playback = playback,
                                            onImageClick = { bitmap, caption ->
                                                fullScreenImage = bitmap to caption
                                            },
                                            onToggleVoice = { viewModel.toggleVoicePlayback(msg.id, msg.audioData) },
                                            onSeekVoice = { frac -> viewModel.seekVoice(msg.id, frac) },
                                            onCycleSpeed = viewModel::cyclePlaybackSpeed,
                                            onReplyClick = scrollToMessage,
                                            onReactionTap = { emoji -> viewModel.toggleReaction(msg, emoji) },
                                            onLongPress = { selectedMessageForActions = msg }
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

    selectedMessageForActions?.let { msg ->
        val isMine = msg.senderId == viewModel.currentUserId
        val bmId = BookmarkItem.deterministicId(viewModel.conversationId, msg.id)
        MessageActionsSheet(
            message = msg,
            currentUserId = viewModel.currentUserId,
            isMine = isMine,
            isPinned = conversation?.pinnedMessageId == msg.id,
            isBookmarked = bmId in bookmarkedSet,
            onReact = { emoji -> viewModel.toggleReaction(msg, emoji) },
            onReply = { viewModel.startReplying(msg) },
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
            onDismiss = { selectedMessageForActions = null }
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

    if (showReportDialog && otherUid.isNotBlank()) {
        ReportUserDialog(
            userName = otherName,
            onSubmit = { reason, details ->
                showReportDialog = false
                viewModel.submitReport(otherUid, otherName, reason, details)
            },
            onDismiss = { showReportDialog = false }
        )
    }
}
