package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.core.time.plusDays
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class DayStatsCalculatorTest {

    private val zone = TimeZone.of("Europe/Berlin")
    private val day = LocalDate.parse("2026-10-08")
    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    private fun activity(id: Long, isSleep: Boolean = false) = TrackedActivity(
        id = id, name = "a$id", icon = ActivityIcon.Emoji("🙂"), colorKey = "indigo", sortOrder = id.toInt(),
        kind = ActivityKind.NORMAL, isSleep = isSleep, needsSupport = false, tracksStreak = false, isArchived = false,
    )

    private val sleep = activity(1, isSleep = true)
    private val work = activity(2)
    private val eat = activity(3)
    private var nextId = 1L

    private fun entry(a: TrackedActivity, from: String, to: String?) = SessionEntry(
        Session(nextId++, a.id, at(from), to?.let(::at), zone, day),
        a,
    )

    @Test
    fun `totals sum repeated activities and sort by time`() {
        val stats = DayStatsCalculator.compute(
            day,
            listOf(
                entry(work, "2026-10-08T09:00", "2026-10-08T10:00"),
                entry(eat, "2026-10-08T10:00", "2026-10-08T10:30"),
                entry(work, "2026-10-08T10:30", "2026-10-08T12:00"),
            ),
            at("2026-10-08T20:00"),
        )
        assertEquals(listOf(work, eat), stats.totals.map { it.activity })
        assertEquals(150.minutes, stats.totals[0].duration)
        assertEquals(180.minutes, stats.total)
        assertEquals(150f / 180f, stats.totals[0].share, 0.001f)
    }

    /**
     * Итог справа у полос «Недели» и «Месяца» — логический день, а не календарные сутки: день
     * с 07:00 до подъёма назавтра в 07:00, в ночь перевода часов — 25 ч, а не 17 ч до полуночи.
     */
    @Test
    fun `day totals are logical days - past midnight and across the clock change`() {
        val d = LocalDate.parse("2026-10-24")
        val next = d.plusDays(1)
        fun piece(a: TrackedActivity, from: String, to: String?, of: LocalDate) =
            SessionEntry(Session(nextId++, a.id, at(from), to?.let(::at), zone, of), a)
        val totals = DayStatsCalculator.dayTotals(
            listOf(
                piece(work, "2026-10-24T07:00", "2026-10-24T23:00", d),
                piece(sleep, "2026-10-24T23:00", "2026-10-25T07:00", d),
                piece(work, "2026-10-25T07:00", null, next),
            ),
            at("2026-10-25T09:30"),
        )
        assertEquals(25.hours, totals[d])
        assertEquals(150.minutes, totals[next])
    }

    @Test
    fun `the running session counts up to now`() {
        val stats = DayStatsCalculator.compute(
            day,
            listOf(entry(work, "2026-10-08T09:00", null)),
            at("2026-10-08T09:45"),
        )
        assertEquals(45.minutes, stats.total)
    }

    @Test
    fun `wake up is the end of the sleep the day started with`() {
        val stats = DayStatsCalculator.compute(
            day,
            listOf(
                // Сон перешёл через полночь — но день по DayAssigner уже этот
                entry(sleep, "2026-10-07T23:30", "2026-10-08T03:00"),
                entry(sleep, "2026-10-08T03:00", "2026-10-08T07:10"),
                entry(eat, "2026-10-08T07:10", "2026-10-08T07:40"),
                entry(work, "2026-10-08T07:40", "2026-10-08T12:00"),
            ),
            at("2026-10-08T20:00"),
        )
        assertEquals(at("2026-10-08T07:10"), stats.wakeUp)
    }

    @Test
    fun `no sleep at the start — no wake up - even with a nap later`() {
        val stats = DayStatsCalculator.compute(
            day,
            listOf(entry(work, "2026-10-08T09:00", "2026-10-08T10:00"), entry(sleep, "2026-10-08T13:00", "2026-10-08T14:00")),
            at("2026-10-08T20:00"),
        )
        assertNull(stats.wakeUp)
    }

    @Test
    fun `still asleep — no wake up yet`() {
        val stats = DayStatsCalculator.compute(day, listOf(entry(sleep, "2026-10-08T00:30", null)), at("2026-10-08T05:00"))
        assertNull(stats.wakeUp)
    }

    @Test
    fun `empty day`() {
        val stats = DayStatsCalculator.compute(day, emptyList(), at("2026-10-08T20:00"))
        assertTrue(stats.isEmpty)
        assertEquals(Duration.ZERO, stats.total)
    }
}
