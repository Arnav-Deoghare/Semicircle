package com.arnav.periodtracker.notifications

import android.content.Context
import androidx.work.*
import com.arnav.periodtracker.data.AppDatabase
import com.arnav.periodtracker.data.CycleRepository
import com.arnav.periodtracker.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Shows one reminder. What's been logged can change between scheduling and firing, so this
 * checks the current data first and stays silent if the reminder no longer applies.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val kind = kindFromInput()
        val history = CycleRepository(AppDatabase.get(applicationContext).cycleDao()).all()
        val settings = SettingsRepository(applicationContext).settings.first()

        if (ReminderPlanner.isStillDue(kind, history, settings, LocalDate.now())) {
            NotificationHelper.showReminder(applicationContext, kind)
        }
        return Result.success()
    }

    /** Jobs scheduled by older versions carry only a title, or nothing at all for the period reminder. */
    private fun kindFromInput(): ReminderKind {
        val name = inputData.getString(KEY_KIND)
        val oldTitle = inputData.getString(KEY_OLD_TITLE)
        return ReminderKind.entries.find { it.name == name || it.title == oldTitle } ?: ReminderKind.PERIOD
    }

    companion object {
        const val KEY_KIND = "kind"
        private const val KEY_OLD_TITLE = "title"
    }
}

object ReminderScheduler {

    // One at a time, so the last change made is always the one the schedule ends up based on.
    private val lock = Mutex()

    /**
     * Brings the scheduled reminders, and any already showing, in line with what's saved right now. Reads the database
     * and settings itself: call it after a change has been saved.
     */
    suspend fun reschedule(context: Context) = lock.withLock {
        val history = CycleRepository(AppDatabase.get(context).cycleDao()).all()
        val settings = SettingsRepository(context).settings.first()
        val today = LocalDate.now()
        val dueDates = ReminderPlanner.dueDates(history, settings, today)
        val workManager = WorkManager.getInstance(context)

        ReminderKind.entries.forEach { kind ->
            // For example, "expected soon" shouldn't stay up once the period has been logged.
            if (!ReminderPlanner.isStillDue(kind, history, settings, today)) NotificationHelper.dismiss(context, kind)

            val dueDate = dueDates[kind]
            if (dueDate == null) {
                workManager.cancelUniqueWork(kind.workName)
                return@forEach
            }
            // A time that has already passed is left alone: sending it now would repeat a reminder
            // on every change, and cancelling could drop one the phone is just about to deliver.
            val delay = millisUntil(dueDate, settings.reminderMinuteOfDay)
            if (delay > 0) {
                val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(ReminderWorker.KEY_KIND to kind.name))
                    .build()
                workManager.enqueueUniqueWork(kind.workName, ExistingWorkPolicy.REPLACE, request)
            }
        }
    }

    private fun millisUntil(date: LocalDate, minuteOfDay: Int): Long {
        val target = date.atTime(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)).atZone(ZoneId.systemDefault()).toInstant()
        return target.toEpochMilli() - Instant.now().toEpochMilli()
    }
}
