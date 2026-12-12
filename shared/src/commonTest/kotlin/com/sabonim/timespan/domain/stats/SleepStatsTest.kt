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
import kotlinx.datetime.LocalTime

/** Вкладка «Сон»: какие сессии — ночь, когда легли и встали, обычное время и шкала графика. */
class SleepStatsTest {

    /** Норма сна по умолчанию (AppSettings.DEFAULT_SLEEP_GOAL). */
    private val SEVEN = 7.hours

    private fun sleep(from: String, to: String?, day: String, activityId: Long = 1) = entry(from, to, activityId, sleep = true, logicalDay = day)

    private fun awake(from: String, to: String?, day: String) = entry(from, to, activityId = 2, logicalDay = day)

    @Test
    fun `night scale - noon is zero - midnight is 720 - the morning comes after the evening`() {
        assertEquals(0, SleepStats.nightMinutes(LocalTime(12, 0)))
        assertEquals(690, SleepStats.nightMinutes(LocalTime(23, 30)))
        assertEquals(750, SleepStats.nightMinutes(LocalTime(0, 30)))
        assertEquals(1439, SleepStats.nightMinutes(LocalTime(11, 59)))
        assertEquals(LocalTime(0, 30), SleepStats.clockTime(750))
        assertEquals(LocalTime(8, 24), SleepStats.clockTime(1224))
        // Встали после следующего полудня — время на часах всё равно дневное
        assertEquals(LocalTime(13, 0), SleepStats.clockTime(1500))
    }

    @Test
    fun `the night of a day is the sleep it starts with`() {
        val nights = SleepStats.nights(
            listOf(
                sleep("2026-11-20T00:30", "2026-11-20T08:00", day = "2026-11-20"),
                awake("2026-11-20T08:00", "2026-11-20T14:00", day = "2026-11-20"),
                // Дневной сон ночью не считается
                sleep("2026-11-20T14:00", "2026-11-20T15:00", day = "2026-11-20"),
                awake("2026-11-20T15:00", "2026-11-20T23:40", day = "2026-11-20"),
            ),
        )
        val night = nights.single()
        assertEquals(day("2026-11-20"), night.day)
        assertEquals(at("2026-11-20T00:30"), night.bed)
        assertEquals(at("2026-11-20T08:00"), night.wake)
        assertEquals(750, night.bedMinutes)
        assertEquals(1200, night.wakeMinutes)
        assertEquals(450.minutes, night.slept)
    }

    @Test
    fun `two sleep activities in a row are one night - a day without sleep or with running sleep gives none`() {
        val nights = SleepStats.nights(
            listOf(
                // «В кровати», потом «Сон» — одна ночь
                sleep("2026-11-18T23:00", "2026-11-18T23:40", day = "2026-11-19", activityId = 3),
                sleep("2026-11-18T23:40", "2026-11-19T07:00", day = "2026-11-19"),
                awake("2026-11-19T07:00", "2026-11-19T23:00", day = "2026-11-19"),
                // День начался не со сна (сон не отметили)
                awake("2026-11-20T09:00", "2026-11-20T23:00", day = "2026-11-20"),
                // Сон ещё идёт
                sleep("2026-11-20T23:00", null, day = "2026-11-21"),
            ),
        )
        val night = nights.single()
        assertEquals(day("2026-11-19"), night.day)
        assertEquals(at("2026-11-18T23:00"), night.bed)
        assertEquals(at("2026-11-19T07:00"), night.wake)
        assertEquals(660, night.bedMinutes)
        assertEquals(660 + 480, night.wakeMinutes)
    }

    @Test
    fun `sleep forgotten for days gives no night - not a week-long one that stretches the axis`() {
        // Легли 21-го в 23:00, переключили только 25-го в 08:00 (ещё не обрезано при входе) — куски по дням
        val forgotten = StatsFixtures.split(sleep("2026-11-21T23:00", "2026-11-25T08:00", day = "2026-11-22"), now = at("2026-11-25T09:00"))
        val entries = listOf(sleep("2026-11-20T23:30", "2026-11-21T07:30", day = "2026-11-21")) + forgotten +
            awake("2026-11-25T08:00", "2026-11-25T23:00", day = "2026-11-25")
        val nights = SleepStats.nights(entries)
        assertEquals(listOf(day("2026-11-21")), nights.map { it.day })

        val summary = checkNotNull(SleepStats.summary(nights, SEVEN))
        assertEquals(8.hours, summary.average)
    }

    @Test
    fun `the night the clocks go back is an hour longer than the clock says`() {
        // 25 октября 2026 в Берлине: с 00:30 до 08:30 по часам — девять часов сна
        val night = SleepStats.nights(listOf(sleep("2026-10-25T00:30", "2026-10-25T08:30", day = "2026-10-25"))).single()
        assertEquals(9.hours, night.slept)
        assertEquals(750, night.bedMinutes)
        assertEquals(750 + 540, night.wakeMinutes)
    }

