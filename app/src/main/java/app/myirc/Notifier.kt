package app.myirc

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import app.myirc.irc.BufferKind
import app.myirc.irc.BufferState

/** Notification channels can't be edited once created, so each sound/vibrate combination gets its own. */
fun messageChannelId(sound: Boolean, vibrate: Boolean) = "messages_${if (sound) "s" else "q"}${if (vibrate) "v" else "n"}"

class Notifier(private val ctx: Context) {
    private val history = HashMap<String, ArrayList<Triple<String, String, Long>>>()

    init {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        for (sound in listOf(true, false)) for (vib in listOf(true, false)) {
            nm.createNotificationChannel(
                NotificationChannel(
                    messageChannelId(sound, vib),
                    "Mentions & messages" + (if (sound) "" else " (no sound)") + (if (vib) "" else " (no vibration)"),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Private messages and highlights"
                    enableLights(true)
                    enableVibration(vib)
                    if (!sound) setSound(null, null)
                }
            )
        }
        nm.createNotificationChannel(
            NotificationChannel(CH_SERVICE, "Connection", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Keeps your IRC connections alive"
                setShowBadge(false)
            }
        )
    }

    fun serviceNotification(summary: String): Notification {
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_DISCONNECT_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(ctx, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_irc)
            .setContentTitle("MyIRC")
            .setContentText(summary)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Disconnect", stop)
            .build()
    }

    fun message(buf: BufferState, sender: String, text: String, sound: Boolean = true, vibrate: Boolean = true) {
        if (Build_needsPermission() && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val list = history.getOrPut(buf.key) { ArrayList() }
        list.add(Triple(sender, text, System.currentTimeMillis()))
        while (list.size > 8) list.removeAt(0)

        val me = Person.Builder().setName("You").build()
        val style = NotificationCompat.MessagingStyle(me)
        val isGroup = buf.kind == BufferKind.CHANNEL
        if (isGroup) { style.setConversationTitle("${buf.name} · ${buf.net.displayName}"); style.isGroupConversation = true }
        for ((s, t, time) in list) style.addMessage(t, time, Person.Builder().setName(s).build())

        val open = PendingIntent.getActivity(
            ctx, buf.key.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_BUFFER, buf.key)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val replyIntent = Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_REPLY)
            .putExtra(ActionReceiver.EXTRA_NET, buf.net.config.id).putExtra(ActionReceiver.EXTRA_BUF, buf.name)
            .putExtra(EXTRA_BUFFER, buf.key)
        val replyPi = PendingIntent.getBroadcast(
            ctx, buf.key.hashCode(), replyIntent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val reply = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send, "Reply", replyPi,
        ).addRemoteInput(RemoteInput.Builder(ActionReceiver.KEY_TEXT).setLabel("Reply").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false).build()

        val n = NotificationCompat.Builder(ctx, messageChannelId(sound, vibrate))
            .setSmallIcon(R.drawable.ic_stat_irc)
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(false)
            .setGroup("irc")
            .addAction(reply)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(buf.key.hashCode(), n) }
    }

    fun cancel(key: String) {
        history.remove(key)
        NotificationManagerCompat.from(ctx).cancel(key.hashCode())
    }

    private fun Build_needsPermission() = android.os.Build.VERSION.SDK_INT >= 33

    companion object {
        const val CH_SERVICE = "service"
        const val EXTRA_BUFFER = "buffer"
        const val SERVICE_ID = 1
    }
}
