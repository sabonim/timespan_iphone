package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.repo.PomodoroStore
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.PomodoroSummary
import com.sabonim.timespan.domain.model.SeriesPraise
import com.sabonim.timespan.domain.model.PomodoroQuestion
import com.sabonim.timespan.data.settings.NotificationStateRepository
import com.sabonim.timespan.domain.model.SegmentStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import com.sabonim.timespan.core.time.AppClock
import kotlin.time.Instant

/** Отрезок закончился сам: какой и что теперь (для уведомления или окна). */
data class PomodoroTransition(val finished: PomodoroSegment, val state: PomodoroState)

/**
 * Кто сообщает человеку о конце фазы. Один на всё приложение: фазу может
 * закрыть будильник, экран, дошедший до нуля, или любое действие — сигнал
 * один и тот же (уведомление, если приложения нет на экране, иначе звук и окно).
 */
fun interface PomodoroSignals {
    suspend fun phaseEnded(transition: PomodoroTransition)

    /** Строгий режим отменил фокус, пока человека не было. */
    suspend fun strictCancelled() = Unit
}

/**
 * Единственный, кто пишет помодоро. Каждое действие — одна транзакция, и
 * сначала [settleIn]: если отрезок уже истёк (будильник опоздал, процесс
 * выгружали), он закрывается в свой срок, а не «сейчас». Закрыли — после
 * записи сигнал ([PomodoroSignals]), кто бы ни закрыл. Там же — отмена строгим режимом
 * (StrictRules): от хранимого момента ухода, поэтому верна, когда бы приложение ни открыли.
 */
