package com.sabonim.timespan.feature.onboarding

import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.resources.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.key
import com.sabonim.timespan.core.ui.components.ActivityPill
import com.sabonim.timespan.core.ui.components.IconPickerActions
import com.sabonim.timespan.core.ui.components.IconPickerSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.sabonim.timespan.core.ui.appViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.ui.ObserveEvents
import com.sabonim.timespan.core.ui.components.ActivityFlagBoxes
import com.sabonim.timespan.core.ui.components.ActivityFlagsName
import com.sabonim.timespan.core.ui.components.ActivityFlagsHeader
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.AmberButton
import com.sabonim.timespan.core.ui.components.AmberIcon
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.ConsoleHeadline
import com.sabonim.timespan.core.ui.components.ConsoleTextField
import com.sabonim.timespan.core.ui.components.LanguagePicker
import com.sabonim.timespan.core.ui.components.LinkLabel
import com.sabonim.timespan.core.ui.components.extraTapArea
import com.sabonim.timespan.core.ui.components.QuietButton
import com.sabonim.timespan.core.ui.components.RowLine
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.ThemePicker
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.data.settings.ThemeMode
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.feature.notifications.rememberNotificationEnabler
import com.sabonim.timespan.core.ui.components.consoleScroll
import com.sabonim.timespan.core.ui.components.HandClock

// BackHandler Compose Multiplatform помечен экспериментальным (ExperimentalComposeUiApi)
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun OnboardingRoute(onFinished: () -> Unit, viewModel: OnboardingViewModel = appViewModel { c -> OnboardingViewModel(createSavedStateHandle(), c.activities, c.settings, c.messages, c.notificationAccess) }) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveEvents(viewModel.events) { event ->
        when (event) {
            OnboardingEvent.Finished -> onFinished()
        }
    }
    BackHandler(enabled = state.choices.step != OnboardingStep.WELCOME, onBack = viewModel::back)
    OnboardingScreen(
        state = state,
        onThemeMode = viewModel::setThemeMode,
        onNext = viewModel::next,
        onToggle = viewModel::toggle,
        onToggleSupport = viewModel::toggleSupport,
        onToggleStreak = viewModel::toggleStreak,
        onAddCustom = viewModel::addCustom,
        onFinish = viewModel::finish,
        onEnableNotifications = rememberNotificationEnabler(),
    )
}

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onThemeMode: (ThemeMode) -> Unit,
    onNext: () -> Unit,
    onToggle: (String) -> Unit,
    onToggleSupport: (String) -> Unit,
    onToggleStreak: (String) -> Unit,
    onAddCustom: (icon: ActivityIcon, name: String) -> Unit,
    onFinish: () -> Unit,
    onEnableNotifications: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(Dimens.screenPadding),
    ) {
        val choices = state.choices
        when (choices.step) {
            OnboardingStep.WELCOME -> WelcomeStep(state.themeMode, onThemeMode, Modifier.weight(1f))
            OnboardingStep.PICK -> PickStep(choices, onToggle, onAddCustom, Modifier.weight(1f))
            OnboardingStep.FLAGS -> FlagsStep(choices, onToggleSupport, onToggleStreak, Modifier.weight(1f))
            OnboardingStep.NOTIFY -> NotifyStep(state.notificationsEnabled, onEnableNotifications, Modifier.weight(1f))
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        val isLast = state.isLastStep
        AmberButton(
            stringResource(if (isLast) Res.string.onboarding_start else Res.string.action_next),
            onClick = { if (isLast) onFinish() else onNext() },
            enabled = !state.saving && (choices.step != OnboardingStep.PICK || choices.selected.isNotEmpty()),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WelcomeStep(themeMode: ThemeMode, onThemeMode: (ThemeMode) -> Unit, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            // Боком высоты не хватает — прокрутка
            .consoleScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Hero(
            { WelcomeClock() },
            stringResource(Res.string.onboarding_welcome_title),
            stringResource(Res.string.onboarding_welcome_text),
        )
        Spacer(Modifier.height(Dimens.gapHuge))
        SectionLabel(stringResource(Res.string.settings_language))
        Spacer(Modifier.height(Dimens.gap))
        LanguagePicker()
        Spacer(Modifier.height(Dimens.gapLarge))
        SectionLabel(stringResource(Res.string.settings_theme))
        Spacer(Modifier.height(Dimens.gap))
        ThemePicker(themeMode, onThemeMode)
    }
}

/**
 * Часы со стрелкой — вид таймера приложения — в цветах текущей темы (решение
 * пользователя 2026-11-18, было эмодзи секундомера). Стоят на 10:10, как часы
 * на витрине; янтарный сектор — «дело идёт уже 10 минут».
 */
@Composable
private fun WelcomeClock() {
    HandClock(
        sectorFrom = WELCOME_SECTOR_FROM,
        sectorSweep = WELCOME_SECTOR_SWEEP,
        hour = WELCOME_HOUR,
        minute = WELCOME_MINUTE,
        second = WELCOME_SECOND,
        modifier = Modifier.size(Dimens.welcomeClock),
    )
}

/** Углы Canvas (0 — «3 часа», −90 — «12»): 10:10:07, сектор от 12 до 2. */
private const val WELCOME_HOUR = 215f
private const val WELCOME_MINUTE = -30f
private const val WELCOME_SECOND = -48f
private const val WELCOME_SECTOR_FROM = -90f
private const val WELCOME_SECTOR_SWEEP = 60f

/** Первая и последняя страницы: крупный значок, заголовок шильдиком, пояснение. */
@Composable
private fun Hero(art: @Composable () -> Unit, title: String, text: String) {
    art()
    Spacer(Modifier.height(Dimens.gapLarge))
    ConsoleHeadline(title, Dimens.headPraise, textAlign = TextAlign.Center)
    Spacer(Modifier.height(Dimens.gap))
    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = ConsoleTheme.colors.text400)
}

/** Средние страницы: заголовок шильдиком, под ним пояснение. */
@Composable
private fun StepHeader(title: String, text: String) {
    ConsoleHeadline(title, Dimens.headScreen)
    Spacer(Modifier.height(Dimens.gapSmall))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = ConsoleTheme.colors.text400)
}

