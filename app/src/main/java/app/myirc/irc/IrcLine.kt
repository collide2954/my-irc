package app.myirc.irc

/** A parsed IRC protocol line (with IRCv3 message tags). */
data class IrcLine(
    val tags: Map<String, String>,
    val prefix: String?,
    val command: String,
    val params: List<String>,
) {
    val nick: String? get() = prefix?.substringBefore('!')?.substringBefore('@')
    val isServerPrefix: Boolean get() = prefix != null && !prefix.contains('!') && prefix.contains('.')
    fun param(i: Int): String = params.getOrElse(i) { "" }
    val last: String get() = params.lastOrNull() ?: ""

    companion object {
        fun parse(raw: String): IrcLine? {
            var s = raw.trimEnd('\r', '\n')
            if (s.isBlank()) return null
            var tags: Map<String, String> = emptyMap()
            if (s.startsWith("@")) {
                val sp = s.indexOf(' ')
                if (sp < 0) return null
                tags = parseTags(s.substring(1, sp))
                s = s.substring(sp + 1).trimStart()
            }
            var prefix: String? = null
            if (s.startsWith(":")) {
                val sp = s.indexOf(' ')
                if (sp < 0) return null
                prefix = s.substring(1, sp)
                s = s.substring(sp + 1).trimStart()
            }
            val params = ArrayList<String>()
            var command: String
            val sp = s.indexOf(' ')
            if (sp < 0) {
                command = s
                s = ""
            } else {
                command = s.substring(0, sp)
                s = s.substring(sp + 1)
            }
            while (s.isNotEmpty()) {
                if (s.startsWith(":")) {
                    params.add(s.substring(1)); break
                }
                val i = s.indexOf(' ')
                if (i < 0) {
                    params.add(s); break
                }
                params.add(s.substring(0, i))
                s = s.substring(i + 1).trimStart(' ')
            }
            return IrcLine(tags, prefix, command.uppercase(), params)
        }

        private fun parseTags(s: String): Map<String, String> {
            val out = HashMap<String, String>()
            for (part in s.split(';')) {
                if (part.isEmpty()) continue
                val eq = part.indexOf('=')
                if (eq < 0) out[part] = "" else out[part.substring(0, eq)] = unescape(part.substring(eq + 1))
            }
            return out
        }

        private fun unescape(v: String): String {
            if (!v.contains('\\')) return v
            val sb = StringBuilder()
            var i = 0
            while (i < v.length) {
                val c = v[i]
                if (c == '\\' && i + 1 < v.length) {
                    when (v[i + 1]) {
                        ':' -> sb.append(';')
                        's' -> sb.append(' ')
                        'r' -> sb.append('\r')
                        'n' -> sb.append('\n')
                        else -> sb.append(v[i + 1])
                    }
                    i += 2
                } else {
                    sb.append(c); i++
                }
            }
            return sb.toString()
        }
    }
}
