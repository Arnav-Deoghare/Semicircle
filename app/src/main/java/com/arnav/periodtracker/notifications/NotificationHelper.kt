package com.arnav.periodtracker.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object NotificationHelper {
    const val CHANNEL_ID = "bloom_reminders"
    private const val EXTRA_KIND = "reminder_kind"
    private const val DISCREET_TITLE = "A note for you"
    private const val DISCREET_TEXT = "Open Semicircle to see it."

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Cycle reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Heads-up before the next expected period start, and phase-change alerts"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    /**
     * The notification never says what it's about. On phones that show notification content on the
     * lock screen, anyone can expand it without unlocking. The app shows the message once it's tapped.
     */
    fun showReminder(context: Context, kind: ReminderKind) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.arnav.periodtracker.R.drawable.ic_notification)
            .setContentTitle(DISCREET_TITLE)
            .setContentText(DISCREET_TEXT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context, kind))
            .build()

        NotificationManagerCompat.from(context).notify(notificationId(kind), notification)
    }

    /** Takes a reminder down if it's still showing. */
    fun dismiss(context: Context, kind: ReminderKind) =
        NotificationManagerCompat.from(context).cancel(notificationId(kind))

    /** The reminder that was tapped to open the app, if any. Reopening from recent apps doesn't count. */
    fun tappedReminder(intent: Intent): ReminderKind? {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        val name = intent.getStringExtra(EXTRA_KIND)
        return ReminderKind.entries.find { it.name == name }
    }

    private fun notificationId(kind: ReminderKind) = 1001 + kind.ordinal

    /** The launcher icon's intent, so tapping returns to the open app instead of stacking a second copy. */
    private fun openAppIntent(context: Context, kind: ReminderKind): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
            intent.putExtra(EXTRA_KIND, kind.name)
            // Its own request code, or Android would reuse one intent for every kind of reminder.
            PendingIntent.getActivity(
                context, notificationId(kind), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
}