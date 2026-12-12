package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Полосы суток «Недели» и «Месяца»: дела на шкале суток по часам на стене. */
class DayTimelineTest {

    private val zone = TimeZone.of("Europe/Berlin")

    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    private fun entry(from: String, to: String?, activityId: Long = 7, zone: TimeZone = this.zone) = SessionEntry(
        Session(activityId, activityId, LocalDateTime.parse(from).toInstant(zone), to?.let { LocalDateTime.parse(it).toInstant(zone) }, zone, LocalDate.parse(from.take(10))),
        TrackedActivity(
            id = activityId,
            name = "a$activityId",
            icon = ActivityIcon.Emoji("😴"),
            colorKey = "indigo",
            sortOrder = 0,
            kind = ActivityKind.NORMAL,
            isSleep = false,
            needsSupport = false,
            tracksStreak = false,
            isArchived = false,
        ),
    )

    private fun day(date: String) = LocalDate.parse(date)

    private fun assertPiece(from: Float, to: Float, piece: TimelinePiece?) {
        assertEquals(from, checkNotNull(piece).from, 0.0005f)
        assertEquals(to, piece.to, 0.0005f)
    }

    @Test
    fun `night sleep - evening on one day - morning on the next - though the logical day is one`() {
        val pieces = DayTimeline.pieces(listOf(entry("2026-10-08T23:00", "2026-10-09T07:00")), day("2026-10-01"), day("2026-10-31"), at("2026-10-09T12:00"))
        assertPiece(23 / 24f, 1f, pieces[day("2026-10-08")]?.single())
        assertPiece(0f, 7 / 24f, pieces[day("2026-10-09")]?.single())
    }

    @Test
    fun `the day the clocks go back has 25 hours - noon is not in the middle`() {
        // 25 октября 2026 в Берлине: 03:00 → 02:00, до полудня прошло 13 часов
        val pieces = DayTimeline.pieces(listOf(entry("2026-10-25T12:00", "2026-10-25T13:00")), day("2026-10-25"), day("2026-10-25"), at("2026-10-26T00:00"))
        assertPiece(13 / 25f, 14 / 25f, pieces[day("2026-10-25")]?.single())
    }

    @Test
    fun `a long session fills whole days - the running one grows to now - days outside are dropped`() {
        val pieces = DayTimeline.pieces(listOf(entry("2026-10-05T18:00", null)), day("2026-10-06"), day("2026-10-08"), at("2026-10-08T06:00"))
        assertNull(pieces[day("2026-10-05")], "before the month")
        assertPiece(0f, 1f, pieces[day("2026-10-06")]?.single())
        assertPiece(0f, 1f, pieces[day("2026-10-07")]?.single())
        assertPiece(0f, 6 / 24f, pieces[day("2026-10-08")]?.single())
        assertEquals(3, pieces.size)
    }

    @Test
    fun `a real day - every activity in its place - none overwritten`() {
        val entries = listOf(
            entry("2026-10-07T23:00", "2026-10-08T07:00", activityId = 1),
            entry("2026-10-08T09:00", "2026-10-08T12:00", activityId = 2),
            entry("2026-10-08T18:00", null, activityId = 3),
        )
        val day = DayTimeline.pieces(entries, day("2026-10-08"), day("2026-10-08"), at("2026-10-08T20:00"))[day("2026-10-08")].orEmpty()
        assertEquals(listOf(1L, 2L, 3L), day.map { it.activity.id })
        assertPiece(0f, 7 / 24f, day[0])
        assertPiece(9 / 24f, 12 / 24f, day[1])
        assertPiece(18 / 24f, 20 / 24f, day[2])
    }

    @Test
    fun `days after the end of the page are dropped - next month's morning stays there`() {
        val pieces = DayTimeline.pieces(listOf(entry("2026-09-30T23:00", "2026-10-01T07:00")), day("2026-09-01"), day("2026-09-30"), at("2026-10-02T00:00"))
        assertEquals(setOf(day("2026-09-30")), pieces.keys)
    }

    @Test
    fun `a session in another zone is placed by its own clock`() {
        // 01:00–03:00 в Токио — в Берлине это ещё 8-е, 18:00–20:00
        val tokyo = TimeZone.of("Asia/Tokyo")
        val pieces = DayTimeline.pieces(listOf(entry("2026-10-09T01:00", "2026-10-09T03:00", zone = tokyo)), day("2026-10-01"), day("2026-10-31"), at("2026-10-10T00:00"))
        assertEquals(setOf(day("2026-10-09")), pieces.keys)
        assertPiece(1 / 24f, 3 / 24f, pieces[day("2026-10-09")]?.single())
    }

    @Test
    fun `the day the clocks go forward has 23 hours`() {
        // 29 марта 2026 в Берлине: 02:00 → 03:00, к 07:00 прошло 6 часов
        val pieces = DayTimeline.pieces(listOf(entry("2026-03-28T23:00", "2026-03-29T07:00")), day("2026-03-01"), day("2026-03-31"), at("2026-03-30T00:00"))
        assertPiece(23 / 24f, 1f, pieces[day("2026-03-28")]?.single())
        assertPiece(0f, 6 / 23f, pieces[day("2026-03-29")]?.single())
    }

    @Test
    fun `day totals - real time per activity - longest first - an hour is an hour on a 25-hour day`() {
        val entries = listOf(
            entry("2026-10-25T01:00", "2026-10-25T04:00", activityId = 1), // через перевод часов — 4 часа
            entry("2026-10-25T09:00", "2026-10-25T10:00", activityId = 2),
            entry("2026-10-25T12:00", "2026-10-25T13:00", activityId = 2),
        )
        val day = DayTimeline.pieces(entries, day("2026-10-25"), day("2026-10-25"), at("2026-10-26T00:00"))[day("2026-10-25")].orEmpty()
        val totals = DayTimeline.totals(day)
        assertEquals(listOf(1L to 4.hours, 2L to 2.hours), totals.map { it.first.id to it.second })
    }
}
