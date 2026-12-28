package com.arnav.periodtracker.widget

import com.arnav.periodtracker.data.CycleEntry
import com.arnav.periodtracker.data.PeriodRules
import com.arnav.periodtracker.data.Predictor
import com.arnav.periodtracker.data.SemicircleSettings
import com.arnav.periodtracker.ui.components.PhaseSegment
import com.arnav.periodtracker.ui.components.isRange
import com.arnav.periodtracker.ui.components.phaseSegments
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * What the home screen widget shows. Anyone who sees the phone can read it, so the text never
 * says what is being counted: no "period", no "late" and no phase names.
 *
 * @param progress where today sits on the arc, 0 to 1, or null when nothing has been logged
 */
data class CountdownContent(
    val headline: String,
    val below: String,
    val segments: List<PhaseSegment> = emptyList(),
    val progress: Float? = null
) {
    companion object {
        private val SHORT_DATE = DateTimeFormatter.ofPattern("MMM d")

        fun of(history: List<CycleEntry>, settings: SemicircleSettings, today: LocalDate): CountdownContent {
            val maxDays = settings.maxPeriodAllowableDays
            val prediction = Predictor.predict(
                history, settings.avgCycleLength, settings.defaultPeriodLength, maxDays, today
            )
            val dayOfCycle = prediction.currentDayOfCycle ?: return CountdownContent("Semicircle", "Tap to open")

            val current = PeriodRules.entryOn(history, today, maxDays, today)
            val expected = prediction.upcoming.first()
            val date = expected.start.format(SHORT_DATE)
            // When cycles vary, the date is only the middle of a range.
            val (headline, below) = when {
                current != null -> "Day ${ChronoUnit.DAYS.between(current.startDate, today) + 1}" to
                    (if (expected.isRange) "next around $date" else "next $date")
                prediction.daysLate > 0 -> days(prediction.daysLate) to "since ${expected.latestStart.format(SHORT_DATE)}"
                prediction.daysUntilNextPeriod <= 0 && expected.isRange -> "Any day" to "around $date"
                prediction.daysUntilNextPeriod <= 0 -> "Today" to date
                else -> days(prediction.daysUntilNextPeriod) to (if (expected.isRange) "around $date" else "until $date")
            }
            return CountdownContent(
                headline = headline,
                below = below,
                segments = phaseSegments(prediction),
                progress = if (prediction.daysLate > 0) 1f
                else ((dayOfCycle - 0.5f) / prediction.avgCycleLengthUsed).coerceIn(0f, 1f)
            )
        }

        private fun days(count: Int) = if (count == 1) "1 day" else "$count days"
    }
}
