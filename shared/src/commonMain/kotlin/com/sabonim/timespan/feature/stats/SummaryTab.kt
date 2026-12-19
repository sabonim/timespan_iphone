package com.sabonim.timespan.feature.stats

import com.sabonim.timespan.core.time.Digits
import com.sabonim.timespan.core.ui.components.NumbersPanel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.components.AxisStyle
import com.sabonim.timespan.core.ui.components.BarColumn
import com.sabonim.timespan.core.ui.components.ConsoleCard
import com.sabonim.timespan.core.ui.components.HourDots
import com.sabonim.timespan.core.ui.components.InsetPanel
import com.sabonim.timespan.core.ui.components.Led
import com.sabonim.timespan.core.ui.components.RowLine
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.StatTile
import com.sabonim.timespan.core.ui.components.StatTiles
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.components.ValueStyle
import com.sabonim.timespan.core.ui.components.VerticalBars
import com.sabonim.timespan.core.ui.components.consoleScroll
import com.sabonim.timespan.core.ui.components.digitalStyle
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.stats.ActivitySummary
import com.sabonim.timespan.domain.stats.ActivitySummaryCalculator
import com.sabonim.timespan.domain.stats.Streak
import com.sabonim.timespan.domain.stats.StreakRules
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DayOfWeek
import kotlin.time.Duration
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import org.jetbrains.compose.resources.stringArrayResource

/**
 * «Сводка» активности (SPEC.md, «Статистика» → «Активность»; эскизы — design/mockups/stats-new):
 * всё про выбранную активность за всю историю — серия (если включена), итоги, 12 недель,
 * дни недели, часы суток, рекорды. Отвечает на «как у меня идёт», а не «что было в такой-то день».
 */
@Composable
internal fun SummaryPage(
    today: LocalDate,
    firstDay: DayOfWeek,
    activity: TrackedActivity,
    activityFlow: (Long) -> Flow<List<SessionEntry>?>,
) {
    val entries by remember(activity.id) { activityFlow(activity.id) }.collectAsStateWithLifecycle(null)
    val now = rememberNow()
    val minute by remember(now) { derivedStateOf { now.value.truncatedToMinutes() } }
    // Ещё читаются или не прочитались (сообщение показано) — пусто
    val list = entries ?: return
    // Время читается, только пока идёт это дело: иначе страница не перерисовывается вовсе
    val key = if (list.any { it.session.end == null }) minute else null
    val summary = remember(list, today, firstDay, key) { ActivitySummaryCalculator.summary(list, today, firstDay, now.value) }
    Column(
        Modifier
            .fillMaxSize()
            .consoleScroll(rememberScrollState())
            .padding(Dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.gap + Dimens.gapSmall),
    ) {
        if (summary == null) {
            val none = stringResource(Res.string.calendar_none)
            TagLabel(none, none, Modifier.fillMaxWidth(), valueHighlighted = false, textAlign = TextAlign.Center)
            return@Column
        }
        val color = ActivityPalette.swatch(activity.colorKey).chart
        val streak = remember(summary, today) { StreakRules.streak(summary.byDay, today) }
        if (activity.tracksStreak) StreakPanel(streak, summary, today)
        Totals(summary, today)
        // «По дням недели» выше «По неделям» (решение пользователя 2026-11-25)
        Weekdays(summary, color)
        Weeks(summary, color)
        Hours(summary, color)
        Records(summary, streak.takeIf { activity.tracksStreak && it.record > 0 }, today)
    }
}

