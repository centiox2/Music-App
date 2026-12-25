package com.music.bitchord.ui.lockscreen

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.music.bitchord.R

/**
 * The second way up for the lock screen player: a full-screen-intent notification, which the
 * system turns into the activity while the screen is off or locked. Silent and short-lived; the
 * activity cancels it as soon as it shows ([LockScreenController.onShown]).
 *
 * On Android 14+ the user decides whether an app may use full-screen intents (Settings → Apps →
 * Special access → Full screen notifications); without it this posts nothing.
 */
internal object LockScreenFallback {
    private const val CHANNEL = "lock_screen_player"
    private const val ID = 0x10C5

    fun allowed(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < 34) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.canUseFullScreenIntent()
    }

    /** True when the notification went out. */
    fun post(context: Context, activity: Intent): Boolean {
        if (!allowed(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Lock screen player", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Brings the lock screen player up when the phone won't start it directly"
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    setShowBadge(false)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
                },
            )
        }
        val pending = PendingIntent.getActivity(
            context,
            ID,
            activity,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle("Now playing")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setFullScreenIntent(pending, true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter(8_000L)
            .build()
        return runCatching { manager.notify(ID, notification) }.isSuccess
    }

    fun cancel(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(ID) }
    }
}
