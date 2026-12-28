package com.arnav.periodtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupTest {
    private val start = LocalDate.of(2026, 12, 1)

    @Test fun `export and import give back the same data`() {
        val entries = listOf(CycleEntry(startDate = start.plusDays(28)), CycleEntry(startDate = start, endDate = start.plusDays(4)))
        val logs = listOf(
            DayLog(start.plusDays(12), notes = "quote \" and\nnew line"),
            DayLog(start.plusDays(1), FlowLevel.HEAVY, listOf("Cramps", "Nausea"), "Tired"),
            DayLog(start, symptoms = listOf("Backache"), wholePeriod = true)
        )
        assertEquals(Backup(entries, logs), ExportUtil.fromJson(ExportUtil.toJson(entries, logs)))
    }

    @Test fun `a backup from an older version still works`() {
        val old = """{ "exportedAt": "2026-12-20T10:00:00", "entries": [
            { "startDate": "2026-12-29", "flow": "MEDIUM", "symptoms": [], "notes": "" },
            { "startDate": "2026-12-01", "endDate": "2026-12-05", "flow": "HEAVY", "symptoms": ["Cramps"], "mood": "Low", "notes": "ow" }
        ] }"""
        val backup = ExportUtil.fromJson(old)
        assertEquals(listOf(null, start.plusDays(4)), backup.entries.map { it.endDate })
        assertEquals(listOf(DayLog(start, FlowLevel.HEAVY, listOf("Cramps"), "Low", "ow", wholePeriod = true)), backup.dayLogs)
    }

    @Test fun `other files are refused with a readable message`() {
        listOf("not json", "{}", """{"entries":[{}]}""", """{"entries":[],"dayLogs":[{"date":"x"}]}""").forEach { text ->
            val error = assertThrows(IllegalArgumentException::class.java) { ExportUtil.fromJson(text) }
            assertTrue(error.message, error.message!!.endsWith("."))
        }
    }
}
