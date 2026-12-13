package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.ChatEntity
import com.example.data.local.MessageEntity
import com.example.ui.theme.AvatarGradients
import com.example.ui.theme.LocalMessengerStyle
import com.example.ui.theme.SavedAvatarGradient
import com.example.ui.theme.SenderNameColors
import com.example.util.Formatters
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import java.io.File
import kotlin.math.abs

fun isNickVerified(verifiedNicks: Set<String>, nick: String?): Boolean {
    val clean = nick.orEmpty().trim().removePrefix("@").lowercase()
    return clean.isNotEmpty() && clean in verifiedNicks
}

@Composable
fun VerifiedBadge(
    size: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(size)
            .testTag("verified_badge")
    ) {
        val sx = this.size.width / 24f
        val sy = this.size.height / 24f

        val sealPath = Path().apply {
            moveTo(12f * sx, 2.2f * sy)
            lineTo(14.4f * sx, 3.8f * sy)
            lineTo(17.2f * sx, 3.5f * sy)
            lineTo(18.3f * sx, 6.1f * sy)
            lineTo(20.8f * sx, 7.4f * sy)
            lineTo(20.5f * sx, 10.2f * sy)
            lineTo(22.1f * sx, 12.6f * sy)
            lineTo(20.5f * sx, 15.0f * sy)
            lineTo(20.8f * sx, 17.8f * sy)
            lineTo(18.3f * sx, 19.1f * sy)
            lineTo(17.2f * sx, 21.7f * sy)
            lineTo(14.4f * sx, 21.4f * sy)
            lineTo(12f * sx, 21.8f * sy)
            lineTo(9.6f * sx, 20.2f * sy)
            lineTo(6.8f * sx, 20.5f * sy)
            lineTo(5.7f * sx, 17.9f * sy)
            lineTo(3.2f * sx, 16.6f * sy)
            lineTo(3.5f * sx, 13.8f * sy)
            lineTo(1.9f * sx, 11.4f * sy)
            lineTo(3.5f * sx, 9.0f * sy)
            lineTo(3.2f * sx, 6.2f * sy)
            lineTo(5.7f * sx, 4.9f * sy)
            lineTo(6.8f * sx, 2.3f * sy)
            lineTo(9.6f * sx, 2.6f * sy)
            close()
        }
        drawPath(path = sealPath, color = Color(0xFF0095F6))

        val checkPath = Path().apply {
            moveTo(8.3f * sx, 12.3f * sy)
            lineTo(10.7f * sx, 14.7f * sy)
            lineTo(15.8f * sx, 9.5f * sy)
        }
        drawPath(
            path = checkPath,
            color = Color.White,
            style = Stroke(
                width = 2.3f * minOf(sx, sy),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
fun UserInitialsAvatar(
    displayName: String,
    avIndex: Int = 2,
    size: Dp = 52.dp,
    isSaved: Boolean = false,
    isSecret: Boolean = false,
    isChannel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val grad = if (isSaved) SavedAvatarGradient else AvatarGradients[abs(avIndex) % AvatarGradients.size]
    val initials = displayName
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .map { it.first().uppercaseChar() }
        .joinToString("")
        .ifEmpty { "?" }

    Box(
        contentAlignment = Alignment.BottomEnd,
        modifier = modifier.size(size)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(grad.top, grad.bottom)))
        ) {
            when {
                isSaved -> Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = "Избранное",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
                isChannel -> Icon(
                    imageVector = Icons.Filled.Campaign,
                    contentDescription = "Канал",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
                else -> Text(
                    text = initials,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (size.value * 0.37f).sp
                )
            }
        }
        if (isSecret) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(size * 0.34f)
                    .clip(CircleShape)
                    .background(Color(0xFF4FAE4E))
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Секретный чат",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.21f)
                )
            }
        }
    }
}

@Composable
fun ChatAvatar(
    chat: ChatEntity,
    size: Dp = 52.dp,
    modifier: Modifier = Modifier
) {
    UserInitialsAvatar(
        displayName = chat.name,
        avIndex = chat.avIndex,
        size = size,
        isSaved = chat.kind == "saved",
        isSecret = chat.kind == "secret",
        isChannel = chat.kind == "channel",
        modifier = modifier
    )
}

