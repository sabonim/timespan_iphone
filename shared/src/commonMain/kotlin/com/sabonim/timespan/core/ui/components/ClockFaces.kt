package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.ui.isRtl
import com.sabonim.timespan.core.ui.theme.AppText
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.EaseOutQuart
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import kotlin.math.sin
import kotlin.math.cos
import com.sabonim.timespan.core.ui.windowShortSideDp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.sabonim.timespan.core.time.Digits
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.theme.ConsoleColors
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.tracking
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.core.ui.theme.PlayFamily
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Часы из макета пользователя — общие для таймера главного экрана и помодоро
 * (решение пользователя: единообразно). Правила — `ClockRules.kt`, цвета —
 * [ConsoleTheme], размеры — [Dimens]. Время приходит готовыми строками
 * (DurationFormatter), часы только рисуют.
 */

// ---------- Утопленная панель ----------

/**
 * Утопленная панель с винтами (макет: рамка-градиент 1 dp и дно с тенью внутрь).
 * Винты сверху (часы из точек) или снизу ([screwsBelow]: «чч:мм:сс»), как в макете.
 */
@Composable
fun InsetPanel(
    modifier: Modifier = Modifier,
    screws: Boolean = true,
    screwsBelow: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = ConsoleTheme.colors
    val outer = RoundedCornerShape(Dimens.panelCorner)
    val inner = RoundedCornerShape(Dimens.panelCorner - FRAME)
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(c.frameTop, c.frameBottom)), outer)
            .padding(FRAME)
            .background(c.well, inner)
            .innerShadow(inner, Shadow(radius = 10.dp, color = c.shadeDeep, offset = DpOffset(0.dp, 2.dp)))
            .innerShadow(inner, Shadow(radius = 2.dp, color = c.shadeSoft, offset = DpOffset(0.dp, 1.dp))),
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (screws) {
            Screw(Modifier.align(if (screwsBelow) Alignment.BottomStart else Alignment.TopStart).padding(Dimens.screwInset))
            Screw(Modifier.align(if (screwsBelow) Alignment.BottomEnd else Alignment.TopEnd).padding(Dimens.screwInset))
        }
    }
}

/** Винт: утопленная точка со шлицем под 45°. */
@Composable
private fun Screw(modifier: Modifier) {
    val c = ConsoleTheme.colors
    Canvas(
        modifier
            .size(Dimens.screw)
            .background(c.well, CircleShape)
            .innerShadow(CircleShape, Shadow(radius = 1.dp, color = c.shadeDeep, offset = DpOffset(0.dp, 1.dp))),
    ) {
        val r = size.minDimension / 2 * SQRT_HALF
        drawLine(c.screwLine, center + Offset(-r, r), center + Offset(r, -r), strokeWidth = 1.dp.toPx())
    }
}

// ---------- Лампочки ----------

private fun DrawScope.ledOff(at: Offset, r: Float, c: ConsoleColors) = insetDot(at, r, c.ledOff, c.shadeDeep, c.ledRim)

/**
 * Вдавленный кружок, как погасшая лампочка «Точек»: заливка [fill] и тень сверху
 * внутри, снизу — светлая кромка [rim]. Им же — клетки года в календаре (решение пользователя:
 * цвет дела лежит под той же тенью; кромка — с 2026-11-28); дни месяца крупнее — у них ямка `ConsoleDepth.cell`.
 */
fun DrawScope.insetDot(at: Offset, r: Float, fill: Color, shade: Color, rim: Color = Color.Transparent) {
    // Кромка — тот же кружок, сдвинутый вниз; видна только полумесяцем из-под него
    drawCircle(rim, r, at + Offset(0f, r * LED_RIM_SHIFT))
    drawCircle(fill, r, at)
    drawCircle(Brush.verticalGradient(0f to shade, LED_SHADE to Color.Transparent, startY = at.y - r, endY = at.y + r), r, at)
}

private fun DrawScope.ledLit(at: Offset, r: Float, c: ConsoleColors) {
    drawCircle(Brush.radialGradient(listOf(c.amberGlow, Color.Transparent), at, r * LED_GLOW), r * LED_GLOW, at)
    // Блик сверху слева (как у объёмных точек макета)
    val spot = Offset(at.x - r * LED_SPOT_X, at.y - r * LED_SPOT_Y)
    drawCircle(Brush.radialGradient(*c.ledLit.toTypedArray(), center = spot, radius = r * LED_SPOT_RADIUS), r, at)
}

