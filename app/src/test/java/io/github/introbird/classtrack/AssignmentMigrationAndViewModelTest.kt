package io.github.introbird.classtrack

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AssignmentMigrationAndViewModelTest {

    private fun readColumnNames(db: SupportSQLiteDatabase, table: String): Set<String> {
        val cols = mutableSetOf<String>()
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                cols.add(cursor.getString(nameIdx))
            }
        }
        return cols
    }

    private fun readIndexNames(db: SupportSQLiteDatabase, table: String): Set<String> {
        val indices = mutableSetOf<String>()
        db.query("PRAGMA index_list(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                indices.add(cursor.getString(nameIdx))
            }
        }
        return indices
    }

    @Test
    fun migration1To2PreservesExistingEventsAndHolidaysAndAddsSeriesColumns() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "test_migration_1_2.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create version 1 SQLite database manually (before seriesId and color existed)
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `timetable_events` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `subject` TEXT NOT NULL, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `eventType` TEXT NOT NULL, `originSource` TEXT NOT NULL, `packageTag` TEXT, `isCancelled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_date` ON `timetable_events` (`date`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_startTime` ON `timetable_events` (`startTime`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_originSource` ON `timetable_events` (`originSource`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_packageTag` ON `timetable_events` (`packageTag`)")
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `academic_holidays` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `holidayName` TEXT NOT NULL, `holidayType` TEXT NOT NULL, `isRecurring` INTEGER NOT NULL, `notes` TEXT, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL(
                """
                INSERT INTO timetable_events
                (id, date, startTime, endTime, subject, topic, faculty, venue, eventType, originSource, packageTag, isCancelled, createdAt, updatedAt)
                VALUES
                ('ev-v1', '2026-11-10', '09:00', '10:00', 'Anatomy', 'Thorax', 'Dr Sen', 'Hall A', 'LECTURE', 'MANUAL', NULL, 0, 900, 900)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO academic_holidays
                (id, date, holidayName, holidayType, isRecurring, notes)
                VALUES
                ('hol-v1', '2026-10-02', 'Gandhi Jayanti', 'NATIONAL', 1, NULL)
                """.trimIndent()
            )
            sqlite.execSQL("PRAGMA user_version = 1")
        } finally {
            sqlite.close()
        }

        // Run MIGRATION_1_2 directly via SupportSQLiteOpenHelper and assert v2 columns, indices, and rows
        var migrationRan = false
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        error("Unexpected onCreate when migrating v1 -> v2")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        assertEquals(1, oldVersion)
                        assertEquals(2, newVersion)
                        AppDatabase.MIGRATION_1_2.migrate(db)
                        migrationRan = true
                    }
                })
                .build()
        )
        try {
            val migratedDb = openHelper.writableDatabase
            assertTrue(migrationRan)

            val cols = readColumnNames(migratedDb, "timetable_events")
            assertTrue("seriesId" in cols)
            assertTrue("color" in cols)
            assertTrue("index_timetable_events_seriesId" in readIndexNames(migratedDb, "timetable_events"))

            migratedDb.query("SELECT id, subject, seriesId, color FROM timetable_events").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("ev-v1", cursor.getString(0))
                assertEquals("Anatomy", cursor.getString(1))
                assertTrue(cursor.isNull(2))
                assertTrue(cursor.isNull(3))
            }
            migratedDb.query("SELECT id, holidayName FROM academic_holidays").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("hol-v1", cursor.getString(0))
                assertEquals("Gandhi Jayanti", cursor.getString(1))
            }
        } finally {
            openHelper.close()
        }

        // Open with Room (no destructive fallback) so migrations 2->5 and schema validation run
        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()
        try {
            val events = roomDb.timetableEventDao().getAllEvents().first()
            assertEquals(1, events.size)
            assertEquals("ev-v1", events[0].id)
            assertEquals("Anatomy", events[0].subject)
            assertNull(events[0].seriesId)
            assertNull(events[0].color)
            assertFalse(events[0].isEdited)

            val holidays = roomDb.academicHolidayDao().getAllHolidays().first()
            assertEquals(1, holidays.size)
            assertEquals("Gandhi Jayanti", holidays[0].holidayName)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migration2To3PreservesExistingEventsAndHolidaysAndValidatesSchema() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "test_migration_2_3.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create version 2 SQLite database manually with existing event and holiday rows
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `timetable_events` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `subject` TEXT NOT NULL, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `seriesId` TEXT, `color` TEXT, `eventType` TEXT NOT NULL, `originSource` TEXT NOT NULL, `packageTag` TEXT, `isCancelled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_date` ON `timetable_events` (`date`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_startTime` ON `timetable_events` (`startTime`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_originSource` ON `timetable_events` (`originSource`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_packageTag` ON `timetable_events` (`packageTag`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_seriesId` ON `timetable_events` (`seriesId`)")
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `academic_holidays` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `holidayName` TEXT NOT NULL, `holidayType` TEXT NOT NULL, `isRecurring` INTEGER NOT NULL, `notes` TEXT, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL(
                """
                INSERT INTO timetable_events
                (id, date, startTime, endTime, subject, topic, faculty, venue, seriesId, color, eventType, originSource, packageTag, isCancelled, createdAt, updatedAt)
                VALUES
                ('ev-v2', '2026-11-14', '08:00', '09:00', 'Microbiology', 'Bacteriology', 'Dr Rao', 'Lecture Gallery 1/2', 'microbiology|SAT|08:00', '#EAB308', 'LECTURE', 'BUILTIN_TIMETABLE', 'H1_2026-27', 0, 1000, 1000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO academic_holidays
                (id, date, holidayName, holidayType, isRecurring, notes)
                VALUES
                ('hol-v2', '2026-12-25', 'Christmas', 'ACADEMIC', 1, 'Winter break')
                """.trimIndent()
            )
            sqlite.execSQL("PRAGMA user_version = 2")
        } finally {
            sqlite.close()
        }

        // Run MIGRATION_2_3 directly via SupportSQLiteOpenHelper and assert assignments table + preserved rows
        var migrationRan = false
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        error("Unexpected onCreate when migrating v2 -> v3")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        assertEquals(2, oldVersion)
                        assertEquals(3, newVersion)
                        AppDatabase.MIGRATION_2_3.migrate(db)
                        migrationRan = true
                    }
                })
                .build()
        )
        try {
            val migratedDb = openHelper.writableDatabase
            assertTrue(migrationRan)

            val assignmentCols = readColumnNames(migratedDb, "assignments")
            assertEquals(
                setOf(
                    "id",
                    "subjectKey",
                    "subject",
                    "date",
                    "text",
                    "isDone",
                    "teacher",
                    "deadline",
                    "attachments",
                    "createdAt",
                    "updatedAt"
                ),
                assignmentCols
            )
            val assignmentIndices = readIndexNames(migratedDb, "assignments")
            assertTrue("index_assignments_subjectKey" in assignmentIndices)
            assertTrue("index_assignments_date" in assignmentIndices)

            migratedDb.query("SELECT id, subject, seriesId, color FROM timetable_events").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("ev-v2", cursor.getString(0))
                assertEquals("Microbiology", cursor.getString(1))
                assertEquals("microbiology|SAT|08:00", cursor.getString(2))
                assertEquals("#EAB308", cursor.getString(3))
            }
            migratedDb.query("SELECT id, holidayName FROM academic_holidays").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("hol-v2", cursor.getString(0))
                assertEquals("Christmas", cursor.getString(1))
            }
        } finally {
            openHelper.close()
        }

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()

        try {
            val events = roomDb.timetableEventDao().getAllEvents().first()
            assertEquals(1, events.size)
            assertEquals("ev-v2", events[0].id)
            assertEquals("Microbiology", events[0].subject)
            assertEquals("microbiology|SAT|08:00", events[0].seriesId)
            assertEquals("#EAB308", events[0].color)
            assertFalse(events[0].isEdited)
            assertNull(events[0].tag)
            assertNull(events[0].feedKey)

            val holidays = roomDb.academicHolidayDao().getAllHolidays().first()
            assertEquals(1, holidays.size)
            assertEquals("Christmas", holidays[0].holidayName)

            // Verify assignments table accepts insert/query/update/delete
            val assignment = AssignmentItem(
                id = "asg-1",
                subjectKey = AssignmentItem.normalizeSubjectKey("  Microbiology "),
                subject = "Microbiology",
                date = "2026-11-14",
                text = "Revise Gram staining notes"
            )
            roomDb.assignmentDao().insertAssignment(assignment)

            val loaded = roomDb.assignmentDao()
                .getAssignmentsForSubjectAndDate("microbiology", "2026-11-14")
                .first()
            assertEquals(1, loaded.size)
            assertEquals("Revise Gram staining notes", loaded[0].text)
            assertFalse(loaded[0].isDone)

            roomDb.assignmentDao().updateAssignment(loaded[0].copy(isDone = true))
            val updated = roomDb.assignmentDao().getAllAssignments().first()
            assertTrue(updated[0].isDone)

            roomDb.assignmentDao().deleteAssignment(updated[0])
            val afterDelete = roomDb.assignmentDao().getAllAssignments().first()
            assertTrue(afterDelete.isEmpty())
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun scheduleViewModelPropagatesStartTimeAndReturnToDetailAfterEdit() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ScheduleViewModel(app)

        val date = LocalDate.of(2026, 11, 14)
        vm.openAddEvent(date = date, startTime = "14:30", eventType = EventType.PRACTICAL)
        assertEquals("14:30", vm.uiState.value.initialStartTimeForAdd)
        assertTrue(vm.uiState.value.isAddEditSheetOpen)
        vm.closeAddEditSheet()
        assertNull(vm.uiState.value.initialStartTimeForAdd)

        val sampleEvent = TimetableEvent(
            id = "detail-1",
            date = "2026-11-14",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pathology",
            seriesId = "pathology|SAT|08:00",
            color = "#EF6C00"
        )
        vm.openClassDetail(sampleEvent)
        assertTrue(vm.uiState.value.isClassDetailSheetOpen)
        assertEquals("detail-1", vm.uiState.value.selectedClassIdForDetail)

        vm.openEditFromClassDetail(sampleEvent)
        assertFalse(vm.uiState.value.isClassDetailSheetOpen)
        assertTrue(vm.uiState.value.isAddEditSheetOpen)
        assertTrue(vm.uiState.value.returnToDetailAfterEdit)

        // Closing or saving edit returns to the ClassDetailSheet
        vm.closeAddEditSheet()
        assertFalse(vm.uiState.value.isAddEditSheetOpen)
        assertTrue(vm.uiState.value.isClassDetailSheetOpen)
        assertFalse(vm.uiState.value.returnToDetailAfterEdit)
    }
}
