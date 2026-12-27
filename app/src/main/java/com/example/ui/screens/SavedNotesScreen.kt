package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChatRepository
import com.example.data.MediaCodecHelper
import com.example.data.VoicePlayer
import com.example.data.formatDuration
import com.example.data.formatFileSize
import com.example.model.BookmarkItem
import com.example.model.ChatFilter
import com.example.model.MessageType
import com.example.model.UiState
import com.example.ui.components.DocumentPreviewDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SubjectTagPill
import com.example.ui.components.canPreviewDocumentInApp
import com.example.ui.components.formatRelativeTime
import com.example.ui.i18n.LocalAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun SavedNotesScreen(
    bookmarksState: UiState<List<BookmarkItem>>,
    searchQuery: String,
    selectedFilter: ChatFilter,
    onSearchChanged: (String) -> Unit,
    onFilterChanged: (ChatFilter) -> Unit,
    onOpenConversation: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onShowError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(context) { VoicePlayer(context.applicationContext) }
    var activeAudioId by remember { mutableStateOf<String?>(null) }
    var isAudioPlaying by remember { mutableStateOf(false) }
    var audioProgress by remember { mutableFloatStateOf(0f) }
    var pollJob by remember { mutableStateOf<Job?>(null) }
    var fullScreenImage by remember { mutableStateOf<Pair<Bitmap, String>?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }
    var loadingDocId by remember { mutableStateOf<String?>(null) }
    var fileActionItem by remember { mutableStateOf<BookmarkItem?>(null) }
    var previewDocTarget by remember { mutableStateOf<Pair<File, BookmarkItem>?>(null) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    val repositoryLazy = remember(context) { lazy { ChatRepository(context.applicationContext) } }

    val allNotes = (bookmarksState as? UiState.Success)?.data.orEmpty()
    val exportText = remember(allNotes) { buildStudySheetText(allNotes) }

    // Pre-cache saved documents persistently on disk so they are available offline
    LaunchedEffect(allNotes) {
        scope.launch(Dispatchers.IO) {
            allNotes.filter { it.parsedType == MessageType.FILE }.forEach { bm ->
                val name = bm.fileName?.ifBlank { bm.text } ?: bm.text.ifBlank { "document" }
                if (!MediaCodecHelper.isDocCachedOffline(context, bm.messageId, name)) {
                    MediaCodecHelper.writeChunksToCache(
                        context = context,
                        messageId = bm.messageId,
                        fileName = name,
                        inlineBase64 = bm.fileData,
                        chunkLoader = { repositoryLazy.value.loadFileChunks(bm.conversationId, bm.messageId) }
                    )
                }
            }
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val src = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && src != null) {
            scope.launch {
                MediaCodecHelper.copyFileToUri(context, src, destUri)
                    .onSuccess { onShowError(strings.savedToDeviceLabel) }
                    .onFailure { onShowError(it.localizedMessage ?: "Could not save document.") }
            }
        }
    }

    fun prepareSavedDocument(bm: BookmarkItem, onReady: (File) -> Unit) {
        if (loadingDocId != null) return
        val name = bm.fileName?.ifBlank { bm.text } ?: bm.text.ifBlank { "document" }
        scope.launch {
            loadingDocId = bm.id
            val res = MediaCodecHelper.writeChunksToCache(
                context = context,
                messageId = bm.messageId,
                fileName = name,
                inlineBase64 = bm.fileData,
                chunkLoader = { repositoryLazy.value.loadFileChunks(bm.conversationId, bm.messageId) }
            )
            loadingDocId = null
            res
                .onSuccess(onReady)
                .onFailure { onShowError(it.localizedMessage ?: "Document is unavailable offline.") }
        }
    }

    val saveTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(exportText.toByteArray(Charsets.UTF_8))
                } ?: error("Could not open destination file.")
            }.onSuccess {
                onShowError("Study notes saved as .txt")
            }.onFailure {
                onShowError(it.localizedMessage ?: "Failed to save study notes.")
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pollJob?.cancel()
            player.stop()
        }
    }

    val savedFilters = remember {
        listOf(ChatFilter.ALL, ChatFilter.PHOTOS, ChatFilter.VOICE, ChatFilter.FILES, ChatFilter.POLLS, ChatFilter.TEXT)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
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
                        text = strings.savedTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = strings.savedSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (allNotes.isNotEmpty()) {
                    Box {
                        IconButton(
                            onClick = { showExportMenu = true },
                            modifier = Modifier.testTag("export_notes_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.IosShare,
                                contentDescription = strings.exportNotes,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.shareStudySheet) },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = {
                                    showExportMenu = false
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Mwalimu Q&A Zanzibar Study Notes")
                                        putExtra(Intent.EXTRA_TEXT, exportText)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, strings.exportNotes))
                                    }.onFailure {
                                        onShowError("No app available to share notes.")
                                    }
                                },
                                modifier = Modifier.testTag("export_share_sheet")
                            )
                            DropdownMenuItem(
                                text = { Text(strings.saveStudyFile) },
                                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                onClick = {
                                    showExportMenu = false
                                    saveTxtLauncher.launch("mwalimu_study_notes.txt")
                                },
                                modifier = Modifier.testTag("export_save_txt")
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChanged,
                placeholder = { Text(strings.searchSavedHint) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChanged("") }) {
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
                    .testTag("saved_search_input")
            )

            Spacer(Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(savedFilters) { filter ->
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
                        selected = selectedFilter == filter,
                        onClick = { onFilterChanged(filter) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        when (bookmarksState) {
            is UiState.Loading -> LoadingStateView()
            is UiState.Error -> ErrorStateView(bookmarksState.message)
            is UiState.Success -> {
                val filtered = remember(bookmarksState.data, searchQuery, selectedFilter) {
                    bookmarksState.data.filter { bm ->
                        val matchesQuery = if (searchQuery.isBlank()) true else {
                            bm.text.contains(searchQuery, ignoreCase = true) ||
                                bm.subjectTag.contains(searchQuery, ignoreCase = true) ||
                                bm.senderName.contains(searchQuery, ignoreCase = true) ||
                                bm.otherUserName.contains(searchQuery, ignoreCase = true)
                        }
                        val matchesType = when (selectedFilter) {
                            ChatFilter.PHOTOS -> bm.parsedType == MessageType.IMAGE
                            ChatFilter.VOICE -> bm.parsedType == MessageType.VOICE
                            ChatFilter.FILES -> bm.parsedType == MessageType.FILE
                            ChatFilter.POLLS -> bm.parsedType == MessageType.POLL
                            ChatFilter.TEXT -> bm.parsedType == MessageType.TEXT
                            else -> true
                        }
                        matchesQuery && matchesType
                    }
                }

                if (bookmarksState.data.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.BookmarkBorder,
                        title = strings.noSavedTitle,
                        subtitle = strings.noSavedSubtitle
                    )
                } else if (filtered.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.Search,
                        title = strings.noMatchesTitle,
                        subtitle = strings.noMatchesSubtitle,
                        actionLabel = strings.clearFilters,
                        onAction = {
                            onSearchChanged("")
                            onFilterChanged(ChatFilter.ALL)
                        }
                    )
                } else {
                    BoxWithConstraints(
                        modifier = Modifier
                            .widthIn(max = 960.dp)
                            .fillMaxSize()
                    ) {
                        val cols = if (maxWidth >= 680.dp) 2 else 1
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(cols),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtered, key = { it.id }) { bm ->
                                SavedBookmarkCard(
                                item = bm,
                                isPlaying = activeAudioId == bm.id && isAudioPlaying,
                                progress = if (activeAudioId == bm.id) audioProgress else 0f,
                                isFileLoading = loadingDocId == bm.id,
                                onImageClick = { bitmap -> fullScreenImage = bitmap to bm.text },
                                onFileClick = { fileActionItem = bm },
                                onToggleVoice = {
                                    val audio = bm.audioData ?: return@SavedBookmarkCard
                                    val playing = player.playOrToggle(
                                        messageId = bm.id,
                                        base64Audio = audio,
                                        speed = 1.0f,
                                        onPrepared = {
                                            activeAudioId = bm.id
                                            isAudioPlaying = true
                                            audioProgress = 0f
                                        },
                                        onComplete = {
                                            pollJob?.cancel()
                                            activeAudioId = null
                                            isAudioPlaying = false
                                            audioProgress = 0f
                                        },
                                        onError = { err ->
                                            pollJob?.cancel()
                                            onShowError(err)
                                            activeAudioId = null
                                            isAudioPlaying = false
                                        }
                                    )
                                    isAudioPlaying = playing
                                    if (playing) {
                                        activeAudioId = bm.id
                                        pollJob?.cancel()
                                        pollJob = scope.launch {
                                            while (isActive && player.isPlaying(bm.id)) {
                                                audioProgress = player.currentProgress(bm.id)
                                                delay(120L)
                                            }
                                        }
                                    } else {
                                        pollJob?.cancel()
                                    }
                                },
                                onOpenChat = { onOpenConversation(bm.conversationId) },
                                onRemove = {
                                    if (activeAudioId == bm.id) {
                                        pollJob?.cancel()
                                        player.stop()
                                        activeAudioId = null
                                        isAudioPlaying = false
                                    }
                                    onRemoveBookmark(bm.id)
                                }
                            )
                        }
                    }
                    }
                }
            }
        }
    }

    fullScreenImage?.let { (bitmap, caption) ->
        FullScreenImageDialog(
            bitmap = bitmap,
            caption = caption,
            onSaveToDevice = {
                scope.launch {
                    MediaCodecHelper.saveBitmapToGallery(
                        context = context.applicationContext,
                        bitmap = bitmap,
                        nameHint = caption.ifBlank { "Mwalimu_Saved_Photo" }
                    )
                        .onSuccess { onShowError(strings.savedToDeviceLabel) }
                        .onFailure { onShowError(it.localizedMessage ?: "Could not save photo.") }
                }
            },
            onDismiss = { fullScreenImage = null }
        )
    }

    fileActionItem?.let { bm ->
        val fileName = bm.fileName?.ifBlank { bm.text } ?: bm.text.ifBlank { "document" }
        val sizeText = bm.fileSizeBytes?.takeIf { it > 0L }?.let(::formatFileSize).orEmpty()
        AlertDialog(
            onDismissRequest = { fileActionItem = null },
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
                    if (canPreviewDocumentInApp(fileName, bm.fileMimeType)) {
                        ListItem(
                            headlineContent = { Text(strings.previewFileAction) },
                            leadingContent = {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            },
                            modifier = Modifier.clickable {
                                fileActionItem = null
                                prepareSavedDocument(bm) { file -> previewDocTarget = file to bm }
                            }
                        )
                    }
                    ListItem(
                        headlineContent = { Text(strings.openFileAction) },
                        leadingContent = { Icon(Icons.Rounded.OpenInNew, contentDescription = null) },
                        modifier = Modifier.clickable {
                            fileActionItem = null
                            prepareSavedDocument(bm) { file ->
                                MediaCodecHelper.openCachedFile(context, file, fileName, bm.fileMimeType)
                                    .onFailure { onShowError(it.localizedMessage ?: "Could not open file.") }
                            }
                        }
                    )
                    ListItem(
                        headlineContent = { Text(strings.saveFileAction) },
                        leadingContent = { Icon(Icons.Rounded.Download, contentDescription = null) },
                        modifier = Modifier.clickable {
                            fileActionItem = null
                            prepareSavedDocument(bm) { file ->
                                pendingSaveFile = file
                                saveDocumentLauncher.launch(fileName)
                            }
                        }
                    )
                    ListItem(
                        headlineContent = { Text(strings.shareFileAction) },
                        leadingContent = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        modifier = Modifier.clickable {
                            fileActionItem = null
                            prepareSavedDocument(bm) { file ->
                                MediaCodecHelper.shareCachedFile(context, file, fileName, bm.fileMimeType)
                                    .onFailure { onShowError(it.localizedMessage ?: "Could not share file.") }
                            }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { fileActionItem = null }) { Text(strings.cancel) }
            }
        )
    }

    previewDocTarget?.let { (file, bm) ->
        val fileName = bm.fileName?.ifBlank { bm.text } ?: bm.text.ifBlank { "document" }
        DocumentPreviewDialog(
            file = file,
            fileName = fileName,
            mimeType = bm.fileMimeType,
            fileSizeBytes = bm.fileSizeBytes,
            onOpenExternal = {
                MediaCodecHelper.openCachedFile(context, file, fileName, bm.fileMimeType)
                    .onFailure { onShowError(it.localizedMessage ?: "Could not open file.") }
            },
            onSave = {
                pendingSaveFile = file
                saveDocumentLauncher.launch(fileName)
            },
            onShare = {
                MediaCodecHelper.shareCachedFile(context, file, fileName, bm.fileMimeType)
                    .onFailure { onShowError(it.localizedMessage ?: "Could not share file.") }
            },
            onDismiss = { previewDocTarget = null }
        )
    }
}

