package com.sabonim.timespan.feature.stats

import androidx.compose.ui.text.TextStyle
import com.sabonim.timespan.core.time.Digits
import com.sabonim.timespan.core.ui.theme.AppText
import androidx.compose.ui.unit.dp
import com.sabonim.timespan.core.ui.components.ConsoleCard
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import com.sabonim.timespan.core.ui.theme.ConsoleColors
import com.sabonim.timespan.core.ui.theme.Depth
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.stringArrayResource
import androidx.compose.ui.unit.Dp
import com.sabonim.timespan.core.ui.components.rememberTextColumn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.time.WeekRules
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.ActivityPill
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.SegmentedTabs
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.components.console
import com.sabonim.timespan.core.ui.components.insetDot
import com.sabonim.timespan.core.ui.components.levelColor
import com.sabonim.timespan.core.ui.components.readableOn
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.stats.ActivityCalendar
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DayOfWeek
import kotlin.time.Duration
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import com.sabonim.timespan.core.ui.components.consoleScroll

/**
 * «Активность» (SPEC.md, «Статистика») — всё про одно дело. Меню ([ActivityMenu]) — все дела в ряд
 * (лента листается взмахом), выбранное — таблеткой с названием, под ними второй ряд «Сводка · Месяц ·
 * Год»; уезжает вместе с остальным меню при прокрутке. Страница ([ActivityPage]) — «Сводка» за всю
 * историю ([SummaryPage]), дни месяца (месяцы листаются свайпом) или тепловая карта за год.
 */
@Composable
internal fun ActivityMenu(
    activities: List<TrackedActivity>,
    selectedId: Long,
    view: ActivityView,
    onSelectActivity: (Long) -> Unit,
    onSelectView: (ActivityView) -> Unit,
) {
    Column {
        ActivityStrip(activities, selectedId, onSelectActivity)
        ViewPicker(view, onSelectView, Modifier.padding(start = Dimens.screenPadding, end = Dimens.screenPadding, bottom = Dimens.gap))
    }
}

@Composable
internal fun ActivityPage(
    today: LocalDate,
    weekStart: DayOfWeek?,
    activity: TrackedActivity,
    view: ActivityView,
    daysFlow: (LocalDate, LocalDate) -> Flow<List<SessionEntry>?>,
    activityFlow: (Long) -> Flow<List<SessionEntry>?>,
    onOpenDay: (LocalDate) -> Unit,
) {
    val firstDay = WeekRules.firstDay(weekStart, currentLocale())
    when (view) {
        // key: иначе до первого чтения новой активности страница показывала бы числа прежней под новым названием
        ActivityView.SUMMARY -> key(activity.id) { SummaryPage(today, firstDay, activity, activityFlow) }
        ActivityView.MONTH -> MonthPager(today) { month, _ -> MonthPage(month, today, firstDay, activity, daysFlow, onOpenDay) }
        ActivityView.YEAR -> Heatmap(today, activity, daysFlow)
    }
}

/**
 * Лента дел: выбранное — таблеткой с иконкой и названием, как дела на главном экране (решение
 * пользователя 2026-11-24: раньше — кружок с обводкой и название отдельной строкой под лентой).
 */
@Composable
private fun ActivityStrip(activities: List<TrackedActivity>, selectedId: Long, onSelect: (Long) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = activities.indexOfFirst { it.id == selectedId }.coerceAtLeast(0))
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(activities, key = { it.id }) { item ->
            if (item.id == selectedId) {
                ActivityPill(
                    item,
                    selected = true,
                    onClick = {},
                    modifier = Modifier
                        .widthIn(max = Dimens.statsPillMax)
                        .semantics { role = Role.Tab },
                )
            } else {
                val name = activityName(item)
                ActivityIconView(
                    item,
                    Dimens.iconRow,
                    Modifier
                        .selectable(selected = false, role = Role.Tab) { onSelect(item.id) }
                        .semantics { contentDescription = name },
                )
            }
        }
    }
}

@Composable
private fun ViewPicker(view: ActivityView, onSelect: (ActivityView) -> Unit, modifier: Modifier) {
    SegmentedTabs(
        labels = ActivityView.entries.map { option ->
            stringResource(
                when (option) {
                    ActivityView.SUMMARY -> Res.string.activity_view_summary
                    ActivityView.MONTH -> Res.string.stats_view_month
                    ActivityView.YEAR -> Res.string.activity_view_year
                },
            )
        },
        selected = view.ordinal,
        onSelect = { onSelect(ActivityView.entries[it]) },
        modifier = modifier,
    )
}

/**
 * Дни дела [activity] за [from]..[to]; null — ещё читаются или не прочитались
 * (сообщение уже показано): тогда не «ни одного дня», а пусто.
 * Идёт само это дело — пересчёт раз в минуту (ярче день не станет чаще).
 */
