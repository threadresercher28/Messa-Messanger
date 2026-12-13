package com.example.data

import androidx.room.withTransaction
import com.example.crypto.SecretCrypto
import com.example.data.ble.BleTransport
import com.example.data.lan.LanPeerTransport
import com.example.data.local.AppSettings
import com.example.data.local.ChatEntity
import com.example.data.local.MediaStorage
import com.example.data.local.MessageEntity
import com.example.data.local.MessengerDao
import com.example.data.local.MessengerDatabase
import com.example.data.local.SavedAttachment
import com.example.data.local.SeenIdEntity
import com.example.data.network.IncomingNetMessage
import com.example.data.network.MessengerNetworkClient
import com.example.util.Formatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

class MessengerRepository(
    private val db: MessengerDatabase,
    private val dao: MessengerDao,
    private val network: MessengerNetworkClient,
    private val bleTransport: BleTransport,
    private val lanTransport: LanPeerTransport,
    private val mediaStorage: MediaStorage
) {
    companion object {
        const val SAVED_ID = "saved"
    }

    // Serializes all database read-modify-write allocations so message IDs never collide or overwrite each other
    private val dbMutex = Mutex()

    val chatsFlow: Flow<List<ChatEntity>> = dao.observeChats()
    val allMessagesFlow: Flow<List<MessageEntity>> = dao.observeAllMessages()

    suspend fun initialize() {
        dbMutex.withLock {
            dao.markStuckSendingAsError()
            ensureSavedChatLocked()
        }
    }

    suspend fun ensureSavedChat() {
        dbMutex.withLock {
            ensureSavedChatLocked()
        }
    }

    private suspend fun ensureSavedChatLocked() {
        if (dao.getChatById(SAVED_ID) == null) {
            dao.insertChatIfAbsent(
                ChatEntity(
                    id = SAVED_ID,
                    name = "Избранное",
                    kind = "saved",
                    avIndex = 5,
                    lastTs = 0L
                )
            )
        }
    }

    suspend fun createOrFindChat(name: String): ChatEntity = dbMutex.withLock {
        createOrFindChatLocked(name, "chat")
    }

    suspend fun createOrFindSecretChat(name: String, settings: AppSettings): ChatEntity = dbMutex.withLock {
        val trimmed = name.trim().removePrefix("@")
        val existing = dao.findChatByName(trimmed, "secret")
        if (existing != null) return@withLock existing

        var created = createOrFindChatLocked(trimmed, "secret")
        val (priv, pub) = SecretCrypto.dhGenerateKeypair()
        dao.updateSecretKeys(created.id, priv, pub, "", "")
        if (settings.secretDefaultSelfDestruct) {
            dao.updateSecretTtl(created.id, 60)
        }
        created = dao.getChatById(created.id) ?: created
        insertSysMessageLocked(created, "🔒 Создан секретный чат со сквозным E2E-шифрованием.")
        dao.getChatById(created.id) ?: created
    }

    suspend fun createOrFindGroup(
        name: String,
        members: List<String>,
        ownerNetworkId: String,
        isPublic: Boolean = true
    ): ChatEntity = dbMutex.withLock {
        val trimmed = name.trim()
        dao.findChatByName(trimmed, "group")?.let { existing ->
            if (isPublic && !existing.isPublic) {
                dao.updateChatPublic(existing.id, true)
                return@withLock dao.getChatById(existing.id) ?: existing.copy(isPublic = true)
            }
            return@withLock existing
        }
        val existingIds = dao.getAllChatsOnce().map { it.id }.toSet()
        var n = 1
        while ("group_$n" in existingIds) n++
        val cid = "group_$n"
        val chat = ChatEntity(
            id = cid,
            name = trimmed,
            kind = "group",
            avIndex = abs(trimmed.hashCode()) % 7,
            membersJson = ChatEntity.encodeList(members),
            owner = ownerNetworkId,
            isPublic = isPublic,
            lastTs = System.currentTimeMillis()
        )
        dao.insertChatIfAbsent(chat)
        chat
    }

    suspend fun createOrFindChannel(
        name: String,
        ownerNetworkId: String,
        isPublic: Boolean = true
    ): ChatEntity = dbMutex.withLock {
        val trimmed = name.trim()
        dao.findChatByName(trimmed, "channel")?.let { existing ->
            if (isPublic && !existing.isPublic) {
                dao.updateChatPublic(existing.id, true)
                return@withLock dao.getChatById(existing.id) ?: existing.copy(isPublic = true)
            }
            return@withLock existing
        }
        val existingIds = dao.getAllChatsOnce().map { it.id }.toSet()
        var n = 1
        while ("channel_$n" in existingIds) n++
        val cid = "channel_$n"
        val chat = ChatEntity(
            id = cid,
            name = trimmed,
            kind = "channel",
            avIndex = abs(trimmed.hashCode()) % 7,
            owner = ownerNetworkId,
            isPublic = isPublic,
            lastTs = System.currentTimeMillis()
        )
        dao.insertChatIfAbsent(chat)
        chat
    }

    suspend fun ensurePublicPresets() = dbMutex.withLock {
        val presets = listOf(
            ChatEntity(
                id = "pub_grp_general",
                name = "Общий чат",
                kind = "group",
                avIndex = 0,
                isPublic = true,
                description = "Публичная группа · открыта всем",
                lastTs = 0L
            ),
            ChatEntity(
                id = "pub_grp_dev",
                name = "Разработчики",
                kind = "group",
                avIndex = 1,
                isPublic = true,
                description = "Публичная группа · код и архитектура",
                lastTs = 0L
            ),
            ChatEntity(
                id = "pub_ch_news",
                name = "Новости проекта",
                kind = "channel",
                avIndex = 2,
                isPublic = true,
                description = "Канал · объявления и релизы",
                lastTs = 0L
            )
        )
        for (preset in presets) {
            if (dao.getChatById(preset.id) == null) {
                dao.insertChatIfAbsent(preset)
            }
        }
    }

    suspend fun createOrUpdateLanPeerChat(nick: String, ip: String, port: Int): ChatEntity = dbMutex.withLock {
        val chat = createOrFindChatLocked(nick, "chat")
        dao.updateChatLanEndpoint(chat.id, ip, port)
        dao.getChatById(chat.id) ?: chat.copy(lanIp = ip, lanPort = port)
    }

    private suspend fun createOrFindChatLocked(name: String, kind: String): ChatEntity {
        val trimmed = name.trim().removePrefix("@")
        dao.findChatByName(trimmed, kind)?.let { return it }
        val existingIds = dao.getAllChatsOnce().map { it.id }.toSet()
        var n = 1
        while ("${kind}_$n" in existingIds) n++
        val cid = "${kind}_$n"
        val chat = ChatEntity(
            id = cid,
            name = trimmed,
            kind = kind,
            avIndex = abs(trimmed.hashCode()) % 7,
            lastTs = System.currentTimeMillis()
        )
        dao.insertChatIfAbsent(chat)
        return chat
    }

    suspend fun markChatOpened(chatId: String): Int? = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock null
        val msgs = dao.getMessagesOnce(chatId)
        val latestId = msgs.lastOrNull()?.id ?: 0
        val prevLastRead = chat.lastReadId
        val unreadSepId = if (chat.unread > 0 && prevLastRead < latestId) prevLastRead else null
        dao.updateChatOpened(chatId, latestId)
        unreadSepId
    }

    suspend fun saveDraft(chatId: String, draft: String) = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock
        if (chat.draft != draft) {
            dao.updateChatDraft(chatId, draft)
        }
    }

    suspend fun toggleChatPinned(chatId: String) = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock
        dao.updateChatPinned(chatId, !chat.pinned)
    }

    suspend fun toggleChatMuted(chatId: String) = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock
        dao.updateChatMuted(chatId, !chat.muted)
    }

    suspend fun setChatUnread(chatId: String, unread: Boolean) = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock
        val msgs = dao.getMessagesOnce(chatId)
        val latest = msgs.lastOrNull()?.id ?: chat.lastReadId
        dao.updateChatUnread(
            chatId = chatId,
            unread = if (unread) 1 else 0,
            lastReadId = if (!unread) latest else chat.lastReadId
        )
    }

    suspend fun saveGroupSettings(
        chatId: String,
        name: String,
        description: String,
        onlyAdminsEdit: Boolean,
        onlyAdminsPin: Boolean,
        allowMedia: Boolean,
        myNetworkId: String
    ) = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock
        if (chat.kind !in listOf("group", "channel")) return@withLock
        val isOwner = (chat.owner.ifBlank { myNetworkId }) == myNetworkId
        val isAdmin = myNetworkId in chat.adminList()
        val canEditInfo = isOwner || isAdmin || !chat.onlyAdminsEdit

        val finalName = if (canEditInfo && name.trim().isNotEmpty()) name.trim() else chat.name
        val finalDesc = if (canEditInfo) description.trim() else chat.description
        val finalAdmEdit = if (isOwner) onlyAdminsEdit else chat.onlyAdminsEdit
        val finalAdmPin = if (isOwner) onlyAdminsPin else chat.onlyAdminsPin
        val finalAllowMedia = if (isOwner) allowMedia else chat.allowMedia

        dao.updateGroupSettings(
            chatId = chatId,
            name = finalName,
            description = finalDesc,
            onlyAdminsEdit = finalAdmEdit,
            onlyAdminsPin = finalAdmPin,
            allowMedia = finalAllowMedia
        )
    }

    suspend fun addGroupMember(chatId: String, memberRaw: String, myNetworkId: String): String? =
        dbMutex.withLock {
            val chat = dao.getChatById(chatId) ?: return@withLock null
            if (chat.kind != "group") return@withLock null
            val member = memberRaw.trim().removePrefix("@")
            if (member.isEmpty()) return@withLock null
            val members = chat.memberList()
            if (member == myNetworkId || member in members) {
                return@withLock "Этот пользователь уже состоит в группе."
            }
            val updated = members + member
            dao.updateGroupRoster(
                chatId = chatId,
                membersJson = ChatEntity.encodeList(updated),
                adminsJson = chat.adminsJson
            )
            insertSysMessageLocked(chat, "👤 $member добавлен(а) в группу")
            null
        }

    suspend fun toggleGroupAdmin(chatId: String, member: String) = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock
        if (chat.kind != "group") return@withLock
        val admins = chat.adminList().toMutableList()
        val text = if (member in admins) {
            admins.remove(member)
            "⬇ $member больше не администратор"
        } else {
            admins.add(member)
            "⭐ $member назначен(а) администратором"
        }
        dao.updateGroupRoster(
            chatId = chatId,
            membersJson = chat.membersJson,
            adminsJson = ChatEntity.encodeList(admins)
        )
        insertSysMessageLocked(chat, text)
    }

    suspend fun kickGroupMember(chatId: String, member: String) = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock
        if (chat.kind != "group") return@withLock
        val members = chat.memberList().filter { it != member }
        val admins = chat.adminList().filter { it != member }
        dao.updateGroupRoster(
            chatId = chatId,
            membersJson = ChatEntity.encodeList(members),
            adminsJson = ChatEntity.encodeList(admins)
        )
        insertSysMessageLocked(chat, "🚫 $member исключён(а) из группы")
    }

    suspend fun clearChatHistory(chatId: String) = dbMutex.withLock {
        dao.getChatById(chatId) ?: return@withLock
        dao.deleteMessagesForChat(chatId)
        dao.resetChatAfterClear(chatId)
    }

    suspend fun deleteChat(chatId: String) = dbMutex.withLock {
        dao.deleteChat(chatId)
        if (chatId == SAVED_ID) {
            ensureSavedChatLocked()
        }
    }

    suspend fun clearAllData() = dbMutex.withLock {
        dao.clearAllChatsAndMessages()
        ensureSavedChatLocked()
    }

    suspend fun toggleReaction(chatId: String, msgId: Int, reaction: String) = dbMutex.withLock {
        val msg = dao.getMessageById(chatId, msgId) ?: return@withLock
        if (msg.kind == "sys") return@withLock
        val next = if (msg.reaction == reaction) "" else reaction
        dao.updateMessageReaction(chatId, msgId, next)
    }

    suspend fun togglePinnedMessage(
        chatId: String,
        msgId: Int?,
        myNetworkId: String
    ): String? = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock null
        if (chat.kind == "group" && chat.onlyAdminsPin) {
            val isOwner = chat.owner.ifBlank { myNetworkId } == myNetworkId
            val isAdmin = myNetworkId in chat.adminList()
            if (!isOwner && !isAdmin) {
                return@withLock "Только администраторы могут закреплять сообщения."
            }
        }
        val next = if (msgId == null || chat.pinnedMsgId == msgId) null else msgId
        dao.updateChatPinnedMsg(chatId, next)
        null
    }

    suspend fun editMessage(chatId: String, msgId: Int, newText: String) = dbMutex.withLock {
        val msg = dao.getMessageById(chatId, msgId) ?: return@withLock
        val trimmed = newText.replace("\u0000", "").trimEnd()
        if (trimmed.isNotBlank() && msg.text != trimmed) {
            dao.updateMessageText(chatId, msgId, trimmed)
        }
    }

    suspend fun deleteMessage(chatId: String, msgId: Int) = dbMutex.withLock {
        val chat = dao.getChatById(chatId) ?: return@withLock
        dao.deleteMessage(chatId, msgId)
        if (chat.pinnedMsgId == msgId) {
            dao.updateChatPinnedMsg(chatId, null)
        }
    }

    suspend fun setSecretTtlAndNotify(
        chatId: String,
        ttlSeconds: Int,
        settings: AppSettings
    ) {
        val (chat, ctrlMsg) = dbMutex.withLock {
            var chat = dao.getChatById(chatId) ?: return
            if (chat.kind != "secret") return
            dao.updateSecretTtl(chatId, ttlSeconds)
            chat = dao.getChatById(chatId) ?: chat
            val sysTxt = if (ttlSeconds <= 0) {
                "⏱ Таймер самоуничтожения выключен."
            } else {
                "⏱ Установлен таймер самоуничтожения: ${Formatters.formatTtl(ttlSeconds)}."
            }
            insertSysMessageLocked(chat, sysTxt)
            chat = dao.getChatById(chatId) ?: chat
            val ctrl = buildMessageLocked(
                chat = chat,
                kind = "out",
                text = "[TTL:$ttlSeconds]",
                status = "sending"
            )
            // Control message isn't shown in local chat list, only sent over wire
            chat to ctrl
        }
        deliverMessage(chat, ctrlMsg, settings, persistStatus = false, controlTtl = ttlSeconds)
    }

    suspend fun tickExpiredMessages(): Int = dbMutex.withLock {
        val now = System.currentTimeMillis()
        val expired = dao.getExpiredMessages(now)
        if (expired.isEmpty()) return@withLock 0
        for (m in expired) {
            val path = m.filePath
            if (!path.isNullOrBlank()) {
                try {
                    File(path).delete()
                } catch (_: Exception) {
                }
            }
        }
        val deleted = dao.deleteExpiredMessages(now)
        for (cid in expired.map { it.chatId }.distinct()) {
            val chat = dao.getChatById(cid)
            if (chat?.pinnedMsgId != null && dao.getMessageById(cid, chat.pinnedMsgId) == null) {
                dao.updateChatPinnedMsg(cid, null)
            }
        }
        deleted
    }

    suspend fun sendTextMessage(
        chatId: String,
        text: String,
        replyToId: Int?,
        settings: AppSettings
    ): MessageEntity? {
        val cleanText = text.replace("\u0000", "").trimEnd()
        if (cleanText.isBlank()) return null

        val (chat, msg, isLocalOnly) = dbMutex.withLock {
            var chat = dao.getChatById(chatId) ?: return null
            val hasLan = lanTransport.getPeerEndpoint(chat.name) != null || chat.lanIp.isNotBlank()
            val canAttemptSend = settings.netMode || settings.bleMode || hasLan
            val localOnly = chat.kind in listOf("saved", "channel") ||
                (chat.kind == "group" && chat.memberList().filter { it != settings.networkId }.isEmpty())
            if (!localOnly && !canAttemptSend) return null
            if (chat.kind == "secret") {
                chat = ensureSecretKeysLocked(chat)
            }
            val replyMsg = replyToId?.let { dao.getMessageById(chatId, it) }
            val allocated = db.withTransaction {
                val maxId = dao.getMaxMessageId(chatId)
                val nextId = maxOf(chat.nextMsgId, maxId + 1)
                val built = buildMessageLocked(
                    chat = chat.copy(nextMsgId = nextId),
                    kind = "out",
                    text = cleanText,
                    reply = replyMsg,
                    status = if (localOnly) "read" else "sending"
                )
                dao.insertMessage(built)
                dao.updateChatAfterOutgoing(
                    chatId = chatId,
                    nextMsgId = built.id + 1,
                    draft = "",
                    lastTs = System.currentTimeMillis(),
                    lastReadId = built.id
                )
                built
            }
            Triple(chat, allocated, localOnly)
        }

        if (!isLocalOnly) {
            val (ok, via) = deliverMessage(chat, msg, settings, persistStatus = true)
            return msg.copy(status = if (ok) "sent" else "error", via = via)
        }
        return msg
    }

    suspend fun sendAttachments(
        chatId: String,
        attachments: List<SavedAttachment>,
        replyToId: Int?,
        settings: AppSettings
    ): Boolean {
        val pairs = mutableListOf<Triple<ChatEntity, MessageEntity, Boolean>>()

        dbMutex.withLock {
            var chat = dao.getChatById(chatId) ?: return false
            val hasLan = lanTransport.getPeerEndpoint(chat.name) != null || chat.lanIp.isNotBlank()
            val canAttemptSend = settings.netMode || settings.bleMode || hasLan
            val localOnly = chat.kind in listOf("saved", "channel") ||
                (chat.kind == "group" && chat.memberList().filter { it != settings.networkId }.isEmpty())
            if (!localOnly && !canAttemptSend) return false
            if (chat.kind == "secret") {
                chat = ensureSecretKeysLocked(chat)
            }
            var replyMsg = replyToId?.let { dao.getMessageById(chatId, it) }
            db.withTransaction {
                for (att in attachments) {
                    val maxId = dao.getMaxMessageId(chatId)
                    val nextId = maxOf(chat.nextMsgId, maxId + 1)
                    val built = buildMessageLocked(
                        chat = chat.copy(nextMsgId = nextId),
                        kind = "out",
                        text = "",
                        reply = replyMsg,
                        attachment = att,
                        status = if (localOnly) "read" else "sending"
                    )
                    dao.insertMessage(built)
                    dao.updateChatAfterOutgoing(
                        chatId = chatId,
                        nextMsgId = built.id + 1,
                        draft = chat.draft,
                        lastTs = System.currentTimeMillis(),
                        lastReadId = built.id
                    )
                    chat = chat.copy(nextMsgId = built.id + 1)
                    pairs.add(Triple(chat, built, localOnly))
                    replyMsg = null
                }
            }
        }

        var allOk = true
        for ((chat, msg, localOnly) in pairs) {
            if (!localOnly) {
                val (ok, _) = deliverMessage(chat, msg, settings, persistStatus = true)
                allOk = allOk && ok
            }
        }
        return allOk
    }

    suspend fun forwardMessage(
        sourceChatId: String,
        sourceMsgId: Int,
        targetChatId: String,
        settings: AppSettings
    ): Boolean {
        val (targetChat, fwdMsg, localOnly) = dbMutex.withLock {
            val srcChat = dao.getChatById(sourceChatId) ?: return false
            if (srcChat.kind == "secret") return false
            val srcMsg = dao.getMessageById(sourceChatId, sourceMsgId) ?: return false
            val targetChat = dao.getChatById(targetChatId) ?: return false
            if (targetChat.kind == "secret") return false
            val hasLan = lanTransport.getPeerEndpoint(targetChat.name) != null || targetChat.lanIp.isNotBlank()
            val canAttemptSend = settings.netMode || settings.bleMode || hasLan
            val localOnly = targetChat.kind in listOf("saved", "channel") ||
                (targetChat.kind == "group" && targetChat.memberList().filter { it != settings.networkId }.isEmpty())
            if (!localOnly && !canAttemptSend) return false

            val author = srcMsg.forwardedFrom.ifBlank {
                if (srcMsg.kind == "out") settings.displayName
                else srcMsg.sender.ifBlank { srcChat.name }
            }
            val attachment = if (srcMsg.fileName != null && srcMsg.filePath != null) {
                SavedAttachment(
                    name = srcMsg.fileName,
                    path = srcMsg.filePath,
                    size = srcMsg.fileSize,
                    mime = srcMsg.fileMime ?: "application/octet-stream"
                )
            } else null

            val built = db.withTransaction {
                val maxId = dao.getMaxMessageId(targetChatId)
                val nextId = maxOf(targetChat.nextMsgId, maxId + 1)
                val msg = buildMessageLocked(
                    chat = targetChat.copy(nextMsgId = nextId),
                    kind = "out",
                    text = srcMsg.text,
                    forwardedFrom = author,
                    attachment = attachment,
                    status = if (localOnly) "read" else "sending"
                )
                dao.insertMessage(msg)
                dao.updateChatAfterOutgoing(
                    chatId = targetChatId,
                    nextMsgId = msg.id + 1,
                    draft = targetChat.draft,
                    lastTs = System.currentTimeMillis(),
                    lastReadId = msg.id
                )
                msg
            }
            Triple(targetChat, built, localOnly)
        }

        if (!localOnly) {
            val (ok, _) = deliverMessage(targetChat, fwdMsg, settings, persistStatus = true)
            return ok
        }
        return true
    }

    suspend fun retryMessage(chatId: String, msgId: Int, settings: AppSettings): Boolean {
        val (chat, msg) = dbMutex.withLock {
            var chat = dao.getChatById(chatId) ?: return false
            val msg = dao.getMessageById(chatId, msgId) ?: return false
            val hasLan = lanTransport.getPeerEndpoint(chat.name) != null || chat.lanIp.isNotBlank()
            val canAttemptSend = settings.netMode || settings.bleMode || hasLan
            if (chat.kind !in listOf("saved", "channel") && !canAttemptSend) return false
            if (chat.kind == "secret") {
                chat = ensureSecretKeysLocked(chat)
            }
            dao.updateMessageStatus(chatId, msgId, "sending", "")
            chat to msg
        }
        val (ok, _) = deliverMessage(chat, msg, settings, persistStatus = true)
        return ok
    }

    private suspend fun deliverMessage(
        chat: ChatEntity,
        msg: MessageEntity,
        settings: AppSettings,
        persistStatus: Boolean,
        controlTtl: Int? = null
    ): Pair<Boolean, String> {
        if (chat.kind in listOf("saved", "channel")) {
            if (persistStatus) {
                dbMutex.withLock { dao.updateMessageStatus(chat.id, msg.id, "read", "") }
            }
            return true to ""
        }
        val targets = if (chat.kind == "group") {
            chat.memberList().filter { it != settings.networkId }
        } else {
            listOf(chat.name)
        }
        if (targets.isEmpty()) {
            if (persistStatus) {
                dbMutex.withLock { dao.updateMessageStatus(chat.id, msg.id, "sent", "") }
            }
            return true to ""
        }

        val secretBytes = if (chat.kind == "secret") secretKeyBytes(chat, settings) else null
        var allOk = true
        val vias = mutableSetOf<String>()

        for (target in targets) {
            val (ok, via) = deliverOneTarget(
                target = target,
                chat = chat,
                msg = msg,
                settings = settings,
                secretKeyBytes = secretBytes,
                controlTtl = controlTtl
            )
            allOk = allOk && ok
            if (ok && via.isNotEmpty()) vias.add(via)
        }

        val finalVia = when {
            allOk && vias == setOf("lan") -> "lan"
            allOk && vias == setOf("ble") -> "ble"
            else -> ""
        }
        if (persistStatus) {
            dbMutex.withLock {
                dao.updateMessageStatus(
                    chatId = chat.id,
                    msgId = msg.id,
                    status = if (allOk) "sent" else "error",
                    via = finalVia
                )
            }
        }
        return allOk to finalVia
    }

    private suspend fun deliverOneTarget(
        target: String,
        chat: ChatEntity,
        msg: MessageEntity,
        settings: AppSettings,
        secretKeyBytes: ByteArray?,
        controlTtl: Int?
    ): Pair<Boolean, String> {
        // 1. Direct LAN peer-to-peer delivery if reachable
        val discoveredLan = lanTransport.getPeerEndpoint(target)
        val lanIp = discoveredLan?.ip ?: chat.lanIp.takeIf { chat.kind != "group" && it.isNotBlank() }
        val lanPort = discoveredLan?.port ?: chat.lanPort.takeIf { it > 0 } ?: LanPeerTransport.LAN_TCP_PORT
        if (!lanIp.isNullOrBlank()) {
            val lanPayload = network.buildDeliveryJson(
                settings = settings,
                chat = chat,
                msg = msg,
                target = target,
                maxFileBytes = MessengerNetworkClient.MAX_NET_FILE_BYTES,
                secretKeyBytes = secretKeyBytes,
                controlTtl = controlTtl
            )
            val sentLan = try {
                lanTransport.sendPacket(
                    targetNick = target,
                    packet = JSONObject(lanPayload),
                    explicitIp = lanIp,
                    explicitPort = lanPort
                )
            } catch (_: Exception) {
                false
            }
            if (sentLan) {
                return true to "lan"
            }
        }

        // 2. Bluetooth LE direct delivery
        val bleAddr = if (settings.bleMode) bleTransport.findAddressFor(target) else null
        if (bleAddr != null) {
            val blePayload = network.buildDeliveryJson(
                settings = settings,
                chat = chat,
                msg = msg,
                target = target,
                maxFileBytes = BleTransport.MAX_BLE_FILE_BYTES,
                secretKeyBytes = secretKeyBytes,
                controlTtl = controlTtl
            )
            if (bleTransport.sendJson(bleAddr, blePayload)) {
                return true to "ble"
            }
        }

        // 3. HTTP / HTTPS fallback via server
        if (!settings.netMode) return false to ""

        val netPayload = network.buildDeliveryJson(
            settings = settings,
            chat = chat,
            msg = msg,
            target = target,
            maxFileBytes = MessengerNetworkClient.MAX_NET_FILE_BYTES,
            secretKeyBytes = secretKeyBytes,
            controlTtl = controlTtl
        )
        val ok = network.postJson(settings.serverAddr, netPayload, settings.token)
        return ok to if (ok) "http" else ""
    }

    data class PollResult(
        val netOk: Boolean,
        val unauthorized: Boolean = false,
        val newIncoming: List<Pair<ChatEntity, MessageEntity>> = emptyList(),
        val callSignals: List<JSONObject> = emptyList(),
        val callAudio: List<Pair<String, String>> = emptyList()
    )

    suspend fun pollUpdates(
        settings: AppSettings,
        activeChatId: String?
    ): PollResult {
        val resp = network.fetchUpdates(settings.serverAddr, settings.networkId, settings.token)
            ?: return PollResult(netOk = false)
        if (resp.unauthorized) {
            return PollResult(netOk = false, unauthorized = true)
        }

        val receivedPairs = mutableListOf<Pair<ChatEntity, MessageEntity>>()
        for (item in resp.messages) {
            val pair = ingestIncoming(item, settings, activeChatId, via = "")
            if (pair != null) receivedPairs.add(pair)
        }
        return PollResult(
            netOk = true,
            unauthorized = false,
            newIncoming = receivedPairs,
            callSignals = resp.callSignals,
            callAudio = resp.callAudio
        )
    }

    suspend fun ingestBleJson(
        jsonText: String,
        settings: AppSettings,
        activeChatId: String?
    ): Pair<ChatEntity, MessageEntity>? {
        val obj = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            return null
        }
        val item = MessengerNetworkClient.parseIncomingJson(obj)
        if (item.to.isNotBlank() && !item.to.equals(settings.networkId, ignoreCase = true)) return null
        return ingestIncoming(item, settings, activeChatId, via = "ble")
    }

    suspend fun ingestLanJson(
        obj: JSONObject,
        ip: String,
        settings: AppSettings,
        activeChatId: String?
    ): Pair<ChatEntity, MessageEntity>? {
        val item = MessengerNetworkClient.parseIncomingJson(obj)
        if (item.to.isNotBlank() && !item.to.equals(settings.networkId, ignoreCase = true)) return null
        val peerPort = obj.optInt("tcp_port", LanPeerTransport.LAN_TCP_PORT)
            .takeIf { it > 0 } ?: LanPeerTransport.LAN_TCP_PORT
        val pair = ingestIncoming(item, settings, activeChatId, via = "lan")
        if (pair != null && ip.isNotBlank()) {
            dbMutex.withLock {
                dao.updateChatLanEndpoint(pair.first.id, ip, peerPort)
            }
        }
        return pair
    }

    private suspend fun ingestIncoming(
        m: IncomingNetMessage,
        settings: AppSettings,
        activeChatId: String?,
        via: String
    ): Pair<ChatEntity, MessageEntity>? {
        val sender = m.from
        if (sender in settings.blockedUsers) return null

        // Decode file off-lock if needed later (we decode inside or after checking key)
        return dbMutex.withLock {
            if (m.gid.isNotBlank()) {
                if (dao.isSeen(m.gid)) return@withLock null
                dao.insertSeen(SeenIdEntity(gid = m.gid))
                dao.trimSeen(3000)
            }

            var chat: ChatEntity = when {
                !m.group.isNullOrBlank() -> {
                    val existing = dao.findChatByName(m.group, "group")
                    if (existing != null) existing else {
                        if (settings.privGroups == "contacts" && dao.findChatByName(sender, "chat") == null) {
                            return@withLock null
                        }
                        val members = m.members.filter { it != settings.networkId }.ifEmpty { listOf(sender) }
                        val created = createOrFindGroupLocked(m.group, members, m.owner.ifBlank { sender })
                        if (m.owner.isNotBlank() || m.admins.isNotEmpty() || m.description.isNotBlank()) {
                            dao.updateGroupMetadata(
                                chatId = created.id,
                                owner = m.owner.ifBlank { created.owner },
                                adminsJson = ChatEntity.encodeList(m.admins),
                                description = m.description
                            )
                        }
                        dao.getChatById(created.id) ?: created
                    }
                }
                m.isSecret -> {
                    if (sender == settings.networkId) return@withLock null
                    val existing = dao.findChatByName(sender, "secret")
                    var c = if (existing != null) existing else {
                        val created = createOrFindChatLocked(sender, "secret")
                        val (priv, pub) = SecretCrypto.dhGenerateKeypair()
                        dao.updateSecretKeys(created.id, priv, pub, "", "")
                        val loaded = dao.getChatById(created.id) ?: created
                        insertSysMessageLocked(loaded, "🔒 Собеседник начал секретный чат.")
                        dao.getChatById(created.id) ?: loaded
                    }
                    if (!m.dhPub.isNullOrBlank()) {
                        c = completeSecretDhLocked(c, m.dhPub)
                    }
                    if (m.controlTtl != null) {
                        val sec = m.controlTtl
                        dao.updateSecretTtl(c.id, sec)
                        val txt = if (sec <= 0) {
                            "⏱ Собеседник выключил таймер самоуничтожения."
                        } else {
                            "⏱ Собеседник установил таймер: ${Formatters.formatTtl(sec)}."
                        }
                        c = dao.getChatById(c.id) ?: c
                        insertSysMessageLocked(c, txt)
                        return@withLock null
                    }
                    c
                }
                else -> {
                    if (sender == settings.networkId) return@withLock null
                    createOrFindChatLocked(sender, "chat")
                }
            }

            var text = m.text
            val secretBytes = if (chat.kind == "secret") secretKeyBytes(chat, settings) else null
            if (m.isSecret && !m.e2eText.isNullOrBlank() && secretBytes != null) {
                text = try {
                    SecretCrypto.e2eDecrypt(secretBytes, m.e2eText)
                } catch (e: Exception) {
                    "[Ошибка расшифровки E2E: ${e.message}]"
                }
            }

            var attachment: SavedAttachment? = null
            if (!m.fileName.isNullOrBlank() && (!m.fileDataBase64.isNullOrBlank() || !m.e2eFile.isNullOrBlank())) {
                val b64Payload = if (m.isSecret && !m.e2eFile.isNullOrBlank() && secretBytes != null) {
                    try {
                        SecretCrypto.e2eDecrypt(secretBytes, m.e2eFile)
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    m.fileDataBase64
                }
                if (!b64Payload.isNullOrBlank()) {
                    attachment = mediaStorage.saveBase64File(m.fileName, b64Payload)
                }
            }

            if (text.isBlank() && attachment == null) return@withLock null

            val now = System.currentTimeMillis()
            val senderInGroup = if (chat.kind == "group") sender else ""
            val isActive = chat.id == activeChatId

            val insertedMsg = db.withTransaction {
                val maxId = dao.getMaxMessageId(chat.id)
                val nextId = maxOf(chat.nextMsgId, maxId + 1)
                val msg = buildMessageLocked(
                    chat = chat.copy(nextMsgId = nextId),
                    kind = "in",
                    text = text,
                    sender = senderInGroup,
                    attachment = attachment,
                    forwardedFrom = m.forwardedFrom,
                    explicitQuote = m.quote,
                    explicitQuoteAuthor = m.quoteAuthor,
                    status = "read",
                    via = via
                )
                dao.insertMessage(msg)
                dao.updateChatAfterIncoming(
                    chatId = chat.id,
                    nextMsgId = msg.id + 1,
                    lastTs = now,
                    lastSeen = now,
                    lastReadId = if (isActive) msg.id else chat.lastReadId,
                    unread = if (isActive) chat.unread else chat.unread + 1,
                    peerUsername = sender,
                    peerBio = m.fromBio.ifBlank { chat.peerBio }
                )
                msg
            }
            chat = dao.getChatById(chat.id) ?: chat
            chat to insertedMsg
        }
    }

    private suspend fun createOrFindGroupLocked(
        name: String,
        members: List<String>,
        ownerNetworkId: String
    ): ChatEntity {
        val trimmed = name.trim()
        dao.findChatByName(trimmed, "group")?.let { return it }
        val existingIds = dao.getAllChatsOnce().map { it.id }.toSet()
        var n = 1
        while ("group_$n" in existingIds) n++
        val cid = "group_$n"
        val chat = ChatEntity(
            id = cid,
            name = trimmed,
            kind = "group",
            avIndex = abs(trimmed.hashCode()) % 7,
            membersJson = ChatEntity.encodeList(members),
            owner = ownerNetworkId,
            lastTs = System.currentTimeMillis()
        )
        dao.insertChatIfAbsent(chat)
        return chat
    }

    private suspend fun ensureSecretKeysLocked(chat: ChatEntity): ChatEntity {
        if (chat.dhPriv.isNotBlank() && chat.dhPub.isNotBlank()) return chat
        val (priv, pub) = SecretCrypto.dhGenerateKeypair()
        dao.updateSecretKeys(chat.id, priv, pub, chat.peerDhPub, chat.sharedKey)
        return dao.getChatById(chat.id) ?: chat.copy(dhPriv = priv, dhPub = pub)
    }

    private suspend fun completeSecretDhLocked(chat: ChatEntity, peerPub: String): ChatEntity {
        val ensured = ensureSecretKeysLocked(chat)
        if (ensured.peerDhPub == peerPub && ensured.sharedKey.isNotBlank()) return ensured
        return try {
            val sk = SecretCrypto.dhSharedSecret(ensured.dhPriv, peerPub)
            val skHex = sk.joinToString("") { "%02x".format(it) }
            dao.updateSecretKeys(ensured.id, ensured.dhPriv, ensured.dhPub, peerPub, skHex)
            dao.getChatById(ensured.id) ?: ensured.copy(peerDhPub = peerPub, sharedKey = skHex)
        } catch (_: Exception) {
            ensured
        }
    }

    fun secretKeyBytes(chat: ChatEntity, settings: AppSettings): ByteArray {
        if (chat.sharedKey.isNotBlank()) {
            try {
                return chat.sharedKey.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            } catch (_: Exception) {
            }
        }
        return SecretCrypto.fallbackSecretKey(settings.networkId, chat.name)
    }

    private suspend fun insertSysMessageLocked(chat: ChatEntity, text: String) {
        db.withTransaction {
            val maxId = dao.getMaxMessageId(chat.id)
            val nextId = maxOf(chat.nextMsgId, maxId + 1)
            val msg = buildMessageLocked(
                chat = chat.copy(nextMsgId = nextId),
                kind = "sys",
                text = text,
                status = "read"
            )
            dao.insertMessage(msg)
            dao.updateChatSysMessage(chat.id, msg.id + 1, System.currentTimeMillis())
        }
    }

    suspend fun getExportSnapshot(): Pair<List<ChatEntity>, Map<String, List<MessageEntity>>> {
        val chats = dao.getAllChatsOnce()
        val map = chats.associate { it.id to dao.getMessagesOnce(it.id) }
        return chats to map
    }

    private fun buildMessageLocked(
        chat: ChatEntity,
        kind: String,
        text: String,
        reply: MessageEntity? = null,
        forwardedFrom: String = "",
        sender: String = "",
        attachment: SavedAttachment? = null,
        explicitQuote: String = "",
        explicitQuoteAuthor: String = "",
        status: String = "sent",
        via: String = ""
    ): MessageEntity {
        val now = Date()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val quoteText = if (reply != null) previewText(reply).take(120) else explicitQuote
        val quoteAuthor = if (reply != null) {
            if (reply.kind == "out") "Вы" else reply.sender.ifBlank { chat.name }
        } else {
            explicitQuoteAuthor
        }
        val ttlSec = if (chat.kind == "secret" && kind != "sys") chat.ttl else 0
        val expiresAt = if (ttlSec > 0) System.currentTimeMillis() + ttlSec * 1000L else 0L

        return MessageEntity(
            chatId = chat.id,
            id = chat.nextMsgId,
            gid = UUID.randomUUID().toString().replace("-", ""),
            kind = kind,
            text = text,
            time = timeFmt.format(now),
            date = dateFmt.format(now),
            quote = quoteText,
            quoteAuthor = quoteAuthor,
            replyId = reply?.id,
            edited = false,
            forwarded = forwardedFrom.isNotBlank(),
            forwardedFrom = forwardedFrom,
            sender = sender,
            reaction = "",
            fileName = attachment?.name,
            filePath = attachment?.path,
            fileSize = attachment?.size ?: 0L,
            fileMime = attachment?.mime,
            status = status,
            via = via,
            expiresAt = expiresAt
        )
    }

    fun previewText(m: MessageEntity): String = Formatters.previewText(m)
}
