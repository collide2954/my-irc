package app.myirc.irc

/** Channel mode state: flag letters plus the two modes that carry a value. */
data class ChanModes(val flags: Set<Char> = emptySet(), val key: String? = null, val limit: Int? = null)

data class BanEntry(val mask: String, val setBy: String, val time: Long)

/**
 * Applies a mode string such as `+ntk-l secret` to [cur]. [chanModes] is the ISUPPORT CHANMODES list
 * (A: list modes, B: always take a parameter, C: parameter only when set, D: no parameter) and [prefixModes] the
 * status modes (e.g. "ov"), which consume a parameter but are tracked per member rather than here.
 */
fun applyModes(cur: ChanModes, modeStr: String, args: List<String>, chanModes: List<String>, prefixModes: String): ChanModes {
    var flags = cur.flags; var key = cur.key; var limit = cur.limit
    var adding = true
    var ai = 0
    fun next(): String? = args.getOrNull(ai++)
    for (c in modeStr) {
        when {
            c == '+' -> adding = true
            c == '-' -> adding = false
            c in prefixModes || c in chanModes.getOrElse(0) { "" } -> next()
            c in chanModes.getOrElse(1) { "" } -> {
                val v = next()
                if (adding) { flags = flags + c; if (c == 'k') key = v } else { flags = flags - c; if (c == 'k') key = null }
            }
            c in chanModes.getOrElse(2) { "" } -> {
                if (adding) { val v = next(); flags = flags + c; if (c == 'l') limit = v?.toIntOrNull() }
                else { flags = flags - c; if (c == 'l') limit = null }
            }
            else -> flags = if (adding) flags + c else flags - c
        }
    }
    return ChanModes(flags, key, limit)
}
