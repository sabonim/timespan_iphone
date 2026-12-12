package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.core.time.toMillis
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Сравнение «Недели» и «Месяца» с прошлым периодом: с чем сравнивать и какая выходит стрелка. */
class PeriodComparisonTest {

    private val zone = TimeZone.of("Europe/Berlin")

    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    private fun day(date: String) = LocalDate.parse(date)

    private fun activity(id: Long) = TrackedActivity(
        id = id,
        name = "a$id",
        icon = ActivityIcon.Emoji("😴"),
        colorKey = "indigo",
        sortOrder = 0,
        kind = ActivityKind.NORMAL,
        isSleep = false,
        needsSupport = false,
        tracksStreak = false,
        isArchived = false,
    )

    private fun entry(from: String, to: String, activityId: Long = 7) =
        SessionEntry(Session(activityId, activityId, at(from), at(to), zone, LocalDate.parse(from.take(10))), activity(activityId))

    private fun minutes(n: Long) = n.minutes

    @Test
    fun `a finished week is compared with the whole week before`() {
        val span = PeriodComparison.previous(day("2026-11-09"), day("2026-11-15"), day("2026-11-02"), today = day("2026-11-21")) { 0.4f }
        assertEquals(PeriodComparison.Span(day("2026-11-02"), day("2026-11-08")), span)
    }

    @Test
    fun `the running week is compared with the same days and hour of the week before`() {
        // Сегодня суббота 21-го, неделя с понедельника 16-го: в прошлой — по субботу 14-е, до того же часа
        val span = PeriodComparison.previous(day("2026-11-16"), day("2026-11-22"), day("2026-11-09"), today = day("2026-11-21")) { 0.75f }
        assertEquals(PeriodComparison.Span(day("2026-11-09"), day("2026-11-14"), 0.75f), span)
    }

    @Test
    fun `the last day of the running week is still cut at the hour`() {
        val span = PeriodComparison.previous(day("2026-11-16"), day("2026-11-22"), day("2026-11-09"), today = day("2026-11-22")) { 0.5f }
        assertEquals(PeriodComparison.Span(day("2026-11-09"), day("2026-11-15"), 0.5f), span)
    }

    @Test
    fun `the 30th of March has no same day in February - February is taken whole`() {
        val span = PeriodComparison.previous(day("2026-03-01"), day("2026-03-31"), day("2026-02-01"), today = day("2026-03-30")) { 0.5f }
        assertEquals(PeriodComparison.Span(day("2026-02-01"), day("2026-02-28")), span)
    }

    @Test
    fun `the running period asks the cut for the same day of the previous one - a finished one does not ask`() {
        val asked = mutableListOf<LocalDate>()
        val cut = { date: LocalDate -> asked += date; 0.5f }
        PeriodComparison.previous(day("2026-11-16"), day("2026-11-22"), day("2026-11-09"), today = day("2026-11-21"), cut)
        PeriodComparison.previous(day("2026-11-09"), day("2026-11-15"), day("2026-11-02"), today = day("2026-11-21"), cut)
        assertEquals(listOf(day("2026-11-14")), asked)
    }

    @Test
    fun `the cut is at the same time on the clock - not at the same share of the day`() {
        // 25 октября 2026 в Берлине сутки 25 ч: полдень — 13/25 суток. В прошлое воскресенье (24 ч) тот же полдень — половина
        assertEquals(0.5f, PeriodComparison.sameTimeShare(at("2026-10-25T12:00"), day("2026-10-18"), zone), 0.0005f)
        // И наоборот: обычный полдень против дня перевода часов
        assertEquals(13 / 25f, PeriodComparison.sameTimeShare(at("2026-11-01T12:00"), day("2026-10-25"), zone), 0.0005f)
    }

    @Test
    fun `history that began inside the previous period - nothing to compare with`() {
        val span = PeriodComparison.Span(day("2026-11-09"), day("2026-11-15"))
        assertTrue(PeriodComparison.comparable(span, day("2026-11-09")))
        assertTrue(PeriodComparison.comparable(span, day("2026-10-01")))
        assertFalse(PeriodComparison.comparable(span, day("2026-11-10")))
        assertFalse(PeriodComparison.comparable(span, null))
    }

