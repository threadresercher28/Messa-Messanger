package com.example.data.local

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SavedAttachment(
    val name: String,
    val path: String,
    val size: Long,
    val mime: String
)

class MediaStorage(private val context: Context) {

    val mediaDir: File = File(context.filesDir, "messenger_media").apply {
        if (!exists()) mkdirs()
    }

    suspend fun importFromUri(uri: Uri): SavedAttachment? = withContext(Dispatchers.IO) {
        try {
            val cr = context.contentResolver
            val rawName = queryDisplayName(uri) ?: "file_${System.currentTimeMillis()}"
            val safeName = rawName.replace(Regex("[/\\\\:*?\"<>|]"), "_")
            val mime = cr.getType(uri) ?: guessMime(safeName)
            val prefix = UUID.randomUUID().toString().replace("-", "").take(8)
            val dest = File(mediaDir, "${prefix}_$safeName")
            cr.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            SavedAttachment(
                name = safeName,
                path = dest.absolutePath,
                size = dest.length(),
                mime = mime
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveBase64File(fileName: String, base64Data: String): SavedAttachment? =
        withContext(Dispatchers.IO) {
            try {
                val baseName = File(fileName).name.ifBlank { "file" }
                    .replace(Regex("[/\\\\:*?\"<>|]"), "_")
                val prefix = UUID.randomUUID().toString().replace("-", "").take(8)
                val dest = File(mediaDir, "${prefix}_$baseName")
                val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                dest.writeBytes(bytes)
                SavedAttachment(
                    name = baseName,
                    path = dest.absolutePath,
                    size = dest.length(),
                    mime = guessMime(baseName)
                )
            } catch (_: Exception) {
                null
            }
        }

    suspend fun copyToUri(sourcePath: String, destUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val src = File(sourcePath)
            if (!src.isFile) return@withContext false
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                src.inputStream().use { inp -> inp.copyTo(out) }
            } ?: return@withContext false
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun exportChatsJson(
        destUri: Uri,
        chats: List<ChatEntity>,
        messagesByChat: Map<String, List<MessageEntity>>
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val chatsObj = JSONObject()
            for (chat in chats) {
                val chatJson = JSONObject().apply {
                    put("name", chat.name)
                    put("kind", chat.kind)
                    put("av", "av${chat.avIndex}")
                    put("unread", chat.unread)
                    put("members", JSONArray(chat.memberList()))
                    put("pinned", chat.pinned)
                    put("muted", chat.muted)
                    put("draft", chat.draft)
                    put("last_read_id", chat.lastReadId)
                    put("last_ts", chat.lastTs / 1000.0)
                    put("last_seen", chat.lastSeen / 1000.0)
                    put("pinned_msg", chat.pinnedMsgId ?: JSONObject.NULL)
                    val msgsArr = JSONArray()
                    for (m in messagesByChat[chat.id].orEmpty()) {
                        msgsArr.put(JSONObject().apply {
                            put("id", m.id)
                            put("gid", m.gid)
                            put("kind", m.kind)
                            put("text", m.text)
                            put("time", m.time)
                            put("date", m.date)
                            put("quote", m.quote)
                            put("quote_author", m.quoteAuthor)
                            put("reply_id", m.replyId ?: JSONObject.NULL)
                            put("edited", m.edited)
                            put("forwarded", m.forwarded)
                            put("forwarded_from", m.forwardedFrom)
                            put("sender", m.sender)
                            put("reaction", m.reaction)
                            put("status", m.status)
                            if (m.fileName != null) {
                                put("file", JSONObject().apply {
                                    put("name", m.fileName)
                                    put("path", m.filePath)
                                    put("size", m.fileSize)
                                    put("mime", m.fileMime)
                                })
                            } else {
                                put("file", JSONObject.NULL)
                            }
                        })
                    }
                    put("messages", msgsArr)
                }
                chatsObj.put(chat.id, chatJson)
            }
            val root = JSONObject().apply { put("chats", chatsObj) }
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: return@withContext false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun createOpenFileIntent(filePath: String, mime: String?): Intent? {
        val file = File(filePath)
        if (!file.isFile) return null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime ?: guessMime(file.name))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }

    private fun guessMime(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return "application/octet-stream"
    }
}
