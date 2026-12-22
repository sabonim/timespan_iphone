package com.sabonim.timespan.domain.reminders

import com.sabonim.timespan.core.time.toDate
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.ReminderState
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.platform.notifications.NotificationIds
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Что расставляется заранее на iPhone (AheadSchedule): напоминания, утро, живой таймер. */
class AheadScheduleTest {

    private val zone = TimeZone.of("Europe/Berlin")
    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    private fun activity(id: Long, isSleep: Boolean = false, kind: ActivityKind = ActivityKind.NORMAL) = TrackedActivity(
        id = id, name = "a$id", icon = ActivityIcon.Emoji("🙂"), colorKey = "indigo", sortOrder = id.toInt(),
        kind = kind, isSleep = isSleep, needsSupport = false, tracksStreak = false, isArchived = false,
    )

    private val work = activity(1)
    private val sleep = activity(5, isSleep = true)
    private val freedom = activity(9, kind = ActivityKind.FREEDOM)

    private fun current(activity: TrackedActivity, start: Instant, sessionId: Long = 100) = CurrentSession(
        Session(sessionId, activity.id, start, null, zone, start.toDate(zone)),
        activity,
    )

    private fun input(current: CurrentSession?, settings: AppSettings = AppSettings(), reminders: ReminderState = ReminderState()) =
        NotificationInput(current, listOf(work), listOf(work), freedom, settings, reminders)

    private fun plan(input: NotificationInput, now: Instant) = NotificationPlanner.plan(input, now, zone)

    @Test
    fun `reminders follow the interval from the session start`() {
        val settings = AppSettings(reminderIntervalMin = 30)
        val now = at("2026-10-08T10:05")
        val input = input(current(work, at("2026-10-08T10:00")), settings)
        val times = AheadSchedule.reminderTimes(plan(input, now), 30, now, max = 3)
        assertEquals(listOf(at("2026-10-08T10:30"), at("2026-10-08T11:00"), at("2026-10-08T11:30")), times)
    }

    @Test
    fun `missed reminders while the app was open keep the grid`() {
        // Приложение было открыто в 10:30 и 11:00 — напоминания молчали, следующий срок 11:30, а не 11:40
        val now = at("2026-10-08T11:10")
        val input = input(current(work, at("2026-10-08T10:00")), AppSettings(reminderIntervalMin = 30))
        val times = AheadSchedule.reminderTimes(plan(input, now), 30, now, max = 2)
        assertEquals(listOf(at("2026-10-08T11:30"), at("2026-10-08T12:00")), times)
    }

    @Test
    fun `yes restarts the count from the answer`() {
        val now = at("2026-10-08T10:42")
        val input = input(current(work, at("2026-10-08T10:00")), AppSettings(reminderIntervalMin = 30), ReminderState(anchor = now))
        assertEquals(at("2026-10-08T11:12"), AheadSchedule.reminderTimes(plan(input, now), 30, now, max = 1).single())
    }

    @Test
    fun `quiet hours push the first reminder to their end`() {
        val now = at("2026-10-08T10:05")
        val reminders = ReminderState(doNotDisturb = DoNotDisturb.Until(at("2026-10-08T12:00")))
        val input = input(current(work, at("2026-10-08T10:00")), AppSettings(reminderIntervalMin = 30), reminders)
        assertEquals(listOf(at("2026-10-08T12:00"), at("2026-10-08T12:30")), AheadSchedule.reminderTimes(plan(input, now), 30, now, max = 2))
    }

    @Test
    fun `no reminders when they are off or until switch or asleep`() {
        val now = at("2026-10-08T10:05")
        val off = input(current(work, at("2026-10-08T10:00")), AppSettings(reminderIntervalMin = null))
        assertTrue(AheadSchedule.reminderTimes(plan(off, now), null, now).isEmpty())
        val quiet = input(current(work, at("2026-10-08T10:00")), AppSettings(reminderIntervalMin = 30), ReminderState(doNotDisturb = DoNotDisturb.UntilSwitch(100)))
        assertTrue(AheadSchedule.reminderTimes(plan(quiet, now), 30, now).isEmpty())
        val asleep = input(current(sleep, at("2026-10-08T10:00")), AppSettings(reminderIntervalMin = 30))
        assertTrue(AheadSchedule.reminderTimes(plan(asleep, now), 30, now).isEmpty())
    }

    @Test
    fun `reminder chain is limited`() {
        val now = at("2026-10-08T10:05")
        val input = input(current(work, at("2026-10-08T10:00")), AppSettings(reminderIntervalMin = 15))
        assertEquals(AheadSchedule.MAX_REMINDERS, AheadSchedule.reminderTimes(plan(input, now), 15, now).size)
    }

    @Test
    fun `morning greeting comes at the next wake time while asleep`() {
        val settings = AppSettings(wakeTime = LocalTime(7, 0))
        val now = at("2026-10-08T23:30")
        val input = input(current(sleep, at("2026-10-08T23:00")), settings)
        assertEquals(at("2026-10-09T07:00"), AheadSchedule.morningAt(input, plan(input, now), now, zone))
    }

    @Test
    fun `no morning greeting when busy or after it came or switched off`() {
        val settings = AppSettings(wakeTime = LocalTime(7, 0))
        val busy = input(current(work, at("2026-10-08T23:00")), settings)
        assertNull(AheadSchedule.morningAt(busy, plan(busy, at("2026-10-08T23:30")), at("2026-10-08T23:30"), zone))
        // Утро наступило, а человек ещё в «Сне» — уведомление уже пришло в 7:00
        val late = at("2026-10-09T08:00")
        val stillAsleep = input(current(sleep, at("2026-10-08T23:00")), settings)
        assertNull(AheadSchedule.morningAt(stillAsleep, plan(stillAsleep, late), late, zone))
        val off = input(current(sleep, at("2026-10-08T23:00")), settings.copy(morningPromptEnabled = false))
        assertNull(AheadSchedule.morningAt(off, plan(off, at("2026-10-08T23:30")), at("2026-10-08T23:30"), zone))
    }

    @Test
    fun `live timer goes out with sleep and freedom and stays for work`() {
        val now = at("2026-10-08T23:30")
        assertNull(AheadSchedule.live(plan(input(current(sleep, at("2026-10-08T23:00"))), now)))
        assertTrue(AheadSchedule.live(plan(input(current(work, at("2026-10-08T23:00"))), now)) is OngoingContent.Tracking)
        assertNull(AheadSchedule.live(plan(input(current(freedom, at("2026-10-08T23:00"))), now)))
        // И утром, когда план — уже «Новый день!»
        val morning = at("2026-10-09T12:00")
        assertNull(AheadSchedule.live(plan(input(current(freedom, at("2026-10-08T23:00"))), morning)))
        assertNull(AheadSchedule.live(plan(input(null), now)))
    }

    @Test
    fun `notification ids carry session and activity`() {
        val id = NotificationIds.reminder(42, 3)
        assertTrue(NotificationIds.isReminder(id))
        assertEquals(42L, NotificationIds.reminderSession(id))
        assertNull(NotificationIds.reminderSession(NotificationIds.MORNING))
        assertEquals(7L, NotificationIds.switchTarget(NotificationIds.switchTo(7)))
        assertNull(NotificationIds.switchTarget(NotificationIds.ACTION_REMINDER_YES))
        assertEquals(30.minutes, AheadSchedule.elapsed(current(work, at("2026-10-08T10:00")), at("2026-10-08T10:30")))
    }
}
