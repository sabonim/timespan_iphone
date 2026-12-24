package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.platform.noise.NoiseSilence
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.*
import kotlin.time.Duration
import kotlin.time.Instant
import com.sabonim.timespan.core.ui.appViewModel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.time.Digits
import com.sabonim.timespan.core.ui.PomodoroTexts
import com.sabonim.timespan.core.ui.components.AmberButton
import com.sabonim.timespan.core.ui.components.ConsoleCard
import com.sabonim.timespan.core.ui.components.ConsoleHeadline
import com.sabonim.timespan.core.ui.components.ConsoleTopBar
import com.sabonim.timespan.core.ui.components.LinkLabel
import com.sabonim.timespan.core.ui.components.PomodoroPicture
import com.sabonim.timespan.core.ui.components.RoundKey
import com.sabonim.timespan.core.ui.components.ScreenColumn
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.isWideWindow
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.pomodoro.PomodoroEngine
import com.sabonim.timespan.feature.notifications.rememberNotificationEnabler
import com.sabonim.timespan.core.ui.components.consoleScroll

@Composable
fun PomodoroRoute(onBack: () -> Unit, onOpenSettings: () -> Unit, viewModel: PomodoroViewModel = appViewModel { c ->
    PomodoroViewModel(c.pomodoro, c.settings, c.pomodoroOverlay, c.notificationAccess, c.messages, c.noise)
}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Пока экран открыт, окно «пора отдохнуть» поверх не нужно — здесь свои кнопки
    DisposableEffect(viewModel) {
        viewModel.onScreenShown()
        onDispose { viewModel.onScreenHidden() }
    }
    PomodoroScreen(
        state = state,
        onBack = onBack,
        onOpenSettings = onOpenSettings,
        actions = PomodoroActions(
            onStart = viewModel::start,
            onPause = viewModel::pause,
            onResume = viewModel::resume,
            onStop = viewModel::stop,
            onSkipBreak = viewModel::skipBreak,
            onReachedZero = viewModel::onReachedZero,
            onEnableNotifications = rememberNotificationEnabler(),
            onResumeNoise = viewModel::resumeNoise,
        ),
    )
}

data class PomodoroActions(
    val onStart: () -> Unit,
    val onPause: () -> Unit,
    val onResume: () -> Unit,
    val onStop: () -> Unit,
    val onSkipBreak: () -> Unit,
    val onReachedZero: () -> Unit,
    val onEnableNotifications: () -> Unit,
    val onResumeNoise: () -> Unit,
)

@Composable
fun PomodoroScreen(state: PomodoroUiState, onBack: () -> Unit, onOpenSettings: () -> Unit, actions: PomodoroActions) {
    Scaffold(
        topBar = {
            ConsoleTopBar(stringResource(Res.string.pomodoro_settings_title), onBack) {
                // Не просто «Настройки»: та же шестерёнка на главном открывает другое
                RoundKey(vectorResource(Res.drawable.ic_top_settings), stringResource(Res.string.pomodoro_settings_spoken), onOpenSettings)
            }
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        val showPicture = state.settings.face.showsPicture
        // Как в макете: картинка — посередине оставшегося места под кнопками; не влезает — всё прокручивается
        if (isWideWindow()) {
            // Боком: циферблат уменьшается под высоту окна, клавиши остаются на виду;
            // просьбы и картинка справа прокручиваются отдельно
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                horizontalArrangement = Arrangement.spacedBy(Dimens.gapHuge),
            ) {
                ScreenColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(Dimens.screenPadding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { Timer(state, actions, fitHeight = true) }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .consoleScroll(rememberScrollState())
                        .padding(Dimens.screenPadding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Hints(state, actions)
                    if (showPicture) PomodoroPicture(state.settings.picture)
                }
            }
        } else {
            ScreenColumn(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(Dimens.screenPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Timer(state, actions)
                Spacer(Modifier.height(Dimens.gapLarge))
                Hints(state, actions)
                if (showPicture) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        PomodoroPicture(state.settings.picture)
                    }
                }
            }
        }
    }
}

/**
 * Заголовок, циферблат, «СЕССИЯ 1/4», клавиши (макет). [fitHeight] — циферблат берёт
 * только оставшуюся высоту столбца (уменьшается целиком, FitInside), а не свою.
 */
