package com.example.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalMessengerStyle

private enum class MdType {
    BOLD, ITALIC, STRIKE, CODE_INLINE, CODE_BLOCK, SPOILER, LINK
}

private data class MdMatch(
    val start: Int,
    val end: Int,
    val content: String,
    val type: MdType
)

private val CODE_BLOCK_REGEX = Regex("```(?:[\\w+-]*\\n)?(.+?)```", RegexOption.DOT_MATCHES_ALL)
private val INLINE_CODE_REGEX = Regex("`([^`\\n]+)`")
private val URL_REGEX = Regex("https?://[^\\s<>]+")
private val SPOILER_REGEX = Regex("\\|\\|(.+?)\\|\\|", RegexOption.DOT_MATCHES_ALL)
private val BOLD_REGEX = Regex("\\*\\*(.+?)\\*\\*", RegexOption.DOT_MATCHES_ALL)
private val UNDER_ITALIC_REGEX = Regex("__(.+?)__", RegexOption.DOT_MATCHES_ALL)
private val SINGLE_ITALIC_REGEX = Regex("(?<![\\w_])_(?!_)([^_\\n]+?)_(?![\\w_])")
private val STRIKE_REGEX = Regex("~~(.+?)~~", RegexOption.DOT_MATCHES_ALL)

private fun trimUrlTail(raw: String): Pair<String, String> {
    var url = raw
    var tail = ""
    val tails = listOf("\"", "'", ">", ".", ",", "!", "?", ")", ";", ":")
    var changed = true
    while (changed) {
        changed = false
        for (t in tails) {
            if (url.endsWith(t) && url.length > t.length + 10) {
                url = url.dropLast(t.length)
                tail = t + tail
                changed = true
                break
            }
        }
    }
    return url to tail
}

@Composable
fun RichMessageText(
    text: String,
    isOutgoing: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = LocalMessengerStyle.current.messageFontSize,
    onBubbleTap: (() -> Unit)? = null,
    onBubbleDoubleTap: (() -> Unit)? = null,
    onBubbleLongPress: (() -> Unit)? = null
) {
    val style = LocalMessengerStyle.current
    val uriHandler = LocalUriHandler.current
    var revealedSpoilers by remember(text) { mutableStateOf(emptySet<Int>()) }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val linkColor = if (isOutgoing && !style.isDark) style.text else style.link
    val codeBg = Color(0x2E808080)

    val annotated = remember(text, revealedSpoilers, style, isOutgoing) {
        buildMarkdownAnnotatedString(
            input = text,
            revealedSpoilers = revealedSpoilers,
            linkColor = linkColor,
            spoilerColor = style.dim,
            codeBackground = codeBg,
            isOutgoing = isOutgoing
        )
    }

    val currentOnTap by androidx.compose.runtime.rememberUpdatedState(onBubbleTap)
    val currentOnDoubleTap by androidx.compose.runtime.rememberUpdatedState(onBubbleDoubleTap)
    val currentOnLongPress by androidx.compose.runtime.rememberUpdatedState(onBubbleLongPress)

    Text(
        text = annotated,
        color = style.text,
        fontSize = fontSize,
        lineHeight = (fontSize.value * 1.38f).sp,
        onTextLayout = { layoutResult = it },
        modifier = modifier.pointerInput(annotated) {
            detectTapGestures(
                onTap = { pos ->
                    val res = layoutResult
                    if (res != null) {
                        val offset = res.getOffsetForPosition(pos)
                        val spoilerAnn = annotated.getStringAnnotations("SPOILER", offset, offset).firstOrNull()
                        if (spoilerAnn != null) {
                            val idx = spoilerAnn.item.toIntOrNull()
                            if (idx != null && idx !in revealedSpoilers) {
                                revealedSpoilers = revealedSpoilers + idx
                                return@detectTapGestures
                            }
                        }
                        val urlAnn = annotated.getStringAnnotations("URL", offset, offset).firstOrNull()
                        if (urlAnn != null) {
                            try {
                                uriHandler.openUri(urlAnn.item)
                            } catch (_: Exception) {
                            }
                            return@detectTapGestures
                        }
                    }
                    currentOnTap?.invoke()
                },
                onDoubleTap = { currentOnDoubleTap?.invoke() },
                onLongPress = { currentOnLongPress?.invoke() }
            )
        }
    )
}

