package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.EncodedFile
import com.example.data.MediaCodecHelper
import com.example.model.BookmarkItem
import com.example.model.ChatFilter
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationStatus
import com.example.model.MessageType
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LanguagePrefs
import com.example.ui.i18n.stringsFor
import com.example.ui.theme.AppPrefs
import com.example.ui.theme.ChatFontSize
import com.example.ui.theme.DraftPrefs
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.ConversationViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeaturesLogicRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("mwalimu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("mwalimu_drafts", Context.MODE_PRIVATE).edit().clear().commit()
        File(context.filesDir, "shared_docs").deleteRecursively()
        File(context.cacheDir, "shared_docs").deleteRecursively()
    }

    @Test
    fun appMetadataAndLocalizationCheck() {
        assertEquals("Mwalimu Q&A Zanzibar", context.getString(R.string.app_name))
        val en = stringsFor(AppLanguage.ENGLISH)
        val sw = stringsFor(AppLanguage.SWAHILI)
        assertEquals(AppLanguage.ENGLISH, en.language)
        assertEquals(AppLanguage.SWAHILI, sw.language)
        assertTrue(en.signInWithGoogle.isNotBlank())
        assertTrue(sw.signInWithGoogle.isNotBlank())
        assertTrue(en.savedToDeviceLabel.isNotBlank())
        assertTrue(sw.savedToDeviceLabel.isNotBlank())
    }

    @Test
    fun conversationHelpers_dmAndGroup_workCorrectly() {
        assertEquals("alice_bob", Conversation.deterministicId("bob", "alice"))
        assertEquals("alice_bob", Conversation.deterministicId(" alice ", "bob"))

        val nowSec = System.currentTimeMillis() / 1000L
        val dm = Conversation(
            id = "alice_bob",
            participantUids = listOf("alice", "bob"),
            participantNames = mapOf("alice" to "Amina", "bob" to "Mwalimu Hassan"),
            participantRoles = mapOf("alice" to "learner", "bob" to "tutor"),
            unreadCounts = mapOf("alice" to 3L, "bob" to 0L),
            lastReadAt = mapOf("bob" to Timestamp(nowSec + 10, 0)),
            typing = mapOf("bob" to Timestamp(nowSec, 0))
        )

        assertEquals("bob", dm.otherUid("alice"))
        assertEquals("Mwalimu Hassan", dm.otherName("alice"))
        assertEquals(UserRole.TUTOR, dm.otherRole("alice"))
        assertEquals(3, dm.unreadCountFor("alice"))
        assertEquals(0, dm.unreadCountFor("bob"))
        assertEquals(1, dm.membersWhoRead("alice", Timestamp(nowSec, 0)).size)
        assertEquals(listOf("Mwalimu"), dm.typingNames("alice", nowMs = nowSec * 1000L + 1000L))

        val group = Conversation(
            id = "grp_form4",
            isGroup = true,
            groupName = "Form 4 Physics",
            participantUids = listOf("alice", "bob", "clara"),
            adminUids = listOf("bob"),
            status = ConversationStatus.SOLVED.key
        )
        assertEquals("Form 4 Physics", group.otherName("alice"))
        assertTrue(group.isAdmin("bob"))
        assertFalse(group.isAdmin("alice"))
        assertEquals(ConversationStatus.SOLVED, group.parsedStatus)
    }

    @Test
    fun messageModelsFiltersAndSearchMatchAccurately() {
        val textMsg = ChatMessage(
            id = "m1",
            senderName = "Amina",
            messageType = MessageType.TEXT.key,
            text = "How do I balance this equation?",
            replyToPreview = "Chemistry homework"
        )
        val imageMsg = ChatMessage(
            id = "m2",
            senderName = "Hassan",
            messageType = MessageType.IMAGE.key,
            text = "See diagram"
        )
        val fileMsg = ChatMessage(
            id = "m3",
            senderName = "Hassan",
            messageType = MessageType.FILE.key,
            fileName = "Zanzibar_Physics_Past_Paper.pdf"
        )
        val voiceMsg = ChatMessage(
            id = "m4",
            senderName = "Amina",
            messageType = MessageType.VOICE.key
        )
        val pollMsg = ChatMessage(
            id = "m5",
            senderName = "Hassan",
            messageType = MessageType.POLL.key,
            text = "What is 1+1?",
            pollOptions = listOf("1", "2", "3"),
            pollCorrectIndex = 1L
        )
        val deletedMsg = ChatMessage(
            id = "m6",
            senderName = "Amina",
            messageType = MessageType.IMAGE.key,
            text = "deleted photo",
            deleted = true
        )

        assertTrue(pollMsg.isQuiz)
        assertFalse(textMsg.isQuiz)
        assertEquals("conv1_m1", BookmarkItem.deterministicId("conv1", "m1"))

        assertTrue(ConversationViewModel.matchesFilter(textMsg, ChatFilter.TEXT))
        assertFalse(ConversationViewModel.matchesFilter(textMsg, ChatFilter.PHOTOS))
        assertTrue(ConversationViewModel.matchesFilter(imageMsg, ChatFilter.PHOTOS))
        assertTrue(ConversationViewModel.matchesFilter(fileMsg, ChatFilter.FILES))
        assertTrue(ConversationViewModel.matchesFilter(voiceMsg, ChatFilter.VOICE))
        assertTrue(ConversationViewModel.matchesFilter(pollMsg, ChatFilter.POLLS))
        assertFalse(ConversationViewModel.matchesFilter(deletedMsg, ChatFilter.PHOTOS))

        assertTrue(ConversationViewModel.matchesQuery(fileMsg, "Past_Paper"))
        assertTrue(ConversationViewModel.matchesQuery(textMsg, "homework"))
        assertTrue(ConversationViewModel.matchesQuery(pollMsg, "2"))
        assertFalse(ConversationViewModel.matchesQuery(deletedMsg, "deleted"))
    }

    @Test
    fun preferencesAndDrafts_persistAndClearCleanly() {
        AppPrefs.saveThemeMode(context, ThemeMode.DARK)
        AppPrefs.saveChatFontSize(context, ChatFontSize.LARGE)
        AppPrefs.saveHapticsEnabled(context, false)
        AppPrefs.saveNotificationsEnabled(context, false)
        LanguagePrefs.save(context, AppLanguage.SWAHILI)

        assertEquals(ThemeMode.DARK, AppPrefs.loadThemeMode(context))
        assertEquals(ChatFontSize.LARGE, AppPrefs.loadChatFontSize(context))
        assertFalse(AppPrefs.loadHapticsEnabled(context))
        assertFalse(AppPrefs.loadNotificationsEnabled(context))
        assertEquals(AppLanguage.SWAHILI, LanguagePrefs.load(context))

        DraftPrefs.saveDraft(context, "conv_a", "Question about quadratic equations")
        DraftPrefs.saveDraft(context, "conv_b", "   ")
        assertEquals("Question about quadratic equations", DraftPrefs.loadDraft(context, "conv_a"))
        assertEquals("", DraftPrefs.loadDraft(context, "conv_b"))
        assertEquals(mapOf("conv_a" to "Question about quadratic equations"), DraftPrefs.loadAllDrafts(context))

        DraftPrefs.clearDraft(context, "conv_a")
        assertTrue(DraftPrefs.loadAllDrafts(context).isEmpty())
    }

    @Test
    fun offlineDocumentCaching_andFileProviderUriResolution_succeed() = runTest {
        val sampleContent = "Mwalimu Q&A Zanzibar Study Notes - Topic 1: Kinematics".toByteArray()
        val encodedBase64 = Base64.encodeToString(sampleContent, Base64.NO_WRAP)
        val encodedFile = EncodedFile(
            inlineBase64 = encodedBase64,
            chunksBase64 = emptyList(),
            fileName = "Kinematics Notes.txt",
            mimeType = "text/plain",
            sizeBytes = sampleContent.size.toLong()
        )

        val persisted = MediaCodecHelper.persistEncodedFile(context, "msg_doc_1", encodedFile)
        assertTrue("Expected persistEncodedFile to succeed", persisted.isSuccess)
        val cachedFile = persisted.getOrThrow()
        assertTrue(cachedFile.exists())
        assertTrue(MediaCodecHelper.isDocCachedOffline(context, "msg_doc_1", "Kinematics Notes.txt"))
        assertEquals(String(sampleContent), cachedFile.readText())

        // Verify FileProvider exposes filesDir/shared_docs without IllegalArgumentException
        val providerUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cachedFile
        )
        assertNotNull(providerUri)
        assertEquals("content", providerUri.scheme)

        // Verify chunked caching also persists and reads back deterministically
        val part1 = Base64.encodeToString("Hello ".toByteArray(), Base64.NO_WRAP)
        val part2 = Base64.encodeToString("Zanzibar!".toByteArray(), Base64.NO_WRAP)
        val chunkedRes = MediaCodecHelper.writeChunksToCache(
            context = context,
            messageId = "msg_chunk_2",
            fileName = "notes.pdf",
            inlineBase64 = null,
            chunkLoader = { Result.success(listOf(part1, part2)) }
        )
        assertTrue(chunkedRes.isSuccess)
        assertEquals("Hello Zanzibar!", chunkedRes.getOrThrow().readText())
        assertEquals("application/pdf", MediaCodecHelper.resolveMimeType("notes.pdf", "*/*"))
    }

    @Test
    fun imageEncodingAndDecoding_roundTripsValidBitmap() = runTest {
        val bmp = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        val encoded = MediaCodecHelper.encodeBitmap(bmp)
        assertTrue(encoded.isSuccess)
        val payload = encoded.getOrThrow()
        assertEquals(120, payload.width)
        assertEquals(90, payload.height)

        val decoded = MediaCodecHelper.decodeImage("test_img_key", payload.base64)
        assertNotNull(decoded)
        assertEquals(120, decoded!!.width)
        assertEquals(90, decoded.height)
        MediaCodecHelper.evictImage("test_img_key")
    }
}