@Composable
private fun activityDays(
    from: LocalDate,
    to: LocalDate,
    activity: TrackedActivity,
    daysFlow: (LocalDate, LocalDate) -> Flow<List<SessionEntry>?>,
): Map<LocalDate, Duration>? {
    val entries by remember(from, to) { daysFlow(from, to) }.collectAsStateWithLifecycle(null)
    val now = rememberNow()
    val minute by remember(now) { derivedStateOf { now.value.truncatedToMinutes() } }
    val list = entries ?: return null
    val running = list.any { it.activity.id == activity.id && it.to == null }
    // Время читается, только пока идёт это дело: иначе страница не перерисовывается вовсе
    val key = if (running) minute else null
    return remember(list, activity.id, key) { ActivityCalendar.byDay(list, activity.id, now.value) }
}

/** Месяцы, листаются свайпом, текущий — последний («Активность → Месяц» и «Общее → Месяц»). */
@Composable
internal fun MonthPager(today: LocalDate, page: @Composable (YearMonth, PeriodPaging) -> Unit) {
    val current = today.yearMonth
    val pager = rememberPagerState(initialPage = MONTHS_BACK) { MONTHS_BACK + 1 }
    val scope = rememberCoroutineScope()
    val previous = stringResource(Res.string.stats_previous_month)
    val next = stringResource(Res.string.stats_next_month)
    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { index ->
        val nav = PeriodPaging(
            previous,
            next,
            canGoForward = index < MONTHS_BACK,
            onPrevious = { scope.launch { pager.animateScrollToPage((index - 1).coerceAtLeast(0)) } },
            onNext = { scope.launch { pager.animateScrollToPage((index + 1).coerceAtMost(MONTHS_BACK)) } },
        )
        page(current.minusMonths((MONTHS_BACK - index).toLong()), nav)
    }
}

@Composable
private fun MonthPage(
    month: YearMonth,
    today: LocalDate,
    firstDay: DayOfWeek,
    activity: TrackedActivity,
    daysFlow: (LocalDate, LocalDate) -> Flow<List<SessionEntry>?>,
    onOpenDay: (LocalDate) -> Unit,
) {
    val locale = currentLocale()
    val days = activityDays(month.atDay(1), month.lastDay, activity, daysFlow)
    val levels = remember(days) { days?.let(ActivityCalendar::levels).orEmpty() }
    val color = ActivityPalette.swatch(activity.colorKey).chart
    // Нажатие на день показывает, сколько в нём (решение пользователя 2026-11-24), а не сразу открывает его
    var picked by rememberSaveable(month) { mutableStateOf<LocalDate?>(null) }
    Column(
        Modifier
            .fillMaxSize()
            .consoleScroll(rememberScrollState())
            .padding(Dimens.screenPadding),
    ) {
        // Месяц — график, в белой карточке (решение пользователя 2026-11-24: числа — в серых панелях, графики — в карточках)
        // Клетка дня — доля ширины, но не крупнее предела: боком кружки иначе с ладонь
        ConsoleCard(
            Modifier
                .fillMaxWidth()
                .wrapContentWidth()
                .widthIn(max = Dimens.calendarDayCellMax * DAYS_IN_WEEK + Dimens.gap * 2),
            contentPadding = PaddingValues(0.dp),
        ) {
            Column(Modifier.padding(horizontal = Dimens.gap, vertical = Dimens.gapLarge)) {
                SectionLabel(DateFormatter.month(month, locale), Modifier.fillMaxWidth(), color = ConsoleTheme.colors.text200, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Dimens.gap))
                Row(Modifier.fillMaxWidth()) {
                    WeekRules.days(firstDay).forEach { day ->
                        SectionLabel(
                            DateFormatter.dayOfWeekShort(day, locale),
                            Modifier.weight(1f),
                            color = ConsoleTheme.colors.text500,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                ActivityCalendar.monthWeeks(month, firstDay).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(Dimens.calendarDayGap),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (date != null) {
                                    MonthDay(date, today, levels[date] ?: 0, days?.get(date), color, picked == date) {
                                        picked = if (picked == date) null else date
                                    }
                                }
                            }
                        }
                    }
                }
                // Шкала «меньше — больше», как в «Годе» (решение пользователя 2026-11-24)
                Spacer(Modifier.height(Dimens.gapLarge))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Legend(color) }
            }
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        Summary(days)
        // Нажали на день — сколько в нём, и строка открывает его в «Дне»
        picked?.let { date -> PickedDay(date, days?.get(date), onOpenDay) }
    }
}

