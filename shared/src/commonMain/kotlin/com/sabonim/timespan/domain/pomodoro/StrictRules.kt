package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Строгий режим (решение пользователя) — чистые правила. Решение — от
 * состояния, а не от события «ушли»: момент ухода хранится, конец отсчёта
 * будит будильник, — поэтому отсчёт переживает выгрузку процесса, а фокус,
 * начавшийся без человека (автостарт, кнопка уведомления), тоже охраняется.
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

    /** Ушли из какого фокуса и когда (хранится). */
    data class Memory(val focusId: Long?, val leftAt: Instant?)

    data class Decision(
        val memory: Memory,
        /** Показать «вернитесь за 10 с». */
        val warn: Boolean,
        /** Убрать предупреждение. */
        val unwarn: Boolean,
        /** Отменить этот фокус. */
        val interrupt: Long?,
        /** Когда проверить снова (конец отсчёта); null — не нужно. */
        val checkAt: Instant?,
    )

    /** Где человек, пока идёт охраняемый фокус. */
    enum class Presence {
        /** Приложение на экране (или видимость ещё не известна — процесс только поднялся). */
        HERE,

        /** Ушёл в другое приложение: экран включён и разблокирован, не разговор, не наш экран настроек. */
        AWAY,

        /**
         * Не здесь, но это не уход: экран погас или заблокирован, идёт разговор.
         * Перепроверка через [RECHECK]: разблокировал в другом приложении — событий нет.
         */
        RESTING,
    }

    /** Как часто перепроверять, пока человек «не здесь, но не ушёл». */
    val RECHECK: Duration = 30.seconds

    fun decide(guarded: Long?, presence: Presence, memory: Memory, now: Instant): Decision {
        val cleared = Memory(null, null)
        val hadWarning = memory.leftAt != null
        if (guarded == null || presence != Presence.AWAY) {
            val recheck = if (guarded != null && presence == Presence.RESTING) now + RECHECK else null
            return Decision(cleared, warn = false, unwarn = hadWarning, interrupt = null, checkAt = recheck)
        }
        val leftAt = memory.leftAt
        // Новый уход или другой фокус (начался сам, пока человека не было) — отсчёт заново
        if (memory.focusId != guarded || leftAt == null) {
            return Decision(Memory(guarded, now), warn = true, unwarn = false, interrupt = null, checkAt = now + GRACE)
        }
        val deadline = leftAt + GRACE
        return if (now < deadline) {
            Decision(memory, warn = false, unwarn = false, interrupt = null, checkAt = deadline)
        } else {
            Decision(cleared, warn = false, unwarn = true, interrupt = guarded, checkAt = null)
        }
    }
}
