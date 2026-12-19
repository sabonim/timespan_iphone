package com.sabonim.timespan.feature.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import com.sabonim.timespan.core.ui.currentLocale
import kotlinx.coroutines.launch
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.core.ui.restoreDraft
import com.sabonim.timespan.core.ui.saveDraft
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.data.repo.StatsRepository
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.stats.PomodoroInDay
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.tracking.EditOutcome
import com.sabonim.timespan.domain.tracking.StartTimeRules
import com.sabonim.timespan.domain.tracking.TimelineEdit
import com.sabonim.timespan.domain.tracking.TimelineEditException
import com.sabonim.timespan.domain.tracking.TrackingService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.data.settings.SettingsRepository
import kotlin.time.Duration
import com.sabonim.timespan.core.time.AppClock
import kotlinx.datetime.DayOfWeek
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

/**
 * Меню статистики — два ряда (SPEC.md, «Статистика»; решение пользователя 2026-11-24: раньше пять
 * вкладок в ряд, названных то по времени, то по виду, то по теме). Верхний ряд — о чём.
 */
@Serializable
enum class StatsSection { GENERAL, ACTIVITY, STREAKS, SLEEP }

/** Второй ряд «Общего» — за какое время: день, неделя, месяц или список всех дней. */
@Serializable
enum class GeneralView { DAY, WEEK, MONTH, ALL_DAYS }

/** Второй ряд «Активности»: сводка за всю историю, месяц или тепловая карта за год. */
@Serializable
enum class ActivityView { SUMMARY, MONTH, YEAR }

/** Место в статистике, куда вернёт «назад»: оба ряда меню и выбранное дело. */
@Serializable
data class StatsPlace(val section: StatsSection, val generalView: GeneralView, val activityId: Long?, val activityView: ActivityView)

data class DayUiState(
    val loading: Boolean = true,
    val day: LocalDate? = null,
    val today: LocalDate? = null,
    /** Сессии дня; итоги считает экран по часам — у идущей сессии время растёт. */
    val entries: List<SessionEntry> = emptyList(),
    /** Фокусы помодоро дня; делит по делам экран (PomodoroInDay) — у идущего время растёт. */
    val focus: List<PomodoroSegment> = emptyList(),
) {
    val canGoForward: Boolean get() = day != null && today != null && day < today
}

/** День «Ленты дней»: дата, его сессии и число законченных помодоро. */
data class FeedDay(val day: LocalDate, val entries: List<SessionEntry>, val pomodoros: Int = 0)

/** Что правится в ленте дня (решение пользователя: долгое нажатие → меню). */
@Serializable
enum class EditAction { CHANGE_ACTIVITY, MOVE_START, MOVE_END, INSERT }

/** Какое время выбирается на часах. */
@Serializable
enum class TimeTarget { START, END, INSERT_FROM, INSERT_TO }

/**
 * Шаг правки ленты; переживает поворот и выгрузку процесса (SavedStateHandle).
 * Время — миллисекунды UTC: так его можно сохранить.
 */
@Serializable
sealed interface EditStep {
    val sessionId: Long

    @Serializable
    data class ChooseActivity(override val sessionId: Long, val forInsert: Boolean) : EditStep

    /** [zoneId] — пояс самой сессии: в нём лента показывает время, в нём его и выбирают. */
    @Serializable
    data class PickTime(
        override val sessionId: Long,
        val target: TimeTarget,
        val initialMs: Long,
        val zoneId: String,
        val activityId: Long? = null,
        val fromMs: Long? = null,
    ) : EditStep

    /** Правка накроет дела целиком — показать, какие, и спросить. */
    @Serializable
    data class Confirm(override val sessionId: Long, val edit: EditDraft, val removed: List<RemovedRow>) : EditStep
}

