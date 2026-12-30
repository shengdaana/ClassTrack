package io.github.introbird.classtrack

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.TimetableChange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GroupBRoomMigrationTest {

    @Test
    fun migration4To5PreservesExistingEventsAndCreatesTimetableChangesTable() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_4_5.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create version 4 SQLite database manually matching entities + MIGRATION_3_4
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `timetable_events` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `subject` TEXT NOT NULL, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `seriesId` TEXT, `color` TEXT, `eventType` TEXT NOT NULL, `originSource` TEXT NOT NULL, `packageTag` TEXT, `isCancelled` INTEGER NOT NULL, `isEdited` INTEGER NOT NULL DEFAULT 0, `slotKey` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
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
                "CREATE TABLE IF NOT EXISTS `assignments` (`id` TEXT NOT NULL, `subjectKey` TEXT NOT NULL, `subject` TEXT NOT NULL, `date` TEXT NOT NULL, `text` TEXT NOT NULL, `isDone` INTEGER NOT NULL, `teacher` TEXT, `deadline` TEXT, `attachments` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assignments_subjectKey` ON `assignments` (`subjectKey`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assignments_date` ON `assignments` (`date`)")
            sqlite.execSQL(
                """
                INSERT INTO timetable_events
                (id, date, startTime, endTime, subject, topic, faculty, venue, seriesId, color, eventType, originSource, packageTag, isCancelled, isEdited, slotKey, createdAt, updatedAt)
                VALUES
                ('ev-v4', '2026-11-16', '08:00', '09:00', 'Microbiology', 'Bacteriology', 'Dr Rao', NULL, 'micro|MON|08:00', '#EAB308', 'LECTURE', 'FEED_TIMETABLE', 'prog_1', 0, 1, 'feed|ev-v4', 1000, 1000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO academic_holidays
                (id, date, holidayName, holidayType, isRecurring, notes)
                VALUES
                ('hol-v4', '2026-12-25', 'Christmas', 'ACADEMIC', 1, 'Winter break')
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO assignments
                (id, subjectKey, subject, date, text, isDone, teacher, deadline, attachments, createdAt, updatedAt)
                VALUES
                ('asg-v4', 'microbiology', 'Microbiology', '2026-11-16', 'Prepare smear', 0, 'Dr Rao', '2026-11-20', '', 1000, 1000)
                """.trimIndent()
            )
            sqlite.execSQL("PRAGMA user_version = 4")
        } finally {
            sqlite.close()
        }

        // Run MIGRATION_4_5 directly via SupportSQLiteOpenHelper and assert v5 schema + preserved rows
        var migrationRan = false
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        error("Unexpected onCreate when migrating v4 -> v5")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        assertEquals(4, oldVersion)
                        assertEquals(5, newVersion)
                        AppDatabase.MIGRATION_4_5.migrate(db)
                        migrationRan = true
                    }
                })
                .build()
        )
        try {
            val migratedDb = openHelper.writableDatabase
            assertTrue(migrationRan)

            val eventCols = mutableMapOf<String, Pair<Int, String?>>()
            migratedDb.query("PRAGMA table_info(`timetable_events`)").use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow("name")
                val notNullIdx = cursor.getColumnIndexOrThrow("notnull")
                val dfltIdx = cursor.getColumnIndexOrThrow("dflt_value")
                while (cursor.moveToNext()) {
                    eventCols[cursor.getString(nameIdx)] =
                        cursor.getInt(notNullIdx) to cursor.getString(dfltIdx)
                }
            }
            assertEquals(1 to "0", eventCols["isEdited"])
            assertEquals(0 to "NULL", eventCols["tag"])
            assertEquals(0 to "NULL", eventCols["feedKey"])

            val eventIndices = mutableSetOf<String>()
            migratedDb.query("PRAGMA index_list(`timetable_events`)").use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) {
                    eventIndices.add(cursor.getString(nameIdx))
                }
            }
            assertTrue("index_timetable_events_feedKey" in eventIndices)

            val changeCols = mutableSetOf<String>()
            migratedDb.query("PRAGMA table_info(`timetable_changes`)").use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) {
                    changeCols.add(cursor.getString(nameIdx))
                }
            }
            assertEquals(
                setOf(
                    "id",
                    "changeId",
                    "programId",
                    "feedKey",
                    "date",
                    "startTime",
                    "endTime",
                    "action",
                    "subject",
                    "topic",
                    "faculty",
                    "venue",
                    "eventTypeName",
                    "color",
                    "batch",
                    "note",
                    "tag",
                    "updatedAt"
                ),
                changeCols
            )
            val changeIndices = mutableSetOf<String>()
            migratedDb.query("PRAGMA index_list(`timetable_changes`)").use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) {
                    val indexName = cursor.getString(nameIdx)
                    if (!indexName.startsWith("sqlite_autoindex_")) {
                        changeIndices.add(indexName)
                    }
                }
            }
            assertEquals(
                setOf(
                    "index_timetable_changes_date",
                    "index_timetable_changes_startTime",
                    "index_timetable_changes_programId",
                    "index_timetable_changes_feedKey"
                ),
                changeIndices
            )

            migratedDb.query("SELECT id, subject, isEdited, tag, feedKey FROM timetable_events").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("ev-v4", cursor.getString(0))
                assertEquals("Microbiology", cursor.getString(1))
                assertEquals(1, cursor.getInt(2))
                assertTrue(cursor.isNull(3))
                assertTrue(cursor.isNull(4))
            }
            migratedDb.query("SELECT COUNT(*) FROM academic_holidays").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            migratedDb.query("SELECT COUNT(*) FROM assignments").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        } finally {
            openHelper.close()
        }

        // Open the migrated file with Room (all migrations, no destructive fallback) so Room's own schema validation runs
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
            assertEquals("ev-v4", events[0].id)
            assertTrue(events[0].isEdited)
            assertNull(events[0].tag)
            assertNull(events[0].feedKey)

            val holidays = roomDb.academicHolidayDao().getAllHolidays().first()
            assertEquals(1, holidays.size)
            assertEquals("Christmas", holidays[0].holidayName)

            val assignments = roomDb.assignmentDao().getAllAssignments().first()
            assertEquals(1, assignments.size)
            assertEquals("Prepare smear", assignments[0].text)

            val change = TimetableChange(
                id = "changes|url:test|c1",
                changeId = "c1",
                programId = "prog_1",
                feedKey = "changes|url:test",
                date = "2026-11-16",
                startTime = "08:00",
                endTime = "09:00",
                action = TimetableChange.ACTION_REPLACE,
                subject = "Pathology",
                batch = "H1",
                note = "Swap"
            )
            roomDb.timetableChangeDao().upsertAll(listOf(change))
            val loaded = roomDb.timetableChangeDao().getAllChanges().first()
            assertEquals(1, loaded.size)
            assertEquals("Pathology", loaded[0].subject)

            roomDb.timetableChangeDao().deleteByFeedKey("changes|url:test")
            assertTrue(roomDb.timetableChangeDao().getAllChanges().first().isEmpty())
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
