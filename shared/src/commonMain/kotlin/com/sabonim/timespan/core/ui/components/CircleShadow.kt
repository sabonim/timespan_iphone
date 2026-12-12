package com.sabonim.timespan.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.shadow.Shadow
import com.sabonim.timespan.core.ui.theme.Depth
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * [console] для круглой детали с равными сторонами (корпус часов): наружные тени —
 * [circleDropShadow], без обрезанного края. Таблетки тоже CircleShape, но вытянутые —
 * им обычная [console].
 */
fun Modifier.consoleDisc(fill: Brush, depth: Depth): Modifier {
    var m = depth.drops.fold(this) { acc, s -> acc.circleDropShadow(s) }
    m = m.background(fill, CircleShape)
    return depth.insets.fold(m) { acc, s -> acc.innerShadow(CircleShape, s) }
}

/**
 * Тень круглой детали — сами, радиальным переливом. Встроенная dropShadow обрезает
 * размытый край на расстоянии своего радиуса: у большой тени корпуса часов этот край
 * виден ровной светлой чертой — «прямоугольник» вокруг часов в окне выбора времени
 * (замечание пользователя 2026-11-18). Здесь размытие как в CSS макета (радиус = 2σ)
 * и доходит до 3σ, где тени уже нет.
 */
private fun Modifier.circleDropShadow(shadow: Shadow): Modifier = drawBehind {
    val sigma = (shadow.radius.toPx() / 2).coerceAtLeast(MIN_SIGMA)
    val disc = (size.minDimension / 2 + shadow.spread.toPx()).coerceAtLeast(0f)
    val outer = disc + REACH * sigma
    val center = center + Offset(shadow.offset.x.toPx(), shadow.offset.y.toPx())
    val color = shadow.color
    // Край размытого круга: доля тени на расстоянии d от центра (профиль размытой ступеньки)
    val stops = Array(STOPS + 1) { i ->
        val t = i.toFloat() / STOPS
        val d = t * outer
        val share = 0.5f * erfc((d - disc) / (sigma * SQRT2))
        t to color.copy(alpha = color.alpha * share)
    }
    drawCircle(Brush.radialGradient(*stops, center = center, radius = outer), radius = outer, center = center)
}

/** Дополнительная функция ошибок (Abramowitz–Stegun 7.1.26, точность 1e-7). */
private fun erfc(x: Float): Float {
    val z = abs(x)
    val t = 1f / (1f + 0.3275911f * z)
    val poly = t * (0.2548296f + t * (-0.28449672f + t * (1.4214138f + t * (-1.4531521f + t * 1.0614054f))))
    val r = poly * exp(-z * z)
    return if (x >= 0) r else 2f - r
}

private const val STOPS = 24
private const val REACH = 3f
private const val MIN_SIGMA = 0.5f
private val SQRT2 = sqrt(2f)
