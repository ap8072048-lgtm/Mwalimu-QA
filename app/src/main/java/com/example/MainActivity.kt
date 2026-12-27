package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ChatRepository
import com.example.data.MwalimuFirestore
import com.example.data.NotificationHelper
import com.example.data.VoicePlayer
import com.example.data.VoiceRecorder
import com.example.data.reauthenticateWithGoogle
import com.example.data.signOut
import com.example.model.Conversation
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.CreateGroupDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.InAppAlert
import com.example.ui.components.InAppMessageBanner
import com.example.ui.components.JoinGroupDialog
import com.example.ui.components.LoadingStateView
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
import com.example.ui.theme.AppPrefs
import com.example.ui.theme.ChatFontSize
import com.example.ui.theme.DraftPrefs
import com.example.ui.theme.LocalChatFontScale
import com.example.ui.theme.LocalHapticsEnabled
import com.example.ui.theme.MwalimuTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.ConversationViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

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
    private var pendingDeepLinkConversationId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)
        pendingDeepLinkConversationId = intent?.getStringExtra(NotificationHelper.EXTRA_CONVERSATION_ID)
        enableEdgeToEdge()
        setContent {
            MwalimuAppRoot(
                deepLinkConversationId = pendingDeepLinkConversationId,
                onConsumeDeepLink = { pendingDeepLinkConversationId = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(NotificationHelper.EXTRA_CONVERSATION_ID)?.let { convId ->
            pendingDeepLinkConversationId = convId
        }
    }
}

@Composable
private fun MwalimuAppRoot(
    deepLinkConversationId: String?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    var language by remember { mutableStateOf(LanguagePrefs.load(context)) }
    var themeMode by remember { mutableStateOf(AppPrefs.loadThemeMode(context)) }
    var fontSize by remember { mutableStateOf(AppPrefs.loadChatFontSize(context)) }
    var hapticsEnabled by remember { mutableStateOf(AppPrefs.loadHapticsEnabled(context)) }
    var notificationsEnabled by remember { mutableStateOf(AppPrefs.loadNotificationsEnabled(context)) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsEnabled = granted
        AppPrefs.saveNotificationsEnabled(context, granted)
    }

    val handleLanguageChange: (AppLanguage) -> Unit = { selected ->
        language = selected
        LanguagePrefs.save(context, selected)
    }
    val handleThemeChange: (ThemeMode) -> Unit = { selected ->
        themeMode = selected
        AppPrefs.saveThemeMode(context, selected)
    }
    val handleFontSizeChange: (ChatFontSize) -> Unit = { selected ->
        fontSize = selected
        AppPrefs.saveChatFontSize(context, selected)
    }
    val handleHapticsChange: (Boolean) -> Unit = { enabled ->
        hapticsEnabled = enabled
        AppPrefs.saveHapticsEnabled(context, enabled)
    }
    val handleNotificationsChange: (Boolean) -> Unit = { enabled ->
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.hasPermission(context)) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            notificationsEnabled = enabled
            AppPrefs.saveNotificationsEnabled(context, enabled)
        }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    MwalimuTheme(darkTheme = useDarkTheme) {
        CompositionLocalProvider(
            LocalAppStrings provides stringsFor(language),
            LocalChatFontScale provides fontSize.scale,
            LocalHapticsEnabled provides hapticsEnabled
        ) {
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
                        themeMode = themeMode,
                        fontSize = fontSize,
                        hapticsEnabled = hapticsEnabled,
                        notificationsEnabled = notificationsEnabled,
                        deepLinkConversationId = deepLinkConversationId,
                        onConsumeDeepLink = onConsumeDeepLink,
                        onLanguageChanged = handleLanguageChange,
                        onThemeModeChanged = handleThemeChange,
                        onFontSizeChanged = handleFontSizeChange,
                        onHapticsChanged = handleHapticsChange,
                        onNotificationsChanged = handleNotificationsChange
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    user: FirebaseUser,
    language: AppLanguage,
    themeMode: ThemeMode,
    fontSize: ChatFontSize,
    hapticsEnabled: Boolean,
    notificationsEnabled: Boolean,
    deepLinkConversationId: String?,
    onConsumeDeepLink: () -> Unit,
    onLanguageChanged: (AppLanguage) -> Unit,
    onThemeModeChanged: (ThemeMode) -> Unit,
    onFontSizeChanged: (ChatFontSize) -> Unit,
    onHapticsChanged: (Boolean) -> Unit,
    onNotificationsChanged: (Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val homeViewModel: HomeViewModel = viewModel(
        key = "home_${user.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = MwalimuFirestore.get(app)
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
    val isDeletingAccount by homeViewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val snackbarMessage by homeViewModel.snackbarMessage.collectAsStateWithLifecycle()
    var activeFcmToken by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by remember { mutableStateOf(HomeTab.CHATS) }
    var openConversationId by remember { mutableStateOf<String?>(null) }
    var editingProfile by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showJoinGroupDialog by remember { mutableStateOf(false) }
    var draftsVersion by remember { mutableIntStateOf(0) }
    var inAppAlert by remember { mutableStateOf<InAppAlert?>(null) }
    var isAppInForeground by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isAppInForeground = true
                Lifecycle.Event.ON_STOP -> isAppInForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(deepLinkConversationId) {
        if (!deepLinkConversationId.isNullOrBlank()) {
            activeTab = HomeTab.CHATS
            openConversationId = deepLinkConversationId
            onConsumeDeepLink()
        }
    }

    val drafts = remember(draftsVersion, openConversationId) {
        DraftPrefs.loadAllDrafts(context)
    }

    val allConversations = remember(conversationsState) {
        (conversationsState as? UiState.Success)?.data.orEmpty()
    }
    val directoryUsers = remember(directoryState) {
        (directoryState as? UiState.Success)?.data.orEmpty()
    }

    val totalUnread = remember(allConversations, user.uid) {
        allConversations
            .filter { !it.isArchivedBy(user.uid) }
            .sumOf { it.unreadCountFor(user.uid) }
    }
    val savedNotesCount = (bookmarksState as? UiState.Success)?.data?.size ?: 0

    // Presence heartbeat while workspace is active
    val hasProfile = (myProfileState as? UiState.Success)?.data != null
    LaunchedEffect(hasProfile) {
        if (!hasProfile) return@LaunchedEffect
        while (true) {
            homeViewModel.pingPresence()
            delay(45_000L)
        }
    }

    // Best-effort FCM device token sync for background push alerts
    LaunchedEffect(hasProfile, notificationsEnabled) {
        if (!hasProfile) return@LaunchedEffect
        if (notificationsEnabled) {
            val token = try {
                FirebaseMessaging.getInstance().token.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (!token.isNullOrBlank()) {
                activeFcmToken = token
                homeViewModel.registerFcmToken(token)
            }
        } else {
            val tokenToRemove = activeFcmToken
            if (!tokenToRemove.isNullOrBlank()) {
                homeViewModel.removeFcmToken(tokenToRemove)
                activeFcmToken = null
            }
        }
    }

    // Track incoming messages in other non-muted conversations: OS alert if backgrounded, banner if foregrounded
    var seenTimestamps by remember { mutableStateOf<Map<String, Long>?>(null) }
    LaunchedEffect(allConversations, openConversationId, isAppInForeground, notificationsEnabled) {
        if (conversationsState !is UiState.Success) return@LaunchedEffect
        val latestMap = allConversations.associate { conv ->
            val ms = conv.lastMessageAt?.toDate()?.time ?: 0L
            conv.id to ms
        }
        val previous = seenTimestamps
        seenTimestamps = latestMap
        if (previous != null) {
            val fresh = allConversations.firstOrNull { conv ->
                val prevMs = previous[conv.id] ?: 0L
                val currMs = latestMap[conv.id] ?: 0L
                currMs > prevMs &&
                    conv.lastMessageSenderId.isNotBlank() &&
                    conv.lastMessageSenderId != user.uid &&
                    (conv.id != openConversationId || !isAppInForeground) &&
                    !conv.isMutedBy(user.uid) &&
                    !conv.isArchivedBy(user.uid) &&
                    !conv.lastMessageDeleted
            }
            if (fresh != null) {
                val senderLabel = if (fresh.isGroup) {
                    val sender = fresh.participantNames[fresh.lastMessageSenderId]?.substringBefore(' ')
                    if (!sender.isNullOrBlank()) "${fresh.otherName(user.uid)} · $sender"
                    else fresh.otherName(user.uid)
                } else {
                    fresh.otherName(user.uid)
                }
                val body = fresh.lastMessageText.ifBlank { "New message" }
                if (!isAppInForeground) {
                    if (notificationsEnabled) {
                        NotificationHelper.showMessageNotification(
                            context = context,
                            conversationId = fresh.id,
                            title = senderLabel,
                            body = body
                        )
                    }
                } else if (fresh.id != openConversationId) {
                    inAppAlert = InAppAlert(
                        conversationId = fresh.id,
                        title = senderLabel,
                        body = body
                    )
                }
            }
        }
    }

    LaunchedEffect(inAppAlert) {
        if (inAppAlert != null) {
            delay(4_000L)
            inAppAlert = null
        }
    }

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
                Box(modifier = Modifier.fillMaxSize()) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isMediumOrExpanded = maxWidth >= 600.dp
                        val isExpanded = maxWidth >= 840.dp

                        if (!isExpanded && openConversationId != null) {
                            val convId = openConversationId!!
                            ConversationHost(
                                currentUserId = user.uid,
                                conversationId = convId,
                                senderName = myProfile.displayName,
                                allConversations = allConversations,
                                directoryUsers = directoryUsers,
                                showBackButton = true,
                                onDraftChanged = { draftsVersion++ },
                                onBack = {
                                    openConversationId = null
                                    draftsVersion++
                                }
                            )
                        } else {
                            val conversationCount = allConversations.size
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
                                    if (activeTab == HomeTab.CHATS && (!isExpanded || openConversationId == null)) {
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
                                                        drafts = drafts,
                                                        searchQuery = chatSearchQuery,
                                                        selectedFilter = chatFilter,
                                                        selectedConversationId = openConversationId,
                                                        showFindPeopleHeaderAction = openConversationId != null,
                                                        onSearchChanged = homeViewModel::updateChatSearch,
                                                        onFilterChanged = homeViewModel::updateChatFilter,
                                                        onConversationClick = { openConversationId = it.id },
                                                        onFindPeopleClick = { activeTab = HomeTab.DIRECTORY },
                                                        onCreateGroupClick = { showCreateGroupDialog = true },
                                                        onJoinGroupClick = { showJoinGroupDialog = true },
                                                        onTogglePin = { conv ->
                                                            homeViewModel.setConversationPin(conv.id, !conv.isPinnedBy(user.uid))
                                                        },
                                                        onToggleMute = { conv ->
                                                            homeViewModel.setConversationMute(conv.id, !conv.isMutedBy(user.uid))
                                                        },
                                                        onToggleArchive = { conv ->
                                                            homeViewModel.setConversationArchive(conv.id, !conv.isArchivedBy(user.uid))
                                                        },
                                                        onClearChat = { conv ->
                                                            homeViewModel.clearConversation(conv.id)
                                                        }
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
                                                            allConversations = allConversations,
                                                            directoryUsers = directoryUsers,
                                                            showBackButton = false,
                                                            onDraftChanged = { draftsVersion++ },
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
                                                    drafts = drafts,
                                                    searchQuery = chatSearchQuery,
                                                    selectedFilter = chatFilter,
                                                    selectedConversationId = openConversationId,
                                                    onSearchChanged = homeViewModel::updateChatSearch,
                                                    onFilterChanged = homeViewModel::updateChatFilter,
                                                    onConversationClick = { openConversationId = it.id },
                                                    onFindPeopleClick = { activeTab = HomeTab.DIRECTORY },
                                                    onCreateGroupClick = { showCreateGroupDialog = true },
                                                    onJoinGroupClick = { showJoinGroupDialog = true },
                                                    onTogglePin = { conv ->
                                                        homeViewModel.setConversationPin(conv.id, !conv.isPinnedBy(user.uid))
                                                    },
                                                    onToggleMute = { conv ->
                                                        homeViewModel.setConversationMute(conv.id, !conv.isMutedBy(user.uid))
                                                    },
                                                    onToggleArchive = { conv ->
                                                        homeViewModel.setConversationArchive(conv.id, !conv.isArchivedBy(user.uid))
                                                    },
                                                    onClearChat = { conv ->
                                                        homeViewModel.clearConversation(conv.id)
                                                    }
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
                                                onStartChat = { person ->
                                                    homeViewModel.openConversationWith(
                                                        myProfile = myProfile,
                                                        otherProfile = person,
                                                        subjectTag = person.subject.ifBlank { "General Q&A" },
                                                        onReady = { convId ->
                                                            activeTab = HomeTab.CHATS
                                                            openConversationId = convId
                                                        }
                                                    )
                                                }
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
                                                themeMode = themeMode,
                                                fontSize = fontSize,
                                                hapticsEnabled = hapticsEnabled,
                                                notificationsEnabled = notificationsEnabled,
                                                onLanguageChanged = onLanguageChanged,
                                                onThemeModeChanged = onThemeModeChanged,
                                                onFontSizeChanged = onFontSizeChanged,
                                                onHapticsChanged = onHapticsChanged,
                                                onNotificationsChanged = onNotificationsChanged,
                                                onToggleAvailability = homeViewModel::toggleAvailability,
                                                onUnblockUser = homeViewModel::unblockUser,
                                                onEditProfile = { editingProfile = true },
                                                onSignOut = {
                                                    val tokenToRemove = activeFcmToken
                                                    openConversationId = null
                                                    scope.launch {
                                                        if (!tokenToRemove.isNullOrBlank()) {
                                                            homeViewModel.removeFcmToken(tokenToRemove)
                                                        }
                                                        activeFcmToken = null
                                                        signOut(credentialManager, scope)
                                                    }
                                                },
                                                isDeletingAccount = isDeletingAccount,
                                                onDeleteAccount = {
                                                    homeViewModel.deleteAccount(
                                                        reauthenticate = {
                                                            reauthenticateWithGoogle(context, credentialManager)
                                                        },
                                                        onFinalizeAuthDelete = {
                                                            withContext(NonCancellable) {
                                                                try {
                                                                    val current = Firebase.auth.currentUser
                                                                        ?: return@withContext Result.failure(
                                                                            IllegalStateException("Not signed in.")
                                                                        )
                                                                    current.delete().await()
                                                                    runCatching {
                                                                        credentialManager.clearCredentialState(
                                                                            ClearCredentialStateRequest()
                                                                        )
                                                                    }
                                                                    Firebase.auth.signOut()
                                                                    activeFcmToken = null
                                                                    Result.success(Unit)
                                                                } catch (e: CancellationException) {
                                                                    throw e
                                                                } catch (e: Exception) {
                                                                    Result.failure(e)
                                                                }
                                                            }
                                                        },
                                                        onSuccess = {
                                                            openConversationId = null
                                                        }
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Slide-down in-app heads-up banner for incoming messages in other non-muted chats
                    InAppMessageBanner(
                        alert = inAppAlert,
                        onClick = { targetConvId ->
                            inAppAlert = null
                            activeTab = HomeTab.CHATS
                            openConversationId = targetConvId
                        },
                        onDismiss = { inAppAlert = null },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = 520.dp)
                    )
                }

                if (showCreateGroupDialog) {
                    CreateGroupDialog(
                        directoryUsers = directoryUsers,
                        defaultSubject = myProfile.subject,
                        onCreate = { name, desc, subject, members ->
                            showCreateGroupDialog = false
                            homeViewModel.createStudyGroup(
                                myProfile = myProfile,
                                name = name,
                                description = desc,
                                subjectTag = subject,
                                members = members,
                                onReady = { convId ->
                                    activeTab = HomeTab.CHATS
                                    openConversationId = convId
                                }
                            )
                        },
                        onDismiss = { showCreateGroupDialog = false }
                    )
                }

                if (showJoinGroupDialog) {
                    JoinGroupDialog(
                        onJoin = { code ->
                            showJoinGroupDialog = false
                            homeViewModel.joinGroupByCode(
                                myProfile = myProfile,
                                code = code,
                                onReady = { convId ->
                                    activeTab = HomeTab.CHATS
                                    openConversationId = convId
                                }
                            )
                        },
                        onDismiss = { showJoinGroupDialog = false }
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
    allConversations: List<Conversation>,
    directoryUsers: List<UserProfile>,
    showBackButton: Boolean,
    onDraftChanged: () -> Unit,
    onBack: () -> Unit
) {
    key(currentUserId, conversationId) {
        val convViewModel: ConversationViewModel = viewModel(
            key = "conv_${currentUserId}_$conversationId",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val db = MwalimuFirestore.get(app)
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
            allConversations = allConversations,
            directoryUsers = directoryUsers,
            showBackButton = showBackButton,
            onDraftChanged = onDraftChanged,
            onBack = onBack
        )
    }
}
