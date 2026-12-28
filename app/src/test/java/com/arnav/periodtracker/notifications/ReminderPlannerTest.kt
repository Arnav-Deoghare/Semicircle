package com.arnav.periodtracker.notifications

import com.arnav.periodtracker.data.CycleEntry
import com.arnav.periodtracker.data.SemicircleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReminderPlannerTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val settings = SemicircleSettings()

    private fun daysAgo(n: Long) = today.minusDays(n)
    private fun five(startDaysAgo: Long) = CycleEntry(startDate = daysAgo(startDaysAgo), endDate = daysAgo(startDaysAgo - 4))
    private fun periodDue(history: List<CycleEntry>, s: SemicircleSettings = settings) =
        ReminderPlanner.isStillDue(ReminderKind.PERIOD, history, s, today)

    @Test fun `period reminder is due two days before`() {
        assertEquals(today, ReminderPlanner.dueDates(listOf(five(26)), settings, today)[ReminderKind.PERIOD])
        assertTrue(periodDue(listOf(five(26))))
        assertFalse(periodDue(listOf(five(25))))
    }

    @Test fun `logging the period on its due date silences the old reminder`() {
        assertTrue(periodDue(listOf(five(28))))
        assertFalse(periodDue(listOf(CycleEntry(startDate = today), five(28))))
    }

    @Test fun `late period sends no expected soon reminder`() {
        assertFalse(periodDue(listOf(five(30))))
    }

    @Test fun `nothing is sent when reminders are off or nothing is logged`() {
        assertFalse(periodDue(listOf(five(26)), settings.copy(periodReminders = false)))
        assertTrue(ReminderPlanner.dueDates(emptyList(), settings, today).isEmpty())
    }

    @Test fun `phase alerts wait while the period is still going on`() {
        val ongoing = listOf(CycleEntry(startDate = daysAgo(5)))
        assertFalse(ReminderPlanner.isStillDue(ReminderKind.FOLLICULAR, ongoing, settings, today))
        val ended = listOf(CycleEntry(startDate = daysAgo(5), endDate = daysAgo(1)))
        assertTrue(ReminderPlanner.isStillDue(ReminderKind.FOLLICULAR, ended, settings, today))
    }

    @Test fun `short cycle sends no ovulatory alert during a five day period`() {
        val short = settings.copy(avgCycleLength = 23)
        val history = listOf(CycleEntry(startDate = daysAgo(4)))
        assertTrue(ReminderPlanner.dueDates(history, short, today).getValue(ReminderKind.OVULATORY) > today.plusDays(1))
    }

    @Test fun `period and phase reminders are switched separately`() {
        val history = listOf(five(10))
        fun kinds(s: SemicircleSettings) = ReminderPlanner.dueDates(history, s, today).keys
        assertEquals(setOf(ReminderKind.PERIOD), kinds(settings.copy(phaseReminders = false)))
        assertEquals(
            setOf(ReminderKind.FOLLICULAR, ReminderKind.OVULATORY, ReminderKind.LUTEAL),
            kinds(settings.copy(periodReminders = false))
        )
    }

    @Test fun `messages speak to the person using the app`() {
        ReminderKind.entries.forEach { kind ->
            assertFalse(kind.message, Regex("\\b(she|her)\\b", RegexOption.IGNORE_CASE).containsMatchIn(kind.message))
        }
    }
}
