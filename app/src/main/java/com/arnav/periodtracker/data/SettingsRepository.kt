package com.arnav.periodtracker.data

import android.content.Context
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
    val remindersEnabled: Boolean = true,
    val reminderDaysBefore: Int = 2,       // notify this many days before predicted start
    val herName: String = "",              // optional, set in Settings; use [who] and [whose] for text, since it can be blank
    val onboardingComplete: Boolean = false,
    val darkModePreference: DarkModePreference = DarkModePreference.SYSTEM,
    val maxPeriodAllowableDays: Int = 10    // a period with no end date counts as ongoing for this many days, then as "forgot to end it"
) {
    /** How to start a sentence about her: her name, or "She" if none is set. */
    val who: String get() = herName.trim().ifEmpty { "She" }

    /** The possessive form: "Name's", or "Her" if no name is set. */
    val whose: String get() = herName.trim().let { if (it.isEmpty()) "Her" else "$it's" }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AVG_CYCLE = intPreferencesKey("avg_cycle_length")
        val DEFAULT_PERIOD = intPreferencesKey("default_period_length")
        val REMINDERS_ON = booleanPreferencesKey("reminders_enabled")
        val REMINDER_DAYS = intPreferencesKey("reminder_days_before")
        val HER_NAME = stringPreferencesKey("her_name")
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val DARK_MODE = stringPreferencesKey("dark_mode_preference")
        val MAX_PERIOD_DAYS = intPreferencesKey("max_period_allowable_days")
    }

    val settings: Flow<SemicircleSettings> = context.dataStore.data.map { prefs -> prefs.toSettings() }

    suspend fun update(transform: (SemicircleSettings) -> SemicircleSettings) {
        context.dataStore.edit { prefs ->
            val current = prefs.toSettings()
            val updated = transform(current)
            prefs[Keys.AVG_CYCLE] = updated.avgCycleLength
            prefs[Keys.DEFAULT_PERIOD] = updated.defaultPeriodLength
            prefs[Keys.REMINDERS_ON] = updated.remindersEnabled
            prefs[Keys.REMINDER_DAYS] = updated.reminderDaysBefore
            prefs[Keys.HER_NAME] = updated.herName
            prefs[Keys.ONBOARDING_COMPLETE] = updated.onboardingComplete
            prefs[Keys.DARK_MODE] = updated.darkModePreference.name
            prefs[Keys.MAX_PERIOD_DAYS] = updated.maxPeriodAllowableDays
        }
    }

    private fun androidx.datastore.preferences.core.Preferences.toSettings(): SemicircleSettings {
        val default = SemicircleSettings()
        return SemicircleSettings(
            avgCycleLength = this[Keys.AVG_CYCLE] ?: default.avgCycleLength,
            defaultPeriodLength = this[Keys.DEFAULT_PERIOD] ?: default.defaultPeriodLength,
            remindersEnabled = this[Keys.REMINDERS_ON] ?: default.remindersEnabled,
            reminderDaysBefore = this[Keys.REMINDER_DAYS] ?: default.reminderDaysBefore,
            herName = this[Keys.HER_NAME] ?: default.herName,
            onboardingComplete = this[Keys.ONBOARDING_COMPLETE] ?: default.onboardingComplete,
            darkModePreference = this[Keys.DARK_MODE]?.let {
                runCatching { DarkModePreference.valueOf(it) }.getOrDefault(default.darkModePreference)
            } ?: default.darkModePreference,
            maxPeriodAllowableDays = this[Keys.MAX_PERIOD_DAYS] ?: default.maxPeriodAllowableDays
        )
    }
}