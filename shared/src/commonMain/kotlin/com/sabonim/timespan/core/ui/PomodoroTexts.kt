package com.sabonim.timespan.core.ui

import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.StringResource
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState

/** Тексты помодоро, общие для экрана, окна поверх экранов и уведомления: не разойдутся. */
object PomodoroTexts {

    /** «Пора отдохнуть» / «Перерыв окончен» / «Круг помодоро пройден». */
    fun awaitingTitle(state: PomodoroState.Awaiting): StringResource = when {
        state.finished.phase == PomodoroPhase.LONG_BREAK -> Res.string.pomodoro_round_done_title
        state.next == PomodoroPhase.FOCUS -> Res.string.pomodoro_break_over_title
        else -> Res.string.pomodoro_rest_title
    }

    /** Кнопка следующей фазы. */
    fun startNextLabel(state: PomodoroState.Awaiting): StringResource = when {
        state.finished.phase == PomodoroPhase.LONG_BREAK -> Res.string.pomodoro_start_new
        state.next == PomodoroPhase.FOCUS -> Res.string.pomodoro_start_focus
        else -> Res.string.pomodoro_start_break
    }

    /** «Фокус» / «Короткий перерыв» / «Длинный перерыв». */
    fun phaseName(phase: PomodoroPhase): StringResource = when (phase) {
        PomodoroPhase.FOCUS -> Res.string.pomodoro_focus
        PomodoroPhase.SHORT_BREAK -> Res.string.pomodoro_short_break
        PomodoroPhase.LONG_BREAK -> Res.string.pomodoro_long_break
    }

    /** «Фокус начался» / «Короткий перерыв начался» — фаза началась сама (автостарт). */
    fun startedTitle(phase: PomodoroPhase): StringResource = when (phase) {
        PomodoroPhase.FOCUS -> Res.string.pomodoro_focus_started
        PomodoroPhase.SHORT_BREAK -> Res.string.pomodoro_break_started
        PomodoroPhase.LONG_BREAK -> Res.string.pomodoro_long_break_started
    }

    /** Подробности: что будет дальше и сколько; [length] — уже отформатированная длина следующей фазы. */
    fun awaitingText(state: PomodoroState.Awaiting): StringResource = when {
        state.finished.phase == PomodoroPhase.LONG_BREAK -> Res.string.pomodoro_round_done_text
        state.next == PomodoroPhase.FOCUS -> Res.string.pomodoro_next_focus
        state.next == PomodoroPhase.LONG_BREAK -> Res.string.pomodoro_next_long_break
        else -> Res.string.pomodoro_next_short_break
    }
}
