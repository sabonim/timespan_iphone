package com.sabonim.timespan.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.SolidColor

/** Кусок диаграммы: доля 0..1 и цвет (из ActivityPalette.chart). */
data class ChartSlice(val share: Float, val color: Color)

/**
 * Кольцо дня (SPEC.md, «Статистика» → «День»; макет): отдельные толстые куски со
 * скруглёнными углами, каждый залит от светлого оттенка цвета дела к самому цвету,
 * под кольцом мягкая тень. Куски — по часовой стрелке от 12 часов, в середине —
 * [center] («всего за день»). Нарисовано в 200 единицах, как в макете.
 * Собственный Canvas, без библиотек (SPEC.md, «Стек»).
 */
@Composable
fun DonutChart(
    slices: List<ChartSlice>,
    size: Dp,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit = {},
) {
    val c = ConsoleTheme.colors
    val shade = c.donutShade
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val u = this.size.minDimension / DONUT_DESIGN
            val corner = Stroke(DONUT_CORNER * u, join = StrokeJoin.Round)
            val pieces = donutArcs(slices.map { it.share }).map { arc ->
                piece(arc, u) to slices[arc.index].color
            }
            // Тень: тот же рисунок ниже и прозрачнее (в макете — drop-shadow 0 4px)
            pieces.forEach { (path, _) ->
                translate(top = SHADE_DROP * u) {
                    drawPath(path, shade.copy(alpha = shade.alpha / 2))
                    drawPath(path, shade.copy(alpha = shade.alpha / 2), style = corner)
                }
            }
            pieces.forEach { (path, color) ->
                val box = path.getBounds()
                val fill = Brush.linearGradient(listOf(lerp(color, Color.White, c.donutLight), lerp(color, Color.Black, c.donutDeep)), box.topLeft, box.bottomRight)
                drawPath(path, fill)
                drawPath(path, fill, style = corner)
            }
        }
        // Середина — не шире дырки кольца: немецкое «22 Std.» крупным шрифтом наезжало на кольцо;
        // текст, которому тесно, сам уменьшает шрифт (autoSize)
        Box(Modifier.widthIn(max = size * (DONUT_HOLE_TEXT / DONUT_DESIGN)), contentAlignment = Alignment.Center) { center() }
    }
}

/** Кусок кольца: какой из долей ([index]) и где он, в радианах от 12 часов по часовой. */
internal data class DonutArc(val index: Int, val from: Float, val to: Float) {
    /** Кусок на весь круг — одно дело за сутки (например, весь день «Отдых»). */
    val isWholeRing: Boolean get() = to - from >= FULL_RAD - WHOLE_EPS
}

/**
 * Где на кольце лежат куски. Кусок не длиннее зазора не нарисовать — такие дела
 * (5 минут за сутки) на кольце не показываем, а остальные делят весь круг: иначе на
 * месте выброшенного оставалась дыра (замечание пользователя: «разрыв 2 ноября»).
 * В итогах под кольцом они есть. Отдельно от рисования — чтобы проверять тестом.
 */
internal fun donutArcs(shares: List<Float>): List<DonutArc> {
    val fullGap = DONUT_GAP / DONUT_OUTER
    val positive = shares.withIndex().filter { it.value > 0f }
    val shown = if (positive.size > 1) positive.filter { it.value * FULL_RAD > fullGap } else positive
    val sum = shown.sumOf { it.value.toDouble() }.toFloat()
    // Зазор между кусками — только если кусков больше одного, иначе кольцо разорвалось бы
    val gap = if (shown.size > 1) fullGap else 0f
    var at = -gap / 2
    return shown.map { (index, share) ->
        val length = share / sum * FULL_RAD
        val from = at + gap / 2
        val to = maxOf(at + length - gap / 2, from + MIN_PIECE)
        at += length
        DonutArc(index, from, to)
    }
}

private fun DrawScope.piece(arc: DonutArc, u: Float): Path {
    val outer = DONUT_OUTER * u
    val inner = DONUT_INNER * u
    // Дуга на 360° у Path.arcTo вырождается в точку (угол берётся по модулю 360) —
    // вместо замкнутого кольца оставался один скруглённый уголок у 12 часов
    // (замечание пользователя 2026-12-12). Целое кольцо — две окружности с дыркой.
    if (arc.isWholeRing) {
        return Path().apply {
            fillType = PathFillType.EvenOdd
            addOval(Rect(center, outer))
            addOval(Rect(center, inner))
        }
    }
    val from = arc.from
    val to = arc.to
    val degFrom = Math.toDegrees(from.toDouble()).toFloat() - QUARTER_DEG
    val sweep = Math.toDegrees((to - from).toDouble()).toFloat()
    return Path().apply {
        arcTo(Rect(center, outer), degFrom, sweep, forceMoveTo = true)
        arcTo(Rect(center, inner), degFrom + sweep, -sweep, forceMoveTo = false)
        close()
    }
}

/**
 * Куски полосы суток — как заливка столбиков «Сводки» (решение пользователя 2026-11-24: «нравятся
 * серые панели со столбцами цветными»): цвет дела, сверху светлее на эту долю.
 */
private const val BAR_TOP_LIGHT = 0.3f

private const val DONUT_DESIGN = 200f
private const val DONUT_OUTER = 87f
private const val DONUT_INNER = 73f
private const val DONUT_GAP = 6f
private const val DONUT_CORNER = 6f

/** Ширина текста в середине: дырка (2 × ([DONUT_INNER] − [DONUT_CORNER] / 2) = 140) с полями. */
private const val DONUT_HOLE_TEXT = 128f
private const val SHADE_DROP = 3f
private const val MIN_PIECE = 0.004f
private const val FULL_RAD = (2 * Math.PI).toFloat()
private const val WHOLE_EPS = 1e-4f
private const val QUARTER_DEG = 90f

/** Кусок полосы на своём месте: [from]..[to] — доли ширины, 0..1. */
data class BarPiece(val from: Float, val to: Float, val color: Color)

/**
 * Полоса суток (SPEC.md, «Статистика» → «Неделя» и «Месяц»: шкала 0–24 ч): вогнутый желобок, куски
 * дел на своих местах цветом дела, сверху светлее — как столбики «Сводки» (решение пользователя
 * 2026-11-24, раньше — плоские светлые куски под тенью желобка). Соседние куски встык, без
 * скруглений и зазоров (решение пользователя 2026-11-18). Края кусков — по целым пикселям: иначе
 * на стыке сглаживание просвечивает желобком светлой чертой.
 */
@Composable
fun PlacedBar(pieces: List<BarPiece>, height: Dp, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    Canvas(modifier.height(height).console(CircleShape, SolidColor(c.slot), c.depth.bar)) {
        val radius = CornerRadius(this.size.height / 2, this.size.height / 2)
        clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, this@Canvas.size), radius)) }) {
            val width = this.size.width
            // Время идёт от начала строки: справа налево — от правого края, как подписи шкалы
            mirroredInRtl {
            pieces.forEach { piece ->
                val left = (piece.from * width).roundToInt()
                val right = (piece.to * width).roundToInt()
                if (right > left) {
                    drawRect(
                        Brush.verticalGradient(listOf(lerp(piece.color, Color.White, BAR_TOP_LIGHT), piece.color)),
                        topLeft = Offset(left.toFloat(), 0f),
                        size = Size((right - left).toFloat(), this.size.height),
                    )
                }
            }
            }
        }
    }
}
