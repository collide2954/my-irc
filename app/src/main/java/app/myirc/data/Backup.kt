package app.myirc.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val BACKUP_VERSION = 1
private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

@Serializable
data class Backup(val app: String, val version: Int, val networks: List<NetworkConfig>, val settings: AppSettings)

/** Serialises networks (including saved passwords!) and settings to a portable JSON document. */
fun encodeBackup(networks: List<NetworkConfig>, settings: AppSettings): String =
    json.encodeToString(Backup.serializer(), Backup("myirc", BACKUP_VERSION, networks, settings))

/** @return the backup, or null if [text] isn't a MyIRC backup this version understands. */
fun decodeBackup(text: String): Backup? = runCatching {
    json.decodeFromString(Backup.serializer(), text).takeIf { it.app == "myirc" && it.version in 1..BACKUP_VERSION }
}.getOrNull()

/** Networks in [incoming] replace same-id entries in [existing]; unknown ones are appended. */
fun mergeNetworks(existing: List<NetworkConfig>, incoming: List<NetworkConfig>): List<NetworkConfig> {
    val byId = incoming.associateBy { it.id }
    val out = existing.map { byId[it.id] ?: it }.toMutableList()
    val have = existing.map { it.id }.toSet()
    incoming.filter { it.id !in have }.forEach { out.add(it) }
    return out
}
