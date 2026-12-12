package com.sabonim.timespan.domain.tracking

import com.sabonim.timespan.domain.model.Session
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** Сессия, какой она станет после правки; [id] = null — новая. */
data class PlannedSession(
    val id: Long?,
    val activityId: Long,
    val start: Instant,
    /** null — идёт сейчас. */
    val end: Instant?,
    val zone: TimeZone,
)

/**
 * Что сделает правка ленты: каким станет затронутый кусок истории и какие
 * дела пропадут целиком (о них окно предупреждает заранее — решение пользователя).
 */
data class TimelinePlan(
    val result: List<PlannedSession>,
    /** Сессии других дел, от которых ничего не останется (в том числе обрезки короче минимума). */
    val removed: List<Session>,
)

/**
 * Единственное правило правки ленты дня (SPEC.md, «Трекинг» и «Статистика» →
 * «День»): «записать дело X на отрезок [from, to]». Через него выражены все
 * правки — смена дела, сдвиг начала и конца, вставка пропущенного:
 *
 * - соседей отрезок обрезает, накрытые целиком — удаляет;
 * - дело, внутри которого отрезок, делится на две части;
 * - обрезки короче [TrackingRules.MIN_SESSION] не остаются: их забирает X;
 * - одинаковые дела подряд склеиваются (как при переключении);
 * - идущая сессия сохраняет свой id: на нём держатся «не беспокоить до смены»
 *   и напоминание в шторке — правка истории не «переключение».
 *
 * Чистая функция: ей пользуются и TrackingService (запись), и окно правки
 * (предупреждение) — поэтому предупреждение и результат не расходятся.
 */
object TimelinePlanner {

    /**
     * @param window сессии по порядку, которые пересекают [from, to] или касаются
     *   его концами (соседи нужны, чтобы склеить одинаковые дела).
     * @param to null — «до сейчас и дальше»: X станет идущей сессией.
     */
    fun plan(window: List<Session>, activityId: Long, from: Instant, to: Instant?, now: Instant, zone: TimeZone): TimelinePlan {
        require(from <= now) { "edit starts in the future" }
        if (to != null) {
            require(from < to) { "edit is empty" }
            require(to <= now) { "edit ends in the future" }
        }
        val pieces = mutableListOf<PlannedSession>()
        val removed = mutableListOf<Session>()
        var xStart = from
        var xEnd = to
        // Сессии, которые разрезаются: зона X — как у дела, на месте которого он встаёт
        val xZone = window.firstOrNull { overlaps(it, from, to) }?.zone ?: zone

        for (s in window) {
            if (!overlaps(s, from, to)) {
                pieces += s.planned()
                continue
            }
            val left = if (s.start < from) PlannedSession(s.id, s.activityId, s.start, from, s.zone) else null
            val right = if (to != null && (s.end == null || s.end > to)) {
                PlannedSession(if (left == null) s.id else null, s.activityId, to, s.end, s.zone)
            } else {
                null
            }
            // Обрезок короче минимума — случайный хвост: его забирает X
            var survives = false
            if (left != null) {
                if (from - left.start < TrackingRules.MIN_SESSION) {
                    xStart = left.start
                } else {
                    pieces += left
                    survives = true
                }
            }
            if (right != null) {
                if ((right.end ?: now) - right.start < TrackingRules.MIN_SESSION) {
                    xEnd = right.end
                } else {
                    pieces += right
                    survives = true
                }
            }
            // От дела ничего не осталось — оно пропадёт, об этом предупредить
            if (!survives && s.activityId != activityId) removed += s
        }
        pieces += PlannedSession(null, activityId, xStart, xEnd, xZone)
        val merged = merge(pieces.sortedBy { it.start })
        return TimelinePlan(keepRunningId(merged, window.firstOrNull { it.end == null }), removed)
    }

    /** Идущая после правки сессия получает id прежней идущей. */
    private fun keepRunningId(result: List<PlannedSession>, oldRunning: Session?): List<PlannedSession> {
        if (oldRunning == null) return result
        val running = result.indexOfFirst { it.end == null }
        if (running < 0 || result[running].id == oldRunning.id) return result
        return result.mapIndexed { index, p ->
            when {
                index == running -> p.copy(id = oldRunning.id)
                // Кусок, который носил этот id, становится новой (закрытой) сессией
                p.id == oldRunning.id -> p.copy(id = null)
                else -> p
            }
        }
    }

    /** Пересекает ли сессия отрезок (касание концами — не пересечение). */
    private fun overlaps(s: Session, from: Instant, to: Instant?): Boolean {
        val endsAfterFrom = s.end == null || s.end > from
        val startsBeforeTo = to == null || s.start < to
        return endsAfterFrom && startsBeforeTo
    }

    /** Склеить одинаковые дела подряд; у склеенной — id первой существующей сессии. */
    private fun merge(sorted: List<PlannedSession>): List<PlannedSession> {
        val out = mutableListOf<PlannedSession>()
        for (p in sorted) {
            val last = out.lastOrNull()
            if (last != null && last.activityId == p.activityId && last.end == p.start) {
                out[out.lastIndex] = last.copy(id = last.id ?: p.id, end = p.end)
            } else {
                out += p
            }
        }
        return out
    }

    private fun Session.planned() = PlannedSession(id, activityId, start, end, zone)
}
