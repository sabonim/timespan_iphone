package com.sabonim.timespan.domain.reminders

import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.DndOption
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.ReminderState
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.core.time.at
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.plusDays
import com.sabonim.timespan.core.time.toDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Всё, из чего складываются уведомления и будильники, — снимок на один момент. */
data class NotificationInput(
    val current: CurrentSession?,
    /** Недавние активности первыми ([com.sabonim.timespan.data.repo.ActivityRepository.recentFirst]). */
    val recent: List<TrackedActivity>,
    /** С чего чаще начинается день ([com.sabonim.timespan.data.repo.ActivityRepository.morningFirst]). */
    val morning: List<TrackedActivity>,
    /** «Свобода» — для её кнопки: название и иконку человек мог сменить. */
    val freedom: TrackedActivity?,
    val settings: AppSettings,
    val reminders: ReminderState,
)

/** Постоянное уведомление в шторке. */
sealed interface OngoingContent {
    val current: CurrentSession
    val buttons: List<TrackedActivity>

    /** С какого момента идёт крупный таймер; null — таймера нет. */
    val timerStart: Instant?

    /** «💼 Работа · 1:23:45» + кнопки; [quietUntil] — идёт «не беспокоить». */
    data class Tracking(
        override val current: CurrentSession,
        override val buttons: List<TrackedActivity>,
        /** Кнопка «Свобода» — с её названием и иконкой; null — сейчас и так «Свобода». */
        val freedomButton: TrackedActivity?,
        val quietUntil: DoNotDisturb?,
    ) : OngoingContent {
        // На «Свободе» время не отслеживают — бегущий таймер ни к чему (решение пользователя 2026-12-05)
        override val timerStart: Instant? get() = current.session.start.takeUnless { current.activity.isFreedom }
    }

    /** «☀️ Новый день!» — человек ещё во сне или «Свободе», а час подъёма прошёл. */
    data class Morning(
        override val current: CurrentSession,
        override val buttons: List<TrackedActivity>,
    ) : OngoingContent {
        // Утром главное — приглашение отметить дело, а не сколько длится сон
        override val timerStart: Instant? get() = null
    }
}

/** Как система должна выглядеть сейчас. Применяет [com.sabonim.timespan.platform.sync.SystemSync]. */
data class NotificationPlan(
    val ongoing: OngoingContent?,
    /** Напоминание «Вы всё ещё…?» относится к этой сессии; остальные напоминания из шторки убрать. */
    val reminderSessionId: Long?,
    /** Когда прийти напоминанию; null — не ставить. */
    val reminderAt: Instant?,
    /** Когда уведомление изменится само (час подъёма, конец «не беспокоить»); null — не изменится. */
    val refreshAt: Instant?,
)

/**
 * Правила уведомлений (SPEC.md, «Напоминания и уведомления») — чистые функции:
 * одно и то же состояние всегда даёт один и тот же план, поэтому после
 * убийства процесса или перезагрузки план просто строится заново.
 */
object NotificationPlanner {

    /** Android показывает в уведомлении не больше трёх кнопок. */
    const val MAX_BUTTONS = 3

    /** Сколько истории смотреть для «с чего начинается утро». */
    const val MORNING_HISTORY_DAYS = 30L

    fun plan(input: NotificationInput, now: Instant, zone: TimeZone): NotificationPlan {
        val current = input.current ?: return NotificationPlan(null, null, null, null)
        val settings = input.settings
        val activity = current.activity
        val restful = activity.isSleep || activity.isFreedom
        val quiet = input.reminders.doNotDisturb?.takeIf { it.isActive(current.session.id, now) }

        val morning = settings.morningPromptEnabled && restful &&
            lastWake(now, zone, settings.wakeTime) > current.session.start
        val ongoing = if (morning) {
            OngoingContent.Morning(current, input.morning.filter { it.id != activity.id }.take(MAX_BUTTONS))
        } else {
            // В «Свободе» кнопка «Свобода» не нужна — её место занимает ещё одна активность
            val freedomButton = input.freedom.takeUnless { activity.isFreedom }
            val count = if (freedomButton != null) MAX_BUTTONS - 1 else MAX_BUTTONS
            OngoingContent.Tracking(
                current = current,
                buttons = input.recent.filter { it.id != activity.id }.take(count),
                freedomButton = freedomButton,
                quietUntil = quiet,
            )
        }

        val interval = settings.reminderIntervalMin?.let { it.toLong().minutes }
        val remindable = interval != null && !restful && quiet !is DoNotDisturb.UntilSwitch
        val reminderAt = if (remindable) {
            // Отсчёт из прошлого дела не считается; из «будущего» (часы перевели назад) — тоже
            val anchor = input.reminders.anchor?.takeIf { it > current.session.start && it <= now } ?: current.session.start
            val due = anchor.plus(interval)
            if (quiet is DoNotDisturb.Until) maxOf(due, quiet.end) else due
        } else {
            null
        }

        val refreshAt = listOfNotNull(
            // Утро ещё не наступило — уведомление должно измениться в час подъёма
            nextWake(now, zone, settings.wakeTime).takeIf { settings.morningPromptEnabled && restful && !morning },
            (quiet as? DoNotDisturb.Until)?.end,
        ).minOrNull()

        return NotificationPlan(
            ongoing = ongoing,
            reminderSessionId = current.session.id.takeIf { remindable && quiet == null },
            reminderAt = reminderAt,
            refreshAt = refreshAt,
        )
    }

    /** Пора ли показать напоминание, когда сработал будильник (он никогда не приходит раньше срока). */
    fun reminderDue(plan: NotificationPlan, now: Instant): Boolean =
        plan.reminderSessionId != null && plan.reminderAt != null && plan.reminderAt <= now

    /** Срок «не беспокоить» для выбранного пункта меню. */
    fun doNotDisturb(option: DndOption, currentSessionId: Long, now: Instant, zone: TimeZone, wakeTime: LocalTime): DoNotDisturb =
        when (option) {
            DndOption.HOUR_1 -> DoNotDisturb.Until(now.plus(1.hours))
            DndOption.HOUR_2 -> DoNotDisturb.Until(now.plus(2.hours))
            DndOption.HOUR_3 -> DoNotDisturb.Until(now.plus(3.hours))
            DndOption.UNTIL_SWITCH -> DoNotDisturb.UntilSwitch(currentSessionId)
            DndOption.UNTIL_MORNING -> DoNotDisturb.Until(nextWake(now, zone, wakeTime))
        }

    /**
     * Ближайший час подъёма строго позже [now]. Время на циферблате: в день
     * перевода часов попавшее в «дыру» время сдвигается вперёд (так делает java.time).
     */
    fun nextWake(now: Instant, zone: TimeZone, wakeTime: LocalTime): Instant {
        val today = now.toDate(zone)
        val candidate = today.at(wakeTime, zone)
        return if (candidate > now) candidate else today.plusDays(1).at(wakeTime, zone)
    }

    /** Последний час подъёма не позже [now]. */
    fun lastWake(now: Instant, zone: TimeZone, wakeTime: LocalTime): Instant {
        val today = now.toDate(zone)
        val candidate = today.at(wakeTime, zone)
        return if (candidate <= now) candidate else today.minusDays(1).at(wakeTime, zone)
    }
}
