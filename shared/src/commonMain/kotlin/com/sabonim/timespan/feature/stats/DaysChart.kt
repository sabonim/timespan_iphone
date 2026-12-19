package com.sabonim.timespan.feature.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import org.jetbrains.compose.resources.StringResource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sabonim.timespan.core.ui.components.rememberDayLabelColumn
import com.sabonim.timespan.core.ui.components.rememberTextColumn
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.LocalClock
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.BarPiece
import com.sabonim.timespan.core.ui.components.AxisMarks
import com.sabonim.timespan.core.ui.components.AxisStyle
import com.sabonim.timespan.core.ui.components.ChangeMark
import com.sabonim.timespan.core.ui.components.ConsoleCard
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.components.changeSpoken
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.ValueStyle
import com.sabonim.timespan.core.ui.components.PlacedBar
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.stats.DayStatsCalculator
import com.sabonim.timespan.domain.stats.DayTimeline
import com.sabonim.timespan.domain.stats.PeriodChange
import com.sabonim.timespan.domain.stats.PeriodComparison
import com.sabonim.timespan.domain.stats.TimelinePiece
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt
import com.sabonim.timespan.core.ui.components.consoleScroll

/** Сессии, задевающие дни [from]..[to] по времени; null — читаются или не прочитались. */
internal typealias TimelineFlow = (LocalDate, LocalDate) -> Flow<List<SessionEntry>?>

/**
 * Сегодняшняя дата по часам на стене: после полуночи уже новая, хотя логический
 * день [today] ещё вчерашний. Меняется раз в сутки — экран не перерисовывается каждую секунду.
 */
@Composable
internal fun rememberCalendarToday(today: LocalDate): State<LocalDate> {
    val clock = LocalClock.current
    val now = rememberNow()
    return remember(now, clock, today) { derivedStateOf { maxOf(now.value.toDate(clock.zone), today) } }
}

