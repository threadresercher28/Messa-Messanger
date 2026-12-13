package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.SecretCrypto
import com.example.data.MessengerRepository
import com.example.data.ble.BlePeer
import com.example.data.ble.BleTransport
import com.example.data.call.CallState
import com.example.data.call.HttpCallManager
import com.example.data.lan.LanPeer
import com.example.data.lan.LanPeerTransport
import com.example.data.local.AppSettings
import com.example.data.local.ChatEntity
import com.example.data.local.MediaStorage
import com.example.data.local.MessageEntity
import com.example.data.local.MessengerDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.network.MessengerNetworkClient
import com.example.util.Formatters
import com.example.util.NotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ChatListItemUi(
    val chat: ChatEntity,
    val lastMessage: MessageEntity?,
    val searchBlob: String
)

data class GlobalSearchMsgHit(
    val chatId: String,
    val msgId: Int,
    val chatName: String,
    val time: String,
    val text: String
)

data class GlobalSearchResults(
    val chats: List<ChatEntity> = emptyList(),
    val groups: List<ChatEntity> = emptyList(),
    val channels: List<ChatEntity> = emptyList(),
    val messages: List<GlobalSearchMsgHit> = emptyList()
) {
    val isEmpty: Boolean
        get() = chats.isEmpty() && groups.isEmpty() && channels.isEmpty() && messages.isEmpty()
}

data class MessengerUiState(
    val settings: AppSettings = AppSettings(),
    val appLocked: Boolean = false,
    val authBusy: Boolean = false,
    val authError: String? = null,
    val allChats: List<ChatListItemUi> = emptyList(),
    val filteredChats: List<ChatListItemUi> = emptyList(),
    val globalSearchResults: GlobalSearchResults = GlobalSearchResults(),
    val activeChatId: String? = null,
    val activeChat: ChatEntity? = null,
    val activeMessages: List<MessageEntity> = emptyList(),
    val pinnedMessage: MessageEntity? = null,
    val unreadSepAfterId: Int? = null,
    val sidebarQuery: String = "",
    val inChatSearchOpen: Boolean = false,
    val inChatSearchQuery: String = "",
    val searchMatchIds: List<Int> = emptyList(),
    val searchMatchIndex: Int = -1,
    val replyToMsg: MessageEntity? = null,
    val editingMsg: MessageEntity? = null,
    val composerText: String = "",
    val netOk: Boolean = true,
    val blePeers: List<BlePeer> = emptyList(),
    val bleRunning: Boolean = false,
    val lanPeers: List<LanPeer> = emptyList(),
    val callState: CallState = CallState(),
    val micMuted: Boolean = false,
    val callClockTick: Long = 0L,
    val totalUnreadBadge: Int = 0,
    val showSettings: Boolean = false,
    val settingsInitialTab: Int = 0,
    val showMyProfile: Boolean = false,
    val peerProfileChat: ChatEntity? = null,
    val groupManageChat: ChatEntity? = null,
    val showContacts: Boolean = false,
    val showAbout: Boolean = false,
    val showNewChatDialog: Boolean = false,
    val showNewSecretDialog: Boolean = false,
    val showNewGroupDialog: Boolean = false,
    val showNewChannelDialog: Boolean = false,
    val showBleNearbyDialog: Boolean = false,
    val showLanPeersDialog: Boolean = false,
    val showChannelRequiredDialog: Boolean = false,
    val showUsernamePromptFor: String? = null, // "net" | "ble"
    val pendingForwardMsgId: Int? = null,
    val imageViewerPath: String? = null,
    val jumpToMsgEvent: Pair<Int, Long>? = null,
    val ttlClockTick: Long = 0L
)

sealed interface UiEffect {
    data class ShowMessage(val text: String) : UiEffect
    data class OpenExternalFile(val path: String, val mime: String?) : UiEffect
    data class RequestSaveFileAs(val sourcePath: String, val suggestedName: String) : UiEffect
    data object RequestBlePermissions : UiEffect
    data class RequestAudioPermission(val acceptIncoming: Boolean) : UiEffect
}

class MessengerViewModel(application: Application) : AndroidViewModel(application) {

    private val db = MessengerDatabase.getInstance(application)
    val mediaStorage = MediaStorage(application)
    private val network = MessengerNetworkClient()
    val bleTransport = BleTransport(application)
    val lanTransport = LanPeerTransport(application)
    val callManager = HttpCallManager(network, lanTransport)
    private val settingsStore = SettingsDataStore(application)
    private val notificationHelper = NotificationHelper(application)
    private val repository = MessengerRepository(
        db = db,
        dao = db.messengerDao(),
        network = network,
        bleTransport = bleTransport,
        lanTransport = lanTransport,
        mediaStorage = mediaStorage
    )

    private val _appLocked = MutableStateFlow(false)
    private var initialLockChecked = false
    private val _authBusy = MutableStateFlow(false)
    private val _authError = MutableStateFlow<String?>(null)
    @Volatile
    private var sessionPassword: String = ""
    @Volatile
    private var authRetryAtMs: Long = 0L
    @Volatile
    private var pendingOutgoingCallChatId: String? = null
    private val verifiedInFlight = ConcurrentHashMap.newKeySet<String>()
    private val verifiedAttemptAt = ConcurrentHashMap<String, Long>()

    private val _activeChatId = MutableStateFlow<String?>(null)
    private val _unreadSepAfterId = MutableStateFlow<Int?>(null)
    private val _sidebarQuery = MutableStateFlow("")
    private val _inChatSearchOpen = MutableStateFlow(false)
    private val _inChatSearchQuery = MutableStateFlow("")
    private val _searchMatchIndex = MutableStateFlow(-1)
    private val _replyToId = MutableStateFlow<Int?>(null)
    private val _editingId = MutableStateFlow<Int?>(null)
    private val _composerText = MutableStateFlow("")
    private val _netOk = MutableStateFlow(true)
    private val _ttlClockTick = MutableStateFlow(0L)
    private val _callClockTick = MutableStateFlow(0L)

    private val _showSettings = MutableStateFlow(false)
    private val _settingsInitialTab = MutableStateFlow(0)
    private val _showMyProfile = MutableStateFlow(false)
    private val _peerProfileChatId = MutableStateFlow<String?>(null)
    private val _groupManageChatId = MutableStateFlow<String?>(null)
    private val _showContacts = MutableStateFlow(false)
    private val _showAbout = MutableStateFlow(false)
    private val _showNewChat = MutableStateFlow(false)
    private val _showNewSecret = MutableStateFlow(false)
    private val _showNewGroup = MutableStateFlow(false)
    private val _showNewChannel = MutableStateFlow(false)
    private val _showBleNearby = MutableStateFlow(false)
    private val _showLanPeers = MutableStateFlow(false)
    private val _showChannelRequired = MutableStateFlow(false)
    private val _showUsernamePromptFor = MutableStateFlow<String?>(null)
    private val _pendingForwardMsgId = MutableStateFlow<Int?>(null)
    private val _imageViewerPath = MutableStateFlow<String?>(null)
    private val _jumpToMsgEvent = MutableStateFlow<Pair<Int, Long>?>(null)

