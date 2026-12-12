package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroNoise
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState

/** Когда звучит фоновый шум (SPEC.md, «Помодоро») — чистые правила. */
object NoiseRules {

    /**
     * Какой шум играть сейчас: идущий фокус, а с галочкой «и в перерывах тоже» (решение
     * пользователя) — и идущий перерыв. Пауза, ожидание кнопки — тишина.
     */
    fun playing(state: PomodoroState, settings: PomodoroSettings): PomodoroNoise? {
        if (settings.noise == PomodoroNoise.OFF) return null
        val segment = (state as? PomodoroState.Active)?.segment ?: return null
        if (segment.pausedAt != null) return null
        return settings.noise.takeIf { segment.phase == PomodoroPhase.FOCUS || settings[PomodoroSwitch.NOISE_IN_BREAKS] }
    }

    /**
     * Нужна ли служба шума: пока шум может понадобиться **без нажатия** — идущий
     * фокус, перерыв с шумом («и в перерывах тоже») и короткий перерыв, за которым
     * фокус начнётся сам. Пауза, ожидание
     * кнопки, длинный перерыв — службы нет: дальше будет нажатие (экран или кнопка
     * уведомления), а с ним Android разрешает запустить службу снова.
     */
    fun serviceNeeded(state: PomodoroState, settings: PomodoroSettings): Boolean {
        if (settings.noise == PomodoroNoise.OFF) return false
        val segment = (state as? PomodoroState.Active)?.segment ?: return false
        if (segment.pausedAt != null) return false
        return when (segment.phase) {
            PomodoroPhase.FOCUS -> true
            PomodoroPhase.SHORT_BREAK -> settings[PomodoroSwitch.NOISE_IN_BREAKS] || settings[PomodoroSwitch.AUTO_START_FOCUS]
            PomodoroPhase.LONG_BREAK -> settings[PomodoroSwitch.NOISE_IN_BREAKS]
        }
    }

    /**
     * Команда проигрывателю: что играть и в какой фазе (id отрезка — новая фаза); для
     * «Своего файла» — его адрес [file].
     */
    data class Command(val noise: PomodoroNoise?, val phaseKey: Long?, val keepService: Boolean, val file: String? = null)

    fun command(state: PomodoroState, settings: PomodoroSettings): Command {
        val noise = playing(state, settings)
        return Command(
            noise = noise,
            phaseKey = (state as? PomodoroState.Active)?.segment?.id,
            keepService = serviceNeeded(state, settings),
            file = settings.noiseFile.takeIf { noise == PomodoroNoise.FILE },
        )
    }
}
