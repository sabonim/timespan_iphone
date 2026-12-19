package com.sabonim.timespan.feature.stats

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import com.sabonim.timespan.core.ui.theme.AppText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalHapticFeedback
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.LocalClock
import com.sabonim.timespan.core.ui.components.TomatoCount
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.ChartSlice
import com.sabonim.timespan.core.ui.components.ConsoleMenu
import com.sabonim.timespan.core.ui.components.ConsoleMenuItem
import com.sabonim.timespan.core.ui.components.DayTotals
import com.sabonim.timespan.core.ui.components.DonutChart
import com.sabonim.timespan.core.ui.components.RoundKey
import com.sabonim.timespan.core.ui.components.RowLine
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.components.rememberTextColumn
import kotlinx.datetime.LocalTime
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.isWideWindow
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.stats.DayStats
import com.sabonim.timespan.domain.stats.DayStatsCalculator
import com.sabonim.timespan.domain.stats.PomodoroInDay
import com.sabonim.timespan.domain.stats.SessionFocus
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import com.sabonim.timespan.core.ui.components.consoleScroll

/** Листание дней (макет): тихие стрелки по краям, дата шильдиком посередине. */
@Composable
internal fun DayHeader(
    date: LocalDate,
    today: LocalDate?,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val locale = currentLocale()
    val relative = when (date) {
        today -> stringResource(Res.string.stats_today)
        today?.minusDays(1) -> stringResource(Res.string.stats_yesterday)
        else -> null
    }
    // «Сегодня, 16 ноября» — день недели и так понятен; иначе «пятница, 6 ноября»
    val title = if (relative != null) {
        stringResource(Res.string.stats_day_relative, relative, DateFormatter.dayMonth(date, locale))
    } else {
        DateFormatter.dayHeader(date, locale)
    }
    PeriodNav(title, stringResource(Res.string.stats_previous_day), stringResource(Res.string.stats_next_day), canGoForward, onPrevious, onNext)
}

/**
 * Строка листания периода (день, неделя, месяц): стрелки «назад / вперёд» и
 * название периода шильдиком (lp-eyebrow макета).
 */
@Composable
internal fun PeriodNav(
    title: String,
    previousLabel: String,
    nextLabel: String,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val c = ConsoleTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.gapSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevious) {
            Icon(AppIcons.KeyboardArrowLeft, previousLabel, tint = c.text500)
        }
        SectionLabel(
            title,
            Modifier.weight(1f),
            color = c.text300,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = onNext, enabled = canGoForward) {
            Icon(AppIcons.KeyboardArrowRight, nextLabel, tint = if (canGoForward) c.text500 else c.text700)
        }
    }
}

@Composable
internal fun DayContent(
    date: LocalDate,
    entries: List<SessionEntry>,
    focus: List<PomodoroSegment>,
    onEdit: (Long, EditAction) -> Unit,
) {
    if (entries.isEmpty()) {
        EmptyText(stringResource(Res.string.stats_empty_day))
        return
    }
    // Время идущей сессии растёт — итоги пересчитываются каждую секунду. Прошлый день не меняется:
    // секунды не читаем, и страница не перерисовывается зря (как FeedRow и DaysChart)
    val live = entries.any { it.to == null }
    val ticking = rememberNow()
    val clock = LocalClock.current
    val now = if (live) ticking.value else remember(entries) { clock.instant() }
    val stats = remember(date, entries, now) { DayStatsCalculator.compute(date, entries, now) }
    if (isWideWindow()) {
        // Боком: диаграмма и итоги слева, лента справа — у каждой части своя прокрутка
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Dimens.gapLarge)) {
            Column(
                Modifier
                    .weight(1f)
                    .consoleScroll(rememberScrollState())
                    .padding(Dimens.screenPadding),
            ) {
                Summary(stats)
            }
            Column(
                Modifier
                    .weight(1f)
                    .consoleScroll(rememberScrollState())
                    .padding(Dimens.screenPadding),
            ) { Timeline(stats, focus, now, onEdit) }
        }
    } else {
        // «Как прошёл день» — продолжение той же страницы (решение пользователя);
        // сверху без отступа: кольцо сразу под листанием дней (замечание пользователя)
        Column(
            Modifier
                .fillMaxSize()
                .consoleScroll(rememberScrollState())
                .padding(start = Dimens.screenPadding, end = Dimens.screenPadding, bottom = Dimens.screenPadding),
        ) {
            Summary(stats)
            Spacer(Modifier.height(Dimens.gapHuge))
            Timeline(stats, focus, now, onEdit)
        }
    }
}

