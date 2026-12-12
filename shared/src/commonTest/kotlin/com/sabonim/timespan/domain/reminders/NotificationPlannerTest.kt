package com.sabonim.timespan.domain.reminders

import com.sabonim.timespan.core.time.toDate
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.DndOption
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.ReminderState
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** Время — Европа/Берлин: там переводят часы, и «плюс сутки» ≠ «тот же час завтра». */
class NotificationPlannerTest {

    private val zone = TimeZone.of("Europe/Berlin")
    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    private fun activity(id: Long, isSleep: Boolean = false, kind: ActivityKind = ActivityKind.NORMAL) = TrackedActivity(
        id = id, name = "a$id", icon = ActivityIcon.Emoji("🙂"), colorKey = "indigo", sortOrder = id.toInt(),
        kind = kind, isSleep = isSleep, needsSupport = false, tracksStreak = false, isArchived = false,
    )

    private val work = activity(1)
    private val eat = activity(2)
    private val read = activity(3)
    private val walk = activity(4)
    private val sleep = activity(5, isSleep = true)
    private val freedom = activity(9, kind = ActivityKind.FREEDOM)

    private fun current(activity: TrackedActivity, start: Instant, sessionId: Long = 100) = CurrentSession(
        Session(sessionId, activity.id, start, null, zone, start.toDate(zone)),
        activity,
    )

    private fun input(
        current: CurrentSession?,
        settings: AppSettings = AppSettings(),
        reminders: ReminderState = ReminderState(),
    ) = NotificationInput(
        current = current,
        recent = listOf(work, eat, read, walk),
        morning = listOf(walk, read, eat, work),
        freedom = freedom,
        settings = settings,
        reminders = reminders,
    )

    @Test
    fun `nothing to show without a current session`() {
        val plan = NotificationPlanner.plan(input(null), at("2026-10-08T10:00"), zone)
        assertNull(plan.ongoing)
        assertNull(plan.reminderAt)
        assertNull(plan.refreshAt)
    }

    @Test
    fun `tracking shows two recent activities without the current one plus freedom`() {
        val plan = NotificationPlanner.plan(input(current(eat, at("2026-10-08T10:00"))), at("2026-10-08T10:05"), zone)
        val ongoing = plan.ongoing as OngoingContent.Tracking
        assertEquals(listOf(work, read), ongoing.buttons)
        assertEquals(freedom, ongoing.freedomButton)
    }

    @Test
    fun `timer runs from the session start - but not in freedom`() {
        val start = at("2026-10-08T14:00")
        assertEquals(start, NotificationPlanner.plan(input(current(eat, start)), start + 60.seconds, zone).ongoing?.timerStart)
        assertNull(NotificationPlanner.plan(input(current(freedom, start)), start + 60.seconds, zone).ongoing?.timerStart)
    }

    @Test
    fun `in freedom the freedom button gives its place to a third activity`() {
        val plan = NotificationPlanner.plan(input(current(freedom, at("2026-10-08T14:00"))), at("2026-10-08T14:05"), zone)
        val ongoing = plan.ongoing as OngoingContent.Tracking
        assertEquals(listOf(work, eat, read), ongoing.buttons)
        assertNull(ongoing.freedomButton)
    }

    @Test
    fun `reminder comes one interval after the start`() {
        val start = at("2026-10-08T10:00")
        val plan = NotificationPlanner.plan(input(current(work, start)), start + 60.seconds, zone)
        assertEquals(start + 15.minutes, plan.reminderAt)
        assertEquals(100L, plan.reminderSessionId)
    }

    @Test
    fun `reminder counts from the last answer - but never from before the session`() {
        val start = at("2026-10-08T10:00")
        val later = NotificationPlanner.plan(
            input(current(work, start), reminders = ReminderState(anchor = at("2026-10-08T10:40"))),
            at("2026-10-08T10:41"),
            zone,
        )
        assertEquals(at("2026-10-08T10:55"), later.reminderAt)

        // «Да» относилось к прошлому делу — новое считается от своего начала
        val stale = NotificationPlanner.plan(
            input(current(work, start), reminders = ReminderState(anchor = at("2026-10-08T09:50"))),
            at("2026-10-08T10:01"),
            zone,
        )
        assertEquals(at("2026-10-08T10:15"), stale.reminderAt)
    }

    @Test
    fun `reminders off - sleep and freedom get no reminder`() {
        val start = at("2026-10-08T10:00")
        val now = at("2026-10-08T10:01")
        val off = NotificationPlanner.plan(input(current(work, start), AppSettings(reminderIntervalMin = null)), now, zone)
        assertNull(off.reminderAt)
        assertNull(off.reminderSessionId)
        assertNull(NotificationPlanner.plan(input(current(sleep, start)), now, zone).reminderAt)
        assertNull(NotificationPlanner.plan(input(current(freedom, start)), now, zone).reminderAt)
    }

    @Test
    fun `quiet for a time postpones the reminder to its end and hides the current one`() {
        val start = at("2026-10-08T10:00")
        val quietEnd = at("2026-10-08T11:30")
        val plan = NotificationPlanner.plan(
            input(current(work, start), reminders = ReminderState(doNotDisturb = DoNotDisturb.Until(quietEnd))),
            at("2026-10-08T10:30"),
            zone,
        )
        assertEquals(quietEnd, plan.reminderAt)
        assertNull(plan.reminderSessionId)
        assertEquals(quietEnd, plan.refreshAt)
        assertEquals(DoNotDisturb.Until(quietEnd), (plan.ongoing as OngoingContent.Tracking).quietUntil)
    }