@Composable
fun MessageStatusTick(
    status: String,
    tint: Color,
    dangerTint: Color,
    modifier: Modifier = Modifier
) {
    val (icon, color, desc) = when (status) {
        "sending" -> Triple(Icons.Filled.Schedule, tint, "Отправляется")
        "error" -> Triple(Icons.Filled.Error, dangerTint, "Ошибка отправки")
        "read" -> Triple(Icons.Filled.DoneAll, tint, "Прочитано")
        else -> Triple(Icons.Filled.Check, tint, "Отправлено")
    }
    Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = color,
        modifier = modifier.size(15.dp)
    )
}

@Composable
fun WallpaperBackground(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val style = LocalMessengerStyle.current
    Box(
        modifier = modifier.drawBehind {
            val brush = when (style.wallpaperId) {
                "1" -> Brush.linearGradient(
                    colors = listOf(Color(0xFF667EEA), Color(0xFF764BA2)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
                else -> if (style.isDark) {
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF172534), Color(0xFF0E1621)),
                        center = Offset(size.width * 0.25f, size.height * 0.2f),
                        radius = maxOf(size.width, size.height) * 0.85f
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(Color(0xFFD9E6B8), Color(0xFFB9D29A), Color(0xFF9CC489)),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                }
            }
            drawRect(brush = brush)
        }
    ) {
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageBubbleItem(
    chat: ChatEntity,
    msg: MessageEntity,
    hasTail: Boolean,
    showSender: Boolean,
    hasTopGap: Boolean,
    isFlashing: Boolean,
    ttlClockTick: Long,
    verifiedNicks: Set<String> = emptySet(),
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
    onReplyClick: (Int) -> Unit,
    onFileClick: (MessageEntity) -> Unit,
    onReactionClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalMessengerStyle.current

    if (msg.kind == "sys") {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .testTag("message_item_${msg.id}")
        ) {
            Surface(
                color = if (style.isDark) Color(0x66000000) else Color(0x40000000),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = msg.text,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
        return
    }

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)

    val isOut = msg.kind == "out"
    val showTicks = isOut && chat.kind !in listOf("saved", "channel")

    val hasNonTextContent = msg.forwarded ||
        msg.quote.isNotBlank() ||
        msg.replyId != null ||
        msg.fileName != null ||
        (showSender && !isOut && msg.sender.isNotBlank())
    val isJumbo = !hasNonTextContent && Formatters.isEmojiOnly(msg.text)

    val r = style.bubbleCornerRadius
    val bubbleShape = RoundedCornerShape(
        topStart = r,
        topEnd = r,
        bottomStart = if (!isOut && hasTail) 4.dp else r,
        bottomEnd = if (isOut && hasTail) 4.dp else r
    )

    val baseColor = when {
        isJumbo -> Color.Transparent
        isOut -> style.bubbleOut
        else -> style.bubbleIn
    }
    val animatedBg by animateColorAsState(
        targetValue = if (isFlashing) style.flashHighlight else baseColor,
        animationSpec = tween(durationMillis = 350),
        label = "msg_flash"
    )

    val topPadding = if (hasTopGap) (if (style.compactMode) 4.dp else 8.dp) else 2.dp
    // Use ttlClockTick so countdown badge recomposes every second when TTL > 0
    val ttlRemSec: Long? = if (msg.expiresAt > 0L) {
        val now = maxOf(System.currentTimeMillis(), ttlClockTick)
        ((msg.expiresAt - now + 999L) / 1000L).coerceAtLeast(0L)
    } else null

    Column(
        horizontalAlignment = if (isOut) Alignment.End else Alignment.Start,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topPadding)
            .testTag("message_item_${msg.id}")
    ) {
        Surface(
            color = animatedBg,
            shape = bubbleShape,
            shadowElevation = if (isJumbo) 0.dp else 1.dp,
            modifier = Modifier
                .widthIn(min = 68.dp, max = 330.dp)
                .clip(bubbleShape)
                .pointerInput(msg.id) {
                    detectTapGestures(
                        onTap = { currentOnTap() },
                        onDoubleTap = { currentOnDoubleTap() },
                        onLongPress = { currentOnLongPress() }
                    )
                }
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = if (isJumbo) 4.dp else 11.dp,
                    vertical = if (isJumbo) 2.dp else if (style.compactMode) 5.dp else 7.dp
                )
            ) {
                if (showSender && !isOut && msg.sender.isNotBlank()) {
                    val sc = SenderNameColors[abs(msg.sender.hashCode()) % SenderNameColors.size]
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Text(
                            text = msg.sender,
                            color = sc,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isNickVerified(verifiedNicks, msg.sender)) {
                            Spacer(modifier = Modifier.width(4.dp))
                            VerifiedBadge(size = 13.dp)
                        }
                    }
                }

                if (msg.forwarded) {
                    Text(
                        text = "Переслано от ${msg.forwardedFrom.ifBlank { "?" }}",
                        color = if (isOut) style.metaOut else style.link,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }

                if (msg.quote.isNotBlank() || msg.replyId != null) {
                    val quoteAccent = if (isOut) style.metaOut else style.link
                    Row(
                        modifier = Modifier
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x2080A0C8))
                            .clickable(enabled = msg.replyId != null) {
                                msg.replyId?.let(onReplyClick)
                            }
                            .padding(end = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(36.dp)
                                .background(quoteAccent)
                        )
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = msg.quoteAuthor.ifBlank { "Ответ" },
                                color = quoteAccent,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = msg.quote.ifBlank { "сообщение удалено" },
                                color = style.text.copy(alpha = 0.85f),
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (msg.fileName != null) {
                    val path = msg.filePath.orEmpty()
                    val fileExists = path.isNotBlank() && File(path).isFile
                    val isImage = msg.fileMime?.startsWith("image/") == true && fileExists
                    if (isImage) {
                        AsyncImage(
                            model = File(path),
                            contentDescription = msg.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .padding(bottom = 4.dp)
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 280.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onFileClick(msg) }
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onFileClick(msg) }
                                .padding(vertical = 2.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(style.accent)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                                    contentDescription = msg.fileName,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = msg.fileName,
                                    color = style.text,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val missingLabel = if (fileExists) "" else " · файл не найден"
                                Text(
                                    text = Formatters.formatSize(msg.fileSize) + missingLabel,
                                    color = if (isOut) style.metaOut else style.metaIn,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                if (msg.text.isNotBlank()) {
                    if (isJumbo) {
                        Text(
                            text = msg.text.trim(),
                            fontSize = 42.sp,
                            lineHeight = 48.sp
                        )
                    } else {
                        RichMessageText(
                            text = msg.text,
                            isOutgoing = isOut,
                            onBubbleTap = { currentOnTap() },
                            onBubbleDoubleTap = { currentOnDoubleTap() },
                            onBubbleLongPress = { currentOnLongPress() }
                        )
                    }
                }

                if (msg.reaction.isNotBlank()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(style.accent)
                                .clickable { onReactionClick(msg.reaction) }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${msg.reaction} 1",
                                color = Color.White,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 2.dp)
                        .then(
                            if (isJumbo) {
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x52000000))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            } else Modifier
                        )
                ) {
                    val metaColor = when {
                        isJumbo -> Color.White
                        isOut -> style.metaOut
                        else -> style.metaIn
                    }
                    if (ttlRemSec != null) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = "Самоуничтожение",
                            tint = Color(0xFF4FAE4E),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${ttlRemSec}с ",
                            color = Color(0xFF4FAE4E),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (msg.via == "ble") {
                        Icon(
                            imageVector = Icons.Filled.Bluetooth,
                            contentDescription = "Через Bluetooth",
                            tint = metaColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                    } else if (msg.via == "lan") {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(metaColor.copy(alpha = 0.16f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "LAN",
                                color = metaColor,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    if (msg.edited) {
                        Text(
                            text = "изменено ",
                            color = metaColor,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = msg.time,
                        color = metaColor,
                        fontSize = 11.5.sp
                    )
                    if (showTicks) {
                        Spacer(modifier = Modifier.width(3.dp))
                        MessageStatusTick(
                            status = msg.status,
                            tint = if (isJumbo) Color.White else style.tick,
                            dangerTint = style.danger
                        )
                    }
                }
            }
        }
    }
}