/** Кольцо дня, подъём и итоги по делам (макет, «Статистика · день»). Серии — в своей вкладке. */
@Composable
private fun Summary(stats: DayStats) {
    val resources = durationTexts()
    val locale = currentLocale()
    val zone = LocalClock.current.zone
    val c = ConsoleTheme.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        DonutChart(
            slices = stats.totals.map { ChartSlice(it.share, ActivityPalette.swatch(it.activity.colorKey).chart) },
            size = Dimens.donutSize,
        ) {
            // Крупно часы, под ними минуты и «ВСЕГО» (макет)
            val (big, small) = DurationFormatter.wordsTwoLines(resources, stats.total)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Не влезает в дырку кольца (немецкое «22 Std.») — шрифт мельче, а не наезд на кольцо
                Text(
                    DurationFormatter.mono(big, locale),
                    Modifier.semantics { contentDescription = big },
                    style = TotalStyle.copy(fontSize = Dimens.donutTotalBig),
                    color = c.text100,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = Dimens.donutTotalSmall, maxFontSize = Dimens.donutTotalBig),
                )
                // «ชม.» бывает только в крупной части; минуты — без сокращения с точкой
                if (small != null) Text(small, style = TotalStyle.copy(fontSize = Dimens.donutTotalSmall), color = c.text100, maxLines = 1)
                val total = stringResource(Res.string.stats_total)
                TagLabel(total, total, Modifier.padding(top = Dimens.gapSmall), valueHighlighted = false)
            }
        }
        // Первое дело дня не показываем (решение пользователя) — только подъём; вплотную
        // под кольцом: у кольца свой пустой край (замечание пользователя)
        stats.wakeUp?.let { wakeUp ->
            val time = DateFormatter.timeOfDay(wakeUp, zone, locale)
            TagLabel(stringResource(Res.string.stats_wake_up, time), time)
        }
    }
    Spacer(Modifier.height(Dimens.gapLarge))
    DayTotals(stats)
}

private val TotalStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum")

