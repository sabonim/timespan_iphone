package com.sabonim.timespan.core.ui.components

import kotlin.time.Duration.Companion.hours
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.resources.*
import androidx.compose.ui.text.TextStyle
import com.sabonim.timespan.core.ui.theme.AppText
import androidx.compose.foundation.layout.ColumnScope
import com.sabonim.timespan.core.time.DurationTexts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.domain.stats.ActivityCalendar
import com.sabonim.timespan.domain.stats.PeriodChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.time.Duration
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

/**
 * Общие детали статистики «как у меня идёт» (эскизы — design/mockups/stats-new): стрелка
 * сравнения с прошлым периодом, плитки с числами, столбики, часы суток, шкала. Экраны берут их отсюда.
 */

/**
 * Стрелка сравнения с прошлым периодом: «▲ 4ч», «▼ 2ч», «=», «НОВОЕ». Вверх — зелёная, вниз —
 * красная, «НОВОЕ» — голубое, каждая в скруглённой рамке с бледным фоном того же цвета
 * (решение пользователя 2026-11-24, вариант А; раньше вверх — янтарная, вниз — серая, без рамки).
 * «=» — жёлтое, в такой же рамке (решение пользователя 2026-11-25; раньше серым, без рамки).
 */
@Composable
fun ChangeMark(change: PeriodChange, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    val resources = durationTexts()
    val up = change is PeriodChange.More
    // Рамка и фон — цвет полосок дел; текст — тот же, в светлой теме темнее (контраст)
    val (frame, color) = when (change) {
        is PeriodChange.More -> c.changeUp to c.changeUpText
        is PeriodChange.Less -> c.changeDown to c.changeDownText
        PeriodChange.New -> c.changeNew to c.changeNewText
        PeriodChange.Same -> c.changeSame to c.changeSameText
    }
    val shape = RoundedCornerShape(percent = 50)
    val framed = Modifier
        .clip(shape)
        .background(frame.copy(alpha = CHANGE_FILL_ALPHA))
        .border(Dimens.borderThin, frame, shape)
        .padding(start = CHANGE_PAD_START, end = CHANGE_PAD_END, top = Dimens.borderThin, bottom = Dimens.borderThin)
    val text = when (change) {
        // Вслух — changeSpoken, с точкой у тайского «ชม.»
        is PeriodChange.More -> DurationFormatter.mono(DurationFormatter.words(resources, rounded(change.by)), currentLocale())
        is PeriodChange.Less -> DurationFormatter.mono(DurationFormatter.words(resources, rounded(change.by)), currentLocale())
        PeriodChange.Same -> stringResource(Res.string.change_same)
        PeriodChange.New -> plate(stringResource(Res.string.change_new))
    }
    val spoken = changeSpoken(change, resources)
    Row(
        modifier
            .clearAndSetSemantics { contentDescription = spoken }
            .then(framed),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CHANGE_ARROW_GAP),
    ) {
        if (change is PeriodChange.More || change is PeriodChange.Less) {
            // Треугольник клавиши «пуск», залитый и повёрнутый вверх или вниз (решения пользователя 2026-11-23 и 24)
            Icon(
                painterResource(Res.drawable.ic_change_arrow),
                contentDescription = null,
                modifier = Modifier.size(CHANGE_ARROW).rotate(if (up) ARROW_UP else ARROW_DOWN),
                tint = color,
            )
        }
        Text(text, style = ChangeStyle, color = color, maxLines = 1, softWrap = false)
    }
}

/** Стрелка словами — для TalkBack: «больше на 4ч», «меньше на 2ч», «столько же», «раньше не было». */
@Composable
fun changeSpoken(change: PeriodChange, resources: DurationTexts = durationTexts()): String = when (change) {
    is PeriodChange.More -> stringResource(Res.string.change_more_spoken, DurationFormatter.words(resources, change.by))
    is PeriodChange.Less -> stringResource(Res.string.change_less_spoken, DurationFormatter.words(resources, change.by))
    PeriodChange.Same -> stringResource(Res.string.change_same_spoken)
    PeriodChange.New -> stringResource(Res.string.change_new_spoken)
}

/** У стрелки большая разница — целыми часами («▲ 11ч», а не «▲ 10ч 36мин»): место рядом с итогом узкое. Вслух — точно. */
private fun rounded(by: Duration): Duration =
    if (by < ROUND_FROM) by else ((by.toMinutes() + MINUTES_IN_HOUR / 2) / MINUTES_IN_HOUR).hours

