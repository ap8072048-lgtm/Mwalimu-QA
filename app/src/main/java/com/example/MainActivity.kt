package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ChatRepository
import com.example.data.VoicePlayer
import com.example.data.VoiceRecorder
import com.example.data.signOut
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SubjectPickerDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LanguagePrefs
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.DirectoryScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SavedNotesScreen
import com.example.ui.theme.MwalimuTheme
import com.example.ui.viewmodel.ConversationViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class HomeTab(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CHATS(Icons.Rounded.Forum, Icons.Outlined.Forum, "nav_chats"),
    DIRECTORY(Icons.Rounded.Group, Icons.Outlined.Group, "nav_directory"),
    SAVED(Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder, "nav_saved"),
    PROFILE(Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MwalimuTheme {
                MwalimuAppRoot()
            }
        }
    }
}

@Composable
private fun MwalimuAppRoot() {
    val context = LocalContext.current
    var language by remember { mutableStateOf(LanguagePrefs.load(context)) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    val handleLanguageChange: (AppLanguage) -> Unit = { selected ->
        language = selected
        LanguagePrefs.save(context, selected)
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    CompositionLocalProvider(LocalAppStrings provides stringsFor(language)) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                language = language,
                onLanguageChanged = handleLanguageChange,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        } else {
            key(user.uid) {
                AuthenticatedWorkspace(
                    user = user,
                    language = language,
                    onLanguageChanged = handleLanguageChange
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    user: FirebaseUser,
    language: AppLanguage,
    onLanguageChanged: (AppLanguage) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val homeViewModel: HomeViewModel = viewModel(
        key = "home_${user.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                HomeViewModel(ChatRepository(db), user.uid)
            }
        }
    )

    val myProfileState by homeViewModel.myProfileState.collectAsStateWithLifecycle()
    val privateEmail by homeViewModel.privateEmailState.collectAsStateWithLifecycle()
    val directoryState by homeViewModel.directoryState.collectAsStateWithLifecycle()
    val conversationsState by homeViewModel.conversationsState.collectAsStateWithLifecycle()
    val bookmarksState by homeViewModel.bookmarksState.collectAsStateWithLifecycle()
    val blockedUsers by homeViewModel.blockedUsersState.collectAsStateWithLifecycle()
    val chatSearchQuery by homeViewModel.chatSearchQuery.collectAsStateWithLifecycle()
    val chatFilter by homeViewModel.chatFilter.collectAsStateWithLifecycle()
    val directorySearchQuery by homeViewModel.directorySearchQuery.collectAsStateWithLifecycle()
    val directoryRoleFilter by homeViewModel.directoryRoleFilter.collectAsStateWithLifecycle()
    val savedSearchQuery by homeViewModel.savedSearchQuery.collectAsStateWithLifecycle()
    val savedFilter by homeViewModel.savedFilter.collectAsStateWithLifecycle()
    val isSavingProfile by homeViewModel.isSavingProfile.collectAsStateWithLifecycle()
    val snackbarMessage by homeViewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by remember { mutableStateOf(HomeTab.CHATS) }
    var openConversationId by remember { mutableStateOf<String?>(null) }
    var editingProfile by remember { mutableStateOf(false) }
    var pendingNewChatTarget by remember { mutableStateOf<UserProfile?>(null) }

    val totalUnread = remember(conversationsState, user.uid) {
        (conversationsState as? UiState.Success)?.data?.sumOf { it.unreadCountFor(user.uid) } ?: 0
    }
    val savedNotesCount = (bookmarksState as? UiState.Success)?.data?.size ?: 0

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            homeViewModel.consumeSnackbar()
        }
    }

    when (val pState = myProfileState) {
        is UiState.Loading -> LoadingStateView("Preparing your workspace…")
        is UiState.Error -> ErrorStateView(message = pState.message)
        is UiState.Success -> {
            val myProfile = pState.data
            if (myProfile == null) {
                ProfileSetupScreen(
                    initialName = user.displayName.orEmpty(),
                    isSaving = isSavingProfile,
                    isOnboarding = true,
                    onSave = { name, role, subject, school, bio, officeHours, availableNow ->
                        homeViewModel.saveProfile(
                            displayName = name,
                            role = role,
                            subject = subject,
                            school = school,
                            bio = bio,
                            officeHours = officeHours,
                            availableNow = availableNow,
                            photoUrl = user.photoUrl?.toString().orEmpty(),
                            email = user.email,
                            isNewProfile = true
                        )
                    }
                )
            } else if (editingProfile) {
                BackHandler { editingProfile = false }
                ProfileSetupScreen(
                    initialName = user.displayName.orEmpty(),
                    initialProfile = myProfile,
                    isSaving = isSavingProfile,
                    isOnboarding = false,
                    onSave = { name, role, subject, school, bio, officeHours, availableNow ->
                        homeViewModel.saveProfile(
                            displayName = name,
                            role = role,
                            subject = subject,
                            school = school,
                            bio = bio,
                            officeHours = officeHours,
                            availableNow = availableNow,
                            photoUrl = user.photoUrl?.toString().orEmpty(),
                            email = user.email,
                            isNewProfile = false,
                            onSaved = { editingProfile = false }
                        )
                    }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isMediumOrExpanded = maxWidth >= 600.dp
                    val isExpanded = maxWidth >= 840.dp

                    if (!isExpanded && openConversationId != null) {
                        val convId = openConversationId!!
                        ConversationHost(
                            currentUserId = user.uid,
                            conversationId = convId,
                            senderName = myProfile.displayName,
                            showBackButton = true,
                            onBack = { openConversationId = null }
                        )
                    } else {
                        val conversationCount = (conversationsState as? UiState.Success)?.data?.size ?: 0
                        val tabLabel: (HomeTab) -> String = { tab ->
                            when (tab) {
                                HomeTab.CHATS -> strings.navChats
                                HomeTab.DIRECTORY -> strings.navPeople
                                HomeTab.SAVED -> strings.navSaved
                                HomeTab.PROFILE -> strings.navProfile
                            }
                        }

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            contentWindowInsets = WindowInsets.safeDrawing,
                            floatingActionButton = {
                                if (activeTab == HomeTab.CHATS) {
                                    ExtendedFloatingActionButton(
                                        onClick = { activeTab = HomeTab.DIRECTORY },
                                        icon = { Icon(Icons.Rounded.AddComment, contentDescription = null) },
                                        text = { Text(strings.newQaFab) },
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.testTag("new_chat_fab")
                                    )
                                }
                            },
                            bottomBar = {
                                if (!isMediumOrExpanded) {
                                    NavigationBar {
                                        HomeTab.entries.forEach { tab ->
                                            val selected = activeTab == tab
                                            val label = tabLabel(tab)
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { activeTab = tab },
                                                icon = {
                                                    NavTabIcon(
                                                        tab = tab,
                                                        selected = selected,
                                                        contentDescription = label,
                                                        unreadCount = if (tab == HomeTab.CHATS) totalUnread else 0
                                                    )
                                                },
                                                label = { Text(label) },
                                                modifier = Modifier.testTag(tab.testTag)
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (isMediumOrExpanded) {
                                    NavigationRail(
                                        modifier = Modifier.fillMaxHeight()
                                    ) {
                                        HomeTab.entries.forEach { tab ->
                                            val selected = activeTab == tab
                                            val label = tabLabel(tab)
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { activeTab = tab },
                                                icon = {
                                                    NavTabIcon(
                                                        tab = tab,
                                                        selected = selected,
                                                        contentDescription = label,
                                                        unreadCount = if (tab == HomeTab.CHATS) totalUnread else 0
                                                    )
                                                },
                                                label = { Text(label) },
                                                modifier = Modifier.testTag(tab.testTag)
                                            )
                                        }
                                    }
                                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }

                                when (activeTab) {
                                    HomeTab.CHATS -> {
                                        if (isExpanded) {
                                            Box(modifier = Modifier.weight(0.42f).fillMaxHeight()) {
                                                ChatsListScreen(
                                                    currentUserId = user.uid,
                                                    myProfile = myProfile,
                                                    conversationsState = conversationsState,
                                                    searchQuery = chatSearchQuery,
                                                    selectedFilter = chatFilter,
                                                    selectedConversationId = openConversationId,
                                                    onSearchChanged = homeViewModel::updateChatSearch,
                                                    onFilterChanged = homeViewModel::updateChatFilter,
                                                    onConversationClick = { openConversationId = it.id },
                                                    onFindPeopleClick = { activeTab = HomeTab.DIRECTORY }
                                                )
                                            }
                                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                                                val convId = openConversationId
                                                if (convId != null) {
                                                    ConversationHost(
                                                        currentUserId = user.uid,
                                                        conversationId = convId,
                                                        senderName = myProfile.displayName,
                                                        showBackButton = false,
                                                        onBack = { openConversationId = null }
                                                    )
                                                } else {
                                                    EmptyStateView(
                                                        icon = Icons.Outlined.Forum,
                                                        title = "Select a Q&A chat",
                                                        subtitle = "Choose a conversation on the left or start a new one from People."
                                                    )
                                                }
                                            }
                                        } else {
                                            ChatsListScreen(
                                                currentUserId = user.uid,
                                                myProfile = myProfile,
                                                conversationsState = conversationsState,
                                                searchQuery = chatSearchQuery,
                                                selectedFilter = chatFilter,
                                                selectedConversationId = openConversationId,
                                                onSearchChanged = homeViewModel::updateChatSearch,
                                                onFilterChanged = homeViewModel::updateChatFilter,
                                                onConversationClick = { openConversationId = it.id },
                                                onFindPeopleClick = { activeTab = HomeTab.DIRECTORY }
                                            )
                                        }
                                    }

                                    HomeTab.DIRECTORY -> {
                                        DirectoryScreen(
                                            directoryState = directoryState,
                                            searchQuery = directorySearchQuery,
                                            roleFilter = directoryRoleFilter,
                                            onSearchChanged = homeViewModel::updateDirectorySearch,
                                            onRoleFilterChanged = homeViewModel::updateDirectoryRoleFilter,
                                            onStartChat = { person -> pendingNewChatTarget = person }
                                        )
                                    }

                                    HomeTab.SAVED -> {
                                        SavedNotesScreen(
                                            bookmarksState = bookmarksState,
                                            searchQuery = savedSearchQuery,
                                            selectedFilter = savedFilter,
                                            onSearchChanged = homeViewModel::updateSavedSearch,
                                            onFilterChanged = homeViewModel::updateSavedFilter,
                                            onOpenConversation = { convId ->
                                                activeTab = HomeTab.CHATS
                                                openConversationId = convId
                                            },
                                            onRemoveBookmark = homeViewModel::removeBookmark,
                                            onShowError = homeViewModel::showMessage
                                        )
                                    }

                                    HomeTab.PROFILE -> {
                                        ProfileScreen(
                                            profile = myProfile,
                                            privateEmail = privateEmail.ifBlank { user.email.orEmpty() },
                                            conversationCount = conversationCount,
                                            savedNotesCount = savedNotesCount,
                                            blockedUsers = blockedUsers,
                                            language = language,
                                            onLanguageChanged = onLanguageChanged,
                                            onToggleAvailability = homeViewModel::toggleAvailability,
                                            onUnblockUser = homeViewModel::unblockUser,
                                            onEditProfile = { editingProfile = true },
                                            onSignOut = {
                                                openConversationId = null
                                                signOut(credentialManager, scope)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                pendingNewChatTarget?.let { target ->
                    SubjectPickerDialog(
                        title = "Start Q&A with ${target.displayName}",
                        currentSubject = target.subject.ifBlank { myProfile.subject },
                        onSelect = { subject ->
                            pendingNewChatTarget = null
                            homeViewModel.openConversationWith(
                                myProfile = myProfile,
                                otherProfile = target,
                                subjectTag = subject,
                                onReady = { convId ->
                                    activeTab = HomeTab.CHATS
                                    openConversationId = convId
                                }
                            )
                        },
                        onDismiss = { pendingNewChatTarget = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(
    tab: HomeTab,
    selected: Boolean,
    contentDescription: String,
    unreadCount: Int
) {
    val icon = @Composable {
        Icon(
            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
            contentDescription = contentDescription
        )
    }
    if (unreadCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (unreadCount > 99) "99+" else unreadCount.toString())
                }
            }
        ) {
            icon()
        }
    } else {
        icon()
    }
}

@Composable
private fun ConversationHost(
    currentUserId: String,
    conversationId: String,
    senderName: String,
    showBackButton: Boolean,
    onBack: () -> Unit
) {
    key(currentUserId, conversationId) {
        val convViewModel: ConversationViewModel = viewModel(
            key = "conv_${currentUserId}_$conversationId",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    ConversationViewModel(
                        repository = ChatRepository(db),
                        currentUserId = currentUserId,
                        conversationId = conversationId,
                        voiceRecorder = VoiceRecorder(app.applicationContext),
                        voicePlayer = VoicePlayer(app.applicationContext)
                    )
                }
            }
        )
        ChatScreen(
            viewModel = convViewModel,
            senderName = senderName,
            showBackButton = showBackButton,
            onBack = onBack
        )
    }
}
