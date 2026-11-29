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

enum class BufferKind { SERVER, CHANNEL, QUERY }

class BufferState(val net: NetworkState, val name: String, val kind: BufferKind) {
    val key: String = bufferKey(net.config.id, name)
    val messages = mutableStateListOf<ChatMessage>()
    val members = mutableStateMapOf<String, Member>()
    var topic by mutableStateOf("")
    var joined by mutableStateOf(kind != BufferKind.CHANNEL)
    var unread by mutableIntStateOf(0)
    var mentions by mutableIntStateOf(0)
    var online by mutableStateOf(true)

    val title: String get() = if (kind == BufferKind.SERVER) net.displayName else name

    fun clearUnread() {
        unread = 0; mentions = 0
    }

    fun add(m: ChatMessage) {
        messages.add(m)
        if (messages.size > MAX_MESSAGES) messages.subList(0, TRIM).clear()
    }

    companion object {
        const val MAX_MESSAGES = 2000
        const val TRIM = 300
    }
}

fun bufferKey(netId: String, name: String) = "$netId|${name.lowercase()}"
