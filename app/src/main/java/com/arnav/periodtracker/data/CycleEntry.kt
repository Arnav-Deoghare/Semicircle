package com.arnav.periodtracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * One logged period. `flow`, `symptoms`, `mood` and `notes` are from older versions, which kept
 * them per period. They were copied to [DayLog] and are no longer used, but stay in the database.
 * `startDate` is required as soon as she logs "period started".
 * `endDate` gets filled in when she logs "period ended" (or is left null while ongoing).
 */
@Entity(tableName = "cycle_entries")
data class CycleEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val flow: FlowLevel = FlowLevel.MEDIUM,
    val symptoms: List<String> = emptyList(),
    val mood: String? = null,
    val notes: String = ""
)

enum class FlowLevel { LIGHT, MEDIUM, HEAVY, SPOTTING }

/** Common symptom chips shown on the log screen; feel free to edit this list. */
val COMMON_SYMPTOMS = listOf(
    "Cramps", "Headache", "Bloating", "Fatigue", "Backache",
    "Nausea", "Acne", "Tender breasts", "Cravings", "Mood swings"
)
