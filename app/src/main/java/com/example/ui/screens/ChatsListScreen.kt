package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ChatFilter
import com.example.model.Conversation
import com.example.model.ConversationStatus
import com.example.model.MessageType
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.ConversationActionsSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.RoleBadge
import com.example.ui.components.SubjectTagPill
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTime
import com.example.ui.i18n.LocalAppStrings
import kotlinx.coroutines.delay

@Composable
fun ChatsListScreen(
    currentUserId: String,
    myProfile: UserProfile?,
    conversationsState: UiState<List<Conversation>>,
    drafts: Map<String, String>,
    searchQuery: String,
    selectedFilter: ChatFilter,
    selectedConversationId: String?,
    onSearchChanged: (String) -> Unit,
    onFilterChanged: (ChatFilter) -> Unit,
    onConversationClick: (Conversation) -> Unit,
    onFindPeopleClick: () -> Unit,
    onCreateGroupClick: () -> Unit,
    onJoinGroupClick: () -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onToggleMute: (Conversation) -> Unit,
    onToggleArchive: (Conversation) -> Unit,
    onClearChat: (Conversation) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var actionTarget by remember { mutableStateOf<Conversation?>(null) }
    var clearTarget by remember { mutableStateOf<Conversation?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mwalimu Q&A",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = myProfile?.let {
                            val roleLabel = if (it.parsedRole.key == "tutor") strings.roleTutor else strings.roleLearner
                            "${it.displayName.substringBefore(' ')} · $roleLabel"
                        } ?: strings.authSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (myProfile != null) {
                    RoleBadge(role = myProfile.parsedRole)
                }
            }

            Spacer(Modifier.height(12.dp))

            // Quick group creation / join row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onCreateGroupClick,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_group_button")
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.createGroup, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onJoinGroupClick,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("join_group_button")
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.joinGroup, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(Modifier.height(12.dp))

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChanged,
                placeholder = { Text(strings.searchChatsHint) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = strings.searchChatsHint)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchChanged("") },
                            modifier = Modifier.testTag("clear_chat_search_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.clear)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chats_search_input")
            )

            Spacer(Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ChatFilter.entries) { filter ->
                    val isSelected = selectedFilter == filter
                    val label = when (filter) {
                        ChatFilter.ALL -> strings.filterAll
                        ChatFilter.OPEN -> strings.filterOpen
                        ChatFilter.SOLVED -> strings.filterSolved
                        ChatFilter.GROUPS -> strings.filterGroups
                        ChatFilter.PHOTOS -> strings.filterPhotos
                        ChatFilter.VOICE -> strings.filterVoice
                        ChatFilter.FILES -> strings.filterFiles
                        ChatFilter.POLLS -> strings.filterPolls
                        ChatFilter.TEXT -> strings.filterText
                        ChatFilter.ARCHIVED -> strings.filterArchived
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { onFilterChanged(filter) },
                        label = { Text(label) },
                        leadingIcon = if (filter == ChatFilter.ARCHIVED) {
                            { Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else if (filter == ChatFilter.GROUPS) {
                            { Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("chats_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        when (conversationsState) {
            is UiState.Loading -> LoadingStateView("Loading your Q&A chats…")
            is UiState.Error -> ErrorStateView(message = conversationsState.message)
            is UiState.Success -> {
                val filtered = remember(conversationsState.data, searchQuery, selectedFilter, currentUserId) {
                    val base = conversationsState.data.filter { conv ->
                        val isArchived = conv.isArchivedBy(currentUserId)
                        val archiveMatch = if (selectedFilter == ChatFilter.ARCHIVED) isArchived else !isArchived
                        val matchesQuery = if (searchQuery.isBlank()) true else {
                            conv.otherName(currentUserId).contains(searchQuery, ignoreCase = true) ||
                                conv.subjectTag.contains(searchQuery, ignoreCase = true) ||
                                conv.lastMessageText.contains(searchQuery, ignoreCase = true) ||
                                conv.groupDescription.contains(searchQuery, ignoreCase = true)
                        }
                        val matchesFilter = when (selectedFilter) {
                            ChatFilter.ALL, ChatFilter.ARCHIVED -> true
                            ChatFilter.OPEN -> conv.parsedStatus == ConversationStatus.OPEN
                            ChatFilter.SOLVED -> conv.parsedStatus == ConversationStatus.SOLVED
                            ChatFilter.GROUPS -> conv.isGroup
                            ChatFilter.PHOTOS -> conv.parsedLastType == MessageType.IMAGE && !conv.lastMessageDeleted
                            ChatFilter.VOICE -> conv.parsedLastType == MessageType.VOICE && !conv.lastMessageDeleted
                            ChatFilter.FILES -> conv.parsedLastType == MessageType.FILE && !conv.lastMessageDeleted
                            ChatFilter.POLLS -> conv.parsedLastType == MessageType.POLL && !conv.lastMessageDeleted
                            ChatFilter.TEXT -> conv.parsedLastType == MessageType.TEXT && conv.lastMessageText.isNotBlank()
                        }
                        archiveMatch && matchesQuery && matchesFilter
                    }
                    base.sortedByDescending { it.isPinnedBy(currentUserId) }
                }

                if (conversationsState.data.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.Forum,
                        title = strings.noChatsTitle,
                        subtitle = strings.noChatsSubtitle,
                        actionLabel = strings.findPeopleBtn,
                        onAction = onFindPeopleClick,
                        actionTestTag = "empty_find_people_button"
                    )
                } else if (filtered.isEmpty()) {
                    EmptyStateView(
                        icon = if (selectedFilter == ChatFilter.ARCHIVED) Icons.Rounded.Archive else Icons.Rounded.Search,
                        title = if (selectedFilter == ChatFilter.ARCHIVED) strings.archivedBanner else strings.noMatchesTitle,
                        subtitle = strings.noMatchesSubtitle,
                        actionLabel = strings.clearFilters,
                        onAction = {
                            onSearchChanged("")
                            onFilterChanged(ChatFilter.ALL)
                        }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { conv ->
                            ConversationRowCard(
                                conversation = conv,
                                currentUserId = currentUserId,
                                draftText = drafts[conv.id].orEmpty(),
                                nowMs = nowMs,
                                selected = conv.id == selectedConversationId,
                                onClick = { onConversationClick(conv) },
                                onLongClick = { actionTarget = conv }
                            )
                        }
                    }
                }
            }
        }
    }

    actionTarget?.let { conv ->
        ConversationActionsSheet(
            conversation = conv,
            currentUserId = currentUserId,
            onTogglePin = { onTogglePin(conv) },
            onToggleMute = { onToggleMute(conv) },
            onToggleArchive = { onToggleArchive(conv) },
            onClearChat = { clearTarget = conv },
            onDismiss = { actionTarget = null }
        )
    }

    clearTarget?.let { conv ->
        AlertDialog(
            onDismissRequest = { clearTarget = null },
            title = { Text(strings.clearChat) },
            text = { Text(strings.clearChatConfirm) },
            confirmButton = {
                Button(
                    onClick = {
                        clearTarget = null
                        onClearChat(conv)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(strings.clearChat)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRowCard(
    conversation: Conversation,
    currentUserId: String,
    draftText: String,
    nowMs: Long,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val otherName = conversation.otherName(currentUserId)
    val otherRole = conversation.otherRole(currentUserId)
    val isMine = conversation.lastMessageSenderId == currentUserId
    val unreadCount = conversation.unreadCountFor(currentUserId)
    val hasUnread = unreadCount > 0
    val isSolved = conversation.parsedStatus == ConversationStatus.SOLVED
    val isPinned = conversation.isPinnedBy(currentUserId)
    val isMuted = conversation.isMutedBy(currentUserId)
    val typingNames = conversation.typingNames(currentUserId, nowMs)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("conversation_card_${conversation.id}"),
        shape = RoundedCornerShape(20.dp),
        color = when {
            selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            hasUnread -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
            else -> MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected || hasUnread) 1.5.dp else 1.dp,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                hasUnread -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        tonalElevation = if (selected) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                UserAvatar(
                    name = otherName,
                    role = otherRole,
                    size = 52.dp
                )
                if (conversation.isGroup) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(20.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = strings.filterGroups,
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = otherName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = strings.pinChat,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (isMuted) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = strings.muteChat,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatRelativeTime(conversation.lastMessageAt ?: conversation.createdAt),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (hasUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        when {
                            typingNames.isNotEmpty() -> {
                                Text(
                                    text = if (conversation.isGroup) {
                                        "${typingNames.joinToString(", ")} ${strings.typingLabel}"
                                    } else strings.typingLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            draftText.isNotBlank() -> {
                                Text(
                                    text = "${strings.draftLabel} $draftText",
                                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            conversation.lastMessageDeleted -> {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = strings.messageDeleted,
                                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            conversation.lastMessageText.isBlank() -> {
                                Text(
                                    text = strings.messageHint,
                                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            else -> {
                                if (conversation.parsedLastType == MessageType.IMAGE) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = strings.filterPhotos,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else if (conversation.parsedLastType == MessageType.VOICE) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = strings.filterVoice,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else if (conversation.parsedLastType == MessageType.FILE) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = strings.filterFiles,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else if (conversation.parsedLastType == MessageType.POLL) {
                                    Icon(
                                        imageVector = Icons.Rounded.Poll,
                                        contentDescription = strings.filterPolls,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Text(
                                    text = (if (isMine) "You: " else "") + conversation.lastMessageText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = when {
                                            hasUnread -> FontWeight.Bold
                                            isMine -> FontWeight.Normal
                                            else -> FontWeight.Medium
                                        }
                                    ),
                                    color = if (hasUnread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (hasUnread) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (isMuted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                .testTag("unread_badge_${conversation.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(7.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (conversation.isGroup) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "${conversation.participantUids.size} ${strings.membersTab}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        RoleBadge(role = otherRole)
                    }
                    if (conversation.subjectTag.isNotBlank()) {
                        SubjectTagPill(subject = conversation.subjectTag)
                    }
                    StatusPill(
                        solved = isSolved,
                        label = if (isSolved) strings.statusSolved else strings.statusOpen
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    solved: Boolean,
    label: String
) {
    val bgColor = if (solved) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (solved) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = if (solved) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}
