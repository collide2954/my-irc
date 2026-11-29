package app.myirc.irc

/** Chat messages whose text or sender contains [query] (case-insensitive), newest first. */
fun searchMessages(messages: List<ChatMessage>, query: String, limit: Int = 200): List<ChatMessage> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val out = ArrayList<ChatMessage>()
    for (i in messages.indices.reversed()) {
        val m = messages[i]
        if (!m.type.isChat) continue
        if (stripFormatting(m.text).contains(q, ignoreCase = true) || m.sender?.contains(q, ignoreCase = true) == true) {
            out.add(m)
            if (out.size >= limit) break
        }
    }
    return out
}

/** Inclusive ranges of every case-insensitive occurrence of [query] in [text]. */
fun matchRanges(text: String, query: String): List<IntRange> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val res = ArrayList<IntRange>()
    var i = text.indexOf(q, 0, ignoreCase = true)
    while (i >= 0) {
        res.add(i until i + q.length)
        i = text.indexOf(q, i + q.length, ignoreCase = true)
    }
    return res
}
