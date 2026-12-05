package io.github.introbird.classtrack.data.repository

import io.github.introbird.classtrack.data.db.PersonalReminderDao
import io.github.introbird.classtrack.data.model.PersonalReminder
import kotlinx.coroutines.flow.Flow

class PersonalReminderRepository(private val dao: PersonalReminderDao) {
    fun getAllReminders(): Flow<List<PersonalReminder>> = dao.getAllReminders()

    suspend fun getAllRemindersList(): List<PersonalReminder> = dao.getAllRemindersList()

    suspend fun insertReminder(reminder: PersonalReminder) = dao.insertReminder(reminder)

    suspend fun updateReminder(reminder: PersonalReminder) = dao.updateReminder(reminder)

    suspend fun deleteReminder(reminder: PersonalReminder) = dao.deleteReminder(reminder)

    suspend fun deleteReminderById(reminderId: String) = dao.deleteReminderById(reminderId)

    suspend fun deleteAllReminders() = dao.deleteAllReminders()
}
