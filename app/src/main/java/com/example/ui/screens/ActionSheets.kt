package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ChatEntity
import com.example.data.local.MessageEntity
import com.example.ui.theme.LocalMessengerStyle
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MessageActionSheet(
    chat: ChatEntity,
    msg: MessageEntity,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onCopyText: () -> Unit,
    onOpenFile: () -> Unit,
    onSaveFileAs: () -> Unit,
    onForward: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val isPinned = chat.pinnedMsgId == msg.id
    val isSecret = chat.kind == "secret"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = style.panelElevated,
        contentColor = style.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Formatters.REACTIONS.forEach { emoji ->
                    val selected = msg.reaction == emoji
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (selected) style.accent else Color.Transparent)
                            .clickable {
                                onDismiss()
                                onReact(emoji)
                            }
                    ) {
                        Text(text = emoji, fontSize = 22.sp)
                    }
                }
            }

            HorizontalDivider(color = style.line, modifier = Modifier.padding(vertical = 4.dp))

            SheetActionItem(Icons.AutoMirrored.Filled.Reply, "Ответить") {
                onDismiss(); onReply()
            }
            if (msg.kind == "out" && msg.text.isNotBlank() && !msg.forwarded) {
                SheetActionItem(Icons.Filled.Edit, "Изменить") {
                    onDismiss(); onEdit()
                }
            }
            SheetActionItem(
                Icons.Filled.PushPin,
                if (isPinned) "Открепить" else "Закрепить"
            ) {
                onDismiss(); onTogglePin()
            }
            if (msg.text.isNotBlank()) {
                SheetActionItem(Icons.Filled.ContentCopy, "Копировать текст") {
                    onDismiss(); onCopyText()
                }
            }
            if (msg.fileName != null) {
                SheetActionItem(Icons.Filled.FolderOpen, "Открыть файл") {
                    onDismiss(); onOpenFile()
                }
                if (!isSecret) {
                    SheetActionItem(Icons.Filled.Download, "Сохранить как…") {
                        onDismiss(); onSaveFileAs()
                    }
                }
            }
            if (!isSecret) {
                SheetActionItem(Icons.AutoMirrored.Filled.Forward, "Переслать…") {
                    onDismiss(); onForward()
                }
            }
            if (msg.status == "error") {
                SheetActionItem(Icons.Filled.Refresh, "Отправить повторно") {
                    onDismiss(); onRetry()
                }
            }
            HorizontalDivider(color = style.line, modifier = Modifier.padding(vertical = 4.dp))
            SheetActionItem(Icons.Filled.Delete, "Удалить", tint = style.danger) {
                onDismiss(); onDelete()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatActionSheet(
    chat: ChatEntity,
    inChat: Boolean,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
    onSearch: () -> Unit,
    onProfile: () -> Unit,
    onSecretTtl: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleUnread: () -> Unit,
    onClearHistory: () -> Unit,
    onDeleteChat: () -> Unit
) {
    val style = LocalMessengerStyle.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = style.panelElevated,
        contentColor = style.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            Text(
                text = chat.name,
                color = style.dim,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            if (inChat) {
                SheetActionItem(Icons.Filled.Search, "Поиск") {
                    onDismiss(); onSearch()
                }
            }
            if (chat.kind in listOf("chat", "secret")) {
                SheetActionItem(Icons.Filled.Call, "Позвонить (HTTP/HTTPS)") {
                    onDismiss(); onCall()
                }
            }
            SheetActionItem(
                icon = when (chat.kind) {
                    "group" -> Icons.Filled.Group
                    "channel" -> Icons.Filled.Campaign
                    else -> Icons.Filled.Person
                },
                label = when (chat.kind) {
                    "group" -> "Управление группой"
                    "channel" -> "Управление каналом"
                    else -> "Профиль"
                }
            ) {
                onDismiss(); onProfile()
            }
            if (chat.kind == "secret") {
                SheetActionItem(
                    icon = Icons.Filled.Timer,
                    label = "Таймер (${Formatters.formatTtl(chat.ttl)})"
                ) {
                    onDismiss(); onSecretTtl()
                }
            }
            SheetActionItem(
                Icons.Filled.PushPin,
                if (chat.pinned) "Открепить чат" else "Закрепить чат"
            ) {
                onDismiss(); onTogglePin()
            }
            if (chat.kind !in listOf("saved", "channel")) {
                SheetActionItem(
                    if (chat.muted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                    if (chat.muted) "Включить уведомления" else "Выключить уведомления"
                ) {
                    onDismiss(); onToggleMute()
                }
            }
            if (!inChat) {
                if (chat.unread > 0) {
                    SheetActionItem(Icons.Filled.MarkChatRead, "Пометить прочитанным") {
                        onDismiss(); onToggleUnread()
                    }
                } else {
                    SheetActionItem(Icons.Filled.MarkChatUnread, "Пометить непрочитанным") {
                        onDismiss(); onToggleUnread()
                    }
                }
            }
            HorizontalDivider(color = style.line, modifier = Modifier.padding(vertical = 4.dp))
            SheetActionItem(Icons.Filled.CleaningServices, "Очистить историю") {
                onDismiss(); onClearHistory()
            }
            if (chat.kind != "saved") {
                SheetActionItem(
                    Icons.Filled.Delete,
                    when (chat.kind) {
                        "group" -> "Покинуть и удалить группу"
                        "channel" -> "Удалить канал"
                        else -> "Удалить чат"
                    },
                    tint = style.danger
                ) {
                    onDismiss(); onDeleteChat()
                }
            }
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val style = LocalMessengerStyle.current
    val c = tint ?: style.text
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: style.dim,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            color = c,
            fontSize = 15.sp
        )
    }
}
