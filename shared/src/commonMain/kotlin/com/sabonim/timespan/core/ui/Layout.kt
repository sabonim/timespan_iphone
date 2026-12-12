package com.sabonim.timespan.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize

/**
 * Окно шире, чем выше (телефон боком, планшет): экраны раскладываются в две
 * колонки, иначе верхний блок съедает почти всю высоту. Каждый экран обязан
 * работать в обеих ориентациях (docs/code-rules.md, «Экраны»).
 */
@Composable
fun isWideWindow(): Boolean = LocalWindowInfo.current.containerSize.let { it.width > it.height }

/**
 * Размер окна в dp — замена `LocalConfiguration.screenWidthDp/screenHeightDp` Android-версии
 * (в Compose Multiplatform её нет; размер окна даёт `LocalWindowInfo.containerSize` в пикселях).
 */
@Composable
fun windowSizeDp(): DpSize {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { DpSize(size.width.toDp(), size.height.toDp()) }
}

/** Короткая сторона окна. */
@Composable
fun windowShortSideDp(): Dp = windowSizeDp().let { minOf(it.width, it.height) }

/** 24 или 12 часов — как в настройках телефона (на Android — `DateFormat.is24HourFormat`). */
expect fun systemUses24Hour(): Boolean
