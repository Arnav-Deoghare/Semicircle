package com.arnav.periodtracker.notifications

import com.arnav.periodtracker.data.CycleEntry
import com.arnav.periodtracker.data.CyclePrediction
import com.arnav.periodtracker.data.SemicircleSettings
import com.arnav.periodtracker.data.PeriodRules
import com.arnav.periodtracker.data.PhaseTransitionDates
import com.arnav.periodtracker.data.Predictor
import com.arnav.periodtracker.data.lengthInDays
import java.time.LocalDate

/** The notifications the app can send. [workName] identifies the scheduled job, so rescheduling replaces it. */
enum class ReminderKind(val workName: String, val title: String) {
    PERIOD("bloom_period_reminder", "Heads up \uD83C\uDF38"),
    FOLLICULAR("phase_reminder_follicular", "Follicular phase started \uD83C\uDF31"),
    OVULATORY("phase_reminder_ovulatory", "Ovulatory phase started \u2600\uFE0F"),
    LUTEAL("phase_reminder_luteal", "Luteal phase started \uD83C\uDF42");

    val message: String
        get() = when (this) {
            PERIOD -> "Your period is expected soon. Maybe grab a favorite snack today."
            FOLLICULAR -> "Your energy is likely picking back up."
            OVULATORY -> "You may have more energy than usual today."
            LUTEAL -> "Be extra kind to yourself this week, snacks included."
        }

    fun isEnabled(settings: SemicircleSettings): Boolean =
        if (this == PERIOD) settings.periodReminders else settings.phaseReminders
}

/**
 * Decides which reminders to send and when. Used twice: to schedule them, and again at the
 * moment one fires, so a reminder that no longer matches what's been logged is never shown.
 */
object ReminderPlanner {

    /** The day each switched-on reminder is due. Empty when nothing has been logged. */
    fun dueDates(history: List<CycleEntry>, settings: SemicircleSettings, today: LocalDate): Map<ReminderKind, LocalDate> {
        val prediction = predict(history, settings, today)
        val phases = phaseDates(history, prediction) ?: return emptyMap()
        return mapOf(
            ReminderKind.PERIOD to prediction.nextPredictedStart.minusDays(settings.reminderDaysBefore.toLong()),
            ReminderKind.FOLLICULAR to phases.follicularStart,
            ReminderKind.OVULATORY to phases.ovulatoryStart,
            ReminderKind.LUTEAL to phases.lutealStart
        ).filterKeys { it.isEnabled(settings) }
    }

    /** True if a reminder firing now still makes sense. Allows for the phone delivering it a little late. */
    fun isStillDue(kind: ReminderKind, history: List<CycleEntry>, settings: SemicircleSettings, today: LocalDate): Boolean {
        val due = dueDates(history, settings, today)[kind] ?: return false
        if (PeriodRules.entryOn(history, today, settings.maxPeriodAllowableDays, today) != null) return false
        val lastUsefulDay = when (kind) {
            ReminderKind.PERIOD -> predict(history, settings, today).nextPredictedStart
            else -> due.plusDays(1)
        }
        return today in due..lastUsefulDay
    }

    private fun predict(history: List<CycleEntry>, settings: SemicircleSettings, today: LocalDate): CyclePrediction =
        Predictor.predict(
            history, settings.avgCycleLength, settings.defaultPeriodLength, settings.maxPeriodAllowableDays, today
        )

    private fun phaseDates(history: List<CycleEntry>, prediction: CyclePrediction): PhaseTransitionDates? {
        val lastStart = prediction.lastStart ?: return null
        // Once she's logged the end of this period, count from that instead of the usual length.
        val periodLength = history.filter { it.startDate == lastStart }.firstNotNullOfOrNull { it.lengthInDays }
            ?: prediction.avgPeriodLengthUsed
        return Predictor.phaseTransitionDates(lastStart, prediction.avgCycleLengthUsed, periodLength)
    }
}
