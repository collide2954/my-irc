package app.myirc

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat

/** Foreground service that keeps the process (and its IRC sockets) alive in the background. */
class IrcService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as App
        val summary = intent?.getStringExtra("summary") ?: "Connecting…"
        val n = app.repo.notifier.serviceNotification(summary)
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifier.SERVICE_ID, n, type)
        return START_STICKY
    }
}
