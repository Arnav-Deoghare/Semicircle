package com.arnav.periodtracker.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class CyclePhase(val label: String, val blurb: String) {
    MENSTRUAL("Menstrual", "Period phase"),
    FOLLICULAR("Follicular", "Energy building"),
    OVULATION("Ovulatory", "Peak energy"),
    LUTEAL("Luteal", "Energy winding down")
}

/**
 * One expected period. Cycles vary, so it may begin any day from [earliestStart] to
 * [latestStart]; both equal [start] when cycles are regular or there's too little history to tell.
 */
data class ExpectedPeriod(
    val start: LocalDate,
    val end: LocalDate,
    val earliestStart: LocalDate,
    val latestStart: LocalDate
)

data class CyclePrediction(
    val lastStart: LocalDate?,
    val nextPredictedStart: LocalDate,
    val upcoming: List<ExpectedPeriod>,   // the next few periods, nearest first; the first may be overdue. Empty if no history yet
    val fertileWindowStart: LocalDate,
    val fertileWindowEnd: LocalDate,
    val ovulationDay: LocalDate,
    val avgCycleLengthUsed: Int,
    val avgPeriodLengthUsed: Int,
    val periodLengthIsLearned: Boolean,   // true once we have real logged data, false while using the settings default
    val currentDayOfCycle: Int?,          // null if no history yet
    val daysUntilNextPeriod: Int,
    val daysLate: Int,                    // days past the latest expected start; 0 when not late or while a period is on
    val currentPhase: CyclePhase?,        // null if no history yet, or while the next period is late
    val isLatestCycleIrregular: Boolean,  // true if the most recent completed cycle deviated a lot from her usual pattern
    val latestCycleLength: Int?           // length of the most recent completed cycle, if there is one
)

data class CycleStats(
    val totalPeriodsLogged: Int,
    val avgCycleLength: Int?,      // null if fewer than 2 cycles logged
    val shortestCycleLength: Int?,
    val longestCycleLength: Int?,
    val avgPeriodLength: Int?,     // null if no completed periods logged
    val shortestPeriodLength: Int?,
    val longestPeriodLength: Int?
)

data class PhaseTransitionDates(
    val follicularStart: LocalDate,
    val ovulatoryStart: LocalDate,
    val lutealStart: LocalDate
)

/**
 * Simple, transparent prediction: average the last few logged cycle lengths and period
 * lengths (falling back to user-set defaults until there's real history), then project
 * forward from the most recent period start.
 *
 * Entries dated in the future are ignored, periods logged twice count once, and a gap that
 * looks like a month nobody logged is left out of the averages.
 */
object Predictor {

    private const val IRREGULARITY_THRESHOLD_DAYS = 7

    /** Starts closer together than this are one cycle logged more than once, not two cycles. */
    private const val MIN_CYCLE_DAYS = 15

    /** Averages never go above this, so a longer gap can't be used as the "usual" cycle length. */
    private const val MAX_CYCLE_DAYS = 45

    /** A gap this many times the usual cycle length means at least one period wasn't logged. */
    private const val MISSED_PERIOD_RATIO = 1.75

    /** Longer "periods" were most likely ended late, so they don't count towards the usual length. */
    private const val MAX_PLAUSIBLE_PERIOD_DAYS = 15

    private const val UPCOMING_PERIODS = 3

    /** Fewer past cycles than this say too little about how much hers vary. */
    private const val MIN_CYCLES_FOR_RANGE = 3

    /** A wider range than this many days either side isn't useful to plan around. */
    private const val MAX_RANGE_DAYS = 10

