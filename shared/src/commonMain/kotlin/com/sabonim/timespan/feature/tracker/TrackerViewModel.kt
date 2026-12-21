package com.sabonim.timespan.feature.tracker

import com.sabonim.timespan.core.time.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import com.sabonim.timespan.resources.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.data.repo.SessionRepository
import com.sabonim.timespan.data.repo.StatsRepository
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.data.settings.NotificationPromptState
import com.sabonim.timespan.data.settings.NotificationStateRepository
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.DndOption
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.ReminderState
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.reminders.NotificationPlanner
import com.sabonim.timespan.domain.tracking.StartTimeRules
import com.sabonim.timespan.domain.tracking.SwitchResult
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.PomodoroQuestion
import com.sabonim.timespan.domain.pomodoro.PomodoroService
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.domain.praise.PraiseRules
import com.sabonim.timespan.domain.stats.Streak
import com.sabonim.timespan.domain.stats.StreakRules
import com.sabonim.timespan.core.ui.PraiseOverlay
import com.sabonim.timespan.platform.notifications.NotificationAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import com.sabonim.timespan.core.time.AppClock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.LocalTime

data class TrackerUiState(
    val loading: Boolean = true,
    val activities: List<TrackedActivity> = emptyList(),
    /** «Свобода» — для её кнопки: своё название и иконка. null — нет строки (кнопки тоже нет). */
    val freedom: TrackedActivity? = null,
    val current: CurrentSession? = null,
    val timerStyle: TimerStyle = TimerStyle.DOTS,
    /** Значок «не беспокоить» нужен, только если напоминания включены. */
    val remindersOn: Boolean = false,
    /** Как записано; действует ли сейчас — решает экран по часам ([DoNotDisturb.isActive]). */
    val doNotDisturb: DoNotDisturb? = null,
    val wakeTime: LocalTime = AppSettings.DEFAULT_WAKE_TIME,
    val showNotificationsBanner: Boolean = false,
    /** Сменили активность посреди тишины на срок — спросить, оставить ли её (решение пользователя). */
    val keepQuietQuestion: Instant? = null,
    /** Сменили активность посреди фокуса (или ушли в сон) — спросить: прервать помодоро или продолжить (SPEC.md). */
    val pomodoroQuestion: PomodoroQuestion? = null,
    /** Помодоро — для красной плашки в шапке. */
    val pomodoro: PomodoroState = PomodoroState.Idle,
)

