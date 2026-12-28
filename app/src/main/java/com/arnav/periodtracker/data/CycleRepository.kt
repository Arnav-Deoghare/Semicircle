package com.arnav.periodtracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** Thrown when a date breaks one of the [PeriodRules]. Nothing has been saved. */
class InvalidPeriodException(val problem: DateProblem) : Exception(problem.message)

class CycleRepository(private val dao: CycleDao) {

    // Checking the rules and saving has to happen as one step, or a double tap could log twice.
    private val writeLock = Mutex()

    fun observeAll(): Flow<List<CycleEntry>> = dao.observeAll().map { it.map(PeriodRules::repaired) }

    suspend fun all(): List<CycleEntry> = dao.all().map(PeriodRules::repaired)

    /** What [startPeriod] changed: the new entry, plus earlier unfinished ones as they were before being ended. */
    data class StartResult(val started: CycleEntry, val closedBefore: List<CycleEntry>)

    /**
     * Logs a period start. Earlier periods that never got an end date are ended at
     * [usualPeriodLength] days, since they can't still be going on once a new one starts.
     */
    suspend fun startPeriod(
        date: LocalDate,
        maxDays: Int,
        usualPeriodLength: Int,
        today: LocalDate = LocalDate.now()
    ): StartResult = writeLock.withLock {
        val history = all()
        val entry = CycleEntry(startDate = date)
        PeriodRules.checkDates(history, entry, maxDays, today)?.let { throw InvalidPeriodException(it) }

        val closed = PeriodRules.closeForgotten(history, date, usualPeriodLength)
        closed.forEach { dao.upsert(it) }
        val id = dao.upsert(entry)
        StartResult(entry.copy(id = id), history.filter { old -> closed.any { it.id == old.id } })
    }

    /** Ends the unfinished period that [date] belongs to. Returns the entry as it was before, for undo. */
    suspend fun endPeriod(date: LocalDate, today: LocalDate = LocalDate.now()): CycleEntry = writeLock.withLock {
        if (date > today) throw InvalidPeriodException(DateProblem.FUTURE_END)
        val open = PeriodRules.endableEntry(all(), date, today)
            ?: throw InvalidPeriodException(DateProblem.NOTHING_TO_END)
        dao.upsert(open.copy(endDate = date))
        open
    }

    /** Saves the details filled in for a period, leaving its dates alone. Does nothing if it has been deleted since. */
    suspend fun saveDetails(entry: CycleEntry) = writeLock.withLock {
        val stored = all().find { it.id == entry.id } ?: return@withLock
        dao.upsert(stored.copy(flow = entry.flow, symptoms = entry.symptoms, mood = entry.mood, notes = entry.notes))
        Unit
    }

    /** Saves a period's new dates, leaving its details alone. Does nothing if it has been deleted since. */
    suspend fun saveDates(entry: CycleEntry, maxDays: Int, today: LocalDate = LocalDate.now()) = writeLock.withLock {
        val history = all()
        val stored = history.find { it.id == entry.id } ?: return@withLock
        val changed = stored.copy(startDate = entry.startDate, endDate = entry.endDate)
        PeriodRules.checkDates(history, changed, maxDays, today)?.let { throw InvalidPeriodException(it) }
        dao.upsert(changed)
        Unit
    }

    /** Gives periods back the end dates they had, for undo. Skips any that have been deleted since. */
    suspend fun restoreEndDates(entries: List<CycleEntry>) = writeLock.withLock {
        val history = all()
        entries.forEach { old ->
            history.find { it.id == old.id }?.let { dao.upsert(it.copy(endDate = old.endDate)) }
        }
    }

    /** Returns the entry as it was stored, for undo. Null if it was already gone. */
    suspend fun deleteEntry(entry: CycleEntry): CycleEntry? = writeLock.withLock {
        all().find { it.id == entry.id }?.also { dao.delete(it) }
    }

    /** Puts a deleted entry back, unless something else has been logged on its dates since. */
    suspend fun undoDelete(entry: CycleEntry, maxDays: Int, today: LocalDate = LocalDate.now()) = writeLock.withLock {
        val overlaps = PeriodRules.checkDates(all(), entry, maxDays, today) == DateProblem.OVERLAPS
        if (overlaps) throw InvalidPeriodException(DateProblem.OVERLAPS)
        dao.upsert(entry)
        Unit
    }

    /**
     * Adds backed-up periods that aren't already here and returns how many were added. Anything
     * overlapping a period that's already logged is skipped, so importing a backup twice is harmless.
     */
    suspend fun importEntries(entries: List<CycleEntry>, today: LocalDate = LocalDate.now()): Int = writeLock.withLock {
        val existing = all()
        val new = entries
            .map { PeriodRules.repaired(it.copy(id = 0)) }
            .distinct()
            .filter { it.startDate <= today }
            .filterNot { entry ->
                existing.any {
                    entry.startDate <= (it.endDate ?: it.startDate) && (entry.endDate ?: entry.startDate) >= it.startDate
                }
            }
        new.forEach { dao.upsert(it) }
        new.size
    }

    /** Clears up after older versions, where importing a backup twice saved every period twice. */
    suspend fun removeExactDuplicates() = writeLock.withLock {
        dao.all().groupBy { it.copy(id = 0) }.values.forEach { copies ->
            copies.sortedBy { it.id }.drop(1).forEach { dao.delete(it) }
        }
    }
}
