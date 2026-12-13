package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String, // "saved", "chat", "group", "channel", "secret"
    val avIndex: Int = 0,
    val unread: Int = 0,
    val membersJson: String = "[]",
    val adminsJson: String = "[]",
    val owner: String = "",
    val description: String = "",
    val isPublic: Boolean = false,
    val onlyAdminsEdit: Boolean = false,
    val onlyAdminsPin: Boolean = false,
    val allowMedia: Boolean = true,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val draft: String = "",
    val lastReadId: Int = 0,
    val lastTs: Long = 0L,
    val lastSeen: Long = 0L,
    val pinnedMsgId: Int? = null,
    val nextMsgId: Int = 1,
    val peerUsername: String = "",
    val peerBio: String = "",
    val ttl: Int = 0,
    val dhPriv: String = "",
    val dhPub: String = "",
    val peerDhPub: String = "",
    val sharedKey: String = "",
    val lanIp: String = "",
    val lanPort: Int = 0
) {
    fun memberList(): List<String> = decodeJsonList(membersJson)
    fun adminList(): List<String> = decodeJsonList(adminsJson)

    companion object {
        fun encodeList(items: List<String>): String {
            val arr = JSONArray()
            items.forEach { arr.put(it) }
            return arr.toString()
        }

        private fun decodeJsonList(json: String): List<String> = try {
            val arr = JSONArray(json)
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

@Entity(
    tableName = "messages",
    primaryKeys = ["chatId", "id"],
    foreignKeys = [
        ForeignKey(
            entity = ChatEntity::class,
            parentColumns = ["id"],
            childColumns = ["chatId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("chatId"), Index("gid")]
)
data class MessageEntity(
    val chatId: String,
    val id: Int,
    val gid: String,
    val kind: String, // "in", "out", "sys"
    val text: String = "",
    val time: String = "",
    val date: String = "",
    val quote: String = "",
    val quoteAuthor: String = "",
    val replyId: Int? = null,
    val edited: Boolean = false,
    val forwarded: Boolean = false,
    val forwardedFrom: String = "",
    val sender: String = "",
    val reaction: String = "",
    val fileName: String? = null,
    val filePath: String? = null,
    val fileSize: Long = 0L,
    val fileMime: String? = null,
    val status: String = "sent", // "sending", "sent", "read", "error"
    val via: String = "", // "", "net", "ble"
    val expiresAt: Long = 0L // epoch millis, 0 = no expiration
)

@Entity(tableName = "seen_ids")
data class SeenIdEntity(
    @PrimaryKey val gid: String,
    val insertedAt: Long = System.currentTimeMillis()
)
