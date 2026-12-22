package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.core.time.isZero
import kotlin.time.Duration
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.components.LeftToRight
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.foundation.background
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.components.ClockText
import com.sabonim.timespan.core.ui.components.DotBar
import com.sabonim.timespan.core.ui.components.DotMatrixClock
import com.sabonim.timespan.core.ui.components.DrumClock
import com.sabonim.timespan.core.ui.components.FitInside
import com.sabonim.timespan.core.ui.components.FlipClock
import com.sabonim.timespan.core.ui.components.GlowRing
import com.sabonim.timespan.core.ui.components.console
import com.sabonim.timespan.core.ui.components.digitalStyle
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.data.settings.PomodoroFace
import kotlin.math.ceil

/** Точки, барабаны и листочки — во всю ширину, а не в квадрате кольца. */
val PomodoroFace.isWide: Boolean get() = this == PomodoroFace.DOTS || this == PomodoroFace.DRUMS || this == PomodoroFace.FLIP

/** Песочные часы высокие — картинка под ними не помещается (в макете её нет). */
val PomodoroFace.showsPicture: Boolean get() = this != PomodoroFace.HOURGLASS

/**
 * Циферблат помодоро по макету пользователя: кольцо, песочные часы «минимал», кубики,
 * точки, барабаны, перекидные (точки, барабаны, листочки и кольцо — общие с таймером
 * главного экрана, `ClockFaces.kt`). Песочные часы и кубики — без цифр. Всё рисуется в
 * размере макета и в образце настроек уменьшается целиком (FitInside). [sample] — образец:
 * шкала кольца не крутится (GlowRing).
 */
@Composable
fun PomodoroFaceView(face: PomodoroFace, remaining: Duration, length: Duration, modifier: Modifier = Modifier, sample: Boolean = false) {
    val left = if (length.isZero) 0f else (remaining.inWholeMilliseconds.toFloat() / length.inWholeMilliseconds).coerceIn(0f, 1f)
    val locale = currentLocale()
    val groups = ClockText.pomodoroGroups(remaining, locale)
    // VoiceOver у любого вида слышит, сколько осталось (у песочных часов и кубиков цифр нет)
    val modifier = modifier.clearAndSetSemantics { contentDescription = DurationFormatter.countdown(remaining, locale) }
    // Цифры, кубики и полоса точек — слева направо при любом языке (Bidi.kt)
    LeftToRight { when (face) {
        // Дуга — сколько осталось (макет): от «12» по часовой, убывает
        PomodoroFace.ARC -> GlowRing(left, modifier, spinning = !sample) {
            Text(
                DurationFormatter.countdown(remaining, locale),
                style = digitalStyle(Dimens.pomodoroRingDigits),
                color = ConsoleTheme.colors.text100,
                maxLines = 1,
            )
        }
        PomodoroFace.HOURGLASS -> FitInside(modifier) { Hourglass(left) }
        PomodoroFace.GRID -> FitInside(modifier) { Cubes(remaining, length) }
        PomodoroFace.DOTS -> DotMatrixClock(ClockText.pomodoroDots(remaining, locale), DotBar.remaining(remaining, length), modifier)
        PomodoroFace.DRUMS -> DrumClock(groups, countingDown = true, modifier)
        PomodoroFace.FLIP -> FlipClock(groups, modifier)
    } }
}

// ---------- Кубики ----------

/**
 * Кубики (макет): клетка — минута фазы (25 минут — 25 клеток по 5 в ряд, дольше
 * 30 минут — по 10). Горят янтарём, прошедшие гаснут слева направо, сверху вниз —
 * остаётся ямка; текущая гаснет постепенно.
 */
