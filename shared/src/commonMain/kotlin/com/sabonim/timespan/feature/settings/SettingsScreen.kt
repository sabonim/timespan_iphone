package com.sabonim.timespan.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.sabonim.timespan.platform.system.FeedbackEmail
import com.sabonim.timespan.platform.system.openEmail
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.Log
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.time.WeekRules
import com.sabonim.timespan.core.ui.LocalAppContainer
import com.sabonim.timespan.core.ui.appViewModel
import com.sabonim.timespan.core.ui.components.CardDivider
import com.sabonim.timespan.core.ui.components.ChoiceChip
import com.sabonim.timespan.core.ui.components.ClockPicker
import com.sabonim.timespan.core.ui.components.ConsoleCard
import com.sabonim.timespan.core.ui.components.ConsoleTopBar
import com.sabonim.timespan.core.ui.components.ExpandableSection
import com.sabonim.timespan.core.ui.components.ExpandableSettingsGroup
import com.sabonim.timespan.core.ui.components.LanguagePicker
import com.sabonim.timespan.core.ui.components.LinkLabel
import com.sabonim.timespan.core.ui.components.RowLabel
import com.sabonim.timespan.core.ui.components.SettingRow
import com.sabonim.timespan.core.ui.components.SettingsLinkRow
import com.sabonim.timespan.core.ui.components.SettingsSubsection
import com.sabonim.timespan.core.ui.components.Stepper
import com.sabonim.timespan.core.ui.components.SwitchSettingRow
import com.sabonim.timespan.core.ui.components.ThemePicker
import com.sabonim.timespan.core.ui.components.TimeDialog
import com.sabonim.timespan.core.ui.components.consoleScroll
import com.sabonim.timespan.core.ui.components.rememberClockState
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.durationTexts
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.data.settings.ThemeMode
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.feature.notifications.rememberNotificationEnabler
import com.sabonim.timespan.platform.system.appVersion
import com.sabonim.timespan.resources.*
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.minutes

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenActivities: () -> Unit,
    onOpenPomodoro: () -> Unit,
    viewModel: SettingsViewModel = appViewModel { c -> SettingsViewModel(c.settings, c.tracking, c.messages, c.notificationAccess) },
    backupViewModel: BackupViewModel = appViewModel { c -> BackupViewModel(c.backup) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val backup by backupViewModel.state.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    val container = LocalAppContainer.current
    SettingsScreen(
        state = state,
        onBack = onBack,
        onOpenActivities = onOpenActivities,
        onOpenPomodoro = onOpenPomodoro,
        onTheme = viewModel::setTheme,
        onTimerStyle = viewModel::setTimerStyle,
        onChangeFallbackHour = viewModel::changeFallbackHour,
        onChangeSleepGoal = viewModel::changeSleepGoal,
        onWeekStart = viewModel::setWeekStart,
        notifications = NotificationSettingsActions(
            onEnable = rememberNotificationEnabler(),
            onReminderInterval = viewModel::setReminderInterval,
            onWakeTime = viewModel::setWakeTime,
            onMorningPrompt = viewModel::setMorningPromptEnabled,
        ),
        backup = backup,
        backupActions = BackupActions(
            prepareFile = backupViewModel::prepareFile,
            onSaveFinished = backupViewModel::finishSave,
            onPickedForRestore = backupViewModel::askRestore,
            onConfirmRestore = backupViewModel::confirmRestore,
            onCancelRestore = backupViewModel::cancelRestore,
            onNoPicker = { container.messages.inform(Res.string.error_backup_no_picker) },
        ),
        onOpenPage = { url ->
            // Страницу и почту открыло само приложение — строгий фокус не отменяется, как на Android
            container.foreground.leavingForOwnScreen()
            try {
                uri.openUri(url)
            } catch (e: IllegalArgumentException) {
                Log.w("Timespan", "page not opened", e)
                container.foreground.stayedInApp()
                container.messages.inform(Res.string.error_open_page_failed)
            }
        },
        onContact = { email ->
            container.foreground.leavingForOwnScreen()
            openEmail(email) {
                container.foreground.stayedInApp()
                container.messages.inform(Res.string.error_open_page_failed)
            }
        },
    )
}

