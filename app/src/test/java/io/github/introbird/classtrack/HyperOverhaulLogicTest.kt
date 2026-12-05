package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.ManifestTimetableProgram
import io.github.introbird.classtrack.domain.notifications.NotificationPreferences
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import io.github.introbird.classtrack.domain.timetable.BatchSwitchPlanner
import io.github.introbird.classtrack.domain.timetable.MonthGridCalculator
import io.github.introbird.classtrack.domain.timetable.OnboardingPolicy
import io.github.introbird.classtrack.domain.timetable.PendingAssignmentMarkerHelper
import io.github.introbird.classtrack.domain.timetable.ProgramBatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class HyperOverhaulLogicTest {

    @Test
    fun rollNumberBoundariesMapAccuratelyForManifestProgram() {
        val program = ManifestTimetableProgram(
            id = "cs_sem4",
            title = "B.Sc. CS Semester 4",
            subtitle = "Live feed",
            batches = listOf(
                ProgramBatch(code = "A1", letter = 'A', subBatch = 1, rollFrom = 1, rollTo = 7),
                ProgramBatch(code = "A2", letter = 'A', subBatch = 2, rollFrom = 8, rollTo = 15),
                ProgramBatch(code = "B1", letter = 'B', subBatch = 1, rollFrom = 16, rollTo = 30),
                ProgramBatch(code = "C1", letter = 'C', subBatch = 1, rollFrom = 31, rollTo = 45)
            )
        )
        assertNull(program.resolveBatchForRoll(-1))
        assertNull(program.resolveBatchForRoll(0))
        assertEquals("A1", program.resolveBatchForRoll(1)?.code)
        assertEquals("A1", program.resolveBatchForRoll(7)?.code)
        assertEquals("A2", program.resolveBatchForRoll(8)?.code)
        assertEquals("A2", program.resolveBatchForRoll(15)?.code)
        assertEquals("B1", program.resolveBatchForRoll(16)?.code)
        assertEquals("C1", program.resolveBatchForRoll(31)?.code)
        assertEquals("C1", program.resolveBatchForRoll(45)?.code)
        assertNull(program.resolveBatchForRoll(46))
    }

    @Test
    fun onboardingPolicyShowsOnlyOnFreshInstall() {
        assertTrue(
            OnboardingPolicy.shouldShowOnboarding(
                hasOnboardingDonePref = false,
                onboardingDonePrefValue = false,
                hasBatchPref = false,
                hasSampleSeededPref = false,
                hasBuiltinEventsInDb = false
            )
        )
        assertFalse(
            OnboardingPolicy.shouldShowOnboarding(
                hasOnboardingDonePref = true,
                onboardingDonePrefValue = true,
                hasBatchPref = false,
                hasSampleSeededPref = false,
                hasBuiltinEventsInDb = false
            )
        )
        assertFalse(
            OnboardingPolicy.shouldShowOnboarding(
                hasOnboardingDonePref = false,
                onboardingDonePrefValue = false,
                hasBatchPref = true,
                hasSampleSeededPref = false,
                hasBuiltinEventsInDb = false
            )
        )
        assertFalse(
            OnboardingPolicy.shouldShowOnboarding(
                hasOnboardingDonePref = false,
                onboardingDonePrefValue = false,
                hasBatchPref = false,
                hasSampleSeededPref = true,
                hasBuiltinEventsInDb = false
            )
        )
        assertFalse(
            OnboardingPolicy.shouldShowOnboarding(
                hasOnboardingDonePref = false,
                onboardingDonePrefValue = false,
                hasBatchPref = false,
                hasSampleSeededPref = false,
                hasBuiltinEventsInDb = true
            )
        )
    }

    @Test
    fun batchSwitchPlannerKeepsEditedLecturesDropsEditedPostingsAndSkipsSlotCollisions() {
        val keptLecture = TimetableEvent(
            id = "old-lec-edited",
            date = "2026-11-02",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pathology Edited",
            seriesId = "lec|2026-11-02|08:00",
            slotKey = "lec|mon|08:00|2026-11-02",
            packageTag = "BUILTIN_A1",
            isEdited = true
        )
        val editedPosting = TimetableEvent(
            id = "old-post-edited",
            date = "2026-11-02",
            startTime = "09:15",
            endTime = "12:00",
            subject = "Medicine Posting",
            eventType = EventType.PRACTICAL,
            seriesId = "posting|rot1|A1",
            slotKey = "post|rot1|2026-11-02",
            packageTag = "BUILTIN_A1",
            isEdited = true
        )
        val uneditedLecture = TimetableEvent(
            id = "old-lec-unedited",
            date = "2026-11-03",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pharmacology",
            seriesId = "lec|tue|08:00",
            slotKey = "lec|tue|08:00|2026-11-03",
            packageTag = "BUILTIN_A1",
            isEdited = false
        )

        val generatedSameSlotAsKept = TimetableEvent(
            id = "new-lec-collision",
            date = "2026-11-02",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pathology New",
            seriesId = "lec|2026-11-02|08:00",
            slotKey = "lec|mon|08:00|2026-11-02",
            packageTag = "BUILTIN_B2"
        )
        val generatedNew = TimetableEvent(
            id = "new-post-b2",
            date = "2026-11-02",
            startTime = "09:15",
            endTime = "12:00",
            subject = "Surgery Posting",
            eventType = EventType.PRACTICAL,
            seriesId = "posting|rot1|B2",
            slotKey = "post|rot1|2026-11-02",
            packageTag = "BUILTIN_B2"
        )

        val plan = BatchSwitchPlanner.planSwitch(
            existingBuiltin = listOf(keptLecture, editedPosting, uneditedLecture),
            generatedEvents = listOf(generatedSameSlotAsKept, generatedNew),
            now = 9999L
        )

        assertEquals(1, plan.keptCount)
        assertEquals(listOf("old-post-edited", "old-lec-unedited"), plan.eventsToDelete.map { it.id })
        assertEquals(1, plan.retaggedKeptEvents.size)
        assertEquals("BUILTIN_B2", plan.retaggedKeptEvents[0].packageTag)
        assertEquals(9999L, plan.retaggedKeptEvents[0].updatedAt)
        assertEquals(listOf("new-post-b2"), plan.eventsToInsert.map { it.id })
    }

    @Test
    fun monthGridCalculatorBuildsMondayFirstGridWithFiltersAndHolidays() {
        val month = YearMonth.of(2026, 11) // Nov 1, 2026 is Sunday -> Mon 26 Oct starts grid
        val events = listOf(
            TimetableEvent(
                id = "m1",
                date = "2026-11-02",
                startTime = "08:00",
                endTime = "09:00",
                subject = "Pathology",
                eventType = EventType.LECTURE
            ),
            TimetableEvent(
                id = "m2",
                date = "2026-11-02",
                startTime = "09:15",
                endTime = "12:00",
                subject = "Medicine",
                eventType = EventType.PRACTICAL,
                isCancelled = true
            )
        )
        val holidays = listOf(
            AcademicHoliday(
                id = "h1",
                date = "2026-11-11",
                holidayName = "Foundation Day",
                holidayType = HolidayType.UNIVERSITY
            )
        )

        val rows = MonthGridCalculator.buildMonthGrid(
            month = month,
            allEvents = events,
            holidays = holidays,
            showCancelledEvents = false,
            selectedEventTypeFilter = null,
            searchQuery = ""
        )

        assertEquals(6, rows.size)
        assertEquals(7, rows.first().size)
        assertEquals(DayOfWeek.MONDAY, rows.first().first().date.dayOfWeek)
        assertFalse(rows.first().first().isCurrentMonth) // Oct 26
        assertTrue(rows.first().last().isCurrentMonth) // Nov 1 (Sunday)

        val flat = rows.flatten()
        val nov2 = flat.first { it.date.toString() == "2026-11-02" }
        assertEquals(1, nov2.dayEvents.size)
        assertEquals("m1", nov2.dayEvents.first().id)

        val nov11 = flat.first { it.date.toString() == "2026-11-11" }
        assertNotNull(nov11.holiday)
        assertEquals("Foundation Day", nov11.holiday?.holidayName)
    }

    @Test
    fun pendingAssignmentMarkerHelperCountsOnlyPendingMatchingSubjectAndDate() {
        val assignments = listOf(
            AssignmentItem(
                id = "a1",
                subjectKey = "pathology",
                subject = "Pathology",
                date = "2026-11-02",
                text = "Read slides",
                isDone = false
            ),
            AssignmentItem(
                id = "a2",
                subjectKey = "pathology",
                subject = "PATHOLOGY",
                date = "2026-11-02",
                text = "Done task",
                isDone = true
            ),
            AssignmentItem(
                id = "a3",
                subjectKey = "pathology",
                subject = "Pathology",
                date = "2026-11-03",
                text = "Next day task",
                isDone = false
            )
        )
        val map = PendingAssignmentMarkerHelper.buildPendingCountMap(assignments)
        val ev = TimetableEvent(
            id = "e1",
            date = "2026-11-02",
            startTime = "08:00",
            endTime = "09:00",
            subject = " Pathology "
        )
        assertEquals(1, PendingAssignmentMarkerHelper.countPendingForEvent(ev, map))
    }

    @Test
    fun notificationTriggerCalculatorRespectsLeadMinutesCancelledDoneAndHorizons() {
        val zone = ZoneId.of("UTC")
        val nowMillis = LocalDateTime.of(2026, 11, 2, 7, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val events = listOf(
            TimetableEvent(
                id = "cls-soon",
                date = "2026-11-02",
                startTime = "08:00",
                endTime = "09:00",
                subject = "Pathology",
                venue = "LG1",
                eventType = EventType.LECTURE
            ),
            TimetableEvent(
                id = "cls-cancelled",
                date = "2026-11-02",
                startTime = "10:00",
                endTime = "11:00",
                subject = "Pharmacology",
                isCancelled = true
            ),
            TimetableEvent(
                id = "hol-skip",
                date = "2026-11-02",
                startTime = "12:00",
                endTime = "13:00",
                subject = "University Holiday",
                eventType = EventType.HOLIDAY
            ),
            TimetableEvent(
                id = "cls-far",
                date = "2026-11-10",
                startTime = "08:00",
                endTime = "09:00",
                subject = "Microbiology"
            ),
            TimetableEvent(
                id = "personal-soon",
                date = "2026-11-02",
                startTime = "18:00",
                endTime = "19:00",
                subject = "Ward duty",
                eventType = EventType.PERSONAL
            )
        )

        val assignments = listOf(
            AssignmentItem(
                id = "asg-soon",
                subjectKey = "pathology",
                subject = "Pathology",
                date = "2026-11-02",
                text = "Submit logbook",
                deadline = "2026-11-04",
                isDone = false
            ),
            AssignmentItem(
                id = "asg-done",
                subjectKey = "anatomy",
                subject = "Anatomy",
                date = "2026-11-02",
                text = "Completed chart",
                deadline = "2026-11-04",
                isDone = true
            )
        )

        val plan = NotificationTriggerCalculator.computePlan(
            events = events,
            assignments = assignments,
            prefs = NotificationPreferences(
                notifyClasses = true,
                notifyPersonal = true,
                notifyDeadlines = true,
                leadMinutes = 15
            ),
            nowMillis = nowMillis,
            zoneId = zone
        )

        // Expected triggers: cls-soon (07:45), personal-soon (17:45), asg-soon eve (2026-11-03 19:00), asg-soon day (2026-11-04 08:00)
        assertEquals(4, plan.triggers.size)
        val expectedClassTrigger = LocalDateTime.of(2026, 11, 2, 7, 45).atZone(zone).toInstant().toEpochMilli()
        val expectedClassStart = LocalDateTime.of(2026, 11, 2, 8, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedClassTrigger, plan.triggers[0].triggerAtMillis)
        assertEquals(NotificationTriggerCalculator.CHANNEL_NEXT_CLASS, plan.triggers[0].channelId)
        assertEquals(NotificationTriggerCalculator.NEXT_CLASS_NOTIFICATION_ID, plan.triggers[0].notificationId)
        assertEquals("Next: Pathology · 08:00 · LG1", plan.triggers[0].title)
        assertEquals(expectedClassStart, plan.triggers[0].autoCancelAtMillis)
        assertTrue(plan.triggers[0].isNextClass)
        assertEquals("2026-11-02", plan.triggers[0].eventDateIso)

        assertEquals(NotificationTriggerCalculator.CHANNEL_REMINDERS, plan.triggers[1].channelId)
        assertFalse(plan.triggers[1].isNextClass)
        assertEquals(NotificationTriggerCalculator.CHANNEL_ASSIGNMENTS, plan.triggers[2].channelId)
        assertEquals(NotificationTriggerCalculator.CHANNEL_ASSIGNMENTS, plan.triggers[3].channelId)
        assertNotNull(plan.dailyRolloverAtMillis)

        // Disabled prefs -> empty plan & no rollover
        val disabledPlan = NotificationTriggerCalculator.computePlan(
            events = events,
            assignments = assignments,
            prefs = NotificationPreferences(
                notifyClasses = false,
                notifyPersonal = false,
                notifyDeadlines = false,
                leadMinutes = 10
            ),
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertTrue(disabledPlan.triggers.isEmpty())
        assertNull(disabledPlan.dailyRolloverAtMillis)
    }

    @Test
    fun notificationTriggerCalculatorSchedulesDedicatedPersonalRemindersWithRepeatsAndSkipsDoneOrDisabled() {
        val zone = ZoneId.of("UTC")
        val nowMillis = LocalDateTime.of(2026, 11, 2, 7, 0).atZone(zone).toInstant().toEpochMilli()

        val reminders = listOf(
            PersonalReminder(
                id = "rem-once",
                title = "Submit lab notebook",
                notes = "Desk 4",
                date = "2026-11-02",
                time = "10:00",
                repeatRule = PersonalReminder.REPEAT_NONE,
                isReminderEnabled = true,
                isDone = false
            ),
            PersonalReminder(
                id = "rem-daily",
                title = "Evening revision",
                date = "2026-11-02",
                time = "20:00",
                repeatRule = PersonalReminder.REPEAT_DAILY,
                isReminderEnabled = true,
                isDone = false
            ),
            PersonalReminder(
                id = "rem-weekly",
                title = "Weekly quiz prep",
                date = "2026-10-27", // +7 days = 2026-11-03 (within 72h horizon)
                time = "09:00",
                repeatRule = PersonalReminder.REPEAT_WEEKLY,
                isReminderEnabled = true,
                isDone = false
            ),
            PersonalReminder(
                id = "rem-done",
                title = "Already finished",
                date = "2026-11-02",
                time = "11:00",
                repeatRule = PersonalReminder.REPEAT_NONE,
                isReminderEnabled = true,
                isDone = true
            ),
            PersonalReminder(
                id = "rem-muted",
                title = "Silent reminder",
                date = "2026-11-02",
                time = "12:00",
                repeatRule = PersonalReminder.REPEAT_NONE,
                isReminderEnabled = false,
                isDone = false
            )
        )

        val plan = NotificationTriggerCalculator.computePlan(
            events = emptyList(),
            assignments = emptyList(),
            prefs = NotificationPreferences(
                notifyClasses = false,
                notifyPersonal = true,
                notifyDeadlines = false,
                leadMinutes = 15,
                use24Hour = true
            ),
            nowMillis = nowMillis,
            zoneId = zone,
            personalReminders = reminders
        )

        val titles = plan.triggers.map { it.title }
        assertTrue("Submit lab notebook" in titles)
        assertTrue(titles.count { it == "Evening revision" } >= 3)
        assertTrue("Weekly quiz prep" in titles)
        assertFalse("Already finished" in titles)
        assertFalse("Silent reminder" in titles)
        assertTrue(plan.triggers.all { it.channelId == NotificationTriggerCalculator.CHANNEL_REMINDERS })
    }
}
