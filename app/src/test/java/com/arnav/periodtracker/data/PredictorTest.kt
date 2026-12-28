package com.arnav.periodtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class PredictorTest {
    private val today = LocalDate.of(2026, 12, 28)

    private fun daysAgo(n: Long) = today.minusDays(n)
    private fun five(startDaysAgo: Long) = CycleEntry(startDate = daysAgo(startDaysAgo), endDate = daysAgo(startDaysAgo - 4))
    private fun predict(history: List<CycleEntry>, cycle: Int = 28, period: Int = 5) =
        Predictor.predict(history, cycle, period, 10, today)

    @Test fun `regular cycles are averaged`() {
        val p = predict(listOf(five(10), five(38), five(66)))
        assertEquals(28, p.avgCycleLengthUsed)
        assertEquals(18, p.daysUntilNextPeriod)
        assertEquals(11, p.currentDayOfCycle)
    }

    @Test fun `one missed month does not change the average`() {
        assertEquals(28, predict(listOf(five(10), five(38), five(94))).avgCycleLengthUsed)
        assertEquals(28, predict(listOf(five(10), five(66), five(94))).avgCycleLengthUsed)
        assertEquals(28, Predictor.computeStats(listOf(five(10), five(38), five(94)), 28, today).longestCycleLength)
    }

    @Test fun `with only a missed month to go on, the setting is used`() {
        assertEquals(28, predict(listOf(five(10), five(66))).avgCycleLengthUsed)
    }

    @Test fun `a single long cycle still counts`() {
        assertEquals(34, predict(listOf(five(10), five(50), five(78))).avgCycleLengthUsed)
    }

    @Test fun `duplicated history gives the same prediction`() {
        val history = listOf(five(10), five(38), five(66))
        assertEquals(predict(history), predict(history + history))
        assertEquals(3, Predictor.computeStats(history + history, 28, today).totalPeriodsLogged)
    }

    @Test fun `late period has no phase, and a started one is menstrual`() {
        val late = predict(listOf(five(31), five(59)))
        assertNull(late.currentPhase)
        assertEquals(3, late.daysLate)

        val started = predict(listOf(CycleEntry(startDate = today), five(31), five(59)))
        assertEquals(CyclePhase.MENSTRUAL, started.currentPhase)
        assertEquals(0, started.daysLate)
    }

    @Test fun `due today is not late yet`() {
        val p = predict(listOf(five(28), five(56)))
        assertEquals(0, p.daysLate)
        assertEquals(CyclePhase.LUTEAL, p.currentPhase)
    }

    @Test fun `phase follows the logged end, not the usual length`() {
        val endedEarly = CycleEntry(startDate = daysAgo(3), endDate = daysAgo(1))
        assertEquals(CyclePhase.FOLLICULAR, predict(listOf(endedEarly)).currentPhase)
        assertEquals(CyclePhase.MENSTRUAL, predict(listOf(CycleEntry(startDate = daysAgo(6)))).currentPhase)
    }

    @Test fun `future entries are ignored`() {
        val history = listOf(five(10), five(38))
        assertEquals(predict(history), predict(history + CycleEntry(startDate = today.plusDays(5))))
    }

    @Test fun `bad end date does not affect the period length`() {
        val bad = CycleEntry(startDate = daysAgo(38), endDate = daysAgo(50))
        assertEquals(5, predict(listOf(five(10), bad)).avgPeriodLengthUsed)
    }

    @Test fun `ovulatory phase never starts during the period`() {
        for (cycle in 18..45) for (period in 2..10) {
            val start = LocalDate.of(2026, 1, 1)
            val t = Predictor.phaseTransitionDates(start, cycle, period)
            val label = "cycle $cycle, period $period"
            assertEquals(label, start.plusDays(period.toLong()), t.follicularStart)
            assertTrue(label, t.ovulatoryStart > t.follicularStart)
            assertTrue(label, t.lutealStart > t.ovulatoryStart)
            assertTrue(label, t.lutealStart < start.plusDays(cycle.toLong()))
        }
    }

    @Test fun `usual 28 day cycle keeps its ovulatory dates`() {
        val start = LocalDate.of(2026, 1, 1)
        val t = Predictor.phaseTransitionDates(start, 28, 5)
        assertEquals(start.plusDays(8), t.ovulatoryStart)
        assertEquals(start.plusDays(15), t.lutealStart)
    }

    @Test fun `unusual latest cycle is flagged`() {
        assertTrue(predict(listOf(five(10), five(50), five(78), five(106))).isLatestCycleIrregular)
        assertFalse(predict(listOf(five(10), five(38), five(66))).isLatestCycleIrregular)
    }

    @Test fun `regular cycles give three exact dates`() {
        val p = predict(listOf(five(10), five(38), five(66), five(94)))
        assertEquals(listOf(18L, 46L, 74L).map { today.plusDays(it) }, p.upcoming.map { it.start })
        assertTrue(p.upcoming.all { it.earliestStart == it.start && it.latestStart == it.start })
        assertEquals(today.plusDays(22), p.upcoming.first().end)
    }

    @Test fun `varying cycles give a range that widens further ahead`() {
        // Cycles of 26, 32, 25 and 29 days: 28 on average, varying by about 3.
        val p = predict(listOf(five(10), five(36), five(68), five(93), five(122)))
        assertEquals(28, p.avgCycleLengthUsed)
        val widths = p.upcoming.map { ChronoUnit.DAYS.between(it.start, it.latestStart) }
        assertEquals(listOf(3L, 4L, 5L), widths)
        assertEquals(p.upcoming[0].start.minusDays(3), p.upcoming[0].earliestStart)
    }

    @Test fun `two cycles are too few for a range`() {
        val first = predict(listOf(five(10), five(36), five(68))).upcoming.first()
        assertEquals(first.start, first.latestStart)
    }

    @Test fun `period is only late once the range has passed`() {
        // The same varying cycles, with the predicted day 3 and then 4 days ago.
        fun startedDaysAgo(n: Long) = predict(listOf(five(n), five(n + 26), five(n + 58), five(n + 83), five(n + 112)))
        assertEquals(0, startedDaysAgo(31).daysLate)
        assertEquals(CyclePhase.LUTEAL, startedDaysAgo(31).currentPhase)
        assertEquals(1, startedDaysAgo(32).daysLate)
        assertNull(startedDaysAgo(32).currentPhase)
    }

    @Test fun `while one is overdue the later periods count from today`() {
        val p = predict(listOf(five(40), five(68)))
        assertEquals(p.nextPredictedStart, p.upcoming[0].start)
        assertEquals(today.minusDays(12), p.upcoming[0].start)
        assertEquals(listOf(today.plusDays(28), today.plusDays(56)), p.upcoming.drop(1).map { it.start })
    }

    @Test fun `no history falls back to settings`() {
        val p = predict(emptyList(), cycle = 30)
        assertTrue(p.upcoming.isEmpty())
        assertNull(p.lastStart)
        assertNull(p.currentPhase)
        assertEquals(0, p.daysLate)
        assertEquals(30, p.daysUntilNextPeriod)
    }
}
