package app.myirc.irc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.myirc.data.NetworkConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.time.Instant
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

enum class Status { DISCONNECTED, CONNECTING, REGISTERING, CONNECTED, WAITING }

/** One IRC network: connection lifecycle, protocol handling and all buffers. */
class NetworkState(val repo: IrcHost, cfg: NetworkConfig) {
    var config by mutableStateOf(cfg)
    var status by mutableStateOf(Status.DISCONNECTED)
    var statusText by mutableStateOf("")
    var nick by mutableStateOf(cfg.nick)
    var away by mutableStateOf(false)
    var networkName by mutableStateOf("")
    var channelList by mutableStateOf<List<ChannelInfo>>(emptyList())
    var listing by mutableStateOf(false)
    /** Completed WHOIS result for the UI to show; set to null when dismissed. */
    var whois by mutableStateOf<WhoisInfo?>(null)
    private val pendingWhois = HashMap<String, WhoisInfo>()
    private var autoAway = false
    val buffers = mutableStateListOf<BufferState>()
    val server: BufferState = BufferState(this, "*server*", BufferKind.SERVER).also { buffers.add(it) }

    val displayName: String get() = config.name.ifBlank { networkName.ifBlank { config.host } }
    val wantConnected: Boolean get() = want

    // --- protocol state ---
    private var want = false
    private var job: Job? = null
    private var out = Channel<String>(Channel.UNLIMITED)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var prefixModes = "ov"
    private var prefixChars = "@+"
    private var chanTypes = "#&"
    private var chanModes = listOf("beI", "k", "l", "imnpst")
    private var capsAvailable = emptySet<String>()
    private var capsEnabled = emptySet<String>()
    private var capBuffer = HashSet<String>()
    private var triedAlt = false
    private val pendingNames = HashMap<String, ArrayList<Member>>()
    private val pendingList = ArrayList<ChannelInfo>()
    private val pendingBans = HashMap<String, ArrayList<BanEntry>>()
    private var lastWho: BufferState? = null
    private var nickBase = cfg.nick

    private val wantedCaps = listOf(
        "server-time", "multi-prefix", "away-notify", "message-tags", "sasl", "extended-join",
        "userhost-in-names", "cap-notify", "chghost", "account-notify", "echo-message",
    )

