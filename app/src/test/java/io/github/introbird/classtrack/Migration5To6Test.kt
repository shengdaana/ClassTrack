package io.github.introbird.classtrack

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.EventType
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Migration5To6Test {

    private fun readColumnMeta(db: SupportSQLiteDatabase, table: String): Map<String, Pair<Int, String?>> {
        val cols = mutableMapOf<String, Pair<Int, String?>>()
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val notNullIdx = cursor.getColumnIndexOrThrow("notnull")
            val dfltIdx = cursor.getColumnIndexOrThrow("dflt_value")
            while (cursor.moveToNext()) {
                cols[cursor.getString(nameIdx)] =
                    cursor.getInt(notNullIdx) to cursor.getString(dfltIdx)
            }
        }
        return cols
    }

    private fun readExplicitIndices(db: SupportSQLiteDatabase, table: String): Set<String> {
        val indices = mutableSetOf<String>()
        db.query("PRAGMA index_list(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                val indexName = cursor.getString(nameIdx)
                if (!indexName.startsWith("sqlite_autoindex_")) {
                    indices.add(indexName)
                }
            }
        }
        return indices
    }

    @Test
    fun migration5To6AddsExamKindMovesPersonalRemindersAndValidatesSchema() = runBlocking {
        val dbName = "migration_5_6_test.db"
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create version 5 SQLite database manually from v4 DDL + MIGRATION_4_5
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `timetable_events` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `subject` TEXT NOT NULL, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `seriesId` TEXT, `color` TEXT, `eventType` TEXT NOT NULL, `originSource` TEXT NOT NULL, `packageTag` TEXT, `isCancelled` INTEGER NOT NULL, `isEdited` INTEGER NOT NULL DEFAULT 0, `slotKey` TEXT, `tag` TEXT DEFAULT NULL, `feedKey` TEXT DEFAULT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_date` ON `timetable_events` (`date`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_startTime` ON `timetable_events` (`startTime`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_originSource` ON `timetable_events` (`originSource`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_packageTag` ON `timetable_events` (`packageTag`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_seriesId` ON `timetable_events` (`seriesId`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_events_feedKey` ON `timetable_events` (`feedKey`)")

            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `academic_holidays` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `holidayName` TEXT NOT NULL, `holidayType` TEXT NOT NULL, `isRecurring` INTEGER NOT NULL, `notes` TEXT, PRIMARY KEY(`id`))"
            )

            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `assignments` (`id` TEXT NOT NULL, `subjectKey` TEXT NOT NULL, `subject` TEXT NOT NULL, `date` TEXT NOT NULL, `text` TEXT NOT NULL, `isDone` INTEGER NOT NULL, `teacher` TEXT, `deadline` TEXT, `attachments` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assignments_subjectKey` ON `assignments` (`subjectKey`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assignments_date` ON `assignments` (`date`)")

            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `timetable_changes` (`id` TEXT NOT NULL, `changeId` TEXT NOT NULL, `programId` TEXT NOT NULL, `feedKey` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `action` TEXT NOT NULL, `subject` TEXT, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `eventTypeName` TEXT, `color` TEXT, `batch` TEXT, `note` TEXT, `tag` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_changes_date` ON `timetable_changes` (`date`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_changes_startTime` ON `timetable_changes` (`startTime`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_changes_programId` ON `timetable_changes` (`programId`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_changes_feedKey` ON `timetable_changes` (`feedKey`)")

            sqlite.execSQL(
                """
                INSERT INTO timetable_events
                (id, date, startTime, endTime, subject, topic, faculty, venue, seriesId, color, eventType, originSource, packageTag, isCancelled, isEdited, slotKey, tag, feedKey, createdAt, updatedAt)
                VALUES
                ('cls-v5', '2027-03-10', '09:00', '10:00', 'Physics', 'Waves', 'Prof. Ray', 'Room 202', 'physics|WED|09:00', '#1E88E5', 'LECTURE', 'MANUAL', 'ClassA', 0, 1, 'slot-1', 'lab', 'feed-1', 1000, 1050),
                ('exam-v5', '2027-03-15', '10:00', '12:00', 'Mathematics', ?, NULL, 'Hall A', NULL, NULL, 'EXAM', 'FA_FEED', NULL, 0, 0, NULL, NULL, 'fa|url', 1000, 1000),
                ('pers-v5', '2027-03-12', '18:30', '19:30', 'Return library books', 'Room 12', NULL, 'Central Library', NULL, NULL, 'PERSONAL', 'MANUAL', NULL, 0, 0, NULL, NULL, NULL, 1100, 1200),
                ('pers-v5-done', '2027-03-13', '08:15', '08:45', 'Submit lab form', NULL, NULL, 'Admin Desk', NULL, NULL, 'PERSONAL', 'MANUAL', NULL, 1, 0, NULL, NULL, NULL, 1300, 1400)
                """.trimIndent(),
                arrayOf<Any?>("Midterm\nCalculus")
            )
            sqlite.execSQL(
                """
                INSERT INTO academic_holidays
                (id, date, holidayName, holidayType, isRecurring, notes)
                VALUES
                ('hol-v5', '2027-03-25', 'Spring Break', 'ACADEMIC', 0, 'Campus closed')
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO assignments
                (id, subjectKey, subject, date, text, isDone, teacher, deadline, attachments, createdAt, updatedAt)
                VALUES
                ('asg-v5', 'physics', 'Physics', '2027-03-10', 'Complete lab sheet', 0, 'Prof. Ray', '2027-03-14', '', 1000, 1000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO timetable_changes
                (id, changeId, programId, feedKey, date, startTime, endTime, action, subject, topic, faculty, venue, eventTypeName, color, batch, note, tag, updatedAt)
                VALUES
                ('chg-v5', 'c1', 'ClassA', 'changes|url', '2027-03-11', '11:00', '12:00', 'replace', 'Chemistry', 'Acids', 'Dr. Lin', 'Room 101', 'LECTURE', '#43A047', 'A1', 'Room swap', 'updated', 1500)
                """.trimIndent()
            )
            sqlite.execSQL("PRAGMA user_version = 5")
        } finally {
            sqlite.close()
        }

        // Run real MIGRATION_5_6 via SupportSQLiteOpenHelper and verify schema + migrated data
        var migrationRan = false
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        error("Unexpected onCreate when migrating v5 -> v6")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        assertEquals(5, oldVersion)
                        assertEquals(6, newVersion)
                        AppDatabase.MIGRATION_5_6.migrate(db)
                        migrationRan = true
                    }
                })
                .build()
        )
        try {
            val migratedDb = openHelper.writableDatabase
            assertTrue(migrationRan)

            val eventCols = readColumnMeta(migratedDb, "timetable_events")
            assertTrue("examKind" in eventCols)
            assertEquals(0 to "NULL", eventCols["examKind"])

            assertEquals(
                setOf(
                    "index_timetable_events_date",
                    "index_timetable_events_startTime",
                    "index_timetable_events_originSource",
                    "index_timetable_events_packageTag",
                    "index_timetable_events_seriesId",
                    "index_timetable_events_feedKey"
                ),
                readExplicitIndices(migratedDb, "timetable_events")
            )
            assertEquals(
                setOf("index_assignments_subjectKey", "index_assignments_date"),
                readExplicitIndices(migratedDb, "assignments")
            )
            assertEquals(
                setOf(
                    "index_timetable_changes_date",
                    "index_timetable_changes_startTime",
                    "index_timetable_changes_programId",
                    "index_timetable_changes_feedKey"
                ),
                readExplicitIndices(migratedDb, "timetable_changes")
            )

            val reminderCols = readColumnMeta(migratedDb, "personal_reminders")
            assertEquals(
                setOf("id", "title", "notes", "date", "time", "repeatRule", "isReminderEnabled", "isDone", "createdAt", "updatedAt"),
                reminderCols.keys
            )
            assertEquals(1 to "1", reminderCols["isReminderEnabled"])
            assertEquals(1 to "0", reminderCols["isDone"])
            assertEquals(
                setOf("index_personal_reminders_date", "index_personal_reminders_time"),
                readExplicitIndices(migratedDb, "personal_reminders")
            )

            for (table in listOf("timetable_events", "academic_holidays", "assignments", "timetable_changes", "personal_reminders")) {
                migratedDb.query("PRAGMA foreign_key_list(`$table`)").use { cursor ->
                    assertEquals(0, cursor.count)
                }
            }
            migratedDb.query("PRAGMA foreign_key_check").use { cursor ->
                assertEquals(0, cursor.count)
            }

            migratedDb.query("SELECT id, subject, topic, faculty, venue, isEdited, examKind FROM timetable_events ORDER BY id").use { cursor ->
                assertEquals(2, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("cls-v5", cursor.getString(0))
                assertEquals("Physics", cursor.getString(1))
                assertEquals("Waves", cursor.getString(2))
                assertEquals("Prof. Ray", cursor.getString(3))
                assertEquals("Room 202", cursor.getString(4))
                assertEquals(1, cursor.getInt(5))
                assertTrue(cursor.isNull(6))

                assertTrue(cursor.moveToNext())
                assertEquals("exam-v5", cursor.getString(0))
                assertEquals("Mathematics", cursor.getString(1))
                assertEquals("Midterm\nCalculus", cursor.getString(2))
                assertTrue(cursor.isNull(3))
                assertEquals("Hall A", cursor.getString(4))
                assertEquals(0, cursor.getInt(5))
                assertTrue(cursor.isNull(6))
            }

            migratedDb.query("SELECT id, title, notes, date, time, repeatRule, isReminderEnabled, isDone, createdAt, updatedAt FROM personal_reminders ORDER BY id").use { cursor ->
                assertEquals(2, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("pers-v5", cursor.getString(0))
                assertEquals("Return library books", cursor.getString(1))
                assertEquals("Room 12 · Central Library", cursor.getString(2))
                assertEquals("2027-03-12", cursor.getString(3))
                assertEquals("18:30", cursor.getString(4))
                assertEquals("NONE", cursor.getString(5))
                assertEquals(1, cursor.getInt(6))
                assertEquals(0, cursor.getInt(7))
                assertEquals(1100L, cursor.getLong(8))
                assertEquals(1200L, cursor.getLong(9))

                assertTrue(cursor.moveToNext())
                assertEquals("pers-v5-done", cursor.getString(0))
                assertEquals("Submit lab form", cursor.getString(1))
                assertEquals("Admin Desk", cursor.getString(2))
                assertEquals("2027-03-13", cursor.getString(3))
                assertEquals("08:15", cursor.getString(4))
                assertEquals("NONE", cursor.getString(5))
                assertEquals(1, cursor.getInt(6))
                assertEquals(1, cursor.getInt(7))
                assertEquals(1300L, cursor.getLong(8))
                assertEquals(1400L, cursor.getLong(9))
            }

            migratedDb.query("SELECT holidayName FROM academic_holidays").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("Spring Break", cursor.getString(0))
            }
            migratedDb.query("SELECT text FROM assignments").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("Complete lab sheet", cursor.getString(0))
            }
            migratedDb.query("SELECT subject, note FROM timetable_changes").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("Chemistry", cursor.getString(0))
                assertEquals("Room swap", cursor.getString(1))
            }
        } finally {
            openHelper.close()
        }

        // Open through Room (all migrations, no destructive fallback) so Room's own schema validation runs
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
            assertEquals(2, events.size)
            assertTrue(events.none { it.eventType == EventType.PERSONAL })
            val cls = events.first { it.id == "cls-v5" }
            assertEquals("Physics", cls.subject)
            assertEquals("Waves", cls.topic)
            assertEquals("Prof. Ray", cls.faculty)
            assertEquals("Room 202", cls.venue)
            assertTrue(cls.isEdited)
            assertNull(cls.examKind)
            val exam = events.first { it.id == "exam-v5" }
            assertEquals("Mathematics", exam.subject)
            assertNull(exam.examKind)

            val holidays = roomDb.academicHolidayDao().getAllHolidays().first()
            assertEquals(1, holidays.size)
            assertEquals("Spring Break", holidays[0].holidayName)

            val assignments = roomDb.assignmentDao().getAllAssignments().first()
            assertEquals(1, assignments.size)
            assertEquals("Complete lab sheet", assignments[0].text)

            val changes = roomDb.timetableChangeDao().getAllChanges().first()
            assertEquals(1, changes.size)
            assertEquals("Chemistry", changes[0].subject)

            val reminders = roomDb.personalReminderDao().getAllReminders().first().associateBy { it.id }
            assertEquals(2, reminders.size)
            val activeReminder = reminders.getValue("pers-v5")
            assertEquals("Return library books", activeReminder.title)
            assertEquals("Room 12 · Central Library", activeReminder.notes)
            assertEquals("2027-03-12", activeReminder.date)
            assertEquals("18:30", activeReminder.time)
            assertEquals("NONE", activeReminder.repeatRule)
            assertTrue(activeReminder.isReminderEnabled)
            assertFalse(activeReminder.isDone)

            val doneReminder = reminders.getValue("pers-v5-done")
            assertEquals("Submit lab form", doneReminder.title)
            assertEquals("Admin Desk", doneReminder.notes)
            assertTrue(doneReminder.isReminderEnabled)
            assertTrue(doneReminder.isDone)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