private fun buildMarkdownAnnotatedString(
    input: String,
    revealedSpoilers: Set<Int>,
    linkColor: Color,
    spoilerColor: Color,
    codeBackground: Color,
    isOutgoing: Boolean
): AnnotatedString {
    val matches = mutableListOf<MdMatch>()
    val occupied = BooleanArray(input.length)

    fun claim(range: IntRange): Boolean {
        for (i in range) {
            if (i < occupied.size && occupied[i]) return false
        }
        for (i in range) {
            if (i < occupied.size) occupied[i] = true
        }
        return true
    }

    CODE_BLOCK_REGEX.findAll(input).forEach { m ->
        if (claim(m.range)) {
            matches += MdMatch(m.range.first, m.range.last + 1, m.groupValues[1].trim('\n'), MdType.CODE_BLOCK)
        }
    }
    INLINE_CODE_REGEX.findAll(input).forEach { m ->
        if (claim(m.range)) {
            matches += MdMatch(m.range.first, m.range.last + 1, m.groupValues[1], MdType.CODE_INLINE)
        }
    }
    URL_REGEX.findAll(input).forEach { m ->
        val (cleanUrl, tail) = trimUrlTail(m.value)
        val endExclusive = m.range.first + cleanUrl.length
        val urlRange = m.range.first until endExclusive
        if (claim(urlRange)) {
            matches += MdMatch(m.range.first, endExclusive, cleanUrl, MdType.LINK)
        }
    }
    SPOILER_REGEX.findAll(input).forEach { m ->
        if (claim(m.range)) {
            matches += MdMatch(m.range.first, m.range.last + 1, m.groupValues[1], MdType.SPOILER)
        }
    }
    BOLD_REGEX.findAll(input).forEach { m ->
        if (claim(m.range)) {
            matches += MdMatch(m.range.first, m.range.last + 1, m.groupValues[1], MdType.BOLD)
        }
    }
    UNDER_ITALIC_REGEX.findAll(input).forEach { m ->
        if (claim(m.range)) {
            matches += MdMatch(m.range.first, m.range.last + 1, m.groupValues[1], MdType.ITALIC)
        }
    }
    SINGLE_ITALIC_REGEX.findAll(input).forEach { m ->
        if (claim(m.range)) {
            matches += MdMatch(m.range.first, m.range.last + 1, m.groupValues[1], MdType.ITALIC)
        }
    }
    STRIKE_REGEX.findAll(input).forEach { m ->
        if (claim(m.range)) {
            matches += MdMatch(m.range.first, m.range.last + 1, m.groupValues[1], MdType.STRIKE)
        }
    }

    matches.sortBy { it.start }

    return buildAnnotatedString {
        var cursor = 0
        var spoilerIdx = 0
        for (m in matches) {
            if (m.start > cursor) {
                append(input.substring(cursor, m.start))
            }
            val startIdx = length
            when (m.type) {
                MdType.BOLD -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(m.content)
                    pop()
                }
                MdType.ITALIC -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(m.content)
                    pop()
                }
                MdType.STRIKE -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(m.content)
                    pop()
                }
                MdType.CODE_INLINE, MdType.CODE_BLOCK -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            background = codeBackground
                        )
                    )
                    append(m.content)
                    pop()
                }
                MdType.LINK -> {
                    pushStringAnnotation(tag = "URL", annotation = m.content)
                    pushStyle(
                        SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline
                        )
                    )
                    append(m.content)
                    pop()
                    pop()
                }
                MdType.SPOILER -> {
                    val thisIdx = spoilerIdx++
                    val revealed = thisIdx in revealedSpoilers
                    pushStringAnnotation(tag = "SPOILER", annotation = thisIdx.toString())
                    pushStyle(
                        SpanStyle(
                            background = if (revealed) Color.Transparent else spoilerColor,
                            color = if (revealed) Color.Unspecified else Color.Transparent
                        )
                    )
                    append(m.content)
                    pop()
                    pop()
                }
            }
            cursor = m.end
            if (startIdx == length) Unit
        }
        if (cursor < input.length) {
            append(input.substring(cursor))
        }
    }
}