    @Test
    fun `summary - average - usual time - well rested - the axis in whole hours with four equal parts`() {
        val nights = SleepStats.nights(
            listOf(
                sleep("2026-11-19T00:10", "2026-11-19T08:10", day = "2026-11-19"), // 8 ч
                sleep("2026-11-20T01:30", "2026-11-20T07:30", day = "2026-11-20"), // 6 ч
                sleep("2026-11-20T23:20", "2026-11-21T06:20", day = "2026-11-21"), // 7 ч — выспались
            ),
        )
        val summary = checkNotNull(SleepStats.summary(nights, SEVEN))
        assertEquals(7.hours, summary.average)
        assertEquals(2, summary.wellRested)
        // Легли: 23:20, 00:10, 01:30 → в среднем 00:20; встали: 06:20, 08:10, 07:30 → 07:20
        assertEquals(LocalTime(0, 20), SleepStats.clockTime(summary.usualBedMinutes))
        assertEquals(LocalTime(7, 20), SleepStats.clockTime(summary.usualWakeMinutes))
        // Самое раннее «легли» 23:20 → шкала с 23:00; до 08:10 — 9 ч 10 мин → 12 часов, деление — 3 часа
        assertEquals(660, summary.axisFrom)
        assertEquals(660 + 720, summary.axisTo)
    }

    @Test
    fun `well rested nights are counted against the sleep goal`() {
        val nights = SleepStats.nights(
            listOf(
                sleep("2026-11-19T00:10", "2026-11-19T08:10", day = "2026-11-19"), // 8 ч
                sleep("2026-11-20T01:30", "2026-11-20T07:30", day = "2026-11-20"), // 6 ч
                sleep("2026-11-20T23:20", "2026-11-21T06:50", day = "2026-11-21"), // 7,5 ч
            ),
        )
        assertEquals(1, checkNotNull(SleepStats.summary(nights, 8.hours)).wellRested)
        assertEquals(2, checkNotNull(SleepStats.summary(nights, 450.minutes)).wellRested)
        val six = checkNotNull(SleepStats.summary(nights, 6.hours))
        assertEquals(3, six.wellRested)
        assertEquals(6.hours, six.goal)
    }

    @Test
    fun `only the last fourteen nights are shown - no nights - no summary`() {
        val nights = (1..20).map { n ->
            val d = "2026-11-${n.toString().padStart(2, '0')}"
            sleep("${d}T00:00", "${d}T07:00", day = d)
        }
        val summary = checkNotNull(SleepStats.summary(SleepStats.nights(nights), SEVEN))
        assertEquals(SleepStats.NIGHTS, summary.nights.size)
        assertEquals(day("2026-11-07"), summary.nights.first().day)
        assertEquals(day("2026-11-20"), summary.nights.last().day)
        assertNull(SleepStats.summary(emptyList(), SEVEN))
    }

    /** Ночи 1..[count] ноября: легли в [bed] (до [lateFrom] — в полночь), встали в 07:00. */
    private fun novemberNights(count: Int, lateFrom: Int, bed: String) = SleepStats.nights(
        (1..count).map { n ->
            val d = "2026-11-${n.toString().padStart(2, '0')}"
            val start = when {
                n >= lateFrom -> "${d}T$bed"
                // Две самые старые ночи — совсем другие: в сравнение они не входят (только 14 до показанных)
                n <= count - 2 * SleepStats.NIGHTS -> "2026-11-${(n - 1).toString().padStart(2, '0')}T20:00".takeIf { n > 1 } ?: "${d}T00:00"
                else -> "${d}T00:00"
            }
            sleep(start, "${d}T07:00", day = d)
        },
    )

    @Test
    fun `trend - the shown nights against the fourteen before them - later to bed means less sleep`() {
        val trend = checkNotNull(SleepStats.trend(novemberNights(30, lateFrom = 17, bed = "00:30"), SEVEN))
        assertEquals(30, trend.bedMinutes)
        assertEquals(0, trend.wakeMinutes)
        assertEquals(PeriodChange.Less(30.minutes), trend.average)
        assertEquals(day("2026-11-03"), trend.from)
        assertEquals(day("2026-11-16"), trend.to)
    }

    @Test
    fun `trend - fewer than half the nights before the shown ones gives no comparison`() {
        assertNull(SleepStats.trend(novemberNights(SleepStats.NIGHTS + SleepStats.NIGHTS / 2 - 1, lateFrom = 99, bed = "00:00"), SEVEN))
        val enough = SleepStats.trend(novemberNights(SleepStats.NIGHTS + SleepStats.NIGHTS / 2, lateFrom = 99, bed = "00:00"), SEVEN)
        assertEquals(PeriodChange.Same, checkNotNull(enough).average)
    }
}
