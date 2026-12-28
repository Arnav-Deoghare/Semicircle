package com.arnav.periodtracker.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arnav.periodtracker.data.CycleEntry
import com.arnav.periodtracker.data.DarkModePreference
import com.arnav.periodtracker.data.ExportUtil
import com.arnav.periodtracker.ui.components.*
import com.arnav.periodtracker.ui.theme.PTheme
import com.arnav.periodtracker.updates.UpdateChecker
import com.arnav.periodtracker.updates.UpdateState
import com.arnav.periodtracker.viewmodel.CycleViewModel

@Composable
fun SettingsScreen(viewModel: CycleViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val prediction by viewModel.prediction.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val updateState by UpdateChecker.state.collectAsStateWithLifecycle()
    val name = settings.herName

    GradientBackground {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Settings", onBack)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
            ) {
                Section("Cycle") {
                    SettingRow(
                        "Cycle length",
                        info = "Days from one period's start to the next. Only used until two periods are logged, then Semicircle works it out."
                    ) {
                        Stepper(settings.avgCycleLength, 21..40, ::days) { v ->
                            viewModel.updateSettings { it.copy(avgCycleLength = v) }
                        }
                    }
                    RowDivider()
                    SettingRow(
                        "Period length",
                        info = if (prediction.periodLengthIsLearned)
                            "Not used right now. Semicircle is using the logged average of ${days(prediction.avgPeriodLengthUsed)} instead."
                        else
                            "Used until one period has both a start and an end logged. After that Semicircle uses the real average."
                    ) {
                        Stepper(settings.defaultPeriodLength, 2..10, ::days) { v ->
                            viewModel.updateSettings { it.copy(defaultPeriodLength = v) }
                        }
                    }
                    RowDivider()
                    SettingRow(
                        "Longest period",
                        info = "If a period is still open after this many days, Semicircle assumes the end was forgotten and asks for it."
                    ) {
                        Stepper(settings.maxPeriodAllowableDays, 3..21, ::days) { v ->
                            viewModel.updateSettings { it.copy(maxPeriodAllowableDays = v) }
                        }
                    }
                }

                Section("Reminders") {
                    SettingRow(
                        "Reminders",
                        info = "A heads-up before $name's period is expected, and a note when a new cycle phase starts."
                    ) {
                        PSwitch(settings.remindersEnabled) { on ->
                            viewModel.updateSettings { it.copy(remindersEnabled = on) }
                        }
                    }
                    if (settings.remindersEnabled) {
                        RowDivider()
                        SettingRow("Remind me") {
                            Stepper(
                                settings.reminderDaysBefore, 0..5,
                                label = { if (it == 0) "Same day" else "${days(it)} before" }
                            ) { v -> viewModel.updateSettings { it.copy(reminderDaysBefore = v) } }
                        }
                    }
                }

                Section("Look and feel") {
                    NameField(name) { v -> viewModel.updateSettings { it.copy(herName = v) } }
                    RowDivider()
                    SettingRow("Theme") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                DarkModePreference.SYSTEM to "Auto",
                                DarkModePreference.LIGHT to "Light",
                                DarkModePreference.DARK to "Dark"
                            ).forEach { (pref, label) ->
                                ChoiceChip(label, selected = settings.darkModePreference == pref, onClick = {
                                    viewModel.updateSettings { it.copy(darkModePreference = pref) }
                                })
                            }
                        }
                    }
                }

                Section("Backup") { BackupRows(viewModel, history) }

                Section("App updates") { UpdateRows(updateState) }

                Spacer(Modifier.height(20.dp))
                Text(
                    "Predictions are estimates from logged dates. They aren't medical advice or contraception.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PTheme.colors.inkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun BackupRows(viewModel: CycleViewModel, history: List<CycleEntry>) {
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    // Opened for any file type below: many file apps don't label a .json file as JSON.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            status = "Importing"
            viewModel.importFromUri(
                uri = uri,
                onSuccess = { added ->
                    status = when (added) {
                        0 -> "Everything in that file was already here."
                        1 -> "Added 1 period."
                        else -> "Added $added periods."
                    }
                },
                onError = { status = it }
            )
        }
    }

    Text(
        "Everything stays on this phone and is never backed up to the cloud. Export a copy now and then, and before changing phones.",
        style = MaterialTheme.typography.bodyMedium,
        color = PTheme.colors.inkMuted,
        modifier = Modifier.padding(vertical = 10.dp)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton(
            "Export",
            enabled = history.isNotEmpty(),
            onClick = {
                runCatching { ExportUtil.shareHistoryAsJson(context, history) }
                    .onFailure { status = "Couldn't make the backup file. Please try again." }
            },
            modifier = Modifier.weight(1f)
        )
        SoftButton("Import", onClick = { picker.launch("*/*") }, modifier = Modifier.weight(1f))
    }
    StatusText(status ?: "Importing adds to what's here. Periods already logged are skipped.")
}

