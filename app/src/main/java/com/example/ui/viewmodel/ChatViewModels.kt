package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    fun updateChatSearch(query: String) {
        _chatSearchQuery.value = query
    }

    fun updateChatFilter(filter: ChatFilter) {
        _chatFilter.value = filter
    }

    fun updateDirectorySearch(query: String) {
        _directorySearchQuery.value = query
    }

    fun updateDirectoryRoleFilter(role: UserRole?) {
        _directoryRoleFilter.value = role
    }

    fun updateSavedSearch(query: String) {
        _savedSearchQuery.value = query
    }

    fun updateSavedFilter(filter: ChatFilter) {
        _savedFilter.value = filter
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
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
            val result = repository.getOrCreateConversation(myProfile, otherProfile, subjectTag)
            result
                .onSuccess { onReady(it) }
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

    private val _pendingImage = MutableStateFlow<EncodedImage?>(null)
    val pendingImage: StateFlow<EncodedImage?> = _pendingImage.asStateFlow()

    private val _isPreparingMedia = MutableStateFlow(false)
    val isPreparingMedia: StateFlow<Boolean> = _isPreparingMedia.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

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

    fun onComposerChanged(text: String) {
        _composerText.value = text
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun markRead() {
        viewModelScope.launch {
            repository.markConversationRead(conversationId)
        }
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
        val next = (_activeMatchIndex.value + delta + totalMatches) % totalMatches
        _activeMatchIndex.value = next
    }

    fun startEditing(message: ChatMessage) {
        if (message.deleted || message.senderId != currentUserId) return
        _pendingImage.value = null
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

    fun cancelReplying() {
        _replyingToMessage.value = null
    }

    fun clearPendingImage() {
        _pendingImage.value = null
    }

    fun attachImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            _editingMessage.value = null
            _isPreparingMedia.value = true
            val result = MediaCodecHelper.encodeImageFromUri(context, uri)
            _isPreparingMedia.value = false
            result
                .onSuccess { _pendingImage.value = it }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to attach photo." }
        }
    }

    fun attachAnnotatedBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _isPreparingMedia.value = true
            val result = MediaCodecHelper.encodeBitmap(bitmap)
            _isPreparingMedia.value = false
            result
                .onSuccess { _pendingImage.value = it }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save markup." }
        }
    }

    fun submitComposer(senderName: String) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: run {
            _snackbarMessage.value = "Chat is still loading."
            return
        }
        val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty().map { it.message }
        val editing = _editingMessage.value
        val replying = _replyingToMessage.value
        val image = _pendingImage.value
        val text = _composerText.value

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

    fun toggleBookmark(message: ChatMessage) {
        val conv = (conversationState.value as? UiState.Success)?.data ?: return
        val bmId = BookmarkItem.deterministicId(conv.id, message.id)
        val currentlySaved = bookmarksState.value.any { it.id == bmId || (it.conversationId == conv.id && it.messageId == message.id) }
        viewModelScope.launch {
            repository.toggleBookmark(conv, message, currentlySaved)
                .onSuccess { saved ->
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
                .onSuccess { _snackbarMessage.value = "Report submitted. Thank you for helping keep Mwalimu safe." }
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

    // --- Voice Recording ---

    fun startVoiceRecording() {
        stopPlayback()
        _editingMessage.value = null
        _pendingImage.value = null
        val started = voiceRecorder.start()
        if (started.isFailure) {
            _snackbarMessage.value = started.exceptionOrNull()?.localizedMessage
                ?: "Could not start voice recording."
            return
        }
        _recording.value = RecordingUi(isRecording = true, elapsedSec = 0, liveBars = listOf(14))
        recordJob?.cancel()
        recordJob = viewModelScope.launch {
            while (isActive && voiceRecorder.isRecording) {
                val amp = voiceRecorder.sampleAmplitude()
                val sec = voiceRecorder.elapsedSeconds()
                _recording.update { state ->
                    val updatedBars = (state.liveBars + amp).takeLast(24)
                    state.copy(isRecording = true, elapsedSec = sec, liveBars = updatedBars)
                }
                if (sec >= 60) break
                delay(140L)
            }
        }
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
        recordJob?.cancel()
        playbackJob?.cancel()
        voiceRecorder.stopAndDiscard()
        voicePlayer.stop()
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun matchesFilter(message: ChatMessage, filter: ChatFilter): Boolean = when (filter) {
            ChatFilter.ALL, ChatFilter.OPEN, ChatFilter.SOLVED -> true
            ChatFilter.PHOTOS -> !message.deleted && message.parsedType == MessageType.IMAGE
            ChatFilter.VOICE -> !message.deleted && message.parsedType == MessageType.VOICE
            ChatFilter.TEXT -> !message.deleted && message.parsedType == MessageType.TEXT
        }

        fun matchesQuery(message: ChatMessage, query: String): Boolean {
            if (query.isBlank()) return true
            if (message.deleted) return false
            return message.text.contains(query, ignoreCase = true) ||
                message.senderName.contains(query, ignoreCase = true) ||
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
