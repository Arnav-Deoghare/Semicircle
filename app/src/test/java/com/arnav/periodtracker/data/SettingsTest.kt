package com.arnav.periodtracker.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    private val oldSwitch = booleanPreferencesKey("reminders_enabled")

    @Test fun `reminders switched off in an older version stay off`() {
        val settings = preferencesOf(oldSwitch to false).toSettings()
        assertFalse(settings.periodReminders)
        assertFalse(settings.phaseReminders)
    }

    @Test fun `the new switches win over the old one`() {
        val settings = preferencesOf(oldSwitch to false, booleanPreferencesKey("period_reminders") to true).toSettings()
        assertTrue(settings.periodReminders)
        assertFalse(settings.phaseReminders)
    }

    @Test fun `reminders arrive at nine unless another time is set`() {
        assertEquals(540, preferencesOf().toSettings().reminderMinuteOfDay)
        assertEquals(1230, preferencesOf(intPreferencesKey("reminder_minute_of_day") to 1230).toSettings().reminderMinuteOfDay)
    }
}
