package com.example.util

import com.example.data.local.AppSettings
import com.example.data.local.ChatEntity
import com.example.data.local.MessageEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    val REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🔥", "🎉", "👎")
    val EMOJIS = listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "😉", "😊", "😇", "🥰", "😍",
        "🤩", "😘", "😋", "😎", "🤔", "🤗", "🤫", "🤭", "😏", "😴", "😢", "😭", "😤", "😡",
        "🥳", "😱", "👍", "👎", "👏", "🙏", "💪", "🤝", "👌", "✌️", "🎉", "🔥", "❤️", "💔",
        "⭐", "✅", "❌", "⚡", "☀️", "🌙", "🍕", "☕", "🎵", "📷", "💻", "🎁", "🚀", "💯"
    )

    private val MONTHS = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )
    private val WEEKDAYS = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")

    fun plural(n: Int, one: String, few: String, many: String): String {
        val m100 = abs(n) % 100
        if (m100 in 11..19) return many
        return when (m100 % 10) {
            1 -> one
            in 2..4 -> few
            else -> many
        }
    }

    fun formatSize(bytes: Long): String {
        var n = bytes.toDouble()
        for (unit in listOf("Б", "КБ", "МБ", "ГБ")) {
            if (n < 1024.0 || unit == "ГБ") {
                return if (unit == "Б") "${n.toInt()} $unit" else String.format(Locale.US, "%.1f %s", n, unit)
            }
            n /= 1024.0
        }
        return "$bytes Б"
    }

    fun formatTtl(sec: Int): String {
        if (sec <= 0) return "Выкл."
        if (sec < 60) return "$sec сек"
        if (sec < 3600) return "${sec / 60} мин"
        return "${sec / 3600} ч"
    }

    fun isEmojiOnly(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > 12) return false
        var i = 0
        while (i < t.length) {
            val cp = t.codePointAt(i)
            val charCount = Character.charCount(cp)
            val isAllowed = cp == 0x200D || cp == 0xFE0F || cp == 0x20E3 || cp == 0x20 ||
                cp in 0x1F000..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp in 0x2B00..0x2BFF ||
                cp in 0x2190..0x21FF ||
                cp == 0x2764 || cp == 0x203C || cp == 0x2049
            if (!isAllowed) return false
            i += charCount
        }
        return true
    }

    fun formatListTime(msg: MessageEntity): String {
        val dateStr = msg.date
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = try {
            sdf.parse(dateStr)
        } catch (_: Exception) {
            null
        } ?: return msg.time

        val msgCal = Calendar.getInstance().apply { time = parsed }
        val todayCal = Calendar.getInstance()
        clearTime(msgCal)
        clearTime(todayCal)

        val diffDays = ((todayCal.timeInMillis - msgCal.timeInMillis) / (24L * 60 * 60 * 1000L)).toInt()
        return when {
            diffDays == 0 -> msg.time
            diffDays in 1..6 -> {
                val dow = msgCal.get(Calendar.DAY_OF_WEEK)
                val idx = (dow + 5) % 7
                WEEKDAYS[idx]
            }
            else -> SimpleDateFormat("dd.MM.yy", Locale.US).format(parsed)
        }
    }

    fun formatDateSeparator(isoDate: String): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = try {
            sdf.parse(isoDate)
        } catch (_: Exception) {
            return isoDate
        } ?: return isoDate

        val msgCal = Calendar.getInstance().apply { time = parsed }
        val todayCal = Calendar.getInstance()
        clearTime(msgCal)
        clearTime(todayCal)

        val diffDays = ((todayCal.timeInMillis - msgCal.timeInMillis) / (24L * 60 * 60 * 1000L)).toInt()
        if (diffDays == 0) return "Сегодня"
        if (diffDays == 1) return "Вчера"

        val day = msgCal.get(Calendar.DAY_OF_MONTH)
        val month = MONTHS[msgCal.get(Calendar.MONTH)]
        val year = msgCal.get(Calendar.YEAR)
        val curYear = todayCal.get(Calendar.YEAR)
        return if (year == curYear) "$day $month" else "$day $month $year"
    }

    fun formatChatStatus(
        chat: ChatEntity,
        settings: AppSettings,
        isBleNearby: Boolean = false,
        isLanNearby: Boolean = false
    ): Pair<String, Boolean> {
        return when (chat.kind) {
            "saved" -> "" to false
            "channel" -> "Канал" to false
            "group" -> {
                val count = chat.memberList().size + 1
                val prefix = if (chat.isPublic) "Публичная группа · " else ""
                "$prefix$count ${plural(count, "участник", "участника", "участников")}" to false
            }
            else -> {
                if (chat.name in settings.blockedUsers) {
                    "заблокирован(а)" to false
                } else if (settings.privLastSeen == "nobody") {
                    "был(а) недавно" to false
                } else if (isLanNearby) {
                    "в локальной сети (LAN)" to true
                } else if (settings.bleMode && isBleNearby) {
                    "рядом · Bluetooth" to true
                } else {
                    val ls = chat.lastSeen
                    if (ls <= 0L) {
                        "был(а) недавно" to false
                    } else if (System.currentTimeMillis() - ls < 120_000L) {
                        "в сети" to true
                    } else {
                        val dt = Date(ls)
                        val lsCal = Calendar.getInstance().apply { time = dt }
                        val todayCal = Calendar.getInstance()
                        clearTime(lsCal)
                        clearTime(todayCal)
                        if (lsCal.timeInMillis == todayCal.timeInMillis) {
                            "был(а) в ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(dt)}" to false
                        } else {
                            "был(а) ${SimpleDateFormat("dd.MM.yy", Locale.US).format(dt)}" to false
                        }
                    }
                }
            }
        }
    }

    fun previewText(m: MessageEntity): String {
        val clean = m.text.replace(Regex("\\s+"), " ").trim().take(200)
        if (m.kind == "sys") return clean
        if (m.fileName != null) {
            val isImg = m.fileMime?.startsWith("image/") == true
            val label = if (isImg) "🖼 Фото" else "📎 ${m.fileName}"
            return if (clean.isNotEmpty()) "$label, $clean" else label
        }
        return clean
    }

    private fun clearTime(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }
}
