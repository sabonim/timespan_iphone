package com.sabonim.timespan.feature.tracker

import kotlinx.datetime.toLocalDateTime
import com.sabonim.timespan.core.time.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.resources.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.vectorResource
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.sabonim.timespan.core.ui.appViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.LocalClock
import com.sabonim.timespan.core.ui.components.Tomato
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.ActivityPill
import com.sabonim.timespan.core.ui.components.ConsoleCard
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.LinkLabel
import com.sabonim.timespan.core.ui.components.ConsoleKey
import com.sabonim.timespan.core.ui.components.ConsoleMenu
import com.sabonim.timespan.core.ui.components.ConsoleMenuDivider
import com.sabonim.timespan.core.ui.components.ConsoleMenuHeader
import com.sabonim.timespan.core.ui.components.ConsoleMenuItem
import com.sabonim.timespan.core.ui.components.RaisedDisc
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.components.ConsoleTopBar
import com.sabonim.timespan.core.ui.components.QuietButton
import com.sabonim.timespan.core.ui.components.RoundKey
import com.sabonim.timespan.core.ui.components.WithKeyHint
import com.sabonim.timespan.core.ui.components.TimerView
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.isWideWindow
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.DndOption
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.feature.activities.ActivityRemovalViewModel
import com.sabonim.timespan.feature.activities.RemoveActivityDialog
import com.sabonim.timespan.feature.notifications.rememberNotificationEnabler
import com.sabonim.timespan.feature.pomodoro.PomodoroChip
import kotlin.time.Duration
import kotlinx.datetime.LocalTime
import com.sabonim.timespan.core.ui.components.consoleScroll

