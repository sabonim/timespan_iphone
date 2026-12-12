package com.sabonim.timespan.core.time

import kotlin.test.assertEquals
import kotlin.test.Test
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class DayAssignerTest {

    private val zone = TimeZone.of("Europe/Moscow")
    private val oct8 = LocalDate(2026, 10, 8)
    private val oct9 = oct8.plusDays(1)

    /** Сессии встык: каждая длится до начала следующей; последняя открыта. */
    private fun chain(vararg items: Pair<String, Boolean>, closeLastAt: String? = null): List<DaySession> {
        val starts = items.map { LocalDateTime.parse(it.first).toInstant(zone) }
        return items.mapIndexed { i, (_, isSleep) ->
            DaySession(
                id = i.toLong(),
                start = starts[i],
                end = starts.getOrNull(i + 1) ?: closeLastAt?.let { LocalDateTime.parse(it).toInstant(zone) },
                zone = zone,
                isSleep = isSleep,
            )
        }
    }

    private fun assign(sessions: List<DaySession>, now: String = "2026-10-09T23:00") =
        DayAssigner.assign(sessions, previousDay = null, fallbackHour = 4, now = LocalDateTime.parse(now).toInstant(zone))

    @Test
    fun `activities after midnight before sleep belong to previous day`() {
        val days = assign(
            chain(
                "2026-10-08T22:00" to false, // сериал
                "2026-10-09T01:30" to false, // ещё сериал после полуночи
                "2026-10-09T02:00" to true, // сон
                "2026-10-09T09:00" to false, // завтрак
            ),
        )
        assertEquals(listOf(oct8, oct8, oct9, oct9), days.values.toList())
    }

    @Test
    fun `night sleep belongs to the morning it ends in`() {
        val days = assign(chain("2026-10-08T21:00" to false, "2026-10-08T23:30" to true, "2026-10-09T07:00" to false))
        assertEquals(oct9, days[1])
        assertEquals(oct9, days[2])
    }

    @Test
    fun `bed then sleep is one night block`() {
        val days = assign(
            chain(
                "2026-10-08T23:00" to true, // в кровати
                "2026-10-08T23:40" to true, // сон
                "2026-10-09T07:10" to false,
            ),
        )
        assertEquals(listOf(oct9, oct9, oct9), days.values.toList())
    }

    @Test
    fun `open afternoon nap stays today`() {
        // Если бы дневной сон считался ночным, открытый сон после полудня ушёл бы в завтра
        val days = assign(chain("2026-10-08T10:00" to false, "2026-10-08T14:00" to true), now = "2026-10-08T14:30")
        assertEquals(oct8, days[1])
    }

    @Test
    fun `long sleep counts as night even when started outside the window`() {
        // Сон с 16:00 до 01:00 (9 ч): по окну не ночной, по длине — ночной; проснулся 9-го
        val days = assign(chain("2026-10-08T15:00" to false, "2026-10-08T16:00" to true, "2026-10-09T01:00" to false))
        assertEquals(listOf(oct8, oct9, oct9), days.values.toList())
    }

    @Test
    fun `two nights in a row get their own days`() {
        val days = assign(
            chain(
                "2026-10-07T23:00" to true,
                "2026-10-08T07:00" to false,
                "2026-10-08T23:00" to true,
                "2026-10-09T07:00" to false,
            ),
        )
        assertEquals(listOf(oct8, oct8, oct9, oct9), days.values.toList())
    }

    @Test
    fun `fallback hour counts wall clock hours on spring forward day`() {
        val berlin = TimeZone.of("Europe/Berlin")
        // 29.03.2026 в Берлине часы переводят вперёд: 02:00 → 03:00
        val start = LocalDateTime.parse("2026-03-29T04:30").toInstant(berlin)
        val days = DayAssigner.assign(listOf(DaySession(1, start, null, berlin, false)), null, 4, start)
        assertEquals(LocalDate(2026, 3, 29), days[1])
    }

    @Test
    fun `fallback hour counts wall clock hours on fall back day`() {
        val berlin = TimeZone.of("Europe/Berlin")
        // 25.10.2026 в Берлине часы переводят назад: 03:00 → 02:00
        val start = LocalDateTime.parse("2026-10-25T03:30").toInstant(berlin)
        val days = DayAssigner.assign(listOf(DaySession(1, start, null, berlin, false)), null, 4, start)
        assertEquals(LocalDate(2026, 10, 24), days[1])
    }

    @Test
    fun `without sleep the fallback hour splits days`() {
        val days = assign(
            chain(
                "2026-10-08T23:00" to false,
                "2026-10-09T03:59" to false,
                "2026-10-09T04:00" to false,
            ),
        )
        assertEquals(listOf(oct8, oct8, oct9), days.values.toList())
    }

    @Test
    fun `day never goes back after early wake up`() {
        // Проснулся в 03:00 — уже новый день; дела в 03:30 не возвращаются во вчера
        val days = assign(chain("2026-10-08T22:00" to true, "2026-10-09T03:00" to false, "2026-10-09T03:30" to false))
        assertEquals(listOf(oct9, oct9, oct9), days.values.toList())
    }

    @Test
    fun `open evening sleep belongs to tomorrow`() {
        val days = assign(chain("2026-10-08T20:00" to false, "2026-10-08T23:00" to true), now = "2026-10-09T01:00")
        assertEquals(oct9, days[1])
    }

    @Test
    fun `open sleep after midnight belongs to today`() {
        val days = assign(chain("2026-10-08T20:00" to false, "2026-10-09T01:00" to true), now = "2026-10-09T03:00")
        assertEquals(oct9, days[1])
    }

    @Test
    fun `previous day seeds the first session`() {
        val days = DayAssigner.assign(
            chain("2026-10-09T01:00" to false),
            previousDay = oct9,
            fallbackHour = 4,
            now = LocalDateTime.parse("2026-10-09T02:00").toInstant(zone),
        )
        assertEquals(oct9, days[0])
    }

    @Test
    fun `each session uses its own time zone`() {
        val tokyo = TimeZone.of("Asia/Tokyo")
        // 05:00 в Токио = 23:00 по Москве и 20:00 UTC: верный ответ даёт только зона сессии
        val start = LocalDateTime.parse("2026-10-09T05:00").toInstant(tokyo)
        val days = DayAssigner.assign(
            listOf(DaySession(1, start, null, tokyo, isSleep = false)),
            previousDay = null,
            fallbackHour = 4,
            now = start,
        )
        assertEquals(oct9, days[1])
    }

    @Test
    fun `trip across time zones keeps each session in its own zone`() {
        val tokyo = TimeZone.of("Asia/Tokyo")
        val moscowEvening = LocalDateTime.parse("2026-10-08T22:00").toInstant(zone)
        // Прилетел: 10:00 9-го по Токио (04:00 по Москве)
        val tokyoMorning = LocalDateTime.parse("2026-10-09T10:00").toInstant(tokyo)
        val days = DayAssigner.assign(
            listOf(
                DaySession(1, moscowEvening, tokyoMorning, zone, isSleep = false),
                DaySession(2, tokyoMorning, null, tokyo, isSleep = false),
            ),
            previousDay = null,
            fallbackHour = 4,
            now = tokyoMorning,
        )
        assertEquals(listOf(oct8, oct9), days.values.toList())
    }

    // ── Поздний отход ко сну (решение пользователя): легли до полудня — бодрствование ещё вчера ──

    private val berlin = TimeZone.of("Europe/Berlin")

    private fun berlinChain(vararg items: Pair<String, Boolean>, closeLastAt: String? = null): List<DaySession> {
        val starts = items.map { LocalDateTime.parse(it.first).toInstant(berlin) }
        return items.mapIndexed { i, (_, sleep) ->
            DaySession(
                id = i.toLong() + 1,
                start = starts[i],
                end = starts.getOrNull(i + 1) ?: closeLastAt?.let { LocalDateTime.parse(it).toInstant(berlin) },
                zone = berlin,
                isSleep = sleep,
            )
        }
    }

    private fun assignBerlin(sessions: List<DaySession>, now: String) =
        DayAssigner.assign(sessions, previousDay = null, fallbackHour = 5, now = LocalDateTime.parse(now).toInstant(berlin))

    @Test
    fun `stayed up all night and went to bed at six - the morning hours are still yesterday`() {
        // Как 10.10: проснулись в 15:40, всю ночь дела, в 5:10 — ещё дело, легли в 6:06, встали в 14:42
        val days = assignBerlin(
            berlinChain(
                "2026-10-24T15:40" to false,
                "2026-10-25T01:00" to false, // ночь перевода часов
                "2026-10-25T05:10" to false,
                "2026-10-25T06:06" to true,
                "2026-10-25T14:42" to false,
            ),
            now = "2026-10-25T15:00",
        )
        val oct24 = LocalDate.parse("2026-10-24")
        val oct25 = LocalDate.parse("2026-10-25")
        assertEquals(listOf(oct24, oct24, oct24, oct25, oct25), days.values.toList())
    }

    @Test
    fun `still asleep after six - once the sleep is night - the hours before are yesterday`() {
        // Сон с 6:06 — после ночного окна, ночным он становится через 3 часа
        val days = assignBerlin(
            berlinChain("2026-10-24T15:40" to false, "2026-10-25T05:10" to false, "2026-10-25T06:06" to true),
            now = "2026-10-25T09:10",
        )
        assertEquals(LocalDate.parse("2026-10-24"), days[2])
        assertEquals(LocalDate.parse("2026-10-25"), days[3])
    }

    @Test
    fun `not in bed by noon - the fallback hour starts the new day`() {
        // Не спали ночь и легли только в 13:00 — утро уже новый день
        val days = assignBerlin(
            berlinChain("2026-10-24T15:40" to false, "2026-10-25T05:10" to false, "2026-10-25T13:00" to true, "2026-10-25T20:00" to false),
            now = "2026-10-25T21:00",
        )
        assertEquals(LocalDate.parse("2026-10-25"), days[2])
    }

    @Test
    fun `no sleep yet - the fallback hour - recounted once the sleep comes`() {
        val awake = assignBerlin(berlinChain("2026-10-24T15:40" to false, "2026-10-25T05:10" to false), now = "2026-10-25T05:30")
        assertEquals(LocalDate.parse("2026-10-25"), awake[2])
    }

    @Test
    fun `a short nap before a late bedtime does not split the day either`() {
        // Не спали ночь, в 7 задремали на полчаса, легли в 10 — всё до 10 ещё вчера
        val days = assignBerlin(
            berlinChain(
                "2026-10-24T15:40" to false,
                "2026-10-25T05:10" to false,
                "2026-10-25T07:00" to true,
                "2026-10-25T07:30" to false,
                "2026-10-25T10:00" to true,
                "2026-10-25T18:00" to false,
            ),
            now = "2026-10-25T19:00",
        )
        val oct24 = LocalDate.parse("2026-10-24")
        assertEquals(listOf(oct24, oct24, oct24, oct24), days.values.take(4))
        assertEquals(LocalDate.parse("2026-10-25"), days[5])
    }
}