/** Правка в сохраняемом виде (TimelineEdit с Instant не сериализуется). */
@Serializable
data class EditDraft(
    val action: EditAction,
    val sessionId: Long,
    val activityId: Long? = null,
    val fromMs: Long? = null,
    val toMs: Long? = null,
) {
    fun toEdit(): TimelineEdit = when (action) {
        EditAction.CHANGE_ACTIVITY -> TimelineEdit.ChangeActivity(sessionId, checkNotNull(activityId))
        EditAction.MOVE_START -> TimelineEdit.MoveStart(sessionId, Instant.fromEpochMilliseconds(checkNotNull(fromMs)))
        EditAction.MOVE_END -> TimelineEdit.MoveEnd(sessionId, Instant.fromEpochMilliseconds(checkNotNull(toMs)))
        EditAction.INSERT -> TimelineEdit.InsertInside(
            sessionId,
            checkNotNull(activityId),
            Instant.fromEpochMilliseconds(checkNotNull(fromMs)),
            Instant.fromEpochMilliseconds(checkNotNull(toMs)),
        )
    }
}

/** Дело, которое пропадёт: для строки предупреждения и для подтверждения ровно этого списка. */
@Serializable
data class RemovedRow(val sessionId: Long, val activityId: Long, val startMs: Long, val endMs: Long, val zoneId: String)

