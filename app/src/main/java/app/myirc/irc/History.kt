package app.myirc.irc

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

/** Persistent scrollback. */
interface HistoryStore {
    fun append(netId: String, buffer: String, m: ChatMessage)
    fun load(netId: String, buffer: String, limit: Int): List<ChatMessage>
    fun buffers(netId: String): List<String>
    fun delete(netId: String, buffer: String)
    fun deleteNetwork(netId: String)

    /** Moves a buffer's history to a new name (used when a private-chat partner changes nick). */
    fun rename(netId: String, old: String, new: String) {
        val all = load(netId, old, Int.MAX_VALUE / 2)
        all.forEach { append(netId, new, it) }
        delete(netId, old)
    }

    /** Searches the full saved history of a buffer, newest first. */
    fun search(netId: String, buffer: String, query: String, limit: Int = 200): List<ChatMessage> =
        searchMessages(load(netId, buffer, Int.MAX_VALUE / 2), query, limit)
}

@Serializable
private class Stored(val ty: String, val s: String? = null, val x: String, val t: Long, val m: Boolean = false, val me: Boolean = false)

/** One JSON-lines file per buffer under `<root>/<networkId>/`. Oldest lines are dropped once a file grows too long. */
class FileHistoryStore(
    private val root: File,
    private val maxLines: Int = 3000,
    private val keepLines: Int = 1500,
) : HistoryStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val counts = HashMap<File, Int>()

    private fun dir(net: String) = File(root, URLEncoder.encode(net, "UTF-8"))
    private fun file(net: String, buf: String) = File(dir(net), URLEncoder.encode(buf, "UTF-8") + ".jsonl")

    @Synchronized
    override fun append(netId: String, buffer: String, m: ChatMessage) {
        val f = file(netId, buffer)
        runCatching {
            f.parentFile?.mkdirs()
            val line = json.encodeToString(Stored.serializer(), Stored(m.type.name, m.sender, m.text, m.time, m.mention, m.self))
            f.appendText(line + "\n")
            val n = (counts[f] ?: f.useLines { it.count() }) + 1
            counts[f] = n
            if (n > maxLines) {
                val keep = f.readLines().takeLast(keepLines)
                f.writeText(keep.joinToString("\n", postfix = "\n"))
                counts[f] = keep.size
            }
        }
    }

    @Synchronized
    override fun load(netId: String, buffer: String, limit: Int): List<ChatMessage> {
        val f = file(netId, buffer)
        if (!f.exists()) return emptyList()
        return runCatching {
            f.readLines().takeLast(limit + 20).mapNotNull { l ->
                runCatching {
                    val s = json.decodeFromString(Stored.serializer(), l)
                    ChatMessage(MsgType.valueOf(s.ty), s.s, s.x, s.t, s.m, s.me)
                }.getOrNull()
            }.takeLast(limit)
        }.getOrDefault(emptyList())
    }

    @Synchronized
    override fun buffers(netId: String): List<String> =
        dir(netId).listFiles { f -> f.name.endsWith(".jsonl") }
            ?.map { URLDecoder.decode(it.name.removeSuffix(".jsonl"), "UTF-8") }?.sorted() ?: emptyList()

    @Synchronized
    override fun delete(netId: String, buffer: String) {
        val f = file(netId, buffer); counts.remove(f); f.delete()
    }

    @Synchronized
    override fun rename(netId: String, old: String, new: String) {
        val from = file(netId, old); val to = file(netId, new)
        counts.remove(from); counts.remove(to)
        if (from.exists()) { to.parentFile?.mkdirs(); if (to.exists()) to.delete(); from.renameTo(to) }
    }

    @Synchronized
    override fun deleteNetwork(netId: String) {
        dir(netId).let { d -> counts.keys.removeAll { it.parentFile == d }; d.deleteRecursively() }
    }
}