class TrackerViewModel constructor(
    private val activities: ActivityRepository,
    sessions: SessionRepository,
    private val stats: StatsRepository,
    private val settings: SettingsRepository,
    private val notificationState: NotificationStateRepository,
    access: NotificationAccess,
    private val tracking: TrackingService,
    private val pomodoro: PomodoroService,
    private val praise: PraiseOverlay,
    private val messages: UserMessages,
    private val clock: AppClock,
) : ViewModel() {

    private val keepQuietQuestion = MutableStateFlow<Instant?>(null)
    /** О каком отрезке спрашиваем «прервать?»; null — не спрашиваем. */
    private val pomodoroQuestion = MutableStateFlow<PomodoroQuestion?>(null)

    /**
     * Для тестов: заданы ли вопросы, сразу после действия. [state] собирается из нескольких
     * потоков и может догнать позже — проверка «вопроса нет» по нему видела бы старое значение.
     */
    internal val keepQuietAsked: Instant? get() = keepQuietQuestion.value
    internal val pomodoroAsked: PomodoroQuestion? get() = pomodoroQuestion.value

    private val notificationsUi = combine(
        notificationState.reminderState,
        access.enabled,
        notificationState.promptState,
        keepQuietQuestion,
        pomodoroQuestion,
    ) { reminders, enabled, prompt, question, pomodoro -> NotificationsUi(reminders, enabled, prompt, question, pomodoro) }

    val state: StateFlow<TrackerUiState> = combine(
        combine(activities.observeVisible(), activities.observeFreedom().onEach(::reportMissingFreedom), ::Pair),
        sessions.observeCurrent(),
        settings.settings,
        combine(notificationsUi, pomodoro.observeState(), ::Pair),
    ) { (list, freedom), current, appSettings, (n, pomodoroState) ->
        TrackerUiState(
            loading = false,
            activities = list,
            freedom = freedom,
            current = current,
            timerStyle = appSettings.timerStyle,
            remindersOn = appSettings.reminderIntervalMin != null,
            doNotDisturb = n.reminders.doNotDisturb,
            wakeTime = appSettings.wakeTime,
            showNotificationsBanner = !n.enabled && !n.prompt.bannerDismissed,
            keepQuietQuestion = n.question,
            pomodoroQuestion = n.pomodoroQuestion,
            pomodoro = pomodoroState,
        )
    }
        .catchReporting(messages, Res.string.error_load_failed, TrackerUiState(loading = false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrackerUiState())

    private var freedomMissingReported = false

    /**
     * Строки «Свободы» нет (не должно быть: бэкап её проверяет, удалить нельзя) — кнопка пропадает,
     * и человек должен узнать, что беда с данными, а не гадать, куда она делась. Один раз на экран.
     */
    private fun reportMissingFreedom(freedom: TrackedActivity?) {
        if (freedom != null || freedomMissingReported) return
        freedomMissingReported = true
        messages.reportError(Res.string.error_load_failed, IllegalStateException("freedom activity missing"))
    }

    fun onActivityClick(activityId: Long) = switchTo(activityId, Duration.ZERO)

    fun onBackdate(activityId: Long, minutes: Long) = switchTo(activityId, (minutes).minutes)

    /** «Выбрать время…» → «во сколько»: время на циферблате сегодня (или вчера, если ещё не наступило). */
    fun onStartAt(activityId: Long, time: LocalTime) {
        val now = clock.instant()
        switchTo(activityId, StartTimeRules.agoOf(StartTimeRules.startAt(time, now, clock.zone), now))
    }

    // В «Свободе» напоминаний нет — про тишину не спрашиваем
    fun onFreedom() = launchReporting(messages, Res.string.error_switch_failed) {
        if (tracking.goFree() != SwitchResult.ALREADY_CURRENT) askAboutPomodoro(toSleep = false)
    }

    fun onDoNotDisturb(option: DndOption) = launchReporting(messages, Res.string.error_save_failed) {
        val current = checkNotNull(state.value.current) { "no current session" }
        val dnd = NotificationPlanner.doNotDisturb(
            option = option,
            currentSessionId = current.session.id,
            now = clock.instant(),
            zone = clock.zone,
            wakeTime = settings.current().wakeTime,
        )
        notificationState.setDoNotDisturb(dnd)
    }

    fun onDoNotDisturbOff() = launchReporting(messages, Res.string.error_save_failed) {
        notificationState.setDoNotDisturb(null)
    }

    fun onKeepQuietAnswer(keep: Boolean): Job? {
        keepQuietQuestion.value = null
        return if (keep) null else onDoNotDisturbOff()
    }

    /** Ответ «прервать помодоро?»: прервать — серия заканчивается без окна итогов (это не «Стоп»). */
    fun onPomodoroAnswer(interrupt: Boolean): Job? {
        val segmentId = pomodoroQuestion.value?.segmentId
        pomodoroQuestion.value = null
        if (!interrupt || segmentId == null) return null
        return launchReporting(messages, Res.string.error_pomodoro_failed) { pomodoro.interrupt(segmentId) }
    }

    /** Плашка досчитала до нуля: закрыть фазу, не дожидаясь будильника. */
    fun onPomodoroDue() = launchReporting(messages, Res.string.error_pomodoro_failed) { pomodoro.current() }

    fun dismissNotificationsBanner() = launchReporting(messages, Res.string.error_save_failed) {
        notificationState.setBannerDismissed()
    }

    private fun switchTo(activityId: Long, ago: Duration) =
        launchReporting(messages, Res.string.error_switch_failed) {
            val quietUntil = timedQuietUntil()
            // До переключения: сбой чтения после него сказал бы «не переключилось», хотя переключилось
            val sleepGoal = settings.current().sleepGoal
            // Что шло до нажатия — то, что человек видел на экране: за сон хвалят по нему
            val previous = state.value.current
            val result = tracking.switchTo(activityId, ago)
            if (result != SwitchResult.ALREADY_CURRENT) {
                // Новое дело — из БД, а не из списка на экране: он мог ещё не загрузиться
                val next = activities.get(activityId)
                // Вернулись к прежней сессии после ошибочного нажатия — её окна уже были показаны, когда она началась
                if (next != null && result == SwitchResult.STARTED) {
                    // Новый ли день начал сон — по дням после пересчёта (DayAssigner), не по календарю
                    val sleepDays = previous?.takeIf { it.activity.isSleep }?.let { tracking.dayChange(it.session.id) }
                    praise.show(PraiseRules.afterSwitch(previous, next, clock.instant().minus(ago), sleepGoal, sleepDays, streakDay(next)))
                }
                askAboutPomodoro(next?.isSleep == true)
                askKeepQuiet(quietUntil, activityId)
            }
        }

    /**
     * Серия только что запущенного дела, если сегодня её «круглый» день. Переключение уже
     * записано — сбой здесь лишь оставит без похвалы, со своим сообщением.
     */
    private suspend fun streakDay(next: TrackedActivity): Streak? {
        if (!next.tracksStreak) return null
        return try {
            val history = stats.activitySessions(next.id)
            val today = history.lastOrNull { it.to == null }?.day ?: return null
            StreakRules.milestoneToday(history, today, clock.instant())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(Res.string.error_load_failed, e)
            null
        }
    }

    /**
     * Только посреди фокуса: перерыв от смены дела не страдает. Переключение уже
     * записано — сбой здесь со своим сообщением, а не «не удалось переключить».
     */
    private suspend fun askAboutPomodoro(toSleep: Boolean) {
        pomodoroQuestion.value = try {
            pomodoro.questionAfterSwitch(toSleep)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(Res.string.error_pomodoro_failed, e)
            null
        }
    }

    /** Конец тишины на срок, если она идёт; «до смены активности» снимается сама и вопроса не требует. */
    private suspend fun timedQuietUntil(): Instant? {
        val dnd = notificationState.currentReminderState().doNotDisturb as? DoNotDisturb.Until ?: return null
        return dnd.end.takeIf { clock.instant() < it }
    }

    /**
     * Спрашиваем, только если тишина на что-то влияет: напоминания включены, а
     * новое дело — не сон и не «Свобода» (там напоминаний нет и так).
     */
    private suspend fun askKeepQuiet(quietUntil: Instant?, activityId: Long) {
        if (quietUntil == null || settings.current().reminderIntervalMin == null) return
        val activity = activities.get(activityId) ?: return
        if (!activity.isSleep && !activity.isFreedom) keepQuietQuestion.value = quietUntil
    }

    private data class NotificationsUi(
        val reminders: ReminderState,
        val enabled: Boolean,
        val prompt: NotificationPromptState,
        val question: Instant?,
        val pomodoroQuestion: PomodoroQuestion?,
    )

    companion object {
        /** Варианты «началось N назад» в меню иконки. */
        val BACKDATE_MINUTES = listOf(5L, 10L, 15L, 30L, 60L)
    }
}
