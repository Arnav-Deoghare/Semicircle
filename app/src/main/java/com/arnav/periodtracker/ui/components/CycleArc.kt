package com.arnav.periodtracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.arnav.periodtracker.data.CyclePhase
import com.arnav.periodtracker.data.CyclePrediction
import com.arnav.periodtracker.data.Predictor
import com.arnav.periodtracker.ui.theme.PTheme
import com.arnav.periodtracker.ui.theme.SemicircleColors
import java.time.temporal.ChronoUnit
import kotlin.math.cos
import kotlin.math.sin

/** One phase as a stretch of the cycle, both ends between 0 (first day) and 1 (next period). */
data class PhaseSegment(val phase: CyclePhase, val from: Float, val to: Float)

fun SemicircleColors.forPhase(phase: CyclePhase): Color = when (phase) {
    CyclePhase.MENSTRUAL -> menstrual
    CyclePhase.FOLLICULAR -> follicular
    CyclePhase.OVULATION -> ovulatory
    CyclePhase.LUTEAL -> luteal
}

/** Splits the cycle into its phases. Short cycles can squeeze a phase out, in which case it's skipped. */
fun phaseSegments(prediction: CyclePrediction): List<PhaseSegment> {
    val start = prediction.lastStart ?: return emptyList()
    val length = prediction.avgCycleLengthUsed
    val dates = Predictor.phaseTransitionDates(start, length, prediction.avgPeriodLengthUsed)
    var from = 0
    return listOf(
        CyclePhase.MENSTRUAL to dates.follicularStart,
        CyclePhase.FOLLICULAR to dates.ovulatoryStart,
        CyclePhase.OVULATION to dates.lutealStart,
        CyclePhase.LUTEAL to start.plusDays(length.toLong())
    ).mapNotNull { (phase, end) ->
        val to = ChronoUnit.DAYS.between(start, end).toInt().coerceIn(from, length)
        PhaseSegment(phase, from.toFloat() / length, to.toFloat() / length)
            .takeIf { to > from }
            .also { from = to }
    }
}

/**
 * The cycle as a half circle, like the sunrise-to-sunset arc in a weather app and the app's own
 * icon. Phases run left to right, days already passed are solid, and the marker is today.
 *
 * @param progress where today sits, 0 to 1, or null to draw an empty arc with no marker
 */
@Composable
fun CycleArc(
    segments: List<PhaseSegment>,
    progress: Float?,
    glow: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = PTheme.colors
    Box(
        modifier = modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .aspectRatio(1.86f),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val marker = 13.dp.toPx()
            val radius = minOf(size.width / 2, size.height) - marker
            val centre = Offset(size.width / 2, size.height - marker)

            // Two faint half discs inside, echoing the icon.
            halfDisc(centre, radius - stroke * 1.5f, glow.copy(alpha = 0.10f))
            halfDisc(centre, radius - stroke * 3.6f, glow.copy(alpha = 0.10f))

            if (segments.isEmpty()) {
                arc(centre, radius, 0f, 1f, stroke, glow.copy(alpha = 0.25f))
            }
            val gap = 0.030f // leaves room for the rounded ends
            segments.forEachIndexed { i, s ->
                val from = if (i == 0) s.from else s.from + gap / 2
                val to = if (i == segments.lastIndex) s.to else s.to - gap / 2
                if (to <= from) return@forEachIndexed
                val color = colors.forPhase(s.phase)
                arc(centre, radius, from, to, stroke, color.copy(alpha = 0.28f))
                val done = (progress ?: 0f).coerceIn(from, to)
                if (done > from) arc(centre, radius, from, done, stroke, color)
            }

            if (progress != null) {
                val at = pointAt(centre, radius, progress)
                val current = segments.lastOrNull { progress >= it.from }?.phase
                drawCircle(Color.Black.copy(alpha = 0.10f), marker + 1.5.dp.toPx(), at + Offset(0f, 1.dp.toPx()))
                drawCircle(Color.White, marker, at)
                drawCircle(current?.let { colors.forPhase(it) } ?: glow, marker * 0.52f, at)
            }
        }
        content()
    }
}

private fun DrawScope.halfDisc(centre: Offset, radius: Float, color: Color) {
    if (radius <= 0) return
    drawArc(
        color, startAngle = 180f, sweepAngle = 180f, useCenter = true,
        topLeft = centre - Offset(radius, radius), size = Size(radius * 2, radius * 2)
    )
}

private fun DrawScope.arc(centre: Offset, radius: Float, from: Float, to: Float, width: Float, color: Color) {
    drawArc(
        color, startAngle = 180f + 180f * from, sweepAngle = 180f * (to - from), useCenter = false,
        topLeft = centre - Offset(radius, radius), size = Size(radius * 2, radius * 2),
        style = Stroke(width, cap = StrokeCap.Round)
    )
}

private fun pointAt(centre: Offset, radius: Float, t: Float): Offset {
    val angle = Math.PI * (1 + t.coerceIn(0f, 1f))
    return centre + Offset((radius * cos(angle)).toFloat(), (radius * sin(angle)).toFloat())
}
