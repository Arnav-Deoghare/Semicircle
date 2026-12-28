package com.arnav.periodtracker.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// The file name dates from when the app was called P-Tracker. Renaming it would lose her settings.
private val Context.dataStore by preferencesDataStore(name = "ptracker_settings")

enum class DarkModePreference { SYSTEM, LIGHT, DARK }

data class SemicircleSettings(
    val avgCycleLength: Int = 28,          // days between period starts, used until we have real history
    val defaultPeriodLength: Int = 5,      // fallback only - once periods are logged, this is learned automatically
    val periodReminders: Boolean = true,
    val phaseReminders: Boolean = true,
    val reminderMinuteOfDay: Int = 9 * 60, // when reminders arrive, in minutes after midnight
    val reminderDaysBefore: Int = 2,       // notify this many days before predicted start
    val herName: String = "",              // optional, set in Settings
    val onboardingComplete: Boolean = false,
    val darkModePreference: DarkModePreference = DarkModePreference.SYSTEM,
    val maxPeriodAllowableDays: Int = 10    // a period with no end date counts as ongoing for this many days, then as "forgot to end it"
)

private object Keys {
    val AVG_CYCLE = intPreferencesKey("avg_cycle_length")
    val DEFAULT_PERIOD = intPreferencesKey("default_period_length")
    val PERIOD_REMINDERS = booleanPreferencesKey("period_reminders")
    val PHASE_REMINDERS = booleanPreferencesKey("phase_reminders")
    val REMINDER_MINUTE = intPreferencesKey("reminder_minute_of_day")
    val REMINDER_DAYS = intPreferencesKey("reminder_days_before")
    val HER_NAME = stringPreferencesKey("her_name")
    val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
    val DARK_MODE = stringPreferencesKey("dark_mode_preference")
    val MAX_PERIOD_DAYS = intPreferencesKey("max_period_allowable_days")

    // The single switch older versions had. Only read, as the starting value of the two above.
    val OLD_REMINDERS_ON = booleanPreferencesKey("reminders_enabled")
}

class SettingsRepository(private val context: Context) {

    val settings: Flow<SemicircleSettings> = context.dataStore.data.map { prefs -> prefs.toSettings() }

    suspend fun update(transform: (SemicircleSettings) -> SemicircleSettings) {
        context.dataStore.edit { prefs ->
            val current = prefs.toSettings()
            val updated = transform(current)
            prefs[Keys.AVG_CYCLE] = updated.avgCycleLength
            prefs[Keys.DEFAULT_PERIOD] = updated.defaultPeriodLength
            prefs[Keys.PERIOD_REMINDERS] = updated.periodReminders
            prefs[Keys.PHASE_REMINDERS] = updated.phaseReminders
            prefs[Keys.REMINDER_MINUTE] = updated.reminderMinuteOfDay
            prefs[Keys.REMINDER_DAYS] = updated.reminderDaysBefore
            prefs[Keys.HER_NAME] = updated.herName
            prefs[Keys.ONBOARDING_COMPLETE] = updated.onboardingComplete
            prefs[Keys.DARK_MODE] = updated.darkModePreference.name
            prefs[Keys.MAX_PERIOD_DAYS] = updated.maxPeriodAllowableDays
        }
    }
}

internal fun Preferences.toSettings(): SemicircleSettings {
    val default = SemicircleSettings()
    return SemicircleSettings(
        avgCycleLength = this[Keys.AVG_CYCLE] ?: default.avgCycleLength,
        defaultPeriodLength = this[Keys.DEFAULT_PERIOD] ?: default.defaultPeriodLength,
        periodReminders = this[Keys.PERIOD_REMINDERS] ?: this[Keys.OLD_REMINDERS_ON] ?: default.periodReminders,
        phaseReminders = this[Keys.PHASE_REMINDERS] ?: this[Keys.OLD_REMINDERS_ON] ?: default.phaseReminders,
        reminderMinuteOfDay = (this[Keys.REMINDER_MINUTE] ?: default.reminderMinuteOfDay).coerceIn(0, 24 * 60 - 1),
        reminderDaysBefore = this[Keys.REMINDER_DAYS] ?: default.reminderDaysBefore,
        herName = this[Keys.HER_NAME] ?: default.herName,
        onboardingComplete = this[Keys.ONBOARDING_COMPLETE] ?: default.onboardingComplete,
        darkModePreference = this[Keys.DARK_MODE]?.let {
            runCatching { DarkModePreference.valueOf(it) }.getOrDefault(default.darkModePreference)
        } ?: default.darkModePreference,
        maxPeriodAllowableDays = this[Keys.MAX_PERIOD_DAYS] ?: default.maxPeriodAllowableDays
    )
}