    init {
        repo.history?.let { h ->
            for (name in h.buffers(cfg.id)) {
                val b = getBuffer(name)
                if (b.kind == BufferKind.CHANNEL) b.joined = false
                h.load(cfg.id, name, RESTORE_LIMIT).forEach { b.messages.add(it) }
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle

    fun connect() {
        if (job?.isActive == true) {
            wake.trySend(Unit); return
        }
        want = true
        job = repo.scope.launch { runLoop() }
        repo.onConnectionsChanged()
    }

    fun retryNow() {
        if (want) wake.trySend(Unit)
    }

    fun disconnect(message: String? = null) {
        want = false
        if (status == Status.CONNECTED || status == Status.REGISTERING) {
            out.trySend("QUIT :${message ?: repo.settings.quitMessage}")
            val j = job
            repo.scope.launch {
                delay(600); j?.cancel()
            }
        } else job?.cancel()
        repo.scope.launch { delay(700); if (!want) { status = Status.DISCONNECTED; statusText = ""; repo.onConnectionsChanged() } }
    }

    private suspend fun runLoop() {
        var attempt = 0
        while (want && currentJobActive()) {
            try {
                status = Status.CONNECTING
                statusText = "Connecting to ${config.host}…"
                info(server, "Connecting to ${config.host}:${config.port}${if (config.tls) " (TLS)" else ""}…")
                repo.onConnectionsChanged()
                val registered = connectOnce()
                if (registered) attempt = 0
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error(server, "Connection failed: ${e.message ?: e.javaClass.simpleName}")
            }
            markAllParted()
            if (!want) break
            attempt++
            val delaySec = minOf(5L * (1L shl minOf(attempt - 1, 5)), 120L)
            status = Status.WAITING
            statusText = "Reconnecting in ${delaySec}s"
            info(server, "Disconnected. Reconnecting in ${delaySec}s…")
            repo.onConnectionsChanged()
            withTimeoutOrNull(delaySec * 1000) { wake.receive() }
        }
        status = Status.DISCONNECTED
        statusText = ""
        repo.onConnectionsChanged()
    }

    private fun currentJobActive() = job?.isActive != false

    /** Returns true if registration completed. */
    private suspend fun connectOnce(): Boolean = withContext(Dispatchers.IO) {
        var registered = false
        val sock = openSocket()
        val watcher = launch { try { awaitCancellation() } finally { runCatching { sock.close() } } }
        out = Channel(Channel.UNLIMITED)
        val outCh = out
        try {
            sock.soTimeout = 300_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8), 16 * 1024)
            val os = sock.getOutputStream()
            val writer = launch {
                var burst = 0
                var windowStart = System.currentTimeMillis()
                for (line in outCh) {
                    val now = System.currentTimeMillis()
                    if (now - windowStart > 3000) { windowStart = now; burst = 0 }
                    if (++burst > 6) delay(350)
                    os.write((line + "\r\n").toByteArray(Charsets.UTF_8))
                    os.flush()
                }
            }
            val pinger = launch {
                while (isActive) { delay(90_000); outCh.trySend("PING :keepalive") }
            }
            // --- registration ---
            resetProtocolState()
            withContext(repo.ui) { status = Status.REGISTERING; statusText = "Registering…" }
            outCh.trySend("CAP LS 302")
            if (config.serverPassword.isNotEmpty()) outCh.trySend("PASS ${config.serverPassword}")
            outCh.trySend("NICK ${config.nick}")
            val user = config.username.ifBlank { config.nick }.filter { !it.isWhitespace() }
            outCh.trySend("USER $user 0 * :${config.realName.ifBlank { config.nick }}")

            while (isActive) {
                val line = reader.readLine() ?: break
                withContext(repo.ui) {
                    if (handleLine(line)) registered = true
                }
            }
            pinger.cancel(); writer.cancel()
        } finally {
            outCh.close()
            watcher.cancel()
            runCatching { sock.close() }
        }
        if (isActive && want) withContext(repo.ui) { error(server, "Connection closed by server") }
        registered
    }

    private fun openSocket(): Socket {
        val plain = Socket()
        plain.tcpNoDelay = true
        plain.keepAlive = true
        plain.connect(InetSocketAddress(config.host, config.port), 20_000)
        if (!config.tls) return plain
        val factory: SSLSocketFactory = if (config.trustAllCerts) {
            val tm = object : X509TrustManager {
                override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?) {}
                override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(tm), SecureRandom()) }.socketFactory
        } else SSLSocketFactory.getDefault() as SSLSocketFactory
        val ssl = factory.createSocket(plain, config.host, config.port, true) as SSLSocket
        ssl.startHandshake()
        if (!config.trustAllCerts) {
            val v: HostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
            if (!v.verify(config.host, ssl.session)) {
                ssl.close()
                throw javax.net.ssl.SSLPeerUnverifiedException("Certificate does not match ${config.host}")
            }
        }
        return ssl
    }

    private fun resetProtocolState() {
        prefixModes = "ov"; prefixChars = "@+"; chanTypes = "#&"
        chanModes = listOf("beI", "k", "l", "imnpst")
        capsAvailable = emptySet(); capsEnabled = emptySet(); capBuffer = HashSet()
        triedAlt = false
        pendingNames.clear()
        nick = config.nick
        nickBase = config.nick
    }

    private fun markAllParted() {
        away = false; autoAway = false
        for (b in buffers) if (b.kind == BufferKind.CHANNEL) { b.joined = false; b.members.clear(); b.resetChannelState() }
        listing = false
    }

    // ------------------------------------------------------------------ output helpers

    private var sentLog: ArrayList<String>? = null
    internal val testSent: ArrayList<String> get() = sentLog ?: ArrayList<String>().also { sentLog = it }

    /** Feeds one raw protocol line through the handler (used by tests). */
    internal fun feed(raw: String): Boolean { testSent; return handleLine(raw) }

    fun send(line: String) {
        val clean = line.replace("\r", "").replace("\n", " ")
        sentLog?.add(clean)
        out.trySend(clean)
    }

    private fun sendPrivmsg(target: String, text: String, ctcpAction: Boolean = false) {
        val max = 380
        val lines = text.split('\n')
        for (l in lines) {
            if (l.isEmpty()) continue
            for (chunk in splitMessage(l, max)) {
                send(if (ctcpAction) "PRIVMSG $target :\u0001ACTION $chunk\u0001" else "PRIVMSG $target :$chunk")
            }
        }
    }

    // ------------------------------------------------------------------ buffers

    fun isChannel(name: String) = name.isNotEmpty() && name[0] in chanTypes

    fun findBuffer(name: String): BufferState? {
        val lc = name.lowercase()
        return buffers.firstOrNull { it.kind != BufferKind.SERVER && it.name.lowercase() == lc }
    }

    fun getBuffer(name: String): BufferState = findBuffer(name) ?: run {
        val b = BufferState(this, name, if (isChannel(name)) BufferKind.CHANNEL else BufferKind.QUERY)
        // keep channels before queries
        val idx = if (b.kind == BufferKind.CHANNEL) {
            buffers.indexOfLast { it.kind != BufferKind.QUERY }.let { if (it < 0) buffers.size else it + 1 }
        } else buffers.size
        buffers.add(idx, b)
        b
    }

    fun clearBuffer(b: BufferState) {
        b.messages.clear()
        repo.history?.delete(config.id, b.name)
    }

    fun closeBuffer(b: BufferState) {
        if (b.kind == BufferKind.SERVER) return
        if (b.kind == BufferKind.CHANNEL && b.joined) send("PART ${b.name}")
        removeAutoJoin(b.name)
        removeDetached(b.name)
        if (config.notifyLevels.containsKey(b.name.lowercase())) {
            config = config.copy(notifyLevels = config.notifyLevels - b.name.lowercase()); repo.updateNetwork(config)
        }
        repo.history?.delete(config.id, b.name)
        buffers.remove(b)
        if (repo.activeKey == b.key) repo.activeKey = server.key
    }

    fun post(
        buf: BufferState, type: MsgType, sender: String?, text: String,
        time: Long = System.currentTimeMillis(), self: Boolean = false,
    ) {
        var mention = false
        if (type.isChat && !self && sender != null) {
            mention = repo.isMention(text, nick)
        }
        val msg = ChatMessage(type, sender, text, time, mention, self)
        buf.add(msg)
        if (buf.kind != BufferKind.SERVER && (type.isChat || type == MsgType.TOPIC)) repo.history?.append(config.id, buf.name, msg)
        if (type.isChat && !self) {
            val viewing = repo.isViewing(buf)
            val dm = buf.kind == BufferKind.QUERY
            val level = notifyLevel(buf)
            // Does this message deserve attention under the buffer's notification level?
            val attention = when (level) {
                NotifyLevel.ALL -> !buf.detached || mention
                NotifyLevel.MENTIONS -> mention
                NotifyLevel.MUTED -> false
            }
            val quiet = buf.detached && !mention   // detached channels only speak up for mentions
            if (!viewing && buf.kind != BufferKind.SERVER && !quiet) {
                buf.unread++
                if (attention) buf.mentions++
            }
            if (attention && !viewing && sender != null) {
                repo.notify(buf, sender, if (type == MsgType.ACTION) "* $sender $text" else text)
            }
        }
    }

    private fun info(b: BufferState, text: String) = post(b, MsgType.INFO, null, text)
    private fun error(b: BufferState, text: String) = post(b, MsgType.ERROR, null, text)

    /** Where to display "global" replies (whois etc.): the buffer the user is looking at on this network. */
    private fun activeOrServer(): BufferState =
        repo.activeBuffer()?.takeIf { it.net === this } ?: server

    // ------------------------------------------------------------------ protocol

    /** @return true when the welcome (001) was received by this line. */
    private fun handleLine(raw: String): Boolean {
        val m = IrcLine.parse(raw) ?: return false
        val time = m.tags["time"]?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: System.currentTimeMillis()
        val cmd = m.command
        var welcomed = false
        when (cmd) {
            "PING" -> send("PONG :${m.last}")
            "CAP" -> handleCap(m)
            "AUTHENTICATE" -> if (m.param(0) == "+") authenticate()
            "900" -> info(server, "Logged in as ${m.param(2)}")
            "903" -> { info(server, "SASL authentication successful"); send("CAP END") }
            "902", "904", "905", "906", "907", "908" -> { error(server, "SASL authentication failed: ${m.last}"); send("CAP END") }
            "001" -> {
                nick = m.param(0)
                status = Status.CONNECTED
                statusText = "Connected"
                info(server, m.last)
                welcomed = true
                onRegistered()
            }
            "002", "003", "004" -> info(server, m.params.drop(1).joinToString(" "))
            "005" -> handleIsupport(m)
            "372", "375", "376", "422" -> if (repo.settings.showMotd && cmd != "422") info(server, m.last)
            "433", "432" -> handleNickError(m)
            "NICK" -> handleNick(m, time)
            "JOIN" -> handleJoin(m, time)
            "PART" -> handlePart(m, time)
            "QUIT" -> handleQuit(m, time)
            "KICK" -> handleKick(m, time)
            "MODE" -> handleMode(m, time)
            "TOPIC" -> {
                val b = findBuffer(m.param(0)) ?: return false
                b.topic = m.last
                post(b, MsgType.TOPIC, m.nick, "${m.nick} changed the topic to: ${stripFormatting(m.last)}", time)
            }
            "PRIVMSG", "NOTICE" -> handleMessage(m, time)
            "INVITE" -> {
                info(activeOrServer(), "${m.nick} invited you to ${m.last}")
                repo.notify(server, m.nick ?: "Invite", "invited you to ${m.last}")
            }
            "AWAY" -> {}
            "ACCOUNT", "CHGHOST" -> {}
            "ERROR" -> error(server, m.last)
            "332" -> getBuffer(m.param(1)).topic = m.last
            "333" -> {}
            "331" -> findBuffer(m.param(1))?.topic = ""
            "353" -> {
                val chan = m.param(2)
                val list = pendingNames.getOrPut(chan.lowercase()) { ArrayList() }
                for (e in m.last.split(' ')) {
                    if (e.isEmpty()) continue
                    var i = 0
                    while (i < e.length && e[i] in prefixChars) i++
                    val n = e.substring(i).substringBefore('!')
                    list.add(Member(n, e.substring(0, i)))
                }
            }
            "366" -> {
                val chan = m.param(1)
                val b = getBuffer(chan)
                val list = pendingNames.remove(chan.lowercase()) ?: ArrayList()
                b.members.clear()
                for (mem in list) b.members[mem.nick.lowercase()] = mem
            }
            "321" -> { pendingList.clear(); listing = true }
            "322" -> pendingList.add(ChannelInfo(m.param(1), m.param(2).toIntOrNull() ?: 0, stripFormatting(m.last)))
            "323" -> { channelList = pendingList.sortedByDescending { it.users }; pendingList.clear(); listing = false }
            "301" -> {
                val p = pendingWhois[m.param(1).lowercase()]
                if (p != null) pendingWhois[m.param(1).lowercase()] = p.copy(away = m.last)
                else info(activeOrServer(), "${m.param(1)} is away: ${m.last}")
            }
            "305" -> { away = false; info(activeOrServer(), "You are no longer marked as away") }
            "306" -> { away = true; info(activeOrServer(), "You are now marked as away") }
            "311" -> pendingWhois[m.param(1).lowercase()] =
                WhoisInfo(m.param(1), user = m.param(2), host = m.param(3), realName = stripFormatting(m.last))
            "312" -> whoisUpdate(m.param(1)) { it.copy(server = m.param(2), serverInfo = m.last) }
            "313" -> whoisUpdate(m.param(1)) { it.copy(operator = true) }
            "317" -> whoisUpdate(m.param(1)) { it.copy(idleSeconds = m.param(2).toLongOrNull(), signon = m.param(3).toLongOrNull()) }
            "319" -> whoisUpdate(m.param(1)) { it.copy(channels = it.channels + m.last.split(' ').filter { c -> c.isNotEmpty() }) }
            "330" -> whoisUpdate(m.param(1)) { it.copy(account = m.param(2)) }
            "671" -> whoisUpdate(m.param(1)) { it.copy(secure = true) }
            "318" -> pendingWhois.remove(m.param(1).lowercase())?.let { whois = it }
            "320", "275" -> {}
            "315", "369" -> {}
            "324" -> findBuffer(m.param(1))?.let { b ->
                val cm = applyModes(ChanModes(), m.param(2), m.params.drop(3), chanModes, prefixModes)
                b.modes = cm.flags; b.chanKey = cm.key; b.limit = cm.limit
            }
            "367" -> pendingBans.getOrPut(m.param(1).lowercase()) { ArrayList() }
                .add(BanEntry(m.param(2), m.param(3).substringBefore('!'), m.param(4).toLongOrNull() ?: 0))
            "368" -> findBuffer(m.param(1))?.bans = pendingBans.remove(m.param(1).lowercase()) ?: emptyList()
            "728" -> pendingBans.getOrPut(m.param(1).lowercase() + "\u0000q") { ArrayList() }
                .add(BanEntry(m.param(3), m.param(4).substringBefore('!'), m.param(5).toLongOrNull() ?: 0))
            "729" -> findBuffer(m.param(1))?.quiets = pendingBans.remove(m.param(1).lowercase() + "\u0000q") ?: emptyList()
            "329" -> {}
            "401", "402", "403", "404", "405", "406", "421", "442", "461", "471", "472", "473", "474", "475", "476", "477",
            "481", "482", "483", "441", "443", "467", "437", "438", "384", "447" -> {
                pendingWhois.remove(m.param(1).lowercase())
                val target = findBuffer(m.param(1)) ?: activeOrServer()
                error(target, "${m.param(1)}: ${m.last}".removePrefix(": "))
            }
            else -> {
                val num = cmd.toIntOrNull()
                if (num != null) {
                    if (num >= 400) error(activeOrServer(), m.params.drop(1).joinToString(" "))
                    else info(server, m.params.drop(1).joinToString(" "))
                }
            }
        }
        return welcomed
    }

    private fun whoisUpdate(nick: String, f: (WhoisInfo) -> WhoisInfo) {
        val k = nick.lowercase()
        pendingWhois[k]?.let { pendingWhois[k] = f(it) }
    }

    private fun handleCap(m: IrcLine) {
        when (m.param(1).uppercase()) {
            "LS", "NEW" -> {
                val more = m.param(2) == "*"
                val list = if (m.params.size >= 4) m.param(3) else m.param(2)
                for (c in list.split(' ')) if (c.isNotEmpty()) capBuffer.add(c.substringBefore('='))
                if (more) return
                capsAvailable = capsAvailable + capBuffer
                val want = wantedCaps.filter { it in capBuffer && !(it == "sasl" && config.saslPassword.isEmpty()) }
                capBuffer = HashSet()
                if (want.isNotEmpty()) send("CAP REQ :${want.joinToString(" ")}")
                else if (status != Status.CONNECTED) send("CAP END")
            }
            "ACK" -> {
                val acked = m.last.split(' ').filter { it.isNotEmpty() }.map { it.removePrefix("-") }
                capsEnabled = capsEnabled + acked
                if ("sasl" in acked && config.saslPassword.isNotEmpty()) send("AUTHENTICATE PLAIN")
                else if (status != Status.CONNECTED) send("CAP END")
            }
            "NAK" -> if (status != Status.CONNECTED) send("CAP END")
        }
    }

    private fun authenticate() {
        val user = config.saslUser.ifBlank { config.nick }
        val payload = "\u0000$user\u0000${config.saslPassword}".toByteArray(Charsets.UTF_8)
        val b64 = java.util.Base64.getEncoder().encodeToString(payload)
        var i = 0
        while (i < b64.length) {
            send("AUTHENTICATE ${b64.substring(i, minOf(i + 400, b64.length))}")
            i += 400
        }
        if (b64.length % 400 == 0) send("AUTHENTICATE +")
    }

    private fun handleIsupport(m: IrcLine) {
        for (t in m.params.drop(1).dropLast(1)) {
            val k = t.substringBefore('=')
            val v = t.substringAfter('=', "")
            when (k) {
                "PREFIX" -> {
                    val r = Regex("""\((.*)\)(.*)""").matchEntire(v)
                    if (r != null) { prefixModes = r.groupValues[1]; prefixChars = r.groupValues[2] }
                }
                "CHANTYPES" -> if (v.isNotEmpty()) chanTypes = v
                "CHANMODES" -> chanModes = v.split(',').let { if (it.size >= 4) it else chanModes }
                "NETWORK" -> networkName = v
            }
        }
    }

    private fun onRegistered() {
        away = false
        if (config.nickServPassword.isNotEmpty() && "sasl" !in capsEnabled)
            send("PRIVMSG NickServ :IDENTIFY ${config.nickServPassword}")
        for (c in config.onConnect) {
            val line = c.trim()
            if (line.isNotEmpty()) runCommand(server, line.removePrefix("/"), true)
        }
        val chans = LinkedHashSet<String>()
        buffers.filter { it.kind == BufferKind.CHANNEL }.forEach { chans.add(it.name) }
        chans.addAll(config.autoJoin)
        val delayJoin = config.nickServPassword.isNotEmpty() && "sasl" !in capsEnabled
        if (chans.isNotEmpty()) {
            repo.scope.launch {
                if (delayJoin) delay(1500)
                chans.chunked(8).forEach { send("JOIN ${it.joinToString(",")}"); }
            }
        }
    }

    private fun handleNickError(m: IrcLine) {
        if (status != Status.CONNECTED) {
            val next = if (!triedAlt && config.altNick.isNotBlank()) { triedAlt = true; config.altNick } else { nickBase + "_" }
            nickBase = next
            send("NICK $next")
            nick = next
        } else error(activeOrServer(), "${m.param(1)}: ${m.last}")
    }

    private fun isMe(n: String?) = n != null && n.equals(nick, true)

    private fun handleNick(m: IrcLine, time: Long) {
        val old = m.nick ?: return
        val new = m.last
        val self = isMe(old)
        if (self) nick = new
        for (b in buffers) {
            if (b.kind == BufferKind.CHANNEL) {
                val mem = b.members.remove(old.lowercase()) ?: continue
                b.members[new.lowercase()] = mem.copy(nick = new)
                post(b, MsgType.NICK, old, if (self) "You are now known as $new" else "$old is now known as $new", time)
            } else if (b.kind == BufferKind.QUERY && b.name.equals(old, true)) {
                info(b, "$old is now known as $new")
                if (!self && findBuffer(new) == null) {
                    val wasActive = repo.activeKey == b.key
                    repo.history?.rename(config.id, b.name, new)
                    b.name = new
                    if (wasActive) repo.activeKey = b.key
                }
            }
        }
    }

    private fun handleJoin(m: IrcLine, time: Long) {
        val n = m.nick ?: return
        val chan = m.param(0)
        val b = getBuffer(chan)
        if (isMe(n)) {
            b.joined = true
            b.members.clear()
            addAutoJoin(chan)
            post(b, MsgType.JOIN, n, "You joined $chan", time)
            if (repo.activeKey == null || repo.pendingFocus == b.key) {
                repo.activeKey = b.key; repo.pendingFocus = null
            }
        } else {
            b.members[n.lowercase()] = Member(n)
            post(b, MsgType.JOIN, n, "$n joined", time)
        }
    }

    private fun handlePart(m: IrcLine, time: Long) {
        val n = m.nick ?: return
        val b = findBuffer(m.param(0)) ?: return
        val reason = if (m.params.size > 1) " (${stripFormatting(m.last)})" else ""
        if (isMe(n)) {
            b.joined = false
            b.members.clear(); b.resetChannelState()
            removeAutoJoin(b.name)
            removeDetached(b.name)
            post(b, MsgType.PART, n, "You left ${b.name}$reason", time)
        } else {
            b.members.remove(n.lowercase())
            post(b, MsgType.PART, n, "$n left$reason", time)
        }
    }

    private fun handleQuit(m: IrcLine, time: Long) {
        val n = m.nick ?: return
        val reason = if (m.params.isNotEmpty() && m.last.isNotBlank()) " (${stripFormatting(m.last)})" else ""
        for (b in buffers) {
            if (b.kind == BufferKind.CHANNEL && b.members.remove(n.lowercase()) != null) {
                post(b, MsgType.QUIT, n, "$n quit$reason", time)
            } else if (b.kind == BufferKind.QUERY && b.name.equals(n, true)) {
                info(b, "$n quit$reason")
            }
        }
    }

    private fun handleKick(m: IrcLine, time: Long) {
        val b = findBuffer(m.param(0)) ?: return
        val victim = m.param(1)
        val reason = if (m.params.size > 2) " (${stripFormatting(m.last)})" else ""
        if (isMe(victim)) {
            b.joined = false
            b.members.clear(); b.resetChannelState()
            removeAutoJoin(b.name)
            removeDetached(b.name)
            post(b, MsgType.KICK, m.nick, "You were kicked by ${m.nick}$reason", time)
        } else {
            b.members.remove(victim.lowercase())
            post(b, MsgType.KICK, m.nick, "${m.nick} kicked $victim$reason", time)
        }
    }

    private fun handleMode(m: IrcLine, time: Long) {
        val target = m.param(0)
        if (!isChannel(target)) {
            info(server, "Mode ${m.param(1)} set on $target")
            return
        }
        val b = findBuffer(target) ?: return
        val modes = m.param(1)
        var adding = true
        var argIdx = 2
        for (c in modes) {
            when {
                c == '+' -> adding = true
                c == '-' -> adding = false
                c in prefixModes -> {
                    val who = m.param(argIdx++)
                    val ch = prefixChars[prefixModes.indexOf(c)]
                    val cur = b.members[who.lowercase()] ?: continue
                    var p = cur.prefixes
                    p = if (adding) { if (ch in p) p else p + ch } else p.replace(ch.toString(), "")
                    p = p.toList().sortedBy { prefixChars.indexOf(it) }.joinToString("")
                    b.members[who.lowercase()] = cur.copy(prefixes = p)
                }
                c in chanModes[0] -> {
                    val mask = m.param(argIdx++)
                    val entry = BanEntry(mask, m.nick ?: "", System.currentTimeMillis() / 1000)
                    when (c) {
                        'b' -> b.bans = if (adding) b.bans + entry else b.bans.filterNot { it.mask.equals(mask, true) }
                        'q' -> b.quiets = if (adding) b.quiets + entry else b.quiets.filterNot { it.mask.equals(mask, true) }
                    }
                }
                c in chanModes[1] -> argIdx++
                c in chanModes[2] -> if (adding) argIdx++
            }
        }
        val cm = applyModes(ChanModes(b.modes, b.chanKey, b.limit), modes, m.params.drop(2), chanModes, prefixModes)
        b.modes = cm.flags; b.chanKey = cm.key; b.limit = cm.limit
        post(b, MsgType.MODE, m.nick, "${m.nick ?: m.prefix} sets mode ${m.params.drop(1).joinToString(" ")}", time)
    }

    private fun handleMessage(m: IrcLine, time: Long) {
        if (!isMe(m.nick) && isIgnored(config.ignored, m.prefix ?: "")) return
        val isNotice = m.command == "NOTICE"
        val target = m.param(0)
        var text = m.last
        val from = m.nick ?: m.prefix ?: ""
        val fromServer = m.prefix == null || m.isServerPrefix || !m.prefix.contains('!')
        val self = isMe(from) && "echo-message" in capsEnabled
        var type = if (isNotice) MsgType.NOTICE else MsgType.MESSAGE

        // CTCP
        if (text.length >= 2 && text.startsWith("\u0001")) {
            val body = text.trim('\u0001')
            val cmd = body.substringBefore(' ').uppercase()
            val arg = body.substringAfter(' ', "")
            if (cmd == "ACTION") { type = MsgType.ACTION; text = arg } else {
                if (!isNotice && !self) {
                    when (cmd) {
                        "VERSION" -> send("NOTICE $from :\u0001VERSION MyIRC 1.0 (Android)\u0001")
                        "PING" -> send("NOTICE $from :\u0001PING $arg\u0001")
                        "TIME" -> send("NOTICE $from :\u0001TIME ${java.util.Date()}\u0001")
                        "CLIENTINFO" -> send("NOTICE $from :\u0001CLIENTINFO ACTION PING TIME VERSION\u0001")
                    }
                    info(activeOrServer(), "CTCP $cmd request from $from")
                } else if (isNotice) info(activeOrServer(), "CTCP $cmd reply from $from: $arg")
                return
            }
        }

        if (isChannel(target) || (target.length > 1 && target.substring(1).let { isChannel(it) } && target[0] in prefixChars)) {
            val chan = target.trimStart(*prefixChars.toCharArray())
            val b = getBuffer(chan)
            post(b, type, from, text, time, self = self || isMe(from))
        } else if (isNotice && (fromServer || findBuffer(from) == null)) {
            // Services/server notices: show in the active buffer if it is a query, otherwise server buffer
            val label = if (fromServer) null else from
            if (label != null) post(server, MsgType.NOTICE, label, text, time)
            else post(server, MsgType.INFO, null, text, time)
        } else {
            // private message / query
            val peer = if (isMe(from)) target else from
            val b = getBuffer(peer)
            post(b, type, from, text, time, self = isMe(from))
        }
    }

    // ------------------------------------------------------------------ ignore list

    fun isIgnoredNick(nick: String) = config.ignored.any { it.equals(nick, true) }

    /** @return false if it was already on the list. */
    fun ignore(pattern: String): Boolean {
        if (config.ignored.any { it.equals(pattern, true) }) return false
        config = config.copy(ignored = config.ignored + pattern); repo.updateNetwork(config)
        return true
    }

    fun unignore(pattern: String): Boolean {
        if (config.ignored.none { it.equals(pattern, true) }) return false
        config = config.copy(ignored = config.ignored.filterNot { it.equals(pattern, true) }); repo.updateNetwork(config)
        return true
    }

    // ------------------------------------------------------------------ channel settings

    fun hasOpRank(prefixes: String): Boolean {
        val opIdx = prefixModes.indexOf('o')
        if (opIdx < 0) return false
        return prefixes.any { c -> prefixChars.indexOf(c).let { it in 0..opIdx } }
    }

    /** Asks the server for the channel's modes, ban list and (where supported) quiet list. */
    fun requestChannelInfo(b: BufferState) {
        if (b.kind != BufferKind.CHANNEL) return
        send("MODE ${b.name}"); send("MODE ${b.name} +b")
        if ('q' in chanModes[0]) send("MODE ${b.name} +q")
    }

    fun setChannelFlag(b: BufferState, flag: Char, on: Boolean) = send("MODE ${b.name} ${if (on) '+' else '-'}$flag")
    fun setChannelKey(b: BufferState, key: String?) = send(if (key.isNullOrBlank()) "MODE ${b.name} -k *" else "MODE ${b.name} +k $key")
    fun setChannelLimit(b: BufferState, limit: Int?) = send(if (limit == null) "MODE ${b.name} -l" else "MODE ${b.name} +l $limit")

    // ------------------------------------------------------------------ away

    /** Marks us away/back automatically (e.g. screen off) without overriding a manual /away. */
    fun setAutoAway(on: Boolean, message: String) {
        if (on) {
            if (status != Status.CONNECTED || away || autoAway) return
            autoAway = true
            send("AWAY :$message")
        } else {
            if (!autoAway) return
            autoAway = false
            if (status == Status.CONNECTED) send("AWAY")
        }
    }

    // ------------------------------------------------------------------ notification levels

    private fun defaultLevel(kind: BufferKind) = if (kind == BufferKind.QUERY) NotifyLevel.ALL else NotifyLevel.MENTIONS

    fun notifyLevel(b: BufferState): NotifyLevel =
        config.notifyLevels[b.name.lowercase()]?.let { v -> NotifyLevel.entries.firstOrNull { it.name == v } }
            ?: defaultLevel(b.kind)

    fun setNotifyLevel(b: BufferState, level: NotifyLevel) {
        val key = b.name.lowercase()
        val map = config.notifyLevels.toMutableMap()
        if (level == defaultLevel(b.kind)) map.remove(key) else map[key] = level.name
        config = config.copy(notifyLevels = map); repo.updateNetwork(config)
    }

    // ------------------------------------------------------------------ detach / reveal

    fun isDetached(name: String) = config.detached.any { it.equals(name, true) }

    /** Hides a joined channel in the Detached section; it stays joined and logged. */
    fun detach(b: BufferState) {
        if (b.kind != BufferKind.CHANNEL || isDetached(b.name)) return
        config = config.copy(detached = config.detached + b.name); repo.updateNetwork(config)
        if (repo.activeKey == b.key) repo.activeKey = server.key
    }

    fun attach(b: BufferState) {
        if (!isDetached(b.name)) return
        removeDetached(b.name)
    }

    private fun removeDetached(name: String) {
        if (!isDetached(name)) return
        config = config.copy(detached = config.detached.filterNot { it.equals(name, true) }); repo.updateNetwork(config)
    }

    private fun sameMessage(a: ChatMessage, b: ChatMessage) = a.time == b.time && a.sender == b.sender && a.text == b.text

    /**
     * Makes sure [target] (e.g. a search hit) is present in [b]'s message list, loading older saved history if needed.
     * @return the id of the in-memory message, or null if it can't be found.
     */
    fun reveal(b: BufferState, target: ChatMessage): Long? {
        b.messages.firstOrNull { sameMessage(it, target) }?.let { return it.id }
        val h = repo.history ?: return null
        val have = b.messages.map { Triple(it.time, it.sender, it.text) }.toHashSet()
        val firstTime = b.messages.firstOrNull { it.type.isChat || it.type == MsgType.TOPIC }?.time ?: Long.MAX_VALUE
        val older = h.load(config.id, b.name, Int.MAX_VALUE / 2)
            .filter { it.time <= firstTime && Triple(it.time, it.sender, it.text) !in have }
        if (older.isEmpty()) return null
        b.messages.addAll(0, older)
        return b.messages.firstOrNull { sameMessage(it, target) }?.id
    }

    // ------------------------------------------------------------------ auto-join persistence

    private fun addAutoJoin(chan: String) {
        if (config.autoJoin.any { it.equals(chan, true) }) return
        config = config.copy(autoJoin = config.autoJoin + chan); repo.updateNetwork(config)
    }

    private fun removeAutoJoin(chan: String) {
        if (config.autoJoin.none { it.equals(chan, true) }) return
        config = config.copy(autoJoin = config.autoJoin.filterNot { it.equals(chan, true) }); repo.updateNetwork(config)
    }

    private companion object { const val RESTORE_LIMIT = 150 }

    // ------------------------------------------------------------------ user input

    fun sendInput(bufferName: String, text: String) {
        val b = if (bufferName == "*server*") server else findBuffer(bufferName) ?: return
        sendInput(b, text)
    }

    fun sendInput(b: BufferState, text: String) {
        for (line in text.split('\n')) {
            if (line.isBlank()) continue
            val expanded = expandAlias(parseAliases(repo.settings.aliases), line)
            if (expanded != null) { if (expanded.startsWith("/")) runCommand(b, expanded.substring(1), false) else say(b, expanded) }
            else if (line.startsWith("/") && !line.startsWith("//")) runCommand(b, line.substring(1), false)
            else say(b, line.removePrefix("/"))
        }
    }

    private fun say(b: BufferState, text: String) {
        if (b.kind == BufferKind.SERVER) { error(b, "You can't send messages to the server buffer. Try /join #channel"); return }
        if (status != Status.CONNECTED) { error(b, "Not connected"); return }
        if (b.kind == BufferKind.CHANNEL && !b.joined) { error(b, "You are not in ${b.name}"); return }
        sendPrivmsg(b.name, text)
        if ("echo-message" !in capsEnabled) post(b, MsgType.MESSAGE, nick, text, self = true)
    }

    fun runCommand(b: BufferState, input: String, silentErrors: Boolean) {
        val cmd = input.substringBefore(' ').lowercase()
        val rest = input.substringAfter(' ', "").trim()
        fun need(): Boolean {
            if (status != Status.CONNECTED) { error(b, "Not connected"); return false }
            return true
        }
        fun chan(arg: String) = arg.takeIf { it.isNotEmpty() && isChannel(it) } ?: if (b.kind == BufferKind.CHANNEL) b.name else null
        when (cmd) {
            "join", "j" -> {
                if (!need()) return
                if (rest.isEmpty()) { error(b, "Usage: /join #channel [key]"); return }
                val parts = rest.split(' ')
                val name = parts[0].let { if (isChannel(it)) it else "#$it" }
                repo.pendingFocus = bufferKey(config.id, name)
                send("JOIN $name${if (parts.size > 1) " " + parts[1] else ""}")
            }
            "part", "leave" -> {
                if (!need()) return
                val c = chan(rest.substringBefore(' ')) ?: run { error(b, "Usage: /part [#channel] [reason]"); return }
                val reason = if (isChannel(rest.substringBefore(' '))) rest.substringAfter(' ', "") else rest
                send(if (reason.isBlank()) "PART $c" else "PART $c :$reason")
            }
            "close" -> closeBuffer(b)
            "ignore" -> {
                if (rest.isEmpty()) {
                    info(b, if (config.ignored.isEmpty()) "Ignore list is empty" else "Ignoring: ${config.ignored.joinToString(", ")}")
                } else ignore(rest.substringBefore(' ')).let { added ->
                    info(b, if (added) "Ignoring ${rest.substringBefore(' ')}" else "${rest.substringBefore(' ')} is already ignored")
                }
            }
            "unignore" -> {
                if (rest.isEmpty()) { error(b, "Usage: /unignore <nick|mask>"); return }
                info(b, if (unignore(rest.substringBefore(' '))) "No longer ignoring ${rest.substringBefore(' ')}" else "${rest.substringBefore(' ')} was not ignored")
            }
            "detach", "attach" -> {
                val t = (if (rest.isNotEmpty()) findBuffer(rest.substringBefore(' ')) else b)?.takeIf { it.kind == BufferKind.CHANNEL }
                    ?: run { error(b, "Usage: /$cmd #channel"); return }
                if (cmd == "detach") detach(t) else attach(t)
            }
            "msg", "m", "privmsg" -> {
                if (!need()) return
                val t = rest.substringBefore(' ')
                val msg = rest.substringAfter(' ', "")
                if (t.isEmpty() || msg.isEmpty()) { error(b, "Usage: /msg <nick|#channel> <message>"); return }
                sendPrivmsg(t, msg)
                if ("echo-message" !in capsEnabled) post(getBuffer(t), MsgType.MESSAGE, nick, msg, self = true)
                repo.activeKey = getBuffer(t).key
            }
            "query", "q" -> {
                val t = rest.substringBefore(' ')
                if (t.isEmpty()) { error(b, "Usage: /query <nick> [message]"); return }
                val qb = getBuffer(t)
                repo.activeKey = qb.key
                val msg = rest.substringAfter(' ', "")
                if (msg.isNotEmpty() && need()) { sendPrivmsg(t, msg); if ("echo-message" !in capsEnabled) post(qb, MsgType.MESSAGE, nick, msg, self = true) }
            }
            "me", "action" -> {
                if (!need()) return
                if (b.kind == BufferKind.SERVER) { error(b, "Can't /me in the server buffer"); return }
                sendPrivmsg(b.name, rest, true)
                if ("echo-message" !in capsEnabled) post(b, MsgType.ACTION, nick, rest, self = true)
            }
            "notice" -> {
                if (!need()) return
                val t = rest.substringBefore(' '); val msg = rest.substringAfter(' ', "")
                send("NOTICE $t :$msg")
                post(b, MsgType.NOTICE, nick, "→ $t: $msg", self = true)
            }
            "nick" -> { if (rest.isEmpty()) error(b, "Usage: /nick <newnick>") else send("NICK $rest") }
            "topic" -> {
                if (!need()) return
                val c = b.takeIf { it.kind == BufferKind.CHANNEL }?.name ?: run { error(b, "Not in a channel"); return }
                if (rest.isEmpty()) info(b, "Topic: ${stripFormatting(b.topic).ifBlank { "(none)" }}") else send("TOPIC $c :$rest")
            }
            "whois", "w" -> { if (need()) send("WHOIS ${rest.ifEmpty { if (b.kind == BufferKind.QUERY) b.name else nick }}") }
            "whowas" -> { if (need()) send("WHOWAS $rest") }
            "away" -> { if (need()) { autoAway = false; send(if (rest.isEmpty()) "AWAY" else "AWAY :$rest") } }
            "back" -> { if (need()) { autoAway = false; send("AWAY") } }
            "list" -> { if (need()) { channelList = emptyList(); send(if (rest.isEmpty()) "LIST" else "LIST $rest") } }
            "names" -> { if (need()) { val c = chan(rest) ?: return; send("NAMES $c") } }
            "mode" -> {
                if (!need()) return
                if (rest.isEmpty()) { chan("")?.let { send("MODE $it") } ?: send("MODE $nick") }
                else send("MODE ${if (isChannel(rest.substringBefore(' ')) || rest.startsWith(nick)) rest else (chan("")?.let { "$it " } ?: "") + rest}")
            }
            "op", "deop", "voice", "devoice" -> {
                if (!need()) return
                val c = chan("") ?: run { error(b, "Not in a channel"); return }
                val m = mapOf("op" to "+o", "deop" to "-o", "voice" to "+v", "devoice" to "-v")[cmd]!!
                val nicks = rest.split(' ').filter { it.isNotEmpty() }
                if (nicks.isEmpty()) { error(b, "Usage: /$cmd <nick>"); return }
                send("MODE $c ${m[0]}${m[1].toString().repeat(nicks.size)} ${nicks.joinToString(" ")}")
            }
            "kick", "k" -> {
                if (!need()) return
                val c = chan("") ?: run { error(b, "Not in a channel"); return }
                val who = rest.substringBefore(' ')
                if (who.isEmpty()) { error(b, "Usage: /kick <nick> [reason]"); return }
                val reason = rest.substringAfter(' ', "")
                send("KICK $c $who${if (reason.isNotEmpty()) " :$reason" else ""}")
            }
            "unban" -> { if (need()) chan("")?.let { send("MODE $it -b $rest") } }
            "ban" -> { if (need()) chan("")?.let { send("MODE $it +b $rest") } }
            "invite" -> { if (need()) { val c = chan("") ?: return; send("INVITE ${rest.substringBefore(' ')} ${if (rest.contains(' ')) rest.substringAfter(' ') else c}") } }
            "ctcp" -> { if (need()) send("PRIVMSG ${rest.substringBefore(' ')} :\u0001${rest.substringAfter(' ', "").uppercase()}\u0001") }
            "clear" -> clearBuffer(b)
            "quit", "disconnect" -> disconnect(rest.ifBlank { null })
            "reconnect" -> { disconnect(); repo.scope.launch { delay(900); connect() } }
            "raw", "quote" -> { if (need()) send(rest) }
            "help" -> info(b, "Commands: /join /part /close /ignore /unignore /detach /attach /msg /query /me /nick /topic /whois /away /list /names /mode /op /deop /voice /devoice /kick /ban /invite /ctcp /notice /clear /quit /reconnect /raw. Use //text to send a message that starts with a slash.")
            else -> if (!silentErrors) error(b, "Unknown command: /$cmd — try /help")
        }
    }

    private fun formatDuration(sec: Long): String {
        val d = sec / 86400; val h = (sec % 86400) / 3600; val mi = (sec % 3600) / 60; val s = sec % 60
        return buildString {
            if (d > 0) append("${d}d ")
            if (h > 0) append("${h}h ")
            if (mi > 0) append("${mi}m ")
            append("${s}s")
        }
    }

    // ------------------------------------------------------------------ helpers for UI

    fun prefixRank(p: String): Int = if (p.isEmpty()) prefixChars.length else prefixChars.indexOf(p[0]).coerceAtLeast(0)
    val knownPrefixChars: String get() = prefixChars
}