/**
 * Страница «Недели» или «Месяца», один вид на оба (решение пользователя): заголовок,
 * под ним иконки дел с итогами (самые долгие первыми) и стрелками
 * сравнения с периодом, начавшимся в [previousFirst], ниже по строке на день —
 * полоса 0–24 ч, дела на своих местах по часам, справа итог логического дня (как «Всего» в «Дне»). Дни после
 * сегодня не показываются: пустые полосы ничего не говорят.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DaysPage(
    title: String,
    first: LocalDate,
    last: LocalDate,
    previousFirst: LocalDate,
    /** Подпись под итогами, когда стрелки сравнивают с целым прошлым периодом: «…к предыдущей неделе». */
    compareWhole: StringResource,
    /** Подпись «Сравнение … появится 1 декабря», пока истории мало для стрелок (решение пользователя 2026-11-24). */
    compareSoon: StringResource,
    /** Первый день периода, следующего за начавшимся в данный день: неделя или месяц. */
    periodAfter: (LocalDate) -> LocalDate,
    today: LocalDate,
    /** Первый день истории: прошлый период начался раньше него — стрелок нет. */
    historyFirst: LocalDate?,
    timelineFlow: TimelineFlow,
    /** Куски логических дней — для итога справа у полосы, как «Всего» в «Дне». */
    daysFlow: TimelineFlow,
    /** Листание стрелками у заголовка (решение пользователя 2026-11-24) — как у «Дня»; взмахом тоже листается. */
    nav: PeriodPaging,
    onOpenDay: (LocalDate) -> Unit,
    /** Нажатие на итог активности — её «Сводка». */
    onOpenActivity: (Long) -> Unit,
) {
    val locale = currentLocale()
    val resources = durationTexts()
    val end = minOf(last, today)
    val pieces = timelinePieces(first, end, timelineFlow)
    val dayTotals = logicalDayTotals(first, end, daysFlow)
    val c = ConsoleTheme.colors
    val clock = LocalClock.current
    val now = rememberNow()
    // Время — по минутам: срез прошлого периода не дёргается каждую секунду
    val minute by remember(now) { derivedStateOf { now.value.truncatedToMinutes() } }
    Column(
        Modifier
            .fillMaxSize()
            .consoleScroll(rememberScrollState())
            .padding(Dimens.screenPadding),
    ) {
        // Даты по центру, по краям — стрелки листания, как у «Дня»
        PeriodNav(title, nav.previousLabel, nav.nextLabel, nav.canGoForward, nav.onPrevious, nav.onNext)
        Spacer(Modifier.height(Dimens.gapSmall))
        // Ещё читаются или не прочитались — пусто: пустые полосы выглядели бы как «ничего не было»
        if (first > end || pieces == null) return@Column
        val totals = remember(pieces) { DayTimeline.totals(pieces.values.flatten()) }
        // Прошлый период: идущий сравнивается с такой же частью прошлого — до того же времени на
        // часах. Время читает только идущий период — законченные страницы от него не зависят
        val span = PeriodComparison.previous(first, last, previousFirst, today) { day -> PeriodComparison.sameTimeShare(minute, day, clock.zone) }
        val previousPieces = timelinePieces(span.first, span.last, timelineFlow)
        val changes = remember(totals, previousPieces, span, historyFirst) {
            previousPieces?.takeIf { PeriodComparison.comparable(span, historyFirst) }?.let { PeriodComparison.changes(totals, PeriodComparison.totals(it, span)) }
        }
        // Итоги дел: иконка и время в одну строку — по два в ряд, со стрелками и без них (решение
        // пользователя 2026-11-24: раньше без стрелок было по три, и «Месяц» выглядел иначе, чем «Неделя»).
        // Ряды вплотную, между ними только поля строк (решение пользователя 2026-11-24: плотнее)
        Column {
            totals.chunked(TOTALS_COLUMNS).forEach { row ->
                Row {
                    row.forEach { (activity, duration) ->
                        val value = DurationFormatter.words(resources, duration)
                        val change = changes?.get(activity.id)
                        val spoken = totalDescription(activityName(activity), value, change)
                        // Нажатие — «Сводка» этой активности (решение пользователя 2026-11-24)
                        Row(
                            Modifier
                                .weight(1f)
                                .clickable(onClickLabel = stringResource(Res.string.stats_open_summary), role = Role.Button) { onOpenActivity(activity.id) }
                                .padding(vertical = Dimens.gapSmall)
                                .clearAndSetSemantics { contentDescription = spoken },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
                        ) {
                            ActivityIconView(activity, Dimens.iconSmall)
                            // Стрелка не влезла рядом (крупный шрифт, узкий экран) — встаёт под итог
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Dimens.gapSmall + Dimens.borderThin),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(DurationFormatter.mono(value, locale), style = ValueStyle, color = c.text200, maxLines = 1)
                                if (change != null) ChangeMark(change)
                            }
                        }
                    }
                    repeat(TOTALS_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        // Идущий период без стрелок: истории мало — сказать, когда они появятся, а не молчать
        val arrowsFrom = if (changes == null && historyFirst != null && today in first..last && !PeriodComparison.comparable(span, historyFirst)) {
            val next = periodAfter(first)
            if (first >= historyFirst) next else periodAfter(next)
        } else {
            null
        }
        if (arrowsFrom != null) {
            Spacer(Modifier.height(Dimens.gap + Dimens.gapSmall))
            TagLabel(
                stringResource(compareSoon, DateFormatter.dayMonth(arrowsFrom, locale)),
                "",
                Modifier.fillMaxWidth(),
                valueHighlighted = false,
                textAlign = TextAlign.Center,
            )
        }
        if (changes != null) {
            Spacer(Modifier.height(Dimens.gap + Dimens.gapSmall))
            // Идущий период — с настоящими датами: «к тем же числам предыдущего месяца» читалось как
            // «сравнение с одним числом» (замечание пользователя 2026-11-24)
            val caption = if (span.whole) stringResource(compareWhole) else stringResource(Res.string.compare_same_part, DateFormatter.dayRange(span.first, span.last, locale))
            TagLabel(caption, caption, Modifier.fillMaxWidth(), valueHighlighted = false, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        // Полосы дней — в выпуклой карточке (макет)
        val totalColumn = rememberTotalColumn(dayTotals?.values?.filterNot { it.isZero }?.map { DurationFormatter.mono(DurationFormatter.words(resources, it), locale) }.orEmpty())
        val labelColumn = rememberDayLabelColumn()
        ConsoleCard(contentPadding = PaddingValues(horizontal = Dimens.cardPad, vertical = Dimens.gap + Dimens.gapSmall)) {
        Row {
            Spacer(Modifier.width(labelColumn))
            AxisMarks(HOUR_MARKS.map { DateFormatter.hourMark(it, locale) }, Modifier.weight(1f))
            Spacer(Modifier.width(totalColumn))
        }
        generateSequence(first) { it.plusDays(1) }.takeWhile { it <= end }.forEach { date ->
            val day = pieces[date].orEmpty()
            val label = DateFormatter.weekdayAndDay(date, locale)
            // Вслух — с месяцем: заголовок страницы VoiceOver с каждой строкой не читает
            val description = dayDescription(DateFormatter.dayHeader(date, locale), day)
            // Итог — логического дня, как «Всего» в «Дне»: полоса — календарные сутки, и её сумма почти
            // всегда 24 ч (решение пользователя 2026-11-24). Ещё читаются — пусто
            val total = dayTotals?.get(date) ?: Duration.ZERO
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = stringResource(Res.string.calendar_open_day), role = Role.Button) { onOpenDay(date) }
                    // Полосы чуть реже, чем были (решение пользователя 2026-11-24: +2 dp между ними)
                    .padding(vertical = Dimens.gapSmall + Dimens.borderThin + DAY_ROW_EXTRA)
                    .clearAndSetSemantics { contentDescription = description },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Сегодня — янтарным (макет)
                val dayColor = if (date == today) c.amberText else c.text500
                Text(
                    label,
                    style = AxisStyle,
                    color = dayColor,
                    maxLines = 1,
                    modifier = Modifier.width(labelColumn),
                )
                PlacedBar(
                    pieces = day.map { BarPiece(it.from, it.to, ActivityPalette.swatch(it.activity.colorKey).chart) },
                    height = Dimens.dayBarHeight,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (total.isZero) "" else DurationFormatter.mono(DurationFormatter.words(resources, total), locale),
                    style = AxisStyle,
                    color = if (date == today) c.amberText else c.text200,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.width(totalColumn),
                )
                // Без стрелки «›»: строка всё равно открывает день (решение пользователя 2026-11-25)
            }
        }
        }
    }
}

/**
 * Ширина столбца итогов дня — по самой длинной надписи, не уже [Dimens.dayTotalColumn]: испанское и
 * португальское «21 h 47 min» в прежние 80 dp не влезало и ломалось на две строки (2026-11-26).
 * Полоса дня от этого чуть короче.
 */
@Composable
private fun rememberTotalColumn(totals: List<String>): Dp =
    // Зазор от полосы — как был у прежних надписей, прижатых к концу столбца
    rememberTextColumn(totals, AxisStyle, Dimens.dayTotalColumn, Dimens.gap)

/**
 * Куски дел по дням [from]..[to]; null — ещё читаются или не прочитались
 * (сообщение показано). Идёт дело — пересчёт раз в минуту: полоса растёт.
 */
@Composable
private fun timelinePieces(from: LocalDate, to: LocalDate, timelineFlow: TimelineFlow): Map<LocalDate, List<TimelinePiece>>? {
    val entries by remember(from, to) { timelineFlow(from, to) }.collectAsStateWithLifecycle(null)
    val now = rememberNow()
    val minute by remember(now) { derivedStateOf { now.value.truncatedToMinutes() } }
    val list = entries ?: return null
    // Время читается, только пока что-то идёт: иначе страница не перерисовывается
    val key = if (list.any { it.session.end == null }) minute else null
    return remember(list, from, to, key) { DayTimeline.pieces(list, from, to, now.value) }
}

/**
 * Итоги логических дней [from]..[to] (как «Всего» в «Дне»); null — ещё читаются или не
 * прочитались. Идёт дело — пересчёт раз в минуту.
 */
@Composable
private fun logicalDayTotals(from: LocalDate, to: LocalDate, daysFlow: TimelineFlow): Map<LocalDate, Duration>? {
    val entries by remember(from, to) { daysFlow(from, to) }.collectAsStateWithLifecycle(null)
    val now = rememberNow()
    val minute by remember(now) { derivedStateOf { now.value.truncatedToMinutes() } }
    val list = entries ?: return null
    val key = if (list.any { it.to == null }) minute else null
    return remember(list, key) { DayStatsCalculator.dayTotals(list, now.value) }
}

/** Итог дела для VoiceOver: «Работа 32ч 10мин, больше на 4ч». */
@Composable
private fun totalDescription(name: String, value: String, change: PeriodChange?): String {
    val resources = durationTexts()
    val total = stringResource(Res.string.day_activity, name, value)
    return if (change == null) total else total + stringResource(Res.string.list_separator) + changeSpoken(change, resources)
}

/** Для VoiceOver: «пн, 05.10 · Сон 7 ч, Работа 3 ч» — самые долгие дела дня; пусто — «ничего». */
@Composable
private fun dayDescription(label: String, pieces: List<TimelinePiece>): String {
    val resources = durationTexts()
    val totals = DayTimeline.totals(pieces).take(SPOKEN_ACTIVITIES)
    val spoken = if (totals.isEmpty()) {
        stringResource(Res.string.calendar_day_empty)
    } else {
        totals.map { (activity, duration) ->
            stringResource(Res.string.day_activity, activityName(activity), DurationFormatter.words(resources, duration))
        }.joinToString(stringResource(Res.string.list_separator))
    }
    return stringResource(Res.string.calendar_day_description, label, spoken)
}

/** Сколько дел дня называть вслух. */
private const val SPOKEN_ACTIVITIES = 3

/** Итоги дел над полосами — по два в ряд: рядом с итогом нужно место под стрелку сравнения. */
private const val TOTALS_COLUMNS = 2

private val HOUR_MARKS = listOf(0, 6, 12, 18, 24)

/** Добавка к отступу строки дня сверху и снизу: между полосами на 2 dp больше. */
private val DAY_ROW_EXTRA = 1.dp

/** Листание страниц «Недели» и «Месяца» стрелками у заголовка. */
internal data class PeriodPaging(
    val previousLabel: String,
    val nextLabel: String,
    val canGoForward: Boolean,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
)
