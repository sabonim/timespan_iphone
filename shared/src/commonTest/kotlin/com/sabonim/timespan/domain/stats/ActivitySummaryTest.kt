package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.stats.StatsFixtures.at
import com.sabonim.timespan.domain.stats.StatsFixtures.day
import com.sabonim.timespan.domain.stats.StatsFixtures.entry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone

/** Сводка активности: итоги, средние, недели, дни недели, часы суток, рекорды. */
class ActivitySummaryTest {

    // Суббота
    private val today = day("2026-11-21")
    private val now = at("2026-11-21T20:00")

    private fun hours(n: Long) = n.hours

    private fun summary(vararg entries: com.sabonim.timespan.domain.model.SessionEntry, weekStart: DayOfWeek = DayOfWeek.MONDAY) =
        checkNotNull(ActivitySummaryCalculator.summary(entries.toList(), today, weekStart, now))

    @Test
    fun `no sessions - no summary`() {
        assertNull(ActivitySummaryCalculator.summary(emptyList(), today, DayOfWeek.MONDAY, now))
    }

    @Test
    fun `totals and averages - per day counts only the days it happened - per week counts all the history`() {
        // 14 дней истории (8..21 ноября), занятия в три дня: 2 + 4 + 1 = 7 часов
        val s = summary(
            entry("2026-11-08T10:00", "2026-11-08T12:00"),
            entry("2026-11-15T10:00", "2026-11-15T12:00"),
            entry("2026-11-15T18:00", "2026-11-15T20:00"),
            entry("2026-11-21T09:00", "2026-11-21T10:00"),
        )
        assertEquals(hours(7), s.total)
        assertEquals(140.minutes, s.perActiveDay)
        assertEquals(210.minutes, s.perWeek)
        assertEquals(day("2026-11-08"), s.firstDay)
        assertEquals(DayRecord(hours(4), day("2026-11-15")), s.busiestDay)
        assertEquals(DayRecord(hours(2), day("2026-11-08")), s.longestSession)
    }

    @Test
    fun `less than a week of history - per week is everything recorded`() {
        val s = summary(entry("2026-11-19T10:00", "2026-11-19T12:00"), entry("2026-11-20T10:00", "2026-11-20T11:00"))
        assertEquals(hours(3), s.perWeek)
    }

    @Test
    fun `a running session grows to now and can be the longest`() {
        val s = summary(entry("2026-11-20T10:00", "2026-11-20T11:00"), entry("2026-11-21T17:00", null))
        assertEquals(hours(4), s.total)
        assertEquals(DayRecord(hours(3), today), s.longestSession)
    }

    @Test
    fun `twelve weeks - the current one last - the week starts on the chosen day`() {
        // Воскресенье 15-го и понедельник 16-го: с понедельника это разные недели, с воскресенья — одна
        val sunday = entry("2026-11-15T10:00", "2026-11-15T11:00")
        val monday = entry("2026-11-16T10:00", "2026-11-16T12:00")
        val fromMonday = summary(sunday, monday).weeks
        assertEquals(12, fromMonday.size)
        assertEquals(WeekTotal(day("2026-11-16"), hours(2)), fromMonday.last())
        assertEquals(WeekTotal(day("2026-11-09"), hours(1)), fromMonday[10])
        assertEquals(day("2026-08-31"), fromMonday.first().start)
        val fromSunday = summary(sunday, monday, weekStart = DayOfWeek.SUNDAY).weeks
        assertEquals(WeekTotal(day("2026-11-15"), hours(3)), fromSunday.last())
        assertEquals(Duration.ZERO, fromSunday[10].duration)
    }

