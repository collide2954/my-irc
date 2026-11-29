package app.myirc.data

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class BootPolicyTest {
    private val auto = NetworkConfig(nick = "a", host = "h", autoConnect = true)
    private val manual = NetworkConfig(nick = "b", host = "h", autoConnect = false)

    @Test fun startsWhenEnabledAndSomeNetworkAutoConnects() {
        assertTrue(shouldStartOnBoot(AppSettings(startOnBoot = true), listOf(manual, auto)))
    }
    @Test fun doesNotStartWhenDisabled() {
        assertFalse(shouldStartOnBoot(AppSettings(startOnBoot = false), listOf(auto)))
    }
    @Test fun doesNotStartWithNoAutoConnectNetworks() {
        assertFalse(shouldStartOnBoot(AppSettings(startOnBoot = true), listOf(manual)))
        assertFalse(shouldStartOnBoot(AppSettings(startOnBoot = true), emptyList()))
    }
    @Test fun oldSettingsFilesDefaultToStartOnBoot() {
        val old = Json { ignoreUnknownKeys = true }.decodeFromString(AppSettings.serializer(), """{"theme":"dark"}""")
        assertTrue(old.startOnBoot)
        assertEquals("dark", old.theme)
    }
}
