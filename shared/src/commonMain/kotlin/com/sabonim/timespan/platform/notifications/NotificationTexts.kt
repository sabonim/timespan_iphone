package com.sabonim.timespan.platform.notifications

import com.sabonim.timespan.core.time.AppLocale
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.time.isZero
import com.sabonim.timespan.core.ui.components.activityLabel
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.loadDurationTexts
import com.sabonim.timespan.core.ui.resourceLanguageTag
import com.sabonim.timespan.core.ui.spokenLocale
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.core.ui.PomodoroTexts
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroQuestion
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.pomodoro.PomodoroEngine
import com.sabonim.timespan.domain.reminders.OngoingContent
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.domain.stats.ActivityTotal
import com.sabonim.timespan.domain.stats.DayStats
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.dnd_until_switch_short
import com.sabonim.timespan.resources.dnd_until_time
import com.sabonim.timespan.resources.evening_summary_line
import com.sabonim.timespan.resources.evening_summary_title
import com.sabonim.timespan.resources.evening_summary_total
import com.sabonim.timespan.resources.freedom
import com.sabonim.timespan.resources.morning_text
import com.sabonim.timespan.resources.morning_title
import com.sabonim.timespan.resources.ongoing_text_quiet
import com.sabonim.timespan.resources.pomodoro_chip
import com.sabonim.timespan.resources.pomodoro_finish
import com.sabonim.timespan.resources.pomodoro_icon
import com.sabonim.timespan.resources.pomodoro_icon_paused
import com.sabonim.timespan.resources.pomodoro_phase_paused
import com.sabonim.timespan.resources.pomodoro_strict_cancelled_text
import com.sabonim.timespan.resources.pomodoro_strict_cancelled_title
import com.sabonim.timespan.resources.pomodoro_strict_warning_text
import com.sabonim.timespan.resources.pomodoro_strict_warning_title
import com.sabonim.timespan.resources.pomodoro_switch_continue
import com.sabonim.timespan.resources.pomodoro_switch_interrupt
import com.sabonim.timespan.resources.pomodoro_switch_sleep_text
import com.sabonim.timespan.resources.pomodoro_switch_text
import com.sabonim.timespan.resources.pomodoro_switch_title
import com.sabonim.timespan.resources.pomodoro_until
import com.sabonim.timespan.resources.reminder_change
import com.sabonim.timespan.resources.reminder_text
import com.sabonim.timespan.resources.reminder_title
import com.sabonim.timespan.resources.reminder_yes
import com.sabonim.timespan.resources.stats_percent
import com.sabonim.timespan.resources.stats_percent_below_one
import com.sabonim.timespan.resources.tracker_since
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.getString
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Тексты уведомлений и живого таймера — на языке приложения, а не телефона (как Notifications.kt
 * Android-версии). Собираются заново при каждой синхронизации: язык могли сменить.
 */
class NotificationTexts private constructor(private val locale: AppLocale, private val freedom: String) {

    fun label(activity: TrackedActivity): String = activityLabel(activity, freedom)

    private fun name(activity: TrackedActivity): String = activityName(activity, freedom)

    /** Живой таймер: «💼 Работа», «с 14:05 · 🔕 до 15:00»; утром — «☀️ Новый день!». */
    suspend fun live(content: OngoingContent, zone: TimeZone, pomodoro: PomodoroState, now: Instant): LiveContent {
        val (title, text) = when (content) {
            is OngoingContent.Tracking -> label(content.current.activity) to trackingText(content.current, content.quietUntil, zone)
            is OngoingContent.Morning -> getString(Res.string.morning_title) to getString(Res.string.morning_text)
        }
        val buttons = content.buttons.map { LiveButton(it.id, label(it)) } +
            listOfNotNull((content as? OngoingContent.Tracking)?.freedomButton?.let { LiveButton(LiveButton.FREEDOM, label(it)) })
        val start = content.timerStart
        return LiveContent(title, text, hasTimer = start != null, timerStartMs = start?.toEpochMilliseconds() ?: 0, buttons = buttons, pomodoro = livePomodoro(pomodoro, now))
    }

