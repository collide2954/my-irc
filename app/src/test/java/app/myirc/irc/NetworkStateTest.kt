package app.myirc.irc

import app.myirc.data.AppSettings
import app.myirc.data.NetworkConfig
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class NetworkStateTest {
    private lateinit var host: FakeHost
    private lateinit var net: NetworkState
    private val sent get() = net.testSent

    @Before fun setUp() {
        host = FakeHost()
        net = NetworkState(host, NetworkConfig(id = "n1", name = "T", host = "h", nick = "me", autoJoin = listOf("#auto")))
        net.feed(":srv 001 me :Welcome")
        sent.clear()
    }

    @Test fun welcomeMarksConnectedAndJoinsAutoChannels() {
        val n = NetworkState(host, NetworkConfig(id = "n2", nick = "me", autoJoin = listOf("#a", "#b")))
        n.feed(":srv 001 me :Welcome")
        assertEquals(Status.CONNECTED, n.status)
        assertTrue(n.testSent.contains("JOIN #a,#b"))
    }

    @Test fun channelMessageGoesToChannelBufferWithSender() {
        net.feed(":bob!u@h JOIN #x")   // someone else joining unknown channel creates buffer
        net.feed(":bob!u@h PRIVMSG #x :hi there")
        val b = net.findBuffer("#x")!!
        assertEquals("hi there", b.messages.last().text)
        assertEquals("bob", b.messages.last().sender)
        assertEquals(1, b.unread)
    }

    @Test fun mentionIncrementsMentionsAndNotifies() {
        net.feed(":bob!u@h PRIVMSG #x :hey me, look")
        val b = net.findBuffer("#x")!!
        assertEquals(1, b.mentions)
        assertEquals(1, host.notified.size)
    }

    @Test fun privateMessageCreatesQueryAndNotifies() {
        net.feed(":bob!u@h PRIVMSG me :psst")
        val b = net.findBuffer("bob")!!
        assertEquals(BufferKind.QUERY, b.kind)
        assertEquals(1, host.notified.size)
    }

    @Test fun viewingBufferDoesNotCountUnread() {
        net.feed(":bob!u@h PRIVMSG #x :one")
        host.activeKey = net.findBuffer("#x")!!.key; host.foreground = true
        net.feed(":bob!u@h PRIVMSG #x :two")
        assertEquals(1, net.findBuffer("#x")!!.unread)
    }

    @Test fun actionCtcpBecomesActionMessage() {
        net.feed(":bob!u@h PRIVMSG #x :\u0001ACTION waves\u0001")
        assertEquals(MsgType.ACTION, net.findBuffer("#x")!!.messages.last().type)
        assertEquals("waves", net.findBuffer("#x")!!.messages.last().text)
    }

    @Test fun ctcpVersionIsAnswered() {
        net.feed(":bob!u@h PRIVMSG me :\u0001VERSION\u0001")
        assertTrue(sent.any { it.startsWith("NOTICE bob :\u0001VERSION") })
    }

    @Test fun pingGetsPong() {
        net.feed("PING :abc")
        assertEquals("PONG :abc", sent.single())
    }

    @Test fun namesBuildsSortedMembersWithPrefixes() {
        net.feed(":me!u@h JOIN #x")
        net.feed(":srv 353 me = #x :@op +voice plain")
        net.feed(":srv 366 me #x :End")
        val b = net.findBuffer("#x")!!
        assertEquals(3, b.members.size)
        assertEquals("@", b.members["op"]!!.prefixes)
        assertEquals("+", b.members["voice"]!!.prefixes)
    }

    @Test fun isupportPrefixIsParsed() {
        net.feed(":srv 005 me PREFIX=(qaohv)~&@%+ CHANTYPES=# NETWORK=Foo :are supported")
        net.feed(":me!u@h JOIN #x")
        net.feed(":srv 353 me = #x :~owner %half")
        net.feed(":srv 366 me #x :End")
        assertEquals("~", net.findBuffer("#x")!!.members["owner"]!!.prefixes)
        assertEquals("Foo", net.networkName)
    }

    @Test fun modeChangesMemberPrefix() {
        net.feed(":me!u@h JOIN #x")
        net.feed(":srv 353 me = #x :bob")
        net.feed(":srv 366 me #x :End")
        net.feed(":op!u@h MODE #x +o bob")
        assertEquals("@", net.findBuffer("#x")!!.members["bob"]!!.prefixes)
        net.feed(":op!u@h MODE #x -o bob")
        assertEquals("", net.findBuffer("#x")!!.members["bob"]!!.prefixes)
    }

    @Test fun modeWithKeyParamDoesNotShiftArguments() {
        net.feed(":me!u@h JOIN #x")
        net.feed(":srv 353 me = #x :bob")
        net.feed(":srv 366 me #x :End")
        net.feed(":op!u@h MODE #x +ko secret bob")
        assertEquals("@", net.findBuffer("#x")!!.members["bob"]!!.prefixes)
    }

    @Test fun partQuitNickUpdateMembers() {
        net.feed(":me!u@h JOIN #x")
        net.feed(":a!u@h JOIN #x"); net.feed(":b!u@h JOIN #x")
        net.feed(":a!u@h PART #x :bye")
        assertNull(net.findBuffer("#x")!!.members["a"])
        net.feed(":b!u@h NICK :c")
        assertNull(net.findBuffer("#x")!!.members["b"]); assertEquals("c", net.findBuffer("#x")!!.members["c"]!!.nick)
        net.feed(":c!u@h QUIT :gone")
        assertTrue(net.findBuffer("#x")!!.members.isEmpty())
    }

    @Test fun selfNickChangeUpdatesNick() {
        net.feed(":me!u@h NICK :me2")
        assertEquals("me2", net.nick)
    }

    @Test fun nickInUseDuringRegistrationTriesAlternative() {
        val n = NetworkState(host, NetworkConfig(id = "n3", nick = "me", altNick = "me_alt"))
        n.feed(":srv 433 * me :Nickname is already in use")
        assertTrue(n.testSent.contains("NICK me_alt"))
        n.feed(":srv 433 * me_alt :Nickname is already in use")
        assertTrue(n.testSent.contains("NICK me_alt_"))
    }

    @Test fun selfJoinAndPartPersistAutoJoin() {
        net.feed(":me!u@h JOIN #new")
        assertTrue(host.savedConfigs.last().autoJoin.contains("#new"))
        net.feed(":me!u@h PART #new")
        assertFalse(host.savedConfigs.last().autoJoin.contains("#new"))
    }

    @Test fun topicNumericsAndChanges() {
        net.feed(":me!u@h JOIN #x")
        net.feed(":srv 332 me #x :Welcome to x")
        assertEquals("Welcome to x", net.findBuffer("#x")!!.topic)
        net.feed(":op!u@h TOPIC #x :new")
        assertEquals("new", net.findBuffer("#x")!!.topic)
    }

    @Test fun channelListCollectsAndSorts() {
        net.feed(":srv 321 me Channel :Users Name")
        net.feed(":srv 322 me #small 3 :s")
        net.feed(":srv 322 me #big 300 :b")
        net.feed(":srv 323 me :End")
        assertEquals(listOf("#big", "#small"), net.channelList.map { it.name })
    }

    @Test fun capNegotiationRequestsAndEndsWithSasl() {
        val n = NetworkState(host, NetworkConfig(id = "n4", nick = "me", saslUser = "u", saslPassword = "p"))
        n.feed(":srv CAP * LS :multi-prefix sasl server-time unknown-cap")
        val req = n.testSent.last()
        assertTrue(req.startsWith("CAP REQ :"))
        assertEquals(setOf("server-time", "multi-prefix", "sasl"), req.removePrefix("CAP REQ :").split(' ').toSet())
        n.feed(":srv CAP * ACK :multi-prefix sasl server-time")
        assertTrue(n.testSent.contains("AUTHENTICATE PLAIN"))
        n.feed("AUTHENTICATE +")
        assertTrue(n.testSent.last().startsWith("AUTHENTICATE "))
        n.feed(":srv 903 me :SASL successful")
        assertEquals("CAP END", n.testSent.last())
    }

    @Test fun capWithoutAnythingWantedEnds() {
        val n = NetworkState(host, NetworkConfig(id = "n5", nick = "me"))
        n.feed(":srv CAP * LS :foo bar")
        assertEquals("CAP END", n.testSent.last())
    }

    // ---- user commands ----
    @Test fun sayInChannelSendsAndEchoesLocally() {
        net.feed(":me!u@h JOIN #x")
        val b = net.findBuffer("#x")!!
        net.sendInput(b, "hello")
        assertEquals("PRIVMSG #x :hello", sent.last())
        assertTrue(b.messages.last().self)
    }

    @Test fun echoMessageCapSuppressesLocalEcho() {
        net.feed(":srv CAP * ACK :echo-message")
        net.feed(":me!u@h JOIN #x")
        val b = net.findBuffer("#x")!!
        val before = b.messages.size
        net.sendInput(b, "hello")
        assertEquals(before, b.messages.size)
    }

    @Test fun doubleSlashSendsLiteralSlash() {
        net.feed(":me!u@h JOIN #x")
        net.sendInput(net.findBuffer("#x")!!, "//shrug")
        assertEquals("PRIVMSG #x :/shrug", sent.last())
    }

    @Test fun commands() {
        net.feed(":me!u@h JOIN #x")
        val b = net.findBuffer("#x")!!
        net.sendInput(b, "/me waves"); assertEquals("PRIVMSG #x :\u0001ACTION waves\u0001", sent.last())
        net.sendInput(b, "/nick neo"); assertEquals("NICK neo", sent.last())
        net.sendInput(b, "/join foo"); assertEquals("JOIN #foo", sent.last())
        net.sendInput(b, "/part"); assertEquals("PART #x", sent.last())
        net.sendInput(b, "/topic hello there"); assertEquals("TOPIC #x :hello there", sent.last())
        net.sendInput(b, "/kick bob spam"); assertEquals("KICK #x bob :spam", sent.last())
        net.sendInput(b, "/op bob"); assertEquals("MODE #x +o bob", sent.last())
        net.sendInput(b, "/whois bob"); assertEquals("WHOIS bob", sent.last())
        net.sendInput(b, "/msg bob hi"); assertEquals("PRIVMSG bob :hi", sent.last())
        assertNotNull(net.findBuffer("bob"))
        net.sendInput(b, "/away brb"); assertEquals("AWAY :brb", sent.last())
        net.sendInput(b, "/raw FOO bar"); assertEquals("FOO bar", sent.last())
    }

    @Test fun unknownCommandShowsError() {
        val b = net.server
        net.sendInput(b, "/bogus")
        assertEquals(MsgType.ERROR, b.messages.last().type)
    }

    @Test fun crlfInjectionIsStripped() {
        net.send("PRIVMSG #x :a\r\nQUIT")
        assertFalse(sent.last().contains('\n')); assertFalse(sent.last().contains('\r'))
    }

    @Test fun longMessagesAreSplit() {
        net.feed(":me!u@h JOIN #x")
        net.sendInput(net.findBuffer("#x")!!, "word ".repeat(200))
        assertTrue(sent.count { it.startsWith("PRIVMSG #x") } > 1)
        assertTrue(sent.all { it.toByteArray().size <= 512 })
    }

    @Test fun kickOfSelfMarksPartedAndRemovesAutoJoin() {
        net.feed(":me!u@h JOIN #x")
        net.feed(":op!u@h KICK #x me :bye")
        assertFalse(net.findBuffer("#x")!!.joined)
    }

    // ---- persistence ----
    @get:org.junit.Rule val tmp = org.junit.rules.TemporaryFolder()

    @Test fun messagesArePersistedAndRestoredIntoNewSession() {
        val store = FileHistoryStore(tmp.root)
        host.history = store
        val cfg = NetworkConfig(id = "p1", nick = "me")
        val a = NetworkState(host, cfg)
        a.feed(":srv 001 me :Welcome")
        a.feed(":bob!u@h PRIVMSG #x :first")
        a.feed(":bob!u@h PRIVMSG bob2 :ignored-other")  // not to me -> still query "bob"
        a.feed(":carl!u@h PRIVMSG me :dm")
        val b = NetworkState(host, cfg)
        assertEquals("first", b.findBuffer("#x")!!.messages.single { it.type == MsgType.MESSAGE }.text)
        assertEquals(BufferKind.QUERY, b.findBuffer("carl")!!.kind)
        assertFalse(b.findBuffer("#x")!!.joined)
        assertEquals(0, b.findBuffer("#x")!!.unread)
    }

    @Test fun closingBufferDeletesItsHistory() {
        host.history = FileHistoryStore(tmp.root)
        val n = NetworkState(host, NetworkConfig(id = "p2", nick = "me"))
        n.feed(":srv 001 me :Welcome")
        n.feed(":carl!u@h PRIVMSG me :dm")
        n.closeBuffer(n.findBuffer("carl")!!)
        assertNull(NetworkState(host, NetworkConfig(id = "p2", nick = "me")).findBuffer("carl"))
    }

    @Test fun clearCommandWipesStoredHistory() {
        host.history = FileHistoryStore(tmp.root)
        val n = NetworkState(host, NetworkConfig(id = "p3", nick = "me"))
        n.feed(":srv 001 me :Welcome")
        n.feed(":carl!u@h PRIVMSG me :dm")
        n.sendInput(n.findBuffer("carl")!!, "/clear")
        assertTrue(NetworkState(host, NetworkConfig(id = "p3", nick = "me")).findBuffer("carl")?.messages?.isEmpty() ?: true)
    }

    @Test fun transientInfoAndErrorsAreNotPersisted() {
        host.history = FileHistoryStore(tmp.root)
        val n = NetworkState(host, NetworkConfig(id = "p4", nick = "me"))
        n.feed(":srv 001 me :Welcome")
        n.feed(":carl!u@h PRIVMSG me :dm")
        n.sendInput(n.findBuffer("carl")!!, "/bogus")
        val again = NetworkState(host, NetworkConfig(id = "p4", nick = "me"))
        assertTrue(again.findBuffer("carl")!!.messages.none { it.type == MsgType.ERROR })
    }

    // ---- detach ----
    private fun joined(name: String): BufferState {
        net.feed(":me!u@h JOIN $name"); return net.findBuffer(name)!!
    }

    @Test fun detachHidesChannelPersistsAndDoesNotPart() {
        val b = joined("#x")
        sent.clear()
        net.detach(b)
        assertTrue(b.detached)
        assertTrue(b.joined)
        assertTrue(sent.none { it.startsWith("PART") })
        assertEquals(listOf("#x"), host.savedConfigs.last().detached)
        net.attach(b)
        assertFalse(b.detached)
        assertTrue(host.savedConfigs.last().detached.isEmpty())
    }

    @Test fun detachedChannelOnlyCountsAndNotifiesMentions() {
        val b = joined("#x")
        net.detach(b)
        net.feed(":bob!u@h PRIVMSG #x :just chatting")
        assertEquals(0, b.unread); assertTrue(host.notified.isEmpty())
        net.feed(":bob!u@h PRIVMSG #x :hey me!")
        assertEquals(1, b.mentions); assertEquals(1, host.notified.size)
        assertEquals(2, b.messages.count { it.type == MsgType.MESSAGE })  // still logged
    }

    @Test fun detachedStateSurvivesRestart() {
        val b = joined("#x"); net.detach(b)
        val again = NetworkState(host, net.config)
        assertTrue(again.isDetached("#X"))
    }

    @Test fun leavingChannelClearsDetached() {
        val b = joined("#x"); net.detach(b)
        net.feed(":me!u@h PART #x")
        assertFalse(net.isDetached("#x"))
    }

    @Test fun detachAttachCommands() {
        val b = joined("#x")
        net.sendInput(b, "/detach"); assertTrue(b.detached)
        net.sendInput(net.server, "/attach #x"); assertFalse(b.detached)
        net.sendInput(net.server, "/detach #x"); assertTrue(b.detached)
    }

    @Test fun cannotDetachQueriesOrServer() {
        net.feed(":bob!u@h PRIVMSG me :hi")
        net.detach(net.findBuffer("bob")!!); net.detach(net.server)
        assertTrue(host.savedConfigs.none { it.detached.isNotEmpty() })
    }

    // ---- reveal search result ----
    @Test fun revealFindsLoadedMessage() {
        val b = joined("#x")
        net.feed(":bob!u@h PRIVMSG #x :alpha"); net.feed(":bob!u@h PRIVMSG #x :beta")
        val target = b.messages.first { it.text == "alpha" }
        val id = net.reveal(b, target)
        assertEquals(target.id, id)
    }

    @Test fun revealLoadsOlderHistoryWithoutDuplicates() {
        val store = FileHistoryStore(tmp.root); host.history = store
        for (i in 1..400) store.append("r1", "#x", ChatMessage(MsgType.MESSAGE, "bob", "line $i", 1000L + i))
        val n = NetworkState(host, NetworkConfig(id = "r1", nick = "me"))
        val b = n.findBuffer("#x")!!
        assertTrue(b.messages.none { it.text == "line 5" })          // only latest restored
        val target = store.search("r1", "#x", "line 5", 500).first { it.text == "line 5" }
        val id = n.reveal(b, target)!!
        assertEquals("line 5", b.messages.first { it.id == id }.text)
        assertEquals(400, b.messages.count { it.type == MsgType.MESSAGE })
        assertEquals((1..400).map { "line $it" }, b.messages.map { it.text })
    }

    @Test fun revealReturnsNullWhenMissing() {
        val b = joined("#x")
        assertNull(net.reveal(b, ChatMessage(MsgType.MESSAGE, "zed", "never said", 5)))
    }

    // ---- per-buffer notification level ----
    @Test fun defaultsAreMentionsForChannelsAndAllForQueries() {
        val c = joined("#x")
        net.feed(":bob!u@h PRIVMSG me :hi")
        assertEquals(NotifyLevel.MENTIONS, net.notifyLevel(c))
        assertEquals(NotifyLevel.ALL, net.notifyLevel(net.findBuffer("bob")!!))
    }

    @Test fun allLevelNotifiesEveryChannelMessage() {
        val c = joined("#x")
        net.setNotifyLevel(c, NotifyLevel.ALL)
        net.feed(":bob!u@h PRIVMSG #x :plain chatter")
        assertEquals(1, host.notified.size)
    }

    @Test fun mutedNeverNotifiesNorBadgesMentions() {
        val c = joined("#x")
        net.setNotifyLevel(c, NotifyLevel.MUTED)
        net.feed(":bob!u@h PRIVMSG #x :hey me, look")
        assertTrue(host.notified.isEmpty())
        assertEquals(0, c.mentions)
        assertEquals(1, c.unread)           // still tracked quietly
    }

    @Test fun mutedQuerySilencesDirectMessages() {
        net.feed(":bob!u@h PRIVMSG me :one")
        val q = net.findBuffer("bob")!!
        host.notified.clear()
        val before = q.mentions
        net.setNotifyLevel(q, NotifyLevel.MUTED)
        net.feed(":bob!u@h PRIVMSG me :two")
        assertTrue(host.notified.isEmpty()); assertEquals(before, q.mentions)
    }

    @Test fun mentionsLevelOnQueryOnlyNotifiesWhenNamed() {
        net.feed(":bob!u@h PRIVMSG me :one")
        val q = net.findBuffer("bob")!!
        host.notified.clear()
        net.setNotifyLevel(q, NotifyLevel.MENTIONS)
        net.feed(":bob!u@h PRIVMSG me :nothing special")
        assertTrue(host.notified.isEmpty())
        net.feed(":bob!u@h PRIVMSG me :ok me, ping")
        assertEquals(1, host.notified.size)
    }

    @Test fun detachedAllStillOnlyNotifiesMentions() {
        val c = joined("#x"); net.setNotifyLevel(c, NotifyLevel.ALL); net.detach(c)
        net.feed(":bob!u@h PRIVMSG #x :chatter")
        assertTrue(host.notified.isEmpty())
    }

    @Test fun levelPersistsAndResetsToDefault() {
        val c = joined("#X")
        net.setNotifyLevel(c, NotifyLevel.MUTED)
        assertEquals(NotifyLevel.MUTED, NetworkState(host, net.config).notifyLevel(NetworkState(host, net.config).getBuffer("#x")))
        net.setNotifyLevel(c, NotifyLevel.MENTIONS)   // equals the channel default -> entry removed
        assertTrue(net.config.notifyLevels.isEmpty())
    }

    @Test fun closingBufferForgetsItsLevel() {
        val c = joined("#x"); net.setNotifyLevel(c, NotifyLevel.MUTED)
        net.closeBuffer(c)
        assertTrue(net.config.notifyLevels.isEmpty())
    }

    // ---- ignore ----
    @Test fun ignoredUserMessagesAreDropped() {
        net.sendInput(net.server, "/ignore troll")
        net.feed(":troll!u@h PRIVMSG #x :buy stuff")
        net.feed(":troll!u@h PRIVMSG me :psst")
        net.feed(":troll!u@h NOTICE me :hey")
        assertNull(net.findBuffer("#x")); assertNull(net.findBuffer("troll"))
        assertTrue(host.notified.isEmpty())
        assertTrue(net.server.messages.none { it.sender == "troll" })
    }

    @Test fun ignoreIsPersistedAndListed() {
        net.sendInput(net.server, "/ignore Troll")
        assertEquals(listOf("Troll"), host.savedConfigs.last().ignored)
        net.sendInput(net.server, "/ignore")
        assertTrue(net.server.messages.last().text.contains("Troll"))
        net.sendInput(net.server, "/ignore troll")                 // duplicate ignored
        assertEquals(1, net.config.ignored.size)
    }

    @Test fun unignoreRestoresMessages() {
        net.sendInput(net.server, "/ignore troll")
        net.sendInput(net.server, "/unignore TROLL")
        assertTrue(net.config.ignored.isEmpty())
        net.feed(":troll!u@h PRIVMSG #x :hello")
        assertEquals("hello", net.findBuffer("#x")!!.messages.last().text)
    }

    @Test fun nonIgnoredUsersUnaffectedAndEventsStillShown() {
        net.sendInput(net.server, "/ignore troll")
        net.feed(":bob!u@h PRIVMSG #x :hi")
        assertEquals("hi", net.findBuffer("#x")!!.messages.last().text)
        net.feed(":troll!u@h JOIN #x")
        assertTrue(net.findBuffer("#x")!!.members.containsKey("troll"))
    }
}
