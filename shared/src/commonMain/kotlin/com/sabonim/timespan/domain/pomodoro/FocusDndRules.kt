package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState

/**
 * «Не беспокоить» на время фокуса (решение пользователя) — чистые правила.
 * Режим телефона приложение трогает только за собой:
 * - включает, только если у человека обычный режим («всё разрешено»): его
 *   собственный режим (по расписанию, «полная тишина») не ослабляем и не
 *   продлеваем;
 * - человек сам поменял режим посреди фокуса — до конца этого фокуса не включаем;
 * - выключает, только если режим всё ещё наш.
 */
object FocusDndRules {

    /** Фокус, на время которого нужна тишина: включено в настройках, идёт фокус (не пауза, не перерыв). */
    fun wanted(state: PomodoroState, settings: PomodoroSettings): Long? {
        if (!settings[PomodoroSwitch.DO_NOT_DISTURB]) return null
        val segment = (state as? PomodoroState.Active)?.segment ?: return null
        return segment.id.takeIf { segment.phase == PomodoroPhase.FOCUS && segment.pausedAt == null }
    }

    /**
     * Что приложение помнит (хранится: переживает выгрузку процесса): [ours] —
     * тишину включило оно; [declinedFocus] — фокус, в котором человек её выключил сам.
     */
    data class Memory(val ours: Boolean, val declinedFocus: Long?)

    sealed interface Step {
        data object Keep : Step

        /** Включить тишину [filter] на время фокуса [focus]. */
        data class Enable(val filter: Int, val focus: Long) : Step

        /** Выключить: поставить [filter] — «всё разрешено» (до включения был он). */
        data class Restore(val filter: Int) : Step

        /** Человек поменял режим сам — не трогать; в фокусе [declined] больше не включать. */
        data class Forget(val declined: Long?) : Step
    }

    /**
     * [current] — режим телефона сейчас, [quiet] — каким включаем, [all] — «всё
     * разрешено». [ownRule] — Android 15+: приложение включает своё правило, а не
     * общий режим, — снять его можно всегда, общий режим система вернёт сама.
     */
    fun step(wantedFocus: Long?, memory: Memory, current: Int, quiet: Int, all: Int, ownRule: Boolean): Step = when {
        wantedFocus != null && !memory.ours ->
            if (current == all && memory.declinedFocus != wantedFocus) Step.Enable(quiet, wantedFocus) else Step.Keep
        wantedFocus != null && current == quiet -> Step.Keep
        wantedFocus != null && !ownRule -> Step.Forget(declined = wantedFocus)
        wantedFocus != null -> Step.Keep
        !memory.ours -> Step.Keep
        ownRule || current == quiet -> Step.Restore(all)
        else -> Step.Forget(declined = null)
    }
}
