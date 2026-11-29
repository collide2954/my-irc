package app.myirc.irc

/** Splits [s] into chunks of at most [max] UTF-8 bytes, preferring word boundaries, never cutting a code point. */
fun splitMessage(s: String, max: Int): List<String> {
    if (s.toByteArray(Charsets.UTF_8).size <= max) return listOf(s)
    val res = ArrayList<String>()
    var rest = s
    while (rest.isNotEmpty()) {
        if (rest.toByteArray(Charsets.UTF_8).size <= max) { res.add(rest); break }
        var end = 0; var bytes = 0
        while (end < rest.length) {
            val cp = rest.codePointAt(end)
            val n = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).size
            if (bytes + n > max) break
            bytes += n; end += Character.charCount(cp)
        }
        if (end == 0) break
        val sp = rest.lastIndexOf(' ', end - 1)
        val cut = if (sp > end / 2) sp else end
        res.add(rest.substring(0, cut).trimEnd())
        rest = rest.substring(cut).trimStart()
    }
    return res
}

/** Decides whether a message should highlight the user: own nick as a whole word, or any custom word. */
class MentionMatcher(nick: String, words: String) {
    private val re: Regex?

    init {
        val terms = ArrayList<String>()
        if (nick.isNotEmpty()) terms.add(nick)
        terms.addAll(words.split(',', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() })
        re = if (terms.isEmpty()) null else Regex(
            "(?<![\\w\\[\\]\\\\`^{|}-])(" + terms.joinToString("|") { Regex.escape(it) } + ")(?![\\w\\[\\]\\\\`^{|}-])",
            RegexOption.IGNORE_CASE,
        )
    }

    fun matches(text: String) = re?.containsMatchIn(text) == true
}
