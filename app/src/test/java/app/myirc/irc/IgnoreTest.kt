package app.myirc.irc

import org.junit.Assert.*
import org.junit.Test

class IgnoreTest {
    @Test fun nickPatternMatchesCaseInsensitively() {
        assertTrue(isIgnored(listOf("Spammer"), "spammer!u@h.example"))
        assertFalse(isIgnored(listOf("Spammer"), "spammer2!u@h.example"))
    }
    @Test fun wildcardsInNickAndMask() {
        assertTrue(isIgnored(listOf("bot*"), "bot123!u@h"))
        assertTrue(isIgnored(listOf("*!*@evil.example"), "anyone!x@evil.example"))
        assertFalse(isIgnored(listOf("*!*@evil.example"), "anyone!x@good.example"))
        assertTrue(isIgnored(listOf("*"), "x!y@z"))
    }
    @Test fun regexSpecialsAreLiteral() {
        assertTrue(isIgnored(listOf("a[b]"), "a[b]!u@h"))
        assertFalse(isIgnored(listOf("a.c"), "abc!u@h"))
    }
    @Test fun emptyListOrNullPrefixIgnoresNothing() {
        assertFalse(isIgnored(emptyList(), "x!y@z"))
        assertFalse(isIgnored(listOf("x"), ""))
    }
    @Test fun serverPrefixWithoutBangMatchesWholeString() {
        assertFalse(isIgnored(listOf("bob"), "irc.example.net"))
        assertTrue(isIgnored(listOf("irc.*"), "irc.example.net"))
    }
}
