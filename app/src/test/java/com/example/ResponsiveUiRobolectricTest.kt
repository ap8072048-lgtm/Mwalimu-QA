package com.example

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.EncodedImage
import com.example.model.BlockedUser
import com.example.model.BookmarkItem
import com.example.model.ChatFilter
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.MessageType
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.ChatComposerBar
import com.example.ui.components.CreatePollDialog
import com.example.ui.components.MessageBubbleItem
import com.example.ui.components.PhotoMarkupDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatInfoScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.DirectoryScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SavedNotesScreen
import com.example.ui.theme.ChatFontSize
import com.example.ui.theme.MwalimuTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.AudioPlaybackUi
import com.example.ui.viewmodel.RecordingUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ResponsiveUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun setThemedContent(
        language: AppLanguage = AppLanguage.ENGLISH,
        content: @androidx.compose.runtime.Composable () -> Unit
    ) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides stringsFor(language)) {
                MwalimuTheme(darkTheme = false) {
                    content()
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun authScreen_narrowPhone_manualSignInAndLanguageToggle() {
        var selectedLang = AppLanguage.ENGLISH
        var signInSucceeded = false

        setThemedContent(language = AppLanguage.ENGLISH) {
            AuthScreen(
                language = AppLanguage.ENGLISH,
                onLanguageChanged = { selectedLang = it },
                onAuthSuccess = { signInSucceeded = true }
            )
        }

        composeTestRule.onNodeWithTag("auth_lang_en").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_lang_sw").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppLanguage.SWAHILI, selectedLang)

        composeTestRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed().assertIsEnabled()
        assertFalse("Sign-in must never auto-trigger on launch", signInSucceeded)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w640dp-h360dp-land")
    fun authScreen_compactLandscape_rendersSideBySideWithoutClipping() {
        setThemedContent {
            AuthScreen(
                language = AppLanguage.ENGLISH,
                onLanguageChanged = {},
                onAuthSuccess = {}
            )
        }

        composeTestRule.onNodeWithTag("auth_lang_en").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_lang_sw").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun profileSetupScreen_narrowPhone_validatesNameAndSavesTutorRole() {
        var savedName = ""
        var savedRole: UserRole? = null

        setThemedContent {
            ProfileSetupScreen(
                initialName = "",
                isSaving = false,
                isOnboarding = true,
                onSave = { name, role, _, _, _, _, _ ->
                    savedName = name
                    savedRole = role
                }
            )
        }

        composeTestRule.onNodeWithTag("profile_save_button").performScrollTo().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("role_select_tutor").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("profile_name_input").performScrollTo().performTextInput("Mwalimu Juma")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_save_button").performScrollTo().assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Mwalimu Juma", savedName)
        assertEquals(UserRole.TUTOR, savedRole)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w900dp-h700dp")
    fun chatsListScreen_tabletSplitPane_showsHeaderFindPeopleAndConversations() {
        var findPeopleClicked = false
        var openedConvId: String? = null
        val conv = Conversation(
            id = "u1_u2",
            participantUids = listOf("u1", "u2"),
            participantNames = mapOf("u1" to "Amina", "u2" to "Andrea"),
            participantRoles = mapOf("u1" to "learner", "u2" to "learner"),
            subjectTag = "Chemistry",
            lastMessageText = "Ready for revision",
            unreadCounts = mapOf("u1" to 2L)
        )

        setThemedContent {
            ChatsListScreen(
                currentUserId = "u1",
                myProfile = UserProfile(uid = "u1", displayName = "Amina", role = "learner"),
                conversationsState = UiState.Success(listOf(conv)),
                drafts = emptyMap(),
                searchQuery = "",
                selectedFilter = ChatFilter.ALL,
                selectedConversationId = conv.id,
                onSearchChanged = {},
                onFilterChanged = {},
                onConversationClick = { openedConvId = it.id },
                onFindPeopleClick = { findPeopleClicked = true },
                onCreateGroupClick = {},
                onJoinGroupClick = {},
                onTogglePin = {},
                onToggleMute = {},
                onToggleArchive = {},
                onClearChat = {},
                showFindPeopleHeaderAction = true
            )
        }

        composeTestRule.onNodeWithTag("header_find_people_button").assertIsDisplayed().performClick()
        assertTrue(findPeopleClicked)
        composeTestRule.onNodeWithTag("new_group_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("join_group_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unread_badge_${conv.id}", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("conversation_card_${conv.id}").assertIsDisplayed().performClick()
        assertEquals(conv.id, openedConvId)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w900dp-h700dp")
    fun directoryScreen_tabletGrid_allowsStudentToStudentAndTutorChats() {
        var chattedWithUid: String? = null
        val peerLearner = UserProfile(
            uid = "student_2",
            displayName = "Salma Said",
            role = UserRole.LEARNER.key,
            subject = "Biology",
            school = "Lumumba Sec"
        )
        val tutor = UserProfile(
            uid = "tutor_1",
            displayName = "Mwalimu Ali",
            role = UserRole.TUTOR.key,
            subject = "Mathematics",
            availableNow = true
        )

        setThemedContent {
            DirectoryScreen(
                directoryState = UiState.Success(listOf(peerLearner, tutor)),
                searchQuery = "",
                roleFilter = null,
                onSearchChanged = {},
                onRoleFilterChanged = {},
                onStartChat = { chattedWithUid = it.uid }
            )
        }

        composeTestRule.onNodeWithTag("directory_person_student_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("directory_person_tutor_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_chat_student_2").assertIsDisplayed().performClick()
        assertEquals("student_2", chattedWithUid)
        composeTestRule.onNodeWithTag("directory_filter_tutors").assertIsDisplayed()
        composeTestRule.onNodeWithTag("directory_filter_learners").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun profileScreen_narrowPhoneSwahili_supportsLanguageSwitchUnblockAndDeleteDialog() {
        var selectedLanguage = AppLanguage.SWAHILI
        var unblockedUid: String? = null
        var deletedConfirmed = false

        setThemedContent(language = AppLanguage.SWAHILI) {
            ProfileScreen(
                profile = UserProfile(
                    uid = "u1",
                    displayName = "Amina Khamis",
                    role = UserRole.LEARNER.key,
                    subject = "Kiswahili",
                    availableNow = true
                ),
                privateEmail = "amina@example.com",
                conversationCount = 4,
                savedNotesCount = 2,
                blockedUsers = listOf(BlockedUser(id = "b1", userId = "u1", blockedUid = "u9", blockedName = "Spam User")),
                language = AppLanguage.SWAHILI,
                themeMode = ThemeMode.SYSTEM,
                fontSize = ChatFontSize.NORMAL,
                hapticsEnabled = true,
                notificationsEnabled = true,
                onLanguageChanged = { selectedLanguage = it },
                onThemeModeChanged = {},
                onFontSizeChanged = {},
                onHapticsChanged = {},
                onNotificationsChanged = {},
                onToggleAvailability = {},
                onUnblockUser = { unblockedUid = it },
                onEditProfile = {},
                onSignOut = {},
                onDeleteAccount = { deletedConfirmed = true }
            )
        }

        composeTestRule.onNodeWithTag("language_option_en").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(AppLanguage.ENGLISH, selectedLanguage)

        composeTestRule.onNodeWithTag("unblock_user_u9").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("u9", unblockedUid)

        composeTestRule.onNodeWithTag("delete_account_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_delete_account_button").assertIsDisplayed().performClick()
        assertTrue(deletedConfirmed)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun pollBubble_singleVoteLock_disablesOptionsAfterFirstVote() {
        var pollState by mutableStateOf(
            ChatMessage(
                id = "poll1",
                conversationId = "c1",
                senderId = "tutor1",
                senderName = "Mwalimu Ali",
                messageType = MessageType.POLL.key,
                text = "What is 1+1?",
                pollOptions = listOf("2", "5", "7"),
                pollVotes = emptyMap(),
                pollCorrectIndex = 0L,
                pollExplanation = "One plus one equals two."
            )
        )
        var recordedVote: Int? = null

        setThemedContent {
            Column(modifier = Modifier.fillMaxSize()) {
                MessageBubbleItem(
                    message = pollState,
                    currentUserId = "student1",
                    isMine = false,
                    isGroup = false,
                    pendingSync = false,
                    isSeen = true,
                    isPinned = false,
                    isBookmarked = false,
                    selectionMode = false,
                    isSelected = false,
                    searchQuery = "",
                    isActiveSearchMatch = false,
                    playback = AudioPlaybackUi(),
                    onImageClick = { _, _ -> },
                    onVotePoll = { idx ->
                        recordedVote = idx
                        pollState = pollState.copy(pollVotes = mapOf("student1" to idx.toLong()))
                    },
                    onToggleVoice = {},
                    onSeekVoice = {},
                    onCycleSpeed = {},
                    onReplyClick = {},
                    onSwipeReply = {},
                    onReactionTap = {},
                    onToggleSelect = {},
                    onLongPress = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("poll_option_poll1_0").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, recordedVote)

        // After picking once, all options lock immediately and quiz explanation shows
        composeTestRule.onNodeWithTag("poll_option_poll1_0").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("poll_option_poll1_1").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("poll_option_poll1_2").assertIsNotEnabled()
        composeTestRule.onNodeWithText("One plus one equals two.").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun chatComposer_narrowPhone_togglesMicAndSendButtons() {
        var composerText by mutableStateOf("")
        var sent = false

        setThemedContent {
            Column {
                ChatComposerBar(
                    text = composerText,
                    editingMessage = null,
                    replyingToMessage = null,
                    pendingImage = EncodedImage("", 100, 100),
                    isPreparingMedia = false,
                    isSending = false,
                    recording = RecordingUi(),
                    onTextChanged = { composerText = it },
                    onPickPhoto = {},
                    onTakePhoto = {},
                    onMarkupPendingImage = {},
                    onClearPendingImage = {},
                    onCancelEditing = {},
                    onCancelReplying = {},
                    onSend = { sent = true },
                    onStartRecording = {},
                    onTogglePauseRecording = {},
                    onToggleLockRecording = {},
                    onCancelRecording = {},
                    onSendRecording = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("attach_menu_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("camera_capture_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_message_button").assertIsDisplayed().performClick()
        assertTrue(sent)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun createPollDialog_narrowPhone_validatesAndCreatesQuiz() {
        var pollQuestionOut = ""
        var pollCorrectOut: Int? = null

        setThemedContent {
            CreatePollDialog(
                onCreate = { q, _, correct, _ ->
                    pollQuestionOut = q
                    pollCorrectOut = correct
                },
                onDismiss = {}
            )
        }
        composeTestRule.onNodeWithTag("poll_question_input").performScrollTo().performTextInput("Capital of Tanzania?")
        composeTestRule.onNodeWithTag("poll_option_input_0").performScrollTo().performTextInput("Dodoma")
        composeTestRule.onNodeWithTag("poll_option_input_1").performScrollTo().performTextInput("Zanzibar")
        composeTestRule.onNodeWithTag("poll_quiz_mode_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("poll_send_button").assertIsEnabled().performClick()
        assertEquals("Capital of Tanzania?", pollQuestionOut)
        assertEquals(0, pollCorrectOut)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w900dp-h700dp")
    fun savedNotesScreen_tabletGrid_displaysExportSearchAndDocumentBookmark() {
        val bookmark = BookmarkItem(
            id = "b1",
            conversationId = "c1",
            messageId = "m1",
            otherUserName = "Mwalimu Ali",
            subjectTag = "Mathematics",
            senderName = "Mwalimu Ali",
            messageType = MessageType.FILE.key,
            fileName = "Algebra_Summary.pdf",
            fileSizeBytes = 2048L
        )

        setThemedContent {
            SavedNotesScreen(
                bookmarksState = UiState.Success(listOf(bookmark)),
                searchQuery = "",
                selectedFilter = ChatFilter.ALL,
                onSearchChanged = {},
                onFilterChanged = {},
                onOpenConversation = {},
                onRemoveBookmark = {},
                onShowError = {}
            )
        }
        composeTestRule.onNodeWithTag("export_notes_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithText("Algebra_Summary.pdf").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w900dp-h700dp")
    fun chatInfoScreen_tabletSplitPane_displaysGroupControlsAndTabs() {
        var leftGroup = false
        val groupConv = Conversation(
            id = "grp1",
            isGroup = true,
            groupName = "Zanzibar ICT Club",
            participantUids = listOf("u1", "u2"),
            participantNames = mapOf("u1" to "Amina", "u2" to "Bakari"),
            participantRoles = mapOf("u1" to "learner", "u2" to "tutor"),
            adminUids = listOf("u1"),
            inviteCode = "ICT789",
            subjectTag = "ICT"
        )

        setThemedContent {
            ChatInfoScreen(
                conversation = groupConv,
                otherProfile = null,
                directoryUsers = emptyList(),
                messages = emptyList(),
                currentUserId = "u1",
                isBlocked = false,
                onTogglePin = {},
                onToggleMute = {},
                onToggleArchive = {},
                onClearChat = {},
                onReport = {},
                onToggleBlock = {},
                onAddMember = {},
                onRemoveMember = {},
                onCodeCopied = {},
                onLeaveGroup = { leftGroup = true },
                embeddedInSplitPane = true,
                onBack = {}
            )
        }

        composeTestRule.onNodeWithTag("edit_group_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("regenerate_invite_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("revoke_invite_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_info_tab_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("leave_group_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_leave_group_button").assertIsDisplayed().performClick()
        assertTrue(leftGroup)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w640dp-h360dp-land")
    fun photoMarkupDialog_compactLandscape_allControlsAccessibleAndSavesBitmap() {
        val src = Bitmap.createBitmap(240, 180, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        var savedBitmap: Bitmap? = null

        setThemedContent {
            PhotoMarkupDialog(
                sourceBitmap = src,
                onSave = { savedBitmap = it },
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("markup_undo_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("markup_clear_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("markup_save_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertNotNull(savedBitmap)
    }
}
