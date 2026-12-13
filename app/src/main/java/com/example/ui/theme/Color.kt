package com.example.ui.theme

import androidx.compose.ui.graphics.Color

data class AvatarGradient(val top: Color, val bottom: Color)

val AvatarGradients = listOf(
    AvatarGradient(Color(0xFFFF885E), Color(0xFFFF516A)), // av0
    AvatarGradient(Color(0xFFFFCD6A), Color(0xFFFFA85C)), // av1
    AvatarGradient(Color(0xFF82B1FF), Color(0xFF665FFF)), // av2
    AvatarGradient(Color(0xFFA0DE7E), Color(0xFF54CB68)), // av3
    AvatarGradient(Color(0xFF53EDD6), Color(0xFF28C9B7)), // av4
    AvatarGradient(Color(0xFF72D5FD), Color(0xFF2A9EF1)), // av5
    AvatarGradient(Color(0xFFE0A2F3), Color(0xFFD669ED))  // av6
)

val SavedAvatarGradient = AvatarGradient(Color(0xFF72D5FD), Color(0xFF2A9EF1))

val SenderNameColors = listOf(
    Color(0xFFFC5C51),
    Color(0xFFFA790F),
    Color(0xFF895DD5),
    Color(0xFF0FB297),
    Color(0xFF00A0B5),
    Color(0xFF3CA5EC),
    Color(0xFFD54FA2)
)

val AccentPresets: List<Pair<String, String>> = listOf(
    "#5288C1" to "Синий (Telegram)",
    "#4FAE4E" to "Зелёный",
    "#D6714B" to "Оранжевый",
    "#C14B9A" to "Розовый",
    "#8A5FD6" to "Фиолетовый",
    "#4BB5C1" to "Бирюзовый"
)

fun parseHexColor(hex: String, fallback: Color = Color(0xFF5288C1)): Color {
    return try {
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
