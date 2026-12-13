package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ble.BleTransport
import com.example.data.local.ChatEntity
import com.example.data.local.MessageEntity
import com.example.ui.MessengerUiState
import com.example.ui.components.ChatAvatar
import com.example.ui.components.MessageBubbleItem
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.WallpaperBackground
import com.example.ui.components.isNickVerified
import com.example.ui.theme.JakartaFontFamily
import com.example.ui.theme.LocalMessengerStyle
import com.example.util.Formatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConversationPane(
    state: MessengerUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onOpenChatInfo: (ChatEntity) -> Unit,
    onOpenChatMenu: (ChatEntity) -> Unit,
    onStartCall: () -> Unit,
    onToggleMic: () -> Unit,
    onSetSecretTtl: (Int) -> Unit,
    onComposerChange: (String) -> Unit,
    onSend: () -> Unit,
    onPickPhotos: () -> Unit,
    onPickFiles: () -> Unit,
    onEditLastMessage: () -> Unit,
    onCancelReplyOrEdit: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchStep: (Int) -> Unit,
    onUnpinMessage: () -> Unit,
    onJumpToMessage: (Int) -> Unit,
    onClearJumpEvent: () -> Unit,
    onMessageLongPressOrTap: (MessageEntity) -> Unit,
    onMessageDoubleTap: (MessageEntity) -> Unit,
    onFileClick: (MessageEntity) -> Unit,
    onReactionClick: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalMessengerStyle.current
    val chat = state.activeChat ?: return
    val messages = state.activeMessages
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var emojiOpen by remember { mutableStateOf(false) }
    var attachMenuOpen by remember { mutableStateOf(false) }
    var ttlMenuOpen by remember { mutableStateOf(false) }
    var flashingMsgId by remember { mutableStateOf<Int?>(null) }
    var initialScrolledChatId by remember { mutableStateOf<String?>(null) }

    val isSecret = chat.kind == "secret"
    val peerNick = chat.peerUsername.ifBlank { chat.name }
    val isPeerVerified = chat.kind in listOf("chat", "secret") &&
        isNickVerified(state.settings.verifiedNicks, peerNick)
    val chatNameHash = remember(chat.name) { BleTransport.nameHashHex(chat.name) }
    val isBleNearby = state.settings.bleMode && state.blePeers.any { it.hashHex == chatNameHash }
    val isLanNearby = chat.kind in listOf("chat", "secret") &&
        state.lanPeers.any { it.nick.equals(peerNick, ignoreCase = true) }

    BackHandler(enabled = showBackButton || emojiOpen || state.inChatSearchOpen || state.replyToMsg != null || state.editingMsg != null) {
        when {
            emojiOpen -> emojiOpen = false
            state.inChatSearchOpen -> onCloseSearch()
            state.replyToMsg != null || state.editingMsg != null -> onCancelReplyOrEdit()
            showBackButton -> onBack()
        }
    }

    val rows = remember(messages, chat.kind, state.unreadSepAfterId) {
        buildMessageRows(messages, chat.kind in listOf("group", "channel"), state.unreadSepAfterId)
    }

    LaunchedEffect(chat.id) {
        emojiOpen = false
        attachMenuOpen = false
        ttlMenuOpen = false
        initialScrolledChatId = null
    }

    // Reliable initial scroll once rows for this chat are loaded
    LaunchedEffect(chat.id, rows.size) {
        if (initialScrolledChatId != chat.id && rows.isNotEmpty()) {
            val unreadIdx = rows.indexOfFirst { it is MsgRow.UnreadSep }
            if (unreadIdx >= 0) {
                listState.scrollToItem(unreadIdx)
            } else {
                listState.scrollToItem(rows.lastIndex)
            }
            initialScrolledChatId = chat.id
        }
    }

    val lastMsgId = messages.lastOrNull()?.id
    LaunchedEffect(lastMsgId) {
        if (lastMsgId != null && rows.isNotEmpty() && initialScrolledChatId == chat.id) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (lastVisible >= rows.lastIndex - 3) {
                listState.animateScrollToItem(rows.lastIndex)
            }
        }
    }

    LaunchedEffect(state.jumpToMsgEvent, chat.id, rows.size) {
        val evt = state.jumpToMsgEvent ?: return@LaunchedEffect
        val targetId = evt.first
        val idx = rows.indexOfFirst { it is MsgRow.Bubble && it.msg.id == targetId }
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
            flashingMsgId = targetId
            onClearJumpEvent()
            delay(1500)
            if (flashingMsgId == targetId) flashingMsgId = null
        } else if (initialScrolledChatId == chat.id) {
            onClearJumpEvent()
        }
    }

    val currentRowsLastIndex by rememberUpdatedState(rows.lastIndex)
    val showScrollDownBtn by remember {
        derivedStateOf {
            val lastIdx = currentRowsLastIndex
            if (lastIdx < 0) false
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible < lastIdx - 2
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        // Top Header
        Surface(
            color = style.panel,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .height(58.dp)
                        .padding(horizontal = 6.dp)
                ) {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Назад",
                                tint = style.dim
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenChatInfo(chat) }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        ChatAvatar(chat = chat, size = 40.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isSecret) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "Секретный чат",
                                        tint = Color(0xFF4FAE4E),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = chat.name,
                                    color = if (isSecret) Color(0xFF4FAE4E) else style.text,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isPeerVerified) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    VerifiedBadge(size = 15.dp)
                                }
                                if (chat.muted) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsOff,
                                        contentDescription = "Уведомления выключены",
                                        tint = style.dim,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            val (rawStatus, isOnline) = Formatters.formatChatStatus(
                                chat = chat,
                                settings = state.settings,
                                isBleNearby = isBleNearby,
                                isLanNearby = isLanNearby
                            )
                            val statusText = if (isSecret) {
                                val ttlPart = if (chat.ttl > 0) " · ⏱${Formatters.formatTtl(chat.ttl)}" else ""
                                val base = if (rawStatus.isNotBlank()) "🔒 E2E · $rawStatus" else "🔒 сквозное шифрование"
                                base + ttlPart
                            } else {
                                rawStatus
                            }
                            if (statusText.isNotBlank()) {
                                Text(
                                    text = statusText,
                                    color = when {
                                        isSecret -> Color(0xFF4FAE4E)
                                        isOnline -> style.link
                                        else -> style.dim
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (isSecret) {
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (chat.ttl > 0) Color(0x284FAE4E) else style.field
                                    )
                                    .clickable { ttlMenuOpen = true }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("secret_ttl_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = "Таймер самоуничтожения",
                                    tint = if (chat.ttl > 0) Color(0xFF4FAE4E) else style.dim,
                                    modifier = Modifier.size(16.dp)
                                )
                                if (chat.ttl > 0) {
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = Formatters.formatTtl(chat.ttl),
                                        color = Color(0xFF4FAE4E),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = ttlMenuOpen,
                                onDismissRequest = { ttlMenuOpen = false }
                            ) {
                                listOf(
                                    0 to "Выключить таймер",
                                    5 to "5 секунд",
                                    15 to "15 секунд",
                                    60 to "1 минута",
                                    3600 to "1 час"
                                ).forEach { (sec, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (chat.ttl == sec) "✓ $label" else label,
                                                fontWeight = if (chat.ttl == sec) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            ttlMenuOpen = false
                                            onSetSecretTtl(sec)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (chat.kind in listOf("chat", "secret")) {
                        IconButton(
                            onClick = onStartCall,
                            modifier = Modifier.testTag("call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = "Позвонить",
                                tint = style.accent
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleMic,
                        modifier = Modifier.testTag("mic_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (state.micMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = if (state.micMuted) "Включить микрофон" else "Выключить микрофон",
                            tint = if (state.micMuted) style.danger else style.dim
                        )
                    }

                    IconButton(
                        onClick = { if (state.inChatSearchOpen) onCloseSearch() else onOpenSearch() },
                        modifier = Modifier.testTag("in_chat_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Поиск по сообщениям",
                            tint = style.dim
                        )
                    }
                    IconButton(
                        onClick = { onOpenChatMenu(chat) },
                        modifier = Modifier.testTag("chat_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Ещё",
                            tint = style.dim
                        )
                    }
                }
                HorizontalDivider(color = style.line)
            }
        }

        // In-Chat Search Bar
        AnimatedVisibility(visible = state.inChatSearchOpen) {
            Surface(color = style.panel, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(style.field)
                                .padding(horizontal = 14.dp)
                        ) {
                            if (state.inChatSearchQuery.isEmpty()) {
                                Text("Поиск по сообщениям", color = style.dim, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = state.inChatSearchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = style.text,
                                    fontSize = 14.sp,
                                    fontFamily = JakartaFontFamily
                                ),
                                cursorBrush = SolidColor(style.accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        val countLabel = when {
                            state.searchMatchIds.isNotEmpty() ->
                                "${state.searchMatchIndex + 1} из ${state.searchMatchIds.size}"
                            state.inChatSearchQuery.isNotBlank() -> "нет"
                            else -> ""
                        }
                        if (countLabel.isNotEmpty()) {
                            Text(
                                text = countLabel,
                                color = style.dim,
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                        IconButton(onClick = { onSearchStep(1) }) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Раньше", tint = style.dim)
                        }
                        IconButton(onClick = { onSearchStep(-1) }) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Позже", tint = style.dim)
                        }
                        IconButton(onClick = onCloseSearch) {
                            Icon(Icons.Filled.Close, contentDescription = "Закрыть", tint = style.dim)
                        }
                    }
                    HorizontalDivider(color = style.line)
                }
            }
        }

        // Pinned Message Bar
        AnimatedVisibility(visible = state.pinnedMessage != null) {
            state.pinnedMessage?.let { pm ->
                Surface(color = style.panel, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToMessage(pm.id) }
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(34.dp)
                                    .background(style.accent, RoundedCornerShape(1.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Закреплённое сообщение",
                                    color = style.link,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp
                                )
                                Text(
                                    text = Formatters.previewText(pm),
                                    color = style.text,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = onUnpinMessage) {
                                Icon(Icons.Filled.Close, contentDescription = "Открепить", tint = style.dim)
                            }
                        }
                        HorizontalDivider(color = style.line)
                    }
                }
            }
        }

        // Messages Wallpaper Area
        WallpaperBackground(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (rows.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Surface(
                        color = Color(0x52000000),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = when (chat.kind) {
                                "saved" -> "Избранное\nПересылайте сюда сообщения,\nхраните файлы и заметки."
                                "channel" -> "Канал «${chat.name}»\nОпубликуйте первый пост 📢"
                                "secret" -> "Секретный чат с ${chat.name}\n• Сквозное E2E-шифрование (DH)\n• Запрет пересылки сообщений\n• Таймер самоуничтожения"
                                else -> "Здесь пока ничего нет…\nОтправьте сообщение 👋"
                            },
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = rows,
                        key = { _, row -> row.key }
                    ) { _, row ->
                        when (row) {
                            is MsgRow.DateSep -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Surface(
                                        color = if (style.isDark) Color(0x52000000) else Color(0x33000000),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = Formatters.formatDateSeparator(row.isoDate),
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            is MsgRow.UnreadSep -> {
                                Surface(
                                    color = style.panel,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Непрочитанные сообщения",
                                        color = style.dim,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                            }

                            is MsgRow.Bubble -> {
                                val m = row.msg
                                MessageBubbleItem(
                                    chat = chat,
                                    msg = m,
                                    hasTail = row.hasTail,
                                    showSender = row.showSender,
                                    hasTopGap = row.hasTopGap,
                                    isFlashing = flashingMsgId == m.id,
                                    ttlClockTick = state.ttlClockTick,
                                    verifiedNicks = state.settings.verifiedNicks,
                                    onTap = { if (m.kind != "sys") onMessageLongPressOrTap(m) },
                                    onDoubleTap = { if (m.kind != "sys") onMessageDoubleTap(m) },
                                    onLongPress = { if (m.kind != "sys") onMessageLongPressOrTap(m) },
                                    onReplyClick = onJumpToMessage,
                                    onFileClick = onFileClick,
                                    onReactionClick = { emoji -> onReactionClick(m.id, emoji) }
                                )
                            }
                        }
                    }
                }
            }

            if (showScrollDownBtn) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            if (rows.isNotEmpty()) listState.animateScrollToItem(rows.lastIndex)
                        }
                    },
                    shape = CircleShape,
                    containerColor = style.panel,
                    contentColor = style.dim,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Вниз")
                }
            }
        }

        // Composer Area
        Surface(
            color = style.panel,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            ) {
                HorizontalDivider(color = style.line)

                val barMsg = state.editingMsg ?: state.replyToMsg
                AnimatedVisibility(visible = barMsg != null) {
                    barMsg?.let { bm ->
                        val isEdit = state.editingMsg != null
                        val title = if (isEdit) "Редактирование" else {
                            val author = if (bm.kind == "out") "Вы" else bm.sender.ifBlank { chat.name }
                            "В ответ $author"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToMessage(bm.id) }
                                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (isEdit) Icons.Filled.Edit else Icons.AutoMirrored.Filled.Reply,
                                contentDescription = null,
                                tint = style.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(32.dp)
                                    .background(style.accent, RoundedCornerShape(1.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    color = style.link,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp
                                )
                                Text(
                                    text = Formatters.previewText(bm),
                                    color = style.text,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onCancelReplyOrEdit,
                                modifier = Modifier.testTag("cancel_reply_edit_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Отмена", tint = style.dim)
                            }
                        }
                    }
                }

                // Input Row
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Box {
                        IconButton(
                            onClick = { attachMenuOpen = true },
                            modifier = Modifier.testTag("attach_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AttachFile,
                                contentDescription = "Прикрепить файл",
                                tint = style.dim
                            )
                        }
                        DropdownMenu(
                            expanded = attachMenuOpen,
                            onDismissRequest = { attachMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Фото из галереи") },
                                leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null) },
                                onClick = {
                                    attachMenuOpen = false
                                    onPickPhotos()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Документ или файл") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null) },
                                onClick = {
                                    attachMenuOpen = false
                                    onPickFiles()
                                }
                            )
                        }
                    }

                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp, max = 140.dp)
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        if (state.composerText.isEmpty()) {
                            Text(
                                text = when (chat.kind) {
                                    "secret" -> "Секретное сообщение..."
                                    "channel" -> "Написать пост в канал..."
                                    else -> "Написать сообщение..."
                                },
                                color = style.dim,
                                fontSize = 15.sp
                            )
                        }
                        BasicTextField(
                            value = state.composerText,
                            onValueChange = onComposerChange,
                            textStyle = TextStyle(
                                color = style.text,
                                fontSize = 15.sp,
                                fontFamily = JakartaFontFamily,
                                lineHeight = 20.sp
                            ),
                            cursorBrush = SolidColor(style.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_input")
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                        val sendByEnter = state.settings.sendOnEnter
                                        if (sendByEnter && !event.isShiftPressed && !event.isCtrlPressed) {
                                            onSend()
                                            return@onPreviewKeyEvent true
                                        }
                                        if (!sendByEnter && (event.isCtrlPressed || event.isMetaPressed)) {
                                            onSend()
                                            return@onPreviewKeyEvent true
                                        }
                                    } else if (event.type == KeyEventType.KeyDown &&
                                        event.key == Key.DirectionUp &&
                                        state.composerText.isEmpty()
                                    ) {
                                        onEditLastMessage()
                                        return@onPreviewKeyEvent true
                                    }
                                    false
                                }
                        )
                    }

                    IconButton(
                        onClick = { emojiOpen = !emojiOpen },
                        modifier = Modifier.testTag("emoji_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SentimentSatisfiedAlt,
                            contentDescription = "Эмодзи",
                            tint = if (emojiOpen) style.accent else style.dim
                        )
                    }

                    IconButton(
                        onClick = onSend,
                        modifier = Modifier.testTag("send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Отправить",
                            tint = if (isSecret) Color(0xFF4FAE4E) else style.accent
                        )
                    }
                }

                // Emoji Picker Grid
                AnimatedVisibility(visible = emojiOpen) {
                    Surface(
                        color = style.panelElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 44.dp),
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(Formatters.EMOJIS) { emoji ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onComposerChange(state.composerText + emoji) }
                                ) {
                                    Text(text = emoji, fontSize = 23.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface MsgRow {
    val key: String

    data class DateSep(val isoDate: String) : MsgRow {
        override val key: String = "date_$isoDate"
    }

    data object UnreadSep : MsgRow {
        override val key: String = "unread_sep"
    }

    data class Bubble(
        val msg: MessageEntity,
        val hasTail: Boolean,
        val showSender: Boolean,
        val hasTopGap: Boolean
    ) : MsgRow {
        override val key: String = "msg_${msg.chatId}_${msg.id}"
    }
}

private fun buildMessageRows(
    messages: List<MessageEntity>,
    isGroup: Boolean,
    unreadSepAfterId: Int?
): List<MsgRow> {
    if (messages.isEmpty()) return emptyList()
    val rows = mutableListOf<MsgRow>()
    var lastDate: String? = null
    var sepId = unreadSepAfterId

    fun sameRun(a: MessageEntity?, b: MessageEntity?): Boolean {
        return a != null && b != null &&
            a.kind != "sys" && b.kind != "sys" &&
            a.kind == b.kind &&
            a.date == b.date &&
            a.sender == b.sender
    }

    for (i in messages.indices) {
        val m = messages[i]
        if (m.date != lastDate) {
            lastDate = m.date
            rows += MsgRow.DateSep(m.date)
        }
        if (sepId != null && m.id > sepId && m.kind == "in") {
            rows += MsgRow.UnreadSep
            sepId = null
        }
        val prev = if (i > 0) messages[i - 1] else null
        val next = if (i + 1 < messages.size) messages[i + 1] else null
        val isSys = m.kind == "sys"
        val firstInRun = !sameRun(prev, m)
        val lastInRun = !sameRun(m, next)
        rows += MsgRow.Bubble(
            msg = m,
            hasTail = !isSys && lastInRun,
            showSender = !isSys && isGroup && firstInRun,
            hasTopGap = firstInRun && prev != null
        )
    }
    return rows
}
