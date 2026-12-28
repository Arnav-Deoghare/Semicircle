package com.arnav.periodtracker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arnav.periodtracker.data.CyclePhase
import com.arnav.periodtracker.ui.components.CycleArc
import com.arnav.periodtracker.ui.components.GradientBackground
import com.arnav.periodtracker.ui.components.LinkButton
import com.arnav.periodtracker.ui.components.PhaseSegment
import com.arnav.periodtracker.ui.components.PrimaryButton
import com.arnav.periodtracker.ui.theme.PTheme

private data class OnboardingPage(val title: String, val body: String, val progress: Float)

private val pages = listOf(
    OnboardingPage(
        title = "Welcome to Semicircle",
        body = "See where you are in your cycle and when your next period is likely. Everything you log stays on this phone.",
        progress = 0.08f
    ),
    OnboardingPage(
        title = "Tap a day to log it",
        body = "On the calendar, tap the day your period began, then tap Start Period. When it's over, tap the last day and End Period.",
        progress = 0.40f
    ),
    OnboardingPage(
        title = "It learns your rhythm",
        body = "Solid rose days are logged and dashed blue days are expected. After a couple of cycles, the dates follow your own pattern. Add symptoms and mood on any day to spot what keeps coming back.",
        progress = 0.80f
    )
)

private val sampleCycle = listOf(
    PhaseSegment(CyclePhase.MENSTRUAL, 0f, 0.18f),
    PhaseSegment(CyclePhase.FOLLICULAR, 0.18f, 0.32f),
    PhaseSegment(CyclePhase.OVULATION, 0.32f, 0.54f),
    PhaseSegment(CyclePhase.LUTEAL, 0.54f, 1f)
)

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val page = pages[index]
    val isLast = index == pages.lastIndex
    val colors = PTheme.colors

    BackHandler(enabled = index > 0) { index-- }

    GradientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            CycleArc(segments = sampleCycle, progress = page.progress, glow = colors.menstrual) { }
            Spacer(Modifier.height(36.dp))
            Text(
                page.title,
                style = MaterialTheme.typography.headlineLarge,
                color = colors.ink,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                page.body,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                minLines = 4
            )
            Spacer(Modifier.weight(1f))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pages.indices.forEach { i ->
                    Box(
                        Modifier
                            .size(width = if (i == index) 22.dp else 8.dp, height = 8.dp)
                            .background(if (i == index) colors.periodFill else colors.inkMuted.copy(alpha = 0.3f), CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            PrimaryButton(
                if (isLast) "Get started" else "Next",
                onClick = { if (isLast) onFinished() else index++ },
                modifier = Modifier.fillMaxWidth()
            )
            // Keeps its height on the last page so the button above doesn't jump.
            Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) {
                if (!isLast) LinkButton("Skip", onClick = onFinished, color = colors.inkMuted)
            }
        }
    }
}