    fun predict(
        history: List<CycleEntry>,
        fallbackAvgCycleLength: Int,
        fallbackAvgPeriodLength: Int,
        maxPeriodDays: Int = SemicircleSettings().maxPeriodAllowableDays,
        today: LocalDate = LocalDate.now()
    ): CyclePrediction {
        val sorted = usableEntries(history, today)
        val latest = sorted.firstOrNull()
        val lastStart = latest?.startDate

        val cycleGaps = cycleGaps(sorted)
        val usableGaps = withoutMissedPeriods(cycleGaps, fallbackAvgCycleLength)
        val avgCycleLength = usableGaps.takeLast6Average() ?: fallbackAvgCycleLength
        val learnedPeriodLength = computeAveragePeriodLength(sorted)
        val avgPeriodLength = learnedPeriodLength ?: fallbackAvgPeriodLength

        val nextStart = lastStart?.plusDays(avgCycleLength.toLong()) ?: today.plusDays(avgCycleLength.toLong())

        // Ovulation is roughly 14 days before the *next* period.
        val ovulation = nextStart.minusDays(14)
        val fertileStart = ovulation.minusDays(5)
        val fertileEnd = ovulation.plusDays(1)

        val currentDay = lastStart?.let { ChronoUnit.DAYS.between(it, today).toInt() + 1 }
        val daysUntil = ChronoUnit.DAYS.between(today, nextStart).toInt()

        val isOnPeriod = PeriodRules.entryOn(sorted, today, maxPeriodDays, today) != null
        val upcoming = if (lastStart == null) emptyList() else
            upcomingPeriods(nextStart, avgCycleLength, avgPeriodLength, variation(usableGaps), today)
        val daysLate = if (upcoming.isEmpty() || isOnPeriod) 0 else
            ChronoUnit.DAYS.between(upcoming.first().latestStart, today).toInt().coerceAtLeast(0)

        val phase = when {
            latest == null || currentDay == null -> null
            isOnPeriod -> CyclePhase.MENSTRUAL
            daysLate > 0 -> null
            else -> phaseFor(currentDay, avgCycleLength, latest.lengthInDays ?: avgPeriodLength)
        }

        // Compare the single most recent cycle gap against the average of the gaps before it,
        // so a stress-affected or unusually short/long cycle gets flagged rather than silently
        // folded into the rolling average.
        val latestGap = cycleGaps.firstOrNull()
        val priorAverage = withoutMissedPeriods(cycleGaps.drop(1), fallbackAvgCycleLength).takeLast6Average()
        val isIrregular = latestGap != null && priorAverage != null &&
            kotlin.math.abs(latestGap - priorAverage) >= IRREGULARITY_THRESHOLD_DAYS

        return CyclePrediction(
            lastStart = lastStart,
            nextPredictedStart = nextStart,
            upcoming = upcoming,
            fertileWindowStart = fertileStart,
            fertileWindowEnd = fertileEnd,
            ovulationDay = ovulation,
            avgCycleLengthUsed = avgCycleLength,
            avgPeriodLengthUsed = avgPeriodLength,
            periodLengthIsLearned = learnedPeriodLength != null,
            currentDayOfCycle = currentDay,
            daysUntilNextPeriod = daysUntil,
            daysLate = daysLate,
            currentPhase = phase,
            isLatestCycleIrregular = isIrregular,
            latestCycleLength = latestGap
        )
    }

    fun computeStats(
        history: List<CycleEntry>,
        fallbackAvgCycleLength: Int = SemicircleSettings().avgCycleLength,
        today: LocalDate = LocalDate.now()
    ): CycleStats {
        val sorted = usableEntries(history, today)
        val gaps = withoutMissedPeriods(cycleGaps(sorted), fallbackAvgCycleLength)
        val periodLengths = sorted.mapNotNull { it.lengthInDays }

        return CycleStats(
            totalPeriodsLogged = sorted.size,
            avgCycleLength = if (gaps.isEmpty()) null else gaps.average().toInt(),
            shortestCycleLength = gaps.minOrNull(),
            longestCycleLength = gaps.maxOrNull(),
            avgPeriodLength = if (periodLengths.isEmpty()) null else periodLengths.average().toInt(),
            shortestPeriodLength = periodLengths.minOrNull(),
            longestPeriodLength = periodLengths.maxOrNull()
        )
    }

    /**
     * The calendar dates the Follicular/Ovulatory/Luteal phases are expected to begin,
     * based on the most recent logged start and the current learned cycle/period lengths.
     * Used to schedule "entering a new phase" notifications - one per transition, each
     * recomputed and rescheduled whenever new data changes the prediction.
     */
    fun phaseTransitionDates(lastStart: LocalDate, cycleLength: Int, periodLength: Int): PhaseTransitionDates {
        val (fertileStartDay, fertileEndDay) = phaseBoundaries(cycleLength, periodLength)
        return PhaseTransitionDates(
            follicularStart = lastStart.plusDays(periodLength.toLong()),
            ovulatoryStart = lastStart.plusDays((fertileStartDay - 1).toLong()),
            lutealStart = lastStart.plusDays(fertileEndDay.toLong())
        )
    }

    private fun phaseFor(day: Int, cycleLength: Int, periodLength: Int): CyclePhase {
        val (fertileStartDay, fertileEndDay) = phaseBoundaries(cycleLength, periodLength)

        return when {
            day < fertileStartDay -> CyclePhase.FOLLICULAR
            day <= fertileEndDay -> CyclePhase.OVULATION
            else -> CyclePhase.LUTEAL
        }
    }

