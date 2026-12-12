package com.sabonim.timespan.domain.model

import kotlin.time.Duration
import kotlin.time.Instant

enum class PomodoroPhase { FOCUS, SHORT_BREAK, LONG_BREAK }

enum class SegmentStatus {
    /** Идёт или на паузе. Такой отрезок один (триггер в БД). */
    RUNNING,

    /** Дошёл до конца. */
    DONE,

    /** Остановлен раньше конца («Стоп» или прерван сменой активности). */
    STOPPED,

    /** Перерыв пропущен кнопкой — следующий фокус начался сразу. */
    SKIPPED,
}

/**
 * Один отрезок помодоро: фокус или перерыв. Таймер не тикает в памяти —
 * всё считается от начала, длины и накопленной паузы (docs/code-rules.md, «Источник правды — БД»).
 *
 * [runStart] — начало серии: все отрезки от «Старт» до «Стоп» несут одно значение,
 * по нему собираются итоги серии. [cycle] — номер цикла (фокус + короткий перерыв)
 * до длинного перерыва, с 1. [closesRun] — на этом отрезке серия закончилась.
 */
data class PomodoroSegment(
    val id: Long,
    val runStart: Instant,
    val phase: PomodoroPhase,
    val cycle: Int,
    val start: Instant,
    val length: Duration,
    /** Сколько всего стояли на паузе (без текущей). */
    val paused: Duration,
    /** На паузе с этого момента; null — идёт. */
    val pausedAt: Instant?,
    val end: Instant?,
    val status: SegmentStatus,
    val closesRun: Boolean,
) {
    val isOpen: Boolean get() = end == null

    /** Когда отрезок закончится сам; null — закрыт или на паузе. */
    val endsAt: Instant? get() = if (end != null || pausedAt != null) null else start + length + paused

    /**
     * До какого момента отрезок занимал время: конец, начало идущей паузы или
     * сейчас. Одно правило для [worked] и для деления фокуса по делам
     * (PomodoroInDay): иначе идущая пауза «съедала» фокус у прошлых дел.
     */
    fun occupiedUntil(now: Instant): Instant = end ?: pausedAt ?: now

    /** Сколько отработано (без пауз), не больше длины. */
    fun worked(now: Instant): Duration =
        ((occupiedUntil(now) - start) - paused).coerceIn(Duration.ZERO, length)

    fun remaining(now: Instant): Duration = length - worked(now)

    /** Вся пауза к моменту [now], включая идущую: при закрытии отрезка она становится итоговой. */
    fun pausedTotal(now: Instant): Duration =
        // Часы перевели назад во время паузы — пауза не бывает отрицательной, фаза не кончится раньше
        pausedAt?.let { paused + (now - it).coerceAtLeast(Duration.ZERO) } ?: paused
}

/** Что сейчас с помодоро — считает [com.sabonim.timespan.domain.pomodoro.PomodoroEngine]. */
sealed interface PomodoroState {
    data object Idle : PomodoroState

    /** Отрезок идёт или стоит на паузе. */
    data class Active(val segment: PomodoroSegment, val cycles: Int) : PomodoroState

    /** Отрезок закончился, следующий ждёт кнопки (без автостарта или после длинного перерыва). */
    data class Awaiting(val finished: PomodoroSegment, val next: PomodoroPhase, val nextCycle: Int, val cycles: Int) : PomodoroState
}

/**
 * После смены дела — спросить «прервать помодоро?» об отрезке [segmentId].
 * [toSleep] — ушли в сон: спрашивают и посреди перерыва (решение пользователя),
 * и слова другие.
 */
data class PomodoroQuestion(val segmentId: Long, val toSleep: Boolean)

/**
 * Серия закончилась сама — последний фокус перед длинным перерывом (решение
 * пользователя: хвалить, как по «Стопу»; после самого перерыва — нет).
 * [focusId] — этот фокус: по нему помнится, что похвалу уже видели.
 */
data class SeriesPraise(val focusId: Long, val summary: PomodoroSummary)

/** Итоги серии для окна «Отличная работа!». */
data class PomodoroSummary(
    /** Законченные фокусы. */
    val sessions: Int,
    /** Сколько всего сосредоточенно работали, включая недоделанный фокус. */
    val focus: Duration,
)
