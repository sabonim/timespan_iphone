package com.sabonim.timespan.feature.stats

import androidx.compose.ui.semantics.semantics
import com.sabonim.timespan.core.ui.components.mirroredInRtl
import com.sabonim.timespan.core.ui.components.ChangeMark
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import com.sabonim.timespan.core.ui.components.ConsoleCard
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.components.AxisMarks
import com.sabonim.timespan.core.ui.components.rememberDayLabelColumn
import androidx.compose.ui.unit.Dp
import com.sabonim.timespan.core.ui.components.AxisStyle
import com.sabonim.timespan.core.ui.components.BarPiece
import com.sabonim.timespan.core.ui.components.PlacedBar
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.StatTile
import com.sabonim.timespan.core.ui.components.StatTiles
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.components.consoleScroll
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.stats.Night
import com.sabonim.timespan.domain.stats.SleepStats
import com.sabonim.timespan.domain.stats.SleepSummary
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.LocalDate

/**
 * «Сон» (SPEC.md, «Статистика»; решение пользователя 2026-11-21 — отдельный раздел меню):
 * сколько спите в среднем, когда обычно ложитесь и встаёте, и режим — ночь за ночью
 * полоска «легли — встали» на общей шкале: чем ровнее столбик полосок, тем ровнее режим.
 */
