package app.myirc.irc

import app.myirc.data.NetworkConfig
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList

/** Drives the real socket loop against an in-process fake IRC server. */
class ConnectionTest {
    private val server = ServerSocket(0)
    private val received = CopyOnWriteArrayList<String>()
    @Volatile private var writer: java.io.Writer? = null
    private val host = FakeHost()
    private var net: NetworkState? = null

    private fun startServer() = Thread {
        val s = server.accept()
        val r = s.getInputStream().bufferedReader()
        val w = s.getOutputStream().bufferedWriter()
        writer = w
        fun say(l: String) { w.write(l + "\r\n"); w.flush() }
        while (true) {
            val line = r.readLine() ?: break
            received.add(line)
            when {
                line.startsWith("CAP LS") -> say(":srv CAP * LS :multi-prefix server-time")
                line.startsWith("CAP REQ") -> say(":srv CAP * ACK :multi-prefix server-time")
                line == "CAP END" -> { say(":srv 001 tester :Welcome"); say(":srv 005 tester PREFIX=(ov)@+ :supported") }
                line.startsWith("JOIN") -> { say(":tester!u@h JOIN #auto"); say(":srv 353 tester = #auto :@op tester"); say(":srv 366 tester #auto :End") }
                line.startsWith("PING") -> say("PONG :" + line.substringAfter(':'))
                line.startsWith("QUIT") -> { s.close(); break }
            }
        }
    }.apply { isDaemon = true; start() }

    private fun waitFor(timeoutMs: Long = 5000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(20) }
        fail("timeout; server received: $received")
    }

    @After fun tearDown() { net?.disconnect(); runCatching { server.close() } }

    @Test fun registersJoinsReceivesAndQuits() {
        startServer()
        val n = NetworkState(host, NetworkConfig(id = "c", name = "T", host = "127.0.0.1", port = server.localPort, tls = false, nick = "tester", autoJoin = listOf("#auto")))
        net = n
        n.connect()
        waitFor { n.status == Status.CONNECTED }
        assertTrue(received.any { it.startsWith("NICK tester") })
        assertTrue(received.any { it.startsWith("USER tester") })
        waitFor { n.findBuffer("#auto")?.members?.size == 2 }
        assertEquals("@", n.findBuffer("#auto")!!.members["op"]!!.prefixes)

        writer!!.apply { write(":op!u@h PRIVMSG #auto :hello tester\r\n"); flush() }
        waitFor { n.findBuffer("#auto")!!.messages.any { it.text == "hello tester" } }
        assertTrue(n.findBuffer("#auto")!!.messages.last().mention)

        n.sendInput(n.findBuffer("#auto")!!, "hi back")
        waitFor { received.contains("PRIVMSG #auto :hi back") }

        n.disconnect("bye")
        waitFor { received.any { it.startsWith("QUIT") } }
        waitFor { n.status == Status.DISCONNECTED }
    }

    @Test fun reconnectsAfterServerDrop() {
        val t = startServer()
        val n = NetworkState(host, NetworkConfig(id = "d", host = "127.0.0.1", port = server.localPort, tls = false, nick = "tester"))
        net = n
        n.connect()
        waitFor { n.status == Status.CONNECTED }
        // kill the connection from the server side
        writer!!.close()
        waitFor { n.status == Status.WAITING }
    }
}
