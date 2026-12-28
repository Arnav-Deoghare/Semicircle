package com.arnav.periodtracker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arnav.periodtracker.data.CycleEntry
import com.arnav.periodtracker.data.CyclePhase
import com.arnav.periodtracker.data.CyclePrediction
import com.arnav.periodtracker.ui.components.*
import com.arnav.periodtracker.ui.theme.PTheme
import com.arnav.periodtracker.updates.UpdateChecker
import com.arnav.periodtracker.updates.UpdateState
import com.arnav.periodtracker.viewmodel.CycleViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val SHORT_DATE = DateTimeFormatter.ofPattern("MMM d")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: CycleViewModel,
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val prediction by viewModel.prediction.collectAsStateWithLifecycle()
    val isOnPeriod by viewModel.isOnPeriodToday.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val periodDays by viewModel.periodDays.collectAsStateWithLifecycle()
    val dayLogs by viewModel.dayLogs.collectAsStateWithLifecycle()
    val unfinished by viewModel.unfinishedEntry.collectAsStateWithLifecycle()
    val updatePrompt by UpdateChecker.homePrompt.collectAsStateWithLifecycle()

    // Runs at most once per launch however often Home is reopened; UpdateChecker keeps count.
    LaunchedEffect(Unit) { UpdateChecker.checkOnLaunch(context) }

    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    // The panel only appears after a tap - nothing shows by default.
    var selectedDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var endingUnfinished by remember { mutableStateOf<CycleEntry?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    BackHandler(enabled = selectedDate != null) { selectedDate = null }

    // The panel takes space from the calendar, so scroll the calendar back into what's left.
    val calendarPosition = remember { BringIntoViewRequester() }
    LaunchedEffect(selectedDate != null) { if (selectedDate != null) calendarPosition.bringIntoView() }

    val predictedDays = remember(prediction, periodDays) { predictedDays(prediction, periodDays) }

    GradientBackground(if (isOnPeriod) GradientVariant.PERIOD else GradientVariant.REGULAR) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TopBar(settings.herName, onOpenSettings, onOpenStats)

                    updatePrompt?.let { if (it !is UpdateState.Available) UpdateCard(it) }

                    CycleHero(isOnPeriod, prediction, history)

                    unfinished?.let { entry ->
                        UnfinishedPeriodCard(entry, onSetEnd = { endingUnfinished = entry })
                    }
                    if (prediction.isLatestCycleIrregular) IrregularCycleCard(prediction)

                    GlassCard(
                        modifier = Modifier.bringIntoViewRequester(calendarPosition),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 16.dp)
                    ) {
                        CycleCalendarGrid(
                            month = month,
                            onMonthChange = { month = it },
                            periodDays = periodDays,
                            predictedDays = predictedDays,
                            loggedDays = dayLogs.keys,
                            selectedDate = selectedDate,
                            onDayClick = { selectedDate = if (selectedDate == it) null else it }
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    if (selectedDate == null) Spacer(Modifier.navigationBarsPadding())
                }

                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(if (selectedDate == null) Modifier.navigationBarsPadding() else Modifier)
                        .padding(8.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(18.dp),
                        containerColor = PTheme.colors.ink,
                        contentColor = PTheme.colors.sheet,
                        actionColor = if (PTheme.colors.isDark) PTheme.colors.periodFill else PTheme.colors.predictedFill
                    )
                }
            }

            selectedDate?.let { date ->
                DateDetailPanel(
                    viewModel = viewModel,
                    date = date,
                    predictedDays = predictedDays,
                    onDismiss = { selectedDate = null },
                    onShowUndo = { message, onUndo ->
                        scope.launch {
                            // Only the newest action can be undone, so don't queue behind an older one.
                            snackbar.currentSnackbarData?.dismiss()
                            val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
                            if (result == SnackbarResult.ActionPerformed) onUndo()
                        }
                    }
                )
            }
        }
    }

    endingUnfinished?.let { entry ->
        EndDatePicker(entry, history, settings.maxPeriodAllowableDays, onDismiss = { endingUnfinished = null }) { end ->
            viewModel.saveDates(entry.copy(endDate = end)) { problem -> scope.launch { snackbar.showSnackbar(problem) } }
            endingUnfinished = null
        }
    }

    (updatePrompt as? UpdateState.Available)?.let { UpdateDialog(it) }
}

/** Every day the next few periods are expected to cover. Once one is late, only the day it was due is kept. */
private fun predictedDays(prediction: CyclePrediction, periodDays: Set<LocalDate>): Set<LocalDate> {
    if (prediction.lastStart == null) return emptySet() // nothing logged, so nothing to go on
    return prediction.upcoming.flatMapIndexed { i, period ->
        if (i == 0 && prediction.daysLate > 0) listOf(period.start) else period.days()
    }.toSet() - periodDays
}

@Composable
private fun TopBar(name: String, onOpenSettings: () -> Unit, onOpenStats: () -> Unit) {
    val colors = PTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (name.isBlank()) "Semicircle" else "Hi, $name", style = MaterialTheme.typography.headlineSmall, color = colors.ink)
            Text(
                LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d")),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted
            )
        }
        IconButton(onClick = onOpenStats) {
            Icon(Icons.Filled.BarChart, contentDescription = "Cycle history", tint = colors.ink)
        }
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = colors.ink)
        }
    }
}