/** Ряд лампочек (leds макета): [lit] из [count] горят — «пройдено циклов» в окне помодоро. */
@Composable
fun LedRow(count: Int, lit: Int, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    Canvas(modifier.size(Dimens.led * count + Dimens.ledGap * (count - 1).coerceAtLeast(0), Dimens.led)) {
        val r = size.height / 2
        val step = (Dimens.led + Dimens.ledGap).toPx()
        repeat(count) { i ->
            // Горят от начала строки (справа налево — справа); блик у каждой остаётся сверху слева,
            // поэтому не mirroredInRtl, а только место лампочки
            val fromStart = r + i * step
            val at = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - fromStart else fromStart, r)
            if (i < lit) ledLit(at, r, c) else ledOff(at, r, c)
        }
    }
}

/** Одна лампочка: горит или погашена — дни серии «подряд» (статистика). */
@Composable
fun Led(lit: Boolean, modifier: Modifier = Modifier, size: Dp = Dimens.led) {
    val c = ConsoleTheme.colors
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        if (lit) ledLit(center, r, c) else ledOff(center, r, c)
    }
}

// ---------- Часы из точек ----------

/**
 * Цифры из точек 5×7 и под ними полоса из 60 точек (2 ряда по 30) в утопленной
 * панели. [text] — «01:24»; [barLit] — сколько точек полосы горит.
 */
@Composable
fun DotMatrixClock(text: String, barLit: Int, modifier: Modifier = Modifier, stretch: Boolean = true) {
    FitInside(modifier, stretch = stretch) {
        InsetPanel {
            DotMatrix(
                text,
                barLit,
                Modifier.padding(top = Dimens.panelPadTop, bottom = Dimens.panelPadBottom, start = Dimens.panelPadSide, end = Dimens.panelPadSide),
            )
        }
    }
}

@Composable
private fun DotMatrix(text: String, barLit: Int, modifier: Modifier) {
    val c = ConsoleTheme.colors
    val columns = DotFont.columns(text)
    val lit = remember(text) { DotFont.lit(text) }
    // Точки занимают 70 % ширины экрана, сами точки растут вместе с ними (решение
    // пользователя); боком — от короткой стороны, не влезет (образец) — панель уменьшит FitInside
    val native = Dimens.dot * columns + Dimens.dotGap * (columns - 1)
    val screen = windowShortSideDp()
    val k = screen * DOTS_SCREEN_SHARE / native
    val dotSize = Dimens.dot * k
    val dotGap = Dimens.dotGap * k
    val width = native * k
    val digitsHeight = dotSize * DotFont.ROWS + dotGap * (DotFont.ROWS - 1)
    val height = digitsHeight + Dimens.barTop * k + Dimens.barDot * k * BAR_ROWS + dotGap * (BAR_ROWS - 1)
    Canvas(modifier.size(width, height)) {
        val dot = dotSize.toPx()
        val gap = dotGap.toPx()
        for (row in 0 until DotFont.ROWS) {
            for (col in 0 until columns) {
                val at = Offset(col * (dot + gap) + dot / 2, row * (dot + gap) + dot / 2)
                if (row to col in lit) ledLit(at, dot / 2, c) else ledOff(at, dot / 2, c)
            }
        }
        // Полоса растянута на ширину цифр: точки по краям, остальные поровну между ними
        val small = Dimens.barDot.toPx() * k
        val top = digitsHeight.toPx() + Dimens.barTop.toPx() * k
        val step = (size.width - small) / (BAR_COLUMNS - 1)
        for (i in 0 until DotBar.DOTS) {
            val at = Offset(i % BAR_COLUMNS * step + small / 2, top + i / BAR_COLUMNS * (small + gap) + small / 2)
            if (i < barLit) ledLit(at, small / 2, c) else ledOff(at, small / 2, c)
        }
    }
}

// ---------- Барабаны ----------

/**
 * Каждая цифра — барабан в своей вогнутой ячейке, лента прокручивается на
 * следующую цифру (вниз, когда время растёт; вверх при обратном отсчёте).
 * [groups] — «00», «05», «27»; последняя группа (секунды) — янтарная.
 */