    private val _effects = MutableSharedFlow<UiEffect>(extraBufferCapacity = 16)
    val effects = _effects.asSharedFlow()

    private var draftJob: Job? = null
    private var isAppForeground = true

    private data class CoreSlice(
        val settings: AppSettings,
        val chats: List<ChatEntity>,
        val allMessages: List<MessageEntity>,
        val activeChatId: String?,
        val sidebarQuery: String
    )

    private data class ChatUiSlice(
        val inChatSearchOpen: Boolean,
        val inChatSearchQuery: String,
        val searchMatchIndex: Int,
        val replyToId: Int?,
        val editingId: Int?,
        val composerText: String,
        val netOk: Boolean,
        val unreadSepAfterId: Int?
    )

    private data class ModalSlice(
        val showSettings: Boolean,
        val settingsTab: Int,
        val showMyProfile: Boolean,
        val peerProfileChatId: String?,
        val groupManageChatId: String?,
        val showContacts: Boolean,
        val showAbout: Boolean,
        val showNewChat: Boolean,
        val showNewSecret: Boolean,
        val showNewGroup: Boolean,
        val showNewChannel: Boolean,
        val showBleNearby: Boolean,
        val showLanPeers: Boolean,
        val showChannelRequired: Boolean,
        val showUsernamePromptFor: String?,
        val pendingForwardMsgId: Int?,
        val imageViewerPath: String?,
        val jumpToMsgEvent: Pair<Int, Long>?,
        val appLocked: Boolean,
        val ttlClockTick: Long
    )

    private data class CommsSlice(
        val blePeers: List<BlePeer>,
        val bleRunning: Boolean,
        val lanPeers: List<LanPeer>,
        val callState: CallState,
        val micMuted: Boolean,
        val callClockTick: Long,
        val authBusy: Boolean,
        val authError: String?
    )

    private val coreFlow = combine(
        settingsStore.settingsFlow,
        repository.chatsFlow,
        repository.allMessagesFlow,
        _activeChatId,
        _sidebarQuery
    ) { settings, chats, allMessages, activeId, query ->
        CoreSlice(settings, chats, allMessages, activeId, query)
    }

    private val searchSliceFlow = combine(
        _inChatSearchOpen,
        _inChatSearchQuery,
        _searchMatchIndex,
        _replyToId,
        _editingId
    ) { searchOpen, searchQuery, matchIdx, replyId, editId ->
        ChatUiSlice(searchOpen, searchQuery, matchIdx, replyId, editId, "", true, null)
    }

    private val chatUiFlow = combine(
        searchSliceFlow,
        _composerText,
        _netOk,
        _unreadSepAfterId
    ) { slice, text, netOk, unreadSep ->
        slice.copy(composerText = text, netOk = netOk, unreadSepAfterId = unreadSep)
    }

    private val modalPart1 = combine(
        _showSettings,
        _settingsInitialTab,
        _showMyProfile,
        _peerProfileChatId,
        _groupManageChatId
    ) { settings, tab, myProf, peerId, groupId ->
        ModalSlice(
            showSettings = settings,
            settingsTab = tab,
            showMyProfile = myProf,
            peerProfileChatId = peerId,
            groupManageChatId = groupId,
            showContacts = false,
            showAbout = false,
            showNewChat = false,
            showNewSecret = false,
            showNewGroup = false,
            showNewChannel = false,
            showBleNearby = false,
            showLanPeers = false,
            showChannelRequired = false,
            showUsernamePromptFor = null,
            pendingForwardMsgId = null,
            imageViewerPath = null,
            jumpToMsgEvent = null,
            appLocked = false,
            ttlClockTick = 0L
        )
    }

    private val modalPart2 = combine(
        _showContacts,
        _showAbout,
        _showNewChat,
        _showNewSecret,
        _showNewGroup
    ) { contacts, about, newChat, newSecret, newGroup ->
        listOf(contacts, about, newChat, newSecret, newGroup)
    }

    private val modalPart3 = combine(
        _showBleNearby,
        _showLanPeers,
        _showNewChannel,
        _showChannelRequired,
        _showUsernamePromptFor
    ) { bleNearby, lanPeers, newChannel, channelReq, usernameFor ->
        listOf(bleNearby, lanPeers, newChannel, channelReq) to usernameFor
    }

    private val modalPart4 = combine(
        _pendingForwardMsgId,
        _imageViewerPath,
        _jumpToMsgEvent,
        _appLocked,
        _ttlClockTick
    ) { fwdId, imgPath, jump, locked, tick ->
        listOf<Any?>(fwdId, imgPath, jump, locked, tick)
    }

    private val commsPart1 = combine(
        bleTransport.peers,
        bleTransport.running,
        lanTransport.peers,
        callManager.callState,
        callManager.micMuted
    ) { blePeers, bleRun, lanPeers, callState, micMuted ->
        CommsSlice(blePeers, bleRun, lanPeers, callState, micMuted, 0L, false, null)
    }

    private val commsFlow = combine(
        commsPart1,
        _callClockTick,
        _authBusy,
        _authError
    ) { slice, callTick, authBusy, authError ->
        slice.copy(callClockTick = callTick, authBusy = authBusy, authError = authError)
    }

    private val modalFlow = combine(
        modalPart1,
        modalPart2,
        modalPart3,
        modalPart4
    ) { m1, m2, m3, m4 ->
        val rawJump = m4[2] as? Pair<*, *>
        val jumpEvent = (rawJump?.first as? Int)?.let { id ->
            (rawJump.second as? Long)?.let { ts -> id to ts }
        }
        m1.copy(
            showContacts = m2[0],
            showAbout = m2[1],
            showNewChat = m2[2],
            showNewSecret = m2[3],
            showNewGroup = m2[4],
            showBleNearby = m3.first[0],
            showLanPeers = m3.first[1],
            showNewChannel = m3.first[2],
            showChannelRequired = m3.first[3],
            showUsernamePromptFor = m3.second,
            pendingForwardMsgId = m4[0] as Int?,
            imageViewerPath = m4[1] as String?,
            jumpToMsgEvent = jumpEvent,
            appLocked = m4[3] as Boolean,
            ttlClockTick = m4[4] as Long
        )
    }

