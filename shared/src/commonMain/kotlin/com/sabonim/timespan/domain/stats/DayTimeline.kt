package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.core.time.plusDays
import com.sabonim.timespan.core.time.toDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlin.time.Duration
import kotlin.time.Instant

/** Кусок дела на шкале суток: [from]..[to] — доли суток, 0..1; [duration] — сколько это времени. */
data class TimelinePiece(val activity: TrackedActivity, val from: Float, val to: Float, val duration: Duration)

/**
 * Полоса суток «Недели» и «Месяца» (SPEC.md, «Статистика»): каждый день — шкала
 * 0–24 ч по часам на стене.
 * Здесь день календарный, а не логический: шкала показывает, в котором часу что
 * было, и ночной сон делится на вечер одного дня и утро следующего. Время — в
 * поясе самой сессии; в день перевода часов сутки длиной 23 или 25 часов.
 */
object DayTimeline {

    /** Куски дел по дням [from]..[to]; идущее дело — до [now]. */
    fun pieces(entries: List<SessionEntry>, from: LocalDate, to: LocalDate, now: Instant): Map<LocalDate, List<TimelinePiece>> {
        val days = HashMap<LocalDate, MutableList<TimelinePiece>>()
        for (entry in entries) {
            val session = entry.session
            val start = session.start
            val end = session.end ?: now
            // Идущее дело, а часы перевели назад, раньше его начала: рисовать нечего (закрытые так не бывают)
            if (end <= start) continue
            var date = maxOf(start.toDate(session.zone), from)
            while (date <= to) {
                val dayStart = date.atStartOfDayIn(session.zone)
                if (dayStart >= end) break
                val dayEnd = date.plusDays(1).atStartOfDayIn(session.zone)
                val a = maxOf(start, dayStart)
                val b = minOf(end, dayEnd)
                if (b > a) {
                    val length = (dayEnd - dayStart).inWholeMilliseconds.toFloat()
                    days.getOrPut(date) { mutableListOf() } += TimelinePiece(
                        entry.activity,
                        (a - dayStart).inWholeMilliseconds / length,
                        (b - dayStart).inWholeMilliseconds / length,
                        b - a,
                    )
                }
                date = date.plusDays(1)
            }
        }
        return days
    }

    /** Дела дня по убыванию времени — для итогов дня и иконок сверху. */
    fun totals(pieces: List<TimelinePiece>): List<Pair<TrackedActivity, Duration>> =
        pieces.groupBy { it.activity.id }
            .map { (_, list) -> list.first().activity to list.fold(Duration.ZERO) { sum, piece -> sum + piece.duration } }
            .sortedByDescending { it.second }
}