    @Test
    fun `quiet until switch works only for its own session`() {
        val start = at("2026-10-08T10:00")
        val now = at("2026-10-08T10:30")
        val same = NotificationPlanner.plan(
            input(current(work, start, sessionId = 7), reminders = ReminderState(doNotDisturb = DoNotDisturb.UntilSwitch(7))),
            now,
            zone,
        )
        assertNull(same.reminderAt)
        val switched = NotificationPlanner.plan(
            input(current(work, start, sessionId = 8), reminders = ReminderState(doNotDisturb = DoNotDisturb.UntilSwitch(7))),
            now,
            zone,
        )
        assertEquals(start + 15.minutes, switched.reminderAt)
        assertNull((switched.ongoing as OngoingContent.Tracking).quietUntil)
    }

    @Test
    fun `sleep turns into the morning prompt at wake time`() {
        val asleep = current(sleep, at("2026-10-07T23:30"))
        val night = NotificationPlanner.plan(input(asleep), at("2026-10-08T03:00"), zone)
        assertTrue(night.ongoing is OngoingContent.Tracking)
        assertEquals(at("2026-10-08T07:30"), night.refreshAt)

        val morning = NotificationPlanner.plan(input(asleep), at("2026-10-08T07:31"), zone)
        val prompt = morning.ongoing as OngoingContent.Morning
        assertEquals(listOf(walk, read, eat), prompt.buttons)
        assertNull(morning.refreshAt)
    }

    @Test
    fun `freedom started after wake time waits for the next morning`() {
        val free = current(freedom, at("2026-10-08T14:00"))
        val plan = NotificationPlanner.plan(input(free), at("2026-10-08T20:00"), zone)
        assertTrue(plan.ongoing is OngoingContent.Tracking)
        assertEquals(at("2026-10-09T07:30"), plan.refreshAt)
    }

    @Test
    fun `morning prompt switched off keeps the usual notification`() {
        val asleep = current(sleep, at("2026-10-07T23:30"))
        val plan = NotificationPlanner.plan(input(asleep, AppSettings(morningPromptEnabled = false)), at("2026-10-08T08:00"), zone)
        assertTrue(plan.ongoing is OngoingContent.Tracking)
        assertNull(plan.refreshAt)
    }

    @Test
    fun `next wake is the same clock time across a daylight saving change`() {
        // 29 марта 2026 в Берлине часы переводят вперёд: «через 24 часа» было бы 08:30
        val next = NotificationPlanner.nextWake(at("2026-03-28T08:00"), zone, LocalTime(7, 30))
        assertEquals(at("2026-03-29T07:30"), next)
    }

    @Test
    fun `wake time inside the skipped hour moves forward`() {
        val next = NotificationPlanner.nextWake(at("2026-03-29T01:00"), zone, LocalTime(2, 30))
        assertEquals(LocalDateTime.parse("2026-03-29T03:30"), next.toLocalDateTime(zone))
    }

    @Test
    fun `last wake before the first wake of the day is yesterday`() {
        val last = NotificationPlanner.lastWake(at("2026-10-26T06:00"), zone, LocalTime(7, 30))
        // 25 октября часы переведены назад — вчерашние 07:30 всё равно 07:30 по циферблату
        assertEquals(at("2026-10-25T07:30"), last)
    }

    @Test
    fun `do not disturb until morning ends at the next wake time`() {
        val dnd = NotificationPlanner.doNotDisturb(DndOption.UNTIL_MORNING, 1, at("2026-10-08T22:00"), zone, LocalTime(7, 30))
        assertEquals(DoNotDisturb.Until(at("2026-10-09T07:30")), dnd)
        assertEquals(
            DoNotDisturb.Until(at("2026-10-08T23:00")),
            NotificationPlanner.doNotDisturb(DndOption.HOUR_1, 1, at("2026-10-08T22:00"), zone, LocalTime(7, 30)),
        )
        assertEquals(
            DoNotDisturb.Until(at("2026-10-09T01:00")),
            NotificationPlanner.doNotDisturb(DndOption.HOUR_3, 1, at("2026-10-08T22:00"), zone, LocalTime(7, 30)),
        )
        assertEquals(
            DoNotDisturb.UntilSwitch(5),
            NotificationPlanner.doNotDisturb(DndOption.UNTIL_SWITCH, 5, at("2026-10-08T22:00"), zone, LocalTime(7, 30)),
        )
    }

    @Test
    fun `reminder is due only when its time has come`() {
        val start = at("2026-10-08T10:00")
        val early = NotificationPlanner.plan(input(current(work, start)), at("2026-10-08T10:14"), zone)
        assertFalse(NotificationPlanner.reminderDue(early, at("2026-10-08T10:14")))
        val due = NotificationPlanner.plan(input(current(work, start)), at("2026-10-08T10:16"), zone)
        assertTrue(NotificationPlanner.reminderDue(due, at("2026-10-08T10:16")))
    }

    @Test
    fun `clock moved back does not push the reminder into the future`() {
        val start = at("2026-10-08T10:00")
        // «Да» в 11:00, потом часы перевели назад на 10:20
        val plan = NotificationPlanner.plan(
            input(current(work, start), reminders = ReminderState(anchor = at("2026-10-08T11:00"))),
            at("2026-10-08T10:20"),
            zone,
        )
        assertEquals(at("2026-10-08T10:15"), plan.reminderAt)
    }

    @Test
    fun `do not disturb until morning across the autumn clock change`() {
        val dnd = NotificationPlanner.doNotDisturb(DndOption.UNTIL_MORNING, 1, at("2026-10-24T22:00"), zone, LocalTime(7, 30))
        assertEquals(DoNotDisturb.Until(at("2026-10-25T07:30")), dnd)
    }
}
