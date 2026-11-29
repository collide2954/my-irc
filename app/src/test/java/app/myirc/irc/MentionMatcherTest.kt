package app.myirc.irc

import org.junit.Assert.*
import org.junit.Test

class MentionMatcherTest {
    @Test fun matchesNickAsWordCaseInsensitive() {
        val m = MentionMatcher("Bob", "")
        assertTrue(m.matches("hey bob, there?"))
        assertTrue(m.matches("BOB: ping"))
        assertFalse(m.matches("bobby is here"))
        assertFalse(m.matches("hello"))
    }
    @Test fun matchesCustomWords() {
        val m = MentionMatcher("bob", "kotlin, android")
        assertTrue(m.matches("I love Kotlin"))
        assertFalse(m.matches("java only"))
    }
    @Test fun escapesRegexSpecials() {
        val m = MentionMatcher("a[b]", "c++")
        assertTrue(m.matches("hi a[b]!"))
        assertTrue(m.matches("use c++ today"))
    }
}