/** Where she is in her cycle right now. Always about today, whatever day is tapped below. */
@Composable
private fun CycleHero(isOnPeriod: Boolean, prediction: CyclePrediction, history: List<CycleEntry>) {
    val colors = PTheme.colors
    val dayOfCycle = prediction.currentDayOfCycle
    val cycleLength = prediction.avgCycleLengthUsed

    if (dayOfCycle == null) {
        CycleArc(segments = emptyList(), progress = null, glow = colors.menstrual) {
            HeroText(
                top = { PhaseLabel(Icons.Filled.WaterDrop, "Ready when you are", colors.rose) },
                headline = "Hello",
                below = "Tap the day your last period started"
            )
        }
        return
    }

    val next = prediction.upcoming.first()
    val isLate = prediction.daysLate > 0
    val phase = if (isOnPeriod) CyclePhase.MENSTRUAL else prediction.currentPhase
    val accent = phase?.let { colors.forPhase(it) } ?: colors.menstrual

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CycleArc(
            segments = remember(prediction) { phaseSegments(prediction) },
            progress = if (isLate) 1f else ((dayOfCycle - 0.5f) / cycleLength).coerceIn(0f, 1f),
            glow = accent
        ) {
            val days = prediction.daysUntilNextPeriod
            when {
                isOnPeriod -> {
                    val start = history.firstOrNull { it.startDate <= LocalDate.now() }?.startDate ?: LocalDate.now()
                    HeroText(
                        top = { PhaseLabel(phase ?: CyclePhase.MENSTRUAL) },
                        headline = "Day ${ChronoUnit.DAYS.between(start, LocalDate.now()) + 1}",
                        below = "of your period"
                    )
                }
                isLate -> HeroText(
                    top = { PhaseLabel(Icons.Filled.Schedule, "Period is late", colors.rose) },
                    headline = days(prediction.daysLate),
                    below = "past the expected date"
                )
                days <= 0 && next.isRange -> HeroText(
                    top = { phase?.let { PhaseLabel(it) } },
                    headline = "Any day",
                    below = "your period could start now"
                )
                days <= 0 -> HeroText(
                    top = { phase?.let { PhaseLabel(it) } },
                    headline = "Today",
                    below = "Your period is due"
                )
                else -> HeroText(
                    top = { phase?.let { PhaseLabel(it) } },
                    headline = days(days),
                    below = if (next.isRange) "until your next period, roughly" else "until your next period"
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                isLate -> "Was expected ${next.startText()}. Being a few days off is common."
                isOnPeriod -> "Next one expected ${next.startText()}"
                else -> "Cycle day $dayOfCycle of about $cycleLength, next expected ${next.startText()}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun HeroText(top: @Composable () -> Unit, headline: String, below: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(start = 36.dp, end = 36.dp, bottom = 20.dp).semantics(mergeDescendants = true) { }
    ) {
        top()
        Text(headline, style = MaterialTheme.typography.displayMedium, color = PTheme.colors.ink)
        Text(below, style = MaterialTheme.typography.bodyMedium, color = PTheme.colors.inkMuted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PhaseLabel(phase: CyclePhase) {
    val icon = when (phase) {
        CyclePhase.MENSTRUAL -> Icons.Filled.WaterDrop
        CyclePhase.FOLLICULAR -> Icons.Filled.Spa
        CyclePhase.OVULATION -> Icons.Filled.WbSunny
        CyclePhase.LUTEAL -> Icons.Filled.NightsStay
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PhaseLabel(icon, phase.label, PTheme.colors.forPhase(phase))
        Text(phase.blurb, style = MaterialTheme.typography.bodySmall, color = PTheme.colors.inkMuted)
    }
}

@Composable
private fun PhaseLabel(icon: ImageVector, text: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = PTheme.colors.ink)
    }
}

/** Shown when a period was started and then forgotten, so it never blocks logging the next one. */
@Composable
private fun UnfinishedPeriodCard(entry: CycleEntry, onSetEnd: () -> Unit) {
    GlassCard {
        Text("When did the last period end?", style = MaterialTheme.typography.titleMedium, color = PTheme.colors.ink)
        Spacer(Modifier.height(2.dp))
        Text(
            "The one from ${entry.startDate.format(SHORT_DATE)} is still open. Adding its end keeps predictions right.",
            style = MaterialTheme.typography.bodyMedium,
            color = PTheme.colors.inkMuted
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Pick the end date", onSetEnd, Modifier.fillMaxWidth())
    }
}

@Composable
private fun IrregularCycleCard(prediction: CyclePrediction) {
    GlassCard {
        Text("The last cycle was a little different", style = MaterialTheme.typography.titleMedium, color = PTheme.colors.ink)
        Spacer(Modifier.height(2.dp))
        Text(
            "It was ${prediction.latestCycleLength} days, further from the usual than most. " +
                "Cycles vary, so once isn't a worry, but mention it to a doctor if it keeps happening.",
            style = MaterialTheme.typography.bodyMedium,
            color = PTheme.colors.inkMuted
        )
    }
}