/** Выбранный день месяца: «пятница, 9 октября · 2ч 5мин»; нажатие открывает день. */
@Composable
private fun PickedDay(date: LocalDate, spent: Duration?, onOpenDay: (LocalDate) -> Unit) {
    val c = ConsoleTheme.colors
    val text = dayDescription(date, spent)
    Spacer(Modifier.height(Dimens.gap))
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(Res.string.calendar_open_day), role = Role.Button) { onOpenDay(date) }
            .padding(horizontal = Dimens.gapSmall, vertical = Dimens.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.text200, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MonthDay(date: LocalDate, today: LocalDate, level: Int, spent: Duration?, color: Color, picked: Boolean, onPick: () -> Unit) {
    val future = date > today
    val description = dayDescription(date, spent)
    val c = ConsoleTheme.colors
    val fill = levelColor(level, color)
    // Прошлые дни вдавлены ямкой; сегодня и выбранный — выпуклая клавиша; будущие — блёклые
    // и плоские, как были (решение пользователя)
    val look = when {
        future -> Modifier
            .alpha(FUTURE_ALPHA)
            .background(c.calDotOff, CircleShape)
        date == today || picked -> Modifier.console(
            CircleShape,
            if (level > 0) SolidColor(fill) else Brush.verticalGradient(listOf(c.knobTop, c.knobBottom)),
            c.depth.raised,
        )
        // Ямка, как у кубиков помодоро: тень внутри сверху и светлая кромка снизу снаружи —
        // одна тень-градиент читалась как «затемнено сверху», без вогнутости (замечание пользователя).
        // Кромка — цветом кромки лампочек «Точек», как у клеток «Года» (решение пользователя 2026-11-28)
        else -> Modifier.console(CircleShape, SolidColor(fill), dayCellDepth(c))
    }
    Box(
        Modifier
            .fillMaxSize()
            .then(look)
            .then(if (picked) Modifier.border(Dimens.pillBorderSelected, c.amberText, CircleShape) else Modifier)
            .selectable(selected = picked, enabled = !future, role = Role.Button, onClick = onPick)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            Digits.of(date.dayOfMonth, currentLocale()),
            style = DayNumberStyle.copy(fontWeight = if (level > 0) FontWeight.Medium else FontWeight.Normal),
            // Цифра — белая или тёмная, какая читается на цвете дня (решение пользователя 2026-11-24)
            color = if (level > 0) readableOn(fill) else c.text400,
        )
    }
}

/**
 * Тепловая карта (решение пользователя): 12 строк — последние 12 месяцев,
 * текущий внизу; 31 столбец — числа месяца. Месяц подписан слева, числа —
 * сверху (каждое пятое: клетки мелкие, и это решено).
 */
@Composable
private fun Heatmap(
    today: LocalDate,
    activity: TrackedActivity,
    daysFlow: (LocalDate, LocalDate) -> Flow<List<SessionEntry>?>,
) {
    val resources = durationTexts()
    val (from, to) = ActivityCalendar.heatmapRange(today)
    val days = activityDays(from, to, activity, daysFlow)
    val levels = remember(days) { days?.let(ActivityCalendar::levels).orEmpty() }
    val color = ActivityPalette.swatch(activity.colorKey).chart
    val months = remember(today) { ActivityCalendar.heatmapMonths(today) }
    // Столбец подписей — по самому широкому месяцу языка: во вьетнамском «Thg 10» в прежние 36 dp
    // не влезало и молча обрезалось до «Thg» — октябрь, ноябрь и декабрь было не различить (2026-11-30)
    val monthNames = stringArrayResource(Res.array.month_short)
    val labelColumn = rememberTextColumn(monthNames, AxisStyle, Dimens.heatmapLabelColumn, Dimens.gapSmall)
    // Боком карта не влезает по высоте — прокрутка
    Column(
        Modifier
            .fillMaxSize()
            .consoleScroll(rememberScrollState())
            .padding(Dimens.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Карта года — график, в белой карточке (решение пользователя 2026-11-24)
        ConsoleCard(contentPadding = PaddingValues(0.dp)) {
        Column(
            Modifier.padding(horizontal = Dimens.gap, vertical = Dimens.gapLarge),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        HeatRow(labelColumn) {
            (1..ActivityCalendar.HEATMAP_DAYS).forEach { day ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (day == 1 || day % HEATMAP_DAY_LABEL_STEP == 0) {
                        Text(
                            Digits.of(day, currentLocale()),
                            style = AxisStyle,
                            color = ConsoleTheme.colors.text600,
                            maxLines = 1,
                            softWrap = false,
                            // Число шире клетки — выходит за неё поровну в обе стороны
                            modifier = Modifier.wrapContentWidth(unbounded = true),
                        )
                    }
                }
            }
        }
        months.forEach { month ->
            HeatRow(labelColumn, label = DateFormatter.monthShort(month, monthNames)) {
                ActivityCalendar.heatmapRow(month, today).forEach { date ->
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(Dimens.heatmapGap / 2),
                    ) {
                        if (date != null) HeatCell(date, levels[date] ?: 0, days?.get(date), color)
                    }
                }
            }
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        Legend(color)
        }
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        Summary(days)
    }
}

/**
 * Строка карты: подпись месяца слева (или пусто) в столбце [labelColumn] — у всех строк один, по самому
 * широкому месяцу — и 31 клетка; шире предела не растёт.
 */
@Composable
private fun HeatRow(labelColumn: Dp, modifier: Modifier = Modifier, label: String? = null, cells: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .widthIn(max = labelColumn + Dimens.heatmapCellMax * ActivityCalendar.HEATMAP_DAYS)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label.orEmpty(),
            style = AxisStyle,
            color = ConsoleTheme.colors.text500,
            maxLines = 1,
            modifier = Modifier.width(labelColumn),
        )
        cells()
    }
}

