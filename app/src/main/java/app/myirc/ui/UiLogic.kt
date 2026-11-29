package app.myirc.ui

import app.myirc.irc.ChatMessage
import app.myirc.irc.Member
import app.myirc.irc.isChat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val Commands = listOf(
    "join", "part", "close", "detach", "attach", "ignore", "unignore", "unban", "msg", "query", "me", "nick", "topic", "whois", "away", "back", "list", "names",
    "mode", "op", "deop", "voice", "devoice", "kick", "ban", "invite", "ctcp", "notice", "clear", "quit",
    "reconnect", "raw", "help",
)

private fun lastWord(text: String) = text.substringAfterLast(' ')

/** Nick completion candidates for the word being typed; recently-active speakers first. */
fun nickSuggestions(text: String, nicks: List<String>, recent: List<String>, max: Int = 8): List<String> {
    if (text.startsWith("/")) return emptyList()
    val word = lastWord(text).removePrefix("@")
    if (word.isEmpty()) return emptyList()
    val matches = nicks.filter { it.startsWith(word, ignoreCase = true) && !it.equals(word, ignoreCase = false) }
    val recentLc = recent.map { it.lowercase() }
    return matches.sortedWith(
        compareBy<String> { n -> recentLc.indexOf(n.lowercase()).let { if (it < 0) Int.MAX_VALUE else it } }
            .thenBy { it.lowercase() }
    ).take(max)
}

/** Replaces the word being typed with [nick]; at the start of a line appends ": ". */
fun applyNick(text: String, nick: String): String {
    val word = lastWord(text)
    val head = text.dropLast(word.length)
    val at = if (word.startsWith("@")) "@" else ""
    return if (head.isEmpty() && at.isEmpty()) "$nick: " else "$head$at$nick "
}

fun commandSuggestions(text: String): List<String> {
    if (!text.startsWith("/") || text.contains(' ')) return emptyList()
    val p = text.drop(1).lowercase()
    return Commands.filter { it.startsWith(p) && it != p }
}

fun applyCommand(cmd: String) = "/$cmd "

fun differentDay(a: Long, b: Long, zone: ZoneId): Boolean =
    Instant.ofEpochMilli(a).atZone(zone).toLocalDate() != Instant.ofEpochMilli(b).atZone(zone).toLocalDate()

/** Whether [cur] continues the same speaker's run as [prev] (so avatar/name header is skipped). */
fun groupsWithPrevious(prev: ChatMessage?, cur: ChatMessage, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    if (prev == null || !prev.type.isChat || !cur.type.isChat) return false
    if (prev.type != cur.type || prev.sender != cur.sender) return false
    if (cur.time - prev.time > 5 * 60_000) return false
    return !differentDay(prev.time, cur.time, zone)
}

fun dayLabel(time: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val d = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when {
        d == today -> "Today"
        d == today.minusDays(1) -> "Yesterday"
        d.year == today.year -> d.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH))
        else -> d.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH))
    }
}

/** Groups members by their highest prefix (ops first), alphabetical inside each group. */
fun groupMembers(members: Collection<Member>, prefixChars: String, filter: String = ""): List<Pair<String, List<Member>>> {
    val f = filter.trim()
    return members
        .filter { f.isEmpty() || it.nick.contains(f, ignoreCase = true) }
        .groupBy { it.prefixes.take(1) }
        .toList()
        .sortedBy { (p, _) -> if (p.isEmpty()) Int.MAX_VALUE else prefixChars.indexOf(p).let { if (it < 0) Int.MAX_VALUE - 1 else it } }
        .map { (p, l) -> p to l.sortedBy { it.nick.lowercase() } }
}