@Composable
fun DrumClock(groups: List<String>, countingDown: Boolean, modifier: Modifier = Modifier) {
    FitInside(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            groups.forEachIndexed { g, group ->
                if (g > 0) DrumSeparator()
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.drumGap)) {
                    group.forEachIndexed { d, char ->
                        Drum(
                            digit = char.digitToInt(),
                            base = DrumRoll.base(g, groups.size, d, group.length),
                            countingDown = countingDown,
                            accent = g == groups.lastIndex,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Drum(digit: Int, base: Int, countingDown: Boolean, accent: Boolean) {
    val c = ConsoleTheme.colors
    var position by remember { mutableIntStateOf(digit) }
    val roll = remember { Animatable(digit.toFloat()) }
    LaunchedEffect(digit, base) {
        val next = DrumRoll.next(position, digit, base, countingDown)
        if (next == null) {
            position = digit
            roll.snapTo(digit.toFloat())
        } else {
            position = next
            roll.animateTo(next.toFloat(), tween(DRUM_ROLL_MS, easing = DRUM_EASING))
        }
    }
    val measurer = rememberTextMeasurer()
    val style = AppText.copy(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Light,
        fontSize = Dimens.drumDigits,
        // Секунды — цветом значков на клавишах помодоро (решение пользователя)
        color = if (accent) c.amberText else c.text200,
    )
    // На ленте — цифры языка (Digits): по-арабски «٠…٩»
    val locale = currentLocale()
    val layouts = remember(style, base, locale) { (0 until base).map { measurer.measure(Digits.of(it, locale), style) } }
    val shape = RoundedCornerShape(Dimens.drumCorner)
    Canvas(
        Modifier
            .size(Dimens.drumWidth, Dimens.drumHeight)
            .background(c.slot, shape)
            .innerShadow(shape, Shadow(radius = 5.dp, color = c.shadeDeep, offset = DpOffset(0.dp, 2.dp)))
            .clip(shape)
            // Края окошка тают: соседние цифры видны краешком, как на изгибе барабана
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val line = Dimens.drumLine.toPx()
        val v = roll.value
        val first = floor(v).toInt() - 2
        for (n in first..first + 4) {
            val layout = layouts[Math.floorMod(n, base)]
            val y = size.height / 2 + (v - n) * line - layout.size.height / 2
            drawText(layout, topLeft = Offset((size.width - layout.size.width) / 2, y))
        }
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, DRUM_FADE to Color.Black, 1 - DRUM_FADE to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }
}

/** Разделитель групп: две маленькие точки. */
@Composable
private fun DrumSeparator() {
    val color = ConsoleTheme.colors.text600
    Column(Modifier.padding(horizontal = Dimens.drumSepPad), verticalArrangement = Arrangement.spacedBy(Dimens.drumSepGap)) {
        repeat(2) { Box(Modifier.size(Dimens.drumSepDot).background(color, CircleShape)) }
    }
}

// ---------- Перекидные листочки ----------

/**
 * Листочки «ЧАС / МИН / СЕК» (как настольный календарик): при смене цифры верх
 * старого листа падает через сгиб, за ним опускается низ нового. Последний — янтарный.
 */
@Composable
fun FlipClock(groups: List<String>, modifier: Modifier = Modifier) {
    val labels = ClockText.labels(groups.size).map { stringResource(it) }
    FitInside(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.flipGap),
            verticalAlignment = Alignment.Top,
        ) {
            groups.forEachIndexed { i, group ->
                FlipCard(group, labels[i], accent = i == groups.lastIndex)
            }
        }
    }
}

@Composable
private fun FlipCard(value: String, label: String, accent: Boolean) {
    val c = ConsoleTheme.colors
    var shown by remember { mutableStateOf(value) }
    var previous by remember { mutableStateOf(value) }
    val flip = remember { Animatable(1f) }
    LaunchedEffect(value) {
        if (value == shown) return@LaunchedEffect
        previous = shown
        shown = value
        flip.snapTo(0f)
        flip.animateTo(1f, tween(FLIP_MS, easing = LinearEasing))
    }
    val width = if (value.length > 2) Dimens.flipWidthWide else Dimens.flipWidth
    val p = flip.value
    val falling = p < HALF
    Box(Modifier.size(width, Dimens.flipHeight + Dimens.flipStack)) {
        // Стопка листов под верхним: два краешка снизу. Как в макете, каждый — со своей тенью,
        // иначе краешек того же цвета, что лист, с ним сливается (макет 80 px = 160 dp, тени ×2).
        val strip = Dimens.flipHeight / 4
        val sheetShape = RoundedCornerShape(bottomStart = Dimens.flipCorner, bottomEnd = Dimens.flipCorner)
        listOf(2 to Shadow(radius = 6.dp, color = c.flipSheetShadow2, offset = DpOffset(0.dp, 4.dp)),
               1 to Shadow(radius = 4.dp, color = c.flipSheetShadow1, offset = DpOffset(0.dp, 2.dp))).forEach { (k, shadow) ->
            val inset = Dimens.flipStack / 2 * k
            Box(
                Modifier
                    .offset(x = inset, y = Dimens.flipHeight + inset - strip)
                    .size(width - inset * 2, strip)
                    .dropShadow(sheetShape, shadow)
                    .background(c.flipSheet, sheetShape),
            )
        }
        FlipHalf(shown, label, top = true, accent, width, rotation = 0f, shade = 0f)
        FlipHalf(if (p < 1f) previous else shown, label, top = false, accent, width, rotation = 0f, shade = if (p < 1f) 1 - kotlin.math.abs(2 * p - 1) else 0f)
        if (falling) {
            FlipHalf(previous, label, top = true, accent, width, rotation = -90f * EaseIn.transform(p / HALF), shade = 0f, dim = EaseIn.transform(p / HALF))
        } else if (p < 1f) {
            FlipHalf(shown, label, top = false, accent, width, rotation = 90f * (1 - EaseOut.transform((p - HALF) / HALF)), shade = 0f)
        }
        // Сгиб посередине
        Canvas(Modifier.size(width, Dimens.flipHeight)) {
            val y = size.height / 2
            drawLine(c.flipHinge, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            drawLine(c.flipHingeLite, Offset(0f, y + 1.dp.toPx()), Offset(size.width, y + 1.dp.toPx()), strokeWidth = 1.dp.toPx())
        }
    }
}

/** Половина листа: верх или низ одного и того же лица, поворот — вокруг сгиба. */
@Composable
private fun FlipHalf(
    value: String,
    label: String,
    top: Boolean,
    accent: Boolean,
    width: Dp,
    rotation: Float,
    shade: Float,
    dim: Float = 0f,
) {
    val c = ConsoleTheme.colors
    val half = Dimens.flipHeight / 2
    val corner = Dimens.flipCorner
    val shape = if (top) RoundedCornerShape(topStart = corner, topEnd = corner) else RoundedCornerShape(bottomStart = corner, bottomEnd = corner)
    val brush = if (top) Brush.verticalGradient(listOf(c.flipTop1, c.flipTop2)) else Brush.verticalGradient(listOf(c.flipBottom1, c.flipBottom2))
    Box(
        Modifier
            .offset(y = if (top) 0.dp else half)
            .size(width, half)
            // Тень под лежащей нижней половиной (у падающей не рисуется: она бы не поворачивалась вместе с листом)
            .then(if (!top && rotation == 0f) Modifier.dropShadow(shape, Shadow(radius = 4.dp, color = c.flipDrop, offset = DpOffset(0.dp, 2.dp))) else Modifier)
            .graphicsLayer {
                rotationX = rotation
                transformOrigin = TransformOrigin(0.5f, if (top) 1f else 0f)
                cameraDistance = FLIP_CAMERA * density
                this.shape = shape
                clip = true
            }
            .background(brush),
        contentAlignment = Alignment.Center,
    ) {
        FlipFace(
            value,
            label,
            accent,
            Modifier
                .requiredHeight(Dimens.flipHeight)
                .offset(y = if (top) half / 2 else -half / 2),
        )
        // Светлая кромка по верху половинки, тень от падающего листа, потемнение при падении
        Canvas(Modifier.fillMaxSize()) {
            drawLine(c.flipHighlight, Offset(0f, 0.5f), Offset(size.width, 0.5f), strokeWidth = 1.dp.toPx())
            if (shade > 0f) {
                drawRect(Brush.verticalGradient(0f to c.flipFallShade.copy(alpha = c.flipFallShade.alpha * shade), FALL_SHADE to Color.Transparent))
            }
            if (dim > 0f) drawRect(c.flipDim.copy(alpha = c.flipDim.alpha * dim))
        }
    }
}

@Composable
private fun FlipFace(value: String, label: String, accent: Boolean, modifier: Modifier) {
    val c = ConsoleTheme.colors
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            label,
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = Dimens.flipLabelTop),
            style = AppText.copy(
                fontFamily = PlayFamily,
                fontSize = Dimens.flipLabel,
                fontWeight = FontWeight.Bold,
                letterSpacing = tracking(LABEL_SPACING),
                color = if (accent) c.amberText else c.text600,
                textAlign = TextAlign.Center,
            ),
        )
        val arabic = currentLocale().isRtl
        Text(
            value,
            // Арабские цифры IBM Plex стоят выше латинских Play — опущены, чтобы не касаться подписи
            Modifier.offset(y = if (arabic) ARABIC_FLIP_DROP else 1.dp),
            style = AppText.copy(
                fontFamily = PlayFamily,
                fontSize = if (arabic) Dimens.flipDigits * ARABIC_FLIP_SCALE else Dimens.flipDigits,
                fontWeight = FontWeight.Bold,
                letterSpacing = tracking(DIGIT_SPACING),
                brush = if (accent) {
                    Brush.verticalGradient(listOf(c.amberText, c.amber500))
                } else {
                    Brush.verticalGradient(listOf(c.flipNumber1, c.flipNumber2))
                },
            ),
        )
    }
}

