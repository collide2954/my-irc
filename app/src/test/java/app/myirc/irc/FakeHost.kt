package app.myirc.irc

import app.myirc.data.AppSettings
import app.myirc.data.NetworkConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class FakeHost : IrcHost {
    override val ui = Dispatchers.Unconfined
    override val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    override var settings = AppSettings()
    override var activeKey: String? = null
    override var pendingFocus: String? = null
    override var history: HistoryStore? = null
    var foreground = false
    val notified = ArrayList<Triple<String, String, String>>()
    val savedConfigs = ArrayList<NetworkConfig>()
    private val matchers = HashMap<String, MentionMatcher>()

    override fun isMention(text: String, nick: String) =
        matchers.getOrPut(nick) { MentionMatcher(nick, settings.highlightWords) }.matches(text)
    override fun isViewing(b: BufferState) = foreground && activeKey == b.key
    override fun notify(buf: BufferState, sender: String, text: String) { notified.add(Triple(buf.key, sender, text)) }
    override fun updateNetwork(cfg: NetworkConfig) { savedConfigs.add(cfg) }
    override fun onConnectionsChanged() {}
    override fun activeBuffer(): BufferState? = null
}
