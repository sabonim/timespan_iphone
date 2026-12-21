package com.sabonim.timespan.platform.sync

import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.toDate
import com.sabonim.timespan.core.ui.AppForeground
import com.sabonim.timespan.core.ui.LanguageController
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.retryReporting
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.data.repo.SessionRepository
import com.sabonim.timespan.data.repo.StatsRepository
import com.sabonim.timespan.data.settings.NotificationStateRepository
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.reminders.AheadSchedule
import com.sabonim.timespan.domain.reminders.NotificationInput
import com.sabonim.timespan.domain.reminders.NotificationPlan
import com.sabonim.timespan.domain.reminders.NotificationPlanner
import com.sabonim.timespan.domain.reminders.OngoingContent
import com.sabonim.timespan.domain.stats.EveningSummary
import com.sabonim.timespan.platform.notifications.LiveActivityPort
import com.sabonim.timespan.platform.notifications.LiveContent
import com.sabonim.timespan.platform.notifications.NotificationAccess
import com.sabonim.timespan.platform.notifications.NotificationIds
import com.sabonim.timespan.platform.notifications.NotificationSystem
import com.sabonim.timespan.platform.notifications.NotificationTexts
import com.sabonim.timespan.platform.notifications.ScheduledNotification
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_evening_summary_failed
import com.sabonim.timespan.resources.error_notifications_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Instant

/**
 * Приводит уведомления и живой таймер в соответствие с БД и настройками — как SystemSync
 * Android-версии, но по-айфонному (PLAN.md, раздел 4): будильников нет, поэтому всё, что должно
 * прийти, пока приложение закрыто, ставится заранее ([AheadSchedule]), а постоянное уведомление
 * заменяет живой таймер. Помодоро, шум и строгий режим добавит блок 6.
 *
 * [syncNow] идемпотентна: читает всё заново и выставляет систему так, как велит
 * [NotificationPlanner]; вызовы идут по очереди (Mutex).
 */