class PomodoroService(
    private val store: PomodoroStore,
    private val settings: SettingsRepository,
    private val signals: PomodoroSignals,
    private val praised: NotificationStateRepository,
    private val clock: AppClock,
) {
    /**
     * Похвала за законченную серию (SeriesPraise), которую ещё не видели; null — нет.
     * Из БД и хранимой отметки — переживает выгрузку: вернулись в приложение во
     * время длинного перерыва — похвала ждёт.
     */
    fun observeSeriesPraise(): Flow<SeriesPraise?> =
        combine(store.observeLast(), settings.settings, praised.praisedFocus) { last, s, seen ->
            if (last == null || last.closesRun) return@combine null
            val run = store.run(last.runStart)
            val focus = PomodoroEngine.seriesEnd(run, s.pomodoro) ?: return@combine null
            if (seen != null && focus.id <= seen) return@combine null
            val end = checkNotNull(focus.end) { "finished focus ${focus.id} without end" }
            SeriesPraise(focus.id, PomodoroEngine.summary(run.filter { it.start <= focus.start }, end))
        }

    /** Похвалу за серию видели — больше не показывать. */
    suspend fun praiseSeen(focusId: Long) = praised.setPraisedFocus(focusId)

    /** Для экрана: как записано. Истёкший отрезок закроет экран на нуле или будильник. */
    fun observeState(): Flow<PomodoroState> =
        combine(store.observeLast(), settings.settings) { last, s -> PomodoroEngine.state(last, s.pomodoro) }

    /**
     * Что с помодоро сейчас — с закрытием истёкшего: иначе опоздавший будильник
     * оставил бы «идущий» фокус, который на деле уже кончился.
     */
    suspend fun current(): PomodoroState = settled { _, pomodoro -> PomodoroEngine.state(store.last(), pomodoro) }

    /**
     * После смены дела: о каком идущем отрезке спросить «прервать?»; null —
     * спрашивать не о чем. Обычное дело — только посреди фокуса (перерыв от смены
     * дела не страдает); ушли в сон [toSleep] — и посреди перерыва: спать с
     * идущим помодоро некстати (решение пользователя). Одно правило для главного
     * экрана и кнопок в шторке.
     */
    suspend fun questionAfterSwitch(toSleep: Boolean): PomodoroQuestion? {
        val segment = (current() as? PomodoroState.Active)?.segment ?: return null
        return PomodoroQuestion(segment.id, toSleep).takeIf { toSleep || segment.phase == PomodoroPhase.FOCUS }
    }

    /** «Старт»: новая серия с первого фокуса. Уже идёт — ничего; ждёт следующей фазы — она и начинается. */
    suspend fun start() = settled { now, pomodoro ->
        when (val state = PomodoroEngine.state(store.last(), pomodoro)) {
            PomodoroState.Idle -> open(now, PomodoroPhase.FOCUS, 1, now, pomodoro)
            is PomodoroState.Awaiting -> open(state.finished.runStart, state.next, state.nextCycle, now, pomodoro)
            is PomodoroState.Active -> Unit
        }
    }

    /** В строгом режиме фокус без пауз (решение пользователя: «полная отдача») — запрет здесь, а не только на кнопке. */
    suspend fun pause() = settled { now, pomodoro ->
        val segment = active(pomodoro)
        if (segment == null || segment.pausedAt != null) return@settled
        if (pomodoro[PomodoroSwitch.STRICT_MODE] && segment.phase == PomodoroPhase.FOCUS) return@settled
        store.setPause(segment.id, now, segment.paused)
    }

    suspend fun resume() = settled { now, pomodoro ->
        val segment = active(pomodoro)
        if (segment?.pausedAt != null) store.setPause(segment.id, null, segment.pausedTotal(now))
    }

    /** «Пропустить» перерыв: он кончается сейчас, следующий фокус начинается сразу — кнопку нажали, ждать нечего. */
    suspend fun skipBreak() = settled { now, pomodoro ->
        val segment = active(pomodoro)
        if (segment == null || segment.phase == PomodoroPhase.FOCUS) return@settled
        store.finish(segment.id, now, SegmentStatus.SKIPPED, segment.pausedTotal(now))
        val (phase, cycle) = PomodoroEngine.next(segment, pomodoro)
        open(segment.runStart, phase, cycle, now, pomodoro)
    }

    /**
     * «Стоп»: идущий отрезок закрывается сейчас, серия заканчивается. Итоги —
     * для окна «Отличная работа!»; null — помодоро не шёл, или за эту серию уже
     * похвалили (остановили в длинный перерыв — те же итоги второй раз ни к чему).
     */
    suspend fun stop(): PomodoroSummary? {
        val seen = praised.praisedFocus.first()
        return settled { now, pomodoro ->
            val last = store.last()
            val praisedEnd = last?.let { PomodoroEngine.seriesEnd(store.run(it.runStart), pomodoro) }
            val summary = stopIn(now)
            summary.takeUnless { praisedEnd != null && seen != null && praisedEnd.id <= seen }
        }
    }

    /**
     * Прервать (смена активности, строгий режим) — только если идёт тот же отрезок,
     * о котором шла речь: тем временем фокус мог смениться перерывом. true — прервано.
     */
    suspend fun interrupt(segmentId: Long): Boolean = settled { now, pomodoro ->
        if (active(pomodoro)?.id != segmentId) return@settled false
        stopIn(now)
        true
    }

    private suspend fun stopIn(now: Instant): PomodoroSummary? {
        val last = store.last() ?: return null
        if (last.closesRun) return null
        if (last.isOpen) store.finish(last.id, now, SegmentStatus.STOPPED, last.pausedTotal(now))
        store.closeRun(last.id)
        return PomodoroEngine.summary(store.run(last.runStart), now)
    }

    private suspend fun active(pomodoro: PomodoroSettings): PomodoroSegment? =
        (PomodoroEngine.state(store.last(), pomodoro) as? PomodoroState.Active)?.segment

    /**
     * Транзакция: закрыть истёкшее, сделать [block]. Сигнал о закрытом — после
     * записи, вне транзакции: уведомление не должно держать БД.
     */
    private suspend fun <T> settled(block: suspend (Instant, PomodoroSettings) -> T): T {
        val awaySince = praised.strictAwaySince()
        var transition: PomodoroTransition? = null
        var cancelled = false
        val result = store.transaction {
            val now = clock.instant()
            val pomodoro = settings.current().pomodoro
            val settled = settleIn(now, pomodoro, awaySince)
            cancelled = settled.cancelled
            settled.finished?.let { transition = PomodoroTransition(it, PomodoroEngine.state(store.last(), pomodoro)) }
            block(now, pomodoro)
        }
        if (cancelled) signals.strictCancelled() else transition?.let { signals.phaseEnded(it) }
        return result
    }

    /**
     * Истёкший отрезок закрывается в свой срок; с автостартом следующий
     * начинается в тот же миг — цепочка догоняет «сейчас», сколько бы ни
     * опоздал будильник. Фокус, в который человек не вернулся, отменяется вместе с серией.
     */
    private suspend fun settleIn(now: Instant, pomodoro: PomodoroSettings, awaySince: Instant?): Settled {
        var finished: PomodoroSegment? = null
        var open = store.last()?.takeIf { it.isOpen }
        while (open != null) {
            val cancelAt = StrictRules.cancelAt(open, awaySince, pomodoro)
            if (cancelAt != null && cancelAt <= now) {
                store.finish(open.id, cancelAt, SegmentStatus.STOPPED, open.paused)
                store.closeRun(open.id)
                return Settled(finished, cancelled = true)
            }
            val endsAt = open.endsAt ?: break
            if (endsAt > now) break
            store.finish(open.id, endsAt, SegmentStatus.DONE, open.paused)
            finished = open
            if (!PomodoroEngine.autoStarts(open, pomodoro)) break
            val (phase, cycle) = PomodoroEngine.next(open, pomodoro)
            open = store.get(open(open.runStart, phase, cycle, endsAt, pomodoro))
        }
        return Settled(finished, cancelled = false)
    }

    /** Последний закрытый отрезок и отменил ли строгий режим фокус. */
    private class Settled(val finished: PomodoroSegment?, val cancelled: Boolean)

    private suspend fun open(runStart: Instant, phase: PomodoroPhase, cycle: Int, start: Instant, pomodoro: PomodoroSettings): Long =
        store.insertOpen(runStart, phase, cycle, start, PomodoroEngine.length(phase, pomodoro))
}
