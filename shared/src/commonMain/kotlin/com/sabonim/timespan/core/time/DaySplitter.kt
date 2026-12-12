package com.sabonim.timespan.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** Часть сессии, пришедшаяся на логический день [day]: [from]..[to]; to = null — идёт сейчас. */
data class DayPiece(val day: LocalDate, val from: Instant, val to: Instant?)

/**
 * Долгая сессия делится по дням (решение пользователя 2026-11-24): забыли переключить «Сон» на
 * неделю — каждый следующий день целиком сон, а «сегодня» в статистике — сегодняшняя дата, а
 * не день, когда легли. Режет запасная граница дня («Новый день начинается в»), та же, что делит
 * дни без сна.
 *
 * Обычные дни не режутся: сессия делится, только если дотянула до полудня следующего за её
 * логическим днём ([DayRules.LATE_BEDTIME_LIMIT]) — так поздний отход ко сну и долгая ночь
 * остаются, как решено правилом «Граница дня». Дотянула — режется на каждой границе, которую
 * прошла. Логический день самой сессии (первый кусок) считает [DayAssigner].
 */
object DaySplitter {

    /**
     * Куски сессии [start]..[end] (end = null — идёт, тогда до [now]) логического дня [logicalDay]
     * в поясе [zone]. Сессия не режется — один кусок, равный ей.
     */
    fun pieces(start: Instant, end: Instant?, zone: TimeZone, logicalDay: LocalDate, fallbackHour: Int, now: Instant): List<DayPiece> {
        val until = end ?: now
        if (until <= at(logicalDay.plusDays(1), DayRules.LATE_BEDTIME_LIMIT, zone)) return listOf(DayPiece(logicalDay, start, end))
        val result = ArrayList<DayPiece>()
        var day = logicalDay
        var from = start
        val boundaryTime = LocalTime(fallbackHour, 0)
        while (true) {
            val next = day.plusDays(1)
            val boundary = at(next, boundaryTime, zone)
            if (boundary >= until) break
            // Сессия начата уже после границы (бодрствование перед поздним сном) — кусок дня пуст
            if (boundary > from) {
                result += DayPiece(day, from, boundary)
                from = boundary
            }
            day = next
        }
        result += DayPiece(day, from, end)
        return result
    }

    /** День последнего куска — «сегодня» для идущей сессии. */
    fun lastDay(start: Instant, end: Instant?, zone: TimeZone, logicalDay: LocalDate, fallbackHour: Int, now: Instant): LocalDate =
        pieces(start, end, zone, logicalDay, fallbackHour, now).last().day

    // Время на циферблате, а не прошедшие часы: в день перевода часов граница остаётся «в 4:00»
    private fun at(day: LocalDate, time: LocalTime, zone: TimeZone): Instant = day.at(time, zone)
}
