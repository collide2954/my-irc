package app.myirc.ui

import app.myirc.irc.ChatMessage
import app.myirc.irc.Member
import app.myirc.irc.MsgType
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class UiLogicTest {
    private val nicks = listOf("alice", "Albert", "bob", "alfred")

    @Test fun nickSuggestionsMatchPrefixCaseInsensitivePreferRecent() {
        val s = nickSuggestions("hi al", nicks, recent = listOf("alfred"), max = 8)
        assertEquals(listOf("alfred", "Albert", "alice"), s)
    }
    @Test fun noSuggestionsForEmptyWordOrCommandOrExact() {
        assertTrue(nickSuggestions("hi ", nicks, emptyList()).isEmpty())
        assertTrue(nickSuggestions("/jo", nicks, emptyList()).isEmpty())
        assertTrue(nickSuggestions("bob", listOf("bob"), emptyList()).isEmpty())
    }
    @Test fun atPrefixIsIgnoredForMatching() {
        assertEquals(listOf("bob"), nickSuggestions("@bo", nicks, emptyList()))
    }
    @Test fun applyNickAtStartAddsColon() {
        assertEquals("alice: ", applyNick("al", "alice"))
        assertEquals("hi alice ", applyNick("hi al", "alice"))
        assertEquals("hi @alice ", applyNick("hi @al", "alice"))
    }
    @Test fun commandSuggestions() {
        assertTrue(commandSuggestions("/jo").contains("join"))
        assertTrue(commandSuggestions("/join foo").isEmpty())
        assertTrue(commandSuggestions("hello").isEmpty())
        assertTrue(commandSuggestions("/").size > 5)
    }
    @Test fun applyCommand() { assertEquals("/join ", applyCommand("join")) }

    private fun msg(sender: String?, t: Long, type: MsgType = MsgType.MESSAGE) = ChatMessage(type, sender, "x", t)
    @Test fun groupsSameSenderWithinFiveMinutes() {
        val zone = ZoneId.of("UTC")
        val t0 = ZonedDateTime.of(2026, 1, 1, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertTrue(groupsWithPrevious(msg("a", t0), msg("a", t0 + 60_000), zone))
        assertFalse(groupsWithPrevious(msg("a", t0), msg("b", t0 + 60_000), zone))
        assertFalse(groupsWithPrevious(msg("a", t0), msg("a", t0 + 6 * 60_000), zone))
        assertFalse(groupsWithPrevious(msg("a", t0), msg("a", t0 + 1000, MsgType.ACTION), zone))
        assertFalse(groupsWithPrevious(null, msg("a", t0), zone))
        assertFalse(groupsWithPrevious(msg(null, t0, MsgType.INFO), msg(null, t0, MsgType.INFO), zone))
    }
    @Test fun groupingBreaksAcrossMidnight() {
        val zone = ZoneId.of("UTC")
        val a = ZonedDateTime.of(2026, 1, 1, 23, 59, 0, 0, zone).toInstant().toEpochMilli()
        val b = ZonedDateTime.of(2026, 1, 2, 0, 0, 30, 0, zone).toInstant().toEpochMilli()
        assertFalse(groupsWithPrevious(msg("a", a), msg("a", b), zone))
    }
    @Test fun dayLabels() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 11, 29, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        fun at(d: Int) = ZonedDateTime.of(2026, 11, d, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Today", dayLabel(at(29), now, zone))
        assertEquals("Yesterday", dayLabel(at(28), now, zone))
        assertEquals("Fri, Nov 20", dayLabel(at(20), now, zone))
        assertEquals("Dec 31, 2025", dayLabel(ZonedDateTime.of(2025, 12, 31, 8, 0, 0, 0, zone).toInstant().toEpochMilli(), now, zone))
    }
    @Test fun differentDay() {
        val zone = ZoneId.of("UTC")
        val a = ZonedDateTime.of(2026, 1, 1, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
        val b = ZonedDateTime.of(2026, 1, 2, 1, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertTrue(differentDay(a, b, zone)); assertFalse(differentDay(a, a + 1000, zone))
    }

    @Test fun membersGroupedByPrefixThenAlphabetical() {
        val ms = listOf(Member("zed", ""), Member("Bob", "+"), Member("amy", "@"), Member("carl", ""), Member("dan", "@+"))
        val g = groupMembers(ms, "@+")
        assertEquals(listOf("@", "+", ""), g.map { it.first })
        assertEquals(listOf("amy", "dan"), g[0].second.map { it.nick })
        assertEquals(listOf("carl", "zed"), g[2].second.map { it.nick })
    }
    @Test fun membersFilter() {
        val ms = listOf(Member("alice"), Member("bob"))
        assertEquals(listOf("alice"), groupMembers(ms, "@+", "LIC").flatMap { it.second }.map { it.nick })
    }
}
