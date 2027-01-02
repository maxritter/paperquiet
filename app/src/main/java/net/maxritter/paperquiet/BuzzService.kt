package net.maxritter.paperquiet

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.os.*
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val BUZZ_CHANNEL = "gentle_buzz"
private const val BUZZ_NOTIF_ID = 29

// When Accessibility (Margin) is active, it already keeps the process alive silently with zero
// foreground service or notification. BuzzService is only used as a silent fallback when
// Accessibility is off.
fun PaperApp.updateBuzzService() {
    val intent = Intent(this, BuzzService::class.java)
    if (reminderSeconds > 0 && purchase.available) {
        if (guarding) {
            stopService(intent)
            if (isForegroundUser()) usageTimer.run() else usageTimer.stop()
        } else {
            runCatching { startForegroundService(intent) }
                .onFailure {
                    android.util.Log.w("GentleBuzz", "Deferred until app is visible", it)
                    tell(word(R.string.open_paperquiet_to_resume_buzz))
                }
        }
    } else {
        usageTimer.stop()
        stopService(intent)
    }
}

class BuzzService : Service() {
    private val reminder
        get() = paper.usageTimer

    private val screen =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_USER_BACKGROUND -> reminder.stop()
                    Intent.ACTION_USER_FOREGROUND,
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_USER_PRESENT -> reminder.run()
                    Intent.ACTION_SCREEN_OFF -> reminder.pause()
                }
            }
        }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        paper.serviceRunning = true
        ContextCompat.registerReceiver(
            this,
            screen,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_USER_FOREGROUND)
                addAction(Intent.ACTION_USER_BACKGROUND)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun enterForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                BUZZ_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(BUZZ_NOTIF_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        service<NotificationManager>()
            .createNotificationChannel(
                NotificationChannel(
                        BUZZ_CHANNEL,
                        word(R.string.gentle_buzz),
                        NotificationManager.IMPORTANCE_MIN,
                    )
                    .apply { setShowBadge(false) }
            )
        when (intent?.action) {
            "pause1h" -> paper.pauseFocus(BUZZ_PAUSE_MS, notify = false)
            "resume" -> paper.resumeFocus(notify = false)
            "disable" -> {
                enterForeground(buildNotification())
                paper.setReminder(0)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        enterForeground(buildNotification())
        if (paper.reminderSeconds == 0 || !paper.purchase.available || paper.guarding) {
            if (!paper.guarding) reminder.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        if (isForegroundUser()) reminder.run() else reminder.stop()
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val paused = paper.focusPaused
        val open =
            PendingIntent.getActivity(
                this,
                1,
                Intent(this, MainActivity::class.java)
                    .setAction("net.maxritter.paperquiet.BUZZ")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val toggleIntent =
            PendingIntent.getService(
                this,
                2,
                Intent(this, BuzzService::class.java).setAction(if (paused) "resume" else "pause1h"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val offIntent =
            PendingIntent.getService(
                this,
                3,
                Intent(this, BuzzService::class.java).setAction("disable"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val title =
            if (paused) word(R.string.focus_notif_paused)
            else word(R.string.buzz_notif_title, buzzIntervalLabel(paper.reminderSeconds))
        val builder =
            Notification.Builder(this, BUZZ_CHANNEL)
                .setSmallIcon(R.drawable.tile)
                .setContentTitle(title)
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(
                    Notification.Action.Builder(
                            null,
                            word(if (paused) R.string.resume else R.string.pause_focus_one_hour),
                            toggleIntent,
                        )
                        .build()
                )
                .addAction(
                    Notification.Action.Builder(null, word(R.string.turn_off), offIntent).build()
                )
        if (paused) {
            val until =
                Instant.ofEpochMilli(paper.state.focusPausedUntil)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
            builder.setContentText(word(R.string.buzz_paused_until, until))
        }
        return builder.build()
    }

    override fun onDestroy() {
        paper.serviceRunning = false
        if (!paper.guarding) reminder.stop()
        unregisterReceiver(screen)
        super.onDestroy()
    }
}