    val uiState: StateFlow<MessengerUiState> = combine(
        coreFlow,
        chatUiFlow,
        modalFlow,
        commsFlow
    ) { core, chatUi, modals, comms ->
        val msgsByChat = core.allMessages.groupBy { it.chatId }
        val listItems = core.chats.map { chat ->
            val chatMsgs = msgsByChat[chat.id].orEmpty()
            val last = chatMsgs.lastOrNull()
            val blob = (chat.name + " " + chat.peerUsername + " " + chat.description + " " +
                chatMsgs.takeLast(200).joinToString(" ") { it.text }).take(4000)
            ChatListItemUi(chat = chat, lastMessage = last, searchBlob = blob)
        }
        val q = core.sidebarQuery.trim()
        val filtered = if (q.isEmpty()) listItems else {
            listItems.filter { it.searchBlob.contains(q, ignoreCase = true) }
        }

        val globalSearch = if (q.isEmpty()) {
            GlobalSearchResults()
        } else {
            val chatHits = mutableListOf<ChatEntity>()
            val groupHits = mutableListOf<ChatEntity>()
            val channelHits = mutableListOf<ChatEntity>()
            val msgHits = mutableListOf<GlobalSearchMsgHit>()
            for (item in listItems) {
                val c = item.chat
                val hay = "${c.name} ${c.peerUsername} ${c.description}"
                if (hay.contains(q, ignoreCase = true)) {
                    when {
                        c.kind == "channel" -> channelHits.add(c)
                        c.kind == "group" || c.isPublic -> groupHits.add(c)
                        else -> chatHits.add(c)
                    }
                }
                if (msgHits.size < 25) {
                    val chatMsgs = msgsByChat[c.id].orEmpty()
                    for (m in chatMsgs.asReversed()) {
                        if (m.kind == "sys") continue
                        if (m.text.contains(q, ignoreCase = true)) {
                            msgHits.add(
                                GlobalSearchMsgHit(
                                    chatId = c.id,
                                    msgId = m.id,
                                    chatName = c.name,
                                    time = m.time,
                                    text = m.text.replace(Regex("\\s+"), " ").trim().take(100)
                                )
                            )
                            if (msgHits.size >= 25) break
                        }
                    }
                }
            }
            GlobalSearchResults(
                chats = chatHits,
                groups = groupHits,
                channels = channelHits,
                messages = msgHits
            )
        }

        val activeChat = core.chats.find { it.id == core.activeChatId }
        val activeMessages = if (core.activeChatId != null) msgsByChat[core.activeChatId].orEmpty() else emptyList()
        val pinnedMsg = activeChat?.pinnedMsgId?.let { pid -> activeMessages.find { it.id == pid } }
        val replyMsg = chatUi.replyToId?.let { rid -> activeMessages.find { it.id == rid } }
        val editingMsg = chatUi.editingId?.let { eid -> activeMessages.find { it.id == eid } }

        val inChatQ = chatUi.inChatSearchQuery.trim()
        val matchIds = if (chatUi.inChatSearchOpen && inChatQ.isNotEmpty()) {
            activeMessages.filter {
                it.kind != "sys" && (
                    it.text.contains(inChatQ, ignoreCase = true) ||
                        (it.fileName?.contains(inChatQ, ignoreCase = true) == true)
                    )
            }.map { it.id }.reversed()
        } else {
            emptyList()
        }
        val matchIdx = if (matchIds.isEmpty()) -1 else chatUi.searchMatchIndex.coerceIn(0, matchIds.lastIndex)
        val totalUnread = core.chats.filter { !it.muted }.sumOf { it.unread }

        val peerProfileChat = modals.peerProfileChatId?.let { pid -> core.chats.find { it.id == pid } }
        val groupManageChat = modals.groupManageChatId?.let { gid -> core.chats.find { it.id == gid } }

        MessengerUiState(
            settings = core.settings,
            appLocked = modals.appLocked,
            authBusy = comms.authBusy,
            authError = comms.authError,
            allChats = listItems,
            filteredChats = filtered,
            globalSearchResults = globalSearch,
            activeChatId = core.activeChatId,
            activeChat = activeChat,
            activeMessages = activeMessages,
            pinnedMessage = pinnedMsg,
            unreadSepAfterId = chatUi.unreadSepAfterId,
            sidebarQuery = core.sidebarQuery,
            inChatSearchOpen = chatUi.inChatSearchOpen,
            inChatSearchQuery = chatUi.inChatSearchQuery,
            searchMatchIds = matchIds,
            searchMatchIndex = matchIdx,
            replyToMsg = replyMsg,
            editingMsg = editingMsg,
            composerText = chatUi.composerText,
            netOk = chatUi.netOk,
            blePeers = comms.blePeers,
            bleRunning = comms.bleRunning,
            lanPeers = comms.lanPeers,
            callState = comms.callState,
            micMuted = comms.micMuted,
            callClockTick = comms.callClockTick,
            totalUnreadBadge = totalUnread,
            showSettings = modals.showSettings,
            settingsInitialTab = modals.settingsTab,
            showMyProfile = modals.showMyProfile,
            peerProfileChat = peerProfileChat,
            groupManageChat = groupManageChat,
            showContacts = modals.showContacts,
            showAbout = modals.showAbout,
            showNewChatDialog = modals.showNewChat,
            showNewSecretDialog = modals.showNewSecret,
            showNewGroupDialog = modals.showNewGroup,
            showNewChannelDialog = modals.showNewChannel,
            showBleNearbyDialog = modals.showBleNearby,
            showLanPeersDialog = modals.showLanPeers,
            showChannelRequiredDialog = modals.showChannelRequired,
            showUsernamePromptFor = modals.showUsernamePromptFor,
            pendingForwardMsgId = modals.pendingForwardMsgId,
            imageViewerPath = modals.imageViewerPath,
            jumpToMsgEvent = modals.jumpToMsgEvent,
            ttlClockTick = modals.ttlClockTick
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MessengerUiState()
    )

    init {
        callManager.bindSettingsProvider { uiState.value.settings }
        viewModelScope.launch {
            repository.initialize()
        }
        startNetworkAndTtlLoops()
        observeBleAndLanIncoming()
        ensureVerified("admin")
    }

    private fun startNetworkAndTtlLoops() {
        var currentSettings = AppSettings()
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { s ->
                currentSettings = s
                if (!initialLockChecked) {
                    initialLockChecked = true
                    if (s.passcode.isNotBlank() && s.accountAuthenticated) {
                        _appLocked.value = true
                    }
                }
                if (!s.netMode) {
                    _netOk.value = true
                }
                bleTransport.setUserName(s.networkId)
                if (s.bleMode && s.accountAuthenticated && !bleTransport.running.value) {
                    bleTransport.start(s.networkId)
                } else if ((!s.bleMode || !s.accountAuthenticated) && bleTransport.running.value) {
                    bleTransport.stop()
                }
                if (s.accountRegistered && s.accountAuthenticated && s.networkId !in listOf("", "Я")) {
                    lanTransport.start(s.networkId)
                    ensureVerified(s.username)
                } else {
                    lanTransport.stop()
                }
            }
        }

        // Check verification badges for known chat peers as chats load
        viewModelScope.launch {
            repository.chatsFlow.collect { chats ->
                for (c in chats) {
                    if (c.kind in listOf("chat", "secret")) {
                        ensureVerified(c.peerUsername.ifBlank { c.name })
                    }
                }
            }
        }

        // Network polling loop
        viewModelScope.launch {
            while (isActive) {
                val interval = currentSettings.pollInterval.coerceIn(500, 60000).toLong()
                if (currentSettings.netMode &&
                    currentSettings.accountAuthenticated &&
                    currentSettings.networkId !in listOf("", "Я")
                ) {
                    if (currentSettings.token.isBlank() &&
                        sessionPassword.isNotBlank() &&
                        System.currentTimeMillis() >= authRetryAtMs
                    ) {
                        serverLogin(currentSettings, sessionPassword)
                    }
                    val active = _activeChatId.value
                    val res = repository.pollUpdates(currentSettings, active)
                    if (res.unauthorized) {
                        sessionPassword = ""
                        settingsStore.logoutAccount()
                        _netOk.value = false
                        _authError.value = "Сессия истекла. Войдите в аккаунт снова."
                    } else {
                        _netOk.value = res.netOk
                        for (sig in res.callSignals) {
                            handleCallSignal(sig, currentSettings)
                        }
                        for ((fromNick, pcmB64) in res.callAudio) {
                            handleCallAudioChunk(fromNick, pcmB64)
                        }
                        for ((chat, msg) in res.newIncoming) {
                            ensureVerified(msg.sender.ifBlank { chat.peerUsername.ifBlank { chat.name } })
                        }
                        notifyIncoming(res.newIncoming, currentSettings, active)
                    }
                }
                delay(interval)
            }
        }

        // Secret chat TTL + Call duration clock loop (1s)
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                repository.tickExpiredMessages()
                val active = uiState.value.activeChat
                if (active?.kind == "secret" && uiState.value.activeMessages.any { it.expiresAt > 0L }) {
                    _ttlClockTick.value = System.currentTimeMillis()
                }
                val cs = callManager.callState.value
                if (cs.active && cs.mode == "connected") {
                    _callClockTick.value = System.currentTimeMillis()
                }
            }
        }

        // Verification refresh loop: cached for 30s, requested once every 30s
        viewModelScope.launch {
            while (isActive) {
                delay(MessengerNetworkClient.VERIFICATION_CACHE_TTL_MS)
                val s = currentSettings
                val snapshot = uiState.value
                val nicksToCheck = buildSet {
                    add("admin")
                    val myNick = s.username.trim().removePrefix("@").lowercase()
                    if (myNick.isNotBlank()) add(myNick)
                    for (item in snapshot.allChats) {
                        val c = item.chat
                        if (c.kind in listOf("chat", "secret")) {
                            val peer = c.peerUsername.ifBlank { c.name }.trim().removePrefix("@").lowercase()
                            if (peer.isNotBlank()) add(peer)
                        }
                    }
                    for (msg in snapshot.activeMessages.takeLast(50)) {
                        val sender = msg.sender.trim().removePrefix("@").lowercase()
                        if (sender.isNotBlank()) add(sender)
                    }
                    for (peer in snapshot.lanPeers) {
                        val n = peer.nick.trim().removePrefix("@").lowercase()
                        if (n.isNotBlank()) add(n)
                    }
                }
                for (nick in nicksToCheck) {
                    ensureVerified(nick, forceRefresh = true)
                }
            }
        }
    }

    private fun observeBleAndLanIncoming() {
        viewModelScope.launch {
            bleTransport.incomingMessages.collect { jsonText ->
                val settings = uiState.value.settings
                val active = _activeChatId.value
                val pair = repository.ingestBleJson(jsonText, settings, active)
                if (pair != null) {
                    ensureVerified(pair.second.sender.ifBlank { pair.first.peerUsername.ifBlank { pair.first.name } })
                    notifyIncoming(listOf(pair), settings, active)
                }
            }
        }
        viewModelScope.launch {
            bleTransport.errors.collect { err ->
                _effects.emit(UiEffect.ShowMessage(err))
            }
        }
        viewModelScope.launch {
            lanTransport.incomingPackets.collect { incoming ->
                val pkt = incoming.packet
                val settings = uiState.value.settings
                val to = pkt.optString("to", "").trim().removePrefix("@")
                if (to.isNotBlank() && settings.networkId.isNotBlank() &&
                    !to.equals(settings.networkId, ignoreCase = true)
                ) {
                    return@collect
                }
                when (pkt.optString("kind", "")) {
                    "call_signal" -> handleCallSignal(pkt, settings)
                    "call_audio" -> handleCallAudioChunk(
                        pkt.optString("from", ""),
                        pkt.optString("pcm", "")
                    )
                    else -> {
                        val active = _activeChatId.value
                        val pair = repository.ingestLanJson(pkt, incoming.ip, settings, active)
                        if (pair != null) {
                            ensureVerified(pair.second.sender.ifBlank { pair.first.peerUsername.ifBlank { pair.first.name } })
                            notifyIncoming(listOf(pair), settings, active)
                        }
                    }
                }
            }
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun registerAccount(nickRaw: String, firstNameRaw: String, lastNameRaw: String, password: String) {
        val (valid, cleanOrErr) = SecretCrypto.validateNick(nickRaw)
        if (!valid) {
            _authError.value = cleanOrErr
            return
        }
        val first = firstNameRaw.trim()
        val last = lastNameRaw.trim()
        if (first.isEmpty()) {
            _authError.value = "Укажите имя."
            return
        }
        if (password.length < 4) {
            _authError.value = "Пароль должен быть не короче 4 символов."
            return
        }
        if (_authBusy.value) return

        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            try {
                val settings = uiState.value.settings
                val res = network.registerAccount(settings.serverAddr, cleanOrErr, password)
                val token = res.data?.optString("token", "").orEmpty()
                if (res.code != 200 || token.isBlank()) {
                    _authError.value = when (res.code) {
                        0 -> "Нет связи с сервером."
                        401 -> "Этот ник уже занят."
                        else -> res.data?.optString("error", "")?.takeIf { it.isNotBlank() }
                            ?: "Ошибка регистрации."
                    }
                    return@launch
                }
                val finalNick = res.data?.optString("nick", "")?.takeIf { it.isNotBlank() } ?: cleanOrErr
                val pwdHash = SecretCrypto.hashPassword(password)
                sessionPassword = password
                settingsStore.saveAuthSuccess(
                    username = finalNick,
                    firstName = first,
                    lastName = last,
                    passwordHash = pwdHash,
                    token = token,
                    authenticated = true
                )
                ensureVerified("admin")
                ensureVerified(finalNick)
            } finally {
                _authBusy.value = false
            }
        }
    }

    fun loginAccount(password: String) {
        val settings = uiState.value.settings
        if (!SecretCrypto.verifyPassword(password, settings.passwordHash)) {
            _authError.value = "Неверный пароль."
            return
        }
        viewModelScope.launch {
            _authError.value = null
            sessionPassword = password
            if (settings.passcode.isNotBlank()) {
                _appLocked.value = true
            }
            settingsStore.setAuthenticated(authenticated = true)
            serverLogin(settings, password)
        }
    }

    private suspend fun serverLogin(settings: AppSettings, password: String) {
        if (_authBusy.value || password.isEmpty()) return
        _authBusy.value = true
        authRetryAtMs = System.currentTimeMillis() + 15_000L
        try {
            val res = network.loginAccount(settings.serverAddr, settings.username, password)
            if (sessionPassword.isEmpty()) return
            val token = res.data?.optString("token", "").orEmpty()
            if (res.code == 200 && token.isNotBlank()) {
                val pwdHash = settings.passwordHash.ifBlank { SecretCrypto.hashPassword(password) }
                settingsStore.saveAuthSuccess(
                    username = settings.username,
                    passwordHash = pwdHash,
                    token = token,
                    authenticated = true
                )
                ensureVerified("admin")
                ensureVerified(settings.username)
            } else if (res.code in listOf(400, 401, 409)) {
                val text = if (res.code == 400) {
                    res.data?.optString("error", "")?.takeIf { it.isNotBlank() }
                        ?: "Сервер отклонил вход: пароль не совпадает или ник занят."
                } else {
                    "Сервер отклонил вход: пароль не совпадает или ник занят."
                }
                sessionPassword = ""
                settingsStore.logoutAccount()
                _authError.value = text
            }
        } finally {
            _authBusy.value = false
        }
    }

    fun logoutAccount() {
        viewModelScope.launch {
            val s = uiState.value.settings
            if (callManager.callState.value.active) {
                callManager.hangupOrReject(s)
            }
            sessionPassword = ""
            lanTransport.stop()
            _authError.value = null
            settingsStore.logoutAccount()
        }
    }

    fun ensureVerified(nick: String, forceRefresh: Boolean = false) {
        val clean = nick.trim().removePrefix("@").lowercase()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val lastAttempt = verifiedAttemptAt[clean]
            if (lastAttempt != null && (now - lastAttempt) < MessengerNetworkClient.VERIFICATION_CACHE_TTL_MS) {
                return
            }
        }
        if (!verifiedInFlight.add(clean)) return
        viewModelScope.launch {
            try {
                verifiedAttemptAt[clean] = System.currentTimeMillis()
                val res = network.checkVerification(clean, forceRefresh = forceRefresh)
                if (res != null) {
                    val wasVerified = clean in uiState.value.settings.verifiedNicks
                    if (wasVerified != res) {
                        settingsStore.setVerifiedNick(clean, res)
                    }
                }
            } finally {
                verifiedInFlight.remove(clean)
            }
        }
    }

    private fun handleCallSignal(pkt: JSONObject, settings: AppSettings) {
        val action = pkt.optString("action", "")
        val sender = pkt.optString("from", "").trim().removePrefix("@")
        val callId = pkt.optString("call_id", "")
        if (sender.isBlank() || sender.equals(settings.networkId, ignoreCase = true)) return

        when (action) {
            "invite" -> if (!callManager.callState.value.active) {
                viewModelScope.launch {
                    val chat = repository.createOrFindChat(sender)
                    ensureVerified(sender)
                    callManager.handleIncomingInvite(sender, chat.id, callId)
                }
            }
            "accept" -> callManager.handleRemoteAccept(sender, callId)
            "hangup", "reject" -> callManager.handleRemoteEnd(callId)
        }
    }

    private fun handleCallAudioChunk(fromNick: String, b64Pcm: String) {
        val cs = callManager.callState.value
        if (cs.active && cs.mode == "connected") {
            if (fromNick.isBlank() || fromNick.equals(cs.peer, ignoreCase = true)) {
                callManager.playAudioBase64(b64Pcm)
            }
        }
    }

    fun startCall(chatId: String? = null) {
        val state = uiState.value
        val targetChat = if (chatId != null) {
            state.allChats.find { it.chat.id == chatId }?.chat
        } else {
            state.activeChat
        }
        if (targetChat == null || targetChat.kind !in listOf("chat", "secret")) {
            viewModelScope.launch {
                _effects.emit(UiEffect.ShowMessage("Выберите личный или секретный чат для звонка."))
            }
            return
        }
        if (callManager.callState.value.active) return
        pendingOutgoingCallChatId = targetChat.id
        viewModelScope.launch {
            _effects.emit(UiEffect.RequestAudioPermission(acceptIncoming = false))
        }
    }

    fun acceptCall() {
        val cs = callManager.callState.value
        if (!cs.active || cs.mode != "incoming") return
        viewModelScope.launch {
            _effects.emit(UiEffect.RequestAudioPermission(acceptIncoming = true))
        }
    }

    fun onRecordAudioPermissionResult(granted: Boolean, acceptIncoming: Boolean) {
        val settings = uiState.value.settings
        if (!granted) {
            viewModelScope.launch {
                _effects.emit(UiEffect.ShowMessage("Нет доступа к микрофону — звук с вашего микрофона передаваться не будет."))
            }
        }
        if (acceptIncoming) {
            callManager.acceptIncoming(settings)
        } else {
            val cid = pendingOutgoingCallChatId ?: _activeChatId.value
            pendingOutgoingCallChatId = null
            val targetChat = uiState.value.allChats.find { it.chat.id == cid }?.chat ?: return
            val peer = targetChat.peerUsername.ifBlank { targetChat.name }.trim().removePrefix("@")
            val callId = UUID.randomUUID().toString().replace("-", "").take(12)
            callManager.startOutgoing(peer, targetChat.id, callId, settings)
        }
    }

    fun hangupCall() {
        callManager.hangupOrReject(uiState.value.settings)
    }

    fun toggleMic() {
        val muted = callManager.toggleMuted()
        viewModelScope.launch {
            _effects.emit(UiEffect.ShowMessage(if (muted) "Микрофон выключен" else "Микрофон включён"))
        }
    }

    private fun notifyIncoming(
        pairs: List<Pair<ChatEntity, MessageEntity>>,
        settings: AppSettings,
        activeChatId: String?
    ) {
        for ((chat, msg) in pairs) {
            val shouldNotify = settings.notifyOn &&
                !chat.muted &&
                (chat.id != activeChatId || !isAppForeground)
            if (shouldNotify) {
                val body = if (chat.kind == "secret") {
                    "Новое сообщение в секретном чате"
                } else {
                    val senderPrefix = if (msg.sender.isNotBlank()) "${msg.sender}: " else ""
                    senderPrefix + Formatters.previewText(msg)
                }
                notificationHelper.showIncomingMessageNotification(
                    chatId = chat.id,
                    chatName = chat.name,
                    body = body,
                    showPreview = settings.notifyPreview,
                    playSound = settings.notifySound
                )
            }
        }
    }

    fun setAppForeground(foreground: Boolean) {
        isAppForeground = foreground
    }

    fun lockNow() {
        if (uiState.value.settings.passcode.isNotBlank()) {
            _appLocked.value = true
        }
    }

    fun tryUnlock(code: String): Boolean {
        val ok = code == uiState.value.settings.passcode
        if (ok) _appLocked.value = false
        return ok
    }

    fun onSidebarQueryChange(query: String) {
        _sidebarQuery.value = query
        if (query.trim().isNotEmpty()) {
            viewModelScope.launch {
                repository.ensurePublicPresets()
            }
        }
    }

    fun jumpFromSearch(chatId: String, msgId: Int? = null) {
        viewModelScope.launch {
            openChat(chatId)
            if (msgId != null) {
                delay(120L)
                _jumpToMsgEvent.value = msgId to System.currentTimeMillis()
            }
        }
    }

    fun openChat(chatId: String) {
        viewModelScope.launch {
            flushDraftNow()
            if (_activeChatId.value == chatId) return@launch
            val sepId = repository.markChatOpened(chatId)
            val chat = db.messengerDao().getChatById(chatId)
            _unreadSepAfterId.value = sepId
            _activeChatId.value = chatId
            _replyToId.value = null
            _editingId.value = null
            _inChatSearchOpen.value = false
            _inChatSearchQuery.value = ""
            _searchMatchIndex.value = -1
            _composerText.value = if (uiState.value.settings.saveDrafts) chat?.draft.orEmpty() else ""
            if (chat != null && chat.kind in listOf("chat", "secret")) {
                ensureVerified(chat.peerUsername.ifBlank { chat.name })
            }
        }
    }

    fun openSavedChat() {
        viewModelScope.launch {
            repository.ensureSavedChat()
            openChat(MessengerRepository.SAVED_ID)
        }
    }

    fun closeChat() {
        viewModelScope.launch {
            flushDraftNow()
            _activeChatId.value = null
            _replyToId.value = null
            _editingId.value = null
            _inChatSearchOpen.value = false
            _inChatSearchQuery.value = ""
            _composerText.value = ""
        }
    }

    fun onComposerTextChange(text: String) {
        _composerText.value = text
        val cid = _activeChatId.value ?: return
        if (!uiState.value.settings.saveDrafts || _editingId.value != null) return
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(500)
            repository.saveDraft(cid, text)
        }
    }

    private suspend fun flushDraftNow() {
        draftJob?.cancel()
        draftJob = null
        val cid = _activeChatId.value ?: return
        if (uiState.value.settings.saveDrafts && _editingId.value == null) {
            repository.saveDraft(cid, _composerText.value)
        }
    }

    private fun canSendTo(chat: ChatEntity, settings: AppSettings): Boolean {
        if (chat.kind in listOf("saved", "channel")) return true
        if (chat.name in settings.blockedUsers) {
            viewModelScope.launch {
                _effects.emit(UiEffect.ShowMessage("Сначала разблокируйте «${chat.name}» в его профиле."))
            }
            return false
        }
        val hasLan = lanTransport.getPeerEndpoint(chat.name) != null || chat.lanIp.isNotBlank()
        if (!settings.netMode && !settings.bleMode && !hasLan) {
            if (chat.kind == "group" && chat.memberList().filter { it != settings.networkId }.isEmpty()) {
                return true
            }
            _showChannelRequired.value = true
            return false
        }
        if (!settings.netMode && !hasLan && chat.kind in listOf("chat", "secret") &&
            bleTransport.findAddressFor(chat.name) == null
        ) {
            viewModelScope.launch {
                _effects.emit(
                    UiEffect.ShowMessage("«${chat.name}» сейчас не виден по Bluetooth рядом.")
                )
            }
        }
        return true
    }

    fun sendMessage() {
        val state = uiState.value
        val cid = state.activeChatId ?: return
        val chat = state.activeChat ?: return
        val text = _composerText.value
        if (text.isBlank()) return
        if (!canSendTo(chat, state.settings)) return

        viewModelScope.launch {
            draftJob?.cancel()
            val editId = _editingId.value
            if (editId != null) {
                _editingId.value = null
                _composerText.value = if (state.settings.saveDrafts) chat.draft else ""
                repository.editMessage(cid, editId, text)
                return@launch
            }

            val replyId = _replyToId.value
            _replyToId.value = null
            _composerText.value = ""
            val msg = repository.sendTextMessage(cid, text, replyId, state.settings)
            if (msg != null && chat.kind !in listOf("saved", "channel") && state.settings.netMode) {
                _netOk.value = msg.status != "error"
            }
        }
    }

    fun attachUris(uris: List<Uri>) {
        val state = uiState.value
        val cid = state.activeChatId ?: return
        val chat = state.activeChat ?: return
        if (uris.isEmpty()) return
        if (chat.kind == "group" && !chat.allowMedia) {
            val me = state.settings.networkId
            val isOwner = chat.owner.ifBlank { me } == me
            val isAdmin = me in chat.adminList()
            if (!isOwner && !isAdmin) {
                viewModelScope.launch {
                    _effects.emit(
                        UiEffect.ShowMessage("В этой группе отправка файлов разрешена только администраторам.")
                    )
                }
                return
            }
        }
        if (!canSendTo(chat, state.settings)) return

        viewModelScope.launch {
            val saved = uris.mapNotNull { mediaStorage.importFromUri(it) }
            if (saved.isEmpty()) {
                _effects.emit(UiEffect.ShowMessage("Не удалось прочитать выбранные файлы"))
                return@launch
            }
            val replyId = _replyToId.value
            _replyToId.value = null
            val ok = repository.sendAttachments(cid, saved, replyId, state.settings)
            if (chat.kind !in listOf("saved", "channel") && state.settings.netMode) {
                _netOk.value = ok
            }
        }
    }

    fun startReply(msgId: Int) {
        val msg = uiState.value.activeMessages.find { it.id == msgId } ?: return
        if (msg.kind == "sys") return
        _replyToId.value = msgId
        if (_editingId.value != null) {
            _editingId.value = null
            _composerText.value = uiState.value.activeChat?.draft.orEmpty()
        }
    }

    fun startEdit(msg: MessageEntity) {
        if (msg.kind != "out" || msg.text.isBlank() || msg.forwarded) return
        _editingId.value = msg.id
        _replyToId.value = null
        _composerText.value = msg.text
    }

    fun editLastMessage() {
        val lastEditable = uiState.value.activeMessages.lastOrNull {
            it.kind == "out" && it.text.isNotBlank() && !it.forwarded
        } ?: return
        startEdit(lastEditable)
    }

    fun cancelReplyOrEdit() {
        val wasEdit = _editingId.value != null
        _replyToId.value = null
        _editingId.value = null
        if (wasEdit) {
            _composerText.value = if (uiState.value.settings.saveDrafts) {
                uiState.value.activeChat?.draft.orEmpty()
            } else ""
        }
    }

    fun toggleReaction(msgId: Int, emoji: String) {
        val cid = _activeChatId.value ?: return
        viewModelScope.launch { repository.toggleReaction(cid, msgId, emoji) }
    }

    fun togglePinnedMessage(msgId: Int?) {
        val state = uiState.value
        val cid = state.activeChatId ?: return
        viewModelScope.launch {
            val err = repository.togglePinnedMessage(cid, msgId, state.settings.networkId)
            if (err != null) _effects.emit(UiEffect.ShowMessage(err))
        }
    }

    fun deleteMessage(msgId: Int) {
        val cid = _activeChatId.value ?: return
        viewModelScope.launch {
            if (_replyToId.value == msgId) _replyToId.value = null
            if (_editingId.value == msgId) {
                _editingId.value = null
                _composerText.value = uiState.value.activeChat?.draft.orEmpty()
            }
            repository.deleteMessage(cid, msgId)
        }
    }

    fun retryMessage(msgId: Int) {
        val state = uiState.value
        val cid = state.activeChatId ?: return
        val chat = state.activeChat ?: return
        if (!canSendTo(chat, state.settings)) return
        viewModelScope.launch {
            val ok = repository.retryMessage(cid, msgId, state.settings)
            _netOk.value = ok
        }
    }

    fun setSecretTtl(ttlSeconds: Int) {
        val state = uiState.value
        val cid = state.activeChatId ?: return
        viewModelScope.launch {
            repository.setSecretTtlAndNotify(cid, ttlSeconds, state.settings)
        }
    }

    fun getSecretFingerprint(chat: ChatEntity): String {
        val sk = repository.secretKeyBytes(chat, uiState.value.settings)
        return SecretCrypto.keyFingerprintEmojis(sk)
    }

    fun openForwardPicker(msgId: Int) {
        val chat = uiState.value.activeChat
        if (chat?.kind == "secret") {
            viewModelScope.launch {
                _effects.emit(UiEffect.ShowMessage("Пересылка сообщений из секретного чата запрещена."))
            }
            return
        }
        _pendingForwardMsgId.value = msgId
    }

    fun dismissForwardPicker() {
        _pendingForwardMsgId.value = null
    }

    fun forwardMessageTo(targetChatId: String) {
        val state = uiState.value
        val srcCid = state.activeChatId ?: return
        val msgId = _pendingForwardMsgId.value ?: return
        val targetChat = state.allChats.find { it.chat.id == targetChatId }?.chat ?: return
        _pendingForwardMsgId.value = null

        if (!canSendTo(targetChat, state.settings)) return
        viewModelScope.launch {
            val ok = repository.forwardMessage(srcCid, msgId, targetChatId, state.settings)
            if (targetChat.kind !in listOf("saved", "channel") && state.settings.netMode) {
                _netOk.value = ok
            }
            openChat(targetChatId)
        }
    }

    fun openFile(msg: MessageEntity) {
        val path = msg.filePath
        if (path.isNullOrBlank()) {
            viewModelScope.launch { _effects.emit(UiEffect.ShowMessage("Файл не найден")) }
            return
        }
        if (msg.fileMime?.startsWith("image/") == true) {
            _imageViewerPath.value = path
        } else {
            viewModelScope.launch { _effects.emit(UiEffect.OpenExternalFile(path, msg.fileMime)) }
        }
    }

    fun closeImageViewer() {
        _imageViewerPath.value = null
    }

    fun requestSaveFileAs(msg: MessageEntity) {
        val path = msg.filePath ?: return
        val name = msg.fileName ?: "file"
        viewModelScope.launch { _effects.emit(UiEffect.RequestSaveFileAs(path, name)) }
    }

    fun saveFileCopyToUri(sourcePath: String, destUri: Uri) {
        viewModelScope.launch {
            val ok = mediaStorage.copyToUri(sourcePath, destUri)
            _effects.emit(UiEffect.ShowMessage(if (ok) "Файл сохранён" else "Не удалось сохранить файл"))
        }
    }

    fun createOrOpenChat(name: String) {
        val (valid, cleanOrErr) = SecretCrypto.validateNick(name)
        if (!valid) {
            viewModelScope.launch { _effects.emit(UiEffect.ShowMessage(cleanOrErr)) }
            return
        }
        viewModelScope.launch {
            val chat = repository.createOrFindChat(cleanOrErr)
            ensureVerified(cleanOrErr)
            openChat(chat.id)
        }
    }

    fun createOrOpenSecretChat(name: String) {
        val (valid, cleanOrErr) = SecretCrypto.validateNick(name)
        if (!valid) {
            viewModelScope.launch { _effects.emit(UiEffect.ShowMessage(cleanOrErr)) }
            return
        }
        viewModelScope.launch {
            val chat = repository.createOrFindSecretChat(cleanOrErr, uiState.value.settings)
            ensureVerified(cleanOrErr)
            openChat(chat.id)
        }
    }

    fun createContactOnly(name: String) {
        val (valid, cleanOrErr) = SecretCrypto.validateNick(name)
        if (!valid) {
            viewModelScope.launch { _effects.emit(UiEffect.ShowMessage(cleanOrErr)) }
            return
        }
        viewModelScope.launch {
            val existing = db.messengerDao().findChatByName(cleanOrErr, "chat")
            if (existing != null) {
                _effects.emit(UiEffect.ShowMessage("Такой контакт уже есть."))
                return@launch
            }
            repository.createOrFindChat(cleanOrErr)
            ensureVerified(cleanOrErr)
        }
    }

    fun createOrOpenGroup(name: String, membersRaw: String) {
        val trimmed = name.trim()
        val myId = uiState.value.settings.networkId
        val members = membersRaw.split(",")
            .map { it.trim().removePrefix("@") }
            .filter { it.isNotEmpty() && it != myId }
            .distinct()
        if (trimmed.isEmpty() || members.isEmpty()) {
            viewModelScope.launch {
                _effects.emit(UiEffect.ShowMessage("Укажите название и хотя бы одного участника."))
            }
            return
        }
        viewModelScope.launch {
            val group = repository.createOrFindGroup(trimmed, members, myId, isPublic = true)
            openChat(group.id)
        }
    }

    fun createOrOpenChannel(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val myId = uiState.value.settings.networkId
        viewModelScope.launch {
            val channel = repository.createOrFindChannel(trimmed, myId, isPublic = true)
            openChat(channel.id)
        }
    }

    fun openLanPeerChat(peer: LanPeer) {
        viewModelScope.launch {
            val chat = repository.createOrUpdateLanPeerChat(peer.nick, peer.ip, peer.port)
            ensureVerified(peer.nick)
            openChat(chat.id)
        }
    }

    fun saveGroupSettings(
        chatId: String,
        name: String,
        description: String,
        onlyAdminsEdit: Boolean,
        onlyAdminsPin: Boolean,
        allowMedia: Boolean
    ) {
        viewModelScope.launch {
            repository.saveGroupSettings(
                chatId = chatId,
                name = name,
                description = description,
                onlyAdminsEdit = onlyAdminsEdit,
                onlyAdminsPin = onlyAdminsPin,
                allowMedia = allowMedia,
                myNetworkId = uiState.value.settings.networkId
            )
            _groupManageChatId.value = null
        }
    }

    fun addGroupMember(chatId: String, memberRaw: String) {
        val (valid, cleanOrErr) = SecretCrypto.validateNick(memberRaw)
        if (!valid) {
            viewModelScope.launch { _effects.emit(UiEffect.ShowMessage(cleanOrErr)) }
            return
        }
        viewModelScope.launch {
            val err = repository.addGroupMember(chatId, cleanOrErr, uiState.value.settings.networkId)
            if (err != null) _effects.emit(UiEffect.ShowMessage(err))
        }
    }

    fun toggleGroupAdmin(chatId: String, member: String) {
        viewModelScope.launch { repository.toggleGroupAdmin(chatId, member) }
    }

    fun kickGroupMember(chatId: String, member: String) {
        viewModelScope.launch { repository.kickGroupMember(chatId, member) }
    }

    fun toggleChatPinned(chatId: String) {
        viewModelScope.launch { repository.toggleChatPinned(chatId) }
    }

    fun toggleChatMuted(chatId: String) {
        viewModelScope.launch { repository.toggleChatMuted(chatId) }
    }

    fun setChatUnread(chatId: String, unread: Boolean) {
        viewModelScope.launch { repository.setChatUnread(chatId, unread) }
    }

    fun clearChatHistory(chatId: String) {
        viewModelScope.launch {
            repository.clearChatHistory(chatId)
            if (_activeChatId.value == chatId) {
                _replyToId.value = null
                _editingId.value = null
            }
        }
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch {
            if (_activeChatId.value == chatId) {
                _activeChatId.value = null
                _replyToId.value = null
                _editingId.value = null
                _composerText.value = ""
            }
            if (_peerProfileChatId.value == chatId) _peerProfileChatId.value = null
            if (_groupManageChatId.value == chatId) _groupManageChatId.value = null
            repository.deleteChat(chatId)
        }
    }

    fun toggleBlockedUser(target: String) {
        viewModelScope.launch { settingsStore.toggleBlockedUser(target) }
    }

    fun toggleTheme() {
        viewModelScope.launch { settingsStore.toggleTheme() }
    }

    fun toggleNetMode() {
        val s = uiState.value.settings
        if (!s.netMode && s.networkId in listOf("", "Я")) {
            _showUsernamePromptFor.value = "net"
            return
        }
        viewModelScope.launch {
            _netOk.value = true
            settingsStore.setNetMode(!s.netMode)
        }
    }

    fun toggleBleMode() {
        val s = uiState.value.settings
        if (s.bleMode) {
            viewModelScope.launch { settingsStore.setBleMode(false) }
            return
        }
        if (s.networkId in listOf("", "Я")) {
            _showUsernamePromptFor.value = "ble"
            return
        }
        viewModelScope.launch {
            _effects.emit(UiEffect.RequestBlePermissions)
        }
    }

    fun onBlePermissionsResult(granted: Boolean) {
        if (!granted) {
            viewModelScope.launch {
                _effects.emit(UiEffect.ShowMessage("Для Bluetooth LE нужны разрешения на поиск и подключение."))
            }
            return
        }
        viewModelScope.launch {
            val ok = bleTransport.start(uiState.value.settings.networkId)
            if (ok) settingsStore.setBleMode(true)
        }
    }

    fun confirmUsernameForChannel(username: String) {
        val mode = _showUsernamePromptFor.value
        _showUsernamePromptFor.value = null
        val (valid, cleanOrErr) = SecretCrypto.validateNick(username)
        if (!valid) {
            viewModelScope.launch { _effects.emit(UiEffect.ShowMessage(cleanOrErr)) }
            return
        }
        viewModelScope.launch {
            when (mode) {
                "net" -> {
                    _netOk.value = true
                    settingsStore.setNetMode(enabled = true, username = cleanOrErr)
                }
                "ble" -> {
                    settingsStore.setBleMode(enabled = false, username = cleanOrErr)
                    _effects.emit(UiEffect.RequestBlePermissions)
                }
            }
        }
    }

    fun dismissUsernamePrompt() {
        _showUsernamePromptFor.value = null
    }

    fun saveSettings(newSettings: AppSettings) {
        val prevBle = uiState.value.settings.bleMode
        val cur = uiState.value.settings
        viewModelScope.launch {
            _netOk.value = true
            val wantsBle = newSettings.bleMode
            val lockedSettings = if (cur.accountRegistered) {
                newSettings.copy(username = cur.username)
            } else {
                newSettings
            }
            settingsStore.updateSettings(lockedSettings.copy(bleMode = if (!prevBle && wantsBle) false else wantsBle))
            _showSettings.value = false
            if (!prevBle && wantsBle) {
                if (lockedSettings.networkId in listOf("", "Я")) {
                    _effects.emit(UiEffect.ShowMessage("Для Bluetooth укажите уникальный @username в профиле."))
                } else {
                    _effects.emit(UiEffect.RequestBlePermissions)
                }
            } else if ((lockedSettings.netMode || wantsBle) && lockedSettings.networkId == "Я") {
                _effects.emit(UiEffect.ShowMessage("Для Сети и Bluetooth укажите уникальный @username в профиле."))
            }
        }
    }

    fun exportAllDataToUri(destUri: Uri) {
        viewModelScope.launch {
            val (chats, map) = repository.getExportSnapshot()
            val ok = mediaStorage.exportChatsJson(destUri, chats, map)
            _effects.emit(
                UiEffect.ShowMessage(if (ok) "Данные экспортированы в JSON" else "Не удалось экспортировать данные")
            )
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            _activeChatId.value = null
            _replyToId.value = null
            _editingId.value = null
            _composerText.value = ""
            repository.clearAllData()
            _effects.emit(UiEffect.ShowMessage("Все чаты удалены."))
        }
    }

    fun openInChatSearch() {
        if (_activeChatId.value != null) _inChatSearchOpen.value = true
    }

    fun closeInChatSearch() {
        _inChatSearchOpen.value = false
        _inChatSearchQuery.value = ""
        _searchMatchIndex.value = -1
    }

    fun updateInChatSearchQuery(q: String) {
        _inChatSearchQuery.value = q
        _searchMatchIndex.value = 0
        val matches = uiState.value.searchMatchIds
        if (matches.isNotEmpty()) jumpToMessage(matches.first())
    }

    fun stepInChatSearch(delta: Int) {
        val matches = uiState.value.searchMatchIds
        if (matches.isEmpty()) return
        val next = (uiState.value.searchMatchIndex + delta).coerceIn(0, matches.lastIndex)
        _searchMatchIndex.value = next
        jumpToMessage(matches[next])
    }

    fun jumpToMessage(msgId: Int) {
        _jumpToMsgEvent.value = msgId to System.currentTimeMillis()
    }

    fun clearJumpEvent() {
        _jumpToMsgEvent.value = null
    }

    fun openSettings(tab: Int = 0) {
        _settingsInitialTab.value = tab
        _showSettings.value = true
    }

    fun closeSettings() {
        _showSettings.value = false
    }

    fun openProfileFor(chat: ChatEntity) {
        when (chat.kind) {
            "saved" -> _showMyProfile.value = true
            "group", "channel" -> _groupManageChatId.value = chat.id
            else -> _peerProfileChatId.value = chat.id
        }
    }

    fun setShowMyProfile(show: Boolean) { _showMyProfile.value = show }
    fun closePeerProfile() { _peerProfileChatId.value = null }
    fun closeGroupManage() { _groupManageChatId.value = null }
    fun setShowContacts(show: Boolean) { _showContacts.value = show }
    fun setShowAbout(show: Boolean) { _showAbout.value = show }
    fun setShowNewChat(show: Boolean) { _showNewChat.value = show }
    fun setShowNewSecret(show: Boolean) { _showNewSecret.value = show }
    fun setShowNewGroup(show: Boolean) { _showNewGroup.value = show }
    fun setShowNewChannel(show: Boolean) { _showNewChannel.value = show }
    fun setShowBleNearby(show: Boolean) { _showBleNearby.value = show }
    fun setShowLanPeers(show: Boolean) { _showLanPeers.value = show }
    fun dismissChannelRequired() { _showChannelRequired.value = false }
}
