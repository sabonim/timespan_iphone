package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.toMinutes
import org.jetbrains.compose.resources.*
import com.sabonim.timespan.core.ui.durationTexts
import com.sabonim.timespan.core.ui.appViewModel
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.time.Digits
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.PomodoroTexts
import com.sabonim.timespan.core.ui.components.Tomato
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.LedRow
import com.sabonim.timespan.core.ui.components.StatPanel
import com.sabonim.timespan.core.ui.components.valueText
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.PomodoroSummary
import com.sabonim.timespan.domain.pomodoro.PomodoroEngine
import com.sabonim.timespan.platform.system.setKeepScreenOn

/** Ставится один раз в корне приложения (App.kt). */
@Composable
fun PomodoroPrompts(viewModel: PomodoroPromptViewModel = appViewModel { c -> PomodoroPromptViewModel(c.pomodoro, c.settings, c.pomodoroOverlay, c.messages) }) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // «Держать экран включённым» — на всём приложении, пока идёт помодоро; свернули — гаснет как обычно
    DisposableEffect(state.keepScreenOn) {
        setKeepScreenOn(state.keepScreenOn)
        onDispose { setKeepScreenOn(false) }
    }
    val summary = state.summary
    val praise = state.seriesPraise
    val awaiting = state.awaiting
    when {
        summary != null -> SummaryDialog(summary, onDone = viewModel::dismissSummary)
        // Похвала — раньше окна «пора отдохнуть»: оно появится, когда похвалу закроют
        praise != null -> SummaryDialog(praise.summary, seriesDone = true, onDone = { viewModel.praiseSeen(praise.focusId) })
        awaiting != null -> AwaitingDialog(
            awaiting,
            state.settings,
            onStart = viewModel::startNext,
            onFinish = viewModel::finish,
            onDismiss = { viewModel.dismissPrompt(awaiting.finished.id) },
        )
    }
}

/**
 * Окно пульта (макет «Круг помодоро пройден»): помидорка и заголовок, что дальше, лампочки —
 * сколько фокусов круга пройдено, «Закончить» и янтарная следующая фаза. Закрывается и
 * мимо кнопок: оно поверх всего приложения и не должно его запирать (например, если
 * запись не удаётся). Решение остаётся на экране помодоро.
 */
@Composable
internal fun AwaitingDialog(
    state: PomodoroState.Awaiting,
    settings: PomodoroSettings,
    onStart: () -> Unit,
    onFinish: () -> Unit,
    onDismiss: () -> Unit,
) {
    val length = DurationFormatter.words(durationTexts(), PomodoroEngine.length(state.next, settings))
    ConsoleDialog(
        title = stringResource(PomodoroTexts.awaitingTitle(state)),
        text = stringResource(PomodoroTexts.awaitingText(state), length),
        confirm = stringResource(PomodoroTexts.startNextLabel(state)),
        onConfirm = onStart,
        dismiss = stringResource(Res.string.pomodoro_finish),
        onDismiss = onFinish,
        onDismissRequest = onDismiss,
        icon = { Tomato(Dimens.tomatoDialog) },
    ) {
        LedRow(state.cycles, PomodoroEngine.focusesDone(state))
    }
}

/**
 * «Отличная работа!» окошком после «Стоп» и когда серия закончилась сама ([seriesDone],
 * решения пользователя) — не на весь экран, как похвала за серию (решение пользователя
 * 2026-11-24). Картинка — всегда помидорка с кубком (макет; своя картинка помодоро здесь
 * не показывается).
 */
@Composable
internal fun SummaryDialog(summary: PomodoroSummary, seriesDone: Boolean = false, onDone: () -> Unit) {
    val words = DurationFormatter.words(durationTexts(), summary.focus)
    val focus = stringResource(Res.string.pomodoro_summary_text, words)
    val text = if (seriesDone) stringResource(Res.string.pomodoro_summary_series, focus, stringResource(Res.string.pomodoro_series_done)) else focus
    ConsoleDialog(
        title = stringResource(Res.string.pomodoro_summary_title),
        confirm = stringResource(Res.string.pomodoro_done),
        onConfirm = onDone,
        onDismissRequest = onDone,
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
            Image(painterResource(Res.drawable.pomodoro_tomato_cup), null, Modifier.width(Dimens.praisePictureSmall))
            Text(valueText(text, words), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = ConsoleTheme.colors.text400)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
                StatPanel(Digits.of(summary.sessions, currentLocale()), stringResource(Res.string.pomodoro_summary_sessions), Modifier.weight(1f))
                StatPanel(Digits.of(summary.focus.toMinutes(), currentLocale()), stringResource(Res.string.pomodoro_summary_focus_minutes), Modifier.weight(1f))
            }
        }
    }
}