private val ROUND_FROM: Duration = (10).hours
private const val MINUTES_IN_HOUR = 60L
private val ChangeStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontSize = 12.sp)
// Сам треугольник занимает чуть больше половины значка (поля — как у клавиши «пуск»), поэтому зазор до числа мал
private val CHANGE_ARROW = 14.dp
private val CHANGE_ARROW_GAP = 2.dp
private const val ARROW_UP = -90f
private const val ARROW_DOWN = 90f
// Фон рамки — бледный цвет пометки; поля — у стрелки меньше: сам треугольник с пустыми краями
private const val CHANGE_FILL_ALPHA = 0.15f
private val CHANGE_PAD_START = 4.dp
private val CHANGE_PAD_END = 7.dp

// ---------- Плитки с числами ----------

/** Число с подписью: «ВСЕГО / 214ч 30мин»; [extra] — строка под числом (сравнение с прошлым). */
/** [hint] — как считается число: облачко по нажатию на плитку (решение пользователя 2026-11-25, «Сводка»). */
data class StatTile(val label: String, val value: String, val extra: (@Composable () -> Unit)? = null, val hint: String? = null)

/**
 * Панель для чисел и списков (решение пользователя 2026-11-24, вариант Б разбора): утопленная
 * серая с винтами внизу; графики — в белых выпуклых карточках (ConsoleCard). Одно правило на всю статистику.
 */
@Composable
fun NumbersPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.cardPad, vertical = Dimens.gapSmall),
    content: @Composable ColumnScope.() -> Unit,
) {
    InsetPanel(modifier.fillMaxWidth(), screwsBelow = true) {
        // Снизу — место под винты
        Column(Modifier.fillMaxWidth().padding(contentPadding).padding(bottom = Dimens.gapLarge), content = content)
    }
}

/**
 * Плитки с числами в утопленной панели ([NumbersPanel]) по [columns] в ряд, через тонкие черты (эскиз «Сводка»):
 * подпись-бирка сверху, под ней значение моноширинным.
 */
