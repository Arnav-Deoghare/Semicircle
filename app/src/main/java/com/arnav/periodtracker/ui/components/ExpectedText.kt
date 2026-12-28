package com.arnav.periodtracker.ui.components

import com.arnav.periodtracker.data.ExpectedPeriod
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val SHORT_DATE = DateTimeFormatter.ofPattern("MMM d")

/** True when past cycles vary enough that one exact date would promise too much. */
val ExpectedPeriod.isRange: Boolean get() = earliestStart != latestStart

/** When this period should start: "Jan 13", or "Jan 11 to 15" when cycles vary. */
fun ExpectedPeriod.startText(): String = when {
    !isRange -> start.format(SHORT_DATE)
    earliestStart.month == latestStart.month -> "${earliestStart.format(SHORT_DATE)} to ${latestStart.dayOfMonth}"
    else -> "${earliestStart.format(SHORT_DATE)} to ${latestStart.format(SHORT_DATE)}"
}

fun ExpectedPeriod.days(): List<LocalDate> = generateSequence(start) { it.plusDays(1) }.takeWhile { it <= end }.toList()
