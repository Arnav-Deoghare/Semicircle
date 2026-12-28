package com.arnav.periodtracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arnav.periodtracker.ui.theme.PTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val CELL_HEIGHT = 44.dp
private val DAY_SIZE = 38.dp

/**
 * Month calendar. Logged period days join up into one rounded band, expected days are blue with
 * a dashed outline so a guess never looks like something she logged, today has a dot under the
 * number, the tapped day has a ring, and a small amber dot at the corner means details were logged.
 *
 * No fertile-window rendering here by design - fertility isn't shown in this app's UI.
 *
 * Deliberately built from plain Row/Column rather than LazyVerticalGrid: a lazy grid measured
 * inside the home screen's vertically-scrolling Column throws at runtime ("infinite height
 * constraints").
 */
@Composable
fun CycleCalendarGrid(
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    periodDays: Set<LocalDate>,
    predictedDays: Set<LocalDate>,
    loggedDays: Set<LocalDate>,
    selectedDate: LocalDate?,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentMonth by rememberUpdatedState(month)
    val changeMonth by rememberUpdatedState(onMonthChange)

    Column(
        modifier = modifier.pointerInput(Unit) {
            var dragged = 0f
            detectHorizontalDragGestures(
                onDragStart = { dragged = 0f },
                onDragEnd = {
                    val threshold = 56.dp.toPx()
                    if (dragged > threshold) changeMonth(currentMonth.minusMonths(1))
                    if (dragged < -threshold) changeMonth(currentMonth.plusMonths(1))
                }
            ) { _, amount -> dragged += amount }
        }
    ) {
        MonthHeader(month, onMonthChange)
        Spacer(Modifier.height(6.dp))
        WeekdayHeaderRow()
        Spacer(Modifier.height(2.dp))

        val leadingBlanks = month.atDay(1).dayOfWeek.value - 1 // Monday first
        val cells: List<LocalDate?> =
            List(leadingBlanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }

        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val date = week.getOrNull(column)
                    if (date == null) {
                        Spacer(Modifier.weight(1f).height(CELL_HEIGHT))
                    } else {
                        // The band stops at the edges of the week and of the month.
                        val joinsLeft = week.getOrNull(column - 1).let { it != null && it in periodDays }
                        val joinsRight = week.getOrNull(column + 1).let { it != null && it in periodDays }
                        DayCell(
                            date = date,
                            isPeriod = date in periodDays,
                            joinsLeft = joinsLeft,
                            joinsRight = joinsRight,
                            isPredicted = date in predictedDays,
                            hasDetails = date in loggedDays,
                            isSelected = date == selectedDate,
                            onClick = { onDayClick(date) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        CalendarLegend(showDetails = loggedDays.isNotEmpty())
    }
}

@Composable
private fun MonthHeader(month: YearMonth, onMonthChange: (YearMonth) -> Unit) {
    val colors = PTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            modifier = Modifier.padding(start = 8.dp).weight(1f)
        )
        if (month != YearMonth.now()) {
            LinkButton("Today", onClick = { onMonthChange(YearMonth.now()) })
        }
        IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month", tint = colors.inkMuted)
        }
        IconButton(onClick = { onMonthChange(month.plusMonths(1)) }) {
            Icon(Icons.Filled.ChevronRight, contentDescription = "Next month", tint = colors.inkMuted)
        }
    }
}

@Composable
private fun WeekdayHeaderRow() {
    // The screen reader already hears the weekday on each day, so these letters stay silent.
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = PTheme.colors.inkMuted)
            }
        }
    }
}

@Composable
private fun CalendarLegend(showDetails: Boolean) {
    val colors = PTheme.colors
    Row(
        modifier = Modifier.padding(start = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        LegendItem("Period") { Modifier.background(colors.periodFill, CircleShape) }
        LegendItem("Expected") { Modifier.expectedDay(colors.predictedFill, colors.predictedOutline) }
        if (showDetails) LegendItem("Details") { Modifier.padding(2.dp).background(colors.ovulatory, CircleShape) }
    }
}

@Composable
private fun LegendItem(label: String, swatch: () -> Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).then(swatch()))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = PTheme.colors.inkMuted)
    }
}

private fun Modifier.expectedDay(fill: Color, outline: Color) = drawBehind {
    val width = 1.3.dp.toPx()
    drawCircle(fill)
    drawCircle(
        outline,
        radius = size.minDimension / 2 - width / 2,
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.6.dp.toPx())))
    )
}

@Composable
private fun DayCell(
    date: LocalDate,
    isPeriod: Boolean,
    joinsLeft: Boolean,
    joinsRight: Boolean,
    isPredicted: Boolean,
    hasDetails: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PTheme.colors
    val isToday = date == LocalDate.now()
    val textColor = if (isPeriod) colors.onPeriodFill else colors.ink
    val description = buildString {
        append(date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d")))
        if (isToday) append(", today")
        if (isPeriod) append(", period day") else if (isPredicted) append(", period expected")
        if (hasDetails) append(", has details")
    }

    Box(
        modifier = modifier
            .height(CELL_HEIGHT)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isPeriod) {
            Row(Modifier.fillMaxWidth().height(DAY_SIZE)) {
                Box(Modifier.weight(1f).fillMaxHeight().background(if (joinsLeft) colors.periodFill else Color.Transparent))
                Box(Modifier.weight(1f).fillMaxHeight().background(if (joinsRight) colors.periodFill else Color.Transparent))
            }
        }
        Box(
            modifier = Modifier
                .size(DAY_SIZE)
                .then(
                    when {
                        isPeriod -> Modifier.background(colors.periodFill, CircleShape)
                        isPredicted -> Modifier.expectedDay(colors.predictedFill, colors.predictedOutline)
                        else -> Modifier
                    }
                )
                .then(if (isSelected) Modifier.border(2.dp, if (isPeriod) colors.onPeriodFill else colors.ink, CircleShape) else Modifier)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                date.dayOfMonth.toString(),
                color = textColor,
                fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.clearAndSetSemantics { }
            )
            if (isToday) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp)
                        .size(5.dp)
                        .background(if (isPeriod) colors.onPeriodFill else colors.rose, CircleShape)
                )
            }
        }
        if (hasDetails) {
            Box(
                Modifier
                    .size(DAY_SIZE)
                    .wrapContentSize(Alignment.TopEnd)
                    .size(10.dp)
                    .background(colors.sheet, CircleShape)
                    .padding(1.5.dp)
                    .background(colors.ovulatory, CircleShape)
            )
        }
    }
}
