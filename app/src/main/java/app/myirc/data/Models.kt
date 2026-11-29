package app.myirc.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class NetworkConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val host: String = "",
    val port: Int = 6697,
    val tls: Boolean = true,
    val trustAllCerts: Boolean = false,
    val nick: String = "",
    val altNick: String = "",
    val username: String = "",
    val realName: String = "",
    val serverPassword: String = "",
    val saslUser: String = "",
    val saslPassword: String = "",
    val nickServPassword: String = "",
    val autoJoin: List<String> = emptyList(),
    /** Channels that stay joined but are hidden in the Detached section. */
    val detached: List<String> = emptyList(),
    /** Ignored senders: nick globs or nick!user@host mask globs. */
    val ignored: List<String> = emptyList(),
    /** Per-buffer notification overrides: lower-case buffer name -> NotifyLevel name. */
    val notifyLevels: Map<String, String> = emptyMap(),
    val onConnect: List<String> = emptyList(),
    val autoConnect: Boolean = true,
)

@Serializable
data class AppSettings(
    val theme: String = "system", // system | light | dark | amoled
    val dynamicColor: Boolean = false,
    val fontScale: Float = 1f,
    val cozyLayout: Boolean = true,
    val monospace: Boolean = false,
    val nickColors: Boolean = true,
    val showJoinPart: Boolean = true,
    val use24h: Boolean = true,
    val showMotd: Boolean = true,
    val highlightWords: String = "",
    val notifications: Boolean = true,
    val wakeLock: Boolean = true,
    val startOnBoot: Boolean = true,
    val autoAway: Boolean = false,
    val autoAwayMessage: String = "Away from keyboard",
    val aliases: String = "",
    val notifySound: Boolean = true,
    val notifyVibrate: Boolean = true,
    val linkPreviews: Boolean = false,
    val quitMessage: String = "Bye!",
)

data class NetworkPreset(val name: String, val host: String, val port: Int, val tls: Boolean, val channels: List<String>)

val Presets = listOf(
    NetworkPreset("Libera.Chat", "irc.libera.chat", 6697, true, listOf("#libera")),
    NetworkPreset("OFTC", "irc.oftc.net", 6697, true, listOf("#oftc")),
    NetworkPreset("Rizon", "irc.rizon.net", 6697, true, listOf("#rizon")),
    NetworkPreset("Snoonet", "irc.snoonet.org", 6697, true, listOf("#snoonet")),
    NetworkPreset("EFnet", "irc.efnet.org", 6697, true, emptyList()),
    NetworkPreset("Undernet", "irc.undernet.org", 6667, false, emptyList()),
)

/** Whether connections should be brought up after the device boots or the app is updated. */
fun shouldStartOnBoot(settings: AppSettings, networks: List<NetworkConfig>): Boolean =
    settings.startOnBoot && networks.any { it.autoConnect }
