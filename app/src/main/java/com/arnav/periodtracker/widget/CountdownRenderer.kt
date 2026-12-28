package com.arnav.periodtracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.arnav.periodtracker.R
import com.arnav.periodtracker.data.DarkModePreference
import com.arnav.periodtracker.ui.components.forPhase
import com.arnav.periodtracker.ui.theme.DarkColors
import com.arnav.periodtracker.ui.theme.LightColors
import com.arnav.periodtracker.ui.theme.SemicircleColors
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Builds the widget's views. Widgets can't run Compose, so this draws the same arc as CycleArc
 * into a picture and puts ordinary text on top. When there's no room for the arc, only text is shown.
 */
class CountdownRenderer(
    private val context: Context,
    private val content: CountdownContent,
    private val darkMode: DarkModePreference
) {
    private val density = context.resources.displayMetrics.density
    private val fontScale = context.resources.configuration.fontScale

    /** One layout for each size the home screen says it may show this widget at. */
    fun render(options: Bundle): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION") // the replacement needs Android 13
            val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            if (!sizes.isNullOrEmpty()) {
                return RemoteViews(sizes.distinct().take(MAX_SIZES).associateWith { render(it.width, it.height) })
            }
        }
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).orDefault()
        val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).orDefault()
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).orDefault()
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).orDefault()
        return RemoteViews(render(maxWidth, minHeight), render(minWidth, maxHeight)) // landscape, portrait
    }

    private fun Int.orDefault() = if (this > 0) toFloat() else DEFAULT_SIZE

    /** [width] and [height] are in dp, as are all sizes below unless they say px. */
    private fun render(width: Float, height: Float): RemoteViews {
        val root = RemoteViews(context.packageName, R.layout.widget_countdown)
        // The home screen shows whichever slot matches the phone's theme. If the app is set to
        // always be light or dark, both slots get that one.
        val light = if (darkMode == DarkModePreference.DARK) DarkColors else LightColors
        val dark = if (darkMode == DarkModePreference.LIGHT) LightColors else DarkColors
        root.fill(R.id.widget_slot_light, light, width, height)
        root.fill(R.id.widget_slot_dark, dark, width, height)
        openAppIntent()?.let { root.setOnClickPendingIntent(android.R.id.background, it) }
        return root
    }

    private fun RemoteViews.fill(slot: Int, colors: SemicircleColors, width: Float, height: Float) {
        removeAllViews(slot)
        addView(slot, contentViews(colors, width, height))
    }

    private fun contentViews(colors: SemicircleColors, width: Float, height: Float): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_countdown_content)
        views.setInt(
            R.id.widget_background, "setBackgroundResource",
            if (colors.isDark) R.drawable.widget_background_dark else R.drawable.widget_background_light
        )
        views.setTextViewText(R.id.widget_headline, content.headline)
        views.setTextViewText(R.id.widget_below, content.below)
        views.setTextColor(R.id.widget_headline, colors.ink.toArgb())
        views.setTextColor(R.id.widget_below, colors.inkMuted.toArgb())

        val roomWidth = width - 2 * PADDING
        val roomHeight = height - 2 * PADDING
        val belowSize = BELOW_SIZE * fontScale
        val arcWidth = minOf(roomWidth, (roomHeight - belowSize * LINE_HEIGHT) * ARC_RATIO, MAX_ARC_WIDTH)

        if (arcWidth >= MIN_ARC_WIDTH) {
            views.setViewVisibility(R.id.widget_arc, View.VISIBLE)
            views.setImageViewBitmap(R.id.widget_arc, drawArc(colors, arcWidth))
            // As large as fits between the two sides of the arc.
            views.setTextSize(R.id.widget_headline, headlineSize(arcWidth * 0.2f * fontScale, arcWidth * 0.62f))
            views.setTextSize(R.id.widget_below, fit(content.below, Typeface.DEFAULT, belowSize, roomWidth))
        } else {
            views.setViewVisibility(R.id.widget_arc, View.GONE)
            // Two lines share the height, the headline taking about two thirds of it.
            val lines = (height - 2 * TEXT_PADDING) / LINE_HEIGHT
            views.setTextSize(R.id.widget_headline, headlineSize(minOf(24f * fontScale, lines * 0.64f), roomWidth))
            views.setTextSize(
                R.id.widget_below, fit(content.below, Typeface.DEFAULT, minOf(belowSize, lines * 0.36f), roomWidth)
            )
        }
        return views
    }

    // Sizes already include the phone's font size setting, hence dp rather than sp.
    private fun RemoteViews.setTextSize(id: Int, size: Float) =
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size)

    private fun headlineSize(wanted: Float, maxWidth: Float) =
        fit(content.headline, Typeface.create("sans-serif-light", Typeface.NORMAL), wanted, maxWidth)

    /** [wanted], or whatever smaller text size makes [text] fit into [maxWidth]. */
    private fun fit(text: String, typeface: Typeface, wanted: Float, maxWidth: Float): Float {
        val paint = Paint().apply { this.typeface = typeface; textSize = 100f }
        val widthAtSizeOne = paint.measureText(text) / 100f
        return minOf(wanted, maxWidth / widthAtSizeOne)
    }

    /** The arc from CycleArc, with its measurements scaled down from the 340 dp it has on Home. */
    private fun drawArc(colors: SemicircleColors, width: Float): Bitmap {
        val w = width * density
        val h = w / ARC_RATIO
        val stroke = w * 0.055f
        val marker = w * MARKER
        val radius = w / 2 - marker
        val cx = w / 2
        val cy = h - marker

        val bitmap = Bitmap.createBitmap(w.roundToInt(), h.roundToInt(), Bitmap.Config.ARGB_8888)
        bitmap.density = context.resources.displayMetrics.densityDpi // shown at exactly this size
        val canvas = Canvas(bitmap)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }

        fun disc(r: Float, color: Color) {
            fill.color = color.toArgb()
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 180f, 180f, true, fill)
        }

        fun arc(from: Float, to: Float, color: Color) {
            line.color = color.toArgb()
            canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius, 180f + 180f * from, 180f * (to - from), false, line)
        }

        val progress = content.progress
        val current = progress?.let { p -> content.segments.lastOrNull { p >= it.from }?.phase }
        val accent = current?.let { colors.forPhase(it) } ?: colors.menstrual

        disc(radius - stroke * 1.5f, accent.copy(alpha = 0.10f))
        disc(radius - stroke * 3.6f, accent.copy(alpha = 0.10f))

        if (content.segments.isEmpty()) arc(0f, 1f, accent.copy(alpha = 0.25f))
        val gap = 0.030f // leaves room for the rounded ends
        content.segments.forEachIndexed { i, segment ->
            val from = if (i == 0) segment.from else segment.from + gap / 2
            val to = if (i == content.segments.lastIndex) segment.to else segment.to - gap / 2
            if (to <= from) return@forEachIndexed
            val color = colors.forPhase(segment.phase)
            arc(from, to, color.copy(alpha = 0.28f))
            val done = (progress ?: 0f).coerceIn(from, to)
            if (done > from) arc(from, done, color)
        }

        if (progress != null) {
            val angle = Math.PI * (1 + progress)
            val x = cx + radius * cos(angle).toFloat()
            val y = cy + radius * sin(angle).toFloat()
            fill.color = Color.White.toArgb()
            canvas.drawCircle(x, y, marker, fill)
            fill.color = accent.toArgb()
            canvas.drawCircle(x, y, marker * 0.52f, fill)
        }
        return bitmap
    }

    /** The same intent as the launcher icon, so tapping returns to the open app instead of stacking a second copy. */
    private fun openAppIntent(): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
            PendingIntent.getActivity(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

    private companion object {
        const val DEFAULT_SIZE = 150f     // before the home screen has reported a size
        const val MAX_SIZES = 16          // Android's limit
        const val PADDING = 12f
        const val TEXT_PADDING = 4f       // above and below, when there's only text
        const val MARKER = 0.052f         // radius of today's marker, as part of the arc's width
        const val ARC_RATIO = 1 / (0.5f + MARKER) // a half circle with room for the marker below it
        const val MIN_ARC_WIDTH = 84f
        const val MAX_ARC_WIDTH = 260f
        const val BELOW_SIZE = 13f
        const val LINE_HEIGHT = 1.35f
    }
}
