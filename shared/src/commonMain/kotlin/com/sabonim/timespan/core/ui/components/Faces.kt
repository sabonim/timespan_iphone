package com.sabonim.timespan.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * Циферблаты, общие для помодоро и таймера главного экрана (решение
 * пользователя: единообразно) — одна отрисовка, разные данные. Часы из
 * макета пользователя (точки, барабаны, листочки…) — `ClockFaces.kt`.
 */

/** Кольцо: закрашенная доля [fraction] (0..1) от верха по часовой, остальное — дорожка. */
@Composable
fun ProgressRing(fraction: Float, color: Color, track: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val stroke = size.minDimension * RING_THICKNESS
        val inset = stroke / 2
        val ringSize = Size(size.minDimension - stroke, size.minDimension - stroke)
        val topLeft = Offset((size.width - size.minDimension) / 2 + inset, (size.height - size.minDimension) / 2 + inset)
        drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = ringSize, style = Stroke(stroke))
        drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), useCenter = false, topLeft = topLeft, size = ringSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/** Доли от размера: рисунок одинаков и на большом экране, и в маленьком образце. */
private const val RING_THICKNESS = 0.054f