    @Test
    fun `share of the day - noon is past the middle on the 25-hour day`() {
        // 25 октября 2026 в Берлине часы переводят назад: к полудню прошло 13 часов из 25
        assertEquals(13 / 25f, PeriodComparison.dayShare(at("2026-10-25T12:00"), day("2026-10-25"), zone), 0.0005f)
        assertEquals(0.5f, PeriodComparison.dayShare(at("2026-10-26T12:00"), day("2026-10-26"), zone), 0.0005f)
    }

    @Test
    fun `totals of the span - the last day only up to the cut - days outside are dropped`() {
        val entries = listOf(
            entry("2026-11-08T10:00", "2026-11-08T11:00", activityId = 1), // до периода
            entry("2026-11-09T10:00", "2026-11-09T12:00", activityId = 1),
            entry("2026-11-10T15:00", "2026-11-10T16:00", activityId = 4), // после полудня, но день не последний — целиком
            entry("2026-11-14T08:00", "2026-11-14T10:00", activityId = 1), // целиком до среза
            entry("2026-11-14T11:00", "2026-11-14T13:00", activityId = 2), // срез в полдень — половина
            entry("2026-11-14T15:00", "2026-11-14T16:00", activityId = 3), // после среза
            entry("2026-11-15T09:00", "2026-11-15T10:00", activityId = 1), // после периода
        )
        val pieces = DayTimeline.pieces(entries, day("2026-11-01"), day("2026-11-30"), at("2026-11-30T00:00"))
        val totals = PeriodComparison.totals(pieces, PeriodComparison.Span(day("2026-11-09"), day("2026-11-14"), cutShare = 0.5f))
        assertEquals(setOf(1L, 2L, 4L), totals.keys)
        assertEquals(1.hours, totals[4L])
        assertEquals(4.hours, totals[1L])
        // Срез — доля суток (Float): час с точностью до секунды
        assertEquals(1.hours.toMillis().toDouble(), checkNotNull(totals[2L]).toMillis().toDouble(), 1000.0)
    }

    @Test
    fun `totals of a whole span count the last day fully`() {
        val entries = listOf(entry("2026-11-14T11:00", "2026-11-14T13:00", activityId = 2))
        val pieces = DayTimeline.pieces(entries, day("2026-11-01"), day("2026-11-30"), at("2026-11-30T00:00"))
        assertEquals(mapOf(2L to 2.hours), PeriodComparison.totals(pieces, PeriodComparison.Span(day("2026-11-09"), day("2026-11-14"))))
    }

    @Test
    fun `change - more - less - same - new`() {
        assertEquals(PeriodChange.More(minutes(240)), PeriodComparison.change(minutes(1930), minutes(1690)))
        assertEquals(PeriodChange.Less(minutes(120)), PeriodComparison.change(minutes(552), minutes(672)))
        assertEquals(PeriodChange.Same, PeriodComparison.change(minutes(483), minutes(480)))
        assertEquals(PeriodChange.More(minutes(5)), PeriodComparison.change(minutes(485), minutes(480)))
        assertEquals(PeriodChange.New, PeriodComparison.change(minutes(135), null))
        assertEquals(PeriodChange.New, PeriodComparison.change(minutes(135), 40.seconds))
    }

    @Test
    fun `change is counted in whole minutes - as the totals are shown`() {
        // На экране «10мин» и «5мин»: разница — 5 минут, а не 4 мин 2 с
        assertEquals(PeriodChange.More(minutes(5)), PeriodComparison.change((10 * 60 + 1).seconds, (5 * 60 + 59).seconds))
    }

    @Test
    fun `no history in the previous period - nothing to compare with`() {
        val current = listOf(activity(1) to minutes(60))
        assertNull(PeriodComparison.changes(current, emptyMap()))
        assertEquals(mapOf(1L to PeriodChange.New), PeriodComparison.changes(current, mapOf(2L to minutes(30))))
    }
}
