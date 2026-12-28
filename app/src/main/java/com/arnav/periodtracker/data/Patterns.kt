package com.arnav.periodtracker.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Looks for things that repeat around her periods, such as "Cramps usually start on day 1 of
 * your period." Only says something once it has happened in at least [MIN_PERIODS] of the recent
 * periods with logs, and in more than half of them.
 */
object Patterns {

    private const val MIN_PERIODS = 3
    private const val RECENT_PERIODS = 6
    private const val DAYS_BEFORE = 7L
    private const val MAX_PATTERNS = 5

    /** One period with the days logged during it (by day number) and in the week before it (by days to go). */
    private class LoggedPeriod(val during: Map<Int, DayLog>, val before: Map<Int, DayLog>)

    private class Pattern(val text: String, val periods: Int)

    fun find(
        history: List<CycleEntry>,
        dayLogs: Collection<DayLog>,
        maxDays: Int,
        today: LocalDate = LocalDate.now()
    ): List<String> {
        val periods = loggedPeriods(history, dayLogs.associateBy { it.date }, maxDays, today)
        if (periods.size < MIN_PERIODS) return emptyList()

        val logs = periods.flatMap { it.during.values + it.before.values }
        val symptoms = logs.flatMap { it.symptoms }.distinct().mapNotNull { symptom ->
            val verb = if (symptom.endsWith("s")) "start" else "starts"
            timing(periods, "$symptom usually $verb") { symptom in it.symptoms }
        }
        val moods = logs.mapNotNull { it.moodKey() }.distinct().mapNotNull { mood ->
            timing(periods, "Feeling \u201c$mood\u201d usually starts") { it.moodKey() == mood }
        }
        return (listOfNotNull(heaviestDay(periods)) + symptoms + moods)
            .sortedByDescending { it.periods }
            .take(MAX_PATTERNS)
            .map { it.text }
    }

    private fun loggedPeriods(
        history: List<CycleEntry>,
        logs: Map<LocalDate, DayLog>,
        maxDays: Int,
        today: LocalDate
    ): List<LoggedPeriod> = history
        .map(PeriodRules::repaired)
        .filter { it.startDate <= today }
        .sortedByDescending { it.startDate }
        .distinctBy { it.startDate }
        .map { entry ->
            val length = ChronoUnit.DAYS.between(entry.startDate, entry.lastCoveredDay(today, maxDays)) + 1
            LoggedPeriod(
                during = (1..length).mapNotNull { day -> logs[entry.startDate.plusDays(day - 1)]?.let { day.toInt() to it } }.toMap(),
                before = (1..DAYS_BEFORE).mapNotNull { day -> logs[entry.startDate.minusDays(day)]?.let { day.toInt() to it } }.toMap()
            )
        }
        .filter { it.during.isNotEmpty() || it.before.isNotEmpty() }
        .take(RECENT_PERIODS)

    /** When something usually begins: in the week before a period if that's common, otherwise during it. */
    private fun timing(periods: List<LoggedPeriod>, subject: String, matches: (DayLog) -> Boolean): Pattern? {
        val firstDaysBefore = periods.mapNotNull { period -> period.before.filterValues(matches).keys.maxOrNull() }
        if (isUsual(firstDaysBefore.size, periods.size)) {
            val text = when (val day = typicalDay(firstDaysBefore)) {
                null -> "$subject in the week before your period."
                1 -> "$subject the day before your period."
                else -> "$subject about $day days before your period."
            }
            return Pattern(text, firstDaysBefore.size)
        }

        val inPeriods = periods.count { period -> period.during.values.any(matches) }
        if (!isUsual(inPeriods, periods.size)) return null
        val firstDays = periods.mapNotNull { period ->
            val matching = period.during.filterValues(matches)
            // A whole-period log says it happened, but not when.
            if (matching.values.any { it.wholePeriod }) null else matching.keys.minOrNull()
        }
        val day = typicalDay(firstDays)
        return Pattern(if (day == null) "$subject during your period." else "$subject on day $day of your period.", inPeriods)
    }

    private fun heaviestDay(periods: List<LoggedPeriod>): Pattern? {
        val tracked = periods.map { period -> period.during.filterValues { !it.wholePeriod && it.flow != null } }
            .filter { it.size >= 2 }
        val heavyDays = tracked.mapNotNull { days -> days.filterValues { it.flow == FlowLevel.HEAVY }.keys.minOrNull() }
        if (!isUsual(heavyDays.size, tracked.size)) return null
        return typicalDay(heavyDays)?.let { Pattern("Your flow is usually heavy from day $it.", heavyDays.size) }
    }

    private fun isUsual(count: Int, outOf: Int) = count >= MIN_PERIODS && count * 2 > outOf

    /** The middle day, if there are enough and most are within a day of it. Null when they're too spread out. */
    private fun typicalDay(days: List<Int>): Int? {
        if (days.size < MIN_PERIODS) return null
        val middle = days.sorted()[(days.size - 1) / 2]
        return middle.takeIf { days.count { abs(it - middle) <= 1 } * 3 >= days.size * 2 }
    }

    private fun DayLog.moodKey(): String? = mood?.trim()?.lowercase()?.ifEmpty { null }
}
