package app.myirc.irc

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class FormatTest {
    @Test fun stripsBoldColorAndReset() {
        assertEquals("hello red", stripFormatting("\u0002hello\u0002 \u00034,12red\u000f"))
    }
    @Test fun colorCodeDoesNotEatFollowingDigitsBeyondTwo() {
        assertEquals("1234", stripFormatting("\u000304" + "1234"))
    }
    @Test fun plainTextUnchanged() { assertEquals("abc", stripFormatting("abc")) }
    @Test fun renderKeepsPlainTextAndLinks() {
        val a = renderIrcText("see https://example.com/x. ok", Color.Blue, null)
        assertEquals("see https://example.com/x. ok", a.text)
        assertEquals(1, a.getLinkAnnotations(0, a.length).size)
    }
    @Test fun renderStripsControlCodes() {
        assertEquals("bold", renderIrcText("\u0002bold\u0002", Color.Blue, null).text)
    }
    @Test fun nickColorIsStable() {
        assertEquals(nickColor("Alice", true), nickColor("alice", true))
    }
}
