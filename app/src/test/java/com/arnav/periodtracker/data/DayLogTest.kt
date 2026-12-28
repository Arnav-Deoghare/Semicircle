package com.arnav.periodtracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

private class FakeDayLogDao : DayLogDao {
    val rows = sortedMapOf<LocalDate, DayLog>()
    override fun observeAll(): Flow<List<DayLog>> = flowOf(rows.values.toList())
    override suspend fun all() = rows.values.toList()
    override suspend fun on(date: LocalDate) = rows[date]
    override suspend fun upsert(log: DayLog) { rows[log.date] = log }
    override suspend fun delete(log: DayLog) { rows.remove(log.date) }
}

class DayLogTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val dao = FakeDayLogDao()
    private val repo = DayLogRepository(dao)

    @Test fun `clearing everything removes the day`() = runBlocking {
        repo.save(DayLog(today, mood = "Calm"), today)
        repo.save(DayLog(today, mood = " "), today)
        assertTrue(dao.rows.isEmpty())
    }

    @Test fun `future days are refused`() = runBlocking {
        val problem = try {
            repo.save(DayLog(today.plusDays(1), mood = "Calm"), today); null
        } catch (e: InvalidPeriodException) { e.problem }
        assertEquals(DateProblem.FUTURE_LOG, problem)
        assertTrue(dao.rows.isEmpty())
    }

    @Test fun `editing old period details doesn't pin them to one day`() = runBlocking {
        dao.upsert(DayLog(today, symptoms = listOf("Cramps"), wholePeriod = true))
        repo.save(DayLog(today, symptoms = listOf("Cramps", "Acne")), today)
        assertEquals(true, dao.rows[today]?.wholePeriod)
    }

    @Test fun `import skips days that already have a log`() = runBlocking {
        val backup = listOf(DayLog(today, mood = "Calm"), DayLog(today.minusDays(1), notes = "hi"), DayLog(today.plusDays(1), notes = "no"))
        assertEquals(2, repo.import(backup, today))
        assertEquals(0, repo.import(backup, today))
        assertEquals(2, dao.rows.size)
    }

    @Test fun `a period with nothing filled in has no old details`() {
        assertNull(CycleEntry(startDate = today).oldDetails())
        assertEquals(FlowLevel.LIGHT, CycleEntry(startDate = today, flow = FlowLevel.LIGHT).oldDetails()?.flow)
    }
}
