package app.myirc.irc

import app.myirc.data.AppSettings
import app.myirc.data.NetworkConfig
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RoundOneStateTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var host: FakeHost
    private lateinit var net: NetworkState
    private val sent get() = net.testSent

    @Before fun setUp() {
        host = FakeHost()
        net = NetworkState(host, NetworkConfig(id = "n1", nick = "me"))
        net.feed(":srv 001 me :Welcome")
        sent.clear()
    }

    // ---- auto-away ----
    @Test fun autoAwaySetsAndClears() {
        net.setAutoAway(true, "zzz")
        assertEquals("AWAY :zzz", sent.last())
        net.setAutoAway(true, "zzz"); assertEquals(1, sent.size)      // not repeated
        net.setAutoAway(false, "")
        assertEquals("AWAY", sent.last())
    }
    @Test fun autoAwayNeverOverridesManualAway() {
        net.feed(":srv 306 me :You have been marked as being away")
        sent.clear()
        net.setAutoAway(true, "zzz"); net.setAutoAway(false, "")
        assertTrue(sent.isEmpty())
    }
    @Test fun autoAwayDoesNotClearManualAwayAfterwards() {
        net.setAutoAway(true, "zzz")
        net.sendInput(net.server, "/away lunch")
        sent.clear()
        net.setAutoAway(false, "")
        assertTrue(sent.isEmpty())
    }
    @Test fun autoAwayRequiresConnection() {
        val n = NetworkState(host, NetworkConfig(id = "x", nick = "me"))
        n.setAutoAway(true, "zzz"); assertTrue(n.testSent.isEmpty())
    }

    // ---- nick change in a query ----
    @Test fun queryFollowsNickChangeAndKeepsHistory() {
        host.history = FileHistoryStore(tmp.root)
        val n = NetworkState(host, NetworkConfig(id = "q1", nick = "me"))
        n.feed(":srv 001 me :Welcome")
        n.feed(":bob!u@h PRIVMSG me :hello")
        val b = n.findBuffer("bob")!!
        host.activeKey = b.key
        n.feed(":bob!u@h NICK :robert")
        assertEquals("robert", b.name)
        assertSame(b, n.findBuffer("robert")); assertNull(n.findBuffer("bob"))
        assertEquals(b.key, host.activeKey)
        assertEquals("hello", b.messages.first { it.type == MsgType.MESSAGE }.text)
        val again = NetworkState(host, NetworkConfig(id = "q1", nick = "me"))
        assertNull(again.findBuffer("bob")); assertEquals("hello", again.findBuffer("robert")!!.messages.single { it.type == MsgType.MESSAGE }.text)
    }
    @Test fun queryNotRenamedOntoExistingBuffer() {
        net.feed(":bob!u@h PRIVMSG me :a"); net.feed(":robert!u@h PRIVMSG me :b")
        net.feed(":bob!u@h NICK :robert")
        assertNotNull(net.findBuffer("bob")); assertNotNull(net.findBuffer("robert"))
    }

    // ---- aliases through sendInput ----
    @Test fun aliasesExpandInInput() {
        host.settings = AppSettings(aliases = "j=/join $1\nw=/whois $1")
        net.sendInput(net.server, "/j kotlin")
        assertEquals("JOIN #kotlin", sent.last())
        net.sendInput(net.server, "/w bob"); assertEquals("WHOIS bob", sent.last())
    }
    @Test fun aliasCannotLoopForever() {
        host.settings = AppSettings(aliases = "a=/b\nb=/a")
        net.sendInput(net.server, "/a")          // must terminate
        assertTrue(true)
    }

    // ---- whois card ----
    @Test fun whoisIsCollectedIntoCardOnEnd() {
        net.feed(":srv 311 me bob ~bob host.example * :Bob Builder")
        assertNull(net.whois)
        net.feed(":srv 312 me bob irc.example.net :Example server")
        net.feed(":srv 313 me bob :is an IRC operator")
        net.feed(":srv 317 me bob 125 1700000000 :seconds idle, signon time")
        net.feed(":srv 319 me bob :@#a +#b #c")
        net.feed(":srv 330 me bob bobacct :is logged in as")
        net.feed(":srv 671 me bob :is using a secure connection")
        net.feed(":srv 301 me bob :gone fishing")
        net.feed(":srv 318 me bob :End of /WHOIS list.")
        val w = net.whois!!
        assertEquals("bob", w.nick); assertEquals("~bob", w.user); assertEquals("host.example", w.host)
        assertEquals("Bob Builder", w.realName); assertEquals("irc.example.net", w.server)
        assertEquals(125L, w.idleSeconds); assertEquals(1700000000L, w.signon)
        assertEquals(listOf("@#a", "+#b", "#c"), w.channels)
        assertEquals("bobacct", w.account); assertTrue(w.secure); assertTrue(w.operator)
        assertEquals("gone fishing", w.away)
    }
    @Test fun whoisForUnknownNickShowsErrorNotCard() {
        net.feed(":srv 401 me ghost :No such nick/channel")
        net.feed(":srv 318 me ghost :End of /WHOIS list.")
        assertNull(net.whois)
        assertTrue(net.server.messages.any { it.type == MsgType.ERROR })
    }
    @Test fun awayReplyOutsideWhoisIsStillAnInfoLine() {
        net.feed(":srv 301 me carl :busy")
        assertNull(net.whois)
        assertTrue(net.server.messages.any { it.text.contains("busy") })
    }
}