    @Test
    fun `weekdays - time on that weekday divided by how many such days passed`() {
        // С воскресенья 8-го по субботу 21-ю: каждого дня недели по два. Два понедельника — 1 и 3 часа; среда одна из двух — 2 часа
        val s = summary(
            entry("2026-11-08T08:00", "2026-11-08T08:30"),
            entry("2026-11-09T10:00", "2026-11-09T11:00"),
            entry("2026-11-16T10:00", "2026-11-16T13:00"),
            entry("2026-11-18T10:00", "2026-11-18T12:00"),
        )
        assertEquals(DayOfWeek.MONDAY, s.weekdays.first().first)
        assertEquals(hours(2), s.weekdays.first { it.first == DayOfWeek.MONDAY }.second)
        assertEquals(hours(1), s.weekdays.first { it.first == DayOfWeek.WEDNESDAY }.second)
        assertEquals(Duration.ZERO, s.weekdays.first { it.first == DayOfWeek.FRIDAY }.second)
        assertEquals(DayOfWeek.SUNDAY, summary(entry("2026-11-09T10:00", "2026-11-09T11:00"), weekStart = DayOfWeek.SUNDAY).weekdays.first().first)
    }

    @Test
    fun `hours of the day - a session is split by the wall clock`() {
        val hours = ActivitySummaryCalculator.hours(listOf(entry("2026-11-20T17:30", "2026-11-20T19:15")), now)
        assertEquals(30.minutes, hours[17])
        assertEquals(60.minutes, hours[18])
        assertEquals(15.minutes, hours[19])
        assertEquals(105.minutes, hours.fold(Duration.ZERO, Duration::plus))
    }

    @Test
    fun `the night the clocks go back - the second hour runs twice`() {
        // 25 октября 2026 в Берлине 03:00 → 02:00: с 01:30 до 03:30 по часам прошло три часа
        val hours = ActivitySummaryCalculator.hours(listOf(entry("2026-10-25T01:30", "2026-10-25T03:30")), now)
        assertEquals(30.minutes, hours[1])
        assertEquals(120.minutes, hours[2])
        assertEquals(30.minutes, hours[3])
    }

    @Test
    fun `a zone that moves the clock by half an hour - the hours still add up and the count ends`() {
        // Лорд-Хау, 5 апреля 2026: в 02:00 часы переводят на 01:30. С 01:00 до 03:00 по часам прошло 2,5 часа;
        // «начало часа плюс час» в момент перевода даёт тот же момент — счёт часов тогда не кончался
        val zone = TimeZone.of("Australia/Lord_Howe")
        val hours = ActivitySummaryCalculator.hours(listOf(entry("2026-04-05T01:00", "2026-04-05T03:00", zone = zone)), now)
        assertEquals(90.minutes, hours[1])
        assertEquals(60.minutes, hours[2])
        assertEquals(150.minutes, hours.fold(Duration.ZERO, Duration::plus))
    }

    @Test
    fun `the usual two hours wrap over midnight`() {
        // 23-й час — час, нулевой — два: вместе три, больше, чем нулевой с первым (2,5 ч). Без перехода
        // через полночь 23-й час посчитался бы сам с собой, и ответом стал бы нулевой
        val byHour = MutableList(24) { Duration.ZERO }
        byHour[23] = hours(1)
        byHour[0] = hours(2)
        byHour[1] = 30.minutes
        assertEquals(23, ActivitySummaryCalculator.peakHour(byHour))
    }

    @Test
    fun `hour levels are relative to the busiest hour - the usual time may cross midnight`() {
        val s = summary(
            entry("2026-11-19T23:00", "2026-11-20T01:00", logicalDay = "2026-11-19"),
            entry("2026-11-20T23:00", "2026-11-21T00:30", logicalDay = "2026-11-20"),
            entry("2026-11-21T12:00", "2026-11-21T12:20"),
        )
        // 23-й час — 2 ч, нулевой — 1,5 ч, 12-й — 20 мин (шестая часть самого долгого)
        assertEquals(ActivityCalendar.MAX_LEVEL, s.hourLevels[23])
        assertEquals(3, s.hourLevels[0])
        assertEquals(1, s.hourLevels[12])
        assertEquals(0, s.hourLevels[5])
        assertEquals(23, s.peakHour)
    }
}
