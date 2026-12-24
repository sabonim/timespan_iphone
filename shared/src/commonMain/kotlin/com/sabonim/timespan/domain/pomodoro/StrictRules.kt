package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.PomodoroState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Строгий режим — чистые правила. На Android конец отсчёта будил приложение; на iPhone его никто
 * не разбудит, поэтому хранится только момент ухода, а отмена считается от него: когда бы
 * приложение ни открыли снова, фокус закрыт ровно через [GRACE] после ухода.
 *
 * iPhone не отличает погасший экран от ухода, поэтому экран в строгом фокусе не гаснет сам
 * ([guarded] — и для этого), а погашенный кнопкой считается уходом (решение пользователя 22.12.2026).
 */
object StrictRules {

    /** Льготное время — решение пользователя. */
    val GRACE: Duration = 10.seconds

    /** Идущий фокус под охраной: строгий режим включён, фокус не на паузе. */
    fun guarded(state: PomodoroState, settings: PomodoroSettings): Long? {
        if (!settings[PomodoroSwitch.STRICT_MODE]) return null
        val segment = (state as? PomodoroState.Active)?.segment ?: return null
        return segment.id.takeIf { segment.phase == PomodoroPhase.FOCUS && segment.pausedAt == null }
    }

    /**
     * Не гасить экран: строгий фокус и короткий перерыв, за которым фокус начнётся сам, — иначе экран
     * погас бы в перерыве, а новый фокус отменился через [GRACE] (решение пользователя 24.12.2026).
     */
    fun keepsScreenOn(state: PomodoroState, settings: PomodoroSettings): Boolean {
        if (guarded(state, settings) != null) return true
        val segment = (state as? PomodoroState.Active)?.segment ?: return false
        return settings[PomodoroSwitch.STRICT_MODE] && settings[PomodoroSwitch.AUTO_START_FOCUS] &&
            segment.phase == PomodoroPhase.SHORT_BREAK && segment.pausedAt == null
    }

    /** С какого момента человека нет в этом фокусе: ушёл посреди него или фокус начался без него. */
    fun awayFrom(segment: PomodoroSegment, awaySince: Instant): Instant = maxOf(awaySince, segment.start)

    /**
     * Когда отрезок [segment] отменится, если человек не вернётся; null — не отменится: строгий
     * режим выключен, человек здесь ([awaySince] = null), это перерыв, пауза или фокус кончится раньше.
     */
    fun cancelAt(segment: PomodoroSegment, awaySince: Instant?, settings: PomodoroSettings): Instant? {
        if (awaySince == null || !settings[PomodoroSwitch.STRICT_MODE] || segment.phase != PomodoroPhase.FOCUS) return null
        val endsAt = segment.endsAt ?: return null
        return (awayFrom(segment, awaySince) + GRACE).takeIf { it < endsAt }
    }
}
