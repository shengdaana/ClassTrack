package io.github.introbird.classtrack

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import io.github.introbird.classtrack.domain.feed.FeedTimetableParser
import io.github.introbird.classtrack.domain.timetable.EditScope
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.schedule.ScheduleScreen
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ScopedEditingAndMigrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun prepareCleanPrefsAndDb(): Pair<Application, AppDatabase> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sample_seeded", true)
            .putString("batch", "H1")
            .commit()
        val db = AppDatabase.getInstance(app)
        runBlocking {
            db.assignmentDao().getAllAssignments().first().forEach { db.assignmentDao().deleteAssignment(it) }
            db.timetableEventDao().deleteAllEvents()
            db.academicHolidayDao().deleteAllHolidays()
        }
        return app to db
    }

    private fun waitForCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    private fun waitForComposeCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            composeRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25)
        }
        composeRule.waitForIdle()
        assertTrue("Compose condition timed out after ${timeoutMs}ms", condition())
    }

    @Test
    fun migration3To4PreservesExistingEventsHolidaysAndAssignmentsAndValidatesSchema() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_3_4.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create version 3 SQLite database manually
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
                "CREATE TABLE IF NOT EXISTS `assignments` (`id` TEXT NOT NULL, `subjectKey` TEXT NOT NULL, `subject` TEXT NOT NULL, `date` TEXT NOT NULL, `text` TEXT NOT NULL, `isDone` INTEGER NOT NULL, `teacher` TEXT, `deadline` TEXT, `attachments` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assignments_subjectKey` ON `assignments` (`subjectKey`)")
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_assignments_date` ON `assignments` (`date`)")
            sqlite.execSQL(
                """
                INSERT INTO timetable_events
                (id, date, startTime, endTime, subject, topic, faculty, venue, seriesId, color, eventType, originSource, packageTag, isCancelled, createdAt, updatedAt)
                VALUES
                ('ev-v3', '2026-11-16', '08:00', '09:00', 'Microbiology', 'Virology', 'Dr Rao', 'Lecture Gallery 1/2', 'microbiology|MON|08:00', '#EAB308', 'LECTURE', 'BUILTIN_TIMETABLE', 'H1_2026-27', 0, 1000, 1000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO academic_holidays
                (id, date, holidayName, holidayType, isRecurring, notes)
                VALUES
                ('hol-v3', '2026-12-25', 'Christmas', 'ACADEMIC', 1, 'Holiday')
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO assignments
                (id, subjectKey, subject, date, text, isDone, teacher, deadline, attachments, createdAt, updatedAt)
                VALUES
                ('asg-v3', 'microbiology', 'Microbiology', '2026-11-16', 'Read chapter 4', 0, 'Dr Rao', '2026-11-20', '', 1000, 1000)
                """.trimIndent()
            )
            sqlite.execSQL("PRAGMA user_version = 3")
        } finally {
            sqlite.close()
        }

        // Run MIGRATION_3_4 directly via SupportSQLiteOpenHelper and assert v4 columns + preserved rows
        var migrationRan = false
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        error("Unexpected onCreate when migrating v3 -> v4")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        assertEquals(3, oldVersion)
                        assertEquals(4, newVersion)
                        AppDatabase.MIGRATION_3_4.migrate(db)
                        migrationRan = true
                    }
                })
                .build()
        )
        try {
            val migratedDb = openHelper.writableDatabase
            assertTrue(migrationRan)

            val colMeta = mutableMapOf<String, Pair<Int, String?>>()
            migratedDb.query("PRAGMA table_info(`timetable_events`)").use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow("name")
                val notNullIdx = cursor.getColumnIndexOrThrow("notnull")
                val dfltIdx = cursor.getColumnIndexOrThrow("dflt_value")
                while (cursor.moveToNext()) {
                    colMeta[cursor.getString(nameIdx)] =
                        cursor.getInt(notNullIdx) to cursor.getString(dfltIdx)
                }
            }
            assertEquals(1 to "0", colMeta["isEdited"])
            assertTrue("slotKey" in colMeta)

            migratedDb.query("SELECT id, subject, isEdited, slotKey FROM timetable_events").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("ev-v3", cursor.getString(0))
                assertEquals("Microbiology", cursor.getString(1))
                assertEquals(0, cursor.getInt(2))
                assertTrue(cursor.isNull(3))
            }
            migratedDb.query("SELECT COUNT(*) FROM academic_holidays").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            migratedDb.query("SELECT id, text FROM assignments").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("asg-v3", cursor.getString(0))
                assertEquals("Read chapter 4", cursor.getString(1))
            }
        } finally {
            openHelper.close()
        }

        // Open migrated DB with Room (runs MIGRATION_4_5 + full schema validation)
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
            assertEquals("ev-v3", events[0].id)
            assertEquals("Microbiology", events[0].subject)
            assertFalse(events[0].isEdited)
            assertNull(events[0].slotKey)
            assertNull(events[0].tag)
            assertNull(events[0].feedKey)

            val holidays = roomDb.academicHolidayDao().getAllHolidays().first()
            assertEquals(1, holidays.size)
            assertEquals("Christmas", holidays[0].holidayName)

            val assignments = roomDb.assignmentDao().getAllAssignments().first()
            assertEquals(1, assignments.size)
            assertEquals("Read chapter 4", assignments[0].text)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun threeScopesChangeRightEventsPreserveDatesAndIgnoreDateOnBroaderScopesAndLeaveAssignmentsUntouched() = runBlocking {
        val (app, db) = prepareCleanPrefsAndDb()
        val seriesId = "microbiology|MON|08:00"
        val ev1 = TimetableEvent(
            id = "s-1",
            date = "2026-11-02",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Microbiology",
            topic = "Original Topic 1",
            faculty = "Dr A",
            venue = "Hall 1",
            seriesId = seriesId,
            color = "#EAB308",
            eventType = EventType.LECTURE,
            originSource = FeedMergeEngine.ORIGIN_LEGACY_BUILTIN,
            packageTag = "H1_2026-27",
            slotKey = "$seriesId|2026-11-02|08:00"
        )
        val ev2 = ev1.copy(
            id = "s-2",
            date = "2026-11-09",
            topic = "Original Topic 2",
            slotKey = "$seriesId|2026-11-09|08:00"
        )
        val ev3 = ev1.copy(
            id = "s-3",
            date = "2026-11-16",
            topic = "Original Topic 3",
            slotKey = "$seriesId|2026-11-16|08:00"
        )
        val asg = AssignmentItem(
            id = "asg-keep",
            subjectKey = "microbiology",
            subject = "Microbiology",
            date = "2026-11-09",
            text = "Gram stain report"
        )
        db.timetableEventDao().insertEvents(listOf(ev1, ev2, ev3))
        db.assignmentDao().insertAssignment(asg)

        val vm = ScheduleViewModel(app)

        // 1) THIS_AND_FOLLOWING from middle event (ev2): rename subject, change venue + time, AND change date (date must be ignored!)
        val prevNotice1 = vm.uiState.value.userNoticeId
        val draftFromEv2 = ev2.copy(
            subject = "Medical Microbiology",
            venue = "Lecture Gallery 3/4",
            startTime = "08:30",
            endTime = "09:30",
            date = "2026-11-10" // should be ignored for THIS_AND_FOLLOWING
        )
        vm.applyScopedEdit(ev2, draftFromEv2, EditScope.THIS_AND_FOLLOWING)
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNotice1 &&
                runBlocking { db.timetableEventDao().getEventById("s-2")?.subject == "Medical Microbiology" }
        }

        val afterFollowing = db.timetableEventDao().getAllEvents().first().associateBy { it.id }
        // ev1 untouched
        assertEquals("Microbiology", afterFollowing["s-1"]!!.subject)
        assertEquals("Hall 1", afterFollowing["s-1"]!!.venue)
        assertEquals("08:00", afterFollowing["s-1"]!!.startTime)
        assertFalse(afterFollowing["s-1"]!!.isEdited)

        // ev2 & ev3 updated with changed fields only (topics preserved, dates preserved, slotKeys unchanged)
        for (id in listOf("s-2", "s-3")) {
            val row = afterFollowing[id]!!
            assertEquals("Medical Microbiology", row.subject)
            assertEquals("Lecture Gallery 3/4", row.venue)
            assertEquals("08:30", row.startTime)
            assertEquals("09:30", row.endTime)
            assertTrue(row.isEdited)
        }
        assertEquals("2026-11-09", afterFollowing["s-2"]!!.date)
        assertEquals("2026-11-16", afterFollowing["s-3"]!!.date)
        assertEquals("Original Topic 2", afterFollowing["s-2"]!!.topic)
        assertEquals("Original Topic 3", afterFollowing["s-3"]!!.topic)
        assertEquals("$seriesId|2026-11-09|08:00", afterFollowing["s-2"]!!.slotKey)
        assertTrue(vm.uiState.value.userNotice?.contains("date change ignored") == true)

        // Assignments remain untouched with old subjectKey
        val keptAsg = db.assignmentDao().getAllAssignments().first()
        assertEquals(1, keptAsg.size)
        assertEquals("microbiology", keptAsg[0].subjectKey)
        assertEquals("Microbiology", keptAsg[0].subject)

        // 2) ALL_IN_SERIES from ev1: change faculty and color only, also test date ignored
        val prevNotice2 = vm.uiState.value.userNoticeId
        val liveEv1 = afterFollowing["s-1"]!!
        vm.applyScopedEdit(
            liveEv1,
            liveEv1.copy(faculty = "Dr. Sharma", color = "#00ACC1", date = "2026-11-03"),
            EditScope.ALL_IN_SERIES
        )
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNotice2 &&
                runBlocking { db.timetableEventDao().getEventById("s-3")?.faculty == "Dr. Sharma" }
        }
        val afterAll = db.timetableEventDao().getAllEvents().first().associateBy { it.id }
        for (id in listOf("s-1", "s-2", "s-3")) {
            assertEquals("Dr. Sharma", afterAll[id]!!.faculty)
            assertEquals("#00ACC1", afterAll[id]!!.color)
            assertTrue(afterAll[id]!!.isEdited)
        }
        assertEquals("2026-11-02", afterAll["s-1"]!!.date)
        assertEquals("2026-11-09", afterAll["s-2"]!!.date)
        assertEquals("2026-11-16", afterAll["s-3"]!!.date)

        // 3) ONLY_THIS moves date only on ev1 and preserves s-2, s-3
        val prevNotice3 = vm.uiState.value.userNoticeId
        val currentEv1 = afterAll["s-1"]!!
        vm.applyScopedEdit(
            currentEv1,
            currentEv1.copy(date = "2026-11-03", venue = "Seminar Room B"),
            EditScope.ONLY_THIS
        )
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNotice3 &&
                runBlocking { db.timetableEventDao().getEventById("s-1")?.date == "2026-11-03" }
        }
        val afterOnlyThis = db.timetableEventDao().getAllEvents().first().associateBy { it.id }
        assertEquals("2026-11-03", afterOnlyThis["s-1"]!!.date)
        assertEquals("Seminar Room B", afterOnlyThis["s-1"]!!.venue)
        assertEquals("$seriesId|2026-11-02|08:00", afterOnlyThis["s-1"]!!.slotKey)
        assertEquals("2026-11-09", afterOnlyThis["s-2"]!!.date)
        assertEquals("Lecture Gallery 3/4", afterOnlyThis["s-2"]!!.venue)
    }

    @Test
    fun undoRestoresPreviousRowsAfterEditCancelAndDeleteAndReportsOverlaps() = runBlocking {
        val (app, db) = prepareCleanPrefsAndDb()
        val seriesId = "pathology|TUE|10:00"
        val ev1 = TimetableEvent(
            id = "u-1",
            date = "2026-11-03",
            startTime = "10:00",
            endTime = "11:00",
            subject = "Pathology",
            venue = "Hall A",
            seriesId = seriesId,
            isEdited = false
        )
        val ev2 = ev1.copy(id = "u-2", date = "2026-11-10")
        val blockerOnNov10 = TimetableEvent(
            id = "blocker",
            date = "2026-11-10",
            startTime = "12:00",
            endTime = "13:00",
            subject = "Pharmacology",
            venue = "Hall B"
        )
        db.timetableEventDao().insertEvents(listOf(ev1, ev2, blockerOnNov10))

        val vm = ScheduleViewModel(app)

        // Edit series time so u-2 overlaps blockerOnNov10
        val prevNotice1 = vm.uiState.value.userNoticeId
        vm.applyScopedEdit(ev1, ev1.copy(startTime = "12:15", endTime = "13:15"), EditScope.ALL_IN_SERIES)
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNotice1 &&
                runBlocking { db.timetableEventDao().getEventById("u-2")?.startTime == "12:15" }
        }
        assertTrue(vm.uiState.value.userNoticeHasUndo)
        assertTrue(
            "Expected overlap count in notice '${vm.uiState.value.userNotice}'",
            vm.uiState.value.userNotice?.contains("1 now overlap") == true
        )

        // Undo edit -> restores original times & isEdited = false
        val prevNotice2 = vm.uiState.value.userNoticeId
        vm.undoLastEventChange()
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNotice2 &&
                runBlocking { db.timetableEventDao().getEventById("u-1")?.startTime == "10:00" }
        }
        val restoredAfterEdit = db.timetableEventDao().getAllEvents().first().associateBy { it.id }
        assertEquals("10:00", restoredAfterEdit["u-1"]!!.startTime)
        assertEquals("10:00", restoredAfterEdit["u-2"]!!.startTime)
        assertFalse(restoredAfterEdit["u-1"]!!.isEdited)
        assertFalse(restoredAfterEdit["u-2"]!!.isEdited)
        assertFalse(vm.uiState.value.userNoticeHasUndo)

        // Scoped cancel + undo -> restores active non-cancelled state
        val prevNoticeCancel = vm.uiState.value.userNoticeId
        vm.applyScopedCancelToggle(restoredAfterEdit["u-1"]!!, cancel = true, EditScope.ALL_IN_SERIES)
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNoticeCancel &&
                runBlocking { db.timetableEventDao().getEventById("u-2")?.isCancelled == true }
        }
        assertTrue(vm.uiState.value.userNoticeHasUndo)

        val prevNoticeUndoCancel = vm.uiState.value.userNoticeId
        vm.undoLastEventChange()
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNoticeUndoCancel &&
                runBlocking { db.timetableEventDao().getEventById("u-2")?.isCancelled == false }
        }
        val restoredAfterCancel = db.timetableEventDao().getAllEvents().first().associateBy { it.id }
        assertFalse(restoredAfterCancel["u-1"]!!.isCancelled)
        assertFalse(restoredAfterCancel["u-1"]!!.isEdited)

        // Scoped delete + undo re-inserts deleted events
        val prevNotice3 = vm.uiState.value.userNoticeId
        vm.applyScopedDelete(restoredAfterCancel["u-1"]!!, EditScope.ALL_IN_SERIES)
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNotice3 &&
                runBlocking { db.timetableEventDao().getEventCount() == 1 }
        }
        assertTrue(vm.uiState.value.userNoticeHasUndo)
        assertEquals("Updated 2 classes", vm.uiState.value.userNotice)

        val prevNotice4 = vm.uiState.value.userNoticeId
        vm.undoLastEventChange()
        waitForCondition {
            vm.uiState.value.userNoticeId != prevNotice4 &&
                runBlocking { db.timetableEventDao().getEventCount() == 3 }
        }
        val afterDeleteUndo = db.timetableEventDao().getAllEvents().first().associateBy { it.id }
        assertNotNull(afterDeleteUndo["u-1"])
        assertNotNull(afterDeleteUndo["u-2"])
    }

    @Test
    fun feedMergeReimportKeepsEditedEventsWithoutDuplicatingAndLeavesAssignmentsUntouched() = runBlocking {
        val (app, db) = prepareCleanPrefsAndDb()
        val evMon = TimetableEvent(
            id = "feed-mon-1",
            date = "2026-11-02",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pathology",
            venue = "Hall A",
            seriesId = "pathology|MON|08:00",
            slotKey = "feed|mon-08",
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            packageTag = "cs_sem4",
            isEdited = false
        )
        val evTue = TimetableEvent(
            id = "feed-tue-1",
            date = "2026-11-03",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Microbiology",
            venue = "Hall B",
            seriesId = "microbiology|TUE|08:00",
            slotKey = "feed|tue-08",
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            packageTag = "cs_sem4",
            isEdited = false
        )
        val asg = AssignmentItem(
            id = "asg-keep-1",
            subjectKey = "pathology",
            subject = "Pathology",
            date = "2026-11-02",
            text = "Prepare slide deck"
        )
        db.timetableEventDao().insertEvents(listOf(evMon, evTue))
        db.assignmentDao().insertAssignment(asg)

        val vm = ScheduleViewModel(app)
        vm.applyScopedEdit(
            evMon,
            evMon.copy(venue = "Custom Auditorium"),
            EditScope.ONLY_THIS
        )
        waitForCondition {
            runBlocking { db.timetableEventDao().getEventById(evMon.id)?.venue == "Custom Auditorium" }
        }

        val currentEvents = db.timetableEventDao().getAllEvents().first()
        val incoming = listOf(
            evMon.copy(id = "inc-1", venue = "Server Hall", isEdited = false),
            evTue.copy(id = "inc-2", venue = "New Hall B", isEdited = false)
        )
        val plan = FeedMergeEngine.planTimetableMerge(
            existingEvents = currentEvents,
            incomingFeedEvents = incoming,
            programId = "cs_sem4",
            migrateBuiltin = false
        )
        assertEquals(1, plan.diff.keptEdited)
        assertEquals(1, plan.eventsToUpdate.size)
        assertEquals("New Hall B", plan.eventsToUpdate.single().venue)
        assertTrue(plan.eventsToInsert.isEmpty())
        assertEquals("Prepare slide deck", db.assignmentDao().getAllAssignments().first().single().text)
    }

    @Test
    fun uiScopedEditShowsScopePickerAndUndoSnackbar() {
        val (app, db) = prepareCleanPrefsAndDb()
        val seriesId = "microbiology|MON|08:00"
        val date1 = LocalDate.of(2026, 11, 2)
        val ev1 = TimetableEvent(
            id = "ui-s1",
            date = "2026-11-02",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Microbiology",
            venue = null,
            seriesId = seriesId,
            color = "#EAB308",
            eventType = EventType.LECTURE,
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            packageTag = "cs_sem4",
            slotKey = "$seriesId|2026-11-02|08:00"
        )
        val ev2 = ev1.copy(
            id = "ui-s2",
            date = "2026-11-09",
            slotKey = "$seriesId|2026-11-09|08:00"
        )
        runBlocking {
            db.timetableEventDao().insertEvents(listOf(ev1, ev2))
        }

        val vm = ScheduleViewModel(app)
        vm.setDate(date1)
        vm.setViewMode(CalendarViewMode.DAY)

        composeRule.setContent {
            ClassTrackTheme {
                ScheduleScreen(viewModel = vm)
            }
        }

        waitForComposeCondition {
            composeRule.onAllNodesWithTag("event_card_ui-s1").fetchSemanticsNodes().isNotEmpty()
        }

        // Tap class card -> open detail -> tap Edit
        composeRule.onNodeWithTag("event_card_ui-s1").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("detail_edit_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("detail_edited_label").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_edit_button").performClick()

        waitForComposeCondition {
            composeRule.onAllNodesWithTag("add_edit_event_sheet").fetchSemanticsNodes().isNotEmpty()
        }

        // Change venue inside edit sheet & click Save -> EditScopeSheet opens
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("input_venue")))
            .performScrollTo()
            .performTextReplacement("Lab 4")
        composeRule.onNodeWithTag("button_save_event").performScrollTo().performClick()

        waitForComposeCondition {
            composeRule.onAllNodesWithTag("edit_scope_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("scope_option_all_in_series").assertTextContains("All classes in the series")
        composeRule.onNodeWithTag("scope_option_all_in_series").assertTextContains("2 classes")
        composeRule.onNodeWithTag("scope_option_all_in_series").performClick()

        // Returns to ClassDetailSheet showing Edited badge plus Undo snackbar
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("detail_edited_label").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Undo").assertIsDisplayed()

        // Tap Undo -> restores both rows
        composeRule.onNodeWithText("Undo").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("detail_edited_label").fetchSemanticsNodes().isEmpty()
        }
        runBlocking {
            val row2 = db.timetableEventDao().getEventById("ui-s2")!!
            assertNull(row2.venue)
            assertFalse(row2.isEdited)
        }
    }
}
