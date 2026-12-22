package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.SegmentStatus
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Что случится с помодоро, пока приложение закрыто (PLAN.md, раздел 4): на Android следующую фазу
 * начинал будильник, на iPhone вся цепочка уведомлений ставится заранее. Те же правила, по которым
 * [PomodoroService] догоняет «сейчас» при открытии, поэтому уведомления и экран сходятся.
 */
object PomodoroAhead {

    /**
     * Сколько событий ставить вперёд: система держит ограниченное число уведомлений, и рядом стоят
     * напоминания (AheadSchedule.MAX_REMINDERS). Дальше — тишина до открытия приложения.
     */
    const val MAX_EVENTS = 16

    /** Предупреждение — сразу после ухода: система не ставит уведомление на «сейчас». */
    val WARN_DELAY: Duration = 1.seconds

    sealed interface Event {
        val at: Instant

        /** Фаза кончилась; [state] — что станет: ждёт кнопки или следующая уже идёт. */
        data class PhaseEnd(override val at: Instant, val state: PomodoroState) : Event

        /** Строгий режим: «вернитесь». */
        data class StrictWarning(override val at: Instant) : Event

        /** Строгий режим: сессия отменена. */
        data class StrictCancel(override val at: Instant) : Event
    }

    /** События после [now]; [awaySince] — с какого момента приложения нет на экране (null — на экране). */
    fun events(state: PomodoroState, settings: PomodoroSettings, awaySince: Instant?, now: Instant): List<Event> {
        val events = mutableListOf<Event>()
        var open: PomodoroSegment? = (state as? PomodoroState.Active)?.segment
        while (open != null && events.size < MAX_EVENTS) {
            val cancelAt = StrictRules.cancelAt(open, awaySince, settings)
            if (cancelAt != null && awaySince != null) {
                events += Event.StrictWarning(StrictRules.awayFrom(open, awaySince) + WARN_DELAY)
                events += Event.StrictCancel(cancelAt)
                break
            }
            val endsAt = open.endsAt ?: break
            val finished = open.copy(end = endsAt, status = SegmentStatus.DONE)
            if (!PomodoroEngine.autoStarts(finished, settings)) {
                events += Event.PhaseEnd(endsAt, PomodoroEngine.state(finished, settings))
                break
            }
            val (phase, cycle) = PomodoroEngine.next(finished, settings)
            open = finished.copy(
                phase = phase,
                cycle = cycle,
                start = endsAt,
                length = PomodoroEngine.length(phase, settings),
                paused = Duration.ZERO,
                end = null,
                status = SegmentStatus.RUNNING,
            )
            events += Event.PhaseEnd(endsAt, PomodoroState.Active(open, settings[PomodoroLength.LONG_BREAK_EVERY]))
        }
        return events.filter { it.at > now }
    }
}
