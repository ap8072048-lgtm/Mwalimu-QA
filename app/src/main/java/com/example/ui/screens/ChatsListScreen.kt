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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTime
import com.example.ui.i18n.LocalAppStrings
import kotlinx.coroutines.delay

private val CORE_CHAT_FILTERS = listOf(
    ChatFilter.ALL,
    ChatFilter.OPEN,
    ChatFilter.GROUPS,
    ChatFilter.ARCHIVED
)

private val GROUP_FILTERS = listOf(
    ChatFilter.ALL,
    ChatFilter.OPEN,
    ChatFilter.ARCHIVED
)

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
    modifier: Modifier = Modifier,
    groupsOnly: Boolean = false,
    showFindPeopleHeaderAction: Boolean = false
) {
    val strings = LocalAppStrings.current
    val tagPrefix = if (groupsOnly) "groups" else "chats"
    val availableFilters = if (groupsOnly) GROUP_FILTERS else CORE_CHAT_FILTERS
    val effectiveFilter = when {
        selectedFilter == ChatFilter.SOLVED -> ChatFilter.ALL
        groupsOnly && selectedFilter == ChatFilter.GROUPS -> ChatFilter.ALL
        else -> selectedFilter
    }
    val searchHint = if (groupsOnly) strings.searchGroupsHint else strings.searchChatsHint
    var actionTarget by remember { mutableStateOf<Conversation?>(null) }
    var clearTarget by remember { mutableStateOf<Conversation?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header & Search
        val groupCount = remember(conversationsState) {
            (conversationsState as? UiState.Success)?.data?.count { it.isGroup } ?: 0
        }
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (groupsOnly) strings.navGroups else "Mwalimu Q&A",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (groupsOnly) {
                            if (conversationsState is UiState.Success && groupCount > 0) {
                                "$groupCount ${if (groupCount == 1) "study group" else "study groups"}"
                            } else {
                                strings.groupsSubtitle
                            }
                        } else {
                            myProfile?.let {
                                val roleLabel = if (it.parsedRole.key == "tutor") strings.roleTutor else strings.roleLearner
                                "Zanzibar · ${it.displayName.substringBefore(' ')} · $roleLabel"
                            } ?: strings.authSubtitle
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!groupsOnly && showFindPeopleHeaderAction) {
                        IconButton(
                            onClick = onFindPeopleClick,
                            modifier = Modifier.testTag("header_find_people_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonSearch,
                                contentDescription = strings.findPeopleBtn,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onCreateGroupClick,
                        modifier = Modifier.testTag("${tagPrefix}_new_group_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GroupAdd,
                            contentDescription = strings.createGroup
                        )
                    }
                    IconButton(
                        onClick = onJoinGroupClick,
                        modifier = Modifier.testTag("${tagPrefix}_join_group_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = strings.joinGroup,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChanged,
                placeholder = {
                    Text(
                        text = searchHint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = searchHint)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchChanged("") },
                            modifier = Modifier.testTag("clear_${tagPrefix}_search_button")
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
                    .testTag("${tagPrefix}_search_input")
            )
        }

        Spacer(Modifier.height(8.dp))

        LazyRow(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(availableFilters) { filter ->
                val isSelected = effectiveFilter == filter
                val label = when (filter) {
                    ChatFilter.ALL -> strings.filterAll
                    ChatFilter.OPEN -> strings.filterOpen
                    ChatFilter.SOLVED -> strings.filterSolved
                    ChatFilter.GROUPS -> strings.filterGroups
                    ChatFilter.ARCHIVED -> strings.filterArchived
                    else -> filter.label
                }
                FilterChip(
                    selected = isSelected,
                    onClick = { onFilterChanged(filter) },
                    label = { Text(label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("${tagPrefix}_filter_${filter.name.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when (conversationsState) {
            is UiState.Loading -> LoadingStateView(
                if (groupsOnly) "Loading your study groups…" else "Loading your Q&A chats…"
            )
            is UiState.Error -> ErrorStateView(message = conversationsState.message)
            is UiState.Success -> {
                val baseItems = remember(conversationsState.data, groupsOnly) {
                    if (groupsOnly) conversationsState.data.filter { it.isGroup }
                    else conversationsState.data
                }
                val filtered = remember(baseItems, searchQuery, effectiveFilter, currentUserId) {
                    val base = baseItems.filter { conv ->
                        val isArchived = conv.isArchivedBy(currentUserId)
                        val archiveMatch = if (effectiveFilter == ChatFilter.ARCHIVED) isArchived else !isArchived
                        val matchesQuery = if (searchQuery.isBlank()) true else {
                            conv.otherName(currentUserId).contains(searchQuery, ignoreCase = true) ||
                                conv.subjectTag.contains(searchQuery, ignoreCase = true) ||
                                conv.lastMessageText.contains(searchQuery, ignoreCase = true) ||
                                conv.groupDescription.contains(searchQuery, ignoreCase = true)
                        }
                        val matchesFilter = when (effectiveFilter) {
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

                if (baseItems.isEmpty()) {
                    EmptyStateView(
                        icon = if (groupsOnly) Icons.Rounded.Groups else Icons.Outlined.Forum,
                        title = if (groupsOnly) strings.noGroupsTitle else strings.noChatsTitle,
                        subtitle = if (groupsOnly) strings.noGroupsSubtitle else strings.noChatsSubtitle,
                        actionLabel = if (groupsOnly) strings.createGroup else strings.findPeopleBtn,
                        onAction = if (groupsOnly) onCreateGroupClick else onFindPeopleClick,
                        actionTestTag = if (groupsOnly) "empty_create_group_button" else "empty_find_people_button"
                    )
                } else if (filtered.isEmpty()) {
                    EmptyStateView(
                        icon = if (effectiveFilter == ChatFilter.ARCHIVED) Icons.Rounded.Archive else Icons.Rounded.Search,
                        title = if (effectiveFilter == ChatFilter.ARCHIVED) strings.archivedBanner else strings.noMatchesTitle,
                        subtitle = strings.noMatchesSubtitle,
                        actionLabel = strings.clearFilters,
                        onAction = {
                            onSearchChanged("")
                            onFilterChanged(ChatFilter.ALL)
                        }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize(),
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

                Spacer(Modifier.height(4.dp))

                val metaParts = buildList {
                    if (conversation.isGroup) {
                        add("${conversation.participantUids.size} ${strings.membersTab}")
                    } else {
                        add(if (otherRole.key == "tutor") strings.roleTutor else strings.roleLearner)
                    }
                    if (conversation.subjectTag.isNotBlank()) {
                        add(conversation.subjectTag)
                    }
                    if (isSolved) {
                        add(strings.statusSolved)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isSolved) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = strings.statusSolved,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