@Composable
fun StatTiles(tiles: List<StatTile>, columns: Int, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    NumbersPanel(modifier, contentPadding = PaddingValues(0.dp)) {
        tiles.chunked(columns).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) RowLine(Modifier.padding(horizontal = Dimens.cardPad))
            Row(Modifier.height(IntrinsicSize.Min)) {
                row.forEachIndexed { i, tile ->
                    if (i > 0) {
                        Box(
                            Modifier
                                .padding(vertical = Dimens.gap)
                                .width(Dimens.borderThin)
                                .fillMaxHeight()
                                .background(c.lineSoft),
                        )
                    }
                    var hintShown by remember(tile.hint) { mutableStateOf(false) }
                    // Облачко — снаружи столбца: внутри него spacedBy добавлял отступ, и плитка подрастала
                    Box(Modifier.weight(1f)) {
                        if (hintShown && tile.hint != null) HintBubble(tile.hint, TILE_HINT_SHOWN_MS, spoken = true) { hintShown = false }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {}
                                .then(
                                    if (tile.hint == null) {
                                        Modifier
                                    } else {
                                        Modifier.clickable(onClickLabel = stringResource(Res.string.stats_how_counted), role = Role.Button) { hintShown = !hintShown }
                                    },
                                )
                                .padding(horizontal = Dimens.cardPad, vertical = Dimens.gap + Dimens.gapSmall),
                            verticalArrangement = Arrangement.spacedBy(Dimens.gapSmall),
                        ) {
                            TagLabel(tile.label, tile.label, valueHighlighted = false)
                            Text(
                                DurationFormatter.mono(tile.value, currentLocale()),
                                Modifier.semantics { contentDescription = tile.value },
                                style = TileValueStyle,
                                color = c.text100,
                                maxLines = 1,
                                // Не влезло и самым мелким — многоточие: без него вторая половина («45 นาที»)
                                // пропадала молча, и «7 ชม.» читалось как всё значение (тайский, 360 dp, 2026-11-28)
                                overflow = TextOverflow.Ellipsis,
                                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = TileValueStyle.fontSize),
                            )
                            tile.extra?.invoke()
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- Столбики ----------

/**
 * Столбик: [share] — доля высоты (0..1), [label] — подпись снизу (пусто — без подписи),
 * [top] — над столбиком (у самого высокого), [value] — значение, которое встаёт над столбиком по
 * нажатию, [spoken] — для TalkBack: «пн · 35мин». [beforeHistory] — записей тогда ещё не было:
 * пунктирный контур вместо желобка, чтобы не читалось как «ноль часов».
 */
data class BarColumn(
    val share: Float,
    val label: String,
    val spoken: String,
    val top: String = "",
    val highlighted: Boolean = false,
    val value: String = "",
    val beforeHistory: Boolean = false,
)

/**
 * Столбики-«фейдеры» (эскиз «Сводка»: по неделям, по дням недели): вогнутый желобок и
 * заливка снизу цветом [color], все столбики одинаково яркие (решение пользователя 2026-11-25: прошлые недели
 * были бледнее текущей). Выделенный столбик подписан янтарным. Нажатие на столбик — его значение сверху
 * вместо подписи самого высокого (решение пользователя 2026-11-24: в «По неделям» не было чисел).
 */
@Composable
fun VerticalBars(columns: List<BarColumn>, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    var picked by remember(columns.size) { mutableStateOf<Int?>(null) }
    val showTop = columns.any { it.top.isNotEmpty() || it.value.isNotEmpty() }
    Row(modifier.fillMaxWidth()) {
        columns.forEachIndexed { i, column ->
            val pickable = column.value.isNotEmpty()
            Column(
                Modifier
                    .weight(1f)
                    .then(if (pickable) Modifier.clickable(role = Role.Button) { picked = if (picked == i) null else i } else Modifier)
                    .clearAndSetSemantics { contentDescription = column.spoken },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.gapSmall + Dimens.borderThin),
            ) {
                // Подпись шире столбца (значение над самым высоким) — выходит за него поровну в обе стороны
                if (showTop) {
                    val top = when (picked) {
                        null -> column.top
                        i -> column.value
                        else -> ""
                    }
                    Text(
                        DurationFormatter.mono(top, currentLocale()),
                        style = BarLabelStyle,
                        color = c.amberText,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.wrapContentWidth(unbounded = true),
                    )
                }
                val fill = color
                if (column.beforeHistory) {
                    val dash = c.text700
                    Canvas(Modifier.width(BAR_WIDTH).height(height)) {
                        val stroke = BAR_DASH_STROKE.toPx()
                        drawRoundRect(
                            dash,
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = Size(size.width - stroke, size.height - stroke),
                            cornerRadius = CornerRadius(size.width / 2, size.width / 2),
                            style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(BAR_DASH.toPx(), BAR_DASH.toPx()))),
                        )
                    }
                } else {
                    Canvas(
                        Modifier
                            .width(BAR_WIDTH)
                            .height(height)
                            .console(CircleShape, SolidColor(c.slot), c.depth.bar),
                    ) {
                        val radius = CornerRadius(size.width / 2, size.width / 2)
                        // Заливка не короче кружка: иначе малое значение — невидимая щель
                        val filled = (size.height * column.share.coerceIn(0f, 1f)).coerceAtLeast(if (column.share > 0f) size.width else 0f)
                        if (filled > 0f) {
                            drawRoundRect(
                                Brush.verticalGradient(listOf(lerp(fill, Color.White, BAR_TOP_LIGHT), fill), startY = size.height - filled, endY = size.height),
                                topLeft = Offset(0f, size.height - filled),
                                size = Size(size.width, filled),
                                cornerRadius = radius,
                            )
                        }
                    }
                }
                Text(
                    plate(column.label),
                    style = BarLabelStyle,
                    color = if (column.highlighted || picked == i) c.amberText else c.text500,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                )
            }
        }
    }
}

// ---------- Часы суток ----------

/**
 * 24 вдавленных кружка — часы суток: чем гуще цвет, тем больше времени приходится на этот час
 * ([levels] — 0..[ActivityCalendar.MAX_LEVEL], как клетки календаря), под ними шкала «0 · 6 · 12 · 18 · 24».
 */
@Composable
fun HourDots(levels: List<Int>, color: Color, modifier: Modifier = Modifier) {
    val shade = ConsoleTheme.colors.shadeDeep
    val rim = ConsoleTheme.colors.ledRim
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.gapSmall + Dimens.borderThin)) {
        Row(Modifier.fillMaxWidth()) {
            levels.forEach { level ->
                val fill = levelColor(level, color)
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .padding(HOUR_DOT_GAP)
                        .drawBehind { insetDot(center, size.minDimension / 2, fill, shade, rim) },
                )
            }
        }
        val locale = currentLocale()
        AxisMarks(HOUR_MARKS.map { DateFormatter.hourMark(it, locale) }, Modifier.fillMaxWidth())
    }
}

/**
 * Цвет уровня: 0 — серая погасшая точка, как в часах «Точки» (решение пользователя),
 * дальше цвет дела всё гуще в смеси с фоном (макет, calFill). Общий для календаря и часов суток.
 */
@Composable
fun levelColor(level: Int, color: Color): Color {
    val c = ConsoleTheme.colors
    return if (level == 0) c.ledOff else lerp(c.tintBase, color, LEVEL_MIX[level - 1])
}

