package com.example.data

import android.content.Context
import com.example.R
import com.example.model.BlockedUser
import com.example.model.BookmarkItem
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationStatus
import com.example.model.MessageType
import com.example.model.MessageUiItem
import com.example.model.PrivateUserInfo
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    // --- User Profiles ---

    fun observeMyProfile(userId: String): Flow<UserProfile?> {
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveFirestoreError(error, userId, OperationType.GET, path)
                throw error
            }
    }

    fun observePrivateEmail(userId: String): Flow<String> {
        val path = "users/$userId/private/info"
        return db.collection("users").document(userId).collection("private").document("info")
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) ""
                else snapshot.toObject(PrivateUserInfo::class.java)?.email.orEmpty()
            }
            .catch { error ->
                logIfActiveFirestoreError(error, userId, OperationType.GET, path)
                throw error
            }
    }

    fun observeDirectory(currentUserId: String): Flow<List<UserProfile>> {
        val tutorsFlow = db.collection("users")
            .whereEqualTo("role", UserRole.TUTOR.key)
            .snapshots()
            .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                logIfActiveFirestoreError(error, currentUserId, OperationType.LIST, "users")
                throw error
            }

        val learnersFlow = db.collection("users")
            .whereEqualTo("role", UserRole.LEARNER.key)
            .snapshots()
            .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                logIfActiveFirestoreError(error, currentUserId, OperationType.LIST, "users")
                throw error
            }

        return combine(tutorsFlow, learnersFlow) { tutors, learners ->
            (tutors + learners)
                .distinctBy { it.uid.ifBlank { it.id } }
                .filter { it.uid != currentUserId }
                .sortedWith(compareByDescending<UserProfile> { it.availableNow }.thenBy { it.displayName.lowercase() })
        }
    }

    suspend fun saveUserProfile(
        displayName: String,
        role: UserRole,
        subject: String,
        school: String,
        bio: String,
        officeHours: String,
        availableNow: Boolean,
        photoUrl: String,
        privateEmail: String?,
        isNewProfile: Boolean
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
            val cleanSubject = subject.trim().take(80)
            val cleanSchool = school.trim().take(80)
            val cleanBio = bio.trim().take(200)
            val cleanHours = officeHours.trim().take(80)
            val cleanPhoto = photoUrl.trim().take(500)

            val docRef = db.collection("users").document(uid)
            path = docRef.path

            val existingSnap = docRef.get().await()
            if (isNewProfile || !existingSnap.exists()) {
                val createMap = mapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to cleanName,
                    "role" to role.key,
                    "subject" to cleanSubject,
                    "school" to cleanSchool,
                    "bio" to cleanBio,
                    "officeHours" to cleanHours,
                    "availableNow" to availableNow,
                    "photoUrl" to cleanPhoto,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createMap).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "role" to role.key,
                        "subject" to cleanSubject,
                        "school" to cleanSchool,
                        "bio" to cleanBio,
                        "officeHours" to cleanHours,
                        "availableNow" to availableNow,
                        "photoUrl" to cleanPhoto,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (!privateEmail.isNullOrBlank()) {
                docRef.collection("private").document("info").set(
                    mapOf(
                        "uid" to uid,
                        "email" to privateEmail.trim().take(160),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAvailability(availableNow: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "availableNow" to availableNow,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Saved Notes (Bookmarks) ---

    fun observeBookmarks(userId: String): Flow<List<BookmarkItem>> {
        val path = "users/$userId/bookmarks"
        return db.collection("users").document(userId).collection("bookmarks")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BookmarkItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logIfActiveFirestoreError(error, userId, OperationType.LIST, path)
                throw error
            }
    }

    suspend fun toggleBookmark(
        conversation: Conversation,
        message: ChatMessage,
        isCurrentlyBookmarked: Boolean
    ): Result<Boolean> {
        var path = "users/bookmarks"
        return try {
            val uid = requireUserId()
            val bmId = BookmarkItem.deterministicId(conversation.id, message.id)
            val ref = db.collection("users").document(uid).collection("bookmarks").document(bmId)
            path = ref.path

            if (isCurrentlyBookmarked) {
                ref.delete().await()
                Result.success(false)
            } else {
                val raw = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "conversationId" to conversation.id,
                    "messageId" to message.id,
                    "otherUserName" to conversation.otherName(uid).take(60),
                    "subjectTag" to conversation.subjectTag.take(40),
                    "senderName" to message.senderName.take(60),
                    "messageType" to message.messageType,
                    "text" to message.text.take(2000),
                    "imageData" to message.imageData,
                    "audioData" to message.audioData,
                    "audioDurationSec" to message.audioDurationSec,
                    "waveform" to message.waveform.takeIf { it.isNotEmpty() },
                    "createdAt" to FieldValue.serverTimestamp()
                )
                @Suppress("UNCHECKED_CAST")
                ref.set(raw.filterValues { it != null } as Map<String, Any>).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeBookmark(bookmarkId: String): Result<Unit> {
        var path = "users/bookmarks/$bookmarkId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("bookmarks").document(bookmarkId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Safety Controls (Block & Report) ---

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> {
        val path = "users/$userId/blocked"
        return db.collection("users").document(userId).collection("blocked")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveFirestoreError(error, userId, OperationType.LIST, path)
                throw error
            }
    }

    suspend fun setUserBlocked(blockedUid: String, blockedName: String, block: Boolean): Result<Unit> {
        var path = "users/blocked/$blockedUid"
        return try {
            val uid = requireUserId()
            require(blockedUid.isNotBlank() && blockedUid != uid) { "Invalid user to block." }
            val ref = db.collection("users").document(uid).collection("blocked").document(blockedUid)
            path = ref.path
            if (block) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "blockedUid" to blockedUid,
                        "blockedName" to blockedName.trim().take(60),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun submitSafetyReport(
        reportedUid: String,
        reportedName: String,
        conversationId: String,
        reason: String,
        details: String
    ): Result<Unit> {
        val path = "reports"
        return try {
            val uid = requireUserId()
            require(reportedUid.isNotBlank() && reportedUid != uid) { "Invalid user." }
            require(reason.isNotBlank()) { "Please select a reason." }
            db.collection(path).document().set(
                mapOf(
                    "reporterId" to uid,
                    "reportedUid" to reportedUid,
                    "reportedName" to reportedName.trim().take(60),
                    "conversationId" to conversationId.trim().take(128),
                    "reason" to reason.trim().take(80),
                    "details" to details.trim().take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Conversations ---

    fun observeConversations(currentUserId: String): Flow<List<Conversation>> = flow {
        val path = "conversations"
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logIfActiveFirestoreError(error, currentUserId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun getOrCreateConversation(
        myProfile: UserProfile,
        otherProfile: UserProfile,
        subjectTag: String
    ): Result<String> {
        var path = "conversations"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.uid) { "Signed-in account changed." }
            require(otherProfile.uid.isNotBlank() && otherProfile.uid != uid) { "Invalid recipient." }

            val convId = Conversation.deterministicId(uid, otherProfile.uid)
            val docRef = db.collection("conversations").document(convId)
            path = docRef.path
            val existing = docRef.get().await()
            val cleanSubject = subjectTag.trim().take(40)

            val namesMap = mapOf(
                uid to myProfile.displayName.take(60),
                otherProfile.uid to otherProfile.displayName.take(60)
            )
            val rolesMap = mapOf(
                uid to myProfile.parsedRole.key,
                otherProfile.uid to otherProfile.parsedRole.key
            )

            if (!existing.exists()) {
                val payload = mapOf(
                    "participantUids" to listOf(uid, otherProfile.uid).sorted(),
                    "participantNames" to namesMap,
                    "participantRoles" to rolesMap,
                    "subjectTag" to cleanSubject,
                    "status" to ConversationStatus.OPEN.key,
                    "unreadCounts" to mapOf(uid to 0L, otherProfile.uid to 0L),
                    "lastReadAt" to mapOf(uid to FieldValue.serverTimestamp()),
                    "lastMessageText" to "",
                    "lastMessageType" to MessageType.TEXT.key,
                    "lastMessageSenderId" to "",
                    "lastMessageDeleted" to false,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else if (cleanSubject.isNotEmpty() || existing.get("participantNames") != namesMap) {
                val updates = mutableMapOf<String, Any>(
                    "participantNames" to namesMap,
                    "participantRoles" to rolesMap,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanSubject.isNotEmpty()) updates["subjectTag"] = cleanSubject
                docRef.update(updates).await()
            }

            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateConversationSubject(conversationId: String, subjectTag: String): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "subjectTag" to subjectTag.trim().take(40),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateConversationStatus(conversationId: String, status: ConversationStatus): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "status" to status.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun pinMessage(conversationId: String, message: ChatMessage?): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            requireUserId()
            val ref = db.collection("conversations").document(conversationId)
            if (message == null) {
                ref.update(
                    mapOf(
                        "pinnedMessageId" to FieldValue.delete(),
                        "pinnedMessageText" to FieldValue.delete(),
                        "pinnedMessageSender" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val preview = when {
                    message.text.isNotBlank() -> message.text.take(180)
                    message.parsedType == MessageType.IMAGE -> "Photo of work"
                    message.parsedType == MessageType.VOICE ->
                        "Voice note (${formatDuration((message.audioDurationSec ?: 0L).toInt())})"
                    else -> "Pinned message"
                }
                ref.update(
                    mapOf(
                        "pinnedMessageId" to message.id,
                        "pinnedMessageText" to preview,
                        "pinnedMessageSender" to message.senderName.take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(conversationId: String): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            db.collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "unreadCounts.$uid" to 0L,
                        "lastReadAt.$uid" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Messages ---

    fun observeConversation(currentUserId: String, conversationId: String): Flow<Conversation?> {
        val path = "conversations/$conversationId"
        return db.collection("conversations").document(conversationId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveFirestoreError(error, currentUserId, OperationType.GET, path)
                throw error
            }
    }

    fun observeMessages(currentUserId: String, conversationId: String): Flow<List<MessageUiItem>> {
        val path = "conversations/$conversationId/messages"
        return db.collection("conversations").document(conversationId)
            .collection("messages")
            .whereArrayContains("participantUids", currentUserId)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val model = doc.toObject(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (model != null) MessageUiItem(model, doc.metadata.hasPendingWrites()) else null
                }.sortedBy { it.message.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
            }
            .catch { error ->
                logIfActiveFirestoreError(error, currentUserId, OperationType.LIST, path)
                throw error
            }
    }

    suspend fun sendTextMessage(
        conversation: Conversation,
        senderName: String,
        text: String,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val trimmed = text.trim().take(2000)
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        return createMessageAndUpdatePreview(
            conversation = conversation,
            senderName = senderName,
            type = MessageType.TEXT,
            text = trimmed,
            previewText = trimmed.take(160),
            replyTo = replyTo
        )
    }

    suspend fun sendImageMessage(
        conversation: Conversation,
        senderName: String,
        image: EncodedImage,
        caption: String,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val cleanCaption = caption.trim().take(2000)
        val preview = if (cleanCaption.isNotEmpty()) cleanCaption.take(160) else "Photo of work"
        return createMessageAndUpdatePreview(
            conversation = conversation,
            senderName = senderName,
            type = MessageType.IMAGE,
            text = cleanCaption,
            previewText = preview,
            imageData = image.base64,
            imageWidth = image.width.toLong(),
            imageHeight = image.height.toLong(),
            replyTo = replyTo
        )
    }

    suspend fun sendVoiceMessage(
        conversation: Conversation,
        senderName: String,
        voice: RecordedVoice,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val preview = "Voice message (${formatDuration(voice.durationSec)})"
        return createMessageAndUpdatePreview(
            conversation = conversation,
            senderName = senderName,
            type = MessageType.VOICE,
            text = "",
            previewText = preview,
            audioData = voice.base64,
            audioDurationSec = voice.durationSec.toLong(),
            waveform = voice.waveform,
            replyTo = replyTo
        )
    }

    private suspend fun createMessageAndUpdatePreview(
        conversation: Conversation,
        senderName: String,
        type: MessageType,
        text: String,
        previewText: String,
        imageData: String? = null,
        imageWidth: Long? = null,
        imageHeight: Long? = null,
        audioData: String? = null,
        audioDurationSec: Long? = null,
        waveform: List<Long>? = null,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        var path = "conversations/${conversation.id}/messages"
        return try {
            val uid = requireUserId()
            require(conversation.id.isNotBlank()) { "Conversation ID missing." }
            require(conversation.participantUids.size == 2 && uid in conversation.participantUids) {
                "You are not a participant in this conversation."
            }
            val otherUid = conversation.otherUid(uid)

            val convRef = db.collection("conversations").document(conversation.id)
            val msgRef = convRef.collection("messages").document()
            path = msgRef.path

            val replyPreview = replyTo?.let {
                when {
                    it.text.isNotBlank() -> it.text.take(180)
                    it.parsedType == MessageType.IMAGE -> "Photo of work"
                    it.parsedType == MessageType.VOICE ->
                        "Voice message (${formatDuration((it.audioDurationSec ?: 0L).toInt())})"
                    else -> ""
                }
            }

            val rawMap = mutableMapOf<String, Any?>(
                "conversationId" to conversation.id,
                "senderId" to uid,
                "senderName" to senderName.trim().take(60).ifEmpty { "User" },
                "participantUids" to conversation.participantUids,
                "messageType" to type.key,
                "text" to text,
                "imageData" to imageData,
                "imageWidth" to imageWidth,
                "imageHeight" to imageHeight,
                "audioData" to audioData,
                "audioDurationSec" to audioDurationSec,
                "waveform" to waveform,
                "replyToMessageId" to replyTo?.id,
                "replyToSenderName" to replyTo?.senderName?.take(60),
                "replyToPreview" to replyPreview,
                "replyToType" to replyTo?.messageType,
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>

            msgRef.set(payload).await()
            convRef.update(
                mapOf(
                    "lastMessageText" to previewText.take(200),
                    "lastMessageType" to type.key,
                    "lastMessageSenderId" to uid,
                    "lastMessageDeleted" to false,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts.$otherUid" to FieldValue.increment(1L),
                    "unreadCounts.$uid" to 0L,
                    "lastReadAt.$uid" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(
        conversationId: String,
        message: ChatMessage,
        emoji: String
    ): Result<Unit> {
        val path = "conversations/$conversationId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(!message.deleted) { "Cannot react to a deleted message." }
            val currentEmoji = message.reactions[uid]
            val ref = db.collection("conversations").document(conversationId)
                .collection("messages").document(message.id)

            if (currentEmoji == emoji) {
                ref.update(
                    mapOf(
                        "reactions.$uid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updatedMap = message.reactions.toMutableMap().apply { put(uid, emoji) }
                ref.update(
                    mapOf(
                        "reactions" to updatedMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun editMessage(
        conversationId: String,
        message: ChatMessage,
        newText: String,
        isLatestMessage: Boolean
    ): Result<Unit> {
        val path = "conversations/$conversationId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(message.senderId == uid) { "You can only edit your own messages." }
            check(!message.deleted) { "Deleted messages cannot be edited." }
            val trimmed = newText.trim().take(2000)
            if (message.parsedType == MessageType.TEXT && trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("Message text cannot be empty."))
            }

            val convRef = db.collection("conversations").document(conversationId)
            convRef.collection("messages").document(message.id).update(
                mapOf(
                    "text" to trimmed,
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (isLatestMessage) {
                val preview = when {
                    trimmed.isNotEmpty() -> trimmed.take(160)
                    message.parsedType == MessageType.IMAGE -> "Photo of work"
                    else -> "Voice message"
                }
                convRef.update(
                    mapOf(
                        "lastMessageText" to preview,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteMessage(
        conversationId: String,
        message: ChatMessage,
        isLatestMessage: Boolean
    ): Result<Unit> {
        val path = "conversations/$conversationId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(message.senderId == uid) { "You can only delete your own messages." }

            val convRef = db.collection("conversations").document(conversationId)
            convRef.collection("messages").document(message.id).update(
                mapOf(
                    "text" to "",
                    "deleted" to true,
                    "edited" to false,
                    "reactions" to FieldValue.delete(),
                    "imageData" to FieldValue.delete(),
                    "imageWidth" to FieldValue.delete(),
                    "imageHeight" to FieldValue.delete(),
                    "audioData" to FieldValue.delete(),
                    "audioDurationSec" to FieldValue.delete(),
                    "waveform" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            MediaCodecHelper.evictImage(message.id)

            if (isLatestMessage) {
                convRef.update(
                    mapOf(
                        "lastMessageText" to "This message was deleted",
                        "lastMessageDeleted" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun hardDeleteMessage(
        conversationId: String,
        message: ChatMessage,
        remainingMessages: List<ChatMessage>
    ): Result<Unit> {
        val path = "conversations/$conversationId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(message.senderId == uid) { "You can only delete your own messages." }

            val convRef = db.collection("conversations").document(conversationId)
            convRef.collection("messages").document(message.id).delete().await()
            MediaCodecHelper.evictImage(message.id)

            val newestRemaining = remainingMessages.filter { it.id != message.id }.lastOrNull()
            if (newestRemaining != null) {
                val preview = when {
                    newestRemaining.deleted -> "This message was deleted"
                    newestRemaining.text.isNotBlank() -> newestRemaining.text.take(160)
                    newestRemaining.parsedType == MessageType.IMAGE -> "Photo of work"
                    newestRemaining.parsedType == MessageType.VOICE ->
                        "Voice message (${formatDuration((newestRemaining.audioDurationSec ?: 0L).toInt())})"
                    else -> ""
                }
                convRef.update(
                    mapOf(
                        "lastMessageText" to preview,
                        "lastMessageType" to newestRemaining.messageType,
                        "lastMessageSenderId" to newestRemaining.senderId,
                        "lastMessageDeleted" to newestRemaining.deleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                convRef.update(
                    mapOf(
                        "lastMessageText" to "",
                        "lastMessageType" to MessageType.TEXT.key,
                        "lastMessageSenderId" to "",
                        "lastMessageDeleted" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logIfActiveFirestoreError(
        error: Throwable,
        expectedUid: String,
        opType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, opType, path)
        }
    }
}
