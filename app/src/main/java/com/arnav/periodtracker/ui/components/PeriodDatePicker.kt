package com.arnav.periodtracker.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.arnav.periodtracker.ui.theme.PTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** The picker takes its first weekday from the locale. This matches the calendar on Home. */
private val MONDAY_FIRST = Locale.UK

/**
 * Date picker that greys out every day [isAllowed] turns down, so an impossible date (in the
 * future, or an end before the start) can't be picked in the first place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodDatePicker(
    title: String,
    initialDate: LocalDate,
    isAllowed: (LocalDate) -> Boolean,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val currentIsAllowed by rememberUpdatedState(isAllowed)
    val state = remember {
        DatePickerState(
            locale = MONDAY_FIRST,
            initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = currentIsAllowed(utcTimeMillis.toUtcDate())
                override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
            }
        )
    }
    val picked = state.selectedDateMillis?.toUtcDate()?.takeIf(isAllowed)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = picked != null, onClick = { picked?.let(onConfirm) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) {
        val configuration = LocalConfiguration.current
        val mondayFirst = remember(configuration) { Configuration(configuration).apply { setLocale(MONDAY_FIRST) } }
        CompositionLocalProvider(LocalConfiguration provides mondayFirst) {
            DatePicker(
                state = state,
                showModeToggle = false,
                title = {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = PTheme.colors.inkMuted,
                        modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)
                    )
                },
                colors = DatePickerDefaults.colors(
                    selectedDayContainerColor = PTheme.colors.periodFill,
                    selectedDayContentColor = PTheme.colors.onPeriodFill,
                    todayDateBorderColor = PTheme.colors.rose,
                    todayContentColor = PTheme.colors.rose
                )
            )
        }
    }
}

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
