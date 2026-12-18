package com.sabonim.timespan.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sabonim.timespan.core.ui.LocalClock
import com.sabonim.timespan.core.ui.components.SampleTile
import com.sabonim.timespan.core.ui.components.TimerView
import com.sabonim.timespan.core.ui.components.sampleTimerSizes
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Вид таймера — образцами, как циферблаты помодоро (решение пользователя): в каждой
 * плитке идёт настоящий таймер, уменьшенный. Образец показывает дело, начатое
 * 1 ч 23 мин назад.
 */
@Composable
fun TimerStylePicker(current: TimerStyle, onPick: (TimerStyle) -> Unit) {
    val clock = LocalClock.current
    val start = remember(clock) { clock.instant() - SAMPLE_ELAPSED }
    val sizes = sampleTimerSizes()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.gap),
        verticalArrangement = Arrangement.spacedBy(Dimens.gap),
    ) {
        TimerStyle.entries.chunked(COLUMNS).forEach { row ->
            // Неполный ряд — плитка посередине, как в макете
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
                val missing = COLUMNS - row.size
                if (missing > 0) Spacer(Modifier.weight(missing / 2f))
                row.forEach { style ->
                    SampleTile(stringResource(style.title), selected = style == current, onClick = { onPick(style) }, Modifier.weight(1f)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(Dimens.timerSampleTile),
                            contentAlignment = Alignment.Center,
                        ) {
                            TimerView(start, style, sizes = sizes, sample = true)
                        }
                    }
                }
                if (missing > 0) Spacer(Modifier.weight(missing / 2f))
            }
        }
    }
}

private val TimerStyle.title: StringResource
    get() = when (this) {
        TimerStyle.DIGITAL -> Res.string.timer_style_digital
        TimerStyle.CLOCK -> Res.string.timer_style_clock
        TimerStyle.RING -> Res.string.timer_style_ring
        TimerStyle.DOTS -> Res.string.clock_dots
        TimerStyle.WORMS -> Res.string.clock_worms
        TimerStyle.STEPS -> Res.string.clock_steps
        TimerStyle.DRUMS -> Res.string.clock_drums
        TimerStyle.FLIP -> Res.string.clock_flip
        TimerStyle.WORDS -> Res.string.timer_style_words
    }

private const val COLUMNS = 2
private val SAMPLE_ELAPSED: Duration = 1.hours + 23.minutes + 45.seconds