data class FeedUiState(
    val loading: Boolean = true,
    /** Новые сверху; только дни, в которые что-то записано. */
    val days: List<FeedDay> = emptyList(),
    /** История старше показанной есть — можно подгрузить. */
    val canLoadMore: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val savedState: SavedStateHandle,
    private val stats: StatsRepository,
    activities: ActivityRepository,
    private val tracking: TrackingService,
    private val messages: UserMessages,
    settings: SettingsRepository,
    private val clock: AppClock,
) : ViewModel() {

    /**
     * Язык приложения — для времени в сообщении «вне дела» (на Android его давал AppResources);
     * экран кладёт сюда свой ([TrackLocale]).
     */
    var locale: AppLocale = AppLocale.ENGLISH

    /** Первый день недели из настроек; null — как в языке (WeekRules). */
    val weekStart: StateFlow<DayOfWeek?> = settings.settings
        .map { it.weekStart }
        .catchReporting(messages, Res.string.error_load_failed, null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Норма сна из настроек (решение пользователя 2026-11-24); null — ещё читается: «Сон» ждёт, а не
     * мелькает по норме по умолчанию. Не прочиталась (сообщение показано) — по умолчанию.
     */
    val sleepGoal: StateFlow<Duration?> = settings.settings
        .map<AppSettings, Duration?> { it.sleepGoal }
        .catchReporting(messages, Res.string.error_load_failed, AppSettings.DEFAULT_SLEEP_GOAL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _edit = MutableStateFlow(savedState.restoreDraft<EditStep>(KEY_EDIT))

    /** Текущий шаг правки ленты; null — правки нет. */
    val edit: StateFlow<EditStep?> = _edit.asStateFlow()

    /** Для выбора дела в правке: все действующие и «Свобода»; null — ещё читаются. */
    val activityChoices: StateFlow<List<TrackedActivity>?> = activities.observeVisible()
        .map<List<TrackedActivity>, List<TrackedActivity>?> { list -> list + activities.freedom() }
        .catchReporting(messages, Res.string.error_load_failed, emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Для названий в окнах правки — и архивные: пропадать может и старое дело; null — ещё читаются. */
    val activityLookup: StateFlow<List<TrackedActivity>?> = activities.observeAllNormal()
        .map<List<TrackedActivity>, List<TrackedActivity>?> { list -> list + activities.freedom() }
        .catchReporting(messages, Res.string.error_load_failed, emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _section = MutableStateFlow(savedState.restoreDraft<StatsSection>(KEY_SECTION) ?: StatsSection.GENERAL)
    val section: StateFlow<StatsSection> = _section.asStateFlow()

    private val _generalView = MutableStateFlow(savedState.restoreDraft<GeneralView>(KEY_GENERAL_VIEW) ?: GeneralView.DAY)
    val generalView: StateFlow<GeneralView> = _generalView.asStateFlow()

    private val _selectedActivity = MutableStateFlow(savedState.restoreDraft<Long>(KEY_ACTIVITY))

    /** Дело, которое показывает «Активность»; null — первое в ленте иконок. */
    val selectedActivity: StateFlow<Long?> = _selectedActivity.asStateFlow()

    private val _activityView = MutableStateFlow(savedState.restoreDraft<ActivityView>(KEY_ACTIVITY_VIEW) ?: ActivityView.SUMMARY)
    val activityView: StateFlow<ActivityView> = _activityView.asStateFlow()

    /**
     * Откуда пришли нажатием на день или итог дела — «назад» возвращает туда, а не из статистики
     * (решение пользователя 2026-11-25: из «Дня», открытого с календаря, некуда было вернуться).
     * Последнее — в конце. Выбор раздела в меню начинает путь заново.
     */
    private val _returnTo = MutableStateFlow(savedState.restoreDraft<List<StatsPlace>>(KEY_RETURN_TO).orEmpty())
    val canGoBack: StateFlow<Boolean> = _returnTo.map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, _returnTo.value.isNotEmpty())

    /**
     * Активности с «Серией» и их история — для вкладки «Серии»; null — ещё читается
     * или не прочиталась (сообщение показано). Серии считает экран: у идущего дела время растёт.
     * Список строк — по активностям, а не по истории: «Серию» включили, а дела ещё не было —
     * строка с нулём (SPEC.md, «Серии»; раньше такой не было, и новичок видел «Серий пока нет.»).
     */
    val streaks: StateFlow<StreakHistory?> = combine(
        activities.observeVisible().map { list -> list.filter { it.tracksStreak } },
        stats.observeStreakSessions(),
        ::StreakHistory,
    )
        .map<StreakHistory, StreakHistory?> { it }
        .catchReporting(messages, Res.string.error_load_failed, null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Первый день истории — раньше него «Неделе» и «Месяцу» сравнивать не с чем; null — истории нет или ещё читается. */
    val firstDay: StateFlow<LocalDate?> = stats.observeFirstDay()
        .catchReporting(messages, Res.string.error_load_failed, null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Выбранный день; null — «сегодня», и он сам сменится, когда наступит новый день. */
    private val selected = MutableStateFlow(savedState.restoreDraft<Long>(KEY_DAY)?.let(::epochDay))

    /**
     * «Сегодня» — день последнего куска идущей сессии (DayAssigner и DaySplitter): забыли
     * переключить «Сон» на неделю — всё равно сегодняшняя дата. Сессий нет вовсе — показывать нечего.
     */
    val today: StateFlow<LocalDate?> = stats.observeToday()
        .catchReporting(messages, Res.string.error_load_failed, null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val day: StateFlow<DayUiState> = combine(selected, today) { sel, today -> (sel ?: today) to today }
        .flatMapLatest { (day, today) ->
            if (day == null) {
                flowOf(DayUiState(loading = false))
            } else {
                stats.observeDays(day, day).flatMapLatest { entries ->
                    val window = PomodoroInDay.window(entries)
                    val focus = observeFocus(window)
                    focus.map { DayUiState(loading = false, day = day, today = today, entries = entries, focus = it) }
                }
            }
        }
        .catchReporting(messages, Res.string.error_load_failed, DayUiState(loading = false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayUiState())

    /** Сколько дней назад показывает лента; растёт по [loadMoreFeed]. */
    private val feedWindow = MutableStateFlow(FEED_PAGE_DAYS)

    val feed: StateFlow<FeedUiState> = combine(today, feedWindow) { today, window -> today to window }
        .flatMapLatest { (today, window) ->
            if (today == null) {
                flowOf(FeedUiState(loading = false))
            } else {
                val from = today.minusDays(window - 1L)
                stats.observeDays(from, today).flatMapLatest { entries ->
                    val window = PomodoroInDay.window(entries)
                    val focus = observeFocus(window)
                    combine(focus, stats.observeFirstDay()) { segments, first ->
                        val now = clock.instant()
                        FeedUiState(
                            loading = false,
                            days = entries.groupBy { it.day }
                                .map { (day, list) -> FeedDay(day, list, PomodoroInDay.count(list, segments, now)) }
                                .sortedByDescending { it.day },
                            canLoadMore = first != null && first < from,
                        )
                    }
                }
            }
        }
        .catchReporting(messages, Res.string.error_load_failed, FeedUiState(loading = false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedUiState())

    /**
     * Фокусы помодоро окна дней. Сбой — отдельно от дел: дела показываются,
     * пропадают только строки помодоро (иначе день выглядел бы пустым).
     */
    private fun observeFocus(window: Pair<Instant, Instant?>?): Flow<List<PomodoroSegment>> =
        if (window == null) {
            flowOf(emptyList())
        } else {
            stats.observeFocus(window.first, window.second).catchReporting(messages, Res.string.error_load_failed, emptyList())
        }

    /** Сессии логических дней [from]..[to] для календаря; null — см. [orUnknown]. */
    fun observeCalendarDays(from: LocalDate, to: LocalDate): Flow<List<SessionEntry>?> = stats.observeDays(from, to).orUnknown()

    /**
     * Сессии, задевающие календарные дни [from]..[to] по времени, — для полос суток «Недели» и «Месяца».
     * Окно — с запасом в двое суток с каждой стороны: сессия могла идти в другом
     * поясе (пояса расходятся до 26 ч); лишнее DayTimeline отрежет.
     */
    fun observeTimeline(from: LocalDate, to: LocalDate): Flow<List<SessionEntry>?> {
        val zone = clock.zone
        val margin = TIMELINE_MARGIN_DAYS
        return stats.observeWindow(from.minusDays(margin).atStartOfDayIn(zone), to.plusDays(margin + 1).atStartOfDayIn(zone)).orUnknown()
    }

    /**
     * null — ещё читаются или не прочитались (сообщение показано): экран тогда
     * пуст, а не пишет «ни одного дня».
     */
    private fun Flow<List<SessionEntry>>.orUnknown(): Flow<List<SessionEntry>?> =
        map<List<SessionEntry>, List<SessionEntry>?> { it }.catchReporting(messages, Res.string.error_load_failed, null)

    /** Вся история одной активности — для её «Сводки»; null — см. [orUnknown]. */
    fun observeActivitySessions(activityId: Long): Flow<List<SessionEntry>?> = stats.observeActivity(activityId).orUnknown()

    /** Раздел выбран в меню — новый путь, прежние «назад» забываются. */
    fun selectSection(section: StatsSection) {
        setReturnTo(emptyList())
        setSection(section)
    }

    fun selectGeneralView(view: GeneralView) {
        setReturnTo(emptyList())
        setGeneralView(view)
    }

    private fun setSection(section: StatsSection) {
        _section.value = section
        savedState.saveDraft(KEY_SECTION, section)
    }

    private fun setGeneralView(view: GeneralView) {
        _generalView.value = view
        savedState.saveDraft(KEY_GENERAL_VIEW, view)
    }

    /** Вернуться туда, откуда пришли; false — некуда, «назад» уводит из статистики. */
    fun goBack(): Boolean {
        val place = _returnTo.value.lastOrNull() ?: return false
        setReturnTo(_returnTo.value.dropLast(1))
        setSection(place.section)
        setGeneralView(place.generalView)
        place.activityId?.let(::selectActivity)
        selectActivityView(place.activityView)
        return true
    }

    private fun rememberPlace() {
        val here = StatsPlace(_section.value, _generalView.value, _selectedActivity.value, _activityView.value)
        setReturnTo((_returnTo.value + here).takeLast(RETURN_DEPTH))
    }

    private fun setReturnTo(places: List<StatsPlace>) {
        _returnTo.value = places
        if (places.isEmpty()) savedState.remove<String>(KEY_RETURN_TO) else savedState.saveDraft(KEY_RETURN_TO, places)
    }

    fun selectActivity(activityId: Long) {
        _selectedActivity.value = activityId
        savedState.saveDraft(KEY_ACTIVITY, activityId)
    }

    fun selectActivityView(view: ActivityView) {
        _activityView.value = view
        savedState.saveDraft(KEY_ACTIVITY_VIEW, view)
    }

    fun previousDay() {
        select(day.value.day?.minusDays(1) ?: return)
    }

    fun nextDay() {
        val current = day.value
        select(current.day?.plusDays(1) ?: return)
    }

    /** Нажатие на день в списке дней, неделе, месяце, календаре активности или «Сне» — открыть его в «Общее → День». */
    fun openDay(day: LocalDate) {
        rememberPlace()
        select(day)
        setSection(StatsSection.GENERAL)
        setGeneralView(GeneralView.DAY)
    }

    /** Нажатие на итог активности в «Неделе» или «Месяце» — её «Сводка» (решение пользователя 2026-11-24). */
    fun openActivity(activityId: Long) {
        rememberPlace()
        selectActivity(activityId)
        selectActivityView(ActivityView.SUMMARY)
        setSection(StatsSection.ACTIVITY)
    }

    fun loadMoreFeed() {
        feedWindow.value += FEED_PAGE_DAYS
    }

    fun startEdit(sessionId: Long, action: EditAction) {
        val session = sessionOf(sessionId) ?: return gone()
        val zone = session.zone.id
        setEdit(
            when (action) {
                EditAction.CHANGE_ACTIVITY -> EditStep.ChooseActivity(sessionId, forInsert = false)
                EditAction.INSERT -> EditStep.ChooseActivity(sessionId, forInsert = true)
                EditAction.MOVE_START -> EditStep.PickTime(sessionId, TimeTarget.START, session.start.toEpochMilliseconds(), zone)
                EditAction.MOVE_END -> {
                    // Меню не предлагает конец идущего дела, но оно могло снова пойти, пока меню было открыто
                    val end = session.end ?: return reject(TimelineEditException.Reason.RUNNING)
                    EditStep.PickTime(sessionId, TimeTarget.END, end.toEpochMilliseconds(), zone)
                }
            },
        )
    }

    fun onActivityChosen(activityId: Long) {
        val step = _edit.value as? EditStep.ChooseActivity ?: return
        if (!step.forInsert) {
            submit(EditDraft(EditAction.CHANGE_ACTIVITY, step.sessionId, activityId = activityId))
            return
        }
        // Вставка — внутри куска этого дня: у дела на неделю «10:00» иначе нашлось бы рядом с его началом
        val entry = entryOf(step.sessionId) ?: return gone()
        setEdit(EditStep.PickTime(step.sessionId, TimeTarget.INSERT_FROM, entry.from.toEpochMilliseconds(), entry.session.zone.id, activityId))
    }

    /**
     * Время на часах → момент. Минуту не меняли — прежняя граница с секундами
     * (иначе «ОК» молча срезал бы секунды). Вставка — внутри куска дела в этом дне
     * (долгое дело делится по дням, DaySplitter); границы — ближайший к прежней
     * момент (через полночь — вчера или завтра).
     */
    fun onTimePicked(time: LocalTime) {
        val step = _edit.value as? EditStep.PickTime ?: return
        val zone = zoneOf(step.zoneId)
        val initial = Instant.fromEpochMilliseconds(step.initialMs)
        val within = if (step.target == TimeTarget.INSERT_FROM || step.target == TimeTarget.INSERT_TO) {
            val entry = entryOf(step.sessionId) ?: return gone()
            entry.from..(entry.to ?: clock.instant())
        } else {
            null
        }
        val picked = if (time == initial.toTime(zone).let { LocalTime(it.hour, it.minute) }) {
            step.initialMs
        } else {
            StartTimeRules.nearest(time, initial, zone, within).toEpochMilliseconds()
        }
        when (step.target) {
            TimeTarget.START -> submit(EditDraft(EditAction.MOVE_START, step.sessionId, fromMs = picked))
            TimeTarget.END -> submit(EditDraft(EditAction.MOVE_END, step.sessionId, toMs = picked))
            TimeTarget.INSERT_FROM -> {
                val end = checkNotNull(within).endInclusive.toEpochMilliseconds()
                setEdit(EditStep.PickTime(step.sessionId, TimeTarget.INSERT_TO, end, step.zoneId, step.activityId, fromMs = picked))
            }
            TimeTarget.INSERT_TO -> submit(
                EditDraft(EditAction.INSERT, step.sessionId, activityId = step.activityId, fromMs = step.fromMs, toMs = picked),
            )
        }
    }

    /** «Изменить» в предупреждении: записать, только если пропадёт ровно то, что было показано. */
    fun confirmEdit() {
        val step = _edit.value as? EditStep.Confirm ?: return
        submit(step.edit, confirmed = step.removed.map { it.sessionId }.toSet())
    }

    /** Окно правки увидело, что дела (или выбранной активности) больше нет. */
    fun onEditTargetMissing() = gone()

    fun dismissEdit() = setEdit(null)

    /** Кусок дела в открытом дне: долгое дело разрезано по дням, в одном дне у него ровно один кусок. */
    private fun entryOf(id: Long) = day.value.entries.firstOrNull { it.session.id == id }

    private fun sessionOf(id: Long) = entryOf(id)?.session

    private fun gone() = reject(TimelineEditException.Reason.GONE)

    /**
     * Правку нельзя сделать — окно закрыть и сказать почему. «Вне дела» —
     * с границами дела, на языке приложения: иначе непонятно, где можно.
     */
    private fun reject(reason: TimelineEditException.Reason, sessionId: Long? = null) {
        dismissEdit()
        val entry = sessionId?.let(::entryOf)
        if (reason == TimelineEditException.Reason.OUTSIDE_SESSION && entry != null) {
            val locale = locale
            val zone = entry.session.zone
            viewModelScope.launch {
                messages.inform(
                    reason.message(),
                    DateFormatter.timeOfDay(entry.from, zone, locale),
                    entry.to?.let { DateFormatter.timeOfDay(it, zone, locale) } ?: getString(Res.string.stats_now),
                )
            }
        } else {
            messages.inform(reason.message())
        }
    }

    /**
     * Единственный путь записи правки: TrackingService.apply сам решает в одной
     * транзакции — записать, «ничего не меняется» или сначала показать, что пропадёт.
     */
    private fun submit(draft: EditDraft, confirmed: Set<Long> = emptySet()) = launchReporting(messages, Res.string.error_save_failed) {
        try {
            when (val outcome = tracking.apply(draft.toEdit(), confirmed)) {
                EditOutcome.Applied, EditOutcome.Unchanged -> dismissEdit()
                is EditOutcome.NeedsConfirm -> setEdit(
                    EditStep.Confirm(
                        draft.sessionId,
                        draft,
                        outcome.removed.map { (session, activity) ->
                            RemovedRow(
                                sessionId = session.id,
                                activityId = activity.id,
                                startMs = session.start.toEpochMilliseconds(),
                                endMs = checkNotNull(session.end) { "running session ${session.id} reported as removed" }.toEpochMilliseconds(),
                                zoneId = session.zone.id,
                            )
                        },
                    ),
                )
            }
        } catch (e: TimelineEditException) {
            reject(e.reason, draft.sessionId)
        }
    }

    private fun setEdit(step: EditStep?) {
        _edit.value = step
        if (step == null) savedState.remove<String>(KEY_EDIT) else savedState.saveDraft(KEY_EDIT, step)
    }

    /** Дошли до сегодня — снова «следовать за сегодня», чтобы новый день открылся сам. */
    private fun select(day: LocalDate) {
        val today = today.value
        val follow = today != null && day >= today
        selected.value = if (follow) null else day
        if (follow) savedState.remove<String>(KEY_DAY) else savedState.saveDraft(KEY_DAY, day.toEpochDay())
    }

    companion object {
        const val DAYS_IN_WEEK = 7
        private const val TIMELINE_MARGIN_DAYS = 2L
        private const val FEED_PAGE_DAYS = 60
        private const val KEY_DAY = "stats_day"
        private const val KEY_EDIT = "stats_edit"

        // Ключи меню — новые (2026-11-24): под прежними лежали вкладки старого меню
        private const val KEY_SECTION = "stats_section"
        private const val KEY_GENERAL_VIEW = "stats_general_view"
        private const val KEY_ACTIVITY = "stats_activity"
        private const val KEY_ACTIVITY_VIEW = "stats_activity_view"
        private const val KEY_RETURN_TO = "stats_return_to"

        /** Сколько шагов «назад» помнить; старшие забываются (неделя → сводка дела → день — это два). */
        private const val RETURN_DEPTH = 10
    }
}

/** Почему правку нельзя сделать — словами для человека. */
private fun TimelineEditException.Reason.message(): StringResource = when (this) {
    TimelineEditException.Reason.IN_FUTURE -> Res.string.edit_rejected_future
    TimelineEditException.Reason.EMPTY -> Res.string.edit_rejected_empty
    TimelineEditException.Reason.NO_PREVIOUS -> Res.string.edit_rejected_no_previous
    TimelineEditException.Reason.OUTSIDE_SESSION -> Res.string.edit_rejected_outside
    TimelineEditException.Reason.RUNNING -> Res.string.edit_rejected_running
    TimelineEditException.Reason.GONE -> Res.string.edit_rejected_gone
}

/** Язык экрана → ViewModel: сообщение о правке ленты пишет время на языке приложения. */
@Composable
internal fun TrackLocale(viewModel: StatsViewModel) {
    val locale = currentLocale()
    SideEffect { viewModel.locale = locale }
}
