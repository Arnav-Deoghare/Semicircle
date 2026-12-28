package com.arnav.periodtracker.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** Everything in a backup file. */
data class Backup(val entries: List<CycleEntry>, val dayLogs: List<DayLog>)

/**
 * Local-only backup: writes the full logged history to a JSON file in the app's cache dir,
 * then hands it to the Android share sheet (WhatsApp, Drive, email, Files - whatever the
 * person picks). There's no cloud sync in this app, so this is the way to get data off the
 * phone before a reset/upgrade - and readBackup is the way back in afterward.
 */
object ExportUtil {

    fun shareBackup(context: Context, history: List<CycleEntry>, dayLogs: Map<LocalDate, DayLog>) {
        val file = File(context.cacheDir, "semicircle_backup.json")
        file.writeText(toJson(history, dayLogs.values))

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export Semicircle data").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    /**
     * Reads a previously exported backup file. Throws with a plain-English message on anything
     * unreadable, so the caller can show it directly rather than a stack trace.
     */
    fun readBackup(context: Context, uri: Uri): Backup {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalArgumentException("Couldn't read the selected file.")
        return fromJson(text)
    }

    /**
     * Understands both kinds of backup: older ones keep flow, symptoms, mood and notes on each
     * period, newer ones list them by day under "dayLogs".
     */
    internal fun fromJson(text: String): Backup {
        val root = runCatching { JSONObject(text) }.getOrElse {
            throw IllegalArgumentException("This doesn't look like a valid backup file.")
        }
        val periods = root.optJSONArray("entries")
            ?: throw IllegalArgumentException("This doesn't look like a Semicircle backup file.")

        val entries = periods.objects("Entry").map { (label, obj) ->
            CycleEntry(
                startDate = obj.date("startDate")
                    ?: throw IllegalArgumentException("$label has an unreadable start date."),
                endDate = obj.date("endDate"),
                flow = obj.flow() ?: FlowLevel.MEDIUM,
                symptoms = obj.symptoms(),
                mood = obj.text("mood"),
                notes = obj.text("notes").orEmpty()
            )
        }
        val days = root.optJSONArray("dayLogs")?.objects("Day").orEmpty().map { (label, obj) ->
            DayLog(
                date = obj.date("date") ?: throw IllegalArgumentException("$label has an unreadable date."),
                flow = obj.flow(),
                symptoms = obj.symptoms(),
                mood = obj.text("mood"),
                notes = obj.text("notes").orEmpty(),
                wholePeriod = obj.optBoolean("wholePeriod", false)
            )
        }
        return Backup(entries, (days + entries.mapNotNull { it.oldDetails() }).mergedByDay())
    }

    internal fun toJson(history: List<CycleEntry>, dayLogs: Collection<DayLog>): String {
        val periods = JSONArray()
        history.sortedByDescending { it.startDate }.forEach { entry ->
            periods.put(JSONObject().apply {
                put("startDate", entry.startDate.toString())
                put("endDate", entry.endDate?.toString())
            })
        }
        val days = JSONArray()
        dayLogs.sortedByDescending { it.date }.forEach { log ->
            days.put(JSONObject().apply {
                put("date", log.date.toString())
                put("flow", log.flow?.name)
                put("symptoms", JSONArray(log.symptoms))
                put("mood", log.mood)
                put("notes", log.notes)
                if (log.wholePeriod) put("wholePeriod", true)
            })
        }
        return JSONObject().apply {
            put("exportedAt", java.time.LocalDateTime.now().toString())
            put("entries", periods)
            put("dayLogs", days)
        }.toString(2)
    }

    /** Each object in the array, with a label such as "Entry 3" for error messages. */
    private fun JSONArray.objects(name: String): List<Pair<String, JSONObject>> = (0 until length()).map { i ->
        val label = "$name ${i + 1}"
        label to (optJSONObject(i) ?: throw IllegalArgumentException("$label is unreadable."))
    }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key)

    private fun JSONObject.date(key: String): LocalDate? =
        text(key)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun JSONObject.flow(): FlowLevel? =
        text("flow")?.let { runCatching { FlowLevel.valueOf(it) }.getOrNull() }

    private fun JSONObject.symptoms(): List<String> =
        optJSONArray("symptoms")?.let { array -> (0 until array.length()).map { array.getString(it) } }.orEmpty()
}
