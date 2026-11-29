package app.myirc.irc

import app.myirc.data.NetworkConfig
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ChannelModesStateTest {
    private lateinit var net: NetworkState
    private lateinit var b: BufferState
    private val sent get() = net.testSent

    @Before fun setUp() {
        net = NetworkState(FakeHost(), NetworkConfig(id = "n", nick = "me"))
        net.feed(":srv 001 me :Welcome")
        net.feed(":srv 005 me PREFIX=(ov)@+ CHANMODES=beIq,k,l,imnpst :ok")
        net.feed(":me!u@h JOIN #x")
        net.feed(":srv 353 me = #x :@me +vox plain")
        net.feed(":srv 366 me #x :End")
        b = net.findBuffer("#x")!!
        sent.clear()
    }

    @Test fun modeReplyPopulatesState() {
        net.feed(":srv 324 me #x +ntkl secret 30")
        assertEquals(setOf('n', 't', 'k', 'l'), b.modes); assertEquals("secret", b.chanKey); assertEquals(30, b.limit)
    }
    @Test fun liveModeChangesUpdateState() {
        net.feed(":srv 324 me #x +nt")
        net.feed(":op!u@h MODE #x +m-t")
        assertEquals(setOf('n', 'm'), b.modes)
        net.feed(":op!u@h MODE #x +l 5")
        assertEquals(5, b.limit)
    }
    @Test fun banListIsCollected() {
        net.feed(":srv 367 me #x bad!*@* op!u@h 1700000000")
        net.feed(":srv 367 me #x *!*@evil.example op2!u@h 1700000100")
        assertTrue(b.bans.isEmpty())                       // only published at end of list
        net.feed(":srv 368 me #x :End of channel ban list")
        assertEquals(listOf("bad!*@*", "*!*@evil.example"), b.bans.map { it.mask })
        assertEquals("op", b.bans[0].setBy); assertEquals(1700000000L, b.bans[0].time)
    }
    @Test fun liveBanAddAndRemove() {
        net.feed(":op!u@h MODE #x +b bad!*@*")
        assertEquals(listOf("bad!*@*"), b.bans.map { it.mask })
        net.feed(":op!u@h MODE #x -b bad!*@*")
        assertTrue(b.bans.isEmpty())
    }
    @Test fun quietListUsesItsOwnNumerics() {
        net.feed(":srv 728 me #x q noisy!*@* op!u@h 1700000000")
        net.feed(":srv 729 me #x q :End of channel quiet list")
        assertEquals(listOf("noisy!*@*"), b.quiets.map { it.mask })
    }
    @Test fun requestingListsAndModesSendsQueries() {
        net.requestChannelInfo(b)
        assertEquals(listOf("MODE #x", "MODE #x +b", "MODE #x +q"), sent.toList())
    }
    @Test fun selfOpDetection() {
        assertTrue(b.isOp(net.nick))
        assertFalse(b.isOp("vox"))       // voice only
        assertFalse(b.isOp("plain"))
    }
    @Test fun unbanCommandAndModeToggles() {
        net.sendInput(b, "/unban bad!*@*"); assertEquals("MODE #x -b bad!*@*", sent.last())
        net.setChannelFlag(b, 'm', true); assertEquals("MODE #x +m", sent.last())
        net.setChannelFlag(b, 'm', false); assertEquals("MODE #x -m", sent.last())
        net.setChannelKey(b, "pw"); assertEquals("MODE #x +k pw", sent.last())
        net.setChannelKey(b, null); assertEquals("MODE #x -k *", sent.last())
        net.setChannelLimit(b, 25); assertEquals("MODE #x +l 25", sent.last())
        net.setChannelLimit(b, null); assertEquals("MODE #x -l", sent.last())
    }
    @Test fun clearsModesWhenParted() {
        net.feed(":srv 324 me #x +ntk pw")
        net.feed(":op!u@h MODE #x +b bad!*@*")
        net.feed(":me!u@h PART #x")
        assertTrue(b.modes.isEmpty()); assertNull(b.chanKey); assertNull(b.limit); assertTrue(b.bans.isEmpty())
    }
}
