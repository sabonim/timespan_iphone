package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.SessionEntry
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** Помодоро внутри одного дела: помидорки (каждый фокус, в том числе недоделанный) и время фокуса. */
data class SessionFocus(val pomodoros: Int, val focus: Duration) {
    val isEmpty: Boolean get() = pomodoros == 0 && focus == Duration.ZERO

    companion object {
        val NONE = SessionFocus(0, Duration.ZERO)
    }
}

/**
 * Помодоро в статистике дня (SPEC.md, «Статистика»): помодоро не привязан к
 * сессии (правка ленты режет сессии), поэтому делится по времени.
 * - Помидорка — у каждого фокуса: законченного, идущего (в том числе на паузе) и
 *   прерванного, даже короче минуты (решения пользователя: видно всё, что было).
 *   Фокус шёл через несколько дел — помидорка у каждого из них (решение
 *   пользователя); в итоге дня ([count]) он один.
 * - Время фокуса — часть отработанного, пришедшаяся на дело (паузы — поровну по отрезку).
 */
object PomodoroInDay {

    /** Окно, в котором искать фокусы дня: от начала первого дела до конца последнего (null — идёт). */
    fun window(entries: List<SessionEntry>): Pair<Instant, Instant?>? {
        if (entries.isEmpty()) return null
        val from = entries.minOf { it.from }
        val to = if (entries.any { it.to == null }) null else entries.maxOf { checkNotNull(it.to) }
        return from to to
    }

    /** Помодоро в куске дела [entry] (долгое дело разрезано по дням — только в этом дне). */
    fun forSession(entry: SessionEntry, focus: List<PomodoroSegment>, now: Instant): SessionFocus = forSpan(entry.from, entry.to, focus, now)

    /** Помодоро во всём деле [session]. */
    fun forSession(session: Session, focus: List<PomodoroSegment>, now: Instant): SessionFocus = forSpan(session.start, session.end, focus, now)

    private fun forSpan(from: Instant, to: Instant?, focus: List<PomodoroSegment>, now: Instant): SessionFocus {
        val sessionEnd = to ?: now
        var pomodoros = 0
        var time = Duration.ZERO
        for (segment in focus) {
            if (segment.phase != PomodoroPhase.FOCUS) continue
            if (touches(from, to, segment, now)) pomodoros++
            val segmentEnd = segment.occupiedUntil(now)
            val overlap = minOf(segmentEnd, sessionEnd) - maxOf(segment.start, from)
            if (overlap <= Duration.ZERO) continue
            val span = segmentEnd - segment.start
            if (span == Duration.ZERO) continue
            time += (overlap.inWholeMilliseconds * segment.worked(now).inWholeMilliseconds / span.inWholeMilliseconds).milliseconds
        }
        return SessionFocus(pomodoros, time)
    }

    /** Помидорки за день — для «Ленты дней»: каждый фокус один раз, сколько бы дел он ни задел. */
    fun count(entries: List<SessionEntry>, focus: List<PomodoroSegment>, now: Instant): Int =
        focus.count { segment -> segment.phase == PomodoroPhase.FOCUS && entries.any { touches(it.from, it.to, segment, now) } }

    /**
     * Шёл ли фокус во время дела: отрезки пересекаются (у идущего конец — где он
     * сейчас, на паузе — где встал). Фокус, кончившийся ровно на смене дела,
     * следующему не достаётся; нулевой (нажали «Стоп» сразу) — делу, в котором начат.
     */
    private fun touches(from: Instant, to: Instant?, segment: PomodoroSegment, now: Instant): Boolean {
        val sessionEnd = to ?: now
        val segmentEnd = segment.occupiedUntil(now)
        return if (segmentEnd > segment.start) {
            segment.start < sessionEnd && segmentEnd > from
        } else {
            segment.start >= from && segment.start < sessionEnd
        }
    }
}