@Composable
private fun HeatCell(date: LocalDate, level: Int, spent: Duration?, color: Color) {
    val description = dayDescription(date, spent)
    val fill = levelColor(level, color)
    val shade = ConsoleTheme.colors.shadeDeep
    val rim = ConsoleTheme.colors.ledRim
    // Не нажимается (решение пользователя 2026-11-25): точка ~9 dp — не попасть пальцем; день открывает «Месяц»
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { insetDot(center, size.minDimension / 2, fill, shade, rim) }
            .clearAndSetSemantics { contentDescription = description },
    )
}

/** «меньше □□□□ больше». */
@Composable
private fun Legend(color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.heatmapGap)) {
        SectionLabel(stringResource(Res.string.calendar_less), color = ConsoleTheme.colors.text500)
        val shade = ConsoleTheme.colors.shadeDeep
        val rim = ConsoleTheme.colors.ledRim
        (0..ActivityCalendar.MAX_LEVEL).forEach { level ->
            val fill = levelColor(level, color)
            Box(Modifier.size(Dimens.heatmapLegendCell).drawBehind { insetDot(center, size.minDimension / 2, fill, shade, rim) })
        }
        SectionLabel(stringResource(Res.string.calendar_more), color = ConsoleTheme.colors.text500)
    }
}

/** «12 дней · всего 34 ч 10 мин». */
@Composable
private fun Summary(days: Map<LocalDate, Duration>?) {
    if (days == null) return
    // Шильдиком внизу (макет): «8 ДНЕЙ · ВСЕГО 33Ч 59МИН»
    if (days.isEmpty()) {
        val none = stringResource(Res.string.calendar_none)
        TagLabel(none, none, Modifier.fillMaxWidth(), valueHighlighted = false, textAlign = TextAlign.Center)
        return
    }
    val total = DurationFormatter.words(durationTexts(), days.values.fold(Duration.ZERO, Duration::plus))
    // На экране дни коротко — «8д · всего 33ч 59мин», вслух — «8 дней»
    val spoken = stringResource(Res.string.calendar_summary, pluralStringResource(Res.plurals.calendar_days, days.size, days.size), total)
    TagLabel(
        stringResource(Res.string.calendar_summary, pluralStringResource(Res.plurals.days_short, days.size, days.size), total),
        total,
        Modifier.fillMaxWidth().semantics { contentDescription = spoken },
        textAlign = TextAlign.Center,
    )
}

/** Для VoiceOver: «пятница, 9 октября · 2 ч 5 мин» / «… · ничего». */
@Composable
private fun dayDescription(date: LocalDate, spent: Duration?): String = stringResource(
    Res.string.calendar_day_description,
    DateFormatter.dayHeader(date, currentLocale()),
    spent?.let { DurationFormatter.words(durationTexts(), it) } ?: stringResource(Res.string.calendar_day_empty),
)

private val DayNumberStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontSize = 14.sp)
private val AxisStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontSize = 11.sp)
private const val FUTURE_ALPHA = 0.5f

/** Сдвиг кромки дня месяца — как у клеток «Года» (треть радиуса ~4,5 dp). */
private val MONTH_RIM_SHIFT = 1.5.dp

@Composable
private fun dayCellDepth(c: ConsoleColors): Depth = remember(c) {
    c.depth.cell.copy(drops = listOf(Shadow(radius = 0.dp, color = c.ledRim, offset = DpOffset(0.dp, MONTH_RIM_SHIFT))))
}

/** Подпись числа над каждым пятым столбцом (и над первым). */
private const val HEATMAP_DAY_LABEL_STEP = 5

/** Сколько месяцев назад можно пролистать (~10 лет). */
private const val MONTHS_BACK = 120

private const val DAYS_IN_WEEK = 7