@Composable
private fun Cubes(remaining: Duration, length: Duration) {
    val c = ConsoleTheme.colors
    val cells = ceil(length.inWholeMilliseconds / MINUTE_MS).toInt().coerceAtLeast(1)
    val columns = if (cells <= GRID_SMALL) GRID_COLUMNS_SMALL else GRID_COLUMNS_LARGE
    val per = length.inWholeMilliseconds.toFloat() / cells
    val gone = (length - remaining).inWholeMilliseconds.toFloat()
    val shape = RoundedCornerShape(Dimens.cubeCorner)
    val amber = Brush.verticalGradient(listOf(c.amber300, c.amber500))
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.cubeGap)) {
        (0 until cells).chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.cubeGap)) {
                row.forEach { i ->
                    val lit = if (per == 0f) 0f else (1f - (gone - i * per) / per).coerceIn(0f, 1f)
                    Box(Modifier.size(Dimens.cube).console(shape, SolidColor(c.pressed), c.depth.cell)) {
                        if (lit > 0f) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .alpha(lit)
                                    .console(shape, amber, c.depth.cube),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------- Песочные часы ----------

/**
 * Песочные часы «минимал» (макет): две колбы-капли, вдавленные в поверхность, в
 * тонкой рамке (у каждой колбы сверху тень, снизу свет). Песок сверху ровный и
 * опускается, внизу растёт пологая горка, между ними — струйка. [left] — доля
 * оставшегося. Числа — в единицах рисунка макета (220 × 300).
 */
@Composable
private fun Hourglass(left: Float) {
    val c = ConsoleTheme.colors
    val gone = 1f - left
    Box(
        Modifier
            .width(Dimens.hourglassWidth)
            .aspectRatio(GLASS_W / GLASS_H)
            .drawBehind {
                val k = size.width / GLASS_W
                // Рамка — обводка шире колбы, внутреннюю половину закрывает заливка
                drawPath(
                    glass(k),
                    Brush.verticalGradient(
                        0f to c.frameTop, FRAME_SPLIT to c.frameBottom, FRAME_SPLIT to c.frameTop, 1f to c.frameBottom,
                        startY = FRAME_TOP * k, endY = FRAME_BOTTOM * k,
                    ),
                    style = Stroke(FRAME_STROKE * k, join = StrokeJoin.Round),
                )
            },
    ) {
        Canvas(
            Modifier
                .matchParentSize()
                .clip(GlassShape)
                .background(c.well),
        ) {
            val k = size.width / GLASS_W
            val sand = { top: Float, bottom: Float -> Brush.verticalGradient(listOf(c.amber300, c.amber500), startY = top * k, endY = bottom * k) }
            // Сверху: ровная поверхность с лёгким прогибом опускается к горлышку
            val ny = SAND_TOP + gone * SAND_TOP_FALL
            drawPath(
                Path().apply {
                    moveTo(SAND_L * k, ny * k)
                    quadraticTo(CENTER * k, (ny + SAND_SAG) * k, SAND_R * k, ny * k)
                    lineTo(SAND_R * k, NECK_BELOW * k)
                    lineTo(SAND_L * k, NECK_BELOW * k)
                    close()
                },
                sand(ny, NECK_BELOW),
            )
            // Снизу: края поднимаются, вершина горки — быстрее
            val nb = HILL_EDGE - gone * HILL_EDGE_RISE
            val np = nb - HILL_PEAK - gone * HILL_PEAK_RISE
            drawPath(
                Path().apply {
                    moveTo(SAND_L * k, BOTTOM * k)
                    lineTo(SAND_L * k, nb * k)
                    cubicTo(80 * k, nb * k, 92 * k, np * k, CENTER * k, np * k)
                    cubicTo(128 * k, np * k, 140 * k, nb * k, SAND_R * k, nb * k)
                    lineTo(SAND_R * k, BOTTOM * k)
                    close()
                },
                sand(np, BOTTOM),
            )
            // Струйка — пока песок сыплется: только от горлышка до вершины горки, у горлышка шириной
            // с него и сужается книзу (решение пользователя 2026-11-24; раньше — тонкая линия, а
            // сверху к горлышку шла ещё воронка-треугольник)
            if (left > 0f && left < 1f) {
                drawPath(
                    Path().apply {
                        moveTo((CENTER - NECK_HALF) * k, NECK * k)
                        lineTo((CENTER + NECK_HALF) * k, NECK * k)
                        lineTo((CENTER + STREAM / 2) * k, np * k)
                        lineTo((CENTER - STREAM / 2) * k, np * k)
                        close()
                    },
                    c.amber500,
                )
            }
        }
        // Тень внутрь — поверх песка, как в макете
        val depth = c.depth.glass
        Box(depth.insets.fold(Modifier.matchParentSize()) { m, s -> m.innerShadow(GlassShape, s) })
    }
}

/** Контур колб из макета (GLASS в app_real.html), в единицах рисунка 220 × 300. */
private val GlassPath: Path = PathParser().parsePathString(
    "M113 150 C120 130, 170 104, 170 62 C170 32, 146 18, 110 18 C74 18, 50 32, 50 62 " +
        "C50 104, 100 130, 107 150 C100 170, 50 196, 50 240 C50 270, 74 284, 110 284 " +
        "C146 284, 170 270, 170 240 C170 196, 120 170, 113 150 Z",
).toPath()

private fun glass(k: Float): Path = Path().apply {
    addPath(GlassPath)
    transform(Matrix().apply { scale(k, k) })
}

private val GlassShape = GenericShape { size, _ -> addPath(glass(size.width / GLASS_W)) }

private const val GLASS_W = 220f
private const val GLASS_H = 300f
private const val CENTER = 110f
private const val NECK = 150f
private const val NECK_BELOW = 152f
private const val BOTTOM = 290f
private const val SAND_L = 40f
private const val SAND_R = 180f

/** Песок сверху: от 62 до 148 за фазу, прогиб 4. */
private const val SAND_TOP = 62f
private const val SAND_TOP_FALL = 86f
private const val SAND_SAG = 4f

/** Горка снизу: края от 282 поднимаются на 24, вершина выше краёв на 3 + 36 к концу. */
private const val HILL_EDGE = 282f
private const val HILL_EDGE_RISE = 24f
private const val HILL_PEAK = 3f
private const val HILL_PEAK_RISE = 36f
private const val STREAM = 1.2f

/** Полуширина горлышка (113 − 107 = 6) — струйка у горлышка той же ширины. */
private const val NECK_HALF = 3f


/** Рамка: обводка 7,5; градиент от 18 до 284, на горлышке (≈ 0,496) начинается заново. */
private const val FRAME_STROKE = 7.5f
private const val FRAME_TOP = 18f
private const val FRAME_BOTTOM = 284f
private const val FRAME_SPLIT = 0.496f

private const val MINUTE_MS = 60_000f
private const val GRID_SMALL = 30
private const val GRID_COLUMNS_SMALL = 5
private const val GRID_COLUMNS_LARGE = 10