/** Действия раздела «Уведомления» — одним параметром, чтобы экран не оброс десятком колбэков. */
data class NotificationSettingsActions(
    val onEnable: () -> Unit,
    val onReminderInterval: (Int?) -> Unit,
    val onWakeTime: (LocalTime) -> Unit,
    val onMorningPrompt: (Boolean) -> Unit,
)

/**
 * Настройки — как в Android-версии. Отличие iPhone: нет «Если напоминания не приходят» (на iPhone не нужно, PLAN.md, раздел 4).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onOpenActivities: () -> Unit,
    onOpenPomodoro: () -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onTimerStyle: (TimerStyle) -> Unit,
    onChangeFallbackHour: (Int) -> Unit,
    onChangeSleepGoal: (Int) -> Unit,
    onWeekStart: (DayOfWeek) -> Unit,
    notifications: NotificationSettingsActions,
    backup: BackupUiState,
    backupActions: BackupActions,
    onOpenPage: (String) -> Unit,
    onContact: (FeedbackEmail) -> Unit = {},
) {
    Scaffold(
        topBar = { ConsoleTopBar(stringResource(Res.string.settings_title), onBack) },
    ) { padding ->
        if (state.loading) return@Scaffold
        val settings = state.settings
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consoleScroll(rememberScrollState())
                .padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
            verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
        ) {
            ConsoleCard {
                SettingsLinkRow(stringResource(Res.string.activities_title), onClick = onOpenActivities)
                CardDivider()
                SettingsLinkRow(stringResource(Res.string.pomodoro_settings_title), onClick = onOpenPomodoro)
            }

            // Категории раскрываются по стрелке (решение пользователя)
            // «Общие» — первыми и раскрыты при входе, «Таймер» — свёрнут под ними (решение пользователя
            // 2026-11-24: вид таймера выбирают один раз, а раскрытый он занимал почти два экрана)
            val general = ExpandableSection(stringResource(Res.string.settings_general), initiallyExpanded = true) {
                SettingsSubsection(stringResource(Res.string.settings_theme)) {
                    ThemePicker(settings.themeMode, onTheme)
                }
                SettingsSubsection(stringResource(Res.string.settings_language)) {
                    LanguagePicker()
                }
                SettingsSubsection(stringResource(Res.string.settings_week_start)) {
                    WeekStartPicker(settings.weekStart, onWeekStart)
                }
                SettingsSubsection(stringResource(Res.string.settings_day_boundary)) {
                    Text(
                        stringResource(Res.string.settings_day_boundary_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Stepper(
                        value = DateFormatter.hourOfDay(settings.dayFallbackHour, currentLocale()),
                        onDecrease = { onChangeFallbackHour(-1) },
                        onIncrease = { onChangeFallbackHour(1) },
                        canDecrease = state.canDecreaseHour,
                        canIncrease = state.canIncreaseHour,
                        decreaseLabel = stringResource(Res.string.action_decrease),
                        increaseLabel = stringResource(Res.string.action_increase),
                    )
                }
                // Сразу после «Новый день начинается в» (решение пользователя 2026-11-24)
                SettingsSubsection(stringResource(Res.string.settings_sleep_goal)) {
                    Text(
                        stringResource(Res.string.settings_sleep_goal_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Stepper(
                        value = DurationFormatter.words(durationTexts(), settings.sleepGoal),
                        onDecrease = { onChangeSleepGoal(-1) },
                        onIncrease = { onChangeSleepGoal(1) },
                        canDecrease = state.canDecreaseSleepGoal,
                        canIncrease = state.canIncreaseSleepGoal,
                        // Норма сна — «меньше/больше», а не «раньше/позже», как у часа выше
                        decreaseLabel = stringResource(Res.string.action_less, stringResource(Res.string.settings_sleep_goal)),
                        increaseLabel = stringResource(Res.string.action_more, stringResource(Res.string.settings_sleep_goal)),
                    )
                }
            }
            val notificationsSection = ExpandableSection(stringResource(Res.string.settings_notifications)) {
                NotificationsSection(state, notifications)
            }
            val timer = ExpandableSection(stringResource(Res.string.settings_timer_style)) {
                // Без подписи «Вид таймера»: раздел и так называется «Таймер» (решение пользователя)
                Column(Modifier.padding(vertical = Dimens.gap)) {
                    TimerStylePicker(settings.timerStyle, onTimerStyle)
                }
            }
            val data = rememberBackupSection(backup, backupActions)
            val aboutApp = aboutSection(onOpenPage, onContact)
            ExpandableSettingsGroup(listOf(general, timer, notificationsSection, data, aboutApp))
            // Версия — серой строкой под всеми карточками
            val (versionName, versionCode) = remember { appVersion() }
            Text(
                stringResource(Res.string.about_version, versionName, versionCode),
                style = MaterialTheme.typography.bodySmall,
                color = ConsoleTheme.colors.text500,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Семь дней по порядку недели языка; выбран — действующий первый день. */