@Composable
private fun SavedBookmarkCard(
    item: BookmarkItem,
    isPlaying: Boolean,
    progress: Float,
    isFileLoading: Boolean,
    onImageClick: (Bitmap) -> Unit,
    onFileClick: () -> Unit,
    onToggleVoice: () -> Unit,
    onOpenChat: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Text(
                        text = item.senderName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.subjectTag.isNotBlank()) SubjectTagPill(item.subjectTag)
                }
                Text(
                    text = formatRelativeTime(item.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (item.parsedType) {
                MessageType.IMAGE -> {
                    val bitmap = remember(item.id, item.imageData) {
                        MediaCodecHelper.decodeImage("bm_${item.id}", item.imageData)
                    }
                    if (bitmap != null) {
                        val ratio = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat())
                            .coerceIn(0.75f, 1.8f)
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = item.text.ifBlank { "Saved study photo" },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                                .heightIn(max = 220.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onImageClick(bitmap) }
                        )
                    }
                    if (item.text.isNotBlank()) {
                        Text(text = item.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                MessageType.VOICE -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clickable(onClick = onToggleVoice),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Text(
                            text = formatDuration((item.audioDurationSec ?: 0L).toInt()),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                MessageType.FILE -> {
                    val fileName = item.fileName?.ifBlank { item.text } ?: item.text.ifBlank { "Shared document" }
                    val sizeLabel = item.fileSizeBytes?.takeIf { it > 0L }?.let(::formatFileSize).orEmpty()
                    val offlineReady = remember(item.id, item.fileData, fileName) {
                        !item.fileData.isNullOrBlank() ||
                            MediaCodecHelper.isDocCachedOffline(context, item.messageId, fileName)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                            .clickable(onClick = onFileClick)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (sizeLabel.isNotBlank()) {
                                    Text(
                                        text = sizeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (offlineReady) {
                                    Icon(
                                        imageVector = Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = strings.savedOfflineBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        if (isFileLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = strings.openDocument,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                MessageType.POLL -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Poll,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = item.text.ifBlank { "Poll / Quiz" },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                MessageType.TEXT -> {
                    Text(text = item.text, style = MaterialTheme.typography.bodyLarge)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onOpenChat) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.openOriginalChat)
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkRemove,
                        contentDescription = strings.removeNote,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun buildStudySheetText(notes: List<BookmarkItem>): String = buildString {
    appendLine("Mwalimu Q&A Zanzibar — Saved Study Notes")
    appendLine("=========================================")
    appendLine()
    notes.forEachIndexed { idx, bm ->
        val header = buildString {
            append("${idx + 1}. ")
            if (bm.subjectTag.isNotBlank()) append("[${bm.subjectTag}] ")
            append(bm.senderName.ifBlank { "Study Partner" })
        }
        appendLine(header)
        val body = when (bm.parsedType) {
            MessageType.IMAGE -> bm.text.ifBlank { "[Photo of work]" }
            MessageType.VOICE -> "[Voice explanation · ${formatDuration((bm.audioDurationSec ?: 0L).toInt())}]"
            MessageType.FILE -> "[Document] ${bm.text.ifBlank { "Attached file" }}"
            MessageType.POLL -> "[Poll / Quiz] ${bm.text}"
            MessageType.TEXT -> bm.text
        }
        appendLine(body)
        appendLine()
    }
}
