package io.github.introbird.classtrack.data.repository

import io.github.introbird.classtrack.data.db.AcademicHolidayDao
import io.github.introbird.classtrack.data.db.TimetableChangeDao
import io.github.introbird.classtrack.data.db.TimetableEventDao
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.TimetableChange
import io.github.introbird.classtrack.data.model.TimetableEvent
import kotlinx.coroutines.flow.Flow

class EventRepository(
    private val eventDao: TimetableEventDao,
    private val holidayDao: AcademicHolidayDao
) {
    fun getAllActiveEvents(): Flow<List<TimetableEvent>> = eventDao.getAllActiveEvents()

    fun getAllEvents(): Flow<List<TimetableEvent>> = eventDao.getAllEvents()

    fun getEventsByDate(date: String): Flow<List<TimetableEvent>> = eventDao.getEventsByDate(date)

    fun getEventsByDateRange(startDate: String, endDate: String): Flow<List<TimetableEvent>> =
        eventDao.getEventsByDateRange(startDate, endDate)

    fun getAllPackageTags(): Flow<List<String>> = eventDao.getAllPackageTags()

    suspend fun insertEvent(event: TimetableEvent) = eventDao.insertEvent(event)

    suspend fun insertEvents(events: List<TimetableEvent>) = eventDao.insertEvents(events)

    suspend fun updateEvent(event: TimetableEvent) = eventDao.updateEvent(event)

    suspend fun updateEvents(events: List<TimetableEvent>) = eventDao.updateEvents(events)

    suspend fun deleteEvent(event: TimetableEvent) = eventDao.deleteEvent(event)

    suspend fun deleteEvents(events: List<TimetableEvent>) = eventDao.deleteEvents(events)

    suspend fun deleteEventById(eventId: String) = eventDao.deleteEventById(eventId)

    suspend fun deleteEventsByPackageTag(packageTag: String) = eventDao.deleteEventsByPackageTag(packageTag)

    suspend fun getEventById(eventId: String): TimetableEvent? = eventDao.getEventById(eventId)

    suspend fun getEventsByOriginSource(originSource: String): List<TimetableEvent> =
        eventDao.getEventsByOriginSource(originSource)

    suspend fun countEventsByPackageTag(packageTag: String): Int = eventDao.countEventsByPackageTag(packageTag)

    suspend fun getEventCount(): Int = eventDao.getEventCount()

    suspend fun deleteEventsByOriginSource(originSource: String) =
        eventDao.deleteEventsByOriginSource(originSource)

    suspend fun deleteUneditedEventsByOriginSource(originSource: String) =
        eventDao.deleteUneditedEventsByOriginSource(originSource)

    suspend fun getEventsByFeedKey(feedKey: String): List<TimetableEvent> =
        eventDao.getEventsByFeedKey(feedKey)

    suspend fun deleteUneditedEventsByFeedKey(feedKey: String) =
        eventDao.deleteUneditedEventsByFeedKey(feedKey)

    suspend fun deleteAllEvents() = eventDao.deleteAllEvents()
}

class HolidayRepository(private val holidayDao: AcademicHolidayDao) {
    fun getAllHolidays(): Flow<List<AcademicHoliday>> = holidayDao.getAllHolidays()

    suspend fun insertHoliday(holiday: AcademicHoliday) = holidayDao.insertHoliday(holiday)

    suspend fun insertHolidays(holidays: List<AcademicHoliday>) = holidayDao.insertHolidays(holidays)

    suspend fun updateHoliday(holiday: AcademicHoliday) = holidayDao.updateHoliday(holiday)

    suspend fun deleteHoliday(holiday: AcademicHoliday) = holidayDao.deleteHoliday(holiday)

    suspend fun deleteHolidayById(holidayId: String) = holidayDao.deleteHolidayById(holidayId)

    suspend fun deleteHolidaysByIds(holidayIds: List<String>) =
        holidayDao.deleteHolidaysByIds(holidayIds)

    suspend fun getHolidayByDate(date: String): AcademicHoliday? = holidayDao.getHolidayByDate(date)

    suspend fun getHolidaysByDateRange(startDate: String, endDate: String): List<AcademicHoliday> =
        holidayDao.getHolidaysByDateRange(startDate, endDate)

    suspend fun deleteAllHolidays() = holidayDao.deleteAllHolidays()
}

class TimetableChangeRepository(private val changeDao: TimetableChangeDao) {
    fun getAllChanges(): Flow<List<TimetableChange>> = changeDao.getAllChanges()

    suspend fun getAllChangesList(): List<TimetableChange> = changeDao.getAllChangesList()

    suspend fun replaceFeedChanges(feedKey: String, changes: List<TimetableChange>) {
        changeDao.deleteByFeedKey(feedKey)
        if (changes.isNotEmpty()) {
            changeDao.upsertAll(changes)
        }
    }

    suspend fun deleteByFeedKey(feedKey: String) = changeDao.deleteByFeedKey(feedKey)

    suspend fun deleteAll() = changeDao.deleteAll()
}
