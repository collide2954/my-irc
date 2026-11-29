package app.myirc.ui

import app.myirc.data.NetworkConfig
import org.junit.Assert.*
import org.junit.Test

class EditorLogicTest {
    private val ok = NetworkConfig(name = "n", host = "irc.example.org", port = 6697, nick = "me")

    @Test fun validConfigHasNoError() { assertNull(validateNetwork(ok)) }
    @Test fun requiresHostAndNick() {
        assertNotNull(validateNetwork(ok.copy(host = " ")))
        assertNotNull(validateNetwork(ok.copy(nick = "")))
    }
    @Test fun rejectsBadPortAndBadNick() {
        assertNotNull(validateNetwork(ok.copy(port = 0)))
        assertNotNull(validateNetwork(ok.copy(port = 70000)))
        assertNotNull(validateNetwork(ok.copy(nick = "has space")))
        assertNotNull(validateNetwork(ok.copy(nick = "1digit")))
    }
    @Test fun parsesChannelList() {
        assertEquals(listOf("#a", "#b", "#c"), parseChannels("a, #b  #c ,"))
        assertEquals(listOf("#a"), parseChannels("#a #A"))
        assertTrue(parseChannels("").isEmpty())
    }
    @Test fun parsesCommandLines() {
        assertEquals(listOf("msg NickServ hi", "mode me +x"), parseLines("/msg NickServ hi\n\n mode me +x \n"))
    }
    @Test fun randomNickIsValid() { assertNull(validateNetwork(ok.copy(nick = randomNick()))) }
}
