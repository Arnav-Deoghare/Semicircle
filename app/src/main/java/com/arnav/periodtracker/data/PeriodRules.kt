package com.arnav.periodtracker.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Why a start/end date can't be saved. [message] is ready to show on screen as-is. */
enum class DateProblem(val message: String) {
    FUTURE_START("A period can't start in the future."),
    FUTURE_END("A period can't end in the future."),
    END_BEFORE_START("The end date can't be before the start date."),
    OVERLAPS("Those dates overlap another logged period."),
    FUTURE_LOG("You can't log a day that hasn't come yet."),
    NOTHING_TO_END("There's no unfinished period to end on that date.")
}

/** What a tapped calendar day belongs to, and which actions make sense on it. */
data class DayInfo(
    val entry: CycleEntry?,         // the period covering this day, if any
    val canStart: Boolean,          // a new period can be started on this day
    val endableEntry: CycleEntry?   // the unfinished period that would be ended on this day, if any
)

/**
 * The rules for which days a period covers and which dates can be logged. Kept free of
 * Android and database code so the screens, the reminders and the tests all share them.
 *
 * `maxDays` is the "maximum period length" setting. A period with no end date counts as
 * ongoing for that many days; after that it was most likely never ended, so it stops
 * covering new days. It can still be ended, and a new one can still be started.
 */
object PeriodRules {

    /**
     * Older versions allowed an end date before the start date, which hid the period from the
     * calendar. Reading it as "not ended yet" makes it visible and editable again.
     */
    fun repaired(entry: CycleEntry): CycleEntry =
        if (entry.endDate != null && entry.endDate < entry.startDate) entry.copy(endDate = null) else entry

    fun entryOn(history: List<CycleEntry>, date: LocalDate, maxDays: Int, today: LocalDate = LocalDate.now()): CycleEntry? =
        history.filter { date >= it.startDate && date <= it.lastCoveredDay(today, maxDays) }
            .maxByOrNull { it.startDate }

    fun periodDays(history: List<CycleEntry>, maxDays: Int, today: LocalDate = LocalDate.now()): Set<LocalDate> =
        history.flatMap { entry ->
            val last = entry.lastCoveredDay(today, maxDays)
            generateSequence(entry.startDate) { it.plusDays(1) }.takeWhile { it <= last }
        }.toSet()

    /** The most recent period that never got an end date and is too old to still be going on. */
    fun unfinishedEntry(history: List<CycleEntry>, maxDays: Int, today: LocalDate = LocalDate.now()): CycleEntry? =
        history.filter { it.endDate == null && it.lastCoveredDay(today, maxDays) < today }
            .maxByOrNull { it.startDate }

    /** The unfinished period that ending on [date] applies to: the last one started on or before it. */
    fun endableEntry(history: List<CycleEntry>, date: LocalDate, today: LocalDate = LocalDate.now()): CycleEntry? {
        if (date > today) return null
        return history.filter { it.startDate <= date }.maxByOrNull { it.startDate }?.takeIf { it.endDate == null }
    }

    fun dayInfo(history: List<CycleEntry>, date: LocalDate, maxDays: Int, today: LocalDate = LocalDate.now()): DayInfo {
        val entry = entryOn(history, date, maxDays, today)
        return DayInfo(
            entry = entry,
            canStart = entry == null && date <= today,
            endableEntry = endableEntry(history, date, today)
        )
    }

    /** Checks the dates of a new or edited period against today and every other period. Null means they're fine. */
    fun checkDates(
        history: List<CycleEntry>,
        candidate: CycleEntry,
        maxDays: Int,
        today: LocalDate = LocalDate.now()
    ): DateProblem? {
        val end = candidate.endDate
        if (candidate.startDate > today) return DateProblem.FUTURE_START
        if (end != null && end < candidate.startDate) return DateProblem.END_BEFORE_START
        if (end != null && end > today) return DateProblem.FUTURE_END

        val candidateLast = end ?: candidate.startDate
        val overlaps = history.any { other ->
            if (other.id == candidate.id) return@any false
            // An unfinished period only reaches as far as the next one that's already logged.
            val nextStart = history.map { it.startDate }.filter { it > other.startDate }.minOrNull()
            var otherLast = other.lastCoveredDay(today, maxDays)
            if (other.endDate == null && nextStart != null) otherLast = minOf(otherLast, nextStart.minusDays(1))
            candidate.startDate <= otherLast && candidateLast >= other.startDate
        }
        return if (overlaps) DateProblem.OVERLAPS else null
    }

    /**
     * Starting a new period means every earlier unfinished one is over. Returns those with an
     * estimated end date: the usual period length, but always before the next period's start.
     */
    fun closeForgotten(history: List<CycleEntry>, newStart: LocalDate, usualLength: Int): List<CycleEntry> {
        val starts = history.map { it.startDate } + newStart
        return history.filter { it.endDate == null && it.startDate < newStart }.map { entry ->
            val nextStart = starts.filter { it > entry.startDate }.min()
            val estimate = entry.startDate.plusDays((usualLength - 1).coerceAtLeast(0).toLong())
            entry.copy(endDate = minOf(estimate, nextStart.minusDays(1)))
        }
    }
}

/**
 * The last day this period covers. An ended period covers up to its end date; an unfinished
 * one covers every day so far, up to [maxDays] days in total.
 */
fun CycleEntry.lastCoveredDay(today: LocalDate, maxDays: Int): LocalDate {
    val last = endDate ?: minOf(today, startDate.plusDays((maxDays - 1).toLong()))
    return maxOf(last, startDate)
}

/** Number of days from start to end, counting both. Null while there's no (valid) end date. */
val CycleEntry.lengthInDays: Int?
    get() = endDate?.let { ChronoUnit.DAYS.between(startDate, it).toInt() + 1 }?.takeIf { it >= 1 }
