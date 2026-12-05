package io.github.introbird.classtrack.data.repository

import io.github.introbird.classtrack.data.db.AssignmentDao
import io.github.introbird.classtrack.data.model.AssignmentItem
import kotlinx.coroutines.flow.Flow

class AssignmentRepository(private val assignmentDao: AssignmentDao) {

    fun getAssignmentsForSubjectAndDate(subjectKey: String, date: String): Flow<List<AssignmentItem>> =
        assignmentDao.getAssignmentsForSubjectAndDate(subjectKey, date)

    fun getAllAssignments(): Flow<List<AssignmentItem>> =
        assignmentDao.getAllAssignments()

    suspend fun insertAssignment(item: AssignmentItem) =
        assignmentDao.insertAssignment(item)

    suspend fun insertAssignments(items: List<AssignmentItem>) =
        assignmentDao.insertAssignments(items)

    suspend fun updateAssignment(item: AssignmentItem) =
        assignmentDao.updateAssignment(item)

    suspend fun updateAssignments(items: List<AssignmentItem>) =
        assignmentDao.updateAssignments(items)

    suspend fun deleteAssignment(item: AssignmentItem) =
        assignmentDao.deleteAssignment(item)

    suspend fun deleteAssignments(items: List<AssignmentItem>) =
        assignmentDao.deleteAssignments(items)
}
