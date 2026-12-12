package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.SegmentStatus
import com.sabonim.timespan.domain.model.Session
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Помодоро в «Дне»: кому засчитан и сколько фокуса пришлось на каждое дело. */
class PomodoroInDayTest {

    private val zone = TimeZone.of("Europe/Berlin")

    private fun at(local: String): Instant = LocalDateTime.parse("2026-10-08T$local").toInstant(zone)

    private fun session(id: Long, from: String, to: String?) =
        Session(id, activityId = id, start = at(from), end = to?.let(::at), zone = zone, logicalDay = LocalDate.parse("2026-10-08"))

    private fun focus(
        from: String,
        length: Long,
        end: String?,
        status: SegmentStatus,
        paused: Long = 0,
        pausedAt: String? = null,
        phase: PomodoroPhase = PomodoroPhase.FOCUS,
    ) = PomodoroSegment(
        id = 1,
        runStart = at(from),
        phase = phase,
        cycle = 1,
        start = at(from),
        length = length.minutes,
        paused = paused.minutes,
        pausedAt = pausedAt?.let(::at),
        end = end?.let(::at),
        status = status,
        closesRun = false,
    )

    private val work = session(1, "08:00", "10:00")
    private val eat = session(2, "10:00", "11:00")
    private val now = at("12:00")

    @Test
    fun `a focus inside one activity belongs to it whole`() {
        val inside = PomodoroInDay.forSession(work, listOf(focus("09:00", 25, "09:25", SegmentStatus.DONE)), now)
        assertEquals(SessionFocus(1, 25.minutes), inside)
    }

    @Test
    fun `a focus across a switch - time is split - every activity it ran in has the tomato`() {
        val crossing = listOf(focus("09:50", 25, "10:15", SegmentStatus.DONE))
        assertEquals(SessionFocus(1, 10.minutes), PomodoroInDay.forSession(work, crossing, now))
        assertEquals(SessionFocus(1, 15.minutes), PomodoroInDay.forSession(eat, crossing, now))
    }

    @Test
    fun `a pause is not focus time`() {
        // 25 минут работы и 10 минут паузы: отрезок 09:00–09:35
        val inside = PomodoroInDay.forSession(work, listOf(focus("09:00", 25, "09:35", SegmentStatus.DONE, paused = 10)), now)
        assertEquals(25.minutes, inside.focus)
    }

    @Test
    fun `a stopped focus has its tomato too - even shorter than a minute - and so does the current one`() {
        assertEquals(SessionFocus(1, 12.minutes), PomodoroInDay.forSession(work, listOf(focus("09:00", 25, "09:12", SegmentStatus.STOPPED)), now))
        val short = focus("09:30", 25, "09:30", SegmentStatus.STOPPED).let { it.copy(end = it.start + 40.seconds) }
        assertEquals(1, PomodoroInDay.forSession(work, listOf(short), now).pomodoros)
        val running = session(3, "11:50", null)
        assertEquals(SessionFocus(1, 5.minutes), PomodoroInDay.forSession(running, listOf(focus("11:55", 25, null, SegmentStatus.RUNNING)), now))
    }

    @Test
    fun `a current focus on pause - tomatoes where it ran - not in activities after the pause`() {
        // Фокус с 09:50, смена дела в 10:00, пауза с 10:05, ещё смена в 11:00
        val paused = listOf(focus("09:50", 25, null, SegmentStatus.RUNNING, pausedAt = "10:05"))
        assertEquals(1, PomodoroInDay.forSession(work, paused, now).pomodoros)
        assertEquals(1, PomodoroInDay.forSession(eat, paused, now).pomodoros)
        assertEquals(0, PomodoroInDay.forSession(session(3, "11:00", null), paused, now).pomodoros)
    }

    @Test
    fun `day count - every focus once - even one that ran through two activities`() {
        val focus = listOf(focus("09:00", 25, "09:25", SegmentStatus.DONE), focus("09:50", 25, "10:15", SegmentStatus.DONE))
        val entries = listOf(work, eat).map { com.sabonim.timespan.domain.model.SessionEntry(it, activity(it.activityId)) }
        assertEquals(2, PomodoroInDay.count(entries, focus, now))
    }

    @Test
    fun `a focus stopped at once has its tomato in the activity it started in`() {
        val instant = focus("09:30", 25, "09:30", SegmentStatus.STOPPED)
        assertEquals(1, PomodoroInDay.forSession(work, listOf(instant), now).pomodoros)
        assertEquals(0, PomodoroInDay.forSession(eat, listOf(instant), now).pomodoros)
    }

    private fun activity(id: Long) = com.sabonim.timespan.domain.model.TrackedActivity(
        id = id,
        name = "a$id",
        icon = com.sabonim.timespan.domain.model.ActivityIcon.Emoji("💼"),
        colorKey = "indigo",
        sortOrder = 0,
        kind = com.sabonim.timespan.domain.model.ActivityKind.NORMAL,
        isSleep = false,
        needsSupport = false,
        tracksStreak = false,
        isArchived = false,
    )

    @Test
    fun `a paused focus across a switch - work is split by overlap and adds up`() {
        // 09:45–10:15: 20 минут работы и 10 минут паузы — паузы делятся поровну; по 15 минут
        // отрезка на каждое дело — по 10 минут работы (а «не больше пересечения» дало бы 15 + 15)
        val crossing = listOf(focus("09:45", 20, "10:15", SegmentStatus.DONE, paused = 10))
        val atWork = PomodoroInDay.forSession(work, crossing, now)
        val atEat = PomodoroInDay.forSession(eat, crossing, now)
        assertEquals(SessionFocus(1, 10.minutes), atWork)
        assertEquals(SessionFocus(1, 10.minutes), atEat)
        assertEquals(20.minutes, atWork.focus + atEat.focus)
    }

    @Test
    fun `a pause going on right now does not take focus away from the activity it ran in`() {
        // Фокус с 09:50, смена дела в 10:00, пауза с 10:05, сейчас 12:00
        val paused = listOf(focus("09:50", 25, null, SegmentStatus.RUNNING, pausedAt = "10:05"))
        assertEquals(10.minutes, PomodoroInDay.forSession(work, paused, now).focus)
        assertEquals(5.minutes, PomodoroInDay.forSession(eat, paused, now).focus)
    }

    @Test
    fun `a break is never focus time`() {
        val pause = listOf(focus("09:00", 5, "09:05", SegmentStatus.DONE, phase = PomodoroPhase.SHORT_BREAK))
        assertEquals(SessionFocus.NONE, PomodoroInDay.forSession(work, pause, now))
    }

    @Test
    fun `a focus ending exactly at a switch counts once - for the activity it ran in`() {
        val focus = listOf(focus("09:35", 25, "10:00", SegmentStatus.DONE))
        assertEquals(1, PomodoroInDay.forSession(work, focus, now).pomodoros)
        assertEquals(SessionFocus.NONE, PomodoroInDay.forSession(eat, focus, now))
    }
}
