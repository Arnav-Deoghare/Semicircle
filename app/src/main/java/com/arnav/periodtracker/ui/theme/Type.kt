package com.arnav.periodtracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.arnav.periodtracker.R

@OptIn(ExperimentalTextApi::class)
private fun outfit(weight: FontWeight) = Font(
    R.font.outfit,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

/** Outfit (SIL Open Font License, see assets/licenses). One variable file covers every weight. */
private val Outfit = FontFamily(
    outfit(FontWeight.Light),
    outfit(FontWeight.Normal),
    outfit(FontWeight.Medium),
    outfit(FontWeight.SemiBold)
)

private fun style(weight: FontWeight, size: Int, line: Int) =
    TextStyle(fontFamily = Outfit, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

val SemicircleTypography = Typography(
    displayLarge = style(FontWeight.Light, 60, 64),
    displayMedium = style(FontWeight.Light, 44, 48),
    displaySmall = style(FontWeight.Light, 36, 42),
    headlineLarge = style(FontWeight.Medium, 28, 34),
    headlineMedium = style(FontWeight.Medium, 24, 30),
    headlineSmall = style(FontWeight.Medium, 22, 28),
    titleLarge = style(FontWeight.Medium, 19, 25),
    titleMedium = style(FontWeight.Medium, 16, 22),
    titleSmall = style(FontWeight.Medium, 14, 20),
    bodyLarge = style(FontWeight.Normal, 16, 23),
    bodyMedium = style(FontWeight.Normal, 14, 20),
    bodySmall = style(FontWeight.Normal, 13, 18),
    labelLarge = style(FontWeight.Medium, 15, 20),
    labelMedium = style(FontWeight.Medium, 13, 18),
    labelSmall = style(FontWeight.Medium, 12, 16)
)
