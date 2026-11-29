package app.myirc.irc

/** Parses `name=template` lines (blank lines, `#` comments and malformed lines are skipped). */
fun parseAliases(text: String): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for (raw in text.lines()) {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) continue
        val eq = line.indexOf('=')
        if (eq <= 0) continue
        val name = line.substring(0, eq).trim().lowercase().removePrefix("/")
        val template = line.substring(eq + 1).trim()
        if (name.isEmpty() || name.any { it.isWhitespace() } || template.isEmpty()) continue
        out[name] = template
    }
    return out
}

private val Positional = Regex("""\$([1-9])(-)?""")

/**
 * Expands `/alias args` using [aliases]. `$1`..`$9` are positional arguments, `$2-` means argument 2 onward, and `$*` is all arguments;
 * if the template has no placeholder the arguments are appended. Returns null if [input] isn't an alias call.
 * Expansion happens once, so aliases cannot loop.
 */
fun expandAlias(aliases: Map<String, String>, input: String): String? {
    if (!input.startsWith("/") || input.startsWith("//")) return null
    val name = input.drop(1).substringBefore(' ').lowercase()
    val template = aliases[name] ?: return null
    val args = input.substringAfter(' ', "").trim()
    val list = args.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val hasPlaceholder = template.contains("$*") || Positional.containsMatchIn(template)
    var out = template.replace("$*", args)
    out = Positional.replace(out) { r ->
        val i = r.groupValues[1].toInt() - 1
        if (r.groupValues[2].isNotEmpty()) list.drop(i).joinToString(" ") else list.getOrElse(i) { "" }
    }
    if (!hasPlaceholder && args.isNotEmpty()) out = "$out $args"
    return out.trim()
}