@Composable
internal fun SleepTab(
    today: LocalDate,
    /** Норма сна из настроек (AppSettings.sleepGoal). */
    sleepGoal: Duration,
    daysFlow: (LocalDate, LocalDate) -> Flow<List<SessionEntry>?>,
    onOpenDay: (LocalDate) -> Unit,
) {
    val entries by remember(today) { daysFlow(today.minusDays(SleepStats.LOOKBACK_DAYS - 1), today) }.collectAsStateWithLifecycle(null)
    // Ещё читаются или не прочитались (сообщение показано) — пусто, а не «сна нет»
    val list = entries ?: return
    val nights = remember(list) { SleepStats.nights(list) }
    val summary = remember(nights, sleepGoal) { SleepStats.summary(nights, sleepGoal) }
    val trend = remember(nights, sleepGoal) { SleepStats.trend(nights, sleepGoal) }
    if (summary == null) {
        EmptyText(stringResource(Res.string.sleep_none))
        return
    }
    val resources = durationTexts()
    val locale = currentLocale()
    Column(
        Modifier
            .fillMaxSize()
            .consoleScroll(rememberScrollState())
            .padding(Dimens.screenPadding),
    ) {
        StatTiles(
            listOf(
                StatTile(stringResource(Res.string.sleep_average), DurationFormatter.words(resources, summary.average), trend?.let { { ChangeMark(it.average) } }),
                StatTile(stringResource(Res.string.sleep_bed), DateFormatter.timeOfDay(SleepStats.clockTime(summary.usualBedMinutes), locale), trend?.let { { TimeShift(it.bedMinutes) } }),
                StatTile(stringResource(Res.string.sleep_wake), DateFormatter.timeOfDay(SleepStats.clockTime(summary.usualWakeMinutes), locale), trend?.let { { TimeShift(it.wakeMinutes) } }),
            ),
            columns = SLEEP_TILES,
        )
        if (trend != null) {
            Spacer(Modifier.height(Dimens.gap))
            TagLabel(
                stringResource(Res.string.sleep_compare, DateFormatter.dayRange(trend.from, trend.to, locale)),
                "",
                Modifier.fillMaxWidth(),
                valueHighlighted = false,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        Row(Modifier.padding(horizontal = Dimens.gapSmall), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(Res.string.sleep_pattern), Modifier.weight(1f))
            val nights = pluralStringResource(Res.plurals.sleep_nights, summary.nights.size, summary.nights.size)
            TagLabel(nights, nights, valueHighlighted = false)
        }
        Spacer(Modifier.height(Dimens.gap))
        // Режим — график, в белой карточке (решение пользователя 2026-11-24: числа — в серых панелях, графики — в карточках)
        val labelColumn = rememberDayLabelColumn()
        ConsoleCard(contentPadding = PaddingValues(0.dp)) {
            Column(Modifier.padding(horizontal = Dimens.cardPad, vertical = Dimens.gapLarge)) {
                Row {
                    Spacer(Modifier.width(labelColumn))
                    AxisMarks(axisLabels(summary, locale), Modifier.weight(1f))
                    Spacer(Modifier.width(Dimens.dayTotalColumn))
                }
                summary.nights.forEach { night -> NightRow(night, summary, today, labelColumn, onOpenDay) }
            }
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        val rested = pluralStringResource(Res.plurals.sleep_well_rested_nights, summary.wellRested, summary.wellRested, summary.nights.size)
        TagLabel(
            stringResource(Res.string.sleep_well_rested, DurationFormatter.words(resources, summary.goal), rested),
            rested,
            Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Dimens.gapSmall))
        val marks = stringResource(Res.string.sleep_usual_marks)
        TagLabel(marks, marks, Modifier.fillMaxWidth(), valueHighlighted = false, textAlign = TextAlign.Center)
    }
}

/**
 * Три подписи шкалы — начало, середина и конец, временем на часах: «0:00 · 8:00 · 16:00» (решение
 * пользователя 2026-11-24: «0 4 8 12 16» читалось как часы сна, а пять «00:00» не помещаются).
 * Шкала начинается с самого раннего отхода ко сну за показанные ночи (SleepStats.summary): легли в
 * 22:00 — «22:00 · 4:00 · 10:00».
 */
internal fun axisLabels(summary: SleepSummary, locale: AppLocale): List<String> {
    val half = (summary.axisTo - summary.axisFrom) / 2
    return listOf(summary.axisFrom, summary.axisFrom + half, summary.axisTo).map { DateFormatter.hourOfDay(SleepStats.clockTime(it).hour, locale) }
}

/** Ночь: день, полоска «легли — встали» с рисками обычного времени, справа — сколько спали. Нажатие — этот день. */
@Composable
private fun NightRow(night: Night, summary: SleepSummary, today: LocalDate, labelColumn: Dp, onOpenDay: (LocalDate) -> Unit) {
    val c = ConsoleTheme.colors
    val locale = currentLocale()
    val resources = durationTexts()
    val slept = DurationFormatter.words(resources, night.slept)
    val zone = night.zone
    val description = stringResource(
        Res.string.sleep_night_spoken,
        DateFormatter.dayHeader(night.day, locale),
        DateFormatter.timeOfDay(night.bed, zone, locale),
        DateFormatter.timeOfDay(night.wake, zone, locale),
        slept,
    )
    val scale = (summary.axisTo - summary.axisFrom).toFloat()
    fun at(minutes: Int) = ((minutes - summary.axisFrom) / scale).coerceIn(0f, 1f)
    val color = ActivityPalette.swatch(night.colorKey).chart
    // Короткая ночь бледнее: не выспались
    val fill = if (night.slept < summary.goal) lerp(c.tintBase, color, SHORT_NIGHT_MIX) else color
    val newest = night.day == today
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(Res.string.calendar_open_day), role = Role.Button) { onOpenDay(night.day) }
            .padding(vertical = Dimens.gapSmall + Dimens.borderThin)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            DateFormatter.weekdayAndDay(night.day, locale),
            style = AxisStyle,
            color = if (newest) c.amberText else c.text500,
            maxLines = 1,
            modifier = Modifier.width(labelColumn),
        )
        Box(Modifier.weight(1f)) {
            PlacedBar(listOf(BarPiece(at(night.bedMinutes), at(night.wakeMinutes), fill)), Dimens.dayBarHeight, Modifier.fillMaxWidth())
            // Риски обычного времени — чуть выше и ниже полоски: вместе читаются сплошной чертой через все ночи
            val usual = listOf(at(summary.usualBedMinutes), at(summary.usualWakeMinutes))
            val mark = c.amberText
            Canvas(Modifier.matchParentSize()) {
                val over = Dimens.gapSmall.toPx()
                mirroredInRtl {
                    usual.forEach { share ->
                        val x = size.width * share
                        drawLine(mark, Offset(x, -over), Offset(x, size.height + over), strokeWidth = Dimens.borderThin.toPx())
                    }
                }
            }
        }
        Text(
            DurationFormatter.mono(slept, locale),
            style = AxisStyle,
            color = if (newest) c.amberText else c.text200,
            textAlign = TextAlign.End,
            modifier = Modifier.width(Dimens.dayTotalColumn),
        )
    }
}

/** «на 15мин раньше» / «на 10мин позже» / «как раньше» — словами, а не стрелкой: у времени стрелка неоднозначна. */
@Composable
private fun TimeShift(minutes: Int) {
    val c = ConsoleTheme.colors
    val resources = durationTexts()
    val by = DurationFormatter.words(resources, kotlin.math.abs(minutes).toLong().minutes)
    val (text, color) = when {
        kotlin.math.abs(minutes) < SAME_TIME_MINUTES -> stringResource(Res.string.sleep_same_time) to c.text500
        minutes < 0 -> stringResource(Res.string.sleep_earlier, by) to c.amberText
        else -> stringResource(Res.string.sleep_later, by) to c.text500
    }
    Text(DurationFormatter.mono(text, currentLocale()), Modifier.semantics { contentDescription = text }, style = AxisStyle, color = color)
}

/** Разница меньше — «как раньше», как «=» у стрелок (PeriodComparison.SAME_BELOW). */
private const val SAME_TIME_MINUTES = 5

private const val SLEEP_TILES = 3
private const val SHORT_NIGHT_MIX = 0.45f
