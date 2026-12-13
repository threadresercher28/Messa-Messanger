package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ble.BleTransport
import com.example.data.local.ChatEntity
import com.example.data.local.MessageEntity
import com.example.ui.MessengerViewModel
import com.example.ui.UiEffect
import com.example.ui.components.WallpaperBackground
import com.example.ui.screens.AboutDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BleNearbyDialog
import com.example.ui.screens.CallOverlay
import com.example.ui.screens.ChannelRequiredDialog
import com.example.ui.screens.ChatActionSheet
import com.example.ui.screens.ChatListPane
import com.example.ui.screens.ContactsDialog
import com.example.ui.screens.ConversationPane
import com.example.ui.screens.ForwardChatPickerDialog
import com.example.ui.screens.FullScreenImageDialog
import com.example.ui.screens.GroupManagementDialog
import com.example.ui.screens.LanPeersDialog
import com.example.ui.screens.MessageActionSheet
import com.example.ui.screens.MessengerDrawerContent
import com.example.ui.screens.NewGroupDialog
import com.example.ui.screens.PasscodeLockScreen
import com.example.ui.screens.PeerProfileDialog
import com.example.ui.screens.SecretTtlDialog
import com.example.ui.screens.SelfProfileDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TextPromptDialog
import com.example.ui.theme.LocalMessengerStyle
import com.example.ui.theme.MessengerTheme
import com.example.util.NotificationHelper
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MessengerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current

            var pendingSaveSourcePath by remember { mutableStateOf<String?>(null) }
            var pendingAudioAcceptIncoming by remember { mutableStateOf(false) }

            val photoPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.PickMultipleVisualMedia(10)
            ) { uris ->
                if (uris.isNotEmpty()) viewModel.attachUris(uris)
            }

            val filePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) viewModel.attachUris(uris)
            }

            val exportJsonLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) viewModel.exportAllDataToUri(uri)
            }

            val saveFileAsLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("*/*")
            ) { uri ->
                val src = pendingSaveSourcePath
                pendingSaveSourcePath = null
                if (uri != null && src != null) {
                    viewModel.saveFileCopyToUri(src, uri)
                }
            }

            val blePermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                val allGranted = result.values.all { it }
                viewModel.onBlePermissionsResult(allGranted)
            }

            val audioPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                viewModel.onRecordAudioPermissionResult(granted, pendingAudioAcceptIncoming)
            }

            fun requestAudioPermission(acceptIncoming: Boolean) {
                pendingAudioAcceptIncoming = acceptIncoming
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    viewModel.onRecordAudioPermissionResult(true, acceptIncoming)
                } else {
                    audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            fun requestBlePermissions() {
                val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    arrayOf(
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_ADVERTISE,
                        Manifest.permission.BLUETOOTH_CONNECT
                    )
                } else {
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                val already = needed.all {
                    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                }
                if (already) {
                    viewModel.onBlePermissionsResult(true)
                } else {
                    blePermLauncher.launch(needed)
                }
            }

            LaunchedEffect(Unit) {
                viewModel.effects.collect { effect ->
                    when (effect) {
                        is UiEffect.ShowMessage -> {
                            Toast.makeText(context, effect.text, Toast.LENGTH_SHORT).show()
                        }
                        is UiEffect.OpenExternalFile -> {
                            val openIntent = viewModel.mediaStorage.createOpenFileIntent(effect.path, effect.mime)
                            if (openIntent != null) {
                                try {
                                    context.startActivity(openIntent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Нет приложения для открытия файла", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Файл не найден", Toast.LENGTH_SHORT).show()
                            }
                        }
                        is UiEffect.RequestSaveFileAs -> {
                            pendingSaveSourcePath = effect.sourcePath
                            saveFileAsLauncher.launch(effect.suggestedName)
                        }
                        is UiEffect.RequestBlePermissions -> {
                            requestBlePermissions()
                        }
                        is UiEffect.RequestAudioPermission -> {
                            requestAudioPermission(effect.acceptIncoming)
                        }
                    }
                }
            }

            MessengerTheme(settings = state.settings) {
                if (state.appLocked) {
                    PasscodeLockScreen(onTryUnlock = viewModel::tryUnlock)
                } else if (!state.settings.accountRegistered || !state.settings.accountAuthenticated) {
                    AuthScreen(
                        settings = state.settings,
                        authBusy = state.authBusy,
                        authError = state.authError,
                        onRegister = viewModel::registerAccount,
                        onLogin = viewModel::loginAccount,
                        onClearError = viewModel::clearAuthError
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MessengerAppRoot(
                            viewModel = viewModel,
                            onPickPhotos = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onPickFiles = {
                                filePickerLauncher.launch(arrayOf("*/*"))
                            },
                            onExportJson = {
                                exportJsonLauncher.launch("messenger_export.json")
                            }
                        )
                        if (state.callState.active) {
                            CallOverlay(
                                callState = state.callState,
                                micMuted = state.micMuted,
                                callClockTick = state.callClockTick,
                                verifiedNicks = state.settings.verifiedNicks,
                                onToggleMic = viewModel::toggleMic,
                                onAccept = viewModel::acceptCall,
                                onHangup = viewModel::hangupCall
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppForeground(true)
    }

    override fun onStop() {
        super.onStop()
        viewModel.setAppForeground(false)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val chatId = intent?.getStringExtra(NotificationHelper.EXTRA_CHAT_ID)
        if (!chatId.isNullOrBlank()) {
            viewModel.openChat(chatId)
        }
    }
}

@Composable
private fun MessengerAppRoot(
    viewModel: MessengerViewModel,
    onPickPhotos: () -> Unit,
    onPickFiles: () -> Unit,
    onExportJson: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val style = LocalMessengerStyle.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var selectedMsgForSheet by remember { mutableStateOf<MessageEntity?>(null) }
    var selectedChatForSheet by remember { mutableStateOf<Pair<ChatEntity, Boolean>?>(null) }

    var confirmDeleteMsg by remember { mutableStateOf<MessageEntity?>(null) }
    var confirmClearChat by remember { mutableStateOf<ChatEntity?>(null) }
    var confirmDeleteChat by remember { mutableStateOf<ChatEntity?>(null) }
    var secretTtlDialogChat by remember { mutableStateOf<ChatEntity?>(null) }
    var promptAddContactOnly by remember { mutableStateOf(false) }

    if (state.showSettings) {
        SettingsScreen(
            initialSettings = state.settings,
            initialTab = state.settingsInitialTab,
            mediaDirPath = viewModel.mediaStorage.mediaDir.absolutePath,
            onSave = { viewModel.saveSettings(it) },
            onExportJson = onExportJson,
            onClearAllData = { viewModel.clearAllData() },
            onClose = viewModel::closeSettings
        )
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = state.activeChat == null,
            drawerContent = {
                MessengerDrawerContent(
                    settings = state.settings,
                    netOk = state.netOk,
                    bleRunning = state.bleRunning,
                    blePeers = state.blePeers,
                    lanPeersCount = state.lanPeers.size,
                    onMyProfile = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowMyProfile(true)
                    },
                    onNewChat = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowNewChat(true)
                    },
                    onNewSecret = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowNewSecret(true)
                    },
                    onNewGroup = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowNewGroup(true)
                    },
                    onNewChannel = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowNewChannel(true)
                    },
                    onContacts = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowContacts(true)
                    },
                    onSaved = {
                        scope.launch { drawerState.close() }
                        viewModel.openSavedChat()
                    },
                    onToggleNet = {
                        scope.launch { drawerState.close() }
                        viewModel.toggleNetMode()
                    },
                    onToggleBle = {
                        scope.launch { drawerState.close() }
                        viewModel.toggleBleMode()
                    },
                    onBleNearby = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowBleNearby(true)
                    },
                    onLanPeers = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowLanPeers(true)
                    },
                    onToggleTheme = {
                        scope.launch { drawerState.close() }
                        viewModel.toggleTheme()
                    },
                    onLockNow = {
                        scope.launch { drawerState.close() }
                        viewModel.lockNow()
                    },
                    onSettings = {
                        scope.launch { drawerState.close() }
                        viewModel.openSettings(0)
                    },
                    onAbout = {
                        scope.launch { drawerState.close() }
                        viewModel.setShowAbout(true)
                    },
                    onLogout = {
                        scope.launch { drawerState.close() }
                        viewModel.logoutAccount()
                    }
                )
            }
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(style.bg)
            ) {
                val isTwoPane = maxWidth >= 700.dp

                if (isTwoPane) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        ChatListPane(
                            chats = state.filteredChats,
                            globalSearchResults = state.globalSearchResults,
                            activeChatId = state.activeChatId,
                            query = state.sidebarQuery,
                            settings = state.settings,
                            netOk = state.netOk,
                            bleRunning = state.bleRunning,
                            blePeersCount = state.blePeers.size,
                            lanPeersCount = state.lanPeers.size,
                            onQueryChange = viewModel::onSidebarQueryChange,
                            onOpenMenu = { scope.launch { drawerState.open() } },
                            onOpenBleNearby = { viewModel.setShowBleNearby(true) },
                            onOpenLanPeers = { viewModel.setShowLanPeers(true) },
                            onSelectChat = viewModel::openChat,
                            onJumpFromSearch = viewModel::jumpFromSearch,
                            onLongPressChat = { chat -> selectedChatForSheet = chat to false },
                            modifier = Modifier
                                .width(340.dp)
                                .fillMaxHeight()
                        )
                        VerticalDivider(color = style.line)
                        if (state.activeChat != null) {
                            ConversationPane(
                                state = state,
                                showBackButton = false,
                                onBack = viewModel::closeChat,
                                onOpenChatInfo = viewModel::openProfileFor,
                                onOpenChatMenu = { selectedChatForSheet = it to true },
                                onStartCall = { viewModel.startCall() },
                                onToggleMic = viewModel::toggleMic,
                                onSetSecretTtl = viewModel::setSecretTtl,
                                onComposerChange = viewModel::onComposerTextChange,
                                onSend = viewModel::sendMessage,
                                onPickPhotos = onPickPhotos,
                                onPickFiles = onPickFiles,
                                onEditLastMessage = viewModel::editLastMessage,
                                onCancelReplyOrEdit = viewModel::cancelReplyOrEdit,
                                onOpenSearch = viewModel::openInChatSearch,
                                onCloseSearch = viewModel::closeInChatSearch,
                                onSearchQueryChange = viewModel::updateInChatSearchQuery,
                                onSearchStep = viewModel::stepInChatSearch,
                                onUnpinMessage = { viewModel.togglePinnedMessage(null) },
                                onJumpToMessage = viewModel::jumpToMessage,
                                onClearJumpEvent = viewModel::clearJumpEvent,
                                onMessageLongPressOrTap = { selectedMsgForSheet = it },
                                onMessageDoubleTap = { viewModel.startReply(it.id) },
                                onFileClick = viewModel::openFile,
                                onReactionClick = viewModel::toggleReaction,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            WallpaperBackground(modifier = Modifier.weight(1f).fillMaxSize()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Surface(
                                        color = Color(0x47000000),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Text(
                                            text = "Выберите, кому хотели бы написать",
                                            color = Color.White,
                                            fontSize = 14.5.sp,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (state.activeChat != null) {
                        ConversationPane(
                            state = state,
                            showBackButton = true,
                            onBack = viewModel::closeChat,
                            onOpenChatInfo = viewModel::openProfileFor,
                            onOpenChatMenu = { selectedChatForSheet = it to true },
                            onStartCall = { viewModel.startCall() },
                            onToggleMic = viewModel::toggleMic,
                            onSetSecretTtl = viewModel::setSecretTtl,
                            onComposerChange = viewModel::onComposerTextChange,
                            onSend = viewModel::sendMessage,
                            onPickPhotos = onPickPhotos,
                            onPickFiles = onPickFiles,
                            onEditLastMessage = viewModel::editLastMessage,
                            onCancelReplyOrEdit = viewModel::cancelReplyOrEdit,
                            onOpenSearch = viewModel::openInChatSearch,
                            onCloseSearch = viewModel::closeInChatSearch,
                            onSearchQueryChange = viewModel::updateInChatSearchQuery,
                            onSearchStep = viewModel::stepInChatSearch,
                            onUnpinMessage = { viewModel.togglePinnedMessage(null) },
                            onJumpToMessage = viewModel::jumpToMessage,
                            onClearJumpEvent = viewModel::clearJumpEvent,
                            onMessageLongPressOrTap = { selectedMsgForSheet = it },
                            onMessageDoubleTap = { viewModel.startReply(it.id) },
                            onFileClick = viewModel::openFile,
                            onReactionClick = viewModel::toggleReaction,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        ChatListPane(
                            chats = state.filteredChats,
                            globalSearchResults = state.globalSearchResults,
                            activeChatId = state.activeChatId,
                            query = state.sidebarQuery,
                            settings = state.settings,
                            netOk = state.netOk,
                            bleRunning = state.bleRunning,
                            blePeersCount = state.blePeers.size,
                            lanPeersCount = state.lanPeers.size,
                            onQueryChange = viewModel::onSidebarQueryChange,
                            onOpenMenu = { scope.launch { drawerState.open() } },
                            onOpenBleNearby = { viewModel.setShowBleNearby(true) },
                            onOpenLanPeers = { viewModel.setShowLanPeers(true) },
                            onSelectChat = viewModel::openChat,
                            onJumpFromSearch = viewModel::jumpFromSearch,
                            onLongPressChat = { chat -> selectedChatForSheet = chat to false },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    // Context Sheets
    selectedMsgForSheet?.let { msg ->
        val chat = state.activeChat
        if (chat != null) {
            MessageActionSheet(
                chat = chat,
                msg = msg,
                onDismiss = { selectedMsgForSheet = null },
                onReact = { emoji -> viewModel.toggleReaction(msg.id, emoji) },
                onReply = { viewModel.startReply(msg.id) },
                onEdit = { viewModel.startEdit(msg) },
                onTogglePin = { viewModel.togglePinnedMessage(msg.id) },
                onCopyText = { clipboard.setText(AnnotatedString(msg.text)) },
                onOpenFile = { viewModel.openFile(msg) },
                onSaveFileAs = { viewModel.requestSaveFileAs(msg) },
                onForward = { viewModel.openForwardPicker(msg.id) },
                onRetry = { viewModel.retryMessage(msg.id) },
                onDelete = { confirmDeleteMsg = msg }
            )
        }
    }

    selectedChatForSheet?.let { (chat, inChat) ->
        ChatActionSheet(
            chat = chat,
            inChat = inChat,
            onDismiss = { selectedChatForSheet = null },
            onCall = { viewModel.startCall(chat.id) },
            onSearch = { viewModel.openInChatSearch() },
            onProfile = { viewModel.openProfileFor(chat) },
            onSecretTtl = { secretTtlDialogChat = chat },
            onTogglePin = { viewModel.toggleChatPinned(chat.id) },
            onToggleMute = { viewModel.toggleChatMuted(chat.id) },
            onToggleUnread = { viewModel.setChatUnread(chat.id, chat.unread == 0) },
            onClearHistory = { confirmClearChat = chat },
            onDeleteChat = { confirmDeleteChat = chat }
        )
    }

    // Dialogs
    if (state.showMyProfile) {
        SelfProfileDialog(
            settings = state.settings,
            allChats = state.allChats,
            netOk = state.netOk,
            bleRunning = state.bleRunning,
            onDismiss = { viewModel.setShowMyProfile(false) },
            onEditProfile = { viewModel.openSettings(0) }
        )
    }

    state.peerProfileChat?.let { target ->
        val peerNick = target.peerUsername.ifBlank { target.name }
        val hash = remember(target.name) { BleTransport.nameHashHex(target.name) }
        val isNearby = state.settings.bleMode && state.blePeers.any { it.hashHex == hash }
        val isLanNearby = state.lanPeers.any { it.nick.equals(peerNick, ignoreCase = true) }
        PeerProfileDialog(
            chat = target,
            settings = state.settings,
            allChats = state.allChats,
            isBleNearby = isNearby,
            isLanNearby = isLanNearby,
            fingerprint = if (target.kind == "secret") viewModel.getSecretFingerprint(target) else "",
            onDismiss = viewModel::closePeerProfile,
            onOpenChat = { viewModel.openChat(target.id) },
            onCall = { viewModel.startCall(target.id) },
            onOpenSecretTtl = {
                viewModel.closePeerProfile()
                viewModel.openChat(target.id)
                secretTtlDialogChat = target
            },
            onToggleBlock = { viewModel.toggleBlockedUser(target.name) }
        )
    }

    state.groupManageChat?.let { group ->
        GroupManagementDialog(
            chat = group,
            settings = state.settings,
            onDismiss = viewModel::closeGroupManage,
            onSaveSettings = { name, desc, admEdit, admPin, media ->
                viewModel.saveGroupSettings(group.id, name, desc, admEdit, admPin, media)
            },
            onAddMember = { memberRaw -> viewModel.addGroupMember(group.id, memberRaw) },
            onToggleAdmin = { member -> viewModel.toggleGroupAdmin(group.id, member) },
            onKickMember = { member -> viewModel.kickGroupMember(group.id, member) },
            onLeaveGroup = { viewModel.deleteChat(group.id) }
        )
    }

    if (state.showNewChatDialog) {
        TextPromptDialog(
            title = "Новый чат",
            label = "Ник (@username) собеседника",
            onDismiss = { viewModel.setShowNewChat(false) },
            onConfirm = { name ->
                viewModel.setShowNewChat(false)
                viewModel.createOrOpenChat(name)
            }
        )
    }

    if (state.showNewSecretDialog) {
        TextPromptDialog(
            title = "Новый секретный чат",
            label = "Ник (@username) собеседника",
            onDismiss = { viewModel.setShowNewSecret(false) },
            onConfirm = { name ->
                viewModel.setShowNewSecret(false)
                viewModel.createOrOpenSecretChat(name)
            }
        )
    }

    if (state.showNewGroupDialog) {
        NewGroupDialog(
            onDismiss = { viewModel.setShowNewGroup(false) },
            onCreate = { name, members ->
                viewModel.setShowNewGroup(false)
                viewModel.createOrOpenGroup(name, members)
            }
        )
    }

    if (state.showNewChannelDialog) {
        TextPromptDialog(
            title = "Новый канал",
            label = "Название канала",
            onDismiss = { viewModel.setShowNewChannel(false) },
            onConfirm = { name ->
                viewModel.setShowNewChannel(false)
                viewModel.createOrOpenChannel(name)
            }
        )
    }

    if (state.showBleNearbyDialog) {
        BleNearbyDialog(
            bleMode = state.settings.bleMode,
            bleRunning = state.bleRunning,
            peers = state.blePeers,
            knownChats = state.allChats.map { it.chat },
            onDismiss = { viewModel.setShowBleNearby(false) },
            onEnableBle = { viewModel.toggleBleMode() },
            onOpenChatWithName = { name -> viewModel.createOrOpenChat(name) }
        )
    }

    if (state.showLanPeersDialog) {
        LanPeersDialog(
            peers = state.lanPeers,
            verifiedNicks = state.settings.verifiedNicks,
            onDismiss = { viewModel.setShowLanPeers(false) },
            onSelectPeer = viewModel::openLanPeerChat
        )
    }

    if (state.showContacts) {
        val contacts = state.allChats
            .map { it.chat }
            .filter { it.kind == "chat" }
            .sortedBy { it.name.lowercase() }
        ContactsDialog(
            contacts = contacts,
            verifiedNicks = state.settings.verifiedNicks,
            onDismiss = { viewModel.setShowContacts(false) },
            onOpenChat = { viewModel.openChat(it) },
            onOpenProfile = { viewModel.openProfileFor(it) },
            onCall = { viewModel.startCall(it.id) },
            onDeleteContact = { viewModel.deleteChat(it.id) },
            onAddContact = { promptAddContactOnly = true }
        )
    }

    if (promptAddContactOnly) {
        TextPromptDialog(
            title = "Новый контакт",
            label = "Имя или @username",
            onDismiss = { promptAddContactOnly = false },
            onConfirm = { name ->
                promptAddContactOnly = false
                viewModel.createContactOnly(name)
                viewModel.setShowContacts(true)
            }
        )
    }

    state.showUsernamePromptFor?.let { mode ->
        val title = if (mode == "ble") "Bluetooth LE" else "Сеть"
        TextPromptDialog(
            title = title,
            label = "Укажите уникальный @username для работы канала",
            onDismiss = viewModel::dismissUsernamePrompt,
            onConfirm = viewModel::confirmUsernameForChannel
        )
    }

    if (state.showChannelRequiredDialog) {
        ChannelRequiredDialog(
            onDismiss = viewModel::dismissChannelRequired,
            onOpenNetworkSettings = { viewModel.openSettings(2) }
        )
    }

    if (state.showAbout) {
        AboutDialog(onDismiss = { viewModel.setShowAbout(false) })
    }

    if (state.pendingForwardMsgId != null) {
        ForwardChatPickerDialog(
            chats = state.allChats,
            onDismiss = viewModel::dismissForwardPicker,
            onSelectChat = viewModel::forwardMessageTo
        )
    }

    secretTtlDialogChat?.let { target ->
        SecretTtlDialog(
            currentTtl = target.ttl,
            onDismiss = { secretTtlDialogChat = null },
            onSelectTtl = { sec ->
                if (state.activeChatId != target.id) {
                    viewModel.openChat(target.id)
                }
                viewModel.setSecretTtl(sec)
            }
        )
    }

    state.imageViewerPath?.let { path ->
        FullScreenImageDialog(
            filePath = path,
            onDismiss = viewModel::closeImageViewer
        )
    }

    confirmDeleteMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = { confirmDeleteMsg = null },
            title = { Text("Удаление") },
            text = { Text("Удалить сообщение?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteMsg = null
                    viewModel.deleteMessage(msg.id)
                }) { Text("Удалить", color = style.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteMsg = null }) { Text("Отмена") }
            }
        )
    }

    confirmClearChat?.let { chat ->
        AlertDialog(
            onDismissRequest = { confirmClearChat = null },
            title = { Text("Очистить историю") },
            text = { Text("Удалить все сообщения в «${chat.name}»?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearChat = null
                    viewModel.clearChatHistory(chat.id)
                }) { Text("Очистить", color = style.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearChat = null }) { Text("Отмена") }
            }
        )
    }

    confirmDeleteChat?.let { chat ->
        AlertDialog(
            onDismissRequest = { confirmDeleteChat = null },
            title = {
                Text(
                    when (chat.kind) {
                        "group" -> "Покинуть группу?"
                        "channel" -> "Удалить канал?"
                        else -> "Удаление"
                    }
                )
            },
            text = {
                Text(
                    when (chat.kind) {
                        "group" -> "Покинуть группу «${chat.name}» и удалить её историю?"
                        "channel" -> "Удалить канал «${chat.name}» и его публикации?"
                        else -> "Удалить чат «${chat.name}» вместе с историей?"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteChat = null
                    viewModel.deleteChat(chat.id)
                }) { Text("Удалить", color = style.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteChat = null }) { Text("Отмена") }
            }
        )
    }
}
