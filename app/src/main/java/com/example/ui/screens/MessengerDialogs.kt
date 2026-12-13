package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.ble.BlePeer
import com.example.data.ble.BleTransport
import com.example.data.call.CallState
import com.example.data.lan.LanPeer
import com.example.data.local.AppSettings
import com.example.data.local.ChatEntity
import com.example.ui.ChatListItemUi
import com.example.ui.components.ChatAvatar
import com.example.ui.components.UserInitialsAvatar
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.isNickVerified
import com.example.ui.theme.LocalMessengerStyle
import com.example.util.Formatters
import java.io.File
import java.util.Locale
import kotlin.math.abs

@Composable
fun PasscodeLockScreen(
    onTryUnlock: (String) -> Boolean
) {
    val style = LocalMessengerStyle.current
    var code by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (onTryUnlock(code)) {
            errorMsg = null
            code = ""
        } else {
            errorMsg = "Неверный код-пароль"
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(style.bg)
            .padding(24.dp)
            .testTag("passcode_lock_screen")
    ) {
        Surface(
            color = style.panelElevated,
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 4.dp,
            modifier = Modifier.widthIn(max = 380.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(style.accent.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Блокировка",
                        tint = style.accent,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Мессенджер заблокирован",
                    color = style.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Введите код-пароль для доступа к чатам",
                    color = style.dim,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        if (errorMsg != null) errorMsg = null
                    },
                    label = { Text("Код-пароль") },
                    singleLine = true,
                    isError = errorMsg != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lock_passcode_input")
                )
                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMsg.orEmpty(),
                        color = style.danger,
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = ::submit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_button")
                ) {
                    Text("Разблокировать")
                }
            }
        }
    }
}

