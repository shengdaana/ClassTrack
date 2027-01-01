package io.github.introbird.classtrack

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import io.github.introbird.classtrack.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Hand-built SQL migration test verifying v6 -> v7 preserves all student data
 * and adds imported_event_details without relying on historical schema JSON files.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Migration6To7Test {

    @Test
    fun migrate6To7_preservesExistingTablesAndCreatesImportedEventDetails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "migration_6_7_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `timetable_events` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `subject` TEXT NOT NULL, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `eventType` TEXT NOT NULL, `isCancelled` INTEGER NOT NULL, `batch` TEXT, `originSource` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `seriesId` TEXT, `color` TEXT, `isEdited` INTEGER NOT NULL DEFAULT 0, `slotKey` TEXT, `tag` TEXT, `feedKey` TEXT, `examKind` TEXT, PRIMARY KEY(`id`))"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `assignments` (`id` TEXT NOT NULL, `subjectKey` TEXT NOT NULL, `subject` TEXT NOT NULL, `date` TEXT NOT NULL, `text` TEXT NOT NULL, `isDone` INTEGER NOT NULL, `teacher` TEXT, `deadline` TEXT, `attachments` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `personal_reminders` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `notes` TEXT, `date` TEXT NOT NULL, `time` TEXT NOT NULL, `repeatRule` TEXT NOT NULL, `isReminderEnabled` INTEGER NOT NULL DEFAULT 1, `isDone` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `academic_holidays` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, PRIMARY KEY(`id`))"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `timetable_changes` (`id` TEXT NOT NULL, `changeId` TEXT NOT NULL, `programId` TEXT NOT NULL, `feedKey` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `action` TEXT NOT NULL, `subject` TEXT, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `eventTypeName` TEXT, `color` TEXT, `batch` TEXT, `note` TEXT, `tag` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val dbV6 = helper.writableDatabase
        dbV6.insert(
            "timetable_events",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
                put("id", "ev-1")
                put("date", "2026-11-20")
                put("startTime", "09:00")
                put("endTime", "10:00")
                put("subject", "Anatomy")
                put("eventType", "LECTURE")
                put("isCancelled", 0)
                put("createdAt", 100L)
                put("updatedAt", 100L)
                put("isEdited", 1)
            }
        )
        dbV6.insert(
            "assignments",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
                put("id", "as-1")
                put("subjectKey", "anatomy")
                put("subject", "Anatomy")
                put("date", "2026-11-20")
                put("text", "Read notes")
                put("isDone", 0)
                put("attachments", "")
                put("createdAt", 100L)
                put("updatedAt", 100L)
            }
        )
        dbV6.insert(
            "personal_reminders",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
                put("id", "rem-1")
                put("title", "Library book")
                put("date", "2026-11-21")
                put("time", "16:00")
                put("repeatRule", "NONE")
                put("isReminderEnabled", 1)
                put("isDone", 0)
                put("createdAt", 100L)
                put("updatedAt", 100L)
            }
        )

        AppDatabase.MIGRATION_6_7.migrate(dbV6)

        // Verify existing rows survived intact
        dbV6.query("SELECT subject, isEdited FROM timetable_events WHERE id = ?", arrayOf("ev-1")).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Anatomy", c.getString(0))
            assertEquals(1, c.getInt(1))
        }
        dbV6.query("SELECT text FROM assignments WHERE id = ?", arrayOf("as-1")).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Read notes", c.getString(0))
        }
        dbV6.query("SELECT title FROM personal_reminders WHERE id = ?", arrayOf("rem-1")).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Library book", c.getString(0))
        }

        // Verify new table accepts bound inserts/queries
        dbV6.insert(
            "imported_event_details",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
                put("date", "2026-11-20")
                put("normalizedSubject", "anatomy")
                put("displaySubject", "Anatomy")
                put("topic", "Cranial nerves")
                put("faculty", "Dr. Rao")
                put("venue", "LH-1")
                put("importedAt", 200L)
            }
        )
        dbV6.query(
            "SELECT topic, faculty, venue FROM imported_event_details WHERE date = ? AND normalizedSubject = ?",
            arrayOf("2026-11-20", "anatomy")
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Cranial nerves", c.getString(0))
            assertEquals("Dr. Rao", c.getString(1))
            assertEquals("LH-1", c.getString(2))
        }

        dbV6.close()
        context.deleteDatabase(dbName)
    }
}
