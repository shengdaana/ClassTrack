package io.github.introbird.classtrack.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.ImportedEventDetail
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.data.model.TimetableChange
import io.github.introbird.classtrack.data.model.TimetableEvent

@Database(
    entities = [
        TimetableEvent::class,
        AcademicHoliday::class,
        AssignmentItem::class,
        TimetableChange::class,
        PersonalReminder::class,
        ImportedEventDetail::class
    ],
    version = 7,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun timetableEventDao(): TimetableEventDao
    abstract fun academicHolidayDao(): AcademicHolidayDao
    abstract fun assignmentDao(): AssignmentDao
    abstract fun timetableChangeDao(): TimetableChangeDao
    abstract fun personalReminderDao(): PersonalReminderDao
    abstract fun importedEventDetailDao(): ImportedEventDetailDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timetable_events ADD COLUMN seriesId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE timetable_events ADD COLUMN color TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_timetable_events_seriesId ON timetable_events (seriesId)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `assignments` (`id` TEXT NOT NULL, `subjectKey` TEXT NOT NULL, `subject` TEXT NOT NULL, `date` TEXT NOT NULL, `text` TEXT NOT NULL, `isDone` INTEGER NOT NULL, `teacher` TEXT, `deadline` TEXT, `attachments` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assignments_subjectKey` ON `assignments` (`subjectKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assignments_date` ON `assignments` (`date`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timetable_events ADD COLUMN isEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE timetable_events ADD COLUMN slotKey TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timetable_events ADD COLUMN tag TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE timetable_events ADD COLUMN feedKey TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_timetable_events_feedKey ON timetable_events (feedKey)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `timetable_changes` (`id` TEXT NOT NULL, `changeId` TEXT NOT NULL, `programId` TEXT NOT NULL, `feedKey` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `action` TEXT NOT NULL, `subject` TEXT, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `eventTypeName` TEXT, `color` TEXT, `batch` TEXT, `note` TEXT, `tag` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_changes_date` ON `timetable_changes` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_changes_startTime` ON `timetable_changes` (`startTime`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_changes_programId` ON `timetable_changes` (`programId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timetable_changes_feedKey` ON `timetable_changes` (`feedKey`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timetable_events ADD COLUMN examKind TEXT DEFAULT NULL")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `personal_reminders` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `notes` TEXT, `date` TEXT NOT NULL, `time` TEXT NOT NULL, `repeatRule` TEXT NOT NULL, `isReminderEnabled` INTEGER NOT NULL DEFAULT 1, `isDone` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_reminders_date` ON `personal_reminders` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_reminders_time` ON `personal_reminders` (`time`)")
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `personal_reminders` (
                        `id`, `title`, `notes`, `date`, `time`, `repeatRule`, `isReminderEnabled`, `isDone`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        `id`,
                        `subject`,
                        CASE
                            WHEN `topic` IS NOT NULL AND TRIM(`topic`) != '' AND `venue` IS NOT NULL AND TRIM(`venue`) != '' THEN `topic` || ' · ' || `venue`
                            WHEN `topic` IS NOT NULL AND TRIM(`topic`) != '' THEN `topic`
                            WHEN `venue` IS NOT NULL AND TRIM(`venue`) != '' THEN `venue`
                            ELSE NULL
                        END,
                        `date`,
                        `startTime`,
                        'NONE',
                        1,
                        `isCancelled`,
                        `createdAt`,
                        `updatedAt`
                    FROM `timetable_events`
                    WHERE `eventType` = 'PERSONAL'
                    """.trimIndent()
                )
                db.execSQL("DELETE FROM `timetable_events` WHERE `eventType` = 'PERSONAL'")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `imported_event_details` (`date` TEXT NOT NULL, `normalizedSubject` TEXT NOT NULL, `displaySubject` TEXT NOT NULL, `topic` TEXT, `faculty` TEXT, `venue` TEXT, `importedAt` INTEGER NOT NULL, PRIMARY KEY(`date`, `normalizedSubject`))"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "classtrack.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
