package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.resources.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.components.Tomato
import com.sabonim.timespan.core.ui.components.ConsoleKey
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.domain.model.PomodoroSegment
import kotlinx.coroutines.delay
import kotlin.time.Duration

/**
 * Идущий отрезок досчитал до нуля — закрыть фазу сразу, будильник мог быть
 * неточным. Не вышло — повтор, пока фаза не сменится (смена ключей отменяет цикл).
 * Общий для всех мест, где виден отсчёт.
 */
@Composable
fun SettleAtZero(segment: PomodoroSegment?, remaining: Duration, onDue: () -> Unit) {
    val running = segment != null && segment.pausedAt == null
    LaunchedEffect(running, remaining.isZero, segment?.id) {
        while (running && remaining.isZero) {
            onDue()
            delay(ZERO_RETRY_MS)
        }
    }
}

/**
 * Красная плашка «🍅 24:59» в шапке главного экрана, пока идёт помодоро
 * (решение пользователя). На паузе — значок паузы и «24:59». Нажатие — экран помодоро.
 */
@Composable
fun PomodoroChip(segment: PomodoroSegment, onClick: () -> Unit, onDue: () -> Unit) {
    val now by rememberNow()
    val remaining = segment.remaining(now)
    SettleAtZero(segment, remaining, onDue)
    // Макет: вдавленная таблетка с янтарным отсчётом (lp-chip-on); на паузе вместо 🍅 —
    // закрашенный янтарный значок паузы (solar:pause-bold)
    val countdown = DurationFormatter.countdown(remaining, currentLocale())
    val spoken = stringResource(
        if (segment.pausedAt != null) Res.string.pomodoro_chip_paused_spoken else Res.string.pomodoro_chip_spoken,
        countdown,
    )
    ConsoleKey(onClick, Modifier.height(Dimens.roundKey), selected = true) {
        Row(
            Modifier
                // Вслух — «Помодоро: осталось 24:59», а не «помидор, 24:59»
                .clearAndSetSemantics { contentDescription = spoken }
                .padding(horizontal = Dimens.chipPadSide),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.gapSmall),
        ) {
            if (segment.pausedAt != null) {
                Icon(painterResource(Res.drawable.ic_pause_bold), null, Modifier.size(Dimens.chipPauseIcon), tint = ConsoleTheme.colors.amberText)
            } else {
                Tomato(Dimens.tomatoChip)
            }
            Text(
                countdown,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFamily),
                color = ConsoleTheme.colors.amberText,
            )
        }
    }
}

/** Повтор закрытия фазы на нуле, если запись не удалась. */
private const val ZERO_RETRY_MS = 5_000L
