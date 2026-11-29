package app.myirc

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import app.myirc.data.NetworkConfig
import app.myirc.ui.AppRoot
import app.myirc.ui.MyIrcTheme

class MainActivity : ComponentActivity() {
    private val repo get() = (application as App).repo

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) repo.start()
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        handleIntent(intent)
        setContent {
            MyIrcTheme(repo.settings) { AppRoot(repo) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        repo.foreground = true
        repo.activeBuffer()?.let { it.clearUnread(); repo.notifier.cancel(it.key) }
    }

    override fun onStop() {
        repo.foreground = false
        super.onStop()
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        i.getStringExtra(Notifier.EXTRA_BUFFER)?.let { key ->
            repo.findBuffer(key)?.let { repo.select(it) }
        }
        val data: Uri? = i.data
        if (data != null && (data.scheme == "irc" || data.scheme == "ircs") && !data.host.isNullOrBlank()) {
            val tls = data.scheme == "ircs"
            val chan = data.path?.trim('/')?.takeIf { it.isNotEmpty() }?.let { if (it.startsWith("#")) it else "#$it" }
            val existing = repo.networks.firstOrNull { it.config.host.equals(data.host, true) }
            if (existing != null) {
                existing.connect()
                if (chan != null) existing.runCommand(existing.server, "join $chan", true)
            } else {
                repo.pendingDeepLink = NetworkConfig(
                    name = data.host!!, host = data.host!!, port = if (data.port > 0) data.port else if (tls) 6697 else 6667,
                    tls = tls, autoJoin = listOfNotNull(chan),
                )
            }
        }
    }
}