    private suspend fun livePomodoro(state: PomodoroState, now: Instant): LivePomodoro? = when (state) {
        PomodoroState.Idle -> null
        is PomodoroState.Awaiting -> LivePomodoro(
            getString(Res.string.pomodoro_chip, getString(Res.string.pomodoro_icon), getString(PomodoroTexts.awaitingTitle(state))),
            counting = false, startMs = 0, endMs = 0, still = "",
        )
        is PomodoroState.Active -> {
            val segment = state.segment
            val phase = getString(PomodoroTexts.phaseName(segment.phase))
            val endsAt = segment.endsAt
            if (endsAt == null) {
                val label = getString(Res.string.pomodoro_chip, getString(Res.string.pomodoro_icon_paused), getString(Res.string.pomodoro_phase_paused, phase))
                LivePomodoro(label, counting = false, startMs = 0, endMs = 0, still = DurationFormatter.countdown(segment.remaining(now), locale))
            } else {
                val label = getString(Res.string.pomodoro_chip, getString(Res.string.pomodoro_icon), phase)
                LivePomodoro(label, counting = true, startMs = segment.start.toEpochMilliseconds(), endMs = endsAt.toEpochMilliseconds(), still = "")
            }
        }
    }

    /**
     * Конец фазы — тексты и кнопки как в showPomodoroAlert Android-версии. Звук и вибрация — по
     * переключателям: закрытое приложение само звучать не может, за него звучит уведомление.
     */
    suspend fun phaseEnd(id: String, at: Instant, state: PomodoroState, settings: PomodoroSettings, zone: TimeZone): ScheduledNotification {
        val finish = NotificationButton(NotificationIds.ACTION_POMODORO_STOP, getString(Res.string.pomodoro_finish))
        val sound = pomodoroSound(settings, PomodoroMelody.of(state, settings))
        return when (state) {
            PomodoroState.Idle -> error("no alert for an idle pomodoro")
            is PomodoroState.Awaiting -> {
                val length = DurationFormatter.words(loadDurationTexts(locale), PomodoroEngine.length(state.next, settings))
                // Строгий фокус начинается в приложении: из закрытого он тут же считался бы уходом
                val opensApp = settings[PomodoroSwitch.STRICT_MODE] && state.next == PomodoroPhase.FOCUS
                val next = NotificationButton(NotificationIds.ACTION_POMODORO_NEXT, getString(PomodoroTexts.startNextLabel(state)), opensApp)
                ScheduledNotification(id, at, getString(PomodoroTexts.awaitingTitle(state)), getString(PomodoroTexts.awaitingText(state), length), listOf(next, finish), sound)
            }
            is PomodoroState.Active -> {
                val until = checkNotNull(state.segment.endsAt) { "auto-started phase must be running" }
                ScheduledNotification(
                    id, at, getString(PomodoroTexts.startedTitle(state.segment.phase)),
                    getString(Res.string.pomodoro_until, DateFormatter.timeOfDay(until, zone, locale)), listOf(finish), sound,
                )
            }
        }
    }

    suspend fun strictWarning(at: Instant, seconds: Int, settings: PomodoroSettings) = ScheduledNotification(
        NotificationIds.STRICT_WARNING, at, getString(Res.string.pomodoro_strict_warning_title), getString(Res.string.pomodoro_strict_warning_text, seconds),
        sound = pomodoroSound(settings),
    )

    /** Фокус отменён строгим режимом — сказать почему, а не тихо остановить. */
    suspend fun strictCancelled(at: Instant, settings: PomodoroSettings) = ScheduledNotification(
        NotificationIds.STRICT_CANCELLED, at, getString(Res.string.pomodoro_strict_cancelled_title), getString(Res.string.pomodoro_strict_cancelled_text),
        sound = pomodoroSound(settings),
    )

