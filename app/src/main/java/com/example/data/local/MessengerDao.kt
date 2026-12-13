package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MessengerDao {

    @Query("SELECT * FROM chats ORDER BY pinned DESC, lastTs DESC")
    fun observeChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY id ASC")
    fun observeMessages(chatId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages ORDER BY chatId ASC, id ASC")
    fun observeAllMessages(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM chats")
    suspend fun getAllChatsOnce(): List<ChatEntity>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    suspend fun getChatById(chatId: String): ChatEntity?

    @Query("SELECT * FROM chats WHERE name = :name AND kind = :kind LIMIT 1")
    suspend fun findChatByName(name: String, kind: String): ChatEntity?

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY id ASC")
    suspend fun getMessagesOnce(chatId: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE chatId = :chatId AND id = :msgId LIMIT 1")
    suspend fun getMessageById(chatId: String, msgId: Int): MessageEntity?

    @Query("SELECT COALESCE(MAX(id), 0) FROM messages WHERE chatId = :chatId")
    suspend fun getMaxMessageId(chatId: String): Int

    // IMPORTANT: Never use OnConflictStrategy.REPLACE on chats!
    // REPLACE deletes the chat row first, which triggers ForeignKey.CASCADE and wipes messages.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChatIfAbsent(chat: ChatEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMessage(message: MessageEntity)

    @Query("UPDATE chats SET draft = :draft WHERE id = :chatId")
    suspend fun updateChatDraft(chatId: String, draft: String)

    @Query("UPDATE chats SET lastReadId = :lastReadId, unread = 0 WHERE id = :chatId")
    suspend fun updateChatOpened(chatId: String, lastReadId: Int)

    @Query("UPDATE chats SET pinned = :pinned WHERE id = :chatId")
    suspend fun updateChatPinned(chatId: String, pinned: Boolean)

    @Query("UPDATE chats SET muted = :muted WHERE id = :chatId")
    suspend fun updateChatMuted(chatId: String, muted: Boolean)

    @Query("UPDATE chats SET unread = :unread, lastReadId = :lastReadId WHERE id = :chatId")
    suspend fun updateChatUnread(chatId: String, unread: Int, lastReadId: Int)

    @Query("UPDATE chats SET pinnedMsgId = :pinnedMsgId WHERE id = :chatId")
    suspend fun updateChatPinnedMsg(chatId: String, pinnedMsgId: Int?)

    @Query(
        "UPDATE chats SET nextMsgId = :nextMsgId, draft = :draft, lastTs = :lastTs, lastReadId = :lastReadId " +
            "WHERE id = :chatId"
    )
    suspend fun updateChatAfterOutgoing(
        chatId: String,
        nextMsgId: Int,
        draft: String,
        lastTs: Long,
        lastReadId: Int
    )

    @Query(
        "UPDATE chats SET nextMsgId = :nextMsgId, lastTs = :lastTs, lastSeen = :lastSeen, " +
            "lastReadId = :lastReadId, unread = :unread, peerUsername = :peerUsername, peerBio = :peerBio " +
            "WHERE id = :chatId"
    )
    suspend fun updateChatAfterIncoming(
        chatId: String,
        nextMsgId: Int,
        lastTs: Long,
        lastSeen: Long,
        lastReadId: Int,
        unread: Int,
        peerUsername: String,
        peerBio: String
    )

    @Query("UPDATE chats SET nextMsgId = :nextMsgId, lastTs = :lastTs WHERE id = :chatId")
    suspend fun updateChatSysMessage(chatId: String, nextMsgId: Int, lastTs: Long)

    @Query(
        "UPDATE chats SET name = :name, description = :description, " +
            "onlyAdminsEdit = :onlyAdminsEdit, onlyAdminsPin = :onlyAdminsPin, allowMedia = :allowMedia " +
            "WHERE id = :chatId"
    )
    suspend fun updateGroupSettings(
        chatId: String,
        name: String,
        description: String,
        onlyAdminsEdit: Boolean,
        onlyAdminsPin: Boolean,
        allowMedia: Boolean
    )

    @Query("UPDATE chats SET membersJson = :membersJson, adminsJson = :adminsJson WHERE id = :chatId")
    suspend fun updateGroupRoster(chatId: String, membersJson: String, adminsJson: String)

    @Query(
        "UPDATE chats SET owner = :owner, adminsJson = :adminsJson, description = :description " +
            "WHERE id = :chatId"
    )
    suspend fun updateGroupMetadata(chatId: String, owner: String, adminsJson: String, description: String)

    @Query(
        "UPDATE chats SET dhPriv = :dhPriv, dhPub = :dhPub, peerDhPub = :peerDhPub, sharedKey = :sharedKey " +
            "WHERE id = :chatId"
    )
    suspend fun updateSecretKeys(
        chatId: String,
        dhPriv: String,
        dhPub: String,
        peerDhPub: String,
        sharedKey: String
    )

    @Query("UPDATE chats SET ttl = :ttl WHERE id = :chatId")
    suspend fun updateSecretTtl(chatId: String, ttl: Int)

    @Query("UPDATE chats SET isPublic = :isPublic WHERE id = :chatId")
    suspend fun updateChatPublic(chatId: String, isPublic: Boolean)

    @Query("UPDATE chats SET lanIp = :lanIp, lanPort = :lanPort WHERE id = :chatId")
    suspend fun updateChatLanEndpoint(chatId: String, lanIp: String, lanPort: Int)

    @Query("UPDATE chats SET pinnedMsgId = NULL, unread = 0 WHERE id = :chatId")
    suspend fun resetChatAfterClear(chatId: String)

    @Query("UPDATE messages SET status = :status, via = :via WHERE chatId = :chatId AND id = :msgId")
    suspend fun updateMessageStatus(chatId: String, msgId: Int, status: String, via: String)

    @Query("UPDATE messages SET text = :text, edited = 1 WHERE chatId = :chatId AND id = :msgId")
    suspend fun updateMessageText(chatId: String, msgId: Int, text: String)

    @Query("UPDATE messages SET reaction = :reaction WHERE chatId = :chatId AND id = :msgId")
    suspend fun updateMessageReaction(chatId: String, msgId: Int, reaction: String)

    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun deleteChat(chatId: String)

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun deleteMessagesForChat(chatId: String)

    @Query("DELETE FROM messages WHERE chatId = :chatId AND id = :msgId")
    suspend fun deleteMessage(chatId: String, msgId: Int)

    @Query("SELECT * FROM messages WHERE expiresAt > 0 AND expiresAt <= :nowMillis")
    suspend fun getExpiredMessages(nowMillis: Long): List<MessageEntity>

    @Query("DELETE FROM messages WHERE expiresAt > 0 AND expiresAt <= :nowMillis")
    suspend fun deleteExpiredMessages(nowMillis: Long): Int

    @Query("UPDATE messages SET status = 'error' WHERE status = 'sending'")
    suspend fun markStuckSendingAsError()

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM chats")
    suspend fun deleteAllChats()

    @Transaction
    suspend fun clearAllChatsAndMessages() {
        deleteAllMessages()
        deleteAllChats()
    }

    @Query("SELECT EXISTS(SELECT 1 FROM seen_ids WHERE gid = :gid)")
    suspend fun isSeen(gid: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSeen(entity: SeenIdEntity)

    @Query(
        "DELETE FROM seen_ids WHERE gid NOT IN " +
            "(SELECT gid FROM seen_ids ORDER BY insertedAt DESC LIMIT :keepLimit)"
    )
    suspend fun trimSeen(keepLimit: Int = 3000)
}