@Composable
private fun UpdateRows(state: UpdateState) {
    val context = LocalContext.current
    SettingRow("Installed version") {
        Text(UpdateChecker.currentVersion, style = MaterialTheme.typography.bodyMedium, color = PTheme.colors.inkMuted)
    }
    val check: () -> Unit = { UpdateChecker.checkNow(context) }
    val update: () -> Unit = { UpdateChecker.startUpdate(context) }
    val wide = Modifier.fillMaxWidth()

    when (state) {
        UpdateState.NotSetUp -> StatusText("Updates aren't set up in this version.")
        UpdateState.Idle -> SoftButton("Check for updates", check, wide)
        UpdateState.Checking -> SoftButton("Checking", {}, wide, enabled = false)
        UpdateState.UpToDate -> {
            SoftButton("Check again", check, wide)
            StatusText("You have the latest version.")
        }
        is UpdateState.Available -> {
            PrimaryButton("Install version ${state.version}", update, wide)
            if (state.notes.isNotBlank()) StatusText(state.notes.trim())
        }
        is UpdateState.NeedsInstallPermission -> {
            PrimaryButton("Update", update, wide)
            StatusText(INSTALL_PERMISSION_TEXT)
        }
        is UpdateState.Downloading -> {
            UpdateProgress(state.percent)
            StatusText("Downloading version ${state.version}, ${state.percent}%")
        }
        is UpdateState.ReadyToInstall -> {
            PrimaryButton("Install version ${state.version}", update, wide)
            StatusText("Downloaded. Android will ask you to confirm.")
        }
        is UpdateState.Failed -> {
            SoftButton("Try again", if (state.version != null) update else check, wide)
            StatusText(state.message, isError = true)
        }
    }
}

@Composable
private fun StatusText(text: String, isError: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) PTheme.colors.danger else PTheme.colors.inkMuted,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
    )
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(14.dp))
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = PTheme.colors.inkMuted,
        modifier = Modifier.padding(start = 18.dp, bottom = 6.dp).semantics { heading() }
    )
    GlassCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), content = content)
}

@Composable
private fun RowDivider() = HorizontalDivider(color = PTheme.colors.hairline)

/** One setting. The explanation stays hidden until the small "i" is tapped. */
@Composable
private fun SettingRow(title: String, info: String? = null, control: @Composable () -> Unit) {
    var showInfo by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = PTheme.colors.ink,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (info != null) {
                    IconButton(onClick = { showInfo = !showInfo }) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = if (showInfo) "Hide explanation" else "What is $title?",
                            tint = PTheme.colors.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            control()
        }
        if (showInfo && info != null) {
            Text(
                info,
                style = MaterialTheme.typography.bodyMedium,
                color = PTheme.colors.inkMuted,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
    }
}

/** Minus and plus around the value. Easier to land on an exact number than a slider. */
@Composable
private fun Stepper(value: Int, range: IntRange, label: (Int) -> String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icons.Filled.Remove, "Less", enabled = value > range.first) { onChange(value - 1) }
        Text(
            label(value),
            style = MaterialTheme.typography.titleSmall,
            color = PTheme.colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 58.dp)
        )
        StepButton(Icons.Filled.Add, "More", enabled = value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = PTheme.colors
    IconButton(onClick = onClick, enabled = enabled) {
        Box(Modifier.size(32.dp).background(colors.controlFill, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = description,
                tint = if (enabled) colors.ink else colors.inkMuted.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = PTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onPeriodFill,
            checkedTrackColor = colors.periodFill,
            uncheckedThumbColor = colors.inkMuted,
            uncheckedTrackColor = colors.controlFill,
            uncheckedBorderColor = colors.inkMuted
        )
    )
}

/**
 * Keeps what's being typed locally: saving is asynchronous, and echoing the saved value back
 * into the field while typing makes letters jump. An empty name isn't saved, because the name
 * appears in sentences all over the app.
 */
@Composable
private fun NameField(saved: String, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(saved) }
    var edited by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(saved) { if (!edited) text = saved }

    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            edited = true
            onSave(it.trim())
        },
        label = { Text("Name (optional)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
    )
}
