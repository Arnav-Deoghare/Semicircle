package com.arnav.periodtracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arnav.periodtracker.data.CycleEntry
import com.arnav.periodtracker.ui.components.GlassCard
import com.arnav.periodtracker.ui.components.GradientBackground
import com.arnav.periodtracker.ui.components.ScreenHeader
import com.arnav.periodtracker.ui.components.days
import com.arnav.periodtracker.ui.theme.PTheme
import com.arnav.periodtracker.viewmodel.CycleViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val SHORT_DATE = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun StatsScreen(viewModel: CycleViewModel, onBack: () -> Unit) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val colors = PTheme.colors

    GradientBackground {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Cycle history", onBack)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (history.isEmpty()) {
                    GlassCard {
                        Text("Nothing here yet", style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Once the first period is logged on the calendar, cycle and period lengths show up here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkMuted
                        )
                    }
                    return@Column
                }

                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AverageCard(
                        "Cycle length", stats.avgCycleLength, stats.shortestCycleLength, stats.longestCycleLength,
                        "Needs two periods", Modifier.weight(1f).fillMaxHeight()
                    )
                    AverageCard(
                        "Period length", stats.avgPeriodLength, stats.shortestPeriodLength, stats.longestPeriodLength,
                        "Needs one finished period", Modifier.weight(1f).fillMaxHeight()
                    )
                }
                PeriodList(history)
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AverageCard(title: String, average: Int?, shortest: Int?, longest: Int?, empty: String, modifier: Modifier) {
    val colors = PTheme.colors
    GlassCard(modifier.semantics(mergeDescendants = true) { }) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = colors.inkMuted)
        Spacer(Modifier.height(4.dp))
        if (average == null) {
            Text(empty, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
            return@GlassCard
        }
        Row {
            Text("$average", style = MaterialTheme.typography.displaySmall, color = colors.ink, modifier = Modifier.alignByBaseline())
            Spacer(Modifier.width(6.dp))
            Text("days", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted, modifier = Modifier.alignByBaseline())
        }
        Text(
            if (shortest == longest) "Average" else "Average, from $shortest to $longest",
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkMuted
        )
    }
}

/** One row per period, newest first, with a bar as long as the cycle that followed it. */
@Composable
private fun PeriodList(history: List<CycleEntry>) {
    val colors = PTheme.colors
    val sorted = remember(history) { history.sortedByDescending { it.startDate } }
    val today = LocalDate.now()
    val cycleLengths = sorted.mapIndexed { i, entry ->
        val next = sorted.getOrNull(i - 1)?.startDate ?: today.plusDays(1)
        ChronoUnit.DAYS.between(entry.startDate, next).toInt().coerceAtLeast(1)
    }
    val longest = cycleLengths.max()

    GlassCard {
        Text(
            "${sorted.size} ${if (sorted.size == 1) "period" else "periods"} logged",
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink
        )
        sorted.forEachIndexed { i, entry ->
            Spacer(Modifier.height(12.dp))
            if (i > 0) {
                HorizontalDivider(color = colors.hairline)
                Spacer(Modifier.height(12.dp))
            }
            val cycle = cycleLengths[i]
            val period = entry.endDate?.let { ChronoUnit.DAYS.between(entry.startDate, it).toInt() + 1 }
            Column(Modifier.semantics(mergeDescendants = true) { }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val year = if (entry.startDate.year == today.year) "" else ", ${entry.startDate.year}"
                    Text(
                        "${entry.startDate.format(SHORT_DATE)} to ${entry.endDate?.format(SHORT_DATE) ?: "now"}$year",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.ink,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (i == 0) "Day $cycle now" else "$cycle-day cycle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted
                    )
                }
                Spacer(Modifier.height(6.dp))
                // Rose part is the period, the rest is the cycle that followed.
                Box(
                    Modifier
                        .fillMaxWidth(cycle.toFloat() / longest)
                        .height(10.dp)
                        .background(colors.predictedFill, CircleShape)
                ) {
                    if (period != null) {
                        Box(
                            Modifier
                                .fillMaxWidth((period.toFloat() / cycle).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(colors.periodFill, CircleShape)
                        )
                    }
                }
                if (period != null) {
                    Spacer(Modifier.height(4.dp))
                    Text("${days(period)} of period", style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                }
            }
        }
    }
}
