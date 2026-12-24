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
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.pomodoro.NoiseRules
import com.sabonim.timespan.domain.pomodoro.PomodoroAhead
import com.sabonim.timespan.domain.pomodoro.PomodoroService
import com.sabonim.timespan.domain.pomodoro.StrictRules
import com.sabonim.timespan.domain.reminders.AheadSchedule
import com.sabonim.timespan.domain.reminders.NotificationInput
import com.sabonim.timespan.domain.reminders.NotificationPlan
import com.sabonim.timespan.domain.reminders.NotificationPlanner
import com.sabonim.timespan.domain.reminders.OngoingContent
import com.sabonim.timespan.domain.stats.EveningSummary
import com.sabonim.timespan.platform.noise.NoiseController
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
import com.sabonim.timespan.resources.error_pomodoro_failed
import com.sabonim.timespan.resources.pomodoro_strict_cancelled_text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Просьба к системе не усыплять приложение ещё немного; возвращает «готово, можно». */
fun interface BackgroundTime {
    suspend fun hold(): () -> Unit
}

/**
 * Приводит уведомления и живой таймер в соответствие с БД и настройками — как SystemSync
 * Android-версии, но по-айфонному (PLAN.md, раздел 4): будильников нет, поэтому всё, что должно
 * прийти, пока приложение закрыто, ставится заранее ([AheadSchedule]), а постоянное уведомление
 * заменяет живой таймер. Здесь же помодоро: закрывает истёкшие фазы, ставит цепочку их уведомлений
 * ([PomodoroAhead]), помнит уход из строгого фокуса ([StrictRules]) и командует шумом ([NoiseRules]).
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
    private val pomodoro: PomodoroService,
    private val noise: NoiseController,
    private val background: BackgroundTime,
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

    /** Ждёт ближайшей смены фазы, пока процесс жив (на экране или играет шум). */
    private var ticker: Job? = null

    /** Человек ушёл с экрана (не на «свой экран»), а синхронизация этого ещё не записала. */
    @Volatile
    private var leftAt: Instant? = null

    init {
        foreground.onHidden = ::hidden
    }

    /**
     * Ушли с экрана: момент ухода — сразу, а не когда дойдёт очередь, и просьба не усыплять, пока уход не
     * записан и уведомления не поставлены. «Зовите до начала работы, не ждите ухода в фон» —
     * developer.apple.com/documentation/uikit/extending-your-app-s-background-execution-time (прочитано
     * 24.12.2026); раньше ON_STOP звать незачем, поэтому — прямо в нём, без перехода на другой поток.
     */
    private fun hidden() {
        if (!foreground.ownScreen.value) leftAt = clock.instant()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val release = background.hold()
            try {
                syncNowReporting()
            } finally {
                release()
            }
        }
    }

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
                foreground.known,
                foreground.ownScreen,
                pomodoro.observeState(),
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

    /** История заменена файлом: у пришедших уведомлений кнопки прежних дел — нажатие включило бы не то дело. */
    suspend fun historyReplaced() = mutex.withLock { notifications.removeDelivered { true } }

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
        val phase = settlePomodoro(now)
        val input = input(now)
        val plan = NotificationPlanner.plan(input, now, clock.zone)
        val texts = NotificationTexts.load()
        applyLive(plan, texts, phase?.state ?: PomodoroState.Idle, now)
        val pending = reminders(input, plan, texts, now) +
            listOfNotNull(morning(input, plan, texts, now)) +
            listOfNotNull(eveningSummary(input.current, texts, now)) +
            // Помодоро не прочиталось — уже поставленные его уведомления остаются
            (phase?.let { pomodoroAhead(it, texts, now) } ?: lastPending.orEmpty().filter { NotificationIds.isPhaseEnd(it.id) || NotificationIds.isStrict(it.id) })
        if (pending != lastPending) {
            notifications.replacePending(pending)
            lastPending = pending
        }
        cleanDelivered(input.current, plan, phase?.state)
        if (phase != null) {
            scheduleTick(phase, now)
            noise.apply(NoiseRules.command(phase.state, phase.settings), ongoing = phase.state != PomodoroState.Idle)
        }
    }

    /** Помодоро на сейчас; [awaySince] — с какого момента человека нет (только в строгом режиме). */
    private class Phase(val state: PomodoroState, val settings: PomodoroSettings, val awaySince: Instant?)

    /**
     * Запомнить уход, закрыть истёкшее, при возвращении — забыть уход и сказать об отмене. Свой
     * перехват: сбой помодоро не должен оставить без напоминаний. null — не вышло.
     */
    private suspend fun settlePomodoro(now: Instant): Phase? = try {
        val pomodoroSettings = settings.current().pomodoro
        val visible = foreground.visible.value
        // «Настройки», открытые самим приложением, — не уход; видимость ещё не известна — не пугаем
        val left = !visible && foreground.known.value && !foreground.ownScreen.value && pomodoroSettings[PomodoroSwitch.STRICT_MODE]
        // Уход записывается, даже если уже вернулись: приложение могли усыпить раньше, чем он записался
        val leftAt = this.leftAt
        val away = leftAt?.takeIf { pomodoroSettings[PomodoroSwitch.STRICT_MODE] } ?: now.takeIf { left }
        if (away != null && state.strictAwaySince() == null) state.setStrictAwaySince(away)
        if (this.leftAt == leftAt) this.leftAt = null
        val current = try {
            // Сначала закрыть, потом забыть уход: иначе отменённый фокус ожил бы
            pomodoro.current()
        } finally {
            if (visible && state.strictAwaySince() != null) state.setStrictAwaySince(null)
        }
        if (visible && state.strictCancelledPending()) {
            state.setStrictCancelledPending(false)
            messages.inform(Res.string.pomodoro_strict_cancelled_text)
        }
        Phase(current, pomodoroSettings, state.strictAwaySince())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        messages.reportError(Res.string.error_pomodoro_failed, e)
        null
    }

    /** Цепочка фаз вперёд; переключатель «Уведомление» — только о конце фаз: предупреждение строгого режима нужно всегда. */
    private suspend fun pomodoroAhead(phase: Phase, texts: NotificationTexts, now: Instant): List<ScheduledNotification> {
        val segmentId = (phase.state as? PomodoroState.Active)?.segment?.id ?: return emptyList()
        return PomodoroAhead.events(phase.state, phase.settings, phase.awaySince, now).mapIndexedNotNull { index, event ->
            when (event) {
                is PomodoroAhead.Event.PhaseEnd ->
                    if (!phase.settings[PomodoroSwitch.NOTIFICATIONS]) null
                    else texts.phaseEnd(NotificationIds.phaseEnd(segmentId, index), event.at, event.state, phase.settings, clock.zone)
                is PomodoroAhead.Event.StrictWarning -> texts.strictWarning(event.at, StrictRules.GRACE.inWholeSeconds.toInt(), phase.settings)
                is PomodoroAhead.Event.StrictCancel -> texts.strictCancelled(event.at, phase.settings)
            }
        }
    }

    /**
     * Проснуться к ближайшей смене фазы. Приложение могли уже усыпить — не страшно: фазу догонит
     * открытие, а сообщит уведомление. Поэтому из фона просыпаемся чуть позже срока — иначе
     * синхронизация сняла бы уведомление, которое вот-вот придёт. Отмену строгим режимом (10 с)
     * дожидаемся, попросив у системы время: живой таймер сразу перестанет отсчитывать отменённый фокус.
     */
    private fun scheduleTick(phase: Phase, now: Instant) {
        ticker?.cancel()
        val segment = (phase.state as? PomodoroState.Active)?.segment ?: return
        val cancelAt = StrictRules.cancelAt(segment, phase.awaySince, phase.settings)
        val at = cancelAt ?: segment.endsAt ?: return
        val slack = if (foreground.visible.value) Duration.ZERO else TICK_SLACK
        ticker = scope.launch {
            val release = if (cancelAt != null) background.hold() else null
            try {
                delay((at - now + slack).coerceAtLeast(MIN_TICK))
            } catch (e: CancellationException) {
                release?.invoke()
                throw e
            }
            // Отдельно: синхронизация отменяет этот отсчёт и отменила бы сама себя
            scope.launch {
                try {
                    syncNowReporting()
                } finally {
                    release?.invoke()
                }
            }
        }
    }

    /**
     * Живой таймер. Тот же, что уже показан, не трогаем — кроме выхода приложения на экран: iOS могла
     * погасить таймер сама (живёт 8 часов), а запустить его заново даёт только открытое приложение.
     */
    private suspend fun applyLive(plan: NotificationPlan, texts: NotificationTexts, phase: PomodoroState, now: Instant) {
        val content = AheadSchedule.live(plan)?.let { texts.live(it, clock.zone, phase, now) }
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
     * как на Android), «Новый день!», когда дело уже выбрано, помодоро — когда приложение открыли
     * или помодоро кончилось; в фоне из уведомлений о фазах остаётся последнее. [phase] = null —
     * помодоро не прочиталось, его не трогаем.
     */
    private suspend fun cleanDelivered(current: CurrentSession?, plan: NotificationPlan, phase: PomodoroState?) {
        val visible = foreground.visible.value
        val running = (phase as? PomodoroState.Active)?.segment?.id
        val keepSession = current?.session?.id.takeUnless { visible }
        val restful = current != null && (current.activity.isSleep || current.activity.isFreedom)
        val morningLive = plan.ongoing is OngoingContent.Morning || restful
        val lastPhaseEnd = notifications.delivered().filter(NotificationIds::isPhaseEnd).maxWithOrNull(NotificationIds.PHASE_ORDER)
        notifications.removeDelivered { id ->
            (NotificationIds.isReminder(id) && NotificationIds.reminderSession(id) != keepSession) ||
                (id == NotificationIds.MORNING && !morningLive) ||
                (NotificationIds.isPhaseEnd(id) && (visible || phase == PomodoroState.Idle || id != lastPhaseEnd)) ||
                (NotificationIds.isStrict(id) && visible) ||
                (NotificationIds.isQuestion(id) && (visible || (phase != null && id != running?.let(NotificationIds::question))))
        }
    }

    private companion object {
        val TICK_SLACK: Duration = 1500.milliseconds

        /** Срок уже прошёл, а фаза не закрылась (сбой записи) — не крутить без паузы. */
        val MIN_TICK: Duration = 1.seconds
    }
}
