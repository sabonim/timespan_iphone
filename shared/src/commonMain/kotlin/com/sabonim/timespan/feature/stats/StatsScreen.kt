package com.sabonim.timespan.feature.stats

import com.sabonim.timespan.core.ui.components.towardEnd
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.lifecycle.createSavedStateHandle
import org.jetbrains.compose.resources.stringResource
import com.sabonim.timespan.core.ui.appViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.ui.components.CollapsingHeader
import com.sabonim.timespan.core.ui.components.ConsoleTopBar
import com.sabonim.timespan.domain.stats.ActivityCalendar
import com.sabonim.timespan.core.ui.components.SegmentedTabs
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DayOfWeek
import kotlin.time.Duration
import kotlinx.datetime.LocalDate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures

// BackHandler Compose Multiplatform помечен экспериментальным (ExperimentalComposeUiApi)
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StatsRoute(
    onBack: () -> Unit,
    viewModel: StatsViewModel = appViewModel { c ->
        StatsViewModel(createSavedStateHandle(), c.stats, c.activities, c.tracking, c.messages, c.settings, c.clock)
    },
) {
    TrackLocale(viewModel)
    val section by viewModel.section.collectAsStateWithLifecycle()
    val generalView by viewModel.generalView.collectAsStateWithLifecycle()
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val sleepGoal by viewModel.sleepGoal.collectAsStateWithLifecycle()
    val day by viewModel.day.collectAsStateWithLifecycle()
    val feed by viewModel.feed.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val edit by viewModel.edit.collectAsStateWithLifecycle()
    val choices by viewModel.activityChoices.collectAsStateWithLifecycle()
    val lookup by viewModel.activityLookup.collectAsStateWithLifecycle()
    val selectedActivity by viewModel.selectedActivity.collectAsStateWithLifecycle()
    val activityView by viewModel.activityView.collectAsStateWithLifecycle()
    val streaks by viewModel.streaks.collectAsStateWithLifecycle()
    val firstDay by viewModel.firstDay.collectAsStateWithLifecycle()
    val canGoBack by viewModel.canGoBack.collectAsStateWithLifecycle()
    // Пришли нажатием на день или дело — «назад» возвращает туда, откуда пришли (решение пользователя 2026-11-25)
    BackHandler(enabled = canGoBack) { viewModel.goBack() }
    edit?.let { step ->
        EditDialogs(
            step = step,
            dayLoaded = !day.loading,
            entries = day.entries,
            choices = choices,
            lookup = lookup,
            onActivityChosen = viewModel::onActivityChosen,
            onTimePicked = viewModel::onTimePicked,
            onConfirm = viewModel::confirmEdit,
            onDismiss = viewModel::dismissEdit,
            onMissing = viewModel::onEditTargetMissing,
        )
    }
    StatsScreen(
        menu = StatsMenu(section, generalView),
        day = day,
        feed = feed,
        today = today,
        weekStart = weekStart,
        sleepGoal = sleepGoal,
        activity = ActivityState(lookup, selectedActivity, activityView),
        historyFirst = firstDay,
        streaks = streaks,
        daysFlow = viewModel::observeCalendarDays,
        timelineFlow = viewModel::observeTimeline,
        activityFlow = viewModel::observeActivitySessions,
        onSelectSection = viewModel::selectSection,
        onSelectGeneralView = viewModel::selectGeneralView,
        onSelectActivity = viewModel::selectActivity,
        onSelectActivityView = viewModel::selectActivityView,
        onBack = { if (!viewModel.goBack()) onBack() },
        onPreviousDay = viewModel::previousDay,
        onNextDay = viewModel::nextDay,
        onOpenDay = viewModel::openDay,
        onOpenActivity = viewModel::openActivity,
        onLoadMoreFeed = viewModel::loadMoreFeed,
        onEdit = viewModel::startEdit,
    )
}

/** Что выбрано в меню: раздел верхнего ряда и вид «Общего» (вид «Активности» — в [ActivityState]). */
data class StatsMenu(val section: StatsSection, val generalView: GeneralView)

