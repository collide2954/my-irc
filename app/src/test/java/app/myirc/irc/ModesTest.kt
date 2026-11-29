package app.myirc.irc

import org.junit.Assert.*
import org.junit.Test

class ModesTest {
    private val cm = listOf("beI", "k", "l", "imnpst")
    private fun apply(cur: ChanModes, m: String, vararg a: String) = applyModes(cur, m, a.toList(), cm, "ov")

    @Test fun flagsAreAddedAndRemoved() {
        val m = apply(ChanModes(), "+nt")
        assertEquals(setOf('n', 't'), m.flags)
        assertEquals(setOf('t'), apply(m, "-n").flags)
    }
    @Test fun keyTakesParamOnBothSetAndUnset() {
        val m = apply(ChanModes(), "+k", "secret")
        assertEquals("secret", m.key); assertTrue('k' in m.flags)
        val off = apply(m, "-k", "secret")
        assertNull(off.key); assertFalse('k' in off.flags)
    }
    @Test fun limitTakesParamOnlyWhenSet() {
        val m = apply(ChanModes(), "+l", "50")
        assertEquals(50, m.limit)
        val off = apply(m, "-l")
        assertNull(off.limit); assertFalse('l' in off.flags)
    }
    @Test fun prefixAndListModesConsumeArgumentsWithoutChangingFlags() {
        val m = apply(ChanModes(), "+obk", "bob", "bad!*@*", "key1")
        assertEquals("key1", m.key)
        assertTrue(m.flags.none { it == 'o' || it == 'b' })
    }
    @Test fun mixedSequence() {
        val m = apply(ChanModes(), "+ntkl-i+m", "pw", "10")
        assertEquals(setOf('n', 't', 'k', 'l', 'm'), m.flags); assertEquals("pw", m.key); assertEquals(10, m.limit)
    }
    @Test fun missingArgsDoNotCrash() { assertNotNull(apply(ChanModes(), "+kl")) }
}
