package app.myirc.irc

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun store() = FileHistoryStore(tmp.root)
    private fun m(text: String, t: Long = 1000, type: MsgType = MsgType.MESSAGE, self: Boolean = false, mention: Boolean = false) =
        ChatMessage(type, "bob", text, t, mention, self)

    @Test fun roundTripPreservesFields() {
        val s = store()
        s.append("n1", "#Kotlin", m("hello\tworld \"quoted\" ünï", 42, MsgType.ACTION, self = true, mention = true))
        val got = s.load("n1", "#Kotlin", 10).single()
        assertEquals("hello\tworld \"quoted\" ünï", got.text)
        assertEquals(MsgType.ACTION, got.type); assertEquals(42L, got.time)
        assertTrue(got.self); assertTrue(got.mention); assertEquals("bob", got.sender)
    }
    @Test fun multilineTextSurvives() {
        val s = store(); s.append("n", "#a", m("a\nb"))
        assertEquals("a\nb", s.load("n", "#a", 5).single().text)
    }
    @Test fun loadReturnsLastNInOrder() {
        val s = store()
        for (i in 1..10) s.append("n", "#a", m("m$i", i.toLong()))
        assertEquals(listOf("m8", "m9", "m10"), s.load("n", "#a", 3).map { it.text })
    }
    @Test fun missingBufferLoadsEmpty() { assertTrue(store().load("n", "#none", 5).isEmpty()) }
    @Test fun listsBuffersPerNetworkWithOriginalNames() {
        val s = store()
        s.append("n", "#a/b", m("x")); s.append("n", "alice", m("y")); s.append("other", "zed", m("z"))
        assertEquals(setOf("#a/b", "alice"), s.buffers("n").toSet())
    }
    @Test fun deleteRemovesBufferAndNetwork() {
        val s = store()
        s.append("n", "#a", m("x")); s.append("n", "b", m("y"))
        s.delete("n", "#a"); assertEquals(listOf("b"), s.buffers("n"))
        s.deleteNetwork("n"); assertTrue(s.buffers("n").isEmpty())
    }
    @Test fun clearEmptiesBufferButKeepsNothingToLoad() {
        val s = store(); s.append("n", "#a", m("x")); s.delete("n", "#a")
        assertTrue(s.load("n", "#a", 5).isEmpty())
    }
    @Test fun compactsOversizedFilesKeepingNewest() {
        val s = FileHistoryStore(tmp.root, maxLines = 50, keepLines = 20)
        for (i in 1..120) s.append("n", "#a", m("m$i", i.toLong()))
        val all = s.load("n", "#a", 1000)
        assertTrue(all.size in 20..50)
        assertEquals("m120", all.last().text)
    }
    @Test fun corruptLinesAreSkipped() {
        val s = store(); s.append("n", "#a", m("ok"))
        val f = tmp.root.walkTopDown().first { it.isFile }
        f.appendText("not json\n")
        s.append("n", "#a", m("ok2"))
        assertEquals(listOf("ok", "ok2"), s.load("n", "#a", 10).map { it.text })
    }
}