/**
 * Подписи шкалы через равные промежутки от края до края; каждая — по центру своего места. Не помещаются
 * рядом (между соседями меньше [Dimens.gap]) — остаются только крайние: корейское «오후 10:00 · 오전 4:00 ·
 * 오전 10:00» на 360 dp налезало друг на друга (снимки 2026-11-28).
 */
@Composable
fun AxisMarks(labels: List<String>, modifier: Modifier = Modifier) {
    Layout(
        content = { labels.forEach { Text(it, style = AxisStyle, color = ConsoleTheme.colors.text600, maxLines = 1) } },
        modifier = modifier,
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val xs = placeables.mapIndexed { index, placeable ->
            val center = if (placeables.size > 1) width * index / (placeables.size - 1).toFloat() else width / 2f
            (center - placeable.width / 2f).roundToInt().coerceIn(0, (width - placeable.width).coerceAtLeast(0))
        }
        val gap = Dimens.gap.roundToPx()
        val crowded = (1 until placeables.size).any { xs[it - 1] + placeables[it - 1].width + gap > xs[it] }
        val shown = if (crowded && placeables.size > 2) setOf(0, placeables.lastIndex) else placeables.indices.toSet()
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                // placeRelative: при письме справа налево «0» — у правого края, как кружки часов над шкалой
                if (index in shown) placeable.placeRelative(xs[index], 0)
            }
        }
    }
}

/**
 * Ширина столбца под надписи [texts] — по самой широкой (плюс [gap]), не уже [min]. Так считаются все
 * столбцы, где длина надписи зависит от языка: итоги дня («21 h 47 min»), дни («10일 (화)»), время в ленте
 * («오후 11:40», «11:40 PM» — в прежние 52 dp влезали только цифры, 2026-11-28).
 */
@Composable
fun rememberTextColumn(texts: List<String>, style: TextStyle, min: Dp, gap: Dp = 0.dp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, density, min, gap) {
        val widest = texts.maxOfOrNull { with(density) { measurer.measure(it, style, softWrap = false).size.width.toDp() } }
        if (widest == null) min else maxOf(min, widest + gap)
    }
}

/** Столбец дней «пн, 5» у полос «Недели», «Месяца» и «Сна» — по самой широкой надписи недели. */
@Composable
fun rememberDayLabelColumn(): Dp {
    val locale = currentLocale()
    val week = remember(locale) { (0L until DAYS_IN_WEEK).map { DateFormatter.weekdayAndDay(WIDE_DAYS.plusDays(it), locale) } }
    return rememberTextColumn(week, AxisStyle, Dimens.dayLabelColumn, Dimens.gapSmall)
}

/** Неделя с двузначными числами — самые широкие подписи дней. */
private val WIDE_DAYS: LocalDate = LocalDate(2026, 11, 23)
private const val DAYS_IN_WEEK = 7L

/**
 * Цвет цифры на заливке [fill]: белый или тёмный — какой контрастнее (решение пользователя
 * 2026-11-24: белые цифры на светлых кружках календаря не читались, контраст 1,3–2,2 к 1).
 */
fun readableOn(fill: Color): Color {
    val light = contrast(fill, Color.White)
    val dark = contrast(fill, DARK_DIGIT)
    return if (light >= dark) Color.White else DARK_DIGIT
}

/** Контраст по WCAG: (светлее + 0,05) / (темнее + 0,05). */
private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + CONTRAST_OFFSET) / (minOf(la, lb) + CONTRAST_OFFSET)
}

private const val CONTRAST_OFFSET = 0.05f

/** Тёмная цифра на светлой заливке — почти чёрная с синевой, как текст светлой темы. */
private val DARK_DIGIT = Color(0xFF1F2430)

/** Подписи дней и часов на шкалах (f-mono макета), крупнее 9–10 px — читаются на телефоне. */
val AxisStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontSize = 12.sp)

/** Пояснение к числу висит дольше подписи клавиши: его читают. */
private const val TILE_HINT_SHOWN_MS = 6_000L

private val TileValueStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontWeight = FontWeight.Light, fontSize = 21.sp, fontFeatureSettings = "tnum")
private val BarLabelStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontSize = 11.sp)
private val BAR_WIDTH = 14.dp
private val BAR_DASH = 3.dp
private val BAR_DASH_STROKE = 1.dp
private const val BAR_TOP_LIGHT = 0.3f
private val HOUR_DOT_GAP = 1.5.dp
private val HOUR_MARKS = listOf(0, 6, 12, 18, 24)
private val LEVEL_MIX = listOf(0.35f, 0.55f, 0.75f, 1f)

