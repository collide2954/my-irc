package app.myirc.data

import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val n1 = NetworkConfig(id = "1", name = "A", host = "a", nick = "x", autoJoin = listOf("#a"), ignored = listOf("troll"))
    private val n2 = NetworkConfig(id = "2", name = "B", host = "b", nick = "y")

    @Test fun roundTripKeepsEverything() {
        val text = encodeBackup(listOf(n1, n2), AppSettings(theme = "amoled", aliases = "j=/join $1"))
        val b = decodeBackup(text)!!
        assertEquals(listOf(n1, n2), b.networks); assertEquals("amoled", b.settings.theme); assertEquals("j=/join $1", b.settings.aliases)
    }
    @Test fun invalidInputIsRejected() {
        assertNull(decodeBackup("not json")); assertNull(decodeBackup("{}")); assertNull(decodeBackup(""))
    }
    @Test fun newerVersionIsRejected() {
        assertNull(decodeBackup("""{"app":"myirc","version":99,"networks":[],"settings":{}}"""))
    }
    @Test fun mergeReplacesByIdAndAddsNew() {
        val merged = mergeNetworks(listOf(n1, n2), listOf(n1.copy(name = "A2"), NetworkConfig(id = "3", host = "c", nick = "z")))
        assertEquals(listOf("A2", "B", ""), merged.map { it.name })
        assertEquals(3, merged.size)
    }
}
