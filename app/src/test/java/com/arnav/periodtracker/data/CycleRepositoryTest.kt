package com.arnav.periodtracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

private class FakeDao(vararg initial: CycleEntry) : CycleDao {
    val rows = initial.associateBy { it.id }.toMutableMap()
    override fun observeAll(): Flow<List<CycleEntry>> = MutableStateFlow(rows.values.toList())
    override suspend fun all() = rows.values.sortedByDescending { it.startDate }
    override suspend fun upsert(entry: CycleEntry): Long {
        val id = if (entry.id == 0L) (rows.keys.maxOrNull() ?: 0L) + 1 else entry.id
        rows[id] = entry.copy(id = id)
        return id
    }
    override suspend fun delete(entry: CycleEntry) { rows.remove(entry.id) }
}

class CycleRepositoryTest {
    private val today = LocalDate.of(2026, 12, 28)
    private fun daysAgo(n: Long) = today.minusDays(n)

    private fun problemFrom(block: suspend () -> Unit): DateProblem? = runBlocking {
        try { block(); null } catch (e: InvalidPeriodException) { e.problem }
    }

    @Test fun `starting closes a forgotten period, and undo brings it back`() = runBlocking {
        val forgotten = CycleEntry(id = 1, startDate = daysAgo(28), notes = "keep me")
        val dao = FakeDao(forgotten)
        val repo = CycleRepository(dao)

        val result = repo.startPeriod(today, 10, 5, today)
        assertEquals(forgotten.copy(endDate = daysAgo(24)), dao.rows[1])
        assertNull(dao.rows.getValue(result.started.id).endDate)

        repo.deleteEntry(result.started)
        repo.restoreEndDates(result.closedBefore)
        assertEquals(listOf(forgotten), dao.all())
    }

    @Test fun `rejected dates save nothing`() {
        val dao = FakeDao(CycleEntry(id = 1, startDate = daysAgo(3)))
        val repo = CycleRepository(dao)
        val before = dao.rows.toMap()
        assertEquals(DateProblem.FUTURE_START, problemFrom { repo.startPeriod(today.plusDays(1), 10, 5, today) })
        assertEquals(DateProblem.OVERLAPS, problemFrom { repo.startPeriod(today, 10, 5, today) })
        assertEquals(DateProblem.NOTHING_TO_END, problemFrom { repo.endPeriod(daysAgo(9), today) })
        assertEquals(DateProblem.END_BEFORE_START, problemFrom {
            repo.saveDates(before.getValue(1).copy(endDate = daysAgo(5)), 10, today)
        })
        assertEquals(before, dao.rows)
    }

    @Test fun `a period of any age can be ended`() = runBlocking {
        val dao = FakeDao(CycleEntry(id = 1, startDate = daysAgo(18)))
        CycleRepository(dao).endPeriod(daysAgo(13), today)
        assertEquals(daysAgo(13), dao.rows.getValue(1).endDate)
    }

    @Test fun `details can be saved on an entry whose old dates break the rules`() = runBlocking {
        val future = CycleEntry(id = 1, startDate = today.plusDays(3))
        val dao = FakeDao(future)
        CycleRepository(dao).saveDetails(future.copy(notes = "hi"))
        assertEquals("hi", dao.rows.getValue(1).notes)
    }

    @Test fun `details saved just after a delete don't bring the period back`() = runBlocking {
        val entry = CycleEntry(id = 1, startDate = daysAgo(3))
        val dao = FakeDao(entry)
        val repo = CycleRepository(dao)
        repo.deleteEntry(entry)
        repo.saveDetails(entry.copy(notes = "late"))
        assertEquals(0, dao.rows.size)
    }

    @Test fun `details saved just after the period ended keep the new dates`() = runBlocking {
        val shown = CycleEntry(id = 1, startDate = daysAgo(8))
        val dao = FakeDao(shown)
        val repo = CycleRepository(dao)
        repo.endPeriod(daysAgo(4), today)
        repo.saveDates(shown.copy(startDate = daysAgo(9), endDate = daysAgo(4)), 10, today)
        repo.saveDetails(shown.copy(symptoms = listOf("Cramps")))
        assertEquals(
            CycleEntry(id = 1, startDate = daysAgo(9), endDate = daysAgo(4), symptoms = listOf("Cramps")), dao.rows[1]
        )
    }

    @Test fun `changing dates keeps details saved in the meantime`() = runBlocking {
        val shown = CycleEntry(id = 1, startDate = daysAgo(8))
        val dao = FakeDao(shown.copy(notes = "just saved"))
        CycleRepository(dao).saveDates(shown.copy(endDate = daysAgo(4)), 10, today)
        assertEquals(shown.copy(endDate = daysAgo(4), notes = "just saved"), dao.rows[1])
    }

    @Test fun `saving dates after a delete doesn't bring the period back`() = runBlocking {
        val entry = CycleEntry(id = 1, startDate = daysAgo(8))
        val dao = FakeDao(entry)
        val repo = CycleRepository(dao)
        repo.deleteEntry(entry)
        repo.saveDates(entry.copy(endDate = daysAgo(4)), 10, today)
        assertEquals(0, dao.rows.size)
    }

    @Test fun `undoing a delete brings back the latest saved version`() = runBlocking {
        val shown = CycleEntry(id = 1, startDate = daysAgo(8), endDate = daysAgo(4))
        val latest = shown.copy(notes = "just saved")
        val dao = FakeDao(latest)
        val repo = CycleRepository(dao)
        assertEquals(latest, repo.deleteEntry(shown))
        repo.undoDelete(latest, 10, today)
        assertEquals(latest, dao.rows[1])
    }

    @Test fun `undoing an end keeps details saved in the meantime`() = runBlocking {
        val before = CycleEntry(id = 1, startDate = daysAgo(4))
        val dao = FakeDao(before.copy(endDate = today, notes = "just saved"))
        CycleRepository(dao).restoreEndDates(listOf(before))
        assertEquals(before.copy(notes = "just saved"), dao.rows[1])
    }

    @Test fun `importing the same backup twice adds nothing the second time`() = runBlocking {
        val dao = FakeDao()
        val repo = CycleRepository(dao)
        val backup = listOf(
            CycleEntry(startDate = daysAgo(38), endDate = daysAgo(34)),
            CycleEntry(startDate = daysAgo(66), endDate = daysAgo(62)),
            CycleEntry(startDate = daysAgo(2))
        )
        assertEquals(3, repo.importEntries(backup, today))
        assertEquals(0, repo.importEntries(backup, today))
        assertEquals(3, dao.rows.size)
    }

    @Test fun `cleanup removes only exact copies`() = runBlocking {
        val entry = CycleEntry(id = 1, startDate = daysAgo(38), endDate = daysAgo(34))
        val dao = FakeDao(entry, entry.copy(id = 2), entry.copy(id = 3, notes = "different"))
        CycleRepository(dao).removeExactDuplicates()
        assertEquals(setOf(1L, 3L), dao.rows.keys.toSet())
    }
}