@Composable
private fun NotifyStep(enabled: Boolean, onEnable: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .consoleScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Hero(
            // Колокольчик клавиши «Не беспокоить», крупный и янтарный (решение пользователя)
            { AmberIcon(AppIcons.NotificationsActive, Modifier.size(Dimens.heroIcon)) },
            stringResource(Res.string.onboarding_notify_title),
            stringResource(Res.string.onboarding_notify_text),
        )
        Spacer(Modifier.height(Dimens.gapHuge))
        if (enabled) {
            SectionLabel(stringResource(Res.string.onboarding_notify_granted), textAlign = TextAlign.Center)
        } else {
            QuietButton(stringResource(Res.string.onboarding_notify_allow), onEnable)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickStep(
    state: OnboardingChoices,
    onToggle: (String) -> Unit,
    onAddCustom: (ActivityIcon, String) -> Unit,
    modifier: Modifier,
) {
    var showAdd by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        StepHeader(stringResource(Res.string.onboarding_pick_title), stringResource(Res.string.onboarding_pick_text))
        Spacer(Modifier.height(Dimens.gapLarge))
        // Таблетки, как дела на главном (решение пользователя 2026-11-17): отмеченная — вдавлена
        Column(Modifier.consoleScroll(rememberScrollState())) {
            FlowRow(
                verticalArrangement = Arrangement.spacedBy(Dimens.pillGap),
                horizontalArrangement = Arrangement.spacedBy(Dimens.pillGap),
            ) {
                state.candidates.forEach { c ->
                    key(c.key) {
                        ActivityPill(
                            icon = c.icon,
                            colorKey = c.colorKey,
                            name = c.customName ?: stringResource(checkNotNull(c.nameRes)),
                            selected = c.selected,
                            onClick = { onToggle(c.key) },
                            checkable = true,
                        )
                    }
                }
            }
            Spacer(Modifier.height(Dimens.gap))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QuietButton(
                    stringResource(Res.string.onboarding_add_custom),
                    onClick = { showAdd = true },
                    icon = { Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(Dimens.buttonIcon)) },
                )
            }
        }
    }
    if (showAdd) {
        AddCustomDialog(
            onAdd = { icon, name ->
                onAddCustom(icon, name)
                showAdd = false
            },
            onDismiss = { showAdd = false },
        )
    }
}

