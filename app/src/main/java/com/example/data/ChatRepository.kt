package com.example.data

import android.content.Context
import com.example.model.BlockedUser
import com.example.model.BookmarkItem
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationStatus
import com.example.model.GroupInviteInfo
import com.example.model.MessageType
import com.example.model.MessageUiItem
import com.example.model.PrivateUserInfo
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(MwalimuFirestore.get(context))

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    private suspend fun awaitQueueSafe(
        task: Task<Void>,
        path: String,
        op: OperationType
    ) {
        val online = runCatching { MwalimuFirestore.isOnline(db.app.applicationContext) }.getOrDefault(true)
        if (!online) {
            task.addOnFailureListener { err -> handleFirestoreError(err, op, path) }
            return
        }
        val completed = withTimeoutOrNull(1500L) {
            task.await()
            true
        }
        if (completed == null) {
            task.addOnFailureListener { err -> handleFirestoreError(err, op, path) }
        }
    }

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

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveFirestoreError(error, auth.currentUser?.uid.orEmpty(), OperationType.GET, path)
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
                .sortedWith(
                    compareByDescending<UserProfile> { it.isRecentlyActive() || it.availableNow }
                        .thenBy { it.displayName.lowercase() }
                )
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
                    "lastSeenAt" to FieldValue.serverTimestamp(),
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
                        "lastSeenAt" to FieldValue.serverTimestamp(),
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
                    ),
                    SetOptions.merge()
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
            awaitQueueSafe(
                ref.update(
                    mapOf(
                        "availableNow" to availableNow,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ),
                path,
                OperationType.UPDATE
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLastSeen() {
        try {
            val uid = auth.currentUser?.uid ?: return
            if (!MwalimuFirestore.isOnline(db.app.applicationContext)) return
            db.collection("users").document(uid).update(
                mapOf(
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } catch (_: Exception) {
            // Presence heartbeat is best-effort
        }
    }

    suspend fun registerFcmToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) return
        try {
            val uid = auth.currentUser?.uid ?: return
            val ref = db.collection("users").document(uid).collection("private").document("info")
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "uid" to uid,
                        "fcmTokens" to listOf(clean),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingTokens = (snap.get("fcmTokens") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                if (clean in existingTokens) return
                val updated = (existingTokens + clean).distinct().takeLast(10)
                ref.update(
                    mapOf(
                        "fcmTokens" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // FCM registration is best-effort when running without Messaging backend
        }
    }

    suspend fun removeFcmToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) return
        try {
            val uid = auth.currentUser?.uid ?: return
            val ref = db.collection("users").document(uid).collection("private").document("info")
            ref.update(
                mapOf(
                    "fcmTokens" to FieldValue.arrayRemove(clean),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort cleanup on sign-out
        }
    }

    suspend fun deleteAccountData(): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path

            // 1. Leave any study groups so no dangling membership or admin-less groups remain
            val groupSnaps = db.collection("conversations")
                .whereArrayContains("participantUids", uid)
                .get()
                .await()
            for (doc in groupSnaps.documents) {
                val conv = doc.toObject(Conversation::class.java) ?: continue
                if (conv.isGroup) {
                    leaveGroupInternal(conv, uid)
                }
            }

            // 2. Delete owner-only subcollections (bookmarks, blocked, private)
            for (sub in listOf("bookmarks", "blocked", "private")) {
                val subSnap = userRef.collection(sub).get().await()
                for (doc in subSnap.documents) {
                    doc.reference.delete().await()
                }
            }

            // 3. Delete public directory profile document
            userRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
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
                awaitQueueSafe(ref.delete(), path, OperationType.DELETE)
                Result.success(false)
            } else {
                writeBookmark(ref, uid, conversation, message)
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun bulkSaveBookmarks(
        conversation: Conversation,
        messages: List<ChatMessage>
    ): Result<Int> {
        return try {
            val uid = requireUserId()
            var count = 0
            for (msg in messages) {
                if (msg.deleted) continue
                val bmId = BookmarkItem.deterministicId(conversation.id, msg.id)
                val ref = db.collection("users").document(uid).collection("bookmarks").document(bmId)
                writeBookmark(ref, uid, conversation, msg)
                count++
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/bookmarks")
            Result.failure(e)
        }
    }

    private suspend fun writeBookmark(
        ref: com.google.firebase.firestore.DocumentReference,
        uid: String,
        conversation: Conversation,
        message: ChatMessage
    ) {
        val safeText = when {
            message.text.isNotBlank() -> message.text.take(2000)
            message.parsedType == MessageType.FILE -> message.fileName.orEmpty().take(2000)
            else -> ""
        }
        val raw = mutableMapOf<String, Any?>(
            "userId" to uid,
            "conversationId" to conversation.id,
            "messageId" to message.id,
            "otherUserName" to conversation.otherName(uid).take(80),
            "subjectTag" to conversation.subjectTag.take(40),
            "senderName" to message.senderName.trim().take(60).ifBlank { "User" },
            "messageType" to message.messageType,
            "text" to safeText,
            "imageData" to message.imageData,
            "audioData" to message.audioData,
            "audioDurationSec" to message.audioDurationSec,
            "waveform" to message.waveform.takeIf { it.isNotEmpty() },
            "fileData" to message.fileData?.takeIf { it.length in 1..450_000 },
            "fileName" to message.fileName?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
            "fileMimeType" to message.fileMimeType?.trim()?.take(120),
            "fileSizeBytes" to message.fileSizeBytes?.coerceIn(0L, 5_242_880L),
            "createdAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        awaitQueueSafe(ref.set(raw.filterValues { it != null } as Map<String, Any>), ref.path, OperationType.WRITE)
    }

    suspend fun removeBookmark(bookmarkId: String): Result<Unit> {
        var path = "users/bookmarks/$bookmarkId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("bookmarks").document(bookmarkId)
            path = ref.path
            awaitQueueSafe(ref.delete(), path, OperationType.DELETE)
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

    // --- Conversations & Study Groups ---

    fun observeConversations(currentUserId: String): Flow<List<Conversation>> = flow {
        val path = "conversations"
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Conversation> { it.isPinnedBy(currentUserId) }
                                .thenByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        )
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
        subjectTag: String,
        overwriteSubject: Boolean = false
    ): Result<String> {
        var path = "conversations"
        return try {
            val uid = requireUserId()
            val myUid = myProfile.uid.ifBlank { uid }
            check(uid == myUid) { "Signed-in account changed." }
            val otherUid = otherProfile.uid.ifBlank { otherProfile.id }
            require(otherUid.isNotBlank() && otherUid != uid) { "Invalid recipient." }

            val convId = Conversation.deterministicId(uid, otherUid)
            val docRef = db.collection("conversations").document(convId)
            path = docRef.path
            val online = runCatching { MwalimuFirestore.isOnline(db.app.applicationContext) }.getOrDefault(true)
            val existing: DocumentSnapshot? = if (online) {
                try {
                    withTimeoutOrNull(2500L) { docRef.get().await() }
                        ?: runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                        runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                    } else throw e
                }
            } else {
                runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
            }
            val cleanSubject = subjectTag.trim().take(40)

            val namesMap = mapOf(
                uid to myProfile.displayName.trim().take(60).ifBlank { "User" },
                otherUid to otherProfile.displayName.trim().take(60).ifBlank { "User" }
            )
            val rolesMap = mapOf(
                uid to myProfile.parsedRole.key,
                otherUid to otherProfile.parsedRole.key
            )

            if (existing == null || !existing.exists()) {
                val payload = mapOf(
                    "participantUids" to listOf(uid, otherUid).sorted(),
                    "participantNames" to namesMap,
                    "participantRoles" to rolesMap,
                    "isGroup" to false,
                    "subjectTag" to cleanSubject,
                    "status" to ConversationStatus.OPEN.key,
                    "unreadCounts" to mapOf(uid to 0L, otherUid to 0L),
                    "lastReadAt" to mapOf(uid to FieldValue.serverTimestamp()),
                    "lastMessageText" to "",
                    "lastMessageType" to MessageType.TEXT.key,
                    "lastMessageSenderId" to "",
                    "lastMessageDeleted" to false,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                awaitQueueSafe(docRef.set(payload), path, OperationType.CREATE)
            } else {
                val existingSubject = existing.getString("subjectTag").orEmpty()
                val shouldUpdateSubject = cleanSubject.isNotEmpty() && (overwriteSubject || existingSubject.isBlank())
                if (shouldUpdateSubject || existing.get("participantNames") != namesMap || existing.get("participantRoles") != rolesMap) {
                    val updates = mutableMapOf<String, Any>(
                        "participantNames" to namesMap,
                        "participantRoles" to rolesMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (shouldUpdateSubject) updates["subjectTag"] = cleanSubject
                    awaitQueueSafe(docRef.update(updates), path, OperationType.UPDATE)
                }
            }

            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createStudyGroup(
        myProfile: UserProfile,
        groupName: String,
        description: String,
        subjectTag: String,
        selectedMembers: List<UserProfile>
    ): Result<String> {
        var path = "conversations"
        return try {
            val uid = requireUserId()
            val cleanName = groupName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Please enter a group name." }
            val creatorProfile = UserProfile(
                uid = uid,
                id = uid,
                displayName = myProfile.displayName.ifBlank { "User" },
                role = myProfile.role,
                subject = myProfile.subject
            )
            val members = (listOf(creatorProfile) + selectedMembers)
                .map { m ->
                    val resolvedUid = m.uid.ifBlank { m.id }
                    m.copy(uid = resolvedUid, id = resolvedUid)
                }
                .filter { it.uid.isNotBlank() }
                .distinctBy { it.uid }
                .take(50)
            val participantUids = members.map { it.uid }.toMutableList().apply { if (uid !in this) add(uid) }
            val namesMap = members.associate { it.uid to it.displayName.take(60).ifBlank { "Member" } }
            val rolesMap = members.associate { it.uid to it.parsedRole.key }
            val unreadMap = members.associate { it.uid to 0L }
            val inviteCode = Conversation.generateInviteCode()

            val convRef = db.collection("conversations").document()
            path = convRef.path

            val payload = mapOf(
                "participantUids" to participantUids,
                "participantNames" to namesMap,
                "participantRoles" to rolesMap,
                "isGroup" to true,
                "groupName" to cleanName,
                "groupDescription" to description.trim().take(200),
                "adminUids" to listOf(uid),
                "inviteCode" to inviteCode,
                "subjectTag" to subjectTag.trim().take(40),
                "status" to ConversationStatus.OPEN.key,
                "unreadCounts" to unreadMap,
                "lastReadAt" to mapOf(uid to FieldValue.serverTimestamp()),
                "lastMessageText" to "",
                "lastMessageType" to MessageType.TEXT.key,
                "lastMessageSenderId" to "",
                "lastMessageDeleted" to false,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            convRef.set(payload).await()

            // Publish exact-code invite lookup doc
            db.collection("groupInvites").document(inviteCode).set(
                mapOf(
                    "conversationId" to convRef.id,
                    "groupName" to cleanName,
                    "subjectTag" to subjectTag.trim().take(40),
                    "adminUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(convRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinGroupByCode(
        myProfile: UserProfile,
        rawCode: String
    ): Result<String> {
        val code = rawCode.trim().uppercase()
        var path = "groupInvites/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 4..12 && code.matches(Regex("^[A-Z0-9]+$"))) {
                "Enter a valid invite code (letters & numbers)."
            }
            val inviteSnap = db.collection("groupInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No study group found for code $code."))
            }
            val invite = inviteSnap.toObject(GroupInviteInfo::class.java)
                ?: return Result.failure(IllegalStateException("Invalid invite record."))

            val convRef = db.collection("conversations").document(invite.conversationId)
            path = convRef.path
            val convSnap = convRef.get().await()
            if (!convSnap.exists()) {
                return Result.failure(IllegalArgumentException("This study group no longer exists."))
            }
            val currentMembers = convSnap.get("participantUids") as? List<*> ?: emptyList<Any>()
            if (uid in currentMembers) {
                return Result.success(invite.conversationId)
            }
            if (currentMembers.size >= 50) {
                return Result.failure(IllegalStateException("This group is full (50 members)."))
            }

            convRef.update(
                mapOf(
                    "participantUids" to FieldValue.arrayUnion(uid),
                    "participantNames.$uid" to myProfile.displayName.take(60),
                    "participantRoles.$uid" to myProfile.parsedRole.key,
                    "unreadCounts.$uid" to 0L,
                    "lastReadAt.$uid" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(invite.conversationId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addMemberToGroup(conversation: Conversation, member: UserProfile): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            val uid = requireUserId()
            check(conversation.isGroup && conversation.isAdmin(uid)) { "Only group admins can add members." }
            if (member.uid in conversation.participantUids) return Result.success(Unit)
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "participantUids" to FieldValue.arrayUnion(member.uid),
                    "participantNames.${member.uid}" to member.displayName.take(60),
                    "participantRoles.${member.uid}" to member.parsedRole.key,
                    "unreadCounts.${member.uid}" to 0L,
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

    suspend fun removeMemberFromGroup(conversation: Conversation, targetUid: String): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            val uid = requireUserId()
            check(conversation.isGroup && conversation.isAdmin(uid)) { "Only group admins can remove members." }
            require(conversation.participantUids.size > 2) { "A group must keep at least 2 members." }
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "participantUids" to FieldValue.arrayRemove(targetUid),
                    "adminUids" to FieldValue.arrayRemove(targetUid),
                    "participantNames.$targetUid" to FieldValue.delete(),
                    "participantRoles.$targetUid" to FieldValue.delete(),
                    "unreadCounts.$targetUid" to FieldValue.delete(),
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

    suspend fun updateGroupDetails(
        conversation: Conversation,
        groupName: String,
        description: String
    ): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            val uid = requireUserId()
            check(conversation.isGroup && conversation.isAdmin(uid)) { "Only group admins can edit this group." }
            val cleanName = groupName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Group name cannot be empty." }
            val cleanDesc = description.trim().take(200)

            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "groupName" to cleanName,
                    "groupDescription" to cleanDesc,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val inviteCode = conversation.inviteCode.trim()
            if (inviteCode.isNotEmpty()) {
                runCatching {
                    db.collection("groupInvites").document(inviteCode).update(
                        mapOf("groupName" to cleanName)
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setGroupMemberAdmin(
        conversation: Conversation,
        targetUid: String,
        makeAdmin: Boolean
    ): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            val uid = requireUserId()
            check(conversation.isGroup && conversation.isAdmin(uid)) { "Only group admins can change admin roles." }
            require(targetUid in conversation.participantUids) { "Member is not in this group." }
            if (!makeAdmin) {
                val remainingAdmins = conversation.adminUids.filter { it != targetUid }
                require(remainingAdmins.isNotEmpty()) { "Promote another member before removing the last admin." }
            }
            val op = if (makeAdmin) FieldValue.arrayUnion(targetUid) else FieldValue.arrayRemove(targetUid)
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "adminUids" to op,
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

    suspend fun regenerateInviteCode(conversation: Conversation): Result<String> {
        val path = "conversations/${conversation.id}"
        return try {
            val uid = requireUserId()
            check(conversation.isGroup && conversation.isAdmin(uid)) { "Only group admins can manage invite codes." }
            val oldCode = conversation.inviteCode.trim()
            val newCode = Conversation.generateInviteCode()

            db.collection("groupInvites").document(newCode).set(
                mapOf(
                    "conversationId" to conversation.id,
                    "groupName" to conversation.groupName.ifBlank { "Study Group" }.take(80),
                    "subjectTag" to conversation.subjectTag.take(40),
                    "adminUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (oldCode.isNotEmpty() && oldCode != newCode) {
                runCatching {
                    db.collection("groupInvites").document(oldCode).delete().await()
                }
            }
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeInviteCode(conversation: Conversation): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            val uid = requireUserId()
            check(conversation.isGroup && conversation.isAdmin(uid)) { "Only group admins can revoke invite codes." }
            val oldCode = conversation.inviteCode.trim()
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "inviteCode" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (oldCode.isNotEmpty()) {
                runCatching {
                    db.collection("groupInvites").document(oldCode).delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(conversation: Conversation): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            val uid = requireUserId()
            check(conversation.isGroup && uid in conversation.participantUids) { "You are not in this group." }
            leaveGroupInternal(conversation, uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun leaveGroupInternal(conversation: Conversation, uid: String) {
        val convRef = db.collection("conversations").document(conversation.id)
        val remainingMembers = conversation.participantUids.filter { it != uid }
        if (remainingMembers.isEmpty()) {
            val inviteCode = conversation.inviteCode.trim()
            if (inviteCode.isNotEmpty()) {
                runCatching { db.collection("groupInvites").document(inviteCode).delete().await() }
            }
            convRef.delete().await()
            return
        }

        val updates = mutableMapOf<String, Any>(
            "participantUids" to remainingMembers,
            "participantNames.$uid" to FieldValue.delete(),
            "participantRoles.$uid" to FieldValue.delete(),
            "unreadCounts.$uid" to FieldValue.delete(),
            "lastReadAt.$uid" to FieldValue.delete(),
            "typing.$uid" to FieldValue.delete(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (uid in conversation.adminUids) {
            val remainingAdmins = conversation.adminUids.filter { it != uid && it in remainingMembers }
            updates["adminUids"] = if (remainingAdmins.isNotEmpty()) remainingAdmins else listOf(remainingMembers.first())
        }
        convRef.update(updates).await()
    }

    suspend fun setConversationPin(conversationId: String, pinned: Boolean): Result<Unit> =
        updatePerUserFlag(conversationId, "pinnedBy", pinned)

    suspend fun setConversationMute(conversationId: String, muted: Boolean): Result<Unit> =
        updatePerUserFlag(conversationId, "mutedBy", muted)

    suspend fun setConversationArchive(conversationId: String, archived: Boolean): Result<Unit> =
        updatePerUserFlag(conversationId, "archivedBy", archived)

    private suspend fun updatePerUserFlag(conversationId: String, field: String, value: Boolean): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            awaitQueueSafe(
                db.collection("conversations").document(conversationId).update(
                    mapOf(
                        "$field.$uid" to value,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ),
                path,
                OperationType.UPDATE
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearConversationForMe(conversationId: String): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            val uid = requireUserId()
            awaitQueueSafe(
                db.collection("conversations").document(conversationId).update(
                    mapOf(
                        "clearedAt.$uid" to FieldValue.serverTimestamp(),
                        "unreadCounts.$uid" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ),
                path,
                OperationType.UPDATE
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setTyping(conversationId: String, isTyping: Boolean) {
        try {
            val uid = auth.currentUser?.uid ?: return
            if (!MwalimuFirestore.isOnline(db.app.applicationContext)) return
            val updateVal: Any = if (isTyping) FieldValue.serverTimestamp() else FieldValue.delete()
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "typing.$uid" to updateVal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } catch (_: Exception) {
            // Typing indicator is best-effort
        }
    }

    suspend fun updateConversationSubject(conversationId: String, subjectTag: String): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            requireUserId()
            awaitQueueSafe(
                db.collection("conversations").document(conversationId)
                    .update(
                        mapOf(
                            "subjectTag" to subjectTag.trim().take(40),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                path,
                OperationType.UPDATE
            )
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
            awaitQueueSafe(
                db.collection("conversations").document(conversationId)
                    .update(
                        mapOf(
                            "status" to status.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                path,
                OperationType.UPDATE
            )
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
                awaitQueueSafe(
                    ref.update(
                        mapOf(
                            "pinnedMessageId" to FieldValue.delete(),
                            "pinnedMessageText" to FieldValue.delete(),
                            "pinnedMessageSender" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    path,
                    OperationType.UPDATE
                )
            } else {
                val preview = when {
                    message.text.isNotBlank() -> message.text.take(180)
                    message.parsedType == MessageType.IMAGE -> "Photo of work"
                    message.parsedType == MessageType.FILE -> message.fileName ?: "Document"
                    message.parsedType == MessageType.POLL -> "Poll: ${message.text.take(120)}"
                    message.parsedType == MessageType.VOICE ->
                        "Voice note (${formatDuration((message.audioDurationSec ?: 0L).toInt())})"
                    else -> "Pinned message"
                }
                awaitQueueSafe(
                    ref.update(
                        mapOf(
                            "pinnedMessageId" to message.id,
                            "pinnedMessageText" to preview,
                            "pinnedMessageSender" to message.senderName.take(60),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    path,
                    OperationType.UPDATE
                )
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
            awaitQueueSafe(
                db.collection("conversations").document(conversationId)
                    .update(
                        mapOf(
                            "unreadCounts.$uid" to 0L,
                            "lastReadAt.$uid" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                path,
                OperationType.UPDATE
            )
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
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val model = doc.toObject(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (model != null && currentUserId !in model.deletedFor) MessageUiItem(model, doc.metadata.hasPendingWrites()) else null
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
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
    ): Result<Unit> {
        val trimmed = text.trim().take(2000)
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        return createMessageAndUpdatePreview(
            conversation = conversation,
            senderName = senderName,
            type = MessageType.TEXT,
            text = trimmed,
            previewText = trimmed.take(160),
            replyTo = replyTo,
            forwarded = forwarded
        ).map { }
    }

    suspend fun sendImageMessage(
        conversation: Conversation,
        senderName: String,
        image: EncodedImage,
        caption: String,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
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
            replyTo = replyTo,
            forwarded = forwarded
        ).map { }
    }

    suspend fun sendVoiceMessage(
        conversation: Conversation,
        senderName: String,
        voice: RecordedVoice,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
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
            replyTo = replyTo,
            forwarded = forwarded
        ).map { }
    }

    suspend fun sendFileMessage(
        conversation: Conversation,
        senderName: String,
        file: EncodedFile,
        caption: String = "",
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
    ): Result<String> {
        val cleanCaption = caption.trim().take(2000)
        val preview = if (cleanCaption.isNotEmpty()) "${file.fileName} · $cleanCaption".take(160)
        else file.fileName.take(160)
        val chunkCount = file.chunksBase64.size.takeIf { it > 0 }?.toLong()
        return createMessageAndUpdatePreview(
            conversation = conversation,
            senderName = senderName,
            type = MessageType.FILE,
            text = cleanCaption,
            previewText = preview,
            fileData = file.inlineBase64,
            fileChunkCount = chunkCount,
            fileChunks = file.chunksBase64,
            fileName = file.fileName.take(140),
            fileMimeType = file.mimeType.take(120),
            fileSizeBytes = file.sizeBytes,
            replyTo = replyTo,
            forwarded = forwarded
        )
    }

    suspend fun loadFileChunks(
        conversationId: String,
        messageId: String
    ): Result<List<String>> {
        val path = "conversations/$conversationId/messages/$messageId/fileChunks"
        return try {
            requireUserId()
            val ref = db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .collection("fileChunks")
            val cachedFirst = runCatching { ref.get(Source.CACHE).await() }.getOrNull()
            val snap = if (cachedFirst != null && !cachedFirst.isEmpty) {
                cachedFirst
            } else {
                ref.get().await()
            }
            val ordered = snap.documents
                .mapNotNull { doc ->
                    val idx = doc.getLong("chunkIndex") ?: return@mapNotNull null
                    val data = doc.getString("data")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    idx to data
                }
                .sortedBy { it.first }
                .map { it.second }
            if (ordered.isEmpty()) {
                Result.failure(IllegalStateException("Document data is unavailable offline."))
            } else {
                Result.success(ordered)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun sendPollMessage(
        conversation: Conversation,
        senderName: String,
        question: String,
        options: List<String>,
        correctIndex: Int? = null,
        explanation: String? = null
    ): Result<Unit> {
        val cleanQuestion = question.trim().take(2000)
        val cleanOptions = options.map { it.trim().take(120) }.filter { it.isNotEmpty() }.take(6)
        if (cleanQuestion.isEmpty()) return Result.failure(IllegalArgumentException("Please enter a question."))
        if (cleanOptions.size < 2) return Result.failure(IllegalArgumentException("Add at least 2 options."))
        val safeCorrect = correctIndex?.takeIf { it in cleanOptions.indices }?.toLong()
        val cleanExplanation = explanation?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
        val prefix = if (safeCorrect != null) "Quiz: " else "Poll: "
        return createMessageAndUpdatePreview(
            conversation = conversation,
            senderName = senderName,
            type = MessageType.POLL,
            text = cleanQuestion,
            previewText = (prefix + cleanQuestion).take(160),
            pollOptions = cleanOptions,
            pollVotes = emptyMap(),
            pollCorrectIndex = safeCorrect,
            pollExplanation = cleanExplanation
        ).map { }
    }

    suspend fun voteOnPoll(
        conversationId: String,
        message: ChatMessage,
        optionIndex: Int
    ): Result<Unit> {
        val path = "conversations/$conversationId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(!message.deleted && message.parsedType == MessageType.POLL) { "Poll is no longer active." }
            if (uid in message.pollVotes) {
                return Result.failure(IllegalStateException("You have already responded to this poll."))
            }
            require(optionIndex in message.pollOptions.indices) { "Invalid option." }
            // Use dot-notation so concurrent votes from multiple members never overwrite each other
            awaitQueueSafe(
                db.collection("conversations").document(conversationId)
                    .collection("messages").document(message.id)
                    .update(
                        mapOf(
                            "pollVotes.$uid" to optionIndex.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                path,
                OperationType.UPDATE
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun forwardMessages(
        messages: List<ChatMessage>,
        targetConversation: Conversation,
        senderName: String
    ): Result<Int> {
        return try {
            var count = 0
            for (msg in messages) {
                if (msg.deleted) continue
                val preview = when {
                    msg.text.isNotBlank() -> msg.text.take(160)
                    msg.parsedType == MessageType.IMAGE -> "Photo of work"
                    msg.parsedType == MessageType.FILE -> msg.fileName ?: "Document"
                    msg.parsedType == MessageType.POLL -> "Poll: ${msg.text.take(120)}"
                    msg.parsedType == MessageType.VOICE ->
                        "Voice message (${formatDuration((msg.audioDurationSec ?: 0L).toInt())})"
                    else -> ""
                }
                val sourceChunks = if (
                    msg.parsedType == MessageType.FILE &&
                    msg.fileData.isNullOrBlank() &&
                    (msg.fileChunkCount ?: 0L) > 0L
                ) {
                    loadFileChunks(msg.conversationId, msg.id).getOrElse {
                        return Result.failure(it)
                    }
                } else {
                    emptyList()
                }
                val res = createMessageAndUpdatePreview(
                    conversation = targetConversation,
                    senderName = senderName,
                    type = msg.parsedType,
                    text = msg.text,
                    previewText = preview,
                    imageData = msg.imageData,
                    imageWidth = msg.imageWidth,
                    imageHeight = msg.imageHeight,
                    audioData = msg.audioData,
                    audioDurationSec = msg.audioDurationSec,
                    waveform = msg.waveform.takeIf { it.isNotEmpty() },
                    fileData = msg.fileData,
                    fileChunkCount = sourceChunks.size.takeIf { it > 0 }?.toLong(),
                    fileChunks = sourceChunks,
                    fileName = msg.fileName,
                    fileMimeType = msg.fileMimeType,
                    fileSizeBytes = msg.fileSizeBytes,
                    pollOptions = msg.pollOptions.takeIf { it.isNotEmpty() },
                    pollVotes = if (msg.parsedType == MessageType.POLL) emptyMap() else null,
                    pollCorrectIndex = msg.pollCorrectIndex,
                    pollExplanation = msg.pollExplanation,
                    forwarded = true
                )
                if (res.isSuccess) count++ else return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Forward failed"))
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/${targetConversation.id}/messages")
            Result.failure(e)
        }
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
        fileData: String? = null,
        fileChunkCount: Long? = null,
        fileChunks: List<String> = emptyList(),
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSizeBytes: Long? = null,
        pollOptions: List<String>? = null,
        pollVotes: Map<String, Long>? = null,
        pollCorrectIndex: Long? = null,
        pollExplanation: String? = null,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
    ): Result<String> {
        var path = "conversations/${conversation.id}/messages"
        return try {
            val uid = requireUserId()
            require(conversation.id.isNotBlank()) { "Conversation ID missing." }

            val convRef = db.collection("conversations").document(conversation.id)
            val cachedParticipants = conversation.participantUids.ifEmpty {
                runCatching {
                    (convRef.get(Source.CACHE).await().get("participantUids") as? List<*>)
                        ?.filterIsInstance<String>()
                }.getOrNull().orEmpty()
            }
            val freshParticipants = if (uid in cachedParticipants && cachedParticipants.isNotEmpty()) {
                cachedParticipants
            } else if (runCatching { MwalimuFirestore.isOnline(db.app.applicationContext) }.getOrDefault(false)) {
                val convSnap = withTimeoutOrNull(2000L) { convRef.get().await() }
                (convSnap?.get("participantUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.takeIf { it.isNotEmpty() }
                    ?: cachedParticipants
            } else {
                cachedParticipants
            }
            require(uid in freshParticipants) {
                "You are not a participant in this conversation."
            }

            val msgRef = convRef.collection("messages").document()
            path = msgRef.path

            val replyPreview = replyTo?.let {
                when {
                    it.text.isNotBlank() -> it.text.take(180)
                    it.parsedType == MessageType.IMAGE -> "Photo of work"
                    it.parsedType == MessageType.FILE -> it.fileName ?: "Document"
                    it.parsedType == MessageType.POLL -> "Poll: ${it.text.take(120)}"
                    it.parsedType == MessageType.VOICE ->
                        "Voice message (${formatDuration((it.audioDurationSec ?: 0L).toInt())})"
                    else -> ""
                }
            }

            // Enqueue/upload file chunks BEFORE creating the message doc so order is preserved offline and online
            if (fileChunks.isNotEmpty()) {
                val uploadedChunkIds = mutableListOf<String>()
                try {
                    fileChunks.forEachIndexed { index, chunkBase64 ->
                        val chunkId = index.toString()
                        val chunkRef = msgRef.collection("fileChunks").document(chunkId)
                        awaitQueueSafe(
                            chunkRef.set(
                                mapOf(
                                    "chunkIndex" to index.toLong(),
                                    "data" to chunkBase64,
                                    "senderId" to uid,
                                    "participantUids" to freshParticipants
                                )
                            ),
                            chunkRef.path,
                            OperationType.CREATE
                        )
                        uploadedChunkIds.add(chunkId)
                    }
                } catch (chunkError: Exception) {
                    uploadedChunkIds.forEach { chunkId ->
                        runCatching { msgRef.collection("fileChunks").document(chunkId).delete() }
                    }
                    throw chunkError
                }
            }

            val rawMap = mutableMapOf<String, Any?>(
                "conversationId" to conversation.id,
                "senderId" to uid,
                "senderName" to senderName.trim().take(60).ifEmpty { "User" },
                "participantUids" to freshParticipants,
                "messageType" to type.key,
                "text" to text,
                "imageData" to imageData,
                "imageWidth" to imageWidth,
                "imageHeight" to imageHeight,
                "audioData" to audioData,
                "audioDurationSec" to audioDurationSec,
                "waveform" to waveform,
                "fileData" to fileData,
                "fileChunkCount" to fileChunkCount,
                "fileName" to fileName,
                "fileMimeType" to fileMimeType,
                "fileSizeBytes" to fileSizeBytes,
                "pollOptions" to pollOptions,
                "pollVotes" to pollVotes,
                "pollCorrectIndex" to pollCorrectIndex,
                "pollExplanation" to pollExplanation,
                "replyToMessageId" to replyTo?.id,
                "replyToSenderName" to replyTo?.senderName?.take(60),
                "replyToPreview" to replyPreview,
                "replyToType" to replyTo?.messageType,
                "forwarded" to forwarded,
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>

            awaitQueueSafe(msgRef.set(payload), msgRef.path, OperationType.CREATE)

            val convUpdates = mutableMapOf<String, Any>(
                "lastMessageText" to previewText.take(200),
                "lastMessageType" to type.key,
                "lastMessageSenderId" to uid,
                "lastMessageDeleted" to false,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts.$uid" to 0L,
                "lastReadAt.$uid" to FieldValue.serverTimestamp(),
                "typing.$uid" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            freshParticipants.filter { it != uid }.forEach { other ->
                convUpdates["unreadCounts.$other"] = FieldValue.increment(1L)
            }
            awaitQueueSafe(convRef.update(convUpdates), convRef.path, OperationType.UPDATE)
            Result.success(msgRef.id)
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

            // Use dot-notation so simultaneous reactions from multiple users never overwrite each other
            val value: Any = if (currentEmoji == emoji) FieldValue.delete() else emoji
            awaitQueueSafe(
                ref.update(
                    mapOf(
                        "reactions.$uid" to value,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ),
                path,
                OperationType.UPDATE
            )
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
            awaitQueueSafe(
                convRef.collection("messages").document(message.id).update(
                    mapOf(
                        "text" to trimmed,
                        "edited" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ),
                path,
                OperationType.UPDATE
            )

            if (isLatestMessage) {
                val preview = when {
                    trimmed.isNotEmpty() -> trimmed.take(160)
                    message.parsedType == MessageType.IMAGE -> "Photo of work"
                    message.parsedType == MessageType.FILE -> message.fileName ?: "Document"
                    message.parsedType == MessageType.POLL -> "Poll: ${message.text.take(120)}"
                    else -> "Voice message"
                }
                awaitQueueSafe(
                    convRef.update(
                        mapOf(
                            "lastMessageText" to preview,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    convRef.path,
                    OperationType.UPDATE
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForMe(conversationId: String, messageId: String): Result<Unit> {
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update("deletedFor", FieldValue.arrayUnion(uid))
                .await()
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
            val msgRef = convRef.collection("messages").document(message.id)
            awaitQueueSafe(
                msgRef.update(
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
                        "fileData" to FieldValue.delete(),
                        "fileChunkCount" to FieldValue.delete(),
                        "fileName" to FieldValue.delete(),
                        "fileMimeType" to FieldValue.delete(),
                        "fileSizeBytes" to FieldValue.delete(),
                        "pollOptions" to FieldValue.delete(),
                        "pollVotes" to FieldValue.delete(),
                        "pollCorrectIndex" to FieldValue.delete(),
                        "pollExplanation" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ),
                path,
                OperationType.UPDATE
            )
            deleteFileChunksBestEffort(msgRef, message)
            MediaCodecHelper.evictImage(message.id)

            if (isLatestMessage) {
                awaitQueueSafe(
                    convRef.update(
                        mapOf(
                            "lastMessageText" to "This message was deleted",
                            "lastMessageDeleted" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    convRef.path,
                    OperationType.UPDATE
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteFileChunksBestEffort(
        msgRef: com.google.firebase.firestore.DocumentReference,
        message: ChatMessage
    ) {
        if ((message.fileChunkCount ?: 0L) <= 0L) return
        try {
            val snap = msgRef.collection("fileChunks").get().await()
            snap.documents.forEach { doc ->
                try {
                    doc.reference.delete().await()
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    suspend fun bulkSoftDeleteMessages(
        conversationId: String,
        messages: List<ChatMessage>,
        latestMessageId: String?
    ): Result<Int> {
        return try {
            val uid = requireUserId()
            var deleted = 0
            for (msg in messages) {
                if (msg.senderId != uid || msg.deleted) continue
                softDeleteMessage(conversationId, msg, msg.id == latestMessageId)
                deleted++
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages")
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
            val msgRef = convRef.collection("messages").document(message.id)
            deleteFileChunksBestEffort(msgRef, message)
            msgRef.delete().await()
            MediaCodecHelper.evictImage(message.id)

            val newestRemaining = remainingMessages.filter { it.id != message.id }.lastOrNull()
            if (newestRemaining != null) {
                val preview = when {
                    newestRemaining.deleted -> "This message was deleted"
                    newestRemaining.text.isNotBlank() -> newestRemaining.text.take(160)
                    newestRemaining.parsedType == MessageType.IMAGE -> "Photo of work"
                    newestRemaining.parsedType == MessageType.FILE -> newestRemaining.fileName ?: "Document"
                    newestRemaining.parsedType == MessageType.POLL -> "Poll: ${newestRemaining.text.take(120)}"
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