// ---------- Червячки и ступеньки ----------

/**
 * Червячки: на чёрном поле две светящиеся дуги с гаснущим хвостом — часовая
 * (внутри) и минутная (снаружи), головы — у стрелок. При появлении выползают.
 * Углы — [ElapsedHands], градусы от «12» по часовой.
 */
@Composable
fun WormClock(hourDegrees: Float, minuteDegrees: Float, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, tween(INTRO_MS, easing = EaseOutQuart)) }
    FitInside(modifier) {
        Canvas(
            Modifier
                .size(Dimens.dialClock)
                .dropShadow(CircleShape, Shadow(radius = 20.dp, color = c.bezelShadow, offset = DpOffset(0.dp, 14.dp), spread = (-10).dp)),
        ) {
            val u = size.minDimension / DESIGN
            bezel(c)
            drawCircle(Brush.radialGradient(RIM_SOLID to c.wormRim, 1f to c.wormRimEdge, center = center, radius = 120 * u), 120 * u)
            drawCircle(c.wormFace, FACE_R * u)
            val we = intro.value
            val hl = max(HOUR_WORM * we, 1f)
            val ml = max(MINUTE_WORM * we, 1f)
            worm(hourDegrees - HOUR_WORM + hl, 52 * u, 88 * u, hl, min(HOUR_SOLID, hl), c.wormHour, c.wormFace)
            worm(minuteDegrees - MINUTE_WORM + ml, 88 * u, 104 * u, ml, min(MINUTE_SOLID, ml), c.wormMinute, c.wormFace)
            drawCircle(c.wormHour, 18 * u, at(hourDegrees - HOUR_WORM + hl, 70 * u))
            drawCircle(c.wormMinute, 8 * u, at(minuteDegrees - MINUTE_WORM + ml, 96 * u))
            // Шайба в центре — без тени вокруг (решение пользователя)
            drawCircle(
                Brush.radialGradient(0f to c.wormHub1, HUB_SOLID to c.wormHub2, center = Offset(center.x - 52 * u * 0.1f, center.y - 52 * u * 0.2f), radius = 52 * u * 2),
                52 * u,
            )
            // Тень по краю поля
            drawCircle(c.wormFace, FACE_R * u - 1.5f * u, style = Stroke(3 * u))
        }
    }
}