@Composable
fun TrackerRoute(
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenPomodoro: () -> Unit,
    onEditActivity: (Long) -> Unit,
    viewModel: TrackerViewModel = appViewModel { c -> TrackerViewModel(c.activities, c.sessions, c.stats, c.settings, c.notificationState, c.notificationAccess, c.tracking, c.pomodoro, c.praise, c.messages, c.clock) },
    removal: ActivityRemovalViewModel = appViewModel { c -> ActivityRemovalViewModel(c.activities, c.messages) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val removalRequest by removal.request.collectAsStateWithLifecycle()
    removalRequest?.let { RemoveActivityDialog(it, onConfirm = removal::confirm, onDismiss = removal::cancel) }
    TrackerScreen(
        state = state,
        onActivityClick = viewModel::onActivityClick,
        onBackdate = viewModel::onBackdate,
        onStartAt = viewModel::onStartAt,
        onEditActivity = onEditActivity,
        onRemoveActivity = removal::ask,
        onFreedom = viewModel::onFreedom,
        onOpenSettings = onOpenSettings,
        onOpenStats = onOpenStats,
        onOpenPomodoro = onOpenPomodoro,
        onDoNotDisturb = viewModel::onDoNotDisturb,
        onDoNotDisturbOff = viewModel::onDoNotDisturbOff,
        onKeepQuietAnswer = viewModel::onKeepQuietAnswer,
        onPomodoroAnswer = viewModel::onPomodoroAnswer,
        onPomodoroDue = viewModel::onPomodoroDue,
        onEnableNotifications = rememberNotificationEnabler(),
        onDismissNotificationsBanner = viewModel::dismissNotificationsBanner,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerScreen(
    state: TrackerUiState,
    onActivityClick: (Long) -> Unit,
    onBackdate: (Long, Long) -> Unit,
    onStartAt: (Long, LocalTime) -> Unit,
    onEditActivity: (Long) -> Unit,
    onRemoveActivity: (Long) -> Unit,
    onFreedom: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenPomodoro: () -> Unit,
    onDoNotDisturb: (DndOption) -> Unit,
    onDoNotDisturbOff: () -> Unit,
    onKeepQuietAnswer: (keep: Boolean) -> Unit,
    onPomodoroAnswer: (interrupt: Boolean) -> Unit,
    onPomodoroDue: () -> Unit,
    onEnableNotifications: () -> Unit,
    onDismissNotificationsBanner: () -> Unit,
) {
    // Для какой активности открыто «Выбрать время…»; переживает поворот и выгрузку процесса
    var pickingStartFor by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        topBar = {
            ConsoleTopBar(title = null, onBack = null) {
                // 🍅 — первым слева в строке значков (решение пользователя);
                // помодоро идёт — вместо 🍅 плашка с отсчётом
                val running = (state.pomodoro as? PomodoroState.Active)?.segment
                if (running != null) {
                    PomodoroChip(running, onClick = onOpenPomodoro, onDue = onPomodoroDue)
                } else {
                    val pomodoroLabel = stringResource(Res.string.pomodoro_settings_title)
                    // Долгое нажатие — название клавиши (решение пользователя 2026-11-24; подписей нет)
                    WithKeyHint(pomodoroLabel) { hint ->
                        ConsoleKey(onOpenPomodoro, Modifier.size(Dimens.roundKey), onLongClick = hint) {
                            Tomato(Dimens.tomatoKey, Modifier.semantics { contentDescription = pomodoroLabel })
                        }
                    }
                }
                if (state.remindersOn && state.current != null) {
                    DoNotDisturbButton(state, onDoNotDisturb, onDoNotDisturbOff)
                }
                val statsLabel = stringResource(Res.string.stats_title)
                WithKeyHint(statsLabel) { hint -> RoundKey(vectorResource(Res.drawable.ic_top_stats), statsLabel, onOpenStats, onLongClick = hint) }
                val settingsLabel = stringResource(Res.string.settings_title)
                WithKeyHint(settingsLabel) { hint -> RoundKey(vectorResource(Res.drawable.ic_top_settings), settingsLabel, onOpenSettings, onLongClick = hint) }
            }
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        pickingStartFor?.let { id ->
            val activity = state.activities.firstOrNull { it.id == id }
            if (activity == null) {
                // Активность убрали, пока окно было открыто, — окно больше не нужно
                pickingStartFor = null
            } else {
                StartTimeDialog(
                    activity = activity,
                    currentStart = state.current?.session?.start,
                    onMinutes = { minutes ->
                        pickingStartFor = null
                        onBackdate(id, minutes)
                    },
                    onTime = { time ->
                        pickingStartFor = null
                        onStartAt(id, time)
                    },
                    onDismiss = { pickingStartFor = null },
                )
            }
        }
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(horizontal = Dimens.screenPadding)
        val grid: @Composable (Modifier) -> Unit = { modifier ->
            ActivityGrid(
                activities = state.activities,
                currentId = state.current?.activity?.id,
                onClick = onActivityClick,
                onBackdate = onBackdate,
                onPickStart = { pickingStartFor = it },
                onEdit = onEditActivity,
                onRemove = onRemoveActivity,
                modifier = modifier,
            )
        }
        // Иконка и название «Свободы» — свои, если человек их сменил (решение пользователя 2026-11-25)
        val freedomButton: @Composable () -> Unit = {
            state.freedom?.let { freedom ->
                QuietButton(
                    text = stringResource(Res.string.freedom_button, activityName(freedom)),
                    onClick = onFreedom,
                    enabled = state.current != null && state.current.activity.isFreedom.not(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.gap),
                    icon = { ActivityIconView(freedom, Dimens.freedomButtonIcon) },
                )
            }
        }
        val banner: @Composable () -> Unit = {
            if (state.showNotificationsBanner) {
                NotificationsBanner(onEnableNotifications, onDismissNotificationsBanner)
                Spacer(Modifier.height(Dimens.gap))
            }
        }
        if (isWideWindow()) {
            // Боком: таймер слева, иконки справа — каждая часть со своей прокруткой
            Row(content, horizontalArrangement = Arrangement.spacedBy(Dimens.gapLarge)) {
                Column(
                    Modifier
                        .weight(2f)
                        .consoleScroll(rememberScrollState()),
                ) {
                    banner()
                    CurrentCard(state.current, state.timerStyle)
                    freedomButton()
                }
                grid(Modifier.weight(3f))
            }
        } else {
            Column(content) {
                banner()
                CurrentCard(state.current, state.timerStyle)
                Spacer(Modifier.height(Dimens.cardGap))
                grid(Modifier.weight(1f))
                freedomButton()
            }
        }
    }
    // Сначала про помодоро, потом про тишину: два окна разом не показываем
    val pomodoroQuestion = state.pomodoroQuestion
    if (pomodoroQuestion != null) {
        ConsoleDialog(
            title = stringResource(Res.string.pomodoro_switch_title),
            text = stringResource(if (pomodoroQuestion.toSleep) Res.string.pomodoro_switch_sleep_text else Res.string.pomodoro_switch_text),
            confirm = stringResource(Res.string.pomodoro_switch_continue),
            onConfirm = { onPomodoroAnswer(false) },
            dismiss = stringResource(Res.string.pomodoro_switch_interrupt),
            onDismiss = { onPomodoroAnswer(true) },
            // Закрыть мимо кнопок — ничего не менять: помодоро продолжается
            onDismissRequest = { onPomodoroAnswer(false) },
            icon = { Tomato(Dimens.tomatoDialog) },
        )
    } else state.keepQuietQuestion?.let { until ->
        ConsoleDialog(
            title = stringResource(Res.string.dnd_keep_title),
            text = stringResource(Res.string.dnd_keep_text, DateFormatter.timeOfDay(until, LocalClock.current.zone, currentLocale())),
            confirm = stringResource(Res.string.dnd_keep_yes),
            onConfirm = { onKeepQuietAnswer(true) },
            dismiss = stringResource(Res.string.dnd_keep_no),
            onDismiss = { onKeepQuietAnswer(false) },
            // Закрыть мимо кнопок — ничего не менять: тишина остаётся
            onDismissRequest = { onKeepQuietAnswer(true) },
        )
    }
}

/** Значок «не беспокоить» в шапке и меню сроков (SPEC.md, «Напоминания и уведомления»). */
@Composable
private fun DoNotDisturbButton(
    state: TrackerUiState,
    onDoNotDisturb: (DndOption) -> Unit,
    onDoNotDisturbOff: () -> Unit,
) {
    val now by rememberNow()
    val zone = LocalClock.current.zone
    val locale = currentLocale()
    val quiet = state.doNotDisturb?.takeIf { it.isActive(state.current?.session?.id, now) }
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        val label = stringResource(Res.string.dnd_title)
        // Вслух — с состоянием: зрячий видит его по значку, незрячий слышал бы одно название
        val spoken = when (quiet) {
            is DoNotDisturb.Until -> stringResource(Res.string.dnd_spoken_until, DateFormatter.timeOfDay(quiet.end, zone, locale))
            is DoNotDisturb.UntilSwitch -> stringResource(Res.string.dnd_spoken_until_switch)
            null -> stringResource(Res.string.dnd_spoken_off)
        }
        WithKeyHint(label) { hint ->
            RoundKey(
                vectorResource(if (quiet != null) Res.drawable.ic_top_bell_off else Res.drawable.ic_top_bell),
                spoken,
                onClick = { menuOpen = true },
                // Тишина идёт или меню открыто — клавиша вдавлена, значок янтарный (макет)
                selected = quiet != null || menuOpen,
                tint = if (quiet != null || menuOpen) ConsoleTheme.colors.amberText else ConsoleTheme.colors.text400,
                onLongClick = hint,
            )
        }
        ConsoleMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            // Заголовок: без него «На 1 час» непонятно о чём (замечание пользователя)
            ConsoleMenuHeader(stringResource(Res.string.dnd_menu_header), vectorResource(Res.drawable.ic_top_bell))
            if (quiet != null) {
                // Действующая тишина — вдавленным пунктом, как выбранное в макете
                ConsoleMenuItem(
                    text = when (quiet) {
                        is DoNotDisturb.Until ->
                            stringResource(Res.string.dnd_until_time_menu, DateFormatter.timeOfDay(quiet.end, zone, locale))
                        is DoNotDisturb.UntilSwitch -> stringResource(Res.string.dnd_until_switch)
                    },
                    onClick = { menuOpen = false },
                    selected = true,
                )
                ConsoleMenuItem(
                    text = stringResource(Res.string.dnd_off),
                    onClick = {
                        menuOpen = false
                        onDoNotDisturbOff()
                    },
                )
            } else {
                DndOption.entries.forEach { option ->
                    ConsoleMenuItem(
                        text = when (option) {
                            DndOption.HOUR_1 -> stringResource(Res.string.dnd_hour_1)
                            DndOption.HOUR_2 -> stringResource(Res.string.dnd_hour_2)
                            DndOption.HOUR_3 -> stringResource(Res.string.dnd_hour_3)
                            DndOption.UNTIL_SWITCH -> stringResource(Res.string.dnd_until_switch)
                            DndOption.UNTIL_MORNING -> stringResource(Res.string.dnd_until_morning)
                        },
                        trailing = if (option == DndOption.UNTIL_MORNING) {
                            stringResource(Res.string.dnd_menu_time, DateFormatter.timeOfDay(state.wakeTime, locale))
                        } else null,
                        onClick = {
                            menuOpen = false
                            onDoNotDisturb(option)
                        },
                    )
                }
            }
        }
    }
}

/** Плашка «уведомления выключены» — пока их не включат или не закроют плашку (решение пользователя). */
@Composable
private fun NotificationsBanner(onEnable: () -> Unit, onDismiss: () -> Unit) {
    ConsoleCard(contentPadding = PaddingValues(start = Dimens.cardPad)) {
        Row(
            Modifier.padding(top = Dimens.gap, bottom = Dimens.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.notifications_banner_text),
                style = MaterialTheme.typography.bodyMedium,
                color = ConsoleTheme.colors.text300,
                modifier = Modifier.weight(1f),
            )
            LinkLabel(stringResource(Res.string.notifications_banner_enable), onEnable, arrow = false, modifier = Modifier.padding(horizontal = Dimens.gap))
            RoundKey(AppIcons.Close, stringResource(Res.string.action_close), onDismiss, size = Dimens.roundKeySmall)
            Spacer(Modifier.width(Dimens.gap))
        }
    }
}

