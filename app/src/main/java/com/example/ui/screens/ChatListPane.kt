package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ble.BlePeer
import com.example.data.local.AppSettings
import com.example.data.local.ChatEntity
import com.example.ui.ChatListItemUi
import com.example.ui.GlobalSearchMsgHit
import com.example.ui.GlobalSearchResults
import com.example.ui.components.ChatAvatar
import com.example.ui.components.MessageStatusTick
import com.example.ui.components.UserInitialsAvatar
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.isNickVerified
import com.example.ui.theme.JakartaFontFamily
import com.example.ui.theme.LocalMessengerStyle
import com.example.util.Formatters

@Composable
fun ChatListPane(
    chats: List<ChatListItemUi>,
    globalSearchResults: GlobalSearchResults,
    activeChatId: String?,
    query: String,
    settings: AppSettings,
    netOk: Boolean,
    bleRunning: Boolean,
    blePeersCount: Int,
    lanPeersCount: Int,
    onQueryChange: (String) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenBleNearby: () -> Unit,
    onOpenLanPeers: () -> Unit,
    onSelectChat: (String) -> Unit,
    onJumpFromSearch: (String, Int?) -> Unit,
    onLongPressChat: (ChatEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalMessengerStyle.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(style.panel)
    ) {
        // Top header with burger, search field, and LAN/BLE/net indicators
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier.testTag("menu_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "Меню",
                    tint = style.dim
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(style.field)
                    .padding(horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Поиск",
                    tint = style.dim,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.weight(1f)
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Поиск",
                            color = style.dim,
                            fontSize = 14.5.sp
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = style.text,
                            fontSize = 14.5.sp,
                            fontFamily = JakartaFontFamily
                        ),
                        cursorBrush = SolidColor(style.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_search_input")
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Очистить",
                        tint = style.dim,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onQueryChange("") }
                    )
                }
            }

            if (lanPeersCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x284FAE4E))
                        .clickable(onClick = onOpenLanPeers)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Hub,
                        contentDescription = "LAN рядом",
                        tint = Color(0xFF4FAE4E),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = lanPeersCount.toString(),
                        color = Color(0xFF4FAE4E),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (settings.bleMode) {
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (bleRunning) style.accent.copy(alpha = 0.16f)
                            else style.danger.copy(alpha = 0.16f)
                        )
                        .clickable(onClick = onOpenBleNearby)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bluetooth,
                        contentDescription = "Bluetooth рядом",
                        tint = if (bleRunning) style.accent else style.danger,
                        modifier = Modifier.size(15.dp)
                    )
                    if (blePeersCount > 0) {
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = blePeersCount.toString(),
                            color = if (bleRunning) style.accent else style.danger,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (settings.netMode) {
                Spacer(modifier = Modifier.width(6.dp))
                val statusColor = if (netOk) Color(0xFF4FAE4E) else style.danger
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
            }
        }

        if (settings.netMode && !netOk) {
            Surface(
                color = style.danger.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Соединение с сервером (${settings.serverAddr})…",
                    color = style.danger,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }

        val isSearching = query.trim().isNotEmpty()
        if (isSearching) {
            if (globalSearchResults.isEmpty) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Text(
                        text = "Ничего не найдено по запросу «${query.trim()}»",
                        color = style.dim,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 6.dp)
                ) {
                    if (globalSearchResults.chats.isNotEmpty()) {
                        item(key = "hdr_chats") {
                            SearchSectionTitle("Чаты и пользователи")
                        }
                        items(globalSearchResults.chats, key = { "gs_chat_${it.id}" }) { chat ->
                            SearchChatRow(
                                chat = chat,
                                settings = settings,
                                onClick = { onSelectChat(chat.id) }
                            )
                        }
                    }
                    if (globalSearchResults.groups.isNotEmpty()) {
                        item(key = "hdr_groups") {
                            SearchSectionTitle("Публичные группы")
                        }
                        items(globalSearchResults.groups, key = { "gs_grp_${it.id}" }) { chat ->
                            SearchChatRow(
                                chat = chat,
                                settings = settings,
                                onClick = { onSelectChat(chat.id) }
                            )
                        }
                    }
                    if (globalSearchResults.channels.isNotEmpty()) {
                        item(key = "hdr_channels") {
                            SearchSectionTitle("Каналы")
                        }
                        items(globalSearchResults.channels, key = { "gs_ch_${it.id}" }) { chat ->
                            SearchChatRow(
                                chat = chat,
                                settings = settings,
                                onClick = { onSelectChat(chat.id) }
                            )
                        }
                    }
                    if (globalSearchResults.messages.isNotEmpty()) {
                        item(key = "hdr_msgs") {
                            SearchSectionTitle("Сообщения")
                        }
                        items(
                            items = globalSearchResults.messages,
                            key = { "gs_msg_${it.chatId}_${it.msgId}" }
                        ) { hit ->
                            SearchMsgRow(
                                hit = hit,
                                onClick = { onJumpFromSearch(hit.chatId, hit.msgId) }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        } else if (chats.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Text(
                    text = "Чатов пока нет.\nОткройте меню ☰ → «Новый чат».",
                    color = style.dim,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 6.dp)
            ) {
                items(
                    items = chats,
                    key = { it.chat.id }
                ) { item ->
                    ChatRowItem(
                        item = item,
                        verifiedNicks = settings.verifiedNicks,
                        isActive = item.chat.id == activeChatId,
                        onClick = { onSelectChat(item.chat.id) },
                        onLongPress = { onLongPressChat(item.chat) }
                    )
                }
                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun SearchSectionTitle(title: String) {
    val style = LocalMessengerStyle.current
    Text(
        text = title.uppercase(),
        color = style.dim,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun SearchChatRow(
    chat: ChatEntity,
    settings: AppSettings,
    onClick: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val peerNick = chat.peerUsername.ifBlank { chat.name }
    val verified = chat.kind in listOf("chat", "secret") &&
        isNickVerified(settings.verifiedNicks, peerNick)
    val subText = chat.description.ifBlank {
        Formatters.formatChatStatus(chat, settings).first
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        ChatAvatar(chat = chat, size = 42.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.name,
                    color = style.text,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (verified) {
                    Spacer(modifier = Modifier.width(4.dp))
                    VerifiedBadge(size = 14.dp)
                }
            }
            if (subText.isNotBlank()) {
                Text(
                    text = subText,
                    color = style.dim,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SearchMsgRow(
    hit: GlobalSearchMsgHit,
    onClick: () -> Unit
) {
    val style = LocalMessengerStyle.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = hit.chatName,
                color = style.link,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (hit.time.isNotBlank()) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = hit.time,
                    color = style.dim,
                    fontSize = 12.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = hit.text,
            color = style.text.copy(alpha = 0.9f),
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRowItem(
    item: ChatListItemUi,
    verifiedNicks: Set<String>,
    isActive: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val chat = item.chat
    val last = item.lastMessage
    val isGroupOrChannel = chat.kind in listOf("group", "channel")
    val isSecret = chat.kind == "secret"
    val isVerified = chat.kind in listOf("chat", "secret") &&
        isNickVerified(verifiedNicks, chat.peerUsername.ifBlank { chat.name })

    val bgColor = if (isActive) style.activeChatBg else Color.Transparent
    val titleColor = if (isActive) Color.White else style.text
    val subColor = if (isActive) Color.White.copy(alpha = 0.85f) else style.dim

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            )
            .padding(
                horizontal = 9.dp,
                vertical = if (style.compactMode) 5.dp else 7.dp
            )
            .testTag("chat_item_${chat.id}")
    ) {
        ChatAvatar(
            chat = chat,
            size = if (style.compactMode) 46.dp else 54.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSecret) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Секретный чат",
                            tint = if (isActive) Color.White else Color(0xFF4FAE4E),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = chat.name,
                        color = if (isSecret && !isActive) Color(0xFF4FAE4E) else titleColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isVerified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        VerifiedBadge(size = 14.dp)
                    }
                    if (chat.muted) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.NotificationsOff,
                            contentDescription = "Уведомления выключены",
                            tint = subColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (last != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (last.kind == "out" && chat.kind !in listOf("saved", "channel")) {
                            MessageStatusTick(
                                status = last.status,
                                tint = if (isActive) Color.White.copy(alpha = 0.85f) else style.tick,
                                dangerTint = style.danger
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text(
                            text = Formatters.formatListTime(last),
                            color = subColor,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val previewAnnotated = buildAnnotatedString {
                    if (chat.draft.isNotBlank() && !isActive) {
                        withStyle(
                            SpanStyle(
                                color = if (isActive) Color.White else style.danger,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append("Черновик: ")
                        }
                        append(chat.draft.replace(Regex("\\s+"), " ").trim())
                    } else if (last != null) {
                        val prefix = when {
                            last.kind == "sys" -> ""
                            isGroupOrChannel && last.kind == "out" -> "Вы: "
                            isGroupOrChannel && last.sender.isNotBlank() -> "${last.sender}: "
                            else -> ""
                        }
                        if (prefix.isNotEmpty()) {
                            withStyle(SpanStyle(color = titleColor)) {
                                append(prefix)
                            }
                        }
                        append(Formatters.previewText(last))
                    } else if (isSecret) {
                        append("Секретный чат создан")
                    } else if (chat.kind == "channel") {
                        append("Канал создан")
                    } else {
                        append("Нет сообщений")
                    }
                }

                Text(
                    text = previewAnnotated,
                    color = subColor,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (chat.unread > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    val badgeBg = when {
                        isActive -> Color.White
                        chat.muted -> style.badgeMuted
                        else -> style.accent
                    }
                    val badgeTextColor = if (isActive) style.activeChatBg else Color.White
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .background(badgeBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = chat.unread.toString(),
                            color = badgeTextColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else if (chat.pinned) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "Закреплён",
                        tint = subColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MessengerDrawerContent(
    settings: AppSettings,
    netOk: Boolean,
    bleRunning: Boolean,
    blePeers: List<BlePeer>,
    lanPeersCount: Int,
    onMyProfile: () -> Unit,
    onNewChat: () -> Unit,
    onNewSecret: () -> Unit,
    onNewGroup: () -> Unit,
    onNewChannel: () -> Unit,
    onContacts: () -> Unit,
    onSaved: () -> Unit,
    onToggleNet: () -> Unit,
    onToggleBle: () -> Unit,
    onBleNearby: () -> Unit,
    onLanPeers: () -> Unit,
    onToggleTheme: () -> Unit,
    onLockNow: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
    onLogout: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val isSelfVerified = isNickVerified(settings.verifiedNicks, settings.username)
    val channelSummary = buildList {
        if (settings.netMode) {
            add(if (netOk) "Сеть: ${settings.serverAddr}" else "Сеть: соединение…")
        }
        if (lanPeersCount > 0) {
            add("LAN: $lanPeersCount")
        }
        if (settings.bleMode) {
            add(if (bleRunning) "BLE (${blePeers.size})" else "BLE: запуск…")
        }
        if (!settings.netMode && !settings.bleMode && lanPeersCount == 0) {
            add("Локальный режим")
        }
    }.joinToString(" · ")

    ModalDrawerSheet(
        drawerContainerColor = style.panelElevated,
        drawerContentColor = style.text,
        modifier = Modifier
            .width(305.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onMyProfile)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                UserInitialsAvatar(
                    displayName = settings.displayName,
                    avIndex = 5,
                    size = 48.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = settings.displayName,
                            color = style.text,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSelfVerified) {
                            Spacer(modifier = Modifier.width(5.dp))
                            VerifiedBadge(size = 16.dp)
                        }
                    }
                    if (settings.username.isNotBlank()) {
                        Text(
                            text = "@${settings.username}",
                            color = style.link,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = channelSummary,
                        color = style.dim,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider(color = style.line)
            Spacer(modifier = Modifier.height(6.dp))

            val itemColors = NavigationDrawerItemDefaults.colors(
                unselectedContainerColor = Color.Transparent,
                unselectedIconColor = style.dim,
                unselectedTextColor = style.text
            )

            NavigationDrawerItem(
                label = { Text("Мой профиль") },
                selected = false,
                onClick = onMyProfile,
                icon = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_my_profile")
            )
            NavigationDrawerItem(
                label = { Text("Новый чат") },
                selected = false,
                onClick = onNewChat,
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_new_chat")
            )
            NavigationDrawerItem(
                label = { Text("Новый секретный чат") },
                selected = false,
                onClick = onNewSecret,
                icon = {
                    Icon(
                        Icons.Filled.EnhancedEncryption,
                        contentDescription = null,
                        tint = Color(0xFF4FAE4E)
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_new_secret")
            )
            NavigationDrawerItem(
                label = { Text("Создать группу") },
                selected = false,
                onClick = onNewGroup,
                icon = { Icon(Icons.Filled.GroupAdd, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_new_group")
            )
            NavigationDrawerItem(
                label = { Text("Создать канал") },
                selected = false,
                onClick = onNewChannel,
                icon = { Icon(Icons.Filled.Campaign, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_new_channel")
            )
            NavigationDrawerItem(
                label = { Text("Контакты") },
                selected = false,
                onClick = onContacts,
                icon = { Icon(Icons.Filled.Person, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_contacts")
            )
            NavigationDrawerItem(
                label = { Text("Избранное") },
                selected = false,
                onClick = onSaved,
                icon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_saved")
            )

            HorizontalDivider(color = style.line, modifier = Modifier.padding(vertical = 4.dp))

            NavigationDrawerItem(
                label = {
                    Text(if (settings.netMode) "Сеть: включена" else "Сеть: выключена")
                },
                selected = false,
                onClick = onToggleNet,
                icon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_toggle_net")
            )
            NavigationDrawerItem(
                label = {
                    Text(if (settings.bleMode) "Bluetooth: включён" else "Bluetooth: выключен")
                },
                selected = false,
                onClick = onToggleBle,
                icon = { Icon(Icons.Filled.Bluetooth, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_toggle_ble")
            )
            NavigationDrawerItem(
                label = {
                    val suffix = if (blePeers.isNotEmpty()) " (${blePeers.size})" else ""
                    Text("Рядом (Bluetooth)$suffix")
                },
                selected = false,
                onClick = onBleNearby,
                icon = { Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_ble_nearby")
            )
            NavigationDrawerItem(
                label = {
                    val suffix = if (lanPeersCount > 0) " ($lanPeersCount)" else ""
                    Text("Локальная сеть (LAN)$suffix")
                },
                selected = false,
                onClick = onLanPeers,
                icon = { Icon(Icons.Filled.Hub, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_lan_peers")
            )

            HorizontalDivider(color = style.line, modifier = Modifier.padding(vertical = 4.dp))

            NavigationDrawerItem(
                label = {
                    Text(if (settings.userTheme == "dark") "Дневной режим" else "Ночной режим")
                },
                selected = false,
                onClick = onToggleTheme,
                icon = {
                    Icon(
                        if (settings.userTheme == "dark") Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = null
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_toggle_theme")
            )
            if (settings.passcode.isNotBlank()) {
                NavigationDrawerItem(
                    label = { Text("Заблокировать экран") },
                    selected = false,
                    onClick = onLockNow,
                    icon = { Icon(Icons.Filled.LockReset, contentDescription = null) },
                    colors = itemColors,
                    modifier = Modifier.testTag("drawer_lock_now")
                )
            }
            NavigationDrawerItem(
                label = { Text("Настройки") },
                selected = false,
                onClick = onSettings,
                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_settings")
            )
            NavigationDrawerItem(
                label = { Text("Возможности") },
                selected = false,
                onClick = onAbout,
                icon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_about")
            )
            HorizontalDivider(color = style.line, modifier = Modifier.padding(vertical = 4.dp))
            NavigationDrawerItem(
                label = { Text("Выйти из аккаунта", color = style.danger) },
                selected = false,
                onClick = onLogout,
                icon = {
                    Icon(
                        Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = style.danger
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("drawer_logout")
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
