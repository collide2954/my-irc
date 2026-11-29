package app.myirc.irc

private val globCache = HashMap<String, Regex>()

private fun glob(p: String): Regex = globCache.getOrPut(p.lowercase()) {
    Regex(p.lowercase().split('*').joinToString(".*") { Regex.escape(it) })
}

/**
 * Whether a message sender is ignored. A pattern is a nick glob (`bot*`), or, if it contains `!`, a full
 * `nick!user@host` mask glob (`*!*@evil.example`). Matching is case-insensitive.
 */
fun isIgnored(patterns: List<String>, prefix: String): Boolean {
    if (prefix.isBlank() || patterns.isEmpty()) return false
    val lc = prefix.lowercase()
    val nick = lc.substringBefore('!')
    return patterns.any { p -> p.isNotBlank() && glob(p).matches(if ('!' in p) lc else nick) }
}
