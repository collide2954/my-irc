package app.myirc.irc

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink

/** mIRC colour palette (0-15) plus the extended 16-98 range collapsed to greys. */
private val MIRC = intArrayOf(
    0xFFFFFF, 0x000000, 0x00007F, 0x009300, 0xFF0000, 0x7F0000, 0x9C009C, 0xFC7F00,
    0xFFFF00, 0x00FC00, 0x009393, 0x00FFFF, 0x0000FC, 0xFF00FF, 0x7F7F7F, 0xD2D2D2,
)

private fun mircColor(n: Int): Color? =
    if (n in 0..15) Color(0xFF000000.toInt() or MIRC[n]) else null

val UrlRegex = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"]+[^\s<>".,;:!?)\]}'"]""")
private val CTRL = Regex("[\u0002\u0003\u000f\u0016\u001d\u001e\u001f]")

/** Strips IRC formatting characters. */
fun stripFormatting(s: String): String {
    if (!s.any { it < ' ' }) return s
    val sb = StringBuilder()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\u0003') {
            i++
            var n = 0
            while (n < 2 && i < s.length && s[i].isDigit()) { i++; n++ }
            if (i + 1 < s.length && s[i] == ',' && s[i + 1].isDigit()) {
                i++; n = 0
                while (n < 2 && i < s.length && s[i].isDigit()) { i++; n++ }
            }
        } else if (c == '\u0002' || c == '\u000f' || c == '\u0016' || c == '\u001d' || c == '\u001e' || c == '\u001f') {
            i++
        } else {
            sb.append(c); i++
        }
    }
    return sb.toString()
}

/**
 * Renders IRC text into an [AnnotatedString]: mIRC colours/bold/italic/underline, clickable links and
 * a highlighted background for mentions of the user.
 */
fun renderIrcText(
    text: String,
    linkColor: Color,
    mentionBg: Color?,
    colors: Boolean = true,
): AnnotatedString {
    val plain = stripFormatting(text)
    return buildAnnotatedString {
        // Pass 1: build spans for formatting codes over the plain text.
        data class Span(val start: Int, val end: Int, val style: SpanStyle)
        val spans = ArrayList<Span>()
        var bold = false; var italic = false; var under = false; var strike = false
        var fg: Color? = null; var bg: Color? = null
        var segStart = 0
        var outLen = 0
        fun flush(to: Int) {
            if (to > segStart) {
                val st = SpanStyle(
                    fontWeight = if (bold) FontWeight.Bold else null,
                    fontStyle = if (italic) FontStyle.Italic else null,
                    textDecoration = when {
                        under && strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                        under -> TextDecoration.Underline
                        strike -> TextDecoration.LineThrough
                        else -> null
                    },
                    color = if (colors) fg ?: Color.Unspecified else Color.Unspecified,
                    background = if (colors) bg ?: Color.Unspecified else Color.Unspecified,
                )
                if (bold || italic || under || strike || (colors && (fg != null || bg != null)))
                    spans.add(Span(segStart, to, st))
            }
            segStart = to
        }
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when (c) {
                '\u0002' -> { flush(outLen); bold = !bold; i++ }
                '\u001d' -> { flush(outLen); italic = !italic; i++ }
                '\u001f' -> { flush(outLen); under = !under; i++ }
                '\u001e' -> { flush(outLen); strike = !strike; i++ }
                '\u0016' -> { i++ }
                '\u000f' -> { flush(outLen); bold = false; italic = false; under = false; strike = false; fg = null; bg = null; i++ }
                '\u0003' -> {
                    flush(outLen)
                    i++
                    var n = 0; var num = 0
                    while (n < 2 && i < text.length && text[i].isDigit()) { num = num * 10 + (text[i] - '0'); i++; n++ }
                    if (n == 0) { fg = null; bg = null } else {
                        fg = mircColor(num)
                        if (i + 1 < text.length && text[i] == ',' && text[i + 1].isDigit()) {
                            i++; n = 0; num = 0
                            while (n < 2 && i < text.length && text[i].isDigit()) { num = num * 10 + (text[i] - '0'); i++; n++ }
                            bg = mircColor(num)
                        }
                    }
                }
                else -> { outLen++; i++ }
            }
        }
        flush(outLen)

        append(plain)
        for (s in spans) addStyle(s.style, s.start.coerceIn(0, plain.length), s.end.coerceIn(0, plain.length))
        for (m in UrlRegex.findAll(plain)) {
            val url = if (m.value.startsWith("www.", true)) "https://${m.value}" else m.value
            addLink(
                LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))),
                m.range.first, m.range.last + 1,
            )
        }
        if (mentionBg != null) addStyle(SpanStyle(background = mentionBg), 0, plain.length)
    }
}

private val nickColorCache = HashMap<String, Float>()

/** Stable pseudo-random hue per nick. */
fun nickHue(nick: String): Float = nickColorCache.getOrPut(nick.lowercase()) {
    var h = 5381
    for (c in nick.lowercase()) h = (h * 33) xor c.code
    ((h and 0x7fffffff) % 360).toFloat()
}

fun nickColor(nick: String, dark: Boolean): Color =
    Color.hsl(nickHue(nick), if (dark) 0.62f else 0.65f, if (dark) 0.72f else 0.36f)
