package com.sabonim.timespan.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * Шапка над прокручиваемым содержимым, которая уезжает при прокрутке вниз и возвращается при
 * прокрутке вверх (решение пользователя 2026-11-24: меню статистики занимало до трети экрана).
 * Содержимое занимает освободившееся место. Сменилось [resetKey] (другой раздел меню) — шапка
 * снова видна целиком: у нового раздела может не быть прокрутки, чтобы её вернуть.
 */
@Composable
fun CollapsingHeader(
    resetKey: Any?,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Высота шапки — с последнего измерения; читает только прокрутка, перерисовки не нужно
    val measured = remember { intArrayOf(0) }
    // 0 — шапка видна вся, −height — спрятана
    var offset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(resetKey) { offset = 0f }
    val connection = remember {
        object : NestedScrollConnection {
            // Шапка двигается раньше содержимого: и прячется, и возвращается сразу, с любого места страницы
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val next = (offset + available.y).coerceIn(-measured[0].toFloat(), 0f)
                val used = next - offset
                offset = next
                return Offset(0f, used)
            }
        }
    }
    Layout(
        contents = listOf(header, content),
        modifier = modifier
            .clipToBounds()
            .nestedScroll(connection),
    ) { (headerMeasurables, contentMeasurables), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val headerPlaceables = headerMeasurables.map { it.measure(loose.copy(maxHeight = Constraints.Infinity)) }
        val height = headerPlaceables.sumOf { it.height }
        measured[0] = height
        val shift = offset.coerceIn(-height.toFloat(), 0f).roundToInt()
        val visible = height + shift
        val contentHeight = (constraints.maxHeight - visible).coerceAtLeast(0)
        val contentPlaceables = contentMeasurables.map { it.measure(loose.copy(minHeight = contentHeight, maxHeight = contentHeight)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            var y = shift
            headerPlaceables.forEach {
                it.place(0, y)
                y += it.height
            }
            contentPlaceables.forEach { it.place(0, visible) }
        }
    }
}
