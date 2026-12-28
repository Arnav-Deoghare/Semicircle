package com.arnav.periodtracker.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CycleDao {

    @Query("SELECT * FROM cycle_entries ORDER BY startDate DESC")
    fun observeAll(): Flow<List<CycleEntry>>

    @Query("SELECT * FROM cycle_entries ORDER BY startDate DESC")
    suspend fun all(): List<CycleEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CycleEntry): Long

    @Delete
    suspend fun delete(entry: CycleEntry)
}
