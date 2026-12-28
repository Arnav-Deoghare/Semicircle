package com.arnav.periodtracker.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.arnav.periodtracker.data.AppDatabase
import com.arnav.periodtracker.data.CycleRepository
import com.arnav.periodtracker.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** The countdown on the home screen. The app refreshes it after every change, and an alarm does after midnight. */
class CountdownWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_NEW_DAY,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED -> refreshInBackground(context)
            else -> super.onReceive(context, intent)
        }
    }

    // Android also calls this after a restart and after an app update, both of which clear the alarm.
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshInBackground(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refreshInBackground(context)

    /** The last one was taken off the home screen. */
    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(newDayIntent(context))
    }

    private fun refreshInBackground(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                refresh(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "CountdownWidget"
        private const val ACTION_NEW_DAY = "com.arnav.periodtracker.widget.NEW_DAY"
        private const val TEN_MINUTES = 10 * 60 * 1000L

        // One at a time, so the widget always ends up showing the newest data.
        private val lock = Mutex()

        /**
         * Redraws every widget from what's saved right now: call it after a change has been saved.
         * Does nothing when there's no widget. A failure leaves the old one up rather than closing the app.
         */
        suspend fun refresh(context: Context) = withContext(Dispatchers.Default) {
            lock.withLock {
                try {
                    redraw(context.applicationContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Couldn't refresh the widget", e)
                }
            }
        }

        private suspend fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return // some devices have no widgets
            val ids = manager.getAppWidgetIds(ComponentName(context, CountdownWidget::class.java))
            if (ids.isEmpty()) return
            scheduleNewDay(context)

            val history = CycleRepository(AppDatabase.get(context).cycleDao()).all()
            val settings = SettingsRepository(context).settings.first()
            val content = CountdownContent.of(history, settings, LocalDate.now())
            val renderer = CountdownRenderer(context, content, settings.darkModePreference)
            ids.forEach { manager.updateAppWidget(it, renderer.render(manager.getAppWidgetOptions(it))) }
        }

        /** Doesn't wake the phone: if it's asleep at midnight, the count changes when it's next used. */
        private fun scheduleNewDay(context: Context) {
            val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            context.getSystemService(AlarmManager::class.java)
                .setWindow(AlarmManager.RTC, midnight, TEN_MINUTES, newDayIntent(context))
        }

        private fun newDayIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, CountdownWidget::class.java).setAction(ACTION_NEW_DAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
