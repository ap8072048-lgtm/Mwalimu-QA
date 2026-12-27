package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.data.EncodedFile
import com.example.data.EncodedImage
import com.example.data.MediaCodecHelper
import com.example.data.VoicePlayer
import com.example.data.VoiceRecorder
import com.example.data.friendlyErrorMessage
import com.example.model.BlockedUser
import com.example.model.BookmarkItem
import com.example.model.ChatFilter
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationStatus
import com.example.model.MessageType
import com.example.model.MessageUiItem
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class HomeViewModel(
    private val repository: ChatRepository,
    val currentUserId: String
) : ViewModel() {

    val myProfileState: StateFlow<UiState<UserProfile?>> = repository.observeMyProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            unwrapOrRethrow(error)?.let { emit(UiState.Error(friendlyErrorMessage(it))) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val privateEmailState: StateFlow<String> = repository.observePrivateEmail(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error)?.let { emit("") }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ""
        )

    val directoryState: StateFlow<UiState<List<UserProfile>>> = repository.observeDirectory(currentUserId)
        .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
        .catch { error ->
            unwrapOrRethrow(error)?.let { emit(UiState.Error(friendlyErrorMessage(it))) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val conversationsState: StateFlow<UiState<List<Conversation>>> = repository.observeConversations(currentUserId)
        .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
        .catch { error ->
            unwrapOrRethrow(error)?.let { emit(UiState.Error(friendlyErrorMessage(it))) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val bookmarksState: StateFlow<UiState<List<BookmarkItem>>> = repository.observeBookmarks(currentUserId)
        .map<List<BookmarkItem>, UiState<List<BookmarkItem>>> { UiState.Success(it) }
        .catch { error ->
            unwrapOrRethrow(error)?.let { emit(UiState.Error(friendlyErrorMessage(it))) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val blockedUsersState: StateFlow<List<BlockedUser>> = repository.observeBlockedUsers(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error)?.let { emit(emptyList()) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val _chatSearchQuery = MutableStateFlow("")
    val chatSearchQuery: StateFlow<String> = _chatSearchQuery.asStateFlow()

    private val _chatFilter = MutableStateFlow(ChatFilter.ALL)
    val chatFilter: StateFlow<ChatFilter> = _chatFilter.asStateFlow()

    private val _directorySearchQuery = MutableStateFlow("")
    val directorySearchQuery: StateFlow<String> = _directorySearchQuery.asStateFlow()

    private val _directoryRoleFilter = MutableStateFlow<UserRole?>(null)
    val directoryRoleFilter: StateFlow<UserRole?> = _directoryRoleFilter.asStateFlow()

    private val _savedSearchQuery = MutableStateFlow("")
    val savedSearchQuery: StateFlow<String> = _savedSearchQuery.asStateFlow()

    private val _savedFilter = MutableStateFlow(ChatFilter.ALL)
    val savedFilter: StateFlow<ChatFilter> = _savedFilter.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    fun updateChatSearch(query: String) { _chatSearchQuery.value = query }
    fun updateChatFilter(filter: ChatFilter) { _chatFilter.value = filter }
    fun updateDirectorySearch(query: String) { _directorySearchQuery.value = query }
    fun updateDirectoryRoleFilter(role: UserRole?) { _directoryRoleFilter.value = role }
    fun updateSavedSearch(query: String) { _savedSearchQuery.value = query }
    fun updateSavedFilter(filter: ChatFilter) { _savedFilter.value = filter }
    fun consumeSnackbar() { _snackbarMessage.value = null }
    fun showMessage(msg: String) { _snackbarMessage.value = msg }

    fun pingPresence() {
        viewModelScope.launch { repository.updateLastSeen() }
    }

    fun registerFcmToken(token: String) {
        viewModelScope.launch { repository.registerFcmToken(token) }
    }

    suspend fun removeFcmToken(token: String) {
        repository.removeFcmToken(token)
    }

    fun deleteAccount(
        reauthenticate: suspend () -> Result<Unit>,
        onFinalizeAuthDelete: suspend () -> Result<Unit>,
        onSuccess: () -> Unit
    ) {
        if (_isDeletingAccount.value) return
        viewModelScope.launch {
            _isDeletingAccount.value = true
            val reauth = reauthenticate()
            if (reauth.isFailure) {
                _isDeletingAccount.value = false
                _snackbarMessage.value = reauth.exceptionOrNull()?.localizedMessage ?: "Account verification failed."
                return@launch
            }
            val dataRes = repository.deleteAccountData()
            if (dataRes.isFailure) {
                _isDeletingAccount.value = false
                _snackbarMessage.value = friendlyErrorMessage(dataRes.exceptionOrNull() ?: Exception("Delete failed"))
                return@launch
            }
            val authRes = onFinalizeAuthDelete()
            _isDeletingAccount.value = false
            authRes
                .onSuccess { onSuccess() }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete sign-in account." }
        }
    }

    fun saveProfile(
        displayName: String,
        role: UserRole,
        subject: String,
        school: String,
        bio: String,
        officeHours: String,
        availableNow: Boolean,
        photoUrl: String,
        email: String?,
        isNewProfile: Boolean,
        onSaved: () -> Unit = {}
    ) {
        if (displayName.trim().isEmpty()) {
            _snackbarMessage.value = "Please enter your name."
            return
        }
        viewModelScope.launch {
            _isSavingProfile.value = true
            val result = repository.saveUserProfile(
                displayName = displayName,
                role = role,
                subject = subject,
                school = school,
                bio = bio,
                officeHours = officeHours,
                availableNow = availableNow,
                photoUrl = photoUrl,
                privateEmail = email,
                isNewProfile = isNewProfile
            )
            _isSavingProfile.value = false
            result
                .onSuccess {
                    if (!isNewProfile) _snackbarMessage.value = "Profile saved"
                    onSaved()
                }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun toggleAvailability(availableNow: Boolean) {
        viewModelScope.launch {
            repository.toggleAvailability(availableNow)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun removeBookmark(bookmarkId: String) {
        viewModelScope.launch {
            repository.removeBookmark(bookmarkId)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch {
            repository.setUserBlocked(blockedUid, "", false)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun openConversationWith(
        myProfile: UserProfile,
        otherProfile: UserProfile,
        subjectTag: String,
        onReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.getOrCreateConversation(myProfile, otherProfile, subjectTag)
                .onSuccess { onReady(it) }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun createStudyGroup(
        myProfile: UserProfile,
        name: String,
        description: String,
        subjectTag: String,
        members: List<UserProfile>,
        onReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.createStudyGroup(myProfile, name, description, subjectTag, members)
                .onSuccess { onReady(it) }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun joinGroupByCode(
        myProfile: UserProfile,
        code: String,
        onReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.joinGroupByCode(myProfile, code)
                .onSuccess { onReady(it) }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun setConversationPin(conversationId: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.setConversationPin(conversationId, pinned)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun setConversationMute(conversationId: String, muted: Boolean) {
        viewModelScope.launch {
            repository.setConversationMute(conversationId, muted)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun setConversationArchive(conversationId: String, archived: Boolean) {
        viewModelScope.launch {
            repository.setConversationArchive(conversationId, archived)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun clearConversation(conversationId: String) {
        viewModelScope.launch {
            repository.clearConversationForMe(conversationId)
                .onSuccess { _snackbarMessage.value = "Chat cleared" }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

data class AudioPlaybackUi(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1.0f
)

data class RecordingUi(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val isLocked: Boolean = false,
    val elapsedSec: Int = 0,
    val liveBars: List<Int> = emptyList()
)

class ConversationViewModel(
    private val repository: ChatRepository,
    val currentUserId: String,
    val conversationId: String,
    private val voiceRecorder: VoiceRecorder,
    private val voicePlayer: VoicePlayer
) : ViewModel() {

    val conversationState: StateFlow<UiState<Conversation?>> =
        repository.observeConversation(currentUserId, conversationId)
            .map<Conversation?, UiState<Conversation?>> { UiState.Success(it) }
            .catch { error ->
                unwrapOrRethrow(error)?.let { emit(UiState.Error(friendlyErrorMessage(it))) }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val otherUserProfileState: StateFlow<UserProfile?> = conversationState
        .map { state ->
            val conv = (state as? UiState.Success)?.data
            if (conv != null && !conv.isGroup) conv.otherUid(currentUserId) else null
        }
        .distinctUntilChanged()
        .flatMapLatest { otherUid ->
            if (otherUid.isNullOrBlank() || otherUid == currentUserId) flowOf(null)
            else repository.observeUserProfile(otherUid).catch { emit(null) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val messagesState: StateFlow<UiState<List<MessageUiItem>>> =
        repository.observeMessages(currentUserId, conversationId)
            .map<List<MessageUiItem>, UiState<List<MessageUiItem>>> { UiState.Success(it) }
            .catch { error ->
                unwrapOrRethrow(error)?.let { emit(UiState.Error(friendlyErrorMessage(it))) }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val bookmarksState: StateFlow<List<BookmarkItem>> =
        repository.observeBookmarks(currentUserId)
            .catch { error ->
                unwrapOrRethrow(error)?.let { emit(emptyList()) }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val blockedUsersState: StateFlow<List<BlockedUser>> =
        repository.observeBlockedUsers(currentUserId)
            .catch { error ->
                unwrapOrRethrow(error)?.let { emit(emptyList()) }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _replyingToMessage = MutableStateFlow<ChatMessage?>(null)
    val replyingToMessage: StateFlow<ChatMessage?> = _replyingToMessage.asStateFlow()

    private val _selectedMessageIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedMessageIds: StateFlow<Set<String>> = _selectedMessageIds.asStateFlow()

    private val _pendingImage = MutableStateFlow<EncodedImage?>(null)
    val pendingImage: StateFlow<EncodedImage?> = _pendingImage.asStateFlow()

    private val _pendingFile = MutableStateFlow<EncodedFile?>(null)
    val pendingFile: StateFlow<EncodedFile?> = _pendingFile.asStateFlow()

    private val _isPreparingMedia = MutableStateFlow(false)
    val isPreparingMedia: StateFlow<Boolean> = _isPreparingMedia.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _isLoadingFileMessageId = MutableStateFlow<String?>(null)
    val isLoadingFileMessageId: StateFlow<String?> = _isLoadingFileMessageId.asStateFlow()

    private val _searchOpen = MutableStateFlow(false)
    val searchOpen: StateFlow<Boolean> = _searchOpen.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _messageFilter = MutableStateFlow(ChatFilter.ALL)
    val messageFilter: StateFlow<ChatFilter> = _messageFilter.asStateFlow()

    private val _activeMatchIndex = MutableStateFlow(0)
    val activeMatchIndex: StateFlow<Int> = _activeMatchIndex.asStateFlow()

    private val _recording = MutableStateFlow(RecordingUi())
    val recording: StateFlow<RecordingUi> = _recording.asStateFlow()

    private val _playback = MutableStateFlow(AudioPlaybackUi())
    val playback: StateFlow<AudioPlaybackUi> = _playback.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var recordJob: Job? = null
    private var playbackJob: Job? = null
    private var typingClearJob: Job? = null
    private var lastTypingPingMs: Long = 0L

    fun loadInitialDraft(draft: String) {
        if (_composerText.value.isEmpty() && draft.isNotBlank()) {
            _composerText.value = draft
        }
    }

    fun onComposerChanged(text: String) {
        _composerText.value = text
        if (_editingMessage.value != null) return
        val now = System.currentTimeMillis()
        if (text.isNotBlank()) {
            if (now - lastTypingPingMs >= 4_000L) {
                lastTypingPingMs = now
                viewModelScope.launch { repository.setTyping(conversationId, true) }
            }
            typingClearJob?.cancel()
            typingClearJob = viewModelScope.launch {
                delay(5_000L)
                repository.setTyping(conversationId, false)
            }
        } else {
            typingClearJob?.cancel()
            lastTypingPingMs = 0L
            viewModelScope.launch { repository.setTyping(conversationId, false) }
        }
    }

    fun consumeSnackbar() { _snackbarMessage.value = null }
    fun showMessage(msg: String) { _snackbarMessage.value = msg }

    fun markRead() {
        viewModelScope.launch { repository.markConversationRead(conversationId) }
    }

    fun toggleSearch() {
        val next = !_searchOpen.value
        _searchOpen.value = next
        if (!next) {
            _searchQuery.value = ""
            _messageFilter.value = ChatFilter.ALL
            _activeMatchIndex.value = 0
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        _activeMatchIndex.value = 0
    }

    fun onMessageFilterChanged(filter: ChatFilter) {
        _messageFilter.value = filter
        _activeMatchIndex.value = 0
    }

    fun stepSearchMatch(delta: Int, totalMatches: Int) {
        if (totalMatches <= 0) return
        _activeMatchIndex.value = (_activeMatchIndex.value + delta + totalMatches) % totalMatches
    }

    // --- Multi-Select ---

    fun startSelecting(messageId: String) {
        _selectedMessageIds.value = setOf(messageId)
    }

    fun toggleSelection(messageId: String) {
        _selectedMessageIds.update { current ->
            if (messageId in current) current - messageId else current + messageId
        }
    }

    fun clearSelection() {
        _selectedMessageIds.value = emptySet()
    }

    fun bulkSaveSelected(context: Context? = null) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        val selected = selectedMessages()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            repository.bulkSaveBookmarks(conv, selected)
                .onSuccess { count ->
                    if (context != null) {
                        val appCtx = context.applicationContext
                        launch(Dispatchers.IO) {
                            selected.forEach { msg ->
                                if (!msg.deleted && msg.parsedType == MessageType.FILE) {
                                    val name = msg.fileName.orEmpty().ifBlank { "document" }
                                    MediaCodecHelper.writeChunksToCache(
                                        context = appCtx,
                                        messageId = msg.id,
                                        fileName = name,
                                        inlineBase64 = msg.fileData,
                                        chunkLoader = { repository.loadFileChunks(conversationId, msg.id) }
                                    )
                                }
                            }
                        }
                    }
                    _snackbarMessage.value = "Saved $count ${if (count == 1) "note" else "notes"}"
                    clearSelection()
                }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun bulkDeleteSelected() {
        val all = (messagesState.value as? UiState.Success)?.data.orEmpty().map { it.message }
        val selected = selectedMessages()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            repository.bulkSoftDeleteMessages(conversationId, selected, all.lastOrNull()?.id)
                .onSuccess { count ->
                    _snackbarMessage.value = if (count > 0) "Deleted $count message(s)" else "Only your own messages can be deleted"
                    clearSelection()
                }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun selectedMessages(): List<ChatMessage> {
        val ids = _selectedMessageIds.value
        if (ids.isEmpty()) return emptyList()
        return (messagesState.value as? UiState.Success)?.data.orEmpty()
            .map { it.message }
            .filter { it.id in ids }
    }

    fun forwardMessages(
        messages: List<ChatMessage>,
        targetConversation: Conversation,
        senderName: String,
        onDone: () -> Unit = {}
    ) {
        if (messages.isEmpty()) return
        viewModelScope.launch {
            repository.forwardMessages(messages, targetConversation, senderName)
                .onSuccess { count ->
                    _snackbarMessage.value = "Forwarded $count message(s) to ${targetConversation.otherName(currentUserId)}"
                    clearSelection()
                    onDone()
                }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    // --- Edit / Reply / Media ---

    fun startEditing(message: ChatMessage) {
        if (message.deleted || message.senderId != currentUserId) return
        _pendingImage.value = null
        _pendingFile.value = null
        _replyingToMessage.value = null
        _editingMessage.value = message
        _composerText.value = message.text
    }

    fun cancelEditing() {
        _editingMessage.value = null
        _composerText.value = ""
    }

    fun startReplying(message: ChatMessage) {
        if (message.deleted) return
        _editingMessage.value = null
        _replyingToMessage.value = message
    }

    fun cancelReplying() { _replyingToMessage.value = null }
    fun clearPendingImage() { _pendingImage.value = null }
    fun clearPendingFile() { _pendingFile.value = null }

    fun stageImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            _editingMessage.value = null
            _pendingFile.value = null
            _isPreparingMedia.value = true
            val result = MediaCodecHelper.encodeImageFromUri(context, uri)
            _isPreparingMedia.value = false
            result
                .onSuccess { image -> _pendingImage.value = image }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to process photo." }
        }
    }

    fun stageAnnotatedBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _editingMessage.value = null
            _pendingFile.value = null
            _isPreparingMedia.value = true
            val result = MediaCodecHelper.encodeBitmap(bitmap)
            _isPreparingMedia.value = false
            result
                .onSuccess { image -> _pendingImage.value = image }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save markup." }
        }
    }

    fun stageFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _editingMessage.value = null
            _pendingImage.value = null
            _isPreparingMedia.value = true
            val encoded = MediaCodecHelper.encodeFileFromUri(context, uri)
            _isPreparingMedia.value = false
            encoded
                .onSuccess { file -> _pendingFile.value = file }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not attach file." }
        }
    }

    fun attachAndSendImage(context: Context, uri: Uri, senderName: String) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: run {
            _snackbarMessage.value = "Chat is still loading."
            return
        }
        val replying = _replyingToMessage.value
        viewModelScope.launch {
            _editingMessage.value = null
            _isPreparingMedia.value = true
            val result = MediaCodecHelper.encodeImageFromUri(context, uri)
            _isPreparingMedia.value = false
            result
                .onSuccess { image ->
                    _isSending.value = true
                    val res = repository.sendImageMessage(conv, senderName, image, "", replying)
                    _isSending.value = false
                    res.onSuccess { _replyingToMessage.value = null }
                       .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to attach photo." }
        }
    }

    fun sendAnnotatedBitmap(bitmap: Bitmap, senderName: String) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: run {
            _snackbarMessage.value = "Chat is still loading."
            return
        }
        val replying = _replyingToMessage.value
        viewModelScope.launch {
            _isPreparingMedia.value = true
            val result = MediaCodecHelper.encodeBitmap(bitmap)
            _isPreparingMedia.value = false
            result
                .onSuccess { image ->
                    _isSending.value = true
                    val res = repository.sendImageMessage(conv, senderName, image, "", replying)
                    _isSending.value = false
                    res.onSuccess { _replyingToMessage.value = null }
                       .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save markup." }
        }
    }

    fun attachAndSendFile(context: Context, uri: Uri, senderName: String) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: run {
            _snackbarMessage.value = "Chat is still loading."
            return
        }
        val replying = _replyingToMessage.value
        viewModelScope.launch {
            _isPreparingMedia.value = true
            val encoded = MediaCodecHelper.encodeFileFromUri(context, uri)
            _isPreparingMedia.value = false
            encoded
                .onSuccess { file ->
                    _isSending.value = true
                    val res = repository.sendFileMessage(conv, senderName, file, "", replying)
                    _isSending.value = false
                    res
                        .onSuccess { msgId ->
                            _replyingToMessage.value = null
                            val appCtx = context.applicationContext
                            viewModelScope.launch(Dispatchers.IO) {
                                MediaCodecHelper.persistEncodedFile(appCtx, msgId, file)
                            }
                        }
                        .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not attach file." }
        }
    }

    fun cacheInlineDocumentsOffline(context: Context, messages: List<ChatMessage>) {
        val appCtx = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            messages.forEach { msg ->
                if (!msg.deleted && msg.parsedType == MessageType.FILE && !msg.fileData.isNullOrBlank()) {
                    val name = msg.fileName.orEmpty().ifBlank { "document" }
                    if (!MediaCodecHelper.isDocCachedOffline(appCtx, msg.id, name)) {
                        MediaCodecHelper.writeChunksToCache(
                            context = appCtx,
                            messageId = msg.id,
                            fileName = name,
                            inlineBase64 = msg.fileData,
                            chunkLoader = { Result.success(emptyList()) }
                        )
                    }
                }
            }
        }
    }

    fun saveImageToDevice(context: Context, bitmap: Bitmap, caption: String = "") {
        val appCtx = context.applicationContext
        viewModelScope.launch {
            MediaCodecHelper.saveBitmapToGallery(
                context = appCtx,
                bitmap = bitmap,
                nameHint = caption.ifBlank { "Mwalimu_Photo" }
            )
                .onSuccess { _snackbarMessage.value = "Saved to device" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not save photo to device." }
        }
    }

    fun prepareSharedFile(
        context: Context,
        message: ChatMessage,
        onReady: (File) -> Unit
    ) {
        if (_isLoadingFileMessageId.value != null) return
        viewModelScope.launch {
            _isLoadingFileMessageId.value = message.id
            val fileRes = MediaCodecHelper.writeChunksToCache(
                context = context,
                messageId = message.id,
                fileName = message.fileName.orEmpty().ifBlank { "document" },
                inlineBase64 = message.fileData,
                chunkLoader = { repository.loadFileChunks(conversationId, message.id) }
            )
            _isLoadingFileMessageId.value = null
            fileRes
                .onSuccess(onReady)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not load document." }
        }
    }

    fun sendPoll(
        senderName: String,
        question: String,
        options: List<String>,
        correctIndex: Int?,
        explanation: String?
    ) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: run {
            _snackbarMessage.value = "Chat is still loading."
            return
        }
        viewModelScope.launch {
            _isSending.value = true
            val res = repository.sendPollMessage(conv, senderName, question, options, correctIndex, explanation)
            _isSending.value = false
            res.onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun voteOnPoll(message: ChatMessage, optionIndex: Int) {
        viewModelScope.launch {
            repository.voteOnPoll(conversationId, message, optionIndex)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun submitComposer(senderName: String, context: Context? = null, onSent: () -> Unit = {}) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: run {
            _snackbarMessage.value = "Chat is still loading."
            return
        }
        val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty().map { it.message }
        val editing = _editingMessage.value
        val replying = _replyingToMessage.value
        val image = _pendingImage.value
        val file = _pendingFile.value
        val text = _composerText.value

        typingClearJob?.cancel()
        lastTypingPingMs = 0L

        if (editing != null) {
            val isLatest = currentMessages.lastOrNull()?.id == editing.id
            viewModelScope.launch {
                _isSending.value = true
                val result = repository.editMessage(conversationId, editing, text, isLatest)
                _isSending.value = false
                result
                    .onSuccess {
                        _editingMessage.value = null
                        _composerText.value = ""
                        onSent()
                    }
                    .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
            }
        } else if (image != null) {
            viewModelScope.launch {
                _isSending.value = true
                val result = repository.sendImageMessage(conv, senderName, image, text, replying)
                _isSending.value = false
                result
                    .onSuccess {
                        _pendingImage.value = null
                        _replyingToMessage.value = null
                        _composerText.value = ""
                        onSent()
                    }
                    .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
            }
        } else if (file != null) {
            viewModelScope.launch {
                _isSending.value = true
                val result = repository.sendFileMessage(conv, senderName, file, text, replying)
                _isSending.value = false
                result
                    .onSuccess { msgId ->
                        _pendingFile.value = null
                        _replyingToMessage.value = null
                        _composerText.value = ""
                        if (context != null) {
                            val appCtx = context.applicationContext
                            viewModelScope.launch(Dispatchers.IO) {
                                MediaCodecHelper.persistEncodedFile(appCtx, msgId, file)
                            }
                        }
                        onSent()
                    }
                    .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
            }
        } else if (text.isNotBlank()) {
            viewModelScope.launch {
                _isSending.value = true
                val result = repository.sendTextMessage(conv, senderName, text, replying)
                _isSending.value = false
                result
                    .onSuccess {
                        _replyingToMessage.value = null
                        _composerText.value = ""
                        onSent()
                    }
                    .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
            }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleReaction(conversationId, message, emoji)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun toggleBookmark(message: ChatMessage, context: Context? = null) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        val bmId = BookmarkItem.deterministicId(conv.id, message.id)
        val currentlySaved = bookmarksState.value.any { it.id == bmId || (it.conversationId == conv.id && it.messageId == message.id) }
        viewModelScope.launch {
            repository.toggleBookmark(conv, message, currentlySaved)
                .onSuccess { saved ->
                    if (saved && context != null && message.parsedType == MessageType.FILE) {
                        val appCtx = context.applicationContext
                        launch(Dispatchers.IO) {
                            MediaCodecHelper.writeChunksToCache(
                                context = appCtx,
                                messageId = message.id,
                                fileName = message.fileName.orEmpty().ifBlank { "document" },
                                inlineBase64 = message.fileData,
                                chunkLoader = { repository.loadFileChunks(conversationId, message.id) }
                            )
                        }
                    }
                    _snackbarMessage.value = if (saved) "Saved to Notes" else "Removed from Notes"
                }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun toggleSolvedStatus() {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        val next = if (conv.parsedStatus == ConversationStatus.SOLVED) {
            ConversationStatus.OPEN
        } else {
            ConversationStatus.SOLVED
        }
        viewModelScope.launch {
            repository.updateConversationStatus(conversationId, next)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun pinOrUnpinMessage(message: ChatMessage?) {
        viewModelScope.launch {
            repository.pinMessage(conversationId, message)
                .onSuccess {
                    _snackbarMessage.value = if (message != null) "Answer pinned" else "Unpinned"
                }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun setConversationPin(pinned: Boolean) {
        viewModelScope.launch {
            repository.setConversationPin(conversationId, pinned)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun setConversationMute(muted: Boolean) {
        viewModelScope.launch {
            repository.setConversationMute(conversationId, muted)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun setConversationArchive(archived: Boolean) {
        viewModelScope.launch {
            repository.setConversationArchive(conversationId, archived)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun clearChatForMe() {
        viewModelScope.launch {
            repository.clearConversationForMe(conversationId)
                .onSuccess { _snackbarMessage.value = "Chat cleared" }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun addMemberToGroup(member: UserProfile) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.addMemberToGroup(conv, member)
                .onSuccess { _snackbarMessage.value = "Added ${member.displayName}" }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun removeMemberFromGroup(targetUid: String) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.removeMemberFromGroup(conv, targetUid)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun updateGroupDetails(name: String, description: String) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.updateGroupDetails(conv, name, description)
                .onSuccess { _snackbarMessage.value = "Group updated" }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun setGroupMemberAdmin(targetUid: String, makeAdmin: Boolean) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.setGroupMemberAdmin(conv, targetUid, makeAdmin)
                .onSuccess {
                    _snackbarMessage.value = if (makeAdmin) "Member promoted to admin" else "Admin role removed"
                }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun regenerateInviteCode() {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.regenerateInviteCode(conv)
                .onSuccess { code -> _snackbarMessage.value = "New invite code: $code" }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun revokeInviteCode() {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.revokeInviteCode(conv)
                .onSuccess { _snackbarMessage.value = "Invite code revoked" }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun leaveGroup(onLeft: () -> Unit) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.leaveGroup(conv)
                .onSuccess { onLeft() }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun setUserBlocked(otherUid: String, otherName: String, block: Boolean) {
        viewModelScope.launch {
            repository.setUserBlocked(otherUid, otherName, block)
                .onSuccess {
                    _snackbarMessage.value = if (block) "User blocked" else "User unblocked"
                }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun submitReport(otherUid: String, otherName: String, reason: String, details: String) {
        viewModelScope.launch {
            repository.submitSafetyReport(otherUid, otherName, conversationId, reason, details)
                .onSuccess { _snackbarMessage.value = "Report submitted. Thank you for helping keep Mwalimu Q&A Zanzibar safe." }
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun deleteForEveryone(message: ChatMessage) {
        val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty().map { it.message }
        val isLatest = currentMessages.lastOrNull()?.id == message.id
        if (_playback.value.activeMessageId == message.id) stopPlayback()
        if (_editingMessage.value?.id == message.id) cancelEditing()
        if (_replyingToMessage.value?.id == message.id) cancelReplying()

        viewModelScope.launch {
            repository.softDeleteMessage(conversationId, message, isLatest)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun deleteForMe(message: ChatMessage) {
        if (_playback.value.activeMessageId == message.id) stopPlayback()
        if (_editingMessage.value?.id == message.id) cancelEditing()
        if (_replyingToMessage.value?.id == message.id) cancelReplying()

        viewModelScope.launch {
            repository.deleteMessageForMe(conversationId, message.id)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun deletePermanently(message: ChatMessage) {
        val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty().map { it.message }
        if (_playback.value.activeMessageId == message.id) stopPlayback()
        if (_editingMessage.value?.id == message.id) cancelEditing()
        if (_replyingToMessage.value?.id == message.id) cancelReplying()

        viewModelScope.launch {
            repository.hardDeleteMessage(conversationId, message, currentMessages)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    fun updateSubjectTag(subject: String) {
        viewModelScope.launch {
            repository.updateConversationSubject(conversationId, subject)
                .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
        }
    }

    // --- Voice Recording (with lock + pause/resume) ---

    fun startVoiceRecording() {
        stopPlayback()
        _editingMessage.value = null
        _pendingImage.value = null
        _pendingFile.value = null
        val started = voiceRecorder.start()
        if (started.isFailure) {
            _snackbarMessage.value = started.exceptionOrNull()?.localizedMessage
                ?: "Could not start voice recording."
            return
        }
        _recording.value = RecordingUi(isRecording = true, isPaused = false, isLocked = false, elapsedSec = 0, liveBars = listOf(14))
        recordJob?.cancel()
        recordJob = viewModelScope.launch {
            while (isActive && voiceRecorder.isRecording) {
                val paused = voiceRecorder.isPaused
                val sec = voiceRecorder.elapsedSeconds()
                if (!paused) {
                    val amp = voiceRecorder.sampleAmplitude()
                    _recording.update { state ->
                        val updatedBars = (state.liveBars + amp).takeLast(24)
                        state.copy(isRecording = true, isPaused = false, elapsedSec = sec, liveBars = updatedBars)
                    }
                } else {
                    _recording.update { state -> state.copy(isPaused = true, elapsedSec = sec) }
                }
                if (sec >= 60) break
                delay(140L)
            }
        }
    }

    fun togglePauseRecording() {
        if (!voiceRecorder.isRecording) return
        if (voiceRecorder.isPaused) {
            if (voiceRecorder.resume()) {
                _recording.update { it.copy(isPaused = false) }
            }
        } else {
            if (voiceRecorder.pause()) {
                _recording.update { it.copy(isPaused = true) }
            }
        }
    }

    fun toggleLockRecording() {
        _recording.update { it.copy(isLocked = !it.isLocked) }
    }

    fun cancelVoiceRecording() {
        recordJob?.cancel()
        recordJob = null
        voiceRecorder.stopAndDiscard()
        _recording.value = RecordingUi()
    }

    fun sendVoiceRecording(senderName: String) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: run {
            cancelVoiceRecording()
            _snackbarMessage.value = "Chat is still loading."
            return
        }
        val replying = _replyingToMessage.value
        recordJob?.cancel()
        recordJob = null
        val encoded = voiceRecorder.stopAndEncode()
        _recording.value = RecordingUi()
        encoded
            .onSuccess { voice ->
                viewModelScope.launch {
                    _isSending.value = true
                    val result = repository.sendVoiceMessage(conv, senderName, voice, replying)
                    _isSending.value = false
                    result
                        .onSuccess { _replyingToMessage.value = null }
                        .onFailure { _snackbarMessage.value = friendlyErrorMessage(it) }
                }
            }
            .onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Voice recording failed."
            }
    }

    // --- Voice Playback ---

    fun toggleVoicePlayback(messageId: String, audioBase64: String?) {
        val audio = audioBase64 ?: return
        val speed = _playback.value.speed
        val nowPlaying = voicePlayer.playOrToggle(
            messageId = messageId,
            base64Audio = audio,
            speed = speed,
            onPrepared = { durationMs ->
                _playback.update {
                    it.copy(
                        activeMessageId = messageId,
                        durationMs = durationMs,
                        progress = 0f,
                        positionMs = 0,
                        isPlaying = true
                    )
                }
            },
            onComplete = {
                playbackJob?.cancel()
                _playback.update {
                    it.copy(activeMessageId = null, isPlaying = false, progress = 0f, positionMs = 0)
                }
            },
            onError = { err ->
                playbackJob?.cancel()
                _snackbarMessage.value = err
                _playback.update {
                    it.copy(activeMessageId = null, isPlaying = false, progress = 0f, positionMs = 0)
                }
            }
        )
        _playback.update {
            it.copy(
                activeMessageId = if (nowPlaying) messageId else it.activeMessageId,
                isPlaying = nowPlaying
            )
        }
        if (nowPlaying) startProgressPolling(messageId) else playbackJob?.cancel()
    }

    fun seekVoice(messageId: String, fraction: Float) {
        voicePlayer.seekToFraction(messageId, fraction)
        _playback.update { state ->
            if (state.activeMessageId == messageId) {
                state.copy(
                    progress = fraction.coerceIn(0f, 1f),
                    positionMs = (state.durationMs * fraction.coerceIn(0f, 1f)).toInt()
                )
            } else state
        }
    }

    fun cyclePlaybackSpeed() {
        val next = when {
            _playback.value.speed < 1.2f -> 1.5f
            _playback.value.speed < 1.8f -> 2.0f
            else -> 1.0f
        }
        voicePlayer.setSpeed(next)
        _playback.update { it.copy(speed = next) }
    }

    private fun startProgressPolling(messageId: String) {
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            while (isActive && voicePlayer.isPlaying(messageId)) {
                _playback.update { state ->
                    state.copy(
                        progress = voicePlayer.currentProgress(messageId),
                        positionMs = voicePlayer.currentPositionMs(messageId)
                    )
                }
                delay(120L)
            }
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        voicePlayer.stop()
        _playback.update { it.copy(activeMessageId = null, isPlaying = false, progress = 0f, positionMs = 0) }
    }

    override fun onCleared() {
        super.onCleared()
        typingClearJob?.cancel()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { repository.setTyping(conversationId, false) }
        }
        recordJob?.cancel()
        playbackJob?.cancel()
        voiceRecorder.stopAndDiscard()
        voicePlayer.stop()
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun matchesFilter(message: ChatMessage, filter: ChatFilter): Boolean = when (filter) {
            ChatFilter.ALL, ChatFilter.OPEN, ChatFilter.SOLVED, ChatFilter.GROUPS, ChatFilter.ARCHIVED -> true
            ChatFilter.PHOTOS -> !message.deleted && message.parsedType == MessageType.IMAGE
            ChatFilter.VOICE -> !message.deleted && message.parsedType == MessageType.VOICE
            ChatFilter.FILES -> !message.deleted && message.parsedType == MessageType.FILE
            ChatFilter.POLLS -> !message.deleted && message.parsedType == MessageType.POLL
            ChatFilter.TEXT -> !message.deleted && message.parsedType == MessageType.TEXT
        }

        fun matchesQuery(message: ChatMessage, query: String): Boolean {
            if (query.isBlank()) return true
            if (message.deleted) return false
            return message.text.contains(query, ignoreCase = true) ||
                message.senderName.contains(query, ignoreCase = true) ||
                (message.fileName?.contains(query, ignoreCase = true) == true) ||
                message.pollOptions.any { it.contains(query, ignoreCase = true) } ||
                (message.replyToPreview?.contains(query, ignoreCase = true) == true)
        }
    }
}

private fun unwrapOrRethrow(error: Throwable): Throwable? {
    val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val root = firestoreError ?: error
    Log.w("ChatViewModel", "Stream error: ${root.message}", root)
    return root
}
