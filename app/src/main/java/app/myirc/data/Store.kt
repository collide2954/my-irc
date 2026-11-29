package app.myirc.data

import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Tiny JSON-file persistence for networks and settings. */
class Store(ctx: Context) {
    private val dir = ctx.filesDir
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val netFile get() = File(dir, "networks.json")
    private val setFile get() = File(dir, "settings.json")

    fun loadNetworks(): List<NetworkConfig> = runCatching {
        json.decodeFromString(ListSerializer(NetworkConfig.serializer()), netFile.readText())
    }.getOrDefault(emptyList())

    fun saveNetworks(list: List<NetworkConfig>) = runCatching {
        val tmp = File(dir, "networks.json.tmp")
        tmp.writeText(json.encodeToString(ListSerializer(NetworkConfig.serializer()), list))
        tmp.renameTo(netFile)
    }

    fun loadSettings(): AppSettings = runCatching {
        json.decodeFromString(AppSettings.serializer(), setFile.readText())
    }.getOrDefault(AppSettings())

    fun saveSettings(s: AppSettings) = runCatching {
        setFile.writeText(json.encodeToString(AppSettings.serializer(), s))
    }
}
