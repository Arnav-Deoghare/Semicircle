package com.arnav.periodtracker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** What was logged for one day, whether or not it falls in a period. */
@Entity(tableName = "day_logs")
data class DayLog(
    @PrimaryKey val date: LocalDate,
    val flow: FlowLevel? = null,
    val symptoms: List<String> = emptyList(),
    val mood: String? = null,
    val notes: String = "",
    /**
     * True for details from before days could be logged separately. They described a whole period
     * and now sit on its first day, so they can't tell which day something happened.
     */
    val wholePeriod: Boolean = false
) {
    val isEmpty: Boolean
        get() = flow == null && symptoms.isEmpty() && mood.isNullOrBlank() && notes.isBlank()

    /** Combines two logs for the same day without dropping anything from either. */
    fun mergedWith(other: DayLog) = DayLog(
        date = date,
        flow = flow ?: other.flow,
        symptoms = (symptoms + other.symptoms).distinct(),
        mood = listOfNotNull(mood, other.mood).filter { it.isNotBlank() }.distinct().joinToString(", ").ifEmpty { null },
        notes = listOf(notes, other.notes).filter { it.isNotBlank() }.distinct().joinToString("\n"),
        wholePeriod = wholePeriod || other.wholePeriod
    )
}

/**
 * The details older versions saved on a whole period, as a log for its first day. Null if
 * nothing was filled in. Medium was the preset flow, so on its own it doesn't count.
 */
fun CycleEntry.oldDetails(): DayLog? {
    val nothingFilledIn = flow == FlowLevel.MEDIUM && symptoms.isEmpty() && mood.isNullOrBlank() && notes.isBlank()
    return if (nothingFilledIn) null else DayLog(startDate, flow, symptoms, mood, notes, wholePeriod = true)
}

/** One log per day, combining any that share a date. */
fun List<DayLog>.mergedByDay(): List<DayLog> =
    groupBy { it.date }.values.map { sameDay -> sameDay.reduce(DayLog::mergedWith) }

@Dao
interface DayLogDao {

    @Query("SELECT * FROM day_logs ORDER BY date")
    fun observeAll(): Flow<List<DayLog>>

    @Query("SELECT * FROM day_logs ORDER BY date")
    suspend fun all(): List<DayLog>

    @Query("SELECT * FROM day_logs WHERE date = :date")
    suspend fun on(date: LocalDate): DayLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: DayLog)

    @Delete
    suspend fun delete(log: DayLog)
}

class DayLogRepository(private val dao: DayLogDao) {

    // Quick edits to the same day have to be saved in the order they were made.
    private val writeLock = Mutex()

    fun observeAll(): Flow<List<DayLog>> = dao.observeAll()

    /** Saves a day's log, or removes it if everything in it was cleared. */
    suspend fun save(log: DayLog, today: LocalDate = LocalDate.now()) = writeLock.withLock {
        if (log.date > today) throw InvalidPeriodException(DateProblem.FUTURE_LOG)
        if (log.isEmpty) {
            dao.delete(log)
        } else {
            val coversWholePeriod = log.wholePeriod || dao.on(log.date)?.wholePeriod == true
            dao.upsert(log.copy(mood = log.mood?.takeIf { it.isNotBlank() }, wholePeriod = coversWholePeriod))
        }
    }

    /** Adds backed-up days that have nothing logged yet and returns how many were added. */
    suspend fun import(logs: List<DayLog>, today: LocalDate = LocalDate.now()): Int = writeLock.withLock {
        val taken = dao.all().map { it.date }.toSet()
        val new = logs.filter { !it.isEmpty && it.date <= today && it.date !in taken }.mergedByDay()
        new.forEach { dao.upsert(it) }
        new.size
    }
}
