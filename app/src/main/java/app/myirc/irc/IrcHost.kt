package app.myirc.irc

import app.myirc.data.AppSettings
import app.myirc.data.NetworkConfig
import kotlinx.coroutines.CoroutineScope

/** What a [NetworkState] needs from the surrounding app; lets protocol logic be unit-tested. */
interface IrcHost {
    val scope: CoroutineScope
    /** Dispatcher on which all UI-observed state is mutated. */
    val ui: kotlinx.coroutines.CoroutineDispatcher
    val settings: AppSettings
    val history: HistoryStore?
    var activeKey: String?
    var pendingFocus: String?
    fun isMention(text: String, nick: String): Boolean
    fun isViewing(b: BufferState): Boolean
    fun notify(buf: BufferState, sender: String, text: String)
    fun updateNetwork(cfg: NetworkConfig)
    fun onConnectionsChanged()
    fun activeBuffer(): BufferState?
}
