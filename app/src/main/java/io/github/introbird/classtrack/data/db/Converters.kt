package io.github.introbird.classtrack.data.db

import androidx.room.TypeConverter
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType

class Converters {
    @TypeConverter
    fun fromEventType(value: EventType): String = value.name

    @TypeConverter
    fun toEventType(value: String): EventType = try {
        EventType.valueOf(value)
    } catch (_: Exception) {
        EventType.LECTURE
    }

    @TypeConverter
    fun fromHolidayType(value: HolidayType): String = value.name

    @TypeConverter
    fun toHolidayType(value: String): HolidayType = try {
        HolidayType.valueOf(value)
    } catch (_: Exception) {
        HolidayType.NATIONAL
    }
}
