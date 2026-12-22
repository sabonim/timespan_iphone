package com.sabonim.timespan.domain.reminders

import com.sabonim.timespan.domain.model.CurrentSession
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Что расставить заранее (PLAN.md, раздел 4): на iPhone приложение не просыпается по будильнику,
 * как на Android, поэтому план [NotificationPlanner] превращается в уведомления на будущее.
 * Чистые функции — проверяются тестами на Windows.
 */
object AheadSchedule {

    /**
     * Сколько напоминаний ставить вперёд. Система держит ограниченное число поставленных уведомлений
     * (их 64 — так было у UILocalNotification; в нынешней документации числа нет, поэтому с запасом).
     * Кончились, а приложение так и не открыли — напоминания молчат до следующего открытия или кнопки.
     */
    const val MAX_REMINDERS = 40

    /**
     * Сроки напоминаний «Вы всё ещё…?». На Android будильник после каждого напоминания ставил
     * следующее через интервал от момента показа; показ — ровно в срок, поэтому это та же сетка
     * «первый срок + k × интервал». Прошедшие сроки (приложение было открыто, напоминание молчало,
     * отсчёт шёл — решение пользователя) отбрасываются, сетка не сдвигается.
     */
    fun reminderTimes(plan: NotificationPlan, intervalMin: Int?, now: Instant, max: Int = MAX_REMINDERS): List<Instant> {
        val first = plan.reminderAt ?: return emptyList()
        val interval = intervalMin?.takeIf { it > 0 }?.minutes ?: return emptyList()
        val start = if (first > now) first else first + interval * (((now - first) / interval).toInt() + 1)
        return List(max) { start + interval * it }
    }

    /**
     * Утреннее приглашение «Новый день!» — в ближайший час подъёма, если человек во сне или «Свободе»
     * и утро ещё не наступило. Наступило ([OngoingContent.Morning]) — уведомление уже пришло.
     */
    fun morningAt(input: NotificationInput, plan: NotificationPlan, now: Instant, zone: TimeZone): Instant? {
        val current = input.current ?: return null
        val restful = current.activity.isSleep || current.activity.isFreedom
        if (!input.settings.morningPromptEnabled || !restful || plan.ongoing is OngoingContent.Morning) return null
        return NotificationPlanner.nextWake(now, zone, input.settings.wakeTime)
    }

    /**
     * Живой таймер: то же, что постоянное уведомление Android, но со «Сном» и «Свободой» он
     * гаснет — на экране блокировки ничего (решения пользователя 21 и 22.12.2026): живой таймер живёт
     * 8 часов, а утром приходит «Новый день!» обычным уведомлением.
     */
    fun live(plan: NotificationPlan): OngoingContent? = 
        plan.ongoing?.takeUnless { it.current.activity.isSleep || it.current.activity.isFreedom }

    /** Сколько уже идёт сессия к моменту [at] — для текста «уже 2 ч» в напоминании. */
    fun elapsed(current: CurrentSession, at: Instant): Duration = at - current.session.start
}