/**
 * Ступеньки: два «конуса» (минуты снаружи, часы внутри), тень ступеньки —
 * там, где стрелка. Углы — [ElapsedHands].
 */
@Composable
fun StepClock(hourDegrees: Float, minuteDegrees: Float, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    FitInside(modifier) {
        Canvas(
            Modifier
                .size(Dimens.dialClock)
                .dropShadow(CircleShape, Shadow(radius = 20.dp, color = c.bezelShadow, offset = DpOffset(0.dp, 14.dp), spread = (-10).dp)),
        ) {
            val u = size.minDimension / DESIGN
            // Корпус: градиент под 160° (как в макете); ободок вдвое шире макета (решение пользователя)
            val dir = Offset(BEZEL_DIR_X, BEZEL_DIR_Y) * (size.minDimension / 2)
            drawCircle(Brush.linearGradient(listOf(c.bezelDark1, c.bezelDark2), center - dir, center + dir))
            val faceR = STEP_FACE * u
            val hourR = faceR * STEP_HOUR_SHARE
            step(minuteDegrees, faceR, c)
            drawCircle(c.stepShadow, hourR + 1 * u, center + Offset(0f, 1 * u))
            step(hourDegrees, hourR, c)
            // Блик сверху слева
            val spot = Offset(center.x - faceR + 2 * faceR * GLOSS_X, center.y - faceR + 2 * faceR * GLOSS_Y)
            drawCircle(Brush.radialGradient(0f to c.stepGloss, GLOSS_END to Color.Transparent, center = spot, radius = 2 * faceR * GLOSS_RADIUS), faceR)
        }
    }
}

