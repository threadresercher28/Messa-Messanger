package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppSettings

@Immutable
data class MessengerStyle(
    val isDark: Boolean,
    val bg: Color,
    val panel: Color,
    val panelElevated: Color,
    val field: Color,
    val line: Color,
    val text: Color,
    val dim: Color,
    val accent: Color,
    val link: Color,
    val bubbleOut: Color,
    val bubbleIn: Color,
    val metaIn: Color,
    val metaOut: Color,
    val tick: Color,
    val danger: Color,
    val activeChatBg: Color,
    val badgeMuted: Color,
    val flashHighlight: Color,
    val messageFontSize: TextUnit,
    val bubbleCornerRadius: Dp,
    val compactMode: Boolean,
    val wallpaperId: String
)

val LocalMessengerStyle = staticCompositionLocalOf {
    MessengerStyle(
        isDark = true,
        bg = Color(0xFF0E1621),
        panel = Color(0xFF17212B),
        panelElevated = Color(0xFF1E2C3A),
        field = Color(0xFF242F3D),
        line = Color(0xFF0B1118),
        text = Color(0xFFF5F5F5),
        dim = Color(0xFF7F91A4),
        accent = Color(0xFF5288C1),
        link = Color(0xFF6AB3F3),
        bubbleOut = Color(0xFF2B5278),
        bubbleIn = Color(0xFF182533),
        metaIn = Color(0xFF6D7F8F),
        metaOut = Color(0xFF7DA8D3),
        tick = Color(0xFF6AB3F3),
        danger = Color(0xFFEC3942),
        activeChatBg = Color(0xFF2B5278),
        badgeMuted = Color(0xFF8A96A3),
        flashHighlight = Color(0x476AB3F3),
        messageFontSize = 14.5.sp,
        bubbleCornerRadius = 15.dp,
        compactMode = false,
        wallpaperId = "0"
    )
}

@Composable
fun MessengerTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit
) {
    val isDark = settings.userTheme != "light"
    val accent = parseHexColor(settings.accentColor, if (isDark) Color(0xFF5288C1) else Color(0xFF3390EC))
    val msgFontSize = when (settings.fontSize) {
        "sm" -> 13.sp
        "lg" -> 16.5.sp
        else -> 14.5.sp
    }
    val bubbleRadius = when (settings.bubbleRadius) {
        "sm" -> 10.dp
        "lg" -> 20.dp
        else -> 15.dp
    }

    val style = if (isDark) {
        MessengerStyle(
            isDark = true,
            bg = Color(0xFF0E1621),
            panel = Color(0xFF17212B),
            panelElevated = Color(0xFF1E2C3A),
            field = Color(0xFF242F3D),
            line = Color(0xFF0B1118),
            text = Color(0xFFF5F5F5),
            dim = Color(0xFF7F91A4),
            accent = accent,
            link = accent,
            bubbleOut = Color(0xFF2B5278),
            bubbleIn = Color(0xFF182533),
            metaIn = Color(0xFF6D7F8F),
            metaOut = Color(0xFF7DA8D3),
            tick = Color(0xFF6AB3F3),
            danger = Color(0xFFEC3942),
            activeChatBg = Color(0xFF2B5278),
            badgeMuted = Color(0xFF8A96A3),
            flashHighlight = accent.copy(alpha = 0.28f),
            messageFontSize = msgFontSize,
            bubbleCornerRadius = bubbleRadius,
            compactMode = settings.compactMode,
            wallpaperId = settings.wallpaper
        )
    } else {
        MessengerStyle(
            isDark = false,
            bg = Color(0xFFFFFFFF),
            panel = Color(0xFFFFFFFF),
            panelElevated = Color(0xFFF8F9FA),
            field = Color(0xFFF1F1F1),
            line = Color(0xFFDADCE0),
            text = Color(0xFF000000),
            dim = Color(0xFF707579),
            accent = accent,
            link = accent,
            bubbleOut = Color(0xFFEFFDDE),
            bubbleIn = Color(0xFFFFFFFF),
            metaIn = Color(0xFFA1AAB3),
            metaOut = Color(0xFF4FAE4E),
            tick = Color(0xFF4FAE4E),
            danger = Color(0xFFEC3942),
            activeChatBg = accent,
            badgeMuted = Color(0xFF8A96A3),
            flashHighlight = accent.copy(alpha = 0.22f),
            messageFontSize = msgFontSize,
            bubbleCornerRadius = bubbleRadius,
            compactMode = settings.compactMode,
            wallpaperId = settings.wallpaper
        )
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = style.accent,
            onPrimary = Color.White,
            secondary = style.link,
            background = style.bg,
            onBackground = style.text,
            surface = style.panel,
            onSurface = style.text,
            surfaceVariant = style.panelElevated,
            onSurfaceVariant = style.dim,
            outline = style.line,
            error = style.danger
        )
    } else {
        lightColorScheme(
            primary = style.accent,
            onPrimary = Color.White,
            secondary = style.link,
            background = style.bg,
            onBackground = style.text,
            surface = style.panel,
            onSurface = style.text,
            surfaceVariant = style.field,
            onSurfaceVariant = style.dim,
            outline = style.line,
            error = style.danger
        )
    }

    CompositionLocalProvider(LocalMessengerStyle provides style) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
