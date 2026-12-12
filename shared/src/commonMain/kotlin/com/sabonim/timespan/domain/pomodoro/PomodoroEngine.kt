package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.PomodoroSummary
import com.sabonim.timespan.domain.model.SegmentStatus
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Правила помодоро — чистые функции, без БД и часов (SPEC.md, «Помодоро»). */
object PomodoroEngine {

    /** Состояние по последнему отрезку. */
    fun state(last: PomodoroSegment?, settings: PomodoroSettings): PomodoroState {
        val cycles = settings[PomodoroLength.LONG_BREAK_EVERY]
        return when {
            last == null || last.closesRun -> PomodoroState.Idle
            last.isOpen -> PomodoroState.Active(last, cycles)
            else -> {
                val (phase, cycle) = next(last, settings)
                PomodoroState.Awaiting(last, phase, cycle, cycles)
            }
        }
    }

    /**
     * Что идёт после [finished]: за фокусом — короткий перерыв, а за последним
     * фокусом цикла — длинный; за коротким — следующий фокус; за длинным — новый
     * круг с первого цикла. Число циклов могли уменьшить посреди серии — тогда
     * длинный перерыв сразу.
     */
    fun next(finished: PomodoroSegment, settings: PomodoroSettings): Pair<PomodoroPhase, Int> = when (finished.phase) {
        PomodoroPhase.FOCUS ->
            if (finished.cycle >= settings[PomodoroLength.LONG_BREAK_EVERY]) PomodoroPhase.LONG_BREAK to finished.cycle
            else PomodoroPhase.SHORT_BREAK to finished.cycle
        PomodoroPhase.SHORT_BREAK -> PomodoroPhase.FOCUS to finished.cycle + 1
        PomodoroPhase.LONG_BREAK -> PomodoroPhase.FOCUS to 1
    }

    /**
     * Сколько фокусов круга пройдено, пока ждём следующую фазу (лампочки в окне,
     * макет «Круг пройден» — все горят). Фокус и короткий перерыв цикла N — N фокусов;
     * число циклов могли уменьшить посреди серии — не больше [PomodoroState.Awaiting.cycles].
     */
    fun focusesDone(awaiting: PomodoroState.Awaiting): Int =
        if (awaiting.finished.phase == PomodoroPhase.LONG_BREAK) awaiting.cycles
        else awaiting.finished.cycle.coerceAtMost(awaiting.cycles)

    /**
     * Начнётся ли следующая фаза сама (решение пользователя: раздельно перерывы и
     * помодоро). После длинного перерыва — никогда: круг закончен, человек решает,
     * начать новый или закончить (иначе забытый помодоро крутился бы всю ночь).
     */
    fun autoStarts(finished: PomodoroSegment, settings: PomodoroSettings): Boolean = when (finished.phase) {
        PomodoroPhase.FOCUS -> settings[PomodoroSwitch.AUTO_START_BREAKS]
        PomodoroPhase.SHORT_BREAK -> settings[PomodoroSwitch.AUTO_START_FOCUS]
        PomodoroPhase.LONG_BREAK -> false
    }

    fun length(phase: PomodoroPhase, settings: PomodoroSettings): Duration = (
        settings[
            when (phase) {
                PomodoroPhase.FOCUS -> PomodoroLength.FOCUS
                PomodoroPhase.SHORT_BREAK -> PomodoroLength.SHORT_BREAK
                PomodoroPhase.LONG_BREAK -> PomodoroLength.LONG_BREAK
            },
        ].toLong()
    ).minutes

    /**
     * Последний фокус серии, за которым идёт длинный перерыв, — пока длинный перерыв
     * ждёт или идёт (дальше серия начинается заново, хвалить поздно). null — хвалить
     * не за что. [run] — отрезки серии по порядку.
     */
    fun seriesEnd(run: List<PomodoroSegment>, settings: PomodoroSettings): PomodoroSegment? {
        val last = run.lastOrNull() ?: return null
        if (last.closesRun) return null
        return when (last.phase) {
            // Фокус кончился и ждёт кнопки: последний ли он в серии — по настройкам, как и следующая фаза
            PomodoroPhase.FOCUS -> last.takeIf {
                !it.isOpen && it.status == SegmentStatus.DONE && next(it, settings).first == PomodoroPhase.LONG_BREAK
            }
            // Длинный перерыв ждёт или идёт: перед ним — последний фокус серии (число циклов могли с тех пор поменять)
            PomodoroPhase.LONG_BREAK -> run.getOrNull(run.size - 2)?.takeIf { it.phase == PomodoroPhase.FOCUS && it.status == SegmentStatus.DONE }
            PomodoroPhase.SHORT_BREAK -> null
        }
    }

    /** Итоги серии: законченные фокусы и всё время фокуса, включая прерванный. */
    fun summary(run: List<PomodoroSegment>, now: Instant): PomodoroSummary {
        val focus = run.filter { it.phase == PomodoroPhase.FOCUS }
        return PomodoroSummary(
            sessions = focus.count { it.status == SegmentStatus.DONE },
            focus = focus.fold(Duration.ZERO) { sum, s -> sum + s.worked(now) },
        )
    }
}