private fun DrawScope.step(degrees: Float, radius: Float, c: ConsoleColors) {
    val s = c.steps
    rotate(degrees - QUARTER, center) {
        drawCircle(
            Brush.sweepGradient(
                0f to s[0], 1.5f / FULL to s[1], 5f / FULL to s[2], 18f / FULL to s[3], 120f / FULL to s[4], 1f to s[5],
                center = center,
            ),
            radius,
        )
    }
}

/** Светлый корпус круглых часов: блик сверху слева. */
private fun DrawScope.bezel(c: ConsoleColors) {
    val r = size.minDimension / 2
    val spot = Offset(size.width * BEZEL_SPOT_X, size.height * BEZEL_SPOT_Y)
    drawCircle(Brush.radialGradient(0f to c.bezel1, BEZEL_MID to c.bezel2, 1f to c.bezel3, center = spot, radius = size.minDimension * BEZEL_REACH), r)
}

/** Дуга-червячок от хвоста до головы [head]: хвост гаснет в цвет поля, последние [solid]° — в полную силу. */
private fun DrawScope.worm(head: Float, r1: Float, r2: Float, length: Float, solid: Float, color: Color, face: Color) {
    val mid = (r1 + r2) / 2
    val start = head - length
    rotate(start - QUARTER, center) {
        drawArc(
            Brush.sweepGradient(0f to face, (length - solid) / FULL to color, 1f to color, center = center),
            startAngle = 0f,
            sweepAngle = length,
            useCenter = false,
            topLeft = Offset(center.x - mid, center.y - mid),
            size = Size(mid * 2, mid * 2),
            style = Stroke(r2 - r1),
        )
    }
}

/** Точка на окружности радиуса [r] под углом [degrees] от «12». */
private fun DrawScope.at(degrees: Float, r: Float): Offset {
    val a = Math.toRadians(degrees.toDouble())
    return Offset(center.x + r * kotlin.math.sin(a).toFloat(), center.y - r * kotlin.math.cos(a).toFloat())
}

private val FRAME = 1.dp
private val SQRT_HALF = sqrt(0.5f)
private const val DOTS_SCREEN_SHARE = 0.7f
private const val BAR_ROWS = 2
private const val BAR_COLUMNS = 30
private const val LED_SHADE = 0.6f

/** Сдвиг кромки — треть радиуса: на сайте 1 px при лампочке 6 px. */
private const val LED_RIM_SHIFT = 1f / 3
private const val LED_GLOW = 1.9f
private const val LED_SPOT_X = 0.36f
private const val LED_SPOT_Y = 0.44f
private const val LED_SPOT_RADIUS = 1.98f

private const val DRUM_ROLL_MS = 700
private val DRUM_EASING = CubicBezierEasing(0.45f, 0f, 0.2f, 1.3f)
private const val DRUM_FADE = 0.24f

/** Полвзмаха листа — 260 мс, весь — вдвое дольше. */
private const val FLIP_MS = 520
private const val HALF = 0.5f
private const val FLIP_CAMERA = 12f
private const val FALL_SHADE = 0.7f
private const val LABEL_SPACING = 0.14f
private const val DIGIT_SPACING = -0.02f
private const val ARABIC_FLIP_SCALE = 0.85f
private val ARABIC_FLIP_DROP = 10.dp

/** Круглые часы нарисованы в макете в 290 px — доли от этого. */
private const val DESIGN = 290f
private const val FACE_R = 114f
private const val RIM_SOLID = 0.7f
private const val HOUR_WORM = 270f
private const val MINUTE_WORM = 300f
private const val HOUR_SOLID = 55f
private const val MINUTE_SOLID = 45f
private const val HUB_SOLID = 0.375f
private const val INTRO_MS = 2_500
private const val BEZEL_SPOT_X = 0.35f
private const val BEZEL_SPOT_Y = 0.28f
private const val BEZEL_MID = 0.45f
private const val BEZEL_REACH = 0.97f

/** Направление градиента 160° (CSS): к низу и чуть вправо. */
private const val BEZEL_DIR_X = 0.342f
private const val BEZEL_DIR_Y = 0.94f
/** Ступеньки: в макете поле 137 при радиусе часов 145 (ободок 8) — у нас ободок 16; часовой конус — 72/137 поля. */
private const val STEP_FACE = 129f
private const val STEP_HOUR_SHARE = 72f / 137f
private const val GLOSS_X = 0.3f
private const val GLOSS_Y = 0.22f
private const val GLOSS_END = 0.6f
private const val GLOSS_RADIUS = 0.524f
private const val QUARTER = 90f
private const val FULL = 360f

