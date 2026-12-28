package com.arnav.periodtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PatternsTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val starts = listOf(10L, 38L, 66L, 94L).map { today.minusDays(it) }
    private val history = starts.map { CycleEntry(startDate = it, endDate = it.plusDays(4)) }

    private fun find(vararg logs: List<DayLog>) = Patterns.find(history, logs.toList().flatten(), 10, today)

    /** The same log on [day] of the first [periods] periods; day 0 is the day before a period. */
    private fun each(day: Long, periods: Int, log: (LocalDate) -> DayLog) = starts.take(periods).map { log(it.plusDays(day - 1)) }

    @Test fun `symptom that starts on the same day is found`() {
        val cramps = each(1, 3) { DayLog(it, symptoms = listOf("Cramps")) }
        val later = each(2, 3) { DayLog(it, symptoms = listOf("Cramps")) }
        assertEquals(listOf("Cramps usually start on day 1 of your period."), find(cramps, later))
    }

    @Test fun `twice is not a pattern`() {
        assertTrue(find(each(1, 2) { DayLog(it, symptoms = listOf("Cramps")) }, each(3, 4) { DayLog(it, notes = "x") }).isEmpty())
    }

    @Test fun `symptom before the period is found`() {
        val headache = each(-1, 3) { DayLog(it, symptoms = listOf("Headache")) }
        assertEquals(listOf("Headache usually starts about 2 days before your period."), find(headache))
    }

    @Test fun `old period details never claim a day`() {
        val old = each(1, 4) { DayLog(it, FlowLevel.HEAVY, listOf("Cramps"), wholePeriod = true) }
        assertEquals(listOf("Cramps usually start during your period."), find(old))
    }

    @Test fun `scattered days are described loosely`() {
        val logs = listOf(1L, 3L, 5L).mapIndexed { i, day -> DayLog(starts[i].plusDays(day - 1), symptoms = listOf("Acne")) }
        assertEquals(listOf("Acne usually starts during your period."), find(logs))
    }

    @Test fun `mood wording is matched whatever the capitals`() {
        val moods = listOf("Low", "low ", "LOW").mapIndexed { i, mood -> DayLog(starts[i].minusDays(1), mood = mood) }
        assertEquals(listOf("Feeling \u201clow\u201d usually starts the day before your period."), find(moods))
    }

    @Test fun `heavy flow day is found`() {
        val light = each(1, 3) { DayLog(it, FlowLevel.LIGHT) }
        val heavy = each(2, 3) { DayLog(it, FlowLevel.HEAVY) }
        assertEquals(listOf("Your flow is usually heavy from day 2."), find(light, heavy))
    }

    @Test fun `logs away from any period say nothing`() {
        assertTrue(find(each(14, 4) { DayLog(it, symptoms = listOf("Acne")) }).isEmpty())
    }
}
