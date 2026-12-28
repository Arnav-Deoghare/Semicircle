package com.arnav.periodtracker.data

import androidx.room.TypeConverter
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun fromEpochDay(value: Long?): LocalDate? = value?.let { LocalDate.ofEpochDay(it) }

    @TypeConverter
    fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun fromCsv(value: String?): List<String> =
        value?.takeIf { it.isNotBlank() }?.split("|") ?: emptyList()

    @TypeConverter
    fun toCsv(list: List<String>?): String = list?.joinToString("|") ?: ""

    @TypeConverter
    fun fromFlowLevel(level: FlowLevel): String = level.name

    @TypeConverter
    fun toFlowLevel(value: String): FlowLevel = FlowLevel.valueOf(value)
}
