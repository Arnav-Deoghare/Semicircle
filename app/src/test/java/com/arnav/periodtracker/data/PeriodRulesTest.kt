package com.arnav.periodtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeriodRulesTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val maxDays = 10

    private fun period(id: Long, start: LocalDate, end: LocalDate? = null) = CycleEntry(id = id, startDate = start, endDate = end)
    private fun daysAgo(n: Long) = today.minusDays(n)

    @Test fun `ongoing period covers every day so far`() {
        val history = listOf(period(1, daysAgo(3)))
        assertEquals((0L..3L).map { daysAgo(it) }.toSet(), PeriodRules.periodDays(history, maxDays, today))
        assertEquals(1L, PeriodRules.entryOn(history, today, maxDays, today)?.id)
    }

    @Test fun `on day 11 a forgotten period can be ended or a new one started`() {
        val history = listOf(period(1, daysAgo(10)))
        val info = PeriodRules.dayInfo(history, today, maxDays, today)
        assertNull(info.entry)
        assertTrue(info.canStart)
        assertEquals(1L, info.endableEntry?.id)
        assertEquals(1L, PeriodRules.unfinishedEntry(history, maxDays, today)?.id)
    }

    @Test fun `period still within the maximum is ongoing, not unfinished`() {
        val history = listOf(period(1, daysAgo(9)))
        assertNull(PeriodRules.unfinishedEntry(history, maxDays, today))
        assertFalse(PeriodRules.dayInfo(history, today, maxDays, today).canStart)
    }

    @Test fun `future days offer neither start nor end`() {
        val info = PeriodRules.dayInfo(listOf(period(1, daysAgo(2))), today.plusDays(1), maxDays, today)
        assertFalse(info.canStart)
        assertNull(info.endableEntry)
    }

    @Test fun `ending applies to the period the day belongs to`() {
        val history = listOf(period(2, daysAgo(2)), period(1, daysAgo(30)))
        assertEquals(1L, PeriodRules.endableEntry(history, daysAgo(26), today)?.id)
        assertEquals(2L, PeriodRules.endableEntry(history, today, today)?.id)
    }

    @Test fun `bad dates are rejected`() {
        val history = listOf(period(1, daysAgo(40), daysAgo(36)))
        fun check(start: LocalDate, end: LocalDate?) = PeriodRules.checkDates(history, period(0, start, end), maxDays, today)
        assertEquals(DateProblem.FUTURE_START, check(today.plusDays(1), null))
        assertEquals(DateProblem.FUTURE_END, check(daysAgo(1), today.plusDays(1)))
        assertEquals(DateProblem.END_BEFORE_START, check(daysAgo(1), daysAgo(2)))
        assertEquals(DateProblem.OVERLAPS, check(daysAgo(42), daysAgo(38)))
        assertEquals(DateProblem.OVERLAPS, check(daysAgo(36), null))
        assertNull(check(daysAgo(3), today))
    }

    @Test fun `an entry never overlaps itself`() {
        val entry = period(1, daysAgo(5), daysAgo(2))
        assertNull(PeriodRules.checkDates(listOf(entry), entry.copy(endDate = daysAgo(1)), maxDays, today))
    }

    @Test fun `entry hidden by an end before its start becomes visible and endable`() {
        val fixed = PeriodRules.repaired(period(1, daysAgo(20), daysAgo(25)))
        assertNull(fixed.endDate)
        assertEquals(1L, PeriodRules.entryOn(listOf(fixed), daysAgo(20), maxDays, today)?.id)
        assertEquals(1L, PeriodRules.endableEntry(listOf(fixed), daysAgo(16), today)?.id)
    }

    @Test fun `entry already logged in the future stays visible so it can be deleted`() {
        val start = today.plusDays(4)
        assertEquals(1L, PeriodRules.entryOn(listOf(period(1, start)), start, maxDays, today)?.id)
    }

    @Test fun `forgotten period is closed before the next one starts`() {
        val closed = PeriodRules.closeForgotten(listOf(period(1, daysAgo(28))), today, usualLength = 5)
        assertEquals(daysAgo(24), closed.single().endDate)
        val squeezed = PeriodRules.closeForgotten(listOf(period(1, daysAgo(3))), today, usualLength = 5)
        assertEquals(daysAgo(1), squeezed.single().endDate)
    }
}
