package com.sabonim.timespan.core.time

import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Долгая сессия режется по дням запасной границей (решение пользователя 2026-11-24). */
class DaySplitterTest {

    private val zone = TimeZone.of("Europe/Berlin")

    private fun at(text: String): Instant = LocalDateTime.parse(text).toInstant(zone)
    private fun day(text: String): LocalDate = LocalDate.parse(text)

    @Test
    fun `sleep forgotten for six days gives each following day to the sleep - today is today`() {
        val pieces = DaySplitter.pieces(at("2026-11-18T06:05"), null, zone, day("2026-11-18"), 4, at("2026-11-24T16:21"))
        assertEquals((18..24).map { day("2026-11-$it") }, pieces.map { it.day })
        assertEquals(at("2026-11-18T06:05"), pieces.first().from)
        assertEquals(at("2026-11-19T04:00"), pieces.first().to)
        assertEquals(at("2026-11-23T04:00"), pieces[5].from)
        assertEquals(at("2026-11-24T04:00"), pieces[5].to)
        // Последний кусок идёт
        assertEquals(at("2026-11-24T04:00"), pieces.last().from)
        assertEquals(null, pieces.last().to)
    }

    @Test
    fun `ordinary night and staying up till morning are not cut`() {
        // Ночь 23:00–13:00: день — 19-е, граница 20-го далеко
        assertEquals(1, DaySplitter.pieces(at("2026-11-18T23:00"), at("2026-11-19T13:00"), zone, day("2026-11-19"), 4, at("2026-11-19T14:00")).size)
        // Сериал 22:00–06:00 перед поздним сном — ещё вчера, хотя прошёл 4:00 (до полудня не режется)
        assertEquals(1, DaySplitter.pieces(at("2026-11-18T22:00"), at("2026-11-19T06:00"), zone, day("2026-11-18"), 4, at("2026-11-19T07:00")).size)
    }

    @Test
    fun `cut appears once the session reaches noon of the next day`() {
        val start = at("2026-11-18T09:00")
        assertEquals(day("2026-11-18"), DaySplitter.lastDay(start, null, zone, day("2026-11-18"), 4, at("2026-11-19T11:59")))
        val pieces = DaySplitter.pieces(start, null, zone, day("2026-11-18"), 4, at("2026-11-19T12:01"))
        assertEquals(listOf(day("2026-11-18"), day("2026-11-19")), pieces.map { it.day })
        assertEquals(at("2026-11-19T04:00"), pieces[1].from)
    }

    @Test
    fun `boundary follows the setting and the wall clock across a DST change`() {
        // 25 октября в Берлине часы переводят назад: граница всё равно в 6:00 на циферблате
        val pieces = DaySplitter.pieces(at("2026-10-24T08:00"), at("2026-10-26T20:00"), zone, day("2026-10-24"), 6, at("2026-10-27T00:00"))
        assertEquals(listOf(at("2026-10-25T06:00"), at("2026-10-26T06:00")), pieces.drop(1).map { it.from })
    }

    @Test
    fun `a session started after the first boundary is not given an empty piece`() {
        // Логический день 18-е (поздний сон), но начата уже после 4:00 19-го
        val pieces = DaySplitter.pieces(at("2026-11-19T05:00"), at("2026-11-20T15:00"), zone, day("2026-11-18"), 4, at("2026-11-20T16:00"))
        assertEquals(listOf(day("2026-11-19"), day("2026-11-20")), pieces.map { it.day })
        assertEquals(at("2026-11-19T05:00"), pieces.first().from)
    }

    @Test
    fun `night longer than a day belongs to the day it began - the next session to the day it ended`() {
        val sessions = listOf(
            DaySession(1, at("2026-11-17T20:00"), at("2026-11-18T06:05"), zone, isSleep = false),
            DaySession(2, at("2026-11-18T06:05"), at("2026-11-24T16:00"), zone, isSleep = true),
            DaySession(3, at("2026-11-24T16:00"), null, zone, isSleep = false),
        )
        val days = DayAssigner.assign(sessions, previousDay = null, fallbackHour = 4, now = at("2026-11-24T17:00"))
        assertEquals(day("2026-11-18"), days[2])
        assertEquals(day("2026-11-24"), days[3])
    }
}
