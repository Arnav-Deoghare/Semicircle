package com.arnav.periodtracker.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arnav.periodtracker.data.*
import com.arnav.periodtracker.notifications.ReminderScheduler
import com.arnav.periodtracker.widget.CountdownWidget
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate

class CycleViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.get(app)
    private val repo = CycleRepository(db.cycleDao())
    private val dayLogRepo = DayLogRepository(db.dayLogDao())
    private val settingsRepo = SettingsRepository(app)

    // Filled in by loadSavedData(); until isLoaded is true these hold placeholders.
    private val _settings = MutableStateFlow(SemicircleSettings())
    val settings: StateFlow<SemicircleSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow<List<CycleEntry>>(emptyList())
    val history: StateFlow<List<CycleEntry>> = _history.asStateFlow()

    /** Everything logged for a single day, by date. */
    private val _dayLogs = MutableStateFlow<Map<LocalDate, DayLog>>(emptyMap())
    val dayLogs: StateFlow<Map<LocalDate, DayLog>> = _dayLogs.asStateFlow()

    /** Turns true only once every value in this class comes from what's saved on the phone. */
    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    // Everything below is worked out from settings, history, day logs and today's date by recalculate().

    // Prediction factors in both the learned cycle length AND the learned period length
    // (falling back to the settings default for period length until periods have been logged).
    private val _prediction = MutableStateFlow(predict(emptyList(), SemicircleSettings()))
    val prediction: StateFlow<CyclePrediction> = _prediction.asStateFlow()

    private val _stats = MutableStateFlow(Predictor.computeStats(emptyList()))
    val stats: StateFlow<CycleStats> = _stats.asStateFlow()

    /** Every day to colour in on the calendar. An ongoing period counts up to today. */
    private val _periodDays = MutableStateFlow<Set<LocalDate>>(emptySet())
    val periodDays: StateFlow<Set<LocalDate>> = _periodDays.asStateFlow()

    /** A period that never got an end date and is too old to still be going on, if there is one. */
    private val _unfinishedEntry = MutableStateFlow<CycleEntry?>(null)
    val unfinishedEntry: StateFlow<CycleEntry?> = _unfinishedEntry.asStateFlow()

    private val _isOnPeriodToday = MutableStateFlow(false)
    val isOnPeriodToday: StateFlow<Boolean> = _isOnPeriodToday.asStateFlow()

    /** Sentences such as "Cramps usually start on day 1 of your period." Empty until there's enough to go on. */
    private val _patterns = MutableStateFlow<List<String>>(emptyList())
    val patterns: StateFlow<List<String>> = _patterns.asStateFlow()

    /** Forgotten periods that starting a new one ended automatically, by the new entry's id, so undo can reopen them. */
    private val closedByStart = mutableMapOf<Long, List<CycleEntry>>()

    /** Deleted periods as they were last saved, by id, so undo brings back the latest details. */
    private val deleted = mutableMapOf<Long, CycleEntry>()

    init {
        loadSavedData()
        viewModelScope.launch {
            repo.removeExactDuplicates()
            // Replaces anything an older version scheduled from out-of-date predictions.
            ReminderScheduler.reschedule(app)
        }
    }

    private fun loadSavedData() {
        viewModelScope.launch {
            combine(settingsRepo.settings, repo.observeAll(), dayLogRepo.observeAll(), ::Triple).collect { (s, h, logs) ->
                _settings.value = s
                _history.value = h
                _dayLogs.value = logs.associateBy { it.date }
                recalculate()
                _isLoaded.value = true
                CountdownWidget.refresh(getApplication())
            }
        }
        // The date may have changed while the app was in the background, so recalculate each
        // time a screen comes back and starts watching the prediction again.
        viewModelScope.launch {
            _prediction.subscriptionCount.map { it > 0 }.distinctUntilChanged().filter { it }.collect { recalculate() }
        }
    }

    private fun recalculate() {
        val s = _settings.value
        val h = _history.value
        _prediction.value = predict(h, s)
        _stats.value = Predictor.computeStats(h, s.avgCycleLength)
        _periodDays.value = PeriodRules.periodDays(h, s.maxPeriodAllowableDays)
        _unfinishedEntry.value = PeriodRules.unfinishedEntry(h, s.maxPeriodAllowableDays)
        _patterns.value = Patterns.find(h, _dayLogs.value.values, s.maxPeriodAllowableDays)
        _isOnPeriodToday.value = PeriodRules.entryOn(h, LocalDate.now(), s.maxPeriodAllowableDays) != null
    }

    /**
     * Logs a period start on the given date and hands the saved entry back so the caller can offer Undo.
     * [onError] gets a message to show if that date isn't allowed.
     */
    fun startPeriod(date: LocalDate, onError: (String) -> Unit = {}, onLogged: (CycleEntry) -> Unit = {}) = save(onError) {
        val s = settingsRepo.settings.first()
        val usualLength = predict(repo.all(), s).avgPeriodLengthUsed
        val result = repo.startPeriod(date, s.maxPeriodAllowableDays, usualLength)
        closedByStart[result.started.id] = result.closedBefore
        onLogged(result.started)
    }

    /** Logs a period end on the given date and hands back the *pre-end* entry snapshot so undo can restore it. */
    fun endPeriod(date: LocalDate, onError: (String) -> Unit = {}, onLogged: (CycleEntry) -> Unit = {}) = save(onError) {
        onLogged(repo.endPeriod(date))
    }

    fun undoStartPeriod(entry: CycleEntry) = save {
        repo.deleteEntry(entry)
        repo.restoreEndDates(closedByStart.remove(entry.id).orEmpty())
    }

    fun undoEndPeriod(preEndSnapshot: CycleEntry) = save { repo.restoreEndDates(listOf(preEndSnapshot)) }

    /** Saves a period's dates. If they aren't allowed, nothing is saved and [onError] gets a message to show. */
    fun saveDates(entry: CycleEntry, onError: (String) -> Unit = {}) = save(onError) {
        repo.saveDates(entry, settingsRepo.settings.first().maxPeriodAllowableDays)
    }

    /** Saves what was logged for one day. Clearing everything removes the day's log. */
    fun saveDayLog(log: DayLog, onError: (String) -> Unit = {}) = viewModelScope.launch {
        try {
            dayLogRepo.save(log)
        } catch (e: InvalidPeriodException) {
            onError(e.problem.message)
        }
    }

    /** Deletes a period. What was logged for its days stays. */
    fun deleteEntry(entry: CycleEntry) = save {
        repo.deleteEntry(entry)?.let { deleted[it.id] = it }
    }

    /** Puts a deleted period back. [onError] gets a message if something else was logged on those dates since. */
    fun undoDelete(entry: CycleEntry, onError: (String) -> Unit = {}) = save(onError) {
        repo.undoDelete(deleted.remove(entry.id) ?: entry, settingsRepo.settings.first().maxPeriodAllowableDays)
    }

    fun updateSettings(transform: (SemicircleSettings) -> SemicircleSettings) = save { settingsRepo.update(transform) }

    /**
     * Imports a previously exported backup file. Reports how many periods and days were added
     * (ones already logged are skipped), or a plain-English message on failure.
     */
    fun importFromUri(uri: android.net.Uri, onSuccess: (periods: Int, days: Int) -> Unit, onError: (String) -> Unit) =
        viewModelScope.launch {
            val result = kotlin.runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ExportUtil.readBackup(getApplication(), uri)
                }
            }
            result.onSuccess { backup ->
                val periods = repo.importEntries(backup.entries)
                val days = dayLogRepo.import(backup.dayLogs)
                ReminderScheduler.reschedule(getApplication())
                onSuccess(periods, days)
            }.onFailure { e ->
                onError(e.message ?: "Couldn't import that file.")
            }
        }

    private fun predict(history: List<CycleEntry>, s: SemicircleSettings): CyclePrediction =
        Predictor.predict(history, s.avgCycleLength, s.defaultPeriodLength, s.maxPeriodAllowableDays)

    /** Runs a change, then updates the reminders from what was actually saved. */
    private fun save(onError: (String) -> Unit = {}, change: suspend () -> Unit) = viewModelScope.launch {
        try {
            change()
            ReminderScheduler.reschedule(getApplication())
        } catch (e: InvalidPeriodException) {
            onError(e.problem.message)
        }
    }
}
