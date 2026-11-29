package app.myirc.irc

import org.junit.Assert.*
import org.junit.Test

class IrcLineTest {
    @Test fun parsesPrefixCommandAndTrailing() {
        val l = IrcLine.parse(":nick!user@host PRIVMSG #chan :hello world")!!
        assertEquals("nick", l.nick)
        assertEquals("PRIVMSG", l.command)
        assertEquals(listOf("#chan", "hello world"), l.params)
    }
    @Test fun parsesTagsAndUnescapes() {
        val l = IrcLine.parse("@time=2024-01-01T00:00:00.000Z;x=a\\sb\\:c :n!u@h NOTICE me :hi")!!
        assertEquals("2024-01-01T00:00:00.000Z", l.tags["time"])
        assertEquals("a b;c", l.tags["x"])
    }
    @Test fun parsesNoPrefix() {
        val l = IrcLine.parse("PING :irc.example.net")!!
        assertNull(l.prefix); assertEquals("PING", l.command); assertEquals("irc.example.net", l.last)
    }
    @Test fun uppercasesCommandAndHandlesEmptyTrailing() {
        val l = IrcLine.parse(":s 332 me #c :")!!
        assertEquals("", l.last)
        assertEquals("privmsg", "PRIVMSG".lowercase())
        assertEquals("JOIN", IrcLine.parse("join #a")!!.command)
    }
    @Test fun blankIsNull() { assertNull(IrcLine.parse("")); assertNull(IrcLine.parse("\r\n")) }
    @Test fun serverPrefixDetection() {
        assertTrue(IrcLine.parse(":irc.libera.chat 001 me :Welcome")!!.isServerPrefix)
        assertFalse(IrcLine.parse(":a!b@c.d PRIVMSG x :y")!!.isServerPrefix)
    }
}