/** Серия: крупное число дней подряд, с какого дня, рекорд и лампочки последних двух недель. */
@Composable
private fun StreakPanel(streak: Streak, summary: ActivitySummary, today: LocalDate) {
    val c = ConsoleTheme.colors
    val locale = currentLocale()
    val inRow = pluralStringResource(Res.plurals.streak_in_a_row, streak.current)
    val record = pluralStringResource(Res.plurals.streak_days, streak.record, streak.record)
    val spoken = stringResource(Res.string.streak_spoken, streak.current, inRow, record)
    InsetPanel(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }, screwsBelow = true) {
        Column(Modifier.padding(start = Dimens.gapLarge, end = Dimens.gapLarge, top = Dimens.gapLarge, bottom = Dimens.gapHuge)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Dimens.gap + Dimens.gapSmall)) {
                Text(Digits.of(streak.current, locale), style = digitalStyle(Dimens.statValue), color = c.amberText, maxLines = 1)
                Column(Modifier.weight(1f).padding(bottom = Dimens.gap)) {
                    SectionLabel(inRow)
                    streak.since?.let { since ->
                        val day = DateFormatter.dayMonth(since, locale)
                        TagLabel(stringResource(Res.string.streak_since, day), day, valueHighlighted = false)
                    }
                }
                Column(Modifier.padding(bottom = Dimens.gap), horizontalAlignment = Alignment.End) {
                    val label = stringResource(Res.string.streak_record)
                    TagLabel(label, label, valueHighlighted = false)
                    // Вслух рекорд — полностью, в spoken; на экране коротко: «12д»
                    Text(pluralStringResource(Res.plurals.days_short, streak.record, streak.record), style = ValueStyle, color = c.text200, maxLines = 1)
                }
            }
            Spacer(Modifier.height(Dimens.gap + Dimens.gapSmall))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StreakRules.lamps(summary.byDay, today, STREAK_LAMPS).forEach { Led(it) }
            }
            Spacer(Modifier.height(Dimens.gap))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val from = DateFormatter.dayShort(today.minusDays(STREAK_LAMPS - 1L), today, locale)
                Text(from, style = AxisStyle, color = c.text500, maxLines = 1)
                Text(stringResource(Res.string.stats_today).lowercase(), style = AxisStyle, color = c.text500, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Totals(summary: ActivitySummary, today: LocalDate) {
    val resources = durationTexts()
    val locale = currentLocale()
    // По нажатию на число — как оно считается (решение пользователя 2026-11-25)
    StatTiles(
        listOf(
            StatTile(
                stringResource(Res.string.summary_total),
                DurationFormatter.words(resources, summary.total),
                hint = stringResource(Res.string.summary_total_hint, DateFormatter.dayShort(summary.firstDay, today, locale)),
            ),
            StatTile(stringResource(Res.string.summary_per_day), DurationFormatter.words(resources, summary.perActiveDay), hint = stringResource(Res.string.summary_per_day_hint)),
            StatTile(stringResource(Res.string.summary_per_week), DurationFormatter.words(resources, summary.perWeek), hint = stringResource(Res.string.summary_per_week_hint)),
            // Вместо «Самого долгого» — оно есть в «Рекордах» (решение пользователя 2026-11-24); заодно видно,
            // что «в день» считается только по дням с активностью
            StatTile(
                stringResource(Res.string.summary_active_days),
                stringResource(Res.string.summary_active_days_value, summary.activeDays, summary.historyDays),
                hint = stringResource(Res.string.summary_active_days_hint),
            ),
        ),
        columns = TOTAL_TILES_IN_ROW,
    )
}

/** Заголовок блока: название слева, уточнение блёклой биркой справа. */
@Composable
private fun BlockTitle(title: String, note: String? = null) {
    Row(Modifier.padding(start = Dimens.gapSmall, end = Dimens.gapSmall, top = Dimens.gapSmall), verticalAlignment = Alignment.CenterVertically) {
        SectionLabel(title, Modifier.weight(1f))
        if (note != null) TagLabel(note, note, valueHighlighted = false)
    }
}

/** 12 недель столбиками, текущая — последняя, подписана янтарным: видно, растёт или падает. */
@Composable
private fun Weeks(summary: ActivitySummary, color: androidx.compose.ui.graphics.Color) {
    val resources = durationTexts()
    val locale = currentLocale()
    val monthNames = stringArrayResource(Res.array.month_short)
    BlockTitle(stringResource(Res.string.summary_weeks), pluralStringResource(Res.plurals.summary_weeks_count, summary.weeks.size, summary.weeks.size))
    val max = summary.weeks.maxOf { it.duration }
    val best = summary.weeks.indexOfFirst { !max.isZero && it.duration == max }
    val columns = summary.weeks.mapIndexed { i, week ->
        // Месяц подписан у первой недели и там, где он сменился
        val month = week.start.yearMonth
        val label = if (i == 0 || month != summary.weeks[i - 1].start.yearMonth) DateFormatter.monthShort(month, monthNames) else ""
        val value = DurationFormatter.words(resources, week.duration)
        val end = week.start.plusDays(StatsViewModel.DAYS_IN_WEEK - 1L)
        BarColumn(
            share = share(week.duration, max),
            label = label,
            spoken = stringResource(Res.string.calendar_day_description, DateFormatter.weekRange(week.start, end, locale), value),
            // Над самым высоким — его время, над любым — по нажатию (решение пользователя 2026-11-24)
            top = if (i == best) value else "",
            highlighted = i == summary.weeks.lastIndex,
            value = value,
            // Недели до первой записи — пунктиром: не «ноль часов», а «тогда ещё не записывали»
            beforeHistory = end < summary.firstDay,
        )
    }
    ConsoleCard(contentPadding = BarsPadding) { VerticalBars(columns, color, Dimens.summaryBars) }
}

/** Сколько в среднем приходится на каждый день недели; над самым «занятым» — его время. */
@Composable
private fun Weekdays(summary: ActivitySummary, color: androidx.compose.ui.graphics.Color) {
    val resources = durationTexts()
    val locale = currentLocale()
    BlockTitle(stringResource(Res.string.summary_weekdays), stringResource(Res.string.summary_average))
    val max = summary.weekdays.maxOf { it.second }
    val best = summary.weekdays.indexOfFirst { !max.isZero && it.second == max }
    val columns = summary.weekdays.mapIndexed { i, (day, duration) ->
        val value = DurationFormatter.words(resources, duration)
        BarColumn(
            share = share(duration, max),
            label = DateFormatter.dayOfWeekShort(day, locale),
            spoken = stringResource(Res.string.calendar_day_description, DateFormatter.dayOfWeek(day, locale), value),
            top = if (i == best) value else "",
            highlighted = i == best,
            value = value,
        )
    }
    ConsoleCard(contentPadding = BarsPadding) { VerticalBars(columns, color, Dimens.summaryBars) }
}

/** Часы суток: чем гуще кружок, тем чаще; под ними — обычное время словами. */
@Composable
private fun Hours(summary: ActivitySummary, color: androidx.compose.ui.graphics.Color) {
    val locale = currentLocale()
    BlockTitle(stringResource(Res.string.summary_hours))
    val from = DateFormatter.hourOfDay(summary.peakHour, locale)
    val to = DateFormatter.hourOfDay((summary.peakHour + ActivitySummaryCalculator.PEAK_HOURS) % HOURS_IN_DAY, locale)
    val peak = stringResource(Res.string.summary_peak, from, to)
    // График — в белой карточке (решение пользователя 2026-11-24)
    ConsoleCard(Modifier.clearAndSetSemantics { contentDescription = peak }, contentPadding = BarsPadding) {
        HourDots(summary.hourLevels, color)
        Spacer(Modifier.height(Dimens.gap + Dimens.gapSmall))
        TagLabel(peak, from, Modifier.fillMaxWidth(), valueHighlighted = false, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Records(summary: ActivitySummary, streak: Streak?, today: LocalDate) {
    val resources = durationTexts()
    val locale = currentLocale()
    BlockTitle(stringResource(Res.string.summary_records))
    NumbersPanel {
        RecordRow(
            stringResource(Res.string.record_longest_session),
            DurationFormatter.words(resources, summary.longestSession.duration),
            DateFormatter.dayShort(summary.longestSession.day, today, locale),
        )
        RowLine()
        RecordRow(
            stringResource(Res.string.record_busiest_day),
            DurationFormatter.words(resources, summary.busiestDay.duration),
            DateFormatter.dayShort(summary.busiestDay.day, today, locale),
        )
        val from = streak?.recordFrom
        val to = streak?.recordTo
        if (streak != null && from != null && to != null) {
            RowLine()
            RecordRow(
                stringResource(Res.string.record_streak),
                pluralStringResource(Res.plurals.days_short, streak.record, streak.record),
                if (from == to) DateFormatter.dayShort(from, today, locale) else stringResource(Res.string.stats_interval, DateFormatter.dayShort(from, today, locale), DateFormatter.dayShort(to, today, locale)),
                valueSpoken = pluralStringResource(Res.plurals.streak_days, streak.record, streak.record),
            )
        }
        RowLine()
        RecordRow(stringResource(Res.string.record_first), DateFormatter.dayShort(summary.firstDay, today, locale), null)
    }
}

/** Строка рекорда: название слева, справа значение и под ним — когда. */
@Composable
private fun RecordRow(label: String, value: String, date: String?, valueSpoken: String = value) {
    val c = ConsoleTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = Dimens.gap + Dimens.gapSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.text300, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(DurationFormatter.mono(value, currentLocale()), style = ValueStyle, color = c.text200, maxLines = 1, modifier = Modifier.semantics { contentDescription = valueSpoken })
            // Короткая дата — строчными, как везде («8 ноя», «дек» в карте года), а не шильдиком капсом (решение пользователя 2026-11-24)
            if (date != null) Text(date, style = AxisStyle, color = c.text500, maxLines = 1)
        }
    }
}

private fun share(duration: Duration, max: Duration): Float = if (max.isZero) 0f else duration.toMillis().toFloat() / max.toMillis()

private val BarsPadding = PaddingValues(horizontal = Dimens.cardPad, vertical = Dimens.cardPad)

/** Лампочки серии — две недели. */
private const val STREAK_LAMPS = 14
private const val TOTAL_TILES_IN_ROW = 2
private const val HOURS_IN_DAY = 24