@Composable
private fun FlagsStep(
    state: OnboardingChoices,
    onToggleSupport: (String) -> Unit,
    onToggleStreak: (String) -> Unit,
    modifier: Modifier,
) {
    Column(modifier) {
        StepHeader(stringResource(Res.string.onboarding_flags_title), stringResource(Res.string.onboarding_flags_text))
        Spacer(Modifier.height(Dimens.gapLarge))
        ActivityFlagsHeader()
        LazyColumn {
            itemsIndexed(state.selected, key = { _, it -> it.key }) { i, c ->
                // Черты между строками — как в «Моих активностях»
                if (i > 0) RowLine()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ActivityIconView(c.icon, c.colorKey, Dimens.iconRow)
                    Spacer(Modifier.size(Dimens.gapLarge))
                    val name = c.customName ?: stringResource(checkNotNull(c.nameRes))
                    ActivityFlagsName(name, ConsoleTheme.colors.text300, Modifier.weight(1f))
                    ActivityFlagBoxes(
                        name = name,
                        needsSupport = c.needsSupport,
                        onSupport = { onToggleSupport(c.key) },
                        tracksStreak = c.tracksStreak,
                        onStreak = { onToggleStreak(c.key) },
                    )
                }
            }
        }
    }
}

/**
 * Своя активность в онбординге: иконка (пак или эмодзи — картинкам-файлам до создания
 * дела негде жить) + название.
 */
@Composable
private fun AddCustomDialog(onAdd: (ActivityIcon, String) -> Unit, onDismiss: () -> Unit) {
    // Иконка — две простые строки (ключ пака или эмодзи): переживают поворот и выгрузку процесса
    var packKey by rememberSaveable { mutableStateOf(ActivityIcon.DEFAULT_PACK_KEY) }
    var emoji by rememberSaveable { mutableStateOf<String?>(null) }
    val icon: ActivityIcon = emoji?.let(ActivityIcon::Emoji) ?: ActivityIcon.Pack(packKey)
    var name by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    // Как карточка активности: иконка и «СМЕНИТЬ ИКОНКУ» под ней, справа поле с биркой
    ConsoleDialog(
        title = stringResource(Res.string.onboarding_add_custom),
        confirm = stringResource(Res.string.action_add),
        onConfirm = { onAdd(icon, name) },
        confirmEnabled = name.isNotBlank(),
        dismiss = stringResource(Res.string.action_cancel),
        onDismissRequest = onDismiss,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gapLarge)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ActivityIconView(
                    icon,
                    ActivityPalette.DEFAULT_KEY,
                    Dimens.iconTile,
                    Modifier.extraTapArea { picking = true },
                )
                LinkLabel(stringResource(Res.string.activity_change_emoji), { picking = true }, arrow = false)
            }
            Column(Modifier.weight(1f)) {
                ConsoleTextField(name, onValueChange = { name = it }, label = stringResource(Res.string.activity_name))
            }
        }
    }
    if (picking) {
        IconPickerSheet(
            IconPickerActions(
                onPack = {
                    packKey = it
                    emoji = null
                    picking = false
                },
                onEmoji = {
                    emoji = it
                    picking = false
                },
                onDismiss = { picking = false },
            ),
        )
    }
}
