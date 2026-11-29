package app.myirc.irc

import org.junit.Assert.*
import org.junit.Test

class AliasTest {
    private val aliases = parseAliases("""
        j=/join $1
        # a comment
        greet=/me waves at $1 and $*
        slap = /me slaps $1 around a bit
        bad line without equals
        pm=/msg $1 $2-
    """.trimIndent())

    @Test fun parsesNamesCaseInsensitivelySkippingJunk() {
        assertEquals(setOf("j", "greet", "slap", "pm"), aliases.keys)
    }
    @Test fun expandsPositionalArgs() {
        assertEquals("/join #kotlin", expandAlias(aliases, "/j #kotlin"))
        assertEquals("/me slaps bob around a bit", expandAlias(aliases, "/slap bob"))
    }
    @Test fun starIsAllArgs() {
        assertEquals("/msg bob hello there friend", expandAlias(aliases, "/pm bob hello there friend"))
        assertEquals("/me waves at x and x y z", expandAlias(aliases, "/greet x y z"))
    }
    @Test fun missingArgsBecomeEmpty() {
        assertEquals("/join", expandAlias(aliases, "/j"))
    }
    @Test fun nonAliasesAndPlainTextReturnNull() {
        assertNull(expandAlias(aliases, "/part"))
        assertNull(expandAlias(aliases, "hello j"))
        assertNull(expandAlias(aliases, "//j"))
    }
    @Test fun dashMeansFromThatArgumentOnward() {
        assertEquals("/msg bob hello", expandAlias(aliases, "/pm bob hello"))
        assertEquals("/msg bob", expandAlias(aliases, "/pm bob"))
    }
    @Test fun aliasNameIsCaseInsensitive() { assertEquals("/join #a", expandAlias(aliases, "/J #a")) }
    @Test fun argsAppendedWhenTemplateHasNoPlaceholders() {
        assertEquals("/join #x #y", expandAlias(parseAliases("jj=/join"), "/jj #x #y"))
    }
}