class SystemSync(
    private val sessions: SessionRepository,
    private val stats: StatsRepository,
    private val activities: ActivityRepository,
    private val settings: SettingsRepository,
    private val state: NotificationStateRepository,
    private val foreground: AppForeground,
    private val access: NotificationAccess,
    private val notifications: NotificationSystem,
    private val live: LiveActivityPort,
    private val messages: UserMessages,
    private val clock: AppClock,
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()

    /** Что уже отдано системе — одинаковое не ставится заново на каждый тик наблюдателя. */
    private var lastPending: List<ScheduledNotification>? = null
    private var lastLive: LiveContent? = null
    private var liveApplied = false

    /** Приложение уходило с экрана: при возвращении показать живой таймер заново. */
    private var liveRelaunch = true

    /**
     * Наблюдатель: смена сессии, активностей, настроек, состояния напоминаний, языка, выход
     * приложения на экран (там же iOS даёт запустить живой таймер заново) и включение уведомлений.
     * Вызывается один раз при запуске.
     */
    fun start() {
        scope.launch {
            combine(
                sessions.observeCurrent(),
                activities.observeAllNormal(),
                activities.observeFreedom(),
                settings.settings,
                state.reminderState,
                LanguageController.changes,
                foreground.visible,
                access.enabled,
            ) { _ -> }
                .retryReporting(messages, Res.string.error_notifications_failed)
                .conflate()
                .collect { syncNowReporting() }
        }
    }

    suspend fun syncNow() = mutex.withLock { applyAll(clock.instant()) }

    /** [syncNow] со своим сообщением о сбое — для кнопок: главное действие уже сделано. */
    suspend fun syncNowReporting() {
        try {
            syncNow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(Res.string.error_notifications_failed, e)
        }
    }

    /** «Да» в напоминании: человек всё ещё занят тем же — отсчёт заново. */
    suspend fun confirmReminder() = mutex.withLock {
        val now = clock.instant()
        state.setReminderAnchor(now)
        notifications.removeDelivered(NotificationIds::isReminder)
        applyAll(now)
    }

    private suspend fun input(now: Instant): NotificationInput {
        val today = now.toDate(clock.zone)
        return NotificationInput(
            current = sessions.observeCurrent().first(),
            // +1: текущая активность из кнопок выпадает
            recent = activities.recentFirst(NotificationPlanner.MAX_BUTTONS + 1),
            morning = activities.morningFirst(today.minusDays(NotificationPlanner.MORNING_HISTORY_DAYS), NotificationPlanner.MAX_BUTTONS + 1),
            freedom = activities.findFreedom(),
            settings = settings.current(),
            reminders = state.currentReminderState(),
        )
    }

    private suspend fun applyAll(now: Instant) {
        val input = input(now)
        val plan = NotificationPlanner.plan(input, now, clock.zone)
        val texts = NotificationTexts.load()
        applyLive(plan, texts)
        val pending = reminders(input, plan, texts, now) +
            listOfNotNull(morning(input, plan, texts, now)) +
            listOfNotNull(eveningSummary(input.current, texts, now))
        if (pending != lastPending) {
            notifications.replacePending(pending)
            lastPending = pending
        }
        cleanDelivered(input.current, plan)
    }

    /**
     * Живой таймер. Тот же, что уже показан, не трогаем — кроме выхода приложения на экран: iOS могла
     * погасить таймер сама (живёт 8 часов), а запустить его заново даёт только открытое приложение.
     */
    private suspend fun applyLive(plan: NotificationPlan, texts: NotificationTexts) {
        val content = AheadSchedule.live(plan)?.let { texts.live(it, clock.zone) }
        val visible = foreground.visible.value
        if (!visible) liveRelaunch = true
        if (liveApplied && content == lastLive && !(visible && liveRelaunch)) return
        live.show(content)
        lastLive = content
        liveApplied = true
        if (visible) liveRelaunch = false
    }

    private suspend fun reminders(input: NotificationInput, plan: NotificationPlan, texts: NotificationTexts, now: Instant): List<ScheduledNotification> {
        val current = input.current ?: return emptyList()
        return AheadSchedule.reminderTimes(plan, input.settings.reminderIntervalMin, now).mapIndexed { index, at ->
            texts.reminder(NotificationIds.reminder(current.session.id, index), current, AheadSchedule.elapsed(current, at), at)
        }
    }

    private suspend fun morning(input: NotificationInput, plan: NotificationPlan, texts: NotificationTexts, now: Instant): ScheduledNotification? {
        val at = AheadSchedule.morningAt(input, plan, now, clock.zone) ?: return null
        val sleeping = input.current?.activity
        return texts.morning(at, input.morning.filter { it.id != sleeping?.id }.take(NotificationPlanner.MAX_BUTTONS))
    }

    /**
     * Легли спать — итоги дня через [EveningSummary.SETTLE] (10 с). На Android их показывал
     * будильник; здесь уведомление ставится сразу с итогами на тот момент, и отметка «за этот сон
     * сводка была» — тоже сразу: иначе следующая синхронизация показала бы её второй раз. Пока
     * идёт тот же сон и срок не прошёл, уведомление ставится заново (список заменяется целиком);
     * передумали спать — уходит вместе с остальными поставленными.
     */
    private suspend fun eveningSummary(current: CurrentSession?, texts: NotificationTexts, now: Instant): ScheduledNotification? = try {
        if (current == null || !current.activity.isSleep) {
            null
        } else {
            val sleepDay = current.session.logicalDay
            val entries = stats.observeDays(sleepDay.minusDays(1), sleepDay).first()
            val settleAt = current.session.start + EveningSummary.SETTLE
            val marked = state.eveningSummarySleep()
            val at = if (settleAt > now) settleAt else now
            // Решение — как в момент показа; отметку не учитываем, если срок ещё впереди: её поставили мы
            val decision = EveningSummary.decide(current, entries, marked.takeIf { settleAt <= now }, at)
            val day = decision.day
            if (day == null) {
                null
            } else {
                val dayStats = EveningSummary.stats(day, entries, at)
                if (marked != current.session.id) state.setEveningSummarySleep(current.session.id)
                if (dayStats.isEmpty) null else texts.summary(NotificationIds.summary(current.session.id), settleAt.takeIf { it > now }, dayStats)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        messages.reportError(Res.string.error_evening_summary_failed, e)
        null
    }

    /**
     * Пришедшие, но устаревшие: напоминания о прошлых сессиях (и все — пока приложение на экране,
     * как на Android), «Новый день!», когда дело уже выбрано.
     */
    private suspend fun cleanDelivered(current: CurrentSession?, plan: NotificationPlan) {
        val keepSession = current?.session?.id.takeUnless { foreground.visible.value }
        val restful = current != null && (current.activity.isSleep || current.activity.isFreedom)
        val morningLive = plan.ongoing is OngoingContent.Morning || restful
        notifications.removeDelivered { id ->
            (NotificationIds.isReminder(id) && NotificationIds.reminderSession(id) != keepSession) ||
                (id == NotificationIds.MORNING && !morningLive)
        }
    }
}
