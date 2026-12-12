package com.sabonim.timespan.domain.tracking

import com.sabonim.timespan.core.time.toTime
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Европа/Берлин: там переводят часы — «во сколько» считается по циферблату. */
class StartTimeRulesTest {

    private val zone = TimeZone.of("Europe/Berlin")
    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    @Test
    fun `time earlier today is today`() {
        assertEquals(at("2026-10-08T14:40"), StartTimeRules.startAt(LocalTime(14, 40), at("2026-10-08T15:30"), zone))
    }

    @Test
    fun `time that has not come yet is yesterday`() {
        // В 00:30 «в 23:50» — вчерашний вечер, а не завтрашний
        assertEquals(at("2026-10-07T23:50"), StartTimeRules.startAt(LocalTime(23, 50), at("2026-10-08T00:30"), zone))
    }

    @Test
    fun `clock time across the autumn change`() {
        // 25 октября в 03:00 часы переводят назад: «в 01:30» — 4 часа назад, а не 3
        val now = at("2026-10-25T04:30")
        val start = StartTimeRules.startAt(LocalTime(1, 30), now, zone)
        assertEquals(4.hours, now - start)
    }

    @Test
    fun `start never goes before the current activity`() {
        val current = at("2026-10-08T15:00")
        assertEquals(current, StartTimeRules.effectiveStart(at("2026-10-08T14:00"), current))
        assertEquals(at("2026-10-08T15:10"), StartTimeRules.effectiveStart(at("2026-10-08T15:10"), current))
        assertEquals(at("2026-10-08T14:00"), StartTimeRules.effectiveStart(at("2026-10-08T14:00"), null))
    }

    @Test
    fun `ago is never negative`() {
        assertEquals(Duration.ZERO, StartTimeRules.agoOf(at("2026-10-08T15:10"), at("2026-10-08T15:00")))
        assertEquals(25.minutes, StartTimeRules.agoOf(at("2026-10-08T14:35"), at("2026-10-08T15:00")))
    }

    @Test
    fun `nearest clock time crosses midnight in both directions`() {
        // Сон с 00:30 — «23:30» это вчерашний вечер, а не сегодняшний
        assertEquals(at("2026-10-07T23:30"), StartTimeRules.nearest(LocalTime(23, 30), at("2026-10-08T00:30"), zone))
        // Дело до 23:50 — «00:10» это уже завтра
        assertEquals(at("2026-10-09T00:10"), StartTimeRules.nearest(LocalTime(0, 10), at("2026-10-08T23:50"), zone))
        assertEquals(at("2026-10-08T14:00"), StartTimeRules.nearest(LocalTime(14, 0), at("2026-10-08T15:30"), zone))
    }

    @Test
    fun `insert time prefers the moment inside its activity - even after 12 hours`() {
        // Работа 08:00–22:00; «с 21:00» — сегодняшний вечер, хотя вчерашние 21:00 ближе к началу
        val within = at("2026-10-08T08:00")..at("2026-10-08T22:00")
        assertEquals(at("2026-10-08T21:00"), StartTimeRules.nearest(LocalTime(21, 0), at("2026-10-08T08:00"), zone, within))
    }

    @Test
    fun `repeated hour of the autumn change - both are considered`() {
        // 25 октября 02:30 бывает дважды; рядом с 03:30 (уже зимнее время) — ближайшие 02:30 зимние
        val reference = at("2026-10-25T03:30")
        val picked = StartTimeRules.nearest(LocalTime(2, 30), reference, zone)
        assertEquals(1.hours, reference - picked)
    }

    @Test
    fun `skipped hour of the spring change moves forward`() {
        val picked = StartTimeRules.nearest(LocalTime(2, 30), at("2026-03-29T05:00"), zone)
        assertEquals(LocalTime(3, 30), picked.toTime(zone))
    }
}