@Composable
private fun CurrentCard(current: CurrentSession?, timerStyle: TimerStyle) {
    // Без подложки и обводки: часы лежат прямо на фоне (решение пользователя);
    // над часами у всех видов — иконка, название и «с 13:29» одной строкой (макет)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = Dimens.gapSmall),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (current == null) {
            // Вместо пальца 👆 — те же часы на нуле, бледные, на том же месте, где пойдёт
            // время (решение пользователя, 21.12.2026)
            Text(stringResource(Res.string.tracker_empty_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(Res.string.tracker_empty_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Dimens.cardGap))
            TimerView(null, timerStyle, Modifier.alpha(IDLE_CLOCK_ALPHA))
            return@Column
        }
        NowHeading(current)
        Spacer(Modifier.height(Dimens.cardGap))
        TimerView(current.session.start, timerStyle)
    }
}

/** Строка идущего дела (макет, «ИСС»): иконка на выпуклом кружке, название, «С 13:29». */
@Composable
private fun NowHeading(current: CurrentSession) {
    // Началось не сегодня — с датой: «с 06:05 18 ноя» (решение пользователя 2026-11-24)
    val now by rememberNow()
    val zone = current.session.zone
    val today by remember(zone) { derivedStateOf { now.toLocalDateTime(zone).date } }
    val since = DateFormatter.since(current.session.start, zone, today, currentLocale())
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.nowHeadingGap)) {
        // Иконка пака — сама на кружке, без цвета дела (решение пользователя 2026-11-17)
        RaisedDisc { ActivityIconView(current.activity, Dimens.iconRow, tinted = current.activity.icon !is ActivityIcon.Pack) }
        Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(Dimens.nowHeadingGap)) {
            Text(
                activityName(current.activity),
                style = MaterialTheme.typography.headlineSmall,
                color = ConsoleTheme.colors.text100,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .alignByBaseline(),
            )
            TagLabel(stringResource(Res.string.tracker_since, since), since, Modifier.alignByBaseline())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityGrid(
    activities: List<TrackedActivity>,
    currentId: Long?,
    onClick: (Long) -> Unit,
    onBackdate: (Long, Long) -> Unit,
    onPickStart: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    modifier: Modifier,
) {
    // Таблетки по макету (решение пользователя): сколько влезет в строку, дальше — перенос
    FlowRow(
        verticalArrangement = Arrangement.spacedBy(Dimens.pillGap),
        horizontalArrangement = Arrangement.spacedBy(Dimens.pillGap),
        modifier = modifier
            .consoleScroll(rememberScrollState())
            .padding(bottom = Dimens.gap),
    ) {
        activities.forEach { activity ->
            key(activity.id) {
                ActivityTile(
                    activity = activity,
                    isCurrent = activity.id == currentId,
                    onClick = { onClick(activity.id) },
                    onBackdate = { minutes -> onBackdate(activity.id, minutes) },
                    onPickStart = { onPickStart(activity.id) },
                    onEdit = { onEdit(activity.id) },
                    onRemove = { onRemove(activity.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActivityTile(
    activity: TrackedActivity,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onBackdate: (Long) -> Unit,
    onPickStart: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        ActivityPill(
            activity = activity,
            selected = isCurrent,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            },
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                menuOpen = true
            },
        )
        ConsoleMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            // У текущей активности «начал раньше» бессмысленно: она уже идёт
            if (!isCurrent) {
                val resources = durationTexts()
                TrackerViewModel.BACKDATE_MINUTES.forEach { minutes ->
                    ConsoleMenuItem(
                        text = stringResource(Res.string.tracker_started_ago, DurationFormatter.words(resources, (minutes).minutes)),
                        onClick = {
                            menuOpen = false
                            onBackdate(minutes)
                        },
                    )
                }
                ConsoleMenuItem(
                    text = stringResource(Res.string.tracker_pick_start),
                    onClick = {
                        menuOpen = false
                        onPickStart()
                    },
                )
                ConsoleMenuDivider()
            }
            ConsoleMenuItem(
                text = stringResource(Res.string.action_edit),
                onClick = {
                    menuOpen = false
                    onEdit()
                },
            )
            ConsoleMenuItem(
                text = stringResource(Res.string.action_delete),
                onClick = {
                    menuOpen = false
                    onRemove()
                },
            )
        }
    }
}

/** Часы на пустом экране — бледные: видно, где пойдёт время, но не спорят с текстом. */
private const val IDLE_CLOCK_ALPHA = 0.3f
