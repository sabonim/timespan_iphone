package com.sabonim.timespan.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Часы рисуются в размере макета; не влезают (телефон боком, образец в
 * настройках) — уменьшаются целиком, по ширине и высоте, а не обрезаются.
 * [stretch] — растянуть на всю ширину места (панель с точками во всю ширину, как в макете).
 */
@Composable
fun FitInside(modifier: Modifier = Modifier, stretch: Boolean = false, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val minWidth = if (stretch && constraints.hasBoundedWidth) constraints.maxWidth else 0
        val placeable = measurables.single().measure(Constraints(minWidth = minWidth))
        val byWidth = if (constraints.hasBoundedWidth) constraints.maxWidth / placeable.width.toFloat() else 1f
        val byHeight = if (constraints.hasBoundedHeight) constraints.maxHeight / placeable.height.toFloat() else 1f
        val scale = min(1f, min(byWidth, byHeight))
        layout((placeable.width * scale).roundToInt(), (placeable.height * scale).roundToInt()) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}