@Composable
fun SelfProfileDialog(
    settings: AppSettings,
    allChats: List<ChatListItemUi>,
    netOk: Boolean,
    bleRunning: Boolean,
    onDismiss: () -> Unit,
    onEditProfile: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val chatCount = allChats.count { it.chat.kind != "saved" }
    val groupCount = allChats.count { it.chat.kind == "group" }
    val secretCount = allChats.count { it.chat.kind == "secret" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Мой профиль") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserInitialsAvatar(
                        displayName = settings.displayName,
                        avIndex = 5,
                        size = 58.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = settings.displayName,
                                color = style.text,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isNickVerified(settings.verifiedNicks, settings.username)) {
                                Spacer(modifier = Modifier.width(5.dp))
                                VerifiedBadge(size = 16.dp)
                            }
                        }
                        Text(
                            text = if (settings.username.isNotBlank()) "@${settings.username}" else "username не задан",
                            color = style.link,
                            fontSize = 13.5.sp
                        )
                    }
                }

                HorizontalDivider(color = style.line)

                ProfileInfoRow("О себе", settings.userBio.ifBlank { "Не заполнено" })
                ProfileInfoRow(
                    "Каналы связи",
                    buildList {
                        if (settings.netMode) add(if (netOk) "Сеть (${settings.serverAddr})" else "Сеть (подключение…)")
                        if (settings.bleMode) add(if (bleRunning) "Bluetooth LE (активен)" else "Bluetooth LE")
                        if (!settings.netMode && !settings.bleMode) add("Только локальный режим")
                    }.joinToString("\n")
                )
                ProfileInfoRow(
                    "Статистика",
                    "Чатов: $chatCount (групп: $groupCount, секретных: $secretCount)"
                )
                ProfileInfoRow(
                    "Приватность",
                    "Код-пароль: ${if (settings.passcode.isNotBlank()) "включён" else "нет"} · Чёрный список: ${settings.blockedUsers.size}"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onEditProfile()
            }) {
                Text("Редактировать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )
}

@Composable
fun PeerProfileDialog(
    chat: ChatEntity,
    settings: AppSettings,
    allChats: List<ChatListItemUi>,
    isBleNearby: Boolean,
    isLanNearby: Boolean = false,
    fingerprint: String,
    onDismiss: () -> Unit,
    onOpenChat: () -> Unit,
    onCall: () -> Unit,
    onOpenSecretTtl: () -> Unit,
    onToggleBlock: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val isBlocked = chat.name in settings.blockedUsers
    val isSecret = chat.kind == "secret"
    val peerNick = chat.peerUsername.ifBlank { chat.name }
    val isVerified = chat.kind in listOf("chat", "secret") &&
        isNickVerified(settings.verifiedNicks, peerNick)
    val (statusText, isOnline) = Formatters.formatChatStatus(
        chat = chat,
        settings = settings,
        isBleNearby = isBleNearby,
        isLanNearby = isLanNearby
    )
    val sharedGroups = remember(allChats, chat.name) {
        allChats.map { it.chat }.filter { it.kind == "group" && chat.name in it.memberList() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSecret) "Секретный профиль" else "Профиль контакта") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChatAvatar(chat = chat, size = 58.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = chat.name,
                                color = style.text,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isVerified) {
                                Spacer(modifier = Modifier.width(5.dp))
                                VerifiedBadge(size = 16.dp)
                            }
                        }
                        Text(
                            text = "@$peerNick",
                            color = style.link,
                            fontSize = 13.5.sp
                        )
                        if (statusText.isNotBlank()) {
                            Text(
                                text = statusText,
                                color = if (isOnline) Color(0xFF4FAE4E) else style.dim,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }

                HorizontalDivider(color = style.line)

                ProfileInfoRow("О себе", chat.peerBio.ifBlank { "Не заполнено" })
                ProfileInfoRow(
                    "Общие группы (${sharedGroups.size})",
                    if (sharedGroups.isEmpty()) "Нет общих групп"
                    else sharedGroups.joinToString(", ") { it.name }
                )

                if (isSecret) {
                    Surface(
                        color = Color(0x1E4FAE4E),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = "🔒 Сквозное шифрование (DH-2048)",
                                color = Color(0xFF4FAE4E),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = "Отпечаток ключа: $fingerprint",
                                fontSize = 14.sp,
                                color = style.text
                            )
                            Text(
                                text = "Таймер самоуничтожения: ${Formatters.formatTtl(chat.ttl)}",
                                fontSize = 13.sp,
                                color = style.dim
                            )
                            OutlinedButton(
                                onClick = onOpenSecretTtl,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Настроить таймер")
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onCall()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Позвонить")
                }

                OutlinedButton(
                    onClick = onToggleBlock,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isBlocked) style.accent else style.danger
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isBlocked) "Разблокировать пользователя" else "Заблокировать пользователя")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onOpenChat()
            }) {
                Text("Написать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    val style = LocalMessengerStyle.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = style.dim,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = style.text,
            fontSize = 14.sp,
            lineHeight = 19.sp
        )
    }
}

