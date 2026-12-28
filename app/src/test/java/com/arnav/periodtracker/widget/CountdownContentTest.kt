package com.arnav.periodtracker.widget

import com.arnav.periodtracker.data.CycleEntry
import com.arnav.periodtracker.data.SemicircleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.After
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class CountdownContentTest {

    private val start = LocalDate.of(2026, 12, 1)
    private val ended = listOf(CycleEntry(id = 1, startDate = start, endDate = start.plusDays(4)))
    private val savedLocale = Locale.getDefault()

    @Before fun useEnglishDates() = Locale.setDefault(Locale.US)
    @After fun restoreLocale() = Locale.setDefault(savedLocale)

    // With the default 28-day cycle, the next one is expected on Dec 29.
    private fun on(date: LocalDate, history: List<CycleEntry> = ended) =
        CountdownContent.of(history, SemicircleSettings(), date)

    private fun assertText(headline: String, below: String, content: CountdownContent) =
        assertEquals(headline to below, content.headline to content.below)

    @Test fun `counts down to the expected date`() {
        assertText("12 days", "until Dec 29", on(LocalDate.of(2026, 12, 17)))
        assertText("1 day", "until Dec 29", on(LocalDate.of(2026, 12, 28)))
    }

    @Test fun `says today on the expected date`() = assertText("Today", "Dec 29", on(LocalDate.of(2026, 12, 29)))

    @Test fun `counts up once the date has passed, with the arc full`() {
        val content = on(LocalDate.of(2026, 12, 31))
        assertText("2 days", "since Dec 29", content)
        assertEquals(1f, content.progress)
    }

    @Test fun `shows the day while one is going on`() {
        val ongoing = listOf(CycleEntry(id = 1, startDate = start))
        assertText("Day 1", "next Dec 29", on(start, ongoing))
        assertText("Day 3", "next Dec 29", on(start.plusDays(2), ongoing))
    }

    @Test fun `goes back to counting down when an unfinished one is too old`() =
        assertText("8 days", "until Dec 29", on(start.plusDays(20), listOf(CycleEntry(id = 1, startDate = start))))

    @Test fun `is less exact when cycles vary`() {
        // 25, 28 and 31 days apart, so about 28 with 3 days either side: Dec 29, from Dec 26 to Jan 1.
        val varied = listOf(84L, 59L, 31L, 0L).mapIndexed { i, daysBefore ->
            CycleEntry(id = i + 1L, startDate = start.minusDays(daysBefore), endDate = start.minusDays(daysBefore - 4))
        }
        assertText("Day 2", "next around Dec 29", on(start.plusDays(1), varied))
        assertText("4 days", "around Dec 29", on(LocalDate.of(2026, 12, 25), varied))
        assertText("Any day", "around Dec 29", on(LocalDate.of(2026, 12, 29), varied))
        assertText("Any day", "around Dec 29", on(LocalDate.of(2027, 1, 1), varied))
        assertText("1 day", "since Jan 1", on(LocalDate.of(2027, 1, 2), varied))
    }

    @Test fun `asks to be opened when nothing is logged`() {
        val content = on(start, emptyList())
        assertText("Semicircle", "Tap to open", content)
        assertNull(content.progress)
    }

    @Test fun `never says what it is counting`() {
        val revealing = Regex("period|late|cycle|menstr|follic|ovul|luteal|fertile", RegexOption.IGNORE_CASE)
        (0L..60L).forEach { day ->
            val text = on(start.plusDays(day)).let { "${it.headline} ${it.below}" }
            assertFalse(text, revealing.containsMatchIn(text))
        }
    }
}