/** «Как прошёл день» (SPEC.md, «Статистика» → «День»; макет): дела по порядку. */
@Composable
private fun Timeline(stats: DayStats, focus: List<PomodoroSegment>, now: Instant, onEdit: (Long, EditAction) -> Unit) {
    SectionLabel(stringResource(Res.string.stats_timeline), Modifier.padding(horizontal = Dimens.gapSmall))
    Spacer(Modifier.height(Dimens.gap))
    var focusTime = Duration.ZERO
    stats.entries.forEachIndexed { i, entry ->
        if (i > 0) RowLine()
        // Помодоро внутри дела (решение пользователя) — строкой под названием
        val inside = PomodoroInDay.forSession(entry, focus, now)
        focusTime += inside.focus
        TimelineRow(entry, inside, onEdit)
    }
    val pomodoros = PomodoroInDay.count(stats.entries, focus, now)
    // Итог помодоро за день — внизу (макет); фокус без помидорок тоже считается
    if (pomodoros > 0 || !focusTime.isZero) {
        Spacer(Modifier.height(Dimens.gapLarge))
        val time = DurationFormatter.words(durationTexts(), focusTime)
        TagLabel(
            stringResource(Res.string.stats_day_pomodoros, pomodoros, time),
            time,
            Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/** «🍅🍅 ФОКУС 50 МИН» под названием дела; без законченных — только время фокуса. */
@Composable
private fun PomodoroLine(inside: SessionFocus) {
    val time = DurationFormatter.words(durationTexts(), inside.focus)
    // Шрифт — как у названия дела над строкой, а не шильдик (замечание пользователя)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gapSmall)) {
        if (inside.pomodoros > 0) TomatoCount(inside.pomodoros, Dimens.tomatoInline)
        Text(
            stringResource(Res.string.stats_focus_only, time),
            style = MaterialTheme.typography.bodyMedium,
            color = ConsoleTheme.colors.text400,
            maxLines = 1,
        )
    }
}

/**
 * Строка дела: «с» над «по», иконка, название (под ним помодоро), справа клавиша ⋮ —
 * меню правки (макет); долгое нажатие на строку открывает то же меню (решение пользователя).
 */
@Composable
private fun TimelineRow(entry: SessionEntry, inside: SessionFocus, onEdit: (Long, EditAction) -> Unit) {
    val locale = currentLocale()
    val haptics = LocalHapticFeedback.current
    val c = ConsoleTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    val session = entry.session
    // Время куска в этом дне: долгое дело, разрезанное границей дня, — от границы и до неё
    val from = DateFormatter.timeOfDay(entry.from, session.zone, locale)
    val to = entry.to?.let { DateFormatter.timeOfDay(it, session.zone, locale) } ?: stringResource(Res.string.stats_now)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.timelineRow)
            // Только долгое нажатие, без «нажатия»: clickable назвал бы строку кнопкой, и VoiceOver
            // предлагал бы двойное касание, которое ничего не делает. Вслух правка — через «⋮».
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                )
            }
            .semantics(mergeDescendants = true) {}
            .padding(vertical = Dimens.gapSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap + Dimens.gapSmall),
    ) {
        // Ширина — по самому широкому времени языка: «오후 11:40», «11:40 PM» в 52 dp не влезали
        val widestTimes = listOf(WIDE_MORNING, WIDE_EVENING).map { DateFormatter.timeOfDay(it, locale) } + stringResource(Res.string.stats_now)
        Column(Modifier.width(rememberTextColumn(widestTimes, TimeStyle, Dimens.timeColumn))) {
            Text(from, style = TimeStyle, color = c.text300, maxLines = 1)
            Text(to, style = TimeStyle, color = c.text600, maxLines = 1)
        }
        ActivityIconView(entry.activity, Dimens.timelineIcon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.gapSmall)) {
            Text(
                activityName(entry.activity),
                style = MaterialTheme.typography.bodyLarge,
                color = c.text200,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!inside.isEmpty) PomodoroLine(inside)
        }
        Box {
            RoundKey(
                AppIcons.MoreVert,
                // С делом и временем: «⋮» у каждой строки, вслух их иначе не различить
                stringResource(Res.string.edit_session_spoken, activityName(entry.activity), from, to),
                onClick = { menuOpen = true },
                size = Dimens.roundKeySmall,
                selected = menuOpen,
                tint = if (menuOpen) c.amberText else c.text400,
            )
            ConsoleMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                val actions = buildList {
                    add(EditAction.CHANGE_ACTIVITY to Res.string.edit_change_activity)
                    // Кусок долгого дела, разрезанного границей дня, — начало и конец у дела в других днях:
                    // их правят там, где они видны (иначе время искалось бы рядом с другим днём)
                    if (entry.startsSession) add(EditAction.MOVE_START to Res.string.edit_move_start)
                    // У идущего дела конца ещё нет
                    if (session.end != null && entry.endsSession) add(EditAction.MOVE_END to Res.string.edit_move_end)
                    add(EditAction.INSERT to Res.string.edit_insert)
                }
                actions.forEach { (action, label) ->
                    ConsoleMenuItem(
                        text = stringResource(label),
                        onClick = {
                            menuOpen = false
                            onEdit(session.id, action)
                        },
                    )
                }
            }
        }
    }
}

private val TimeStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontSize = 13.sp)

/** Самое широкое время утром и вечером — двузначный час (цифры моноширинные). */
private val WIDE_MORNING: LocalTime = LocalTime(10, 58)
private val WIDE_EVENING: LocalTime = LocalTime(22, 58)

@Composable
internal fun EmptyText(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(Dimens.gapHuge),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
