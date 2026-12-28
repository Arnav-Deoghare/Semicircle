package com.arnav.periodtracker.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * Local-only backup: writes the full logged history to a JSON file in the app's cache dir,
 * then hands it to the Android share sheet (WhatsApp, Drive, email, Files - whatever the
 * person picks). There's no cloud sync in this app, so this is the way to get data off the
 * phone before a reset/upgrade - and importFromJson is the way back in afterward.
 */
object ExportUtil {

    fun shareHistoryAsJson(context: Context, history: List<CycleEntry>) {
        val json = toJson(history)
        val file = File(context.cacheDir, "semicircle_backup.json")
        file.writeText(json)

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
     * Parses a previously exported backup file back into entries. Throws with a plain-English
     * message on anything unreadable, so the caller can show it directly rather than a stack trace.
     */
    fun importFromJson(context: Context, uri: Uri): List<CycleEntry> {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalArgumentException("Couldn't read the selected file.")

        val root = runCatching { JSONObject(text) }.getOrElse {
            throw IllegalArgumentException("This doesn't look like a valid backup file.")
        }
        val array = root.optJSONArray("entries")
            ?: throw IllegalArgumentException("This doesn't look like a Semicircle backup file.")

        val entries = mutableListOf<CycleEntry>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val startDate = runCatching { LocalDate.parse(obj.getString("startDate")) }.getOrElse {
                throw IllegalArgumentException("Entry ${i + 1} has an unreadable start date.")
            }
            val endDate = obj.optString("endDate", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val flow = obj.optString("flow", null)
                ?.let { runCatching { FlowLevel.valueOf(it) }.getOrDefault(FlowLevel.MEDIUM) }
                ?: FlowLevel.MEDIUM
            val symptomsArray = obj.optJSONArray("symptoms")
            val symptoms = if (symptomsArray != null) (0 until symptomsArray.length()).map { symptomsArray.getString(it) } else emptyList()
            val mood = obj.optString("mood", null)
            val notes = obj.optString("notes", "")

            entries.add(CycleEntry(startDate = startDate, endDate = endDate, flow = flow, symptoms = symptoms, mood = mood, notes = notes))
        }
        return entries
    }

    private fun toJson(history: List<CycleEntry>): String {
        val array = JSONArray()
        history.sortedByDescending { it.startDate }.forEach { entry ->
            val obj = JSONObject()
            obj.put("startDate", entry.startDate.toString())
            obj.put("endDate", entry.endDate?.toString())
            obj.put("flow", entry.flow.name)
            obj.put("symptoms", JSONArray(entry.symptoms))
            obj.put("mood", entry.mood)
            obj.put("notes", entry.notes)
            array.put(obj)
        }
        val root = JSONObject()
        root.put("exportedAt", java.time.LocalDateTime.now().toString())
        root.put("entries", array)
        return root.toString(2)
    }
}