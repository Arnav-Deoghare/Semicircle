package com.arnav.periodtracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.arnav.periodtracker.data.DarkModePreference

private val LocalSemicircleColors = staticCompositionLocalOf { LightColors }

object PTheme {
    val colors: SemicircleColors
        @Composable @ReadOnlyComposable get() = LocalSemicircleColors.current
}

/** Whether dark styling should be used, from the setting in the app plus the phone's own setting. */
@Composable
fun DarkModePreference.resolvesToDark(): Boolean = when (this) {
    DarkModePreference.SYSTEM -> isSystemInDarkTheme()
    DarkModePreference.LIGHT -> false
    DarkModePreference.DARK -> true
}

/** Material's own parts (dialogs, date picker, switches) take their colours from the same palette. */
private fun materialScheme(c: SemicircleColors) =
    (if (c.isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = if (c.isDark) c.rose else c.periodFill,
        onPrimary = if (c.isDark) c.sheet else c.onPeriodFill,
        secondary = c.blue,
        onSecondary = c.sheet,
        secondaryContainer = c.predictedFill,
        onSecondaryContainer = c.ink,
        background = c.sheet,
        onBackground = c.ink,
        surface = c.sheet,
        surfaceTint = c.sheet, // otherwise Material washes dialogs with rose
        onSurface = c.ink,
        surfaceVariant = c.controlFill,
        onSurfaceVariant = c.inkMuted,
        surfaceContainerLow = c.sheet,
        surfaceContainer = c.sheet,
        surfaceContainerHigh = c.sheet,
        surfaceContainerHighest = c.controlFill,
        outline = c.inkMuted,
        outlineVariant = c.hairline,
        error = c.danger
    )

@Composable
fun SemicircleTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    MaterialTheme(colorScheme = materialScheme(colors), typography = SemicircleTypography) {
        CompositionLocalProvider(
            LocalSemicircleColors provides colors,
            LocalContentColor provides colors.ink,
            content = content
        )
    }
}