@Composable
fun GroupManagementDialog(
    chat: ChatEntity,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSaveSettings: (
        name: String,
        description: String,
        onlyAdminsEdit: Boolean,
        onlyAdminsPin: Boolean,
        allowMedia: Boolean
    ) -> Unit,
    onAddMember: (String) -> Unit,
    onToggleAdmin: (String) -> Unit,
    onKickMember: (String) -> Unit,
    onLeaveGroup: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val isChannel = chat.kind == "channel"
    val myId = settings.networkId
    val ownerId = chat.owner.ifBlank { myId }
    val admins = chat.adminList()
    val members = chat.memberList()
    val isOwner = ownerId == myId
    val isAdmin = myId in admins
    val canEditInfo = isOwner || isAdmin || !chat.onlyAdminsEdit
    val canManageMembers = !isChannel && (isOwner || isAdmin)

    var name by remember(chat.id, chat.name) { mutableStateOf(chat.name) }
    var description by remember(chat.id, chat.description) { mutableStateOf(chat.description) }
    var onlyAdminsEdit by remember(chat.id, chat.onlyAdminsEdit) { mutableStateOf(chat.onlyAdminsEdit) }
    var onlyAdminsPin by remember(chat.id, chat.onlyAdminsPin) { mutableStateOf(chat.onlyAdminsPin) }
    var allowMedia by remember(chat.id, chat.allowMedia) { mutableStateOf(chat.allowMedia) }
    var newMember by remember { mutableStateOf("") }
    var confirmLeave by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isChannel) "Управление каналом" else "Управление группой") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    enabled = canEditInfo,
                    label = { Text(if (isChannel) "Название канала" else "Название группы") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    enabled = canEditInfo,
                    label = { Text("Описание") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isChannel && isOwner) {
                    HorizontalDivider(color = style.line)
                    Text("Права участников", color = style.dim, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    GroupCheckboxRow(
                        label = "Только админы редактируют чат",
                        checked = onlyAdminsEdit,
                        onCheckedChange = { onlyAdminsEdit = it }
                    )
                    GroupCheckboxRow(
                        label = "Только админы закрепляют сообщения",
                        checked = onlyAdminsPin,
                        onCheckedChange = { onlyAdminsPin = it }
                    )
                    GroupCheckboxRow(
                        label = "Разрешить медиа всем участникам",
                        checked = allowMedia,
                        onCheckedChange = { allowMedia = it }
                    )
                }

                if (!isChannel) {
                    HorizontalDivider(color = style.line)
                    Text(
                        text = "Участники (${members.size + 1})",
                        color = style.dim,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )

                    if (canManageMembers) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = newMember,
                                onValueChange = { newMember = it },
                                label = { Text("Добавить (@username)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    if (newMember.isNotBlank()) {
                                        onAddMember(newMember)
                                        newMember = ""
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Добавить", tint = style.accent)
                            }
                        }
                    }

                    // Current user
                    GroupMemberRow(
                        name = "$myId (вы)",
                        roleLabel = when {
                            isOwner -> "Владелец"
                            isAdmin -> "Админ"
                            else -> "Участник"
                        },
                        isAdmin = isAdmin,
                        canManage = false,
                        onToggleAdmin = {},
                        onKick = {}
                    )

                    members.forEach { m ->
                        val mIsOwner = m == ownerId
                        val mIsAdmin = m in admins
                        val role = when {
                            mIsOwner -> "Владелец"
                            mIsAdmin -> "Админ"
                            else -> ""
                        }
                        GroupMemberRow(
                            name = m,
                            roleLabel = role,
                            isAdmin = mIsAdmin,
                            canManage = canManageMembers && !mIsOwner && m != myId,
                            onToggleAdmin = { onToggleAdmin(m) },
                            onKick = { onKickMember(m) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = { confirmLeave = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = style.danger),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isChannel) "Удалить канал" else "Покинуть и удалить группу")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSaveSettings(name, description, onlyAdminsEdit, onlyAdminsPin, allowMedia)
                }
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(if (isChannel) "Удалить канал?" else "Покинуть группу?") },
            text = {
                Text(
                    if (isChannel) "Канал «${chat.name}» и его публикации будут удалены."
                    else "Вы покинете группу «${chat.name}» и её история будет удалена."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onDismiss()
                    onLeaveGroup()
                }) {
                    Text(if (isChannel) "Удалить" else "Покинуть", color = style.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun GroupCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = label, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun GroupMemberRow(
    name: String,
    roleLabel: String,
    isAdmin: Boolean,
    canManage: Boolean,
    onToggleAdmin: () -> Unit,
    onKick: () -> Unit
) {
    val style = LocalMessengerStyle.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        UserInitialsAvatar(
            displayName = name,
            avIndex = abs(name.hashCode()) % 7,
            size = 34.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = style.text,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (roleLabel.isNotEmpty()) {
                Text(
                    text = roleLabel,
                    color = style.link,
                    fontSize = 11.5.sp
                )
            }
        }
        if (canManage) {
            IconButton(onClick = onToggleAdmin) {
                Icon(
                    imageVector = if (isAdmin) Icons.Filled.Star else Icons.Filled.StarOutline,
                    contentDescription = if (isAdmin) "Снять админа" else "Назначить админом",
                    tint = if (isAdmin) style.accent else style.dim,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onKick) {
                Icon(
                    imageVector = Icons.Filled.PersonRemove,
                    contentDescription = "Исключить",
                    tint = style.danger,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun BleNearbyDialog(
    bleMode: Boolean,
    bleRunning: Boolean,
    peers: List<BlePeer>,
    knownChats: List<ChatEntity>,
    onDismiss: () -> Unit,
    onEnableBle: () -> Unit,
    onOpenChatWithName: (String) -> Unit
) {
    val style = LocalMessengerStyle.current
    val sortedPeers = remember(peers) { peers.sortedByDescending { it.rssi } }
    var promptPeer by remember { mutableStateOf<BlePeer?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Люди рядом (Bluetooth LE)") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!bleMode) {
                    Text(
                        text = "Bluetooth LE сейчас выключен. Включите его, чтобы находить собеседников рядом без интернета.",
                        color = style.dim,
                        fontSize = 13.5.sp
                    )
                    Button(
                        onClick = onEnableBle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Включить Bluetooth LE")
                    }
                } else {
                    Text(
                        text = if (bleRunning) {
                            "Поиск устройств PGram рядом… (${sortedPeers.size})"
                        } else {
                            "Инициализация Bluetooth LE…"
                        },
                        color = style.dim,
                        fontSize = 13.sp
                    )
                    if (sortedPeers.isEmpty()) {
                        Text(
                            text = "Рядом пока никого не обнаружено.",
                            color = style.dim,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                        ) {
                            items(sortedPeers, key = { it.address }) { peer ->
                                val matched = knownChats.find {
                                    it.kind in listOf("chat", "secret") &&
                                        BleTransport.nameHashHex(it.name) == peer.hashHex
                                }
                                val displayLabel = matched?.name ?: peer.shortName.ifBlank { "PGram" }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            if (matched != null) {
                                                onDismiss()
                                                onOpenChatWithName(matched.name)
                                            } else {
                                                promptPeer = peer
                                            }
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp)
                                ) {
                                    UserInitialsAvatar(
                                        displayName = displayLabel,
                                        avIndex = abs(peer.hashHex.hashCode()) % 7,
                                        size = 38.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayLabel,
                                            color = style.text,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.5.sp
                                        )
                                        Text(
                                            text = "Сигнал: ${peer.rssi} дБм · ID ${peer.hashHex.take(6)}",
                                            color = style.dim,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Text(
                                        text = "Написать",
                                        color = style.link,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )

    promptPeer?.let { p ->
        TextPromptDialog(
            title = "Логин собеседника",
            label = "Уточните @username (BLE передаёт до 12 байт)",
            initialValue = p.shortName,
            onDismiss = { promptPeer = null },
            onConfirm = { fullName ->
                promptPeer = null
                if (fullName.isNotBlank()) {
                    onDismiss()
                    onOpenChatWithName(fullName)
                }
            }
        )
    }
}

@Composable
fun SecretTtlDialog(
    currentTtl: Int,
    onDismiss: () -> Unit,
    onSelectTtl: (Int) -> Unit
) {
    val options = listOf(
        0 to "Выключить",
        5 to "5 секунд",
        15 to "15 секунд",
        60 to "1 минута",
        3600 to "1 час"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Таймер самоуничтожения") },
        text = {
            Column {
                options.forEach { (sec, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onSelectTtl(sec)
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = currentTtl == sec,
                            onClick = {
                                onDismiss()
                                onSelectTtl(sec)
                            }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = label, fontSize = 15.sp)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun TextPromptDialog(
    title: String,
    label: String,
    initialValue: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prompt_dialog_input")
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                modifier = Modifier.testTag("prompt_dialog_ok")
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun NewGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, membersRaw: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var members by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Создать группу") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название группы") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = members,
                    onValueChange = { members = it },
                    label = { Text("Участники через запятую") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name, members) },
                enabled = name.isNotBlank() && members.isNotBlank()
            ) {
                Text("Создать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun ContactsDialog(
    contacts: List<ChatEntity>,
    verifiedNicks: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenProfile: (ChatEntity) -> Unit,
    onCall: (ChatEntity) -> Unit = {},
    onDeleteContact: (ChatEntity) -> Unit,
    onAddContact: () -> Unit
) {
    val style = LocalMessengerStyle.current
    var pendingDelete by remember { mutableStateOf<ChatEntity?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Контакты") },
        text = {
            if (contacts.isEmpty()) {
                Text(
                    text = "Контактов пока нет",
                    color = style.dim,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(contacts, key = { it.id }) { contact ->
                        val peerNick = contact.peerUsername.ifBlank { contact.name }
                        val isVerified = isNickVerified(verifiedNicks, peerNick)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onOpenProfile(contact)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            ChatAvatar(chat = contact, size = 36.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = contact.name,
                                        color = style.text,
                                        fontSize = 14.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isVerified) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        VerifiedBadge(size = 13.dp)
                                    }
                                }
                                if (contact.peerUsername.isNotBlank()) {
                                    Text(
                                        text = "@${contact.peerUsername}",
                                        color = style.dim,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    onCall(contact)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Call,
                                    contentDescription = "Позвонить",
                                    tint = style.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            TextButton(onClick = {
                                onDismiss()
                                onOpenChat(contact.id)
                            }) {
                                Text("Чат")
                            }
                            TextButton(onClick = { pendingDelete = contact }) {
                                Text("Удалить", color = style.danger)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onAddContact()
            }) {
                Text("➕ Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить контакт") },
            text = { Text("Удалить «${target.name}» вместе с историей?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDeleteContact(target)
                }) {
                    Text("Удалить", color = style.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
fun ForwardChatPickerDialog(
    chats: List<ChatListItemUi>,
    onDismiss: () -> Unit,
    onSelectChat: (String) -> Unit
) {
    val sorted = remember(chats) {
        chats.map { it.chat }
            .filter { it.kind != "secret" }
            .sortedWith(
                compareBy<ChatEntity> { it.kind != "saved" }.thenBy { it.name.lowercase() }
            )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переслать в чат…") },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
            ) {
                items(sorted, key = { it.id }) { chat ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectChat(chat.id) }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        ChatAvatar(chat = chat, size = 38.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        val iconPrefix = when (chat.kind) {
                            "saved" -> "🔖 "
                            "group" -> "👥 "
                            else -> "👤 "
                        }
                        Text(
                            text = iconPrefix + chat.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Возможности") },
        text = {
            Text(
                text = buildString {
                    appendLine("• Авторизация с токеном Bearer, валидацией ников и синей галочкой верификации")
                    appendLine("• Переписка через сервер, напрямую в локальной сети (LAN) и по Bluetooth LE")
                    appendLine("• Голосовые звонки (HTTP/HTTPS + LAN) с быстрым отключением микрофона")
                    appendLine("• Секретные чаты: обмен ключами DH-2048, E2E-шифрование и таймер самоуничтожения")
                    appendLine("• Группы, публичные каналы и глобальный поиск по чатам, каналам и сообщениям")
                    appendLine("• «Избранное» работает всегда как локальное хранилище")
                    appendLine("• Скрепка — фото или файлы (до 5 МБ по сети/LAN, до 256 КБ по Bluetooth)")
                    append("• **жирный**  __курсив__  ~~зачёркнутый~~  `код`  ||спойлер||")
                },
                lineHeight = 20.sp,
                fontSize = 13.5.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        }
    )
}

@Composable
fun ChannelRequiredDialog(
    onDismiss: () -> Unit,
    onOpenNetworkSettings: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Нет активного канала") },
        text = {
            Text(
                "Отправка сообщений возможна через сервер или напрямую по Bluetooth LE.\n\n" +
                    "Включите Сеть или Bluetooth в боковом меню ☰ или в Настройках → 🌐 Сеть."
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onOpenNetworkSettings()
            }) {
                Text("Настройки")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        }
    )
}

@Composable
fun FullScreenImageDialog(
    filePath: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss)
        ) {
            AsyncImage(
                model = File(filePath),
                contentDescription = "Просмотр фото",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Закрыть",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
fun AuthScreen(
    settings: AppSettings,
    authBusy: Boolean,
    authError: String?,
    onRegister: (nick: String, firstName: String, lastName: String, password: String) -> Unit,
    onLogin: (password: String) -> Unit,
    onClearError: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val isRegister = !settings.accountRegistered
    var nick by remember(settings.username) { mutableStateOf(settings.username) }
    var firstName by remember(settings.firstName) {
        mutableStateOf(if (settings.firstName == "Я") "" else settings.firstName)
    }
    var lastName by remember(settings.lastName) { mutableStateOf(settings.lastName) }
    var password by remember { mutableStateOf("") }

    fun submit() {
        if (authBusy) return
        if (isRegister) {
            onRegister(nick, firstName, lastName, password)
        } else {
            onLogin(password)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(style.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
            .testTag("auth_screen")
    ) {
        Surface(
            color = style.panelElevated,
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(style.accent.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = style.accent,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = if (isRegister) "Регистрация" else "Вход в аккаунт",
                    color = style.text,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isRegister) {
                        "Создайте аккаунт на сервере, чтобы общаться, находить каналы и звонить"
                    } else {
                        "Введите пароль для @${settings.username}"
                    },
                    color = style.dim,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )

                if (isRegister) {
                    OutlinedTextField(
                        value = nick,
                        onValueChange = {
                            nick = it.removePrefix("@")
                            if (authError != null) onClearError()
                        },
                        label = { Text("Ник (@username)") },
                        prefix = { Text("@") },
                        supportingText = { Text("3–24 символа: латиница, цифры или _") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_nick_input")
                    )
                    OutlinedTextField(
                        value = firstName,
                        onValueChange = {
                            firstName = it
                            if (authError != null) onClearError()
                        },
                        label = { Text("Имя *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_first_name_input")
                    )
                    OutlinedTextField(
                        value = lastName,
                        onValueChange = {
                            lastName = it
                            if (authError != null) onClearError()
                        },
                        label = { Text("Фамилия (необязательно)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_last_name_input")
                    )
                } else {
                    Surface(
                        color = style.field,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            UserInitialsAvatar(
                                displayName = settings.displayName,
                                avIndex = 5,
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = settings.displayName,
                                        color = style.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    )
                                    if (isNickVerified(settings.verifiedNicks, settings.username)) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        VerifiedBadge(size = 14.dp)
                                    }
                                }
                                Text(
                                    text = "@${settings.username}",
                                    color = style.link,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        if (authError != null) onClearError()
                    },
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_password_input")
                )

                if (!authError.isNullOrBlank()) {
                    Surface(
                        color = style.danger.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authError,
                            color = style.danger,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Button(
                    onClick = ::submit,
                    enabled = !authBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("auth_submit_button")
                ) {
                    if (authBusy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(if (isRegister) "Создать аккаунт" else "Войти")
                }
            }
        }
    }
}

@Composable
fun CallOverlay(
    callState: CallState,
    micMuted: Boolean,
    callClockTick: Long,
    verifiedNicks: Set<String>,
    onToggleMic: () -> Unit,
    onAccept: () -> Unit,
    onHangup: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "call_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )

    val statusText = when (callState.mode) {
        "outgoing" -> "Вызов…"
        "incoming" -> "Входящий звонок…"
        "connected" -> {
            val now = maxOf(System.currentTimeMillis(), callClockTick)
            val sec = ((now - callState.startedAtMs) / 1000L).coerceAtLeast(0L)
            String.format(Locale.US, "Разговор · %02d:%02d", sec / 60L, sec % 60L)
        }
        else -> ""
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0F2847), Color(0xFF091423))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("call_overlay")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(210.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseR = 52.dp.toPx()
                    val maxExpand = 52.dp.toPx()
                    for (i in 0..2) {
                        val phase = (pulse + i * 0.33f) % 1f
                        val radius = baseR + phase * maxExpand
                        val alpha = (1f - phase) * 0.32f
                        drawCircle(
                            color = Color(0xFF3E8BF2).copy(alpha = alpha),
                            radius = radius
                        )
                    }
                }
                UserInitialsAvatar(
                    displayName = callState.peer,
                    avIndex = abs(callState.peer.hashCode()) % 7,
                    size = 96.dp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = callState.peer.ifBlank { "Абонент" },
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                if (isNickVerified(verifiedNicks, callState.peer)) {
                    Spacer(modifier = Modifier.width(6.dp))
                    VerifiedBadge(size = 20.dp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = statusText,
                color = Color(0xFFB6D0F2),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(44.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallRoundButton(
                    icon = if (micMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    label = if (micMuted) "Микр. выкл" else "Микрофон",
                    bg = if (micMuted) Color(0xFFE53935) else Color(0x2EFFFFFF),
                    onClick = onToggleMic,
                    tag = "call_mic_button"
                )
                if (callState.mode == "incoming") {
                    CallRoundButton(
                        icon = Icons.Filled.Call,
                        label = "Принять",
                        bg = Color(0xFF4FAE4E),
                        onClick = onAccept,
                        tag = "call_accept_button"
                    )
                }
                CallRoundButton(
                    icon = Icons.Filled.CallEnd,
                    label = if (callState.mode == "incoming") "Отклонить" else "Завершить",
                    bg = Color(0xFFE53935),
                    onClick = onHangup,
                    tag = "call_hangup_button"
                )
            }
        }
    }
}

@Composable
private fun CallRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bg: Color,
    onClick: () -> Unit,
    tag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable(onClick = onClick)
                .testTag(tag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp
        )
    }
}

@Composable
fun LanPeersDialog(
    peers: List<LanPeer>,
    verifiedNicks: Set<String>,
    onDismiss: () -> Unit,
    onSelectPeer: (LanPeer) -> Unit
) {
    val style = LocalMessengerStyle.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Локальная сеть (LAN)") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Прямой обмен сообщениями и звонками в одной Wi-Fi / LAN сети (обнаружено: ${peers.size})",
                    color = style.dim,
                    fontSize = 13.sp
                )
                if (peers.isEmpty()) {
                    Text(
                        text = "Устройства поблизости в локальной сети пока не обнаружены.",
                        color = style.dim,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                    ) {
                        items(peers, key = { it.nick.lowercase() }) { peer ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onDismiss()
                                        onSelectPeer(peer)
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x284FAE4E))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Hub,
                                        contentDescription = null,
                                        tint = Color(0xFF4FAE4E),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "@${peer.nick}",
                                            color = style.text,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.5.sp
                                        )
                                        if (isNickVerified(verifiedNicks, peer.nick)) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            VerifiedBadge(size = 14.dp)
                                        }
                                    }
                                    Text(
                                        text = "${peer.ip}:${peer.port}",
                                        color = style.dim,
                                        fontSize = 12.sp
                                    )
                                }
                                Text(
                                    text = "Открыть",
                                    color = style.link,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )
}