    /**
     * First and last cycle day of the ovulatory phase. Shared by phaseFor and
     * phaseTransitionDates so the formula only lives in one place. In a short cycle it's
     * pushed back so it never begins during the period, with at least one follicular day between.
     */
    private fun phaseBoundaries(cycleLength: Int, periodLength: Int): Pair<Int, Int> {
        val ovulationDayOfCycle = (cycleLength - 14).coerceAtLeast(periodLength + 1)
        val fertileStartDay = (ovulationDayOfCycle - 5).coerceAtLeast(periodLength + 2)
        val fertileEndDay = (ovulationDayOfCycle + 1).coerceAtLeast(fertileStartDay)
        return fertileStartDay to fertileEndDay
    }

    /** Periods that have actually started, most recent first, with duplicates of the same start removed. */
    private fun usableEntries(history: List<CycleEntry>, today: LocalDate): List<CycleEntry> =
        history.map(PeriodRules::repaired)
            .filter { it.startDate <= today }
            .sortedWith(compareByDescending<CycleEntry> { it.startDate }.thenByDescending { it.endDate })
            .distinctBy { it.startDate }

    /**
     * The next period and the ones after it. If the next one is overdue it could start any day, so
     * the later ones are counted from today. Uncertainty adds up, so each range is wider than the last.
     */
    private fun upcomingPeriods(
        nextStart: LocalDate,
        cycleLength: Int,
        periodLength: Int,
        variation: Double,
        today: LocalDate
    ): List<ExpectedPeriod> = (0 until UPCOMING_PERIODS).map { index ->
        val start = if (index == 0) nextStart else maxOf(nextStart, today).plusDays(index.toLong() * cycleLength)
        val range = (variation * sqrt(index + 1.0)).roundToInt().coerceAtMost(MAX_RANGE_DAYS).toLong()
        ExpectedPeriod(
            start = start,
            end = start.plusDays(periodLength - 1L),
            earliestStart = start.minusDays(range),
            latestStart = start.plusDays(range)
        )
    }

    /** How many days her recent cycles typically differ from their average (the standard deviation). */
    private fun variation(gaps: List<Int>): Double {
        val recent = gaps.take(6)
        if (recent.size < MIN_CYCLES_FOR_RANGE) return 0.0
        val average = recent.average()
        val deviation = sqrt(recent.sumOf { (it - average) * (it - average) } / (recent.size - 1))
        return if (deviation < 1) 0.0 else deviation
    }

    /** Gaps (in days) between consecutive logged cycle starts, most recent first. Empty if fewer than 2 entries. */
    private fun cycleGaps(sortedDesc: List<CycleEntry>): List<Int> {
        val starts = mutableListOf<LocalDate>()
        sortedDesc.map { it.startDate }.reversed().forEach { start ->
            val previous = starts.lastOrNull()
            if (previous == null || ChronoUnit.DAYS.between(previous, start) >= MIN_CYCLE_DAYS) starts.add(start)
        }
        return starts.zipWithNext { older, newer -> ChronoUnit.DAYS.between(older, newer).toInt() }.reversed()
    }

    /**
     * Drops gaps that span one or more unlogged periods. "Usual" is the median of her plausible
     * gaps, or the cycle length from settings when there are none yet.
     */
    private fun withoutMissedPeriods(gaps: List<Int>, fallbackAvgCycleLength: Int): List<Int> {
        val plausible = gaps.filter { it <= MAX_CYCLE_DAYS }.sorted()
        val usual = if (plausible.isEmpty()) fallbackAvgCycleLength else plausible[(plausible.size - 1) / 2]
        return gaps.filter { it < usual * MISSED_PERIOD_RATIO }
    }

    private fun List<Int>.takeLast6Average(): Int? {
        val recent = take(6)
        if (recent.isEmpty()) return null
        return recent.average().toInt().coerceIn(18, MAX_CYCLE_DAYS)
    }

    /**
     * Averages the length of the last up-to-6 *completed* periods (both start and end logged).
     * Returns null until at least one full period has been logged, so callers can fall back
     * to the user's manual default in settings.
     */
    private fun computeAveragePeriodLength(sortedDesc: List<CycleEntry>): Int? {
        val lengths = sortedDesc.mapNotNull { it.lengthInDays }.filter { it <= MAX_PLAUSIBLE_PERIOD_DAYS }.take(6)
        if (lengths.isEmpty()) return null
        return lengths.average().toInt().coerceIn(2, 10)
    }
}