/** Что выбрано в «Активности»: все дела ленты иконок, выбранное и вид. */
data class ActivityState(val activities: List<TrackedActivity>?, val selectedId: Long?, val view: ActivityView)

/**
 * Статистика (SPEC.md, «Статистика»). Меню — два ряда: сверху «Общее · Активность · Серии · Сон»,
 * под «Общим» — «День · Неделя · Месяц · Все дни»; у «Активности» второй ряд — под лентой дел ([ActivityTab]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    menu: StatsMenu,
    day: DayUiState,
    feed: FeedUiState,
    today: LocalDate?,
    weekStart: DayOfWeek?,
    /** Норма сна из настроек — для «Сна»; null — ещё читается. */
    sleepGoal: Duration?,
    activity: ActivityState,
    historyFirst: LocalDate?,
    streaks: StreakHistory?,
    daysFlow: (LocalDate, LocalDate) -> Flow<List<SessionEntry>?>,
    timelineFlow: TimelineFlow,
    activityFlow: (Long) -> Flow<List<SessionEntry>?>,
    onSelectSection: (StatsSection) -> Unit,
    onSelectGeneralView: (GeneralView) -> Unit,
    onSelectActivity: (Long) -> Unit,
    onSelectActivityView: (ActivityView) -> Unit,
    onBack: () -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    /** Нажатие на итог активности в «Неделе» и «Месяце» — открыть её «Сводку». */
    onOpenActivity: (Long) -> Unit,
    onLoadMoreFeed: () -> Unit,
    onEdit: (Long, EditAction) -> Unit,
) {
    Scaffold(
        topBar = {
            ConsoleTopBar(stringResource(Res.string.stats_title), onBack)
        },
    ) { padding ->
        // Меню уезжает при прокрутке вниз и возвращается при прокрутке вверх (решение пользователя 2026-11-24)
        val picked = activity.activities?.let { list -> ActivityCalendar.pick(list) { it.id == activity.selectedId } }
        CollapsingHeader(
            resetKey = Triple(menu.section, menu.generalView, activity.view),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            header = {
                SegmentedTabs(
                    labels = StatsSection.entries.map { option ->
                        stringResource(
                            when (option) {
                                StatsSection.GENERAL -> Res.string.stats_section_general
                                StatsSection.ACTIVITY -> Res.string.stats_section_activity
                                StatsSection.STREAKS -> Res.string.streaks_title
                                StatsSection.SLEEP -> Res.string.stats_section_sleep
                            },
                        )
                    },
                    selected = menu.section.ordinal,
                    onSelect = { onSelectSection(StatsSection.entries[it]) },
                    modifier = Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
                )
                when (menu.section) {
                    StatsSection.GENERAL -> SegmentedTabs(
                        labels = GeneralView.entries.map { option ->
                            stringResource(
                                when (option) {
                                    GeneralView.DAY -> Res.string.stats_view_day
                                    GeneralView.WEEK -> Res.string.stats_view_week
                                    GeneralView.MONTH -> Res.string.stats_view_month
                                    GeneralView.ALL_DAYS -> Res.string.stats_view_all_days
                                },
                            )
                        },
                        selected = menu.generalView.ordinal,
                        onSelect = { onSelectGeneralView(GeneralView.entries[it]) },
                        modifier = Modifier.padding(start = Dimens.screenPadding, end = Dimens.screenPadding, bottom = Dimens.gap),
                    )
                    StatsSection.ACTIVITY -> if (!day.loading && today != null && picked != null) {
                        ActivityMenu(checkNotNull(activity.activities), picked.id, activity.view, onSelectActivity, onSelectActivityView)
                    }
                    StatsSection.STREAKS, StatsSection.SLEEP -> Unit
                }
            },
        ) {
            // Каждый раздел помнит свою страницу и прокрутку: «назад» после перехода к дню
            // возвращает в тот же месяц и на то же место, а не к сегодняшнему
            val places = rememberSaveableStateHolder()
            val placeKey = when (menu.section) {
                StatsSection.GENERAL -> "general-${menu.generalView}"
                StatsSection.ACTIVITY -> "activity-${activity.view}"
                StatsSection.STREAKS -> "streaks"
                StatsSection.SLEEP -> "sleep"
            }
            places.SaveableStateProvider(placeKey) {
                Column(Modifier.fillMaxSize()) {
                    when (menu.section) {
                        StatsSection.GENERAL -> when (menu.generalView) {
                            GeneralView.DAY -> DayTab(day, onPreviousDay, onNextDay, onEdit)
                            GeneralView.WEEK -> WithToday(day.loading, today) { today ->
                                WeekPages(today, weekStart, historyFirst, timelineFlow, daysFlow, onOpenDay, onOpenActivity)
                            }
                            GeneralView.MONTH -> WithToday(day.loading, today) { today ->
                                MonthPages(today, historyFirst, timelineFlow, daysFlow, onOpenDay, onOpenActivity)
                            }
                            GeneralView.ALL_DAYS -> FeedTab(feed, today, onOpenDay, onLoadMoreFeed)
                        }
                        StatsSection.ACTIVITY -> WithToday(day.loading, today) { today ->
                            when {
                                // Дела ещё читаются — пусто, а не «ничего не записано»
                                activity.activities == null -> Unit
                                picked == null -> EmptyText(stringResource(Res.string.stats_no_data))
                                else -> ActivityPage(
                                    today = today,
                                    weekStart = weekStart,
                                    activity = picked,
                                    view = activity.view,
                                    daysFlow = daysFlow,
                                    activityFlow = activityFlow,
                                    onOpenDay = onOpenDay,
                                )
                            }
                        }
                        StatsSection.STREAKS -> WithToday(day.loading, today) { today -> StreaksTab(streaks, today) }
                        StatsSection.SLEEP -> WithToday(day.loading, today) { today ->
                            if (sleepGoal != null) SleepTab(today, sleepGoal, daysFlow, onOpenDay)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Раздел, которому нужно «сегодня»: пока читается — пусто (а не «ничего не
 * записано»: история есть, просто ещё не прочитана); сессий нет вовсе — подсказка.
 * «Сегодня» читается вместе с «Днём» — его [loading] и есть загрузка.
 */
@Composable
private fun WithToday(loading: Boolean, today: LocalDate?, content: @Composable (LocalDate) -> Unit) {
    when {
        loading -> Unit
        today == null -> EmptyText(stringResource(Res.string.stats_no_data))
        else -> content(today)
    }
}

/** internal — для теста взмаха (StatsDaySwipeTest). */
@Composable
internal fun DayTab(
    day: DayUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onEdit: (Long, EditAction) -> Unit,
) {
    if (day.loading) return
    val date = day.day
    if (date == null) {
        EmptyText(stringResource(Res.string.stats_no_data))
        return
    }
    // Дни листаются и взмахом по странице, не только стрелками (решение пользователя 2026-11-18)
    val previous by rememberUpdatedState(onPreviousDay)
    val next by rememberUpdatedState(onNextDay)
    val canGoForward by rememberUpdatedState(day.canGoForward)
    val threshold = with(LocalDensity.current) { Dimens.swipeDistance.toPx() }
    val direction = LocalLayoutDirection.current
    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(threshold, direction) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = {
                        // Палец к концу строки (вправо; при письме справа налево — влево) — к прошлому
                        // дню, как листают страницы и как стоят стрелки шапки
                        when {
                            dragged > threshold -> previous()
                            dragged < -threshold && canGoForward -> next()
                        }
                    },
                ) { change, dx ->
                    dragged += direction.towardEnd(dx)
                    change.consume()
                }
            },
    ) {
        DayHeader(date, day.today, day.canGoForward, onPreviousDay, onNextDay)
        DayContent(date, day.entries, day.focus, onEdit)
    }
}
