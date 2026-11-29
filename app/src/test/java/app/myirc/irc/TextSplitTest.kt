package app.myirc.irc

import org.junit.Assert.*
import org.junit.Test

class TextSplitTest {
    @Test fun shortTextUnchanged() { assertEquals(listOf("hi"), splitMessage("hi", 100)) }
    @Test fun splitsAtWordBoundaryWithinLimit() {
        val parts = splitMessage("aaaa bbbb cccc dddd", 10)
        assertTrue(parts.all { it.toByteArray().size <= 10 })
        assertEquals("aaaa bbbb cccc dddd", parts.joinToString(" "))
    }
    @Test fun neverSplitsMultibyteChars() {
        val s = "é".repeat(50)
        val parts = splitMessage(s, 11)
        assertTrue(parts.all { it.toByteArray(Charsets.UTF_8).size <= 11 })
        assertEquals(s, parts.joinToString(""))
    }
    @Test fun hardSplitsLongWord() {
        val parts = splitMessage("x".repeat(25), 10)
        assertEquals(listOf(10, 10, 5), parts.map { it.length })
    }
}
