package com.sabonim.timespan.feature.stats

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.WeekRules
import com.sabonim.timespan.core.ui.currentLocale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

/**
 * «Общее → Неделя» и «Общее → Месяц» (SPEC.md, «Статистика»): вид у обоих общий ([DaysPage]).
 * Раньше — одна вкладка «График» с переключателем «Нед / Мес»; с 2026-11-24 это две кнопки
 * второго ряда меню (решение пользователя).
 */

/**
 * Недели листаются свайпом, текущая — последняя. Первый день недели — из настроек.
 * [historyFirst] — первый день истории (null — истории нет): со стрелками сравнивается только
 * период, перед которым она уже шла.
 */
@Composable
internal fun WeekPages(
    today: LocalDate,
    weekStart: DayOfWeek?,
    historyFirst: LocalDate?,
    timelineFlow: TimelineFlow,
    daysFlow: TimelineFlow,
    onOpenDay: (LocalDate) -> Unit,
    onOpenActivity: (Long) -> Unit,
) {
    val date by rememberCalendarToday(today)
    val locale = currentLocale()
    val currentWeek = WeekRules.weekStart(date, WeekRules.firstDay(weekStart, locale))
    val pager = rememberPagerState(initialPage = WEEKS_BACK) { WEEKS_BACK + 1 }
    val scope = rememberCoroutineScope()
    val previous = stringResource(Res.string.stats_previous_week)
    val next = stringResource(Res.string.stats_next_week)
    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
        val start = currentWeek.minusWeeks((WEEKS_BACK - page).toLong())
        val end = start.plusDays(StatsViewModel.DAYS_IN_WEEK - 1L)
        val nav = PeriodPaging(
            previous,
            next,
            canGoForward = page < WEEKS_BACK,
            onPrevious = { scope.launch { pager.animateScrollToPage((page - 1).coerceAtLeast(0)) } },
            onNext = { scope.launch { pager.animateScrollToPage((page + 1).coerceAtMost(WEEKS_BACK)) } },
        )
        DaysPage(DateFormatter.weekRange(start, end, locale), start, end, start.minusWeeks(1), Res.string.compare_week, Res.string.compare_week_soon, { it.plusWeeks(1) }, date, historyFirst, timelineFlow, daysFlow, nav, onOpenDay, onOpenActivity)
    }
}

/** Месяцы листаются свайпом, текущий — последний. */
@Composable
internal fun MonthPages(
    today: LocalDate,
    historyFirst: LocalDate?,
    timelineFlow: TimelineFlow,
    daysFlow: TimelineFlow,
    onOpenDay: (LocalDate) -> Unit,
    onOpenActivity: (Long) -> Unit,
) {
    val date by rememberCalendarToday(today)
    val locale = currentLocale()
    MonthPager(date) { month: YearMonth, nav: PeriodPaging ->
        DaysPage(
            DateFormatter.month(month, locale),
            month.atDay(1),
            month.lastDay,
            month.minusMonths(1).atDay(1),
            Res.string.compare_month,
            Res.string.compare_month_soon,
            { it.plusMonths(1) },
            date,
            historyFirst,
            timelineFlow,
            daysFlow,
            nav,
            onOpenDay,
            onOpenActivity,
        )
    }
}

/** Сколько недель назад можно пролистать (~10 лет). */
private const val WEEKS_BACK = 520
