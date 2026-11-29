package app.myirc

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import app.myirc.data.AppSettings
import app.myirc.data.NetworkConfig
import app.myirc.data.decodeBackup
import app.myirc.data.encodeBackup
import app.myirc.data.mergeNetworks
import app.myirc.data.Store
import app.myirc.irc.BufferState
import app.myirc.irc.FileHistoryStore
import app.myirc.irc.HistoryStore
import app.myirc.irc.IrcHost
import app.myirc.irc.MentionMatcher
import app.myirc.irc.NetworkState
import app.myirc.irc.Status
import app.myirc.irc.stripFormatting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Application-wide singleton: networks, settings, focus tracking, service + notification glue. */
class IrcRepo(private val app: Context) : IrcHost {
    override val ui = Dispatchers.Main.immediate
    override val scope = CoroutineScope(SupervisorJob() + ui)
    private val store = Store(app)
    val notifier = Notifier(app)
    override val history: HistoryStore = FileHistoryStore(java.io.File(app.filesDir, "history"))

    val networks = mutableStateListOf<NetworkState>()
    override var settings by mutableStateOf(store.loadSettings())
        private set

    /** Key of the buffer currently selected in the UI. */
    override var activeKey by mutableStateOf<String?>(null)
    override var pendingFocus: String? = null
    val drafts = HashMap<String, String>()
    /** Network prefilled from an irc:// link, shown in the editor. */
    var pendingDeepLink by mutableStateOf<NetworkConfig?>(null)
    var foreground = false
    var serviceRunning = false
    private var lastSummary = ""
    private var wakeLock: PowerManager.WakeLock? = null


    init {
        store.loadNetworks().forEach { networks.add(NetworkState(this, it)) }
        registerNetworkCallback()
        registerScreenReceiver()
    }

    fun start() {
        networks.filter { it.config.autoConnect }.forEach { it.connect() }
    }

    // ------------------------------------------------------------ networks

    fun networkById(id: String) = networks.firstOrNull { it.config.id == id }

    fun addNetwork(cfg: NetworkConfig): NetworkState {
        val n = NetworkState(this, cfg)
        networks.add(n)
        persist()
        n.connect()
        return n
    }

    fun exportBackup(): String = encodeBackup(networks.map { it.config }, settings)

    /** Restores networks and settings from a backup file. @return number of networks imported, or null if invalid. */
    fun importBackup(text: String): Int? {
        val backup = decodeBackup(text) ?: return null
        val merged = mergeNetworks(networks.map { it.config }, backup.networks)
        for (cfg in merged) {
            val existing = networkById(cfg.id)
            if (existing != null) existing.config = cfg
            else networks.add(NetworkState(this, cfg).also { if (cfg.autoConnect) it.connect() })
        }
        updateSettings(backup.settings)
        persist()
        return backup.networks.size
    }

    override fun updateNetwork(cfg: NetworkConfig) {
        networkById(cfg.id)?.config = cfg
        persist()
    }

    fun removeNetwork(n: NetworkState) {
        n.disconnect()
        networks.remove(n)
        history.deleteNetwork(n.config.id)
        if (activeBuffer() == null) activeKey = null
        persist()
        onConnectionsChanged()
    }

    private fun persist() {
        store.saveNetworks(networks.map { it.config })
    }

    // ------------------------------------------------------------ buffers / focus

    fun findBuffer(key: String): BufferState? {
        for (n in networks) for (b in n.buffers) if (b.key == key) return b
        return null
    }

    override fun activeBuffer(): BufferState? = activeKey?.let { findBuffer(it) }

    override fun isViewing(b: BufferState) = foreground && activeKey == b.key

    fun select(b: BufferState) {
        activeKey = b.key
        b.clearUnread()
        notifier.cancel(b.key)
    }

    // ------------------------------------------------------------ mentions & notifications

    private val matchers = HashMap<String, MentionMatcher>()
    private var matcherWords = ""

    override fun isMention(text: String, nick: String): Boolean {
        if (settings.highlightWords != matcherWords) { matchers.clear(); matcherWords = settings.highlightWords }
        return matchers.getOrPut(nick) { MentionMatcher(nick, matcherWords) }.matches(text)
    }

    override fun notify(buf: BufferState, sender: String, text: String) {
        if (!settings.notifications) return
        notifier.message(buf, sender, stripFormatting(text), settings.notifySound, settings.notifyVibrate)
    }

    // ------------------------------------------------------------ settings

    fun updateSettings(s: AppSettings) {
        val wl = settings.wakeLock != s.wakeLock
        settings = s
        store.saveSettings(s)
        if (wl) updateWakeLock()
    }

    // ------------------------------------------------------------ service

    override fun onConnectionsChanged() {
        val wanting = networks.filter { it.wantConnected }
        if (wanting.isEmpty()) {
            if (serviceRunning) { app.stopService(Intent(app, IrcService::class.java)); serviceRunning = false }
            lastSummary = ""
            updateWakeLock()
            return
        }
        val connected = wanting.count { it.status == Status.CONNECTED }
        val summary = "$connected of ${wanting.size} connected"
        if (!serviceRunning || summary != lastSummary) {
            lastSummary = summary
            val i = Intent(app, IrcService::class.java).putExtra("summary", summary)
            runCatching { ContextCompat.startForegroundService(app, i) }.onSuccess { serviceRunning = true }
        }
        updateWakeLock()
    }

    private fun updateWakeLock() {
        val need = settings.wakeLock && networks.any { it.wantConnected }
        if (need && wakeLock == null) {
            val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "myirc:connection").apply {
                setReferenceCounted(false); acquire()
            }
        } else if (!need) {
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
        }
    }

    fun disconnectAll() {
        networks.forEach { it.disconnect() }
    }

    private var awayJob: kotlinx.coroutines.Job? = null

    /** Marks you away a couple of minutes after the screen turns off, and back when it turns on. */
    private fun registerScreenReceiver() {
        val r = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_SCREEN_OFF -> if (settings.autoAway) {
                        awayJob?.cancel()
                        awayJob = scope.launch {
                            kotlinx.coroutines.delay(AUTO_AWAY_DELAY_MS)
                            networks.forEach { it.setAutoAway(true, settings.autoAwayMessage) }
                        }
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        awayJob?.cancel()
                        networks.forEach { it.setAutoAway(false, "") }
                    }
                }
            }
        }
        val f = android.content.IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) }
        ContextCompat.registerReceiver(app, r, f, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private companion object { const val AUTO_AWAY_DELAY_MS = 120_000L }

    private fun registerNetworkCallback() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch { networks.forEach { it.retryNow() } }
                }
            })
        }
    }
}
