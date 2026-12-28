package com.arnav.periodtracker.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Every colour the app draws with, once for light and once for dark. Screens read these through
 * [PTheme.colors] rather than using raw values, so nothing can end up with light-mode text on a
 * dark-mode background.
 */
@Immutable
data class SemicircleColors(
    val isDark: Boolean,

    // Page background, top to bottom. "Period" is used while a period is on.
    val gradientRegular: List<Color>,
    val gradientPeriod: List<Color>,

    val card: Color,          // translucent, sits on the gradient
    val sheet: Color,         // opaque, for the day panel and dialogs
    val hairline: Color,      // dividers and quiet outlines
    val controlFill: Color,   // unselected chips, stepper buttons

    val ink: Color,           // main text
    val inkMuted: Color,      // supporting text
    val rose: Color,          // rose text and icons
    val blue: Color,          // blue text and icons
    val danger: Color,

    val periodFill: Color,    // logged period days and the main button
    val onPeriodFill: Color,
    val predictedFill: Color, // expected period days
    val predictedOutline: Color,

    val menstrual: Color,
    val follicular: Color,
    val ovulatory: Color,
    val luteal: Color
)

val LightColors = SemicircleColors(
    isDark = false,
    gradientRegular = listOf(Color(0xFFD9E8FA), Color(0xFFF1EEFA), Color(0xFFFFF3EC)),
    gradientPeriod = listOf(Color(0xFFFFD0DF), Color(0xFFFFE6EA), Color(0xFFFFF5EF)),
    card = Color.White.copy(alpha = 0.72f),
    sheet = Color(0xFFFFFCFB),
    hairline = Color(0x1F3D2C38),
    controlFill = Color(0xFFF3EAF0),
    ink = Color(0xFF3D2C38),
    inkMuted = Color(0xFF6E5966),
    rose = Color(0xFFA6305C),
    blue = Color(0xFF2C5D92),
    danger = Color(0xFFB3261E),
    periodFill = Color(0xFFC24472),
    onPeriodFill = Color.White,
    predictedFill = Color(0xFFD8E8F9),
    predictedOutline = Color(0xFF4F83B8),
    menstrual = Color(0xFFD9648C),
    follicular = Color(0xFF5B8FC4),
    ovulatory = Color(0xFFDD9A3A),
    luteal = Color(0xFF9A78B8)
)

val DarkColors = SemicircleColors(
    isDark = true,
    gradientRegular = listOf(Color(0xFF172233), Color(0xFF1E1B2B), Color(0xFF241A25)),
    gradientPeriod = listOf(Color(0xFF431F30), Color(0xFF2C1826), Color(0xFF201621)),
    card = Color.White.copy(alpha = 0.08f),
    sheet = Color(0xFF2B2130),
    hairline = Color(0x26F5E9EF),
    controlFill = Color(0xFF3D3142),
    ink = Color(0xFFF5E9EF),
    inkMuted = Color(0xFFC6B5C1),
    rose = Color(0xFFF6A3C0),
    blue = Color(0xFFA3C8EF),
    danger = Color(0xFFF2B8B5),
    periodFill = Color(0xFFC24472),
    onPeriodFill = Color.White,
    predictedFill = Color(0xFF2B4664),
    predictedOutline = Color(0xFF9CC4EE),
    menstrual = Color(0xFFF08BAF),
    follicular = Color(0xFF8DBBE8),
    ovulatory = Color(0xFFF2C274),
    luteal = Color(0xFFC3A3DE)
)
