package app.myirc.irc

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SearchTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun m(text: String, t: Long, sender: String? = "bob", type: MsgType = MsgType.MESSAGE) = ChatMessage(type, sender, text, t)

    @Test fun matchesTextCaseInsensitiveNewestFirst() {
        val r = searchMessages(listOf(m("Hello World", 1), m("nothing", 2), m("say hello", 3)), "HELLO")
        assertEquals(listOf(3L, 1L), r.map { it.time })
    }
    @Test fun ignoresFormattingCodesInText() {
        assertEquals(1, searchMessages(listOf(m("\u0002hel\u0002lo", 1)), "hello").size)
    }
    @Test fun matchesSenderToo() {
        assertEquals(1, searchMessages(listOf(m("x", 1, sender = "Alice")), "alic").size)
    }
    @Test fun skipsEventsAndInfoAndBlankQueries() {
        val l = listOf(m("hello joined", 1, type = MsgType.JOIN), m("hello", 2, null, MsgType.INFO), m("hello", 3))
        assertEquals(listOf(3L), searchMessages(l, "hello").map { it.time })
        assertTrue(searchMessages(l, "  ").isEmpty())
    }
    @Test fun respectsLimit() {
        val l = (1..10).map { m("hit $it", it.toLong()) }
        assertEquals(listOf(10L, 9L, 8L), searchMessages(l, "hit", limit = 3).map { it.time })
    }
    @Test fun matchRangesFindAllOccurrencesCaseInsensitive() {
        assertEquals(listOf(0..1, 6..7), matchRanges("Ab cd ab", "ab"))
        assertTrue(matchRanges("abc", "").isEmpty())
    }
    @Test fun storeSearchReachesOlderThanInMemoryRestore() {
        val s = FileHistoryStore(tmp.root)
        for (i in 1..400) s.append("n", "#a", m(if (i == 3) "needle here" else "filler $i", i.toLong()))
        val r = s.search("n", "#a", "needle", 10)
        assertEquals(1, r.size); assertEquals(3L, r.single().time)
    }
}
