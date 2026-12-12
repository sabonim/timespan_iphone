package com.sabonim.timespan.domain.tracking

import com.sabonim.timespan.core.time.at
import com.sabonim.timespan.core.time.instantsIn
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.plusDays
import com.sabonim.timespan.core.time.toDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * «Выбрать время…» в меню иконки (SPEC.md, «Трекинг»): человек называет
 * время на циферблате или сколько минут уже занят делом.
 */
object StartTimeRules {

    /** Больше суток назад «начало» по циферблату не выбрать — это уже правка ленты дня. */
    const val MAX_MINUTES_AGO = 24 * 60

    /**
     * Момент, когда началось дело, начатое в [time]: сегодня, а если это время
     * ещё не наступило — вчера (в 00:30 «в 23:50» — это вчерашний вечер).
     * Время на циферблате: в день перевода часов попавшее в «дыру» время
     * сдвигается вперёд (так делает java.time).
     */
    fun startAt(time: LocalTime, now: Instant, zone: TimeZone): Instant {
        val today = now.toDate(zone)
        val candidate = today.at(time, zone)
        return if (candidate <= now) candidate else today.minusDays(1).at(time, zone)
    }

    /**
     * С какого момента дело на самом деле начнётся: не раньше начала текущего
     * (правило TrackingService.switchTo) — чтобы окно показало это заранее.
     */
    fun effectiveStart(requested: Instant, currentStart: Instant?): Instant =
        if (currentStart != null && requested < currentStart) currentStart else requested

    /**
     * Момент с временем на циферблате [time] для правки ленты дня: из
     * вчера/сегодня/завтра — сначала те, что внутри [within] (вставка — внутри
     * своего дела, даже если оно длиннее 12 часов), из них — ближайший к
     * [reference]. «23:30» у сна, начавшегося в 00:30, — вчерашний вечер.
     * В день перевода часов назад время встречается дважды — берутся оба.
     */
    fun nearest(time: LocalTime, reference: Instant, zone: TimeZone, within: ClosedRange<Instant>? = null): Instant {
        val date = reference.toDate(zone)
        val candidates = (-1L..1L).flatMap { offset ->
            date.plusDays(offset).atTime(time).instantsIn(zone)
        }.distinct()
        val inside = within?.let { range -> candidates.filter { it in range } }.orEmpty()
        return inside.ifEmpty { candidates }.minBy { (reference - it).absoluteValue }
    }

    /** «Сколько назад» для TrackingService.switchTo. */
    fun agoOf(start: Instant, now: Instant): Duration = (now - start).coerceAtLeast(Duration.ZERO)
}