// ---------- Часы со стрелкой ----------

/**
 * Часы со стрелкой (макет, «Сейчас · часы»): выпуклый корпус, циферблат с рисками,
 * прозрачно-янтарный сектор «сколько идёт дело», серые стрелки и янтарная секундная.
 * Иконки внутри нет — она в строке над часами (решение пользователя: как в макете).
 * Углы — градусы Canvas: 0 — «3 часа», −90 — «12».
 * [sectorAlpha] — плотность сектора: иконке приложения нужен гуще, чем экрану (design/icon).
 * [bezelScale] — во сколько раз ободок шире экранного при том же размере часов: иконке на
 * рабочем столе нужен толще (design/icon), циферблат со стрелками уменьшается.
 */
@Composable
fun HandClock(
    sectorFrom: Float,
    sectorSweep: Float,
    hour: Float,
    minute: Float,
    second: Float,
    modifier: Modifier = Modifier,
    sectorAlpha: Float = SECTOR_ALPHA,
    bezelScale: Float = 1f,
) {
    val c = ConsoleTheme.colors
    val body = Dimens.handClock
    val screenDial = body / BODY_TO_DIAL
    val dial = body - (body - screenDial) * bezelScale
    FitInside(modifier) {
        ClockBody(dial, body = body) {
            Canvas(Modifier.size(body * DIAL_SHARE * (dial / screenDial))) {
                // Циферблат нарисован в макете в 200 единиц
                val u = size.minDimension / DIAL_DESIGN
                for (i in 0 until 12) {
                    val big = i % 3 == 0
                    rotate(i * 30f) {
                        drawLine(
                            if (big) c.dialTickBig else c.dialTick,
                            Offset(center.x, center.y - (if (big) 90 else 88) * u),
                            Offset(center.x, center.y - (if (big) 76 else 81) * u),
                            strokeWidth = (if (big) 3f else 1.6f) * u,
                            cap = StrokeCap.Round,
                        )
                    }
                }
                drawArc(
                    c.amber300.copy(alpha = sectorAlpha),
                    sectorFrom,
                    sectorSweep,
                    useCenter = true,
                    topLeft = center - Offset(88 * u, 88 * u),
                    size = Size(176 * u, 176 * u),
                )
                clockHand(hour, 0f, 48 * u, 5 * u, c.handHour)
                clockHand(minute, 0f, 80 * u, 2.5f * u, c.handMinute)
                drawCircle(c.handHour, 4 * u)
                // Секундная — с хвостиком за центром
                clockHand(second, 18 * u, 86 * u, 1.4f * u, c.amber300)
                drawCircle(c.amber300, 3 * u)
            }
        }
    }
}

/**
 * Корпус круглых часов с циферблатом в ободке — один на всё приложение: часы со
 * стрелкой и часы выбора времени (решение пользователя: «ободок и фон» оттуда).
 * [dial] — поперечник циферблата, корпус [body] шире на поля из макета; [content] — поверх по центру.
 */
@Composable
fun ClockBody(
    dial: Dp,
    modifier: Modifier = Modifier,
    body: Dp = dial * BODY_TO_DIAL,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val c = ConsoleTheme.colors
    val px = with(LocalDensity.current) { body.toPx() }
    val fill = Brush.radialGradient(
        0f to c.bezel1, BEZEL_MID to c.bezel2, 1f to c.bezel3,
        center = Offset(px * BEZEL_SPOT_X, px * BEZEL_SPOT_Y),
        radius = px * BEZEL_REACH,
    )
    // Тень корпуса большая — своя, без обрезанного края (иначе вокруг часов виден прямоугольник)
    Box(modifier.size(body).consoleDisc(fill, c.depth.bezel), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(dial)) {
            val r = size.minDimension / 2
            drawCircle(c.dial, r)
            drawCircle(c.dialRim, r, style = Stroke(r * RIM_SHARE))
        }
        content()
    }
}

private fun DrawScope.clockHand(degrees: Float, tail: Float, length: Float, width: Float, color: Color) {
    val a = Math.toRadians(degrees.toDouble())
    val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
    drawLine(color, center - dir * tail, center + dir * length, strokeWidth = width, cap = StrokeCap.Round)
}

// ---------- Кольцо ----------

