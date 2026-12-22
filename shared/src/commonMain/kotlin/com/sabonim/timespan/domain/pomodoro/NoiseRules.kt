package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroNoise
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState

/** Когда звучит фоновый шум (SPEC.md, «Помодоро») — чистые правила. */
object NoiseRules {

    /**
     * Слышен ли шум сейчас: идущий фокус, а с галочкой «и в перерывах тоже» (решение
     * пользователя) — и идущий перерыв. Пауза, ожидание кнопки — тишина.
     */
    fun playing(state: PomodoroState, settings: PomodoroSettings): PomodoroNoise? {
        if (settings.noise == PomodoroNoise.OFF) return null
        val segment = (state as? PomodoroState.Active)?.segment ?: return null
        if (segment.pausedAt != null) return null
        return settings.noise.takeIf { segment.phase == PomodoroPhase.FOCUS || settings[PomodoroSwitch.NOISE_IN_BREAKS] }
    }

    /**
     * Держать ли проигрыватель: пока шум может понадобиться **без нажатия** — слышный шум и
     * короткий перерыв, за которым фокус начнётся сам. В таком перерыве шум идёт с нулевой
     * громкостью: замолчавшее приложение iPhone усыпляет, и к началу фокуса шум не включился бы
     * (на Android для этого оставалась служба шума). Пауза, ожидание кнопки — проигрывателя нет.
     */
    fun playerNeeded(state: PomodoroState, settings: PomodoroSettings): Boolean {
        if (playing(state, settings) != null) return true
        if (settings.noise == PomodoroNoise.OFF) return false
        val segment = (state as? PomodoroState.Active)?.segment ?: return false
        return segment.pausedAt == null && segment.phase == PomodoroPhase.SHORT_BREAK && settings[PomodoroSwitch.AUTO_START_FOCUS]
    }

    /** Команда проигрывателю: какой шум, слышен ли; для «Своего файла» — имя файла [file]. */
    data class Command(val noise: PomodoroNoise, val audible: Boolean, val file: String? = null)

    /** null — проигрыватель не нужен. */
    fun command(state: PomodoroState, settings: PomodoroSettings): Command? {
        if (!playerNeeded(state, settings)) return null
        return Command(
            noise = settings.noise,
            audible = playing(state, settings) != null,
            file = settings.noiseFile.takeIf { settings.noise == PomodoroNoise.FILE },
        )
    }
}