@Composable
private fun WeekStartPicker(chosen: DayOfWeek?, onPick: (DayOfWeek) -> Unit) {
    val locale = currentLocale()
    val current = WeekRules.firstDay(chosen, locale)
    // Семь дней в одну строку, как в макете: таблетки делят ширину поровну
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Dimens.gapSmall)) {
        WeekRules.days(WeekRules.firstDay(null, locale)).forEach { day ->
            ChoiceChip(
                text = DateFormatter.dayOfWeekShort(day, locale),
                spoken = DateFormatter.dayOfWeek(day, locale),
                selected = day == current,
                onClick = { onPick(day) },
                modifier = Modifier.weight(1f),
                padSide = Dimens.gapSmall,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationsSection(state: SettingsUiState, actions: NotificationSettingsActions) {
    val settings = state.settings
    var pickingWakeTime by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(top = Dimens.gap, bottom = Dimens.gap)) {
        if (!state.notificationsEnabled) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
                Text(
                    stringResource(Res.string.settings_notifications_off),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                LinkLabel(stringResource(Res.string.notifications_banner_enable), actions.onEnable, arrow = false)
            }
            Spacer(Modifier.height(Dimens.gap))
        }
        RowLabel(stringResource(Res.string.settings_reminders))
        Spacer(Modifier.height(Dimens.gap))
        val texts = durationTexts()
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Dimens.gap), verticalArrangement = Arrangement.spacedBy(Dimens.gap)) {
            (listOf<Int?>(null) + AppSettings.REMINDER_INTERVALS_MIN).forEach { minutes ->
                ChoiceChip(
                    text = if (minutes == null) stringResource(Res.string.reminders_off)
                    else DurationFormatter.words(texts, minutes.minutes),
                    selected = minutes == settings.reminderIntervalMin,
                    onClick = { actions.onReminderInterval(minutes) },
                )
            }
        }
        Spacer(Modifier.height(Dimens.gap))
        CardDivider()
        Box(Modifier.clickable(role = Role.Button) { pickingWakeTime = true }) {
            SettingRow(
                title = stringResource(Res.string.settings_wake_time),
                hint = stringResource(Res.string.settings_wake_time_hint),
            ) {
                Text(
                    DateFormatter.timeOfDay(settings.wakeTime, currentLocale()),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFamily),
                    color = ConsoleTheme.colors.text100,
                )
            }
        }
        CardDivider()
        SwitchSettingRow(
            title = stringResource(Res.string.settings_morning_prompt),
            checked = settings.morningPromptEnabled,
            onChange = actions.onMorningPrompt,
            hint = stringResource(Res.string.settings_morning_prompt_hint),
        )
    }
    if (pickingWakeTime) {
        WakeTimeDialog(
            initial = settings.wakeTime,
            onPick = {
                pickingWakeTime = false
                actions.onWakeTime(it)
            },
            onDismiss = { pickingWakeTime = false },
        )
    }
}

@Composable
private fun WakeTimeDialog(initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val clock = rememberClockState(initial)
    TimeDialog(
        title = stringResource(Res.string.settings_wake_time),
        confirmText = stringResource(Res.string.action_ok),
        onConfirm = { onPick(clock.time) },
        onDismiss = onDismiss,
    ) {
        ClockPicker(clock)
    }
}
