package com.sabonim.timespan.core.ui.components

import kotlinx.datetime.toLocalDateTime
import com.sabonim.timespan.core.time.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.theme.AppText
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.sabonim.timespan.core.ui.durationTexts
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.LocalClock
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.data.settings.TimerStyle
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * Размер «Спокойного»: на главном экране и в образце в настройках разный. Остальные
 * виды рисуются в размере макета и в образце уменьшаются целиком (FitInside).
 */
data class TimerSizes(val words: TextStyle)

@Composable
fun fullTimerSizes() = TimerSizes(words = MaterialTheme.typography.displaySmall)

@Composable
fun sampleTimerSizes() = TimerSizes(words = MaterialTheme.typography.titleMedium)

/**
 * Таймер текущей активности (SPEC.md, «Таймер на главном экране»). Время не
 * хранится — считается от [start]. Часы — общие с помодоро (ClockFaces.kt).
 * Иконки дела внутри нет ни у одного вида: она в строке над часами (макет).
 * [sample] — образец в настройках: шкала кольца не крутится (GlowRing).
 * [start] = null — дела нет: часы стоят на нуле (пустой экран трекера, решение пользователя
 * 21.12.2026); вслух не читаются — там и так написано, что делать.
 */
@Composable
fun TimerView(
    start: Instant?,
    style: TimerStyle,
    modifier: Modifier = Modifier,
    sizes: TimerSizes = fullTimerSizes(),
    sample: Boolean = false,
) {
    val now by rememberNow()
    val elapsed = start?.let { between(it, now).coerceAtLeast(Duration.ZERO) } ?: Duration.ZERO
    val locale = currentLocale()
    // TalkBack у любого вида слышит одно — прошедшее время цифрами: у стрелок, червячков
    // и ступенек цифр нет вовсе, а у листочков и барабанов они разбиты на куски
    val modifier = modifier.clearAndSetSemantics { if (start != null) contentDescription = DurationFormatter.digital(elapsed, locale) }
    val c = ConsoleTheme.colors
    val groups = ClockText.timerGroups(elapsed, locale)
    // Цифры и ход часов — слева направо при любом языке (Bidi.kt)
    LeftToRight { when (style) {
        // В утопленной панели с винтами внизу (макет); в образце — та же панель, уменьшенная целиком
        TimerStyle.DIGITAL -> FitInside(modifier, stretch = true) {
            InsetPanel(screwsBelow = true) {
                Text(
                    DurationFormatter.digital(elapsed, locale),
                    Modifier.padding(top = Dimens.digitalPadTop, bottom = Dimens.digitalPadBottom, start = Dimens.panelPadSide, end = Dimens.panelPadSide),
                    style = digitalStyle(Dimens.timerDigitalSize),
                    color = c.text100,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        // Часы и минуты точками, секунды — полосой из 60 точек (макет пользователя)
        TimerStyle.DOTS -> DotMatrixClock(ClockText.timerDots(elapsed, locale), DotBar.elapsed(elapsed), modifier)
        TimerStyle.WORMS -> WormClock(ElapsedHands.hourDegrees(elapsed), ElapsedHands.minuteDegrees(elapsed), modifier)
        TimerStyle.STEPS -> StepClock(ElapsedHands.hourDegrees(elapsed), ElapsedHands.minuteDegrees(elapsed), modifier)
        TimerStyle.DRUMS -> DrumClock(groups, countingDown = false, modifier)
        TimerStyle.FLIP -> FlipClock(groups, modifier)
        // Вдвое крупнее обычного (решение пользователя), но не шире места — шрифт подбирается
        TimerStyle.WORDS -> Text(
            DurationFormatter.words(durationTexts(), elapsed),
            modifier,
            style = sizes.words,
            color = c.text100,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = sizes.words.fontSize, maxFontSize = sizes.words.fontSize * WORDS_SCALE),
        )
        // Кольцо заполняется за час (SPEC.md); внутри время, секунды янтарные (макет)
        TimerStyle.RING -> GlowRing(
            fraction = (elapsed.toMillis() % HOUR_MS) / HOUR_MS.toFloat(),
            modifier = modifier,
            spinning = !sample && start != null,
        ) {
            val text = DurationFormatter.digital(elapsed, locale)
            Text(
                buildAnnotatedString {
                    append(text.dropLast(SECONDS_CHARS))
                    withStyle(SpanStyle(color = c.ringSeconds)) { append(text.takeLast(SECONDS_CHARS)) }
                },
                style = digitalStyle(Dimens.glowRingDigits),
                color = c.text100,
                maxLines = 1,
            )
        }
        // Сектор — от минуты начала дела до минутной стрелки (макет); цифр нет
        TimerStyle.CLOCK -> {
            val zone = LocalClock.current.zone
            // Без дела — сектора нет, стрелки показывают который час
            val (from, sweep) = start?.let { ClockDial.sector(it, now, zone) } ?: (0f to 0f)
            HandClock(
                sectorFrom = from,
                sectorSweep = sweep,
                hour = ClockDial.hourAngle(now, zone),
                minute = ClockDial.minuteAngle(now, zone),
                second = ClockDial.secondAngle(now),
                modifier = modifier,
            )
        }
    } }
}

/** Цифры часов и кольца (lp-mono-num): моноширинные, тонкие, одной ширины. */
@Composable
internal fun digitalStyle(size: TextUnit): TextStyle = MaterialTheme.typography.displayLarge.merge(
    AppText.copy(fontFamily = MonoFamily, fontWeight = FontWeight.Light, fontSize = size, fontFeatureSettings = "tnum"),
)

/** Геометрия часов со стрелкой и кольца; углы — градусы Canvas: 0 — «3 часа», −90 — «12». */
internal object ClockDial {

    /** Часовая стрелка — по часам на стене в поясе [zone]. */
    fun hourAngle(instant: Instant, zone: TimeZone): Float {
        val time = instant.toLocalDateTime(zone)
        val minutes = (time.hour % HOURS_ON_DIAL) * 60 + time.minute + time.second / 60f
        return minutes / HALF_DAY_MINUTES * FULL_TURN - QUARTER_TURN
    }

    fun minuteAngle(instant: Instant, zone: TimeZone): Float {
        val time = instant.toLocalDateTime(zone)
        return (time.minute + time.second / 60f) * (FULL_TURN / 60f) - QUARTER_TURN
    }

    /** Секундная — секунды одинаковы в любом поясе. */
    fun secondAngle(instant: Instant): Float = (instant.epochSeconds % 60) * (FULL_TURN / 60f) - QUARTER_TURN

    /**
     * Сектор дела по минутной шкале (макет): от места минутной стрелки в начале дела,
     * длиной — сколько прошло на самом деле, 6° в минуту (перевод часов длину не
     * меняет); каждый час сектор начинается заново, как кольцо (макет).
     */
    fun sector(start: Instant, now: Instant, zone: TimeZone): Pair<Float, Float> {
        val elapsedMs = between(start, now).toMillis().coerceAtLeast(0)
        return minuteAngle(start, zone) to (elapsedMs % HOUR_MS) / MINUTE_MS * (FULL_TURN / 60f)
    }
}

private const val HOUR_MS = 3_600_000L
private const val MINUTE_MS = 60_000f
private const val HALF_DAY_MINUTES = 720f
private const val HOURS_ON_DIAL = 12
private const val FULL_TURN = 360f
private const val QUARTER_TURN = 90f
private const val SECONDS_CHARS = 2

/** «Спокойный» — вдвое крупнее обычного текста. */
private const val WORDS_SCALE = 2f
