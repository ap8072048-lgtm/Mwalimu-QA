package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val key: String, val label: String) {
    LEARNER("learner", "Learner"),
    TUTOR("tutor", "Tutor");

    companion object {
        fun fromKey(raw: String?): UserRole =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: LEARNER
    }
}

enum class MessageType(val key: String) {
    TEXT("text"),
    IMAGE("image"),
    VOICE("voice"),
    FILE("file"),
    POLL("poll");

    companion object {
        fun fromKey(raw: String?): MessageType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: TEXT
    }
}

enum class ConversationStatus(val key: String) {
    OPEN("open"),
    SOLVED("solved");

    companion object {
        fun fromKey(raw: String?): ConversationStatus =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

enum class ChatFilter(val label: String) {
    ALL("All"),
    OPEN("Open"),
    SOLVED("Solved"),
    GROUPS("Groups"),
    PHOTOS("Photos"),
    VOICE("Voice"),
    FILES("Files"),
    POLLS("Polls"),
    TEXT("Text"),
    ARCHIVED("Archived")
}

val QUICK_REACTIONS = listOf("👍", "✅", "❓", "💡", "🙏", "❤️")

val REPORT_REASONS = listOf(
    "Inappropriate content",
    "Harassment or bullying",
    "Spam or advertising",
    "Sharing personal contact info",
    "Impersonation"
)

val ZANZIBAR_SUBJECTS = listOf(
    "Mathematics",
    "Physics",
    "Chemistry",
    "Biology",
    "English",
    "Kiswahili",
    "Geography",
    "History",
    "ICT",
    "General Q&A"
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val role: String = UserRole.LEARNER.key,
    val subject: String = "",
    val school: String = "",
    val bio: String = "",
    val officeHours: String = "",
    val availableNow: Boolean = false,
    val lastSeenAt: Timestamp? = null,
    val photoUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromKey(role)

    fun isRecentlyActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        val ts = lastSeenAt?.toDate()?.time ?: return availableNow
        return (nowMs - ts) <= 120_000L
    }
}

@Keep
@IgnoreExtraProperties
data class PrivateUserInfo(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val fcmTokens: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookmarkItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val messageId: String = "",
    val otherUserName: String = "",
    val subjectTag: String = "",
    val senderName: String = "",
    val messageType: String = MessageType.TEXT.key,
    val text: String = "",
    val imageData: String? = null,
    val audioData: String? = null,
    val audioDurationSec: Long? = null,
    val waveform: List<Long> = emptyList(),
    val fileData: String? = null,
    val fileName: String? = null,
    val fileMimeType: String? = null,
    val fileSizeBytes: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedType: MessageType get() = MessageType.fromKey(messageType)

    companion object {
        fun deterministicId(conversationId: String, messageId: String): String =
            "${conversationId}_${messageId}".take(128)
    }
}

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupInviteInfo(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val groupName: String = "",
    val subjectTag: String = "",
    val adminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantRoles: Map<String, String> = emptyMap(),
    @get:PropertyName("isGroup")
    val isGroup: Boolean = false,
    val groupName: String = "",
    val groupDescription: String = "",
    val adminUids: List<String> = emptyList(),
    val inviteCode: String = "",
    val subjectTag: String = "",
    val status: String = ConversationStatus.OPEN.key,
    val pinnedMessageId: String? = null,
    val pinnedMessageText: String? = null,
    val pinnedMessageSender: String? = null,
    val unreadCounts: Map<String, Long> = emptyMap(),
    val lastReadAt: Map<String, Timestamp> = emptyMap(),
    val typing: Map<String, Timestamp> = emptyMap(),
    val pinnedBy: Map<String, Boolean> = emptyMap(),
    val mutedBy: Map<String, Boolean> = emptyMap(),
    val archivedBy: Map<String, Boolean> = emptyMap(),
    val clearedAt: Map<String, Timestamp> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageType: String = MessageType.TEXT.key,
    val lastMessageSenderId: String = "",
    val lastMessageDeleted: Boolean = false,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun otherUid(currentUid: String): String =
        participantUids.firstOrNull { it != currentUid } ?: currentUid

    fun otherName(currentUid: String): String =
        if (isGroup) groupName.ifBlank { "Study Group" }
        else participantNames[otherUid(currentUid)]?.takeIf { it.isNotBlank() } ?: "Study Partner"

    fun otherRole(currentUid: String): UserRole =
        UserRole.fromKey(participantRoles[otherUid(currentUid)])

    fun isAdmin(uid: String): Boolean = uid in adminUids

    fun unreadCountFor(uid: String): Int =
        (unreadCounts[uid] ?: 0L).toInt().coerceAtLeast(0)

    fun isPinnedBy(uid: String): Boolean = pinnedBy[uid] == true
    fun isMutedBy(uid: String): Boolean = mutedBy[uid] == true
    fun isArchivedBy(uid: String): Boolean = archivedBy[uid] == true
    fun clearedAtFor(uid: String): Timestamp? = clearedAt[uid]

    fun otherLastReadAt(currentUid: String): Timestamp? {
        if (isGroup) {
            return lastReadAt.filterKeys { it != currentUid }.values.maxByOrNull { it.seconds * 1000L + it.nanoseconds / 1_000_000L }
        }
        return lastReadAt[otherUid(currentUid)]
    }

    fun membersWhoRead(currentUid: String, messageCreatedAt: Timestamp?): List<Pair<String, Timestamp>> {
        if (messageCreatedAt == null) return emptyList()
        val msgSec = messageCreatedAt.seconds
        return lastReadAt.entries
            .filter { (uid, ts) -> uid != currentUid && uid in participantUids && ts.seconds >= msgSec }
            .sortedByDescending { it.value.seconds }
            .map { (uid, ts) -> uid to ts }
    }

    fun typingNames(currentUid: String, nowMs: Long = System.currentTimeMillis()): List<String> =
        typing.entries
            .filter { (uid, ts) -> uid != currentUid && (nowMs - ts.toDate().time) <= 10_000L }
            .map { (uid, _) -> participantNames[uid]?.substringBefore(' ') ?: "Someone" }

    val parsedStatus: ConversationStatus get() = ConversationStatus.fromKey(status)
    val parsedLastType: MessageType get() = MessageType.fromKey(lastMessageType)

    companion object {
        fun deterministicId(uidA: String, uidB: String): String =
            listOf(uidA.trim(), uidB.trim()).sorted().joinToString("_")

        fun generateInviteCode(): String {
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            return (1..6).map { chars.random() }.joinToString("")
        }
    }
}

fun DocumentSnapshot.toConversation(): Conversation? {
    val conv = toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ?: return null
    val resolvedIsGroup = getBoolean("isGroup") == true ||
        getBoolean("group") == true ||
        !getString("groupName").isNullOrBlank()
    return if (resolvedIsGroup != conv.isGroup) conv.copy(isGroup = resolvedIsGroup) else conv
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantUids: List<String> = emptyList(),
    val messageType: String = MessageType.TEXT.key,
    val text: String = "",
    val imageData: String? = null,
    val imageWidth: Long? = null,
    val imageHeight: Long? = null,
    val audioData: String? = null,
    val audioDurationSec: Long? = null,
    val waveform: List<Long> = emptyList(),
    val fileData: String? = null,
    val fileChunkCount: Long? = null,
    val fileName: String? = null,
    val fileMimeType: String? = null,
    val fileSizeBytes: Long? = null,
    val pollOptions: List<String> = emptyList(),
    val pollVotes: Map<String, Long> = emptyMap(),
    val pollCorrectIndex: Long? = null,
    val pollExplanation: String? = null,
    val replyToMessageId: String? = null,
    val replyToSenderName: String? = null,
    val replyToPreview: String? = null,
    val replyToType: String? = null,
    val reactions: Map<String, String> = emptyMap(),
    val forwarded: Boolean = false,
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val deletedFor: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: MessageType get() = MessageType.fromKey(messageType)
    val hasReply: Boolean get() = !replyToMessageId.isNullOrBlank()
    val isQuiz: Boolean get() = pollCorrectIndex != null && pollCorrectIndex in pollOptions.indices.map { it.toLong() }
}

data class MessageUiItem(
    val message: ChatMessage,
    val pendingSync: Boolean = false
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
