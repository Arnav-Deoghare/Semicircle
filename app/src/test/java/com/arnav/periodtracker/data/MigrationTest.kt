package com.arnav.periodtracker.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Opens a database exactly as version 1 of the app left it. Room itself checks the upgraded tables. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val name = "migration-test.db"
    private val start: LocalDate = LocalDate.of(2026, 12, 1)
    private lateinit var old: SQLiteDatabase
    private var upgraded: AppDatabase? = null

    @Before fun createVersion1() {
        context.deleteDatabase(name)
        old = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        old.execSQL("CREATE TABLE IF NOT EXISTS `cycle_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startDate` INTEGER NOT NULL, `endDate` INTEGER, `flow` TEXT NOT NULL, `symptoms` TEXT NOT NULL, `mood` TEXT, `notes` TEXT NOT NULL)")
        old.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        old.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'cb0316d54f5363f815a854d468773395')")
        old.version = 1
    }

    @After fun close() {
        upgraded?.close()
    }

    private fun insert(start: LocalDate, end: LocalDate?, flow: String, symptoms: String, mood: String?, notes: String) =
        old.execSQL(
            "INSERT INTO cycle_entries (startDate, endDate, flow, symptoms, mood, notes) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf(start.toEpochDay(), end?.toEpochDay(), flow, symptoms, mood, notes)
        )

    private fun upgrade(): AppDatabase {
        old.close()
        return Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2).build().also { upgraded = it }
    }

    @Test fun `periods and their details survive the upgrade`() = runBlocking {
        insert(start, start.plusDays(4), "HEAVY", "Cramps|Tender breasts", "Tired", "It's \"bad\" today")
        insert(start.plusDays(28), null, "MEDIUM", "", null, "")

        val db = upgrade()
        val detailed = CycleEntry(1, start, start.plusDays(4), FlowLevel.HEAVY, listOf("Cramps", "Tender breasts"), "Tired", "It's \"bad\" today")
        assertEquals(listOf(CycleEntry(2, start.plusDays(28)), detailed), db.cycleDao().all())
        assertEquals(
            listOf(DayLog(start, FlowLevel.HEAVY, listOf("Cramps", "Tender breasts"), "Tired", "It's \"bad\" today", wholePeriod = true)),
            db.dayLogDao().all()
        )
    }

    @Test fun `two periods saved on the same day keep the details of both`() = runBlocking {
        insert(start, start.plusDays(4), "HEAVY", "Cramps", null, "first")
        insert(start, start.plusDays(4), "MEDIUM", "Cramps|Nausea", "Low", "second")
        val log = upgrade().dayLogDao().all().single()
        assertEquals(listOf("Cramps", "Nausea"), log.symptoms)
        assertEquals("Low", log.mood)
        assertEquals("first\nsecond", log.notes)
    }

    @Test fun `new periods and logs can be saved after the upgrade`() = runBlocking {
        insert(start, null, "MEDIUM", "", null, "")
        val db = upgrade()
        assertEquals(2L, db.cycleDao().upsert(CycleEntry(startDate = start.plusDays(28))))
        db.dayLogDao().upsert(DayLog(start, symptoms = listOf("Acne")))
        assertNull(db.dayLogDao().on(start)?.flow)
        assertEquals(listOf("Acne"), db.dayLogDao().on(start)?.symptoms)
    }
}
