package app.myirc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.myirc.data.shouldStartOnBoot

/** Reconnects auto-connect networks after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val repo = (context.applicationContext as App).repo
        if (shouldStartOnBoot(repo.settings, repo.networks.map { it.config })) repo.start()
    }
}
