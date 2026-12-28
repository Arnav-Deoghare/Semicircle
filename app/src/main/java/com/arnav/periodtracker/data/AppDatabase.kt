package com.arnav.periodtracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate

@Database(entities = [CycleEntry::class, DayLog::class], version = 2, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cycleDao(): CycleDao
    abstract fun dayLogDao(): DayLogDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bloom.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }

        /**
         * Adds the table for daily logs and copies the details saved on each period into it. The
         * periods themselves, old details included, aren't touched.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `day_logs` (`date` INTEGER NOT NULL, `flow` TEXT, " +
                        "`symptoms` TEXT NOT NULL, `mood` TEXT, `notes` TEXT NOT NULL, " +
                        "`wholePeriod` INTEGER NOT NULL, PRIMARY KEY(`date`))"
                )
                readOldDetails(db).mergedByDay().forEach { log ->
                    val converters = Converters()
                    db.execSQL(
                        "INSERT INTO day_logs (date, flow, symptoms, mood, notes, wholePeriod) VALUES (?, ?, ?, ?, ?, 1)",
                        arrayOf(log.date.toEpochDay(), log.flow?.name, converters.toCsv(log.symptoms), log.mood, log.notes)
                    )
                }
            }
        }

        private fun readOldDetails(db: SupportSQLiteDatabase): List<DayLog> =
            db.query("SELECT startDate, flow, symptoms, mood, notes FROM cycle_entries ORDER BY id").use { rows ->
                generateSequence { if (rows.moveToNext()) rows else null }.mapNotNull {
                    CycleEntry(
                        startDate = LocalDate.ofEpochDay(rows.getLong(0)),
                        flow = Converters().toFlowLevel(rows.getString(1)),
                        symptoms = Converters().fromCsv(rows.getString(2)),
                        mood = rows.getString(3),
                        notes = rows.getString(4)
                    ).oldDetails()
                }.toList()
            }
    }
}