@Composable
private fun ColumnScope.Timer(state: PomodoroUiState, actions: PomodoroActions, fitHeight: Boolean = false) {
    val pomodoro = state.pomodoro
    val now by rememberNow()
    val (remaining, length) = shown(pomodoro, state.settings, now)
    val active = pomodoro as? PomodoroState.Active
    val running = active != null && active.segment.pausedAt == null
    SettleAtZero(active?.segment, remaining, actions.onReachedZero)

    ConsoleHeadline(stringResource(title(pomodoro)), Dimens.headScreen, textAlign = TextAlign.Center)
    Spacer(Modifier.height(Dimens.gapLarge))
    val face = state.settings.face
    // Точки, барабаны и листочки — во всю ширину (макет), остальные — своего размера
    val width = if (face.isWide) Modifier.fillMaxWidth() else Modifier
    PomodoroFaceView(face, remaining, length, if (fitHeight) width.weight(1f, fill = false) else width)
    Spacer(Modifier.height(Dimens.cardGap))
    val cycle = cycle(pomodoro)
    val cycles = cycles(pomodoro, state.settings)
    TagLabel(
        stringResource(Res.string.pomodoro_session, cycle, cycles),
        value = Digits.of("$cycle/$cycles", currentLocale()),
        valueColor = ConsoleTheme.colors.amberText,
    )
    Spacer(Modifier.height(Dimens.gapLarge))
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.gapLarge), verticalAlignment = Alignment.CenterVertically) {
        when (pomodoro) {
            PomodoroState.Idle -> AmberButton(stringResource(Res.string.pomodoro_start), actions.onStart)
            is PomodoroState.Awaiting -> {
                AmberButton(stringResource(PomodoroTexts.startNextLabel(pomodoro)), actions.onStart)
                Key(Res.drawable.ic_key_stop, Res.string.pomodoro_stop, actions.onStop)
            }
            is PomodoroState.Active -> {
                // Строгий режим: фокус без пауз (решение пользователя); снять паузу, взятую до включения, можно
                val noPause = state.settings[PomodoroSwitch.STRICT_MODE] && pomodoro.segment.phase == PomodoroPhase.FOCUS && running
                when {
                    running && !noPause -> Key(Res.drawable.ic_key_pause, Res.string.pomodoro_pause, actions.onPause)
                    !running -> Key(Res.drawable.ic_key_play, Res.string.pomodoro_resume, actions.onResume)
                }
                Key(Res.drawable.ic_key_stop, Res.string.pomodoro_stop, actions.onStop)
                // Перерыв можно пропустить (решение пользователя)
                if (pomodoro.segment.phase != PomodoroPhase.FOCUS) {
                    Key(Res.drawable.ic_key_skip, Res.string.pomodoro_skip, actions.onSkipBreak)
                }
            }
        }
    }
}

/** Круглая клавиша помодоро со значком янтарным контуром (макет: lp-round 56 px). */
@Composable
private fun Key(icon: DrawableResource, label: StringResource, onClick: () -> Unit) {
    RoundKey(
        vectorResource(icon),
        stringResource(label),
        onClick,
        size = Dimens.pomodoroButton,
        tint = ConsoleTheme.colors.amberText,
    )
}

/** Просьбы, если нужны: вернуть шум, включить уведомления. */
@Composable
private fun Hints(state: PomodoroUiState, actions: PomodoroActions) {
    state.noiseSilence?.let { silence ->
        val why = if (silence == NoiseSilence.UNPLUGGED) Res.string.pomodoro_noise_unplugged else Res.string.pomodoro_noise_yielded
        Hint(stringResource(why), stringResource(Res.string.pomodoro_noise_resume), actions.onResumeNoise)
    }
    if (state.notificationsOff) {
        Hint(stringResource(Res.string.pomodoro_notifications_off_text), stringResource(Res.string.notifications_banner_enable), actions.onEnableNotifications)
    }
}

@Composable
private fun Hint(text: String, action: String, onAction: () -> Unit) {
    ConsoleCard(contentPadding = PaddingValues(Dimens.cardPad)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = ConsoleTheme.colors.text300)
        LinkLabel(action, onAction)
    }
    Spacer(Modifier.height(Dimens.gapLarge))
}

private data class Shown(val remaining: Duration, val length: Duration)

/** Что показать в кольце: идущий отрезок — остаток; иначе — полная длина следующей фазы. */
private fun shown(pomodoro: PomodoroState, settings: PomodoroSettings, now: Instant): Shown = when (pomodoro) {
    PomodoroState.Idle -> PomodoroEngine.length(PomodoroPhase.FOCUS, settings).let { Shown(it, it) }
    is PomodoroState.Awaiting -> PomodoroEngine.length(pomodoro.next, settings).let { Shown(it, it) }
    is PomodoroState.Active -> pomodoro.segment.let { Shown(it.remaining(now), it.length) }
}

private fun cycle(pomodoro: PomodoroState): Int = when (pomodoro) {
    PomodoroState.Idle -> 1
    is PomodoroState.Awaiting -> pomodoro.nextCycle
    is PomodoroState.Active -> pomodoro.segment.cycle
}

private fun cycles(pomodoro: PomodoroState, settings: PomodoroSettings): Int = when (pomodoro) {
    is PomodoroState.Awaiting -> pomodoro.cycles
    is PomodoroState.Active -> pomodoro.cycles
    PomodoroState.Idle -> settings[PomodoroLength.LONG_BREAK_EVERY]
}

private fun title(pomodoro: PomodoroState): StringResource = when (pomodoro) {
    PomodoroState.Idle -> Res.string.pomodoro_idle_title
    is PomodoroState.Awaiting -> PomodoroTexts.awaitingTitle(pomodoro)
    is PomodoroState.Active -> when {
        pomodoro.segment.pausedAt != null -> Res.string.pomodoro_paused_title
        pomodoro.segment.phase == PomodoroPhase.FOCUS -> Res.string.pomodoro_running_title
        pomodoro.segment.phase == PomodoroPhase.SHORT_BREAK -> Res.string.pomodoro_short_break
        else -> Res.string.pomodoro_long_break
    }
}
