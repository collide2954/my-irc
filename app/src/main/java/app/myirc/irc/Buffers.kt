package app.myirc.irc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.atomic.AtomicLong

enum class MsgType { MESSAGE, ACTION, NOTICE, JOIN, PART, QUIT, KICK, NICK, MODE, TOPIC, INFO, ERROR }

val MsgType.isChat get() = this == MsgType.MESSAGE || this == MsgType.ACTION || this == MsgType.NOTICE
val MsgType.isEvent get() = this == MsgType.JOIN || this == MsgType.PART || this == MsgType.QUIT ||
    this == MsgType.KICK || this == MsgType.NICK || this == MsgType.MODE

private val ids = AtomicLong(1)

data class ChatMessage(
    val type: MsgType,
    val sender: String?,
    val text: String,
    val time: Long,
    val mention: Boolean = false,
    val self: Boolean = false,
    val id: Long = ids.getAndIncrement(),
)

data class Member(val nick: String, val prefixes: String = "")

data class ChannelInfo(val name: String, val users: Int, val topic: String)

/** What a buffer may notify you about. */
enum class NotifyLevel { ALL, MENTIONS, MUTED }

enum class BufferKind { SERVER, CHANNEL, QUERY }

class BufferState(val net: NetworkState, initialName: String, val kind: BufferKind) {
    var name by mutableStateOf(initialName)
    val key: String get() = bufferKey(net.config.id, name)
    val messages = mutableStateListOf<ChatMessage>()
    val members = mutableStateMapOf<String, Member>()
    var topic by mutableStateOf("")
    var joined by mutableStateOf(kind != BufferKind.CHANNEL)
    var unread by mutableIntStateOf(0)
    var mentions by mutableIntStateOf(0)
    var online by mutableStateOf(true)
    var modes by mutableStateOf<Set<Char>>(emptySet())
    var chanKey by mutableStateOf<String?>(null)
    var limit by mutableStateOf<Int?>(null)
    var bans by mutableStateOf<List<BanEntry>>(emptyList())
    var quiets by mutableStateOf<List<BanEntry>>(emptyList())

    /** Whether [nick] has channel-operator rank or higher here. */
    fun isOp(nick: String): Boolean = net.hasOpRank(members[nick.lowercase()]?.prefixes ?: "")

    fun resetChannelState() {
        modes = emptySet(); chanKey = null; limit = null; bans = emptyList(); quiets = emptyList()
    }

    val detached: Boolean get() = kind == BufferKind.CHANNEL && net.isDetached(name)

    val title: String get() = if (kind == BufferKind.SERVER) net.displayName else name

    fun clearUnread() {
        unread = 0; mentions = 0
    }

    fun add(m: ChatMessage) {
        messages.add(m)
        if (messages.size > MAX_MESSAGES + TRIM) messages.subList(0, messages.size - MAX_MESSAGES).clear()
    }

    companion object {
        const val MAX_MESSAGES = 2000
        const val TRIM = 300
    }
}

fun bufferKey(netId: String, name: String) = "$netId|${name.lowercase()}"

/** Everything the server told us about a user in response to WHOIS. */
data class WhoisInfo(
    val nick: String,
    val user: String = "",
    val host: String = "",
    val realName: String = "",
    val server: String = "",
    val serverInfo: String = "",
    val idleSeconds: Long? = null,
    val signon: Long? = null,
    val channels: List<String> = emptyList(),
    val account: String? = null,
    val secure: Boolean = false,
    val operator: Boolean = false,
    val away: String? = null,
)
