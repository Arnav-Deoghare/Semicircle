package com.arnav.periodtracker.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arnav.periodtracker.data.COMMON_SYMPTOMS
import com.arnav.periodtracker.data.CycleEntry
import com.arnav.periodtracker.data.CyclePrediction
import com.arnav.periodtracker.data.DayLog
import com.arnav.periodtracker.data.FlowLevel
import com.arnav.periodtracker.data.PeriodRules
import com.arnav.periodtracker.data.lastCoveredDay
import com.arnav.periodtracker.ui.theme.PTheme
import com.arnav.periodtracker.viewmodel.CycleViewModel
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val MOODS = listOf("Calm", "Happy", "Tired", "Irritable", "Low", "Anxious")
private val SHORT_DATE = DateTimeFormatter.ofPattern("MMM d")

private enum class PanelSection { NONE, DETAILS, DATES }

/**
 * The small panel under the calendar for the day that was tapped: what that day is, the one or
 * two things that can be done with it, and (tucked away until asked for) its details and dates.
 *
 * Countdowns only ever show for today. Which buttons appear comes from [PeriodRules], the same
 * rules that check a date before it is saved.
 */
@Composable
fun DateDetailPanel(
    viewModel: CycleViewModel,
    date: LocalDate,
    predictedDays: Set<LocalDate>,
    onDismiss: () -> Unit,
    onShowUndo: (message: String, onUndo: () -> Unit) -> Unit
) {
    val colors = PTheme.colors
    val history by viewModel.history.collectAsStateWithLifecycle()
    val prediction by viewModel.prediction.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val unfinished by viewModel.unfinishedEntry.collectAsStateWithLifecycle()

    val maxDays = settings.maxPeriodAllowableDays
    val dayLogs by viewModel.dayLogs.collectAsStateWithLifecycle()
    val log = dayLogs[date]
    val info = remember(history, date, maxDays) { PeriodRules.dayInfo(history, date, maxDays) }
    val entry = info.entry

    var section by remember(date) { mutableStateOf(PanelSection.NONE) }
    val canLogDetails = date <= LocalDate.now()
    var error by remember(date, history) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(colors.sheet)
            .navigationBarsPadding()
            .imePadding()
            .animateContentSize()
            .heightIn(max = if (section == PanelSection.NONE) 280.dp else 440.dp)
            .verticalScroll(rememberScrollState())
            .padding(start = 22.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (date == LocalDate.now()) "Today, ${date.format(SHORT_DATE)}"
                    else date.format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink
                )
                Text(
                    statusFor(date, entry, prediction, date in predictedDays, maxDays),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = colors.inkMuted)
            }
        }

        Column(Modifier.padding(end = 10.dp)) {
            if (info.endableEntry != null || info.canStart) {
                Spacer(Modifier.height(12.dp))
                val end: (() -> Unit)? = info.endableEntry?.let {
                    {
                        viewModel.endPeriod(date, onError = { error = it }) { before ->
                            onShowUndo("Period ended ${date.format(SHORT_DATE)}") { viewModel.undoEndPeriod(before) }
                        }
                    }
                }
                val start: (() -> Unit)? = if (info.canStart) {
                    {
                        viewModel.startPeriod(date, onError = { error = it }) { started ->
                            onShowUndo("Period started ${date.format(SHORT_DATE)}") { viewModel.undoStartPeriod(started) }
                        }
                    }
                } else null

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Both only apply after a forgotten end, when a new start is the likelier wish.
                    if (start != null) PrimaryButton("Start Period", start, Modifier.weight(1f))
                    if (end != null) {
                        if (start == null) PrimaryButton("End Period", end, Modifier.weight(1f))
                        else SoftButton("End Period", end, Modifier.weight(1f))
                    }
                }
                unfinished?.takeIf { info.canStart && date > it.startDate }?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The period from ${it.startDate.format(SHORT_DATE)} was never ended. Starting a new one ends it at its usual length.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted
                    )
                }
            }

            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
            }

            if (log != null && section != PanelSection.DETAILS) {
                Spacer(Modifier.height(8.dp))
                Text(log.summary(), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                if (log.wholePeriod) WholePeriodNote()
            }

            if (canLogDetails) {
                Spacer(Modifier.height(4.dp))
                Row(Modifier.offset(x = (-10).dp)) { // lines the link text up with the date above
                    val detailsLabel = when {
                        section == PanelSection.DETAILS -> "Hide details"
                        log != null -> "Edit details"
                        else -> "Add details"
                    }
                    LinkButton(detailsLabel, onClick = {
                        section = if (section == PanelSection.DETAILS) PanelSection.NONE else PanelSection.DETAILS
                    })
                    if (entry != null) {
                        LinkButton(if (section == PanelSection.DATES) "Hide dates" else "Edit dates", onClick = {
                            section = if (section == PanelSection.DATES) PanelSection.NONE else PanelSection.DATES
                        })
                    }
                }
                when (section) {
                    PanelSection.NONE -> Unit
                    PanelSection.DETAILS -> key(date) {
                        DetailsEditor(log ?: DayLog(date), isPeriodDay = entry != null) { updated ->
                            viewModel.saveDayLog(updated) { error = it }
                        }
                    }
                    PanelSection.DATES -> if (entry != null) DatesEditor(
                        entry = entry,
                        history = history,
                        maxDays = maxDays,
                        onSave = { updated -> viewModel.saveDates(updated) { error = it } },
                        onDelete = {
                            viewModel.deleteEntry(entry)
                            onShowUndo("Period deleted") { viewModel.undoDelete(entry) }
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

private fun FlowLevel.label() = name.lowercase().replaceFirstChar { it.uppercase() }

/** What was logged that day, in one line: "Medium flow, cramps, tired". */
private fun DayLog.summary(): String {
    val parts = listOfNotNull(flow?.let { if (it == FlowLevel.SPOTTING) "Spotting" else "${it.label()} flow" }) +
        symptoms + listOfNotNull(mood?.takeIf { it.isNotBlank() })
    val line = parts.mapIndexed { i, part -> if (i == 0) part else part.replaceFirstChar { it.lowercase() } }.joinToString(", ")
    return listOf(line, notes).filter { it.isNotBlank() }.joinToString("\n")
}

/** Older versions kept one set of details per period, so the exact day isn't known. */
@Composable
private fun WholePeriodNote() {
    Text("Saved for the whole period", style = MaterialTheme.typography.bodySmall, color = PTheme.colors.inkMuted)
}

/** The line under the date. Today gets a live countdown; any other day just says what it is. */
private fun statusFor(
    date: LocalDate,
    entry: CycleEntry?,
    prediction: CyclePrediction,
    isPredicted: Boolean,
    maxDays: Int
): String {
    val today = LocalDate.now()
    if (entry != null) {
        val day = ChronoUnit.DAYS.between(entry.startDate, date).toInt() + 1
        val isLastDay = entry.endDate == date
        if (date != today) {
            return when {
                day == 1 && isLastDay -> "Started and ended this day"
                day == 1 -> "Period started"
                isLastDay -> "Period ended, day $day"
                else -> "Day $day of the period"
            }
        }
        if (isLastDay) return if (day == 1) "Started and ended today" else "Ended today, day $day"
        if (day == 1) return "Started today"
        val daysLeft = prediction.avgPeriodLengthUsed - day
        return when {
            daysLeft > 0 -> "Day $day, about ${days(daysLeft)} until end"
            daysLeft == 0 -> "Day $day, likely the last"
            else -> "Day $day, longer than usual"
        }
    }
    if (date > today) {
        val couldStart = prediction.upcoming.find { date in it.earliestStart..it.latestStart }
        return when {
            couldStart != null && couldStart.isRange && date != couldStart.start ->
                "Could start here, most likely ${couldStart.start.format(SHORT_DATE)}"
            isPredicted -> "Period expected"
            else -> "Upcoming"
        }
    }
    if (date < today || prediction.lastStart == null) return "No period logged"
    return when {
        prediction.daysLate > 0 -> "Period is ${days(prediction.daysLate)} late"
        prediction.daysUntilNextPeriod <= 0 && prediction.upcoming.first().isRange -> "Could start any day now"
        prediction.daysUntilNextPeriod == 0 -> "Period due today"
        else -> "${days(prediction.daysUntilNextPeriod)} until start"
    }
}

internal fun days(count: Int) = if (count == 1) "1 day" else "$count days"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsEditor(log: DayLog, isPeriodDay: Boolean, onSave: (DayLog) -> Unit) {
    var flow by remember { mutableStateOf(log.flow) }
    var mood by remember { mutableStateOf(log.mood ?: "") }
    var notes by remember { mutableStateOf(log.notes) }
    var symptoms by remember { mutableStateOf(log.symptoms.toSet()) }

    AutoSave(listOf(flow, mood, notes, symptoms)) {
        onSave(log.copy(flow = flow, mood = mood.trim().ifBlank { null }, notes = notes.trim(), symptoms = symptoms.toList()))
    }

    if (log.wholePeriod) WholePeriodNote()
    else Text("Saved as you go.", style = MaterialTheme.typography.bodySmall, color = PTheme.colors.inkMuted)

    // Outside a period the only flow to note is spotting.
    val flowChoices =
        if (isPeriodDay || (log.flow != null && log.flow != FlowLevel.SPOTTING)) {
            listOf(FlowLevel.SPOTTING, FlowLevel.LIGHT, FlowLevel.MEDIUM, FlowLevel.HEAVY)
        } else {
            listOf(FlowLevel.SPOTTING)
        }
    EditorLabel("Flow")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        flowChoices.forEach { level ->
            ChoiceChip(level.label(), selected = flow == level, onClick = { flow = if (flow == level) null else level })
        }
    }

    EditorLabel("Symptoms")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        COMMON_SYMPTOMS.forEach { symptom ->
            ChoiceChip(symptom, selected = symptom in symptoms, onClick = {
                symptoms = if (symptom in symptoms) symptoms - symptom else symptoms + symptom
            })
        }
    }

    EditorLabel("Mood")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MOODS.forEach { option ->
            ChoiceChip(option, selected = mood == option, onClick = { mood = if (mood == option) "" else option })
        }
    }
    OutlinedTextField(
        value = mood,
        onValueChange = { mood = it },
        placeholder = { Text("Or in your own words") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    )

    EditorLabel("Notes")
    OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        placeholder = { Text("Anything worth remembering") },
        minLines = 2,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Saves shortly after [values] stop changing, and straight away when the editor closes, so
 * nothing is lost by tapping another day.
 */
@Composable
private fun AutoSave(values: List<Any?>, save: () -> Unit) {
    val currentSave by rememberUpdatedState(save)
    val currentValues by rememberUpdatedState(values)
    var saved by remember { mutableStateOf(values) }

    fun saveIfChanged() {
        if (saved == currentValues) return
        saved = currentValues
        currentSave()
    }
    LaunchedEffect(values) {
        delay(400)
        saveIfChanged()
    }
    DisposableEffect(Unit) { onDispose { saveIfChanged() } }
}

@Composable
private fun EditorLabel(text: String) {
    Spacer(Modifier.height(14.dp))
    Text(text, style = MaterialTheme.typography.titleSmall, color = PTheme.colors.ink)
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun DatesEditor(
    entry: CycleEntry,
    history: List<CycleEntry>,
    maxDays: Int,
    onSave: (CycleEntry) -> Unit,
    onDelete: () -> Unit
) {
    var editingStart by remember(entry.id) { mutableStateOf(false) }
    var editingEnd by remember(entry.id) { mutableStateOf(false) }
    var confirmingDelete by remember(entry.id) { mutableStateOf(false) }
    val today = LocalDate.now()

    fun allowed(candidate: CycleEntry) = PeriodRules.checkDates(history, candidate, maxDays) == null

    // Only the newest period can still be going on, and only while it's recent enough.
    val canReopen = entry.endDate != null &&
        history.none { it.startDate > entry.startDate } &&
        entry.copy(endDate = null).lastCoveredDay(today, maxDays) == today

    DateRow("Started", entry.startDate.format(SHORT_DATE)) {
        LinkButton("Change", onClick = { editingStart = true })
    }
    DateRow("Ended", entry.endDate?.format(SHORT_DATE) ?: "Still going") {
        if (canReopen) {
            LinkButton("Still going", onClick = { onSave(entry.copy(endDate = null)) })
        }
        LinkButton(if (entry.endDate == null) "Set" else "Change", onClick = { editingEnd = true })
    }
    LinkButton("Delete this period", onClick = { confirmingDelete = true }, Modifier.offset(x = (-10).dp), color = PTheme.colors.danger)

    if (editingStart) {
        PeriodDatePicker(
            title = "When did it start?",
            initialDate = entry.startDate,
            isAllowed = { it <= today && allowed(entry.copy(startDate = it)) },
            onDismiss = { editingStart = false },
            onConfirm = { onSave(entry.copy(startDate = it)); editingStart = false }
        )
    }
    if (editingEnd) {
        EndDatePicker(entry, history, maxDays, onDismiss = { editingEnd = false }) {
            onSave(entry.copy(endDate = it))
            editingEnd = false
        }
    }
    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Delete this period?") },
            text = { Text("The period that started ${entry.startDate.format(SHORT_DATE)} and its details will be removed.") },
            confirmButton = {
                TextButton(onClick = { confirmingDelete = false; onDelete() }) {
                    Text("Delete", color = PTheme.colors.danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text("Keep it") } }
        )
    }
}

/** Also opened straight from the "never ended" card on Home. */
@Composable
fun EndDatePicker(
    entry: CycleEntry,
    history: List<CycleEntry>,
    maxDays: Int,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val today = LocalDate.now()
    PeriodDatePicker(
        title = "When did it end?",
        initialDate = entry.endDate ?: entry.lastCoveredDay(today, maxDays),
        isAllowed = { it <= today && PeriodRules.checkDates(history, entry.copy(endDate = it), maxDays) == null },
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}

@Composable
private fun DateRow(label: String, value: String, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = PTheme.colors.inkMuted,
            modifier = Modifier.width(64.dp)
        )
        Text(value, style = MaterialTheme.typography.titleMedium, color = PTheme.colors.ink, modifier = Modifier.weight(1f))
        actions()
    }
}