    /** Дело сменили из живого таймера или уведомления посреди фокуса — «прервать?» (решение пользователя). */
    suspend fun question(question: PomodoroQuestion) = ScheduledNotification(
        id = NotificationIds.question(question.segmentId),
        at = null,
        title = getString(Res.string.pomodoro_switch_title),
        body = getString(if (question.toSleep) Res.string.pomodoro_switch_sleep_text else Res.string.pomodoro_switch_text),
        buttons = listOf(
            NotificationButton(NotificationIds.interrupt(question.segmentId), getString(Res.string.pomodoro_switch_interrupt)),
            NotificationButton(NotificationIds.ACTION_POMODORO_KEEP, getString(Res.string.pomodoro_switch_continue)),
        ),
        sound = NotificationSound.Silent,
    )

    /** [melody] = null — обычный звук уведомления. */
    private fun pomodoroSound(settings: PomodoroSettings, melody: PomodoroMelody? = null): NotificationSound = when {
        settings[PomodoroSwitch.SOUND] -> melody?.let { NotificationSound.File(it.fileName) } ?: NotificationSound.Default
        settings[PomodoroSwitch.VIBRATION] -> NotificationSound.VIBRATION_ONLY
        else -> NotificationSound.Silent
    }

    private suspend fun trackingText(current: CurrentSession, quiet: DoNotDisturb?, zone: TimeZone): String {
        val since = getString(Res.string.tracker_since, DateFormatter.timeOfDay(current.session.start, current.session.zone, locale))
        val quietText = when (quiet) {
            is DoNotDisturb.Until -> getString(Res.string.dnd_until_time, DateFormatter.timeOfDay(quiet.end, zone, locale))
            is DoNotDisturb.UntilSwitch -> getString(Res.string.dnd_until_switch_short)
            null -> return since
        }
        return getString(Res.string.ongoing_text_quiet, since, quietText)
    }

    /** «💼 — всё ещё?» / «Работа · уже 2 ч»; кнопки «Да» (без открытия приложения) и «Сменить». */
    suspend fun reminder(id: String, current: CurrentSession, elapsed: Duration, at: Instant): ScheduledNotification {
        val activity = current.activity
        val subject = (activity.icon as? ActivityIcon.Emoji)?.value ?: name(activity)
        return ScheduledNotification(
            id = id,
            at = at,
            title = getString(Res.string.reminder_title, subject),
            body = getString(Res.string.reminder_text, name(activity), DurationFormatter.words(loadDurationTexts(locale), elapsed)),
            buttons = listOf(
                NotificationButton(NotificationIds.ACTION_REMINDER_YES, getString(Res.string.reminder_yes)),
                NotificationButton(NotificationIds.ACTION_OPEN, getString(Res.string.reminder_change), opensApp = true),
            ),
        )
    }

    /** «☀️ Новый день!» с кнопками утренних дел — нажатие включает дело, не открывая приложение. */
    suspend fun morning(at: Instant, buttons: List<TrackedActivity>): ScheduledNotification = ScheduledNotification(
        id = NotificationIds.MORNING,
        at = at,
        title = getString(Res.string.morning_title),
        body = getString(Res.string.morning_text),
        buttons = buttons.map { NotificationButton(NotificationIds.switchTo(it.id), label(it)) },
    )

    /** Итоги дня: «Сон — 7 ч · 30%» по строке, без иконок (решение пользователя на Android). */
    suspend fun summary(id: String, at: Instant?, stats: DayStats): ScheduledNotification {
        val words = loadDurationTexts(locale)
        val lines = stats.totals.map { total ->
            getString(Res.string.evening_summary_line, name(total.activity), DurationFormatter.words(words, total.duration), percent(total))
        }
        val totalText = getString(Res.string.evening_summary_total, DurationFormatter.words(words, stats.total))
        return ScheduledNotification(id, at, getString(Res.string.evening_summary_title), (lines + totalText).joinToString("\n"))
    }

    private suspend fun percent(total: ActivityTotal): String {
        val percent = (total.share * PERCENT).roundToInt()
        return if (percent == 0 && !total.duration.isZero) getString(Res.string.stats_percent_below_one) else getString(Res.string.stats_percent, percent)
    }

    companion object {
        private const val PERCENT = 100

        /** Тексты на языке, на котором приложение говорит сейчас. */
        suspend fun load(): NotificationTexts = NotificationTexts(spokenLocale(resourceLanguageTag()), getString(Res.string.freedom))
    }
}
