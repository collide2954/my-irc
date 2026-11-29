package app.myirc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = (context.applicationContext as App).repo
        when (intent.action) {
            ACTION_DISCONNECT_ALL -> repo.disconnectAll()
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_TEXT)?.toString() ?: return
                val net = repo.networkById(intent.getStringExtra(EXTRA_NET) ?: return) ?: return
                net.sendInput(intent.getStringExtra(EXTRA_BUF) ?: return, text)
                intent.getStringExtra(Notifier.EXTRA_BUFFER)?.let { repo.notifier.cancel(it) }
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "app.myirc.REPLY"
        const val ACTION_DISCONNECT_ALL = "app.myirc.DISCONNECT_ALL"
        const val EXTRA_NET = "net"
        const val EXTRA_BUF = "buf"
        const val KEY_TEXT = "reply_text"
    }
}
