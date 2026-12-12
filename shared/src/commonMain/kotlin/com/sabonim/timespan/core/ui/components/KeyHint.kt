package com.sabonim.timespan.core.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import kotlinx.coroutines.delay

/**
 * Подсказка по долгому нажатию, как у кнопок Android (решение пользователя 2026-11-24: значки
 * главного экрана без подписей — помидор и колокольчик новичку непонятны): под клавишей на пару
 * секунд встаёт её название. [content] получает, что делать при долгом нажатии. TalkBack
 * подсказку не читает: у клавиши то же название и так есть.
 */
@Composable
fun WithKeyHint(hint: String, content: @Composable (onLongClick: () -> Unit) -> Unit) {
    var shown by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    content {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        shown = true
    }
    if (shown) HintBubble(hint, HINT_SHOWN_MS, spoken = false) { shown = false }
}

/**
 * Облачко под элементом, рядом с которым его вызвали: название клавиши ([WithKeyHint]) или пояснение
 * к числу в «Сводке» (решение пользователя 2026-11-25). Пропадает через [shownMs] или от нажатия
 * мимо — [onDismiss]. [spoken] — TalkBack объявляет текст (у клавиши название и так есть — нет).
 */
@Composable
fun HintBubble(text: String, shownMs: Long, spoken: Boolean, onDismiss: () -> Unit) {
    LaunchedEffect(text) {
        delay(shownMs)
        onDismiss()
    }
    val density = LocalDensity.current
    val gap = with(density) { HINT_GAP.roundToPx() }
    val edge = with(density) { Dimens.screenPadding.roundToPx() }
    Popup(popupPositionProvider = remember(gap, edge) { BelowAnchor(gap, edge) }, onDismissRequest = onDismiss) {
        val c = ConsoleTheme.colors
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = c.text200,
            modifier = Modifier
                .semantics { if (spoken) liveRegion = LiveRegionMode.Polite else hideFromAccessibility() }
                .widthIn(max = HINT_MAX_WIDTH)
                .console(RoundedCornerShape(HINT_CORNER), vertical(c.cardTop, c.cardBottom), c.depth.popup)
                .padding(horizontal = Dimens.gapLarge, vertical = Dimens.gap),
        )
    }
}

/** Под клавишей по центру, не ближе [edge] к краю окна (облачко у края плитки прилипало к экрану). */
private class BelowAnchor(private val gap: Int, private val edge: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(edge, (windowSize.width - popupContentSize.width - edge).coerceAtLeast(edge))
        return IntOffset(x, anchorBounds.bottom + gap)
    }
}

private const val HINT_SHOWN_MS = 1_800L
private val HINT_GAP = 6.dp
private val HINT_CORNER = 12.dp
private val HINT_MAX_WIDTH = 280.dp
