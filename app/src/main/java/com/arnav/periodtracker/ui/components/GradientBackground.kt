package com.arnav.periodtracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import com.arnav.periodtracker.ui.theme.PTheme

enum class GradientVariant { REGULAR, PERIOD }

/** Soft wash behind the whole screen, sky blue on ordinary days and rose while a period is on. */
@Composable
fun GradientBackground(
    variant: GradientVariant = GradientVariant.REGULAR,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = PTheme.colors
    val stops = if (variant == GradientVariant.PERIOD) colors.gradientPeriod else colors.gradientRegular
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(stops)),
        content = content
    )
}