/**
 * Кольцо (макет, «Сейчас · кольцо» и «Помодоро · кольцо»): вогнутый круг в тонкой
 * рамке, бледная шкала из 60 рисок, пунктир, янтарная дуга со свечением и точкой на
 * конце. [fraction] — доля круга; при открытии дуга дорисовывается за 2,5 с.
 * [ticksTurn] — поворот шкалы в градусах (в макете она медленно вращается).
 * Шкала вращается плавно и непрерывно, круг за 2 минуты (макет), если [spinning]; в образцах
 * в настройках стоит (решение пользователя 2026-11-24: плавный поворот — кадр 60 раз в секунду,
 * в каждой плитке это лишний расход батареи).
 * Посередине — [content] (время).
 */
@Composable
fun GlowRing(fraction: Float, modifier: Modifier = Modifier, spinning: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val c = ConsoleTheme.colors
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, tween(INTRO_MS, easing = EaseOutQuart)) }
    // Шкала — свой слой: каждый кадр поворачивается готовая картинка (graphicsLayer),
    // а не перерисовываются 60 рисок и не пересобирается экран (замечание
    // пользователя: раньше шкала прыгала раз в секунду)
    val turn = if (spinning) {
        rememberInfiniteTransition(label = "ticks").animateFloat(
            0f, FULL, infiniteRepeatable(tween(TICKS_TURN_MS, easing = LinearEasing)), label = "ticks",
        )
    } else {
        null
    }
    FitInside(modifier) {
        Box(
            Modifier
                .size(Dimens.glowRing + Dimens.glowRingFrame * 2)
                .background(Brush.verticalGradient(listOf(c.frameTop, c.frameBottom)), CircleShape)
                .padding(Dimens.glowRingFrame)
                .console(CircleShape, SolidColor(c.well), c.depth.inset),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { rotationZ = turn?.value ?: 0f },
            ) {
                val k = size.minDimension / RING_WELL * RING_ART / RING_DESIGN
                for (i in 0 until 60) {
                    val a = Math.toRadians(i * 6.0 - 90)
                    val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                    drawLine(c.ringTick, center + dir * (125 * k), center + dir * (155 * k), strokeWidth = 2 * k, cap = StrokeCap.Round)
                }
            }
            Canvas(Modifier.matchParentSize()) {
                // Рисунок макета — 400 единиц на 264 px при круге 224 px
                val k = size.minDimension / RING_WELL * RING_ART / RING_DESIGN
                drawCircle(
                    c.ringDash,
                    110 * k,
                    style = Stroke(1.5f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * k, 6 * k))),
                )
                val sweep = FULL * fraction.coerceIn(0f, 1f) * intro.value
                val amber = Brush.linearGradient(
                    0f to c.amber300, HALF to c.amber500, 1f to c.amber600,
                    start = center - Offset(200 * k, 200 * k),
                    end = center + Offset(200 * k, 200 * k),
                )
                val arcR = 140 * k
                if (sweep > 0f) {
                    // Свечение: та же дуга шире и прозрачнее под основной
                    GLOW.forEach { (wide, alpha) ->
                        drawArc(
                            amber, -QUARTER, sweep, useCenter = false,
                            topLeft = center - Offset(arcR, arcR), size = Size(arcR * 2, arcR * 2),
                            alpha = alpha, style = Stroke(10 * k * wide, cap = StrokeCap.Round),
                        )
                    }
                }
                val end = Math.toRadians((sweep - QUARTER).toDouble())
                val dot = center + Offset(cos(end).toFloat(), sin(end).toFloat()) * arcR
                GLOW.forEach { (wide, alpha) -> drawCircle(c.amber600, 6 * k * wide, dot, alpha = alpha) }
            }
            content()
        }
    }
}

/** Свечение дуги и точки: (во сколько раз шире, прозрачность); последняя — сама дуга. */
private val GLOW = listOf(3f to 0.12f, 2f to 0.25f, 1f to 1f)

private const val DIAL_DESIGN = 200f

/** Циферблат 192 px в корпусе 210 px. */
private const val DIAL_SHARE = 192f / 210f
private const val SECTOR_ALPHA = 0.18f

/** Корпус 210 px, циферблат в нём — круг радиусом 96 из 200 единиц на 192 px. */
internal const val BODY_TO_DIAL = 1f / (DIAL_SHARE * 0.96f)

/** Ободок — 2 единицы на радиус 96. */
private const val RIM_SHARE = 2f / 96f
private const val RING_WELL = 224f
private const val RING_ART = 264f
private const val RING_DESIGN = 400f

/** Шкала кольца — круг за 2 минуты (макет). */
private const val TICKS_TURN_MS = 120_000
