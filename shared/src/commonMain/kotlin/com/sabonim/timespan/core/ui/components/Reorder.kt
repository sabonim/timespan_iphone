package com.sabonim.timespan.core.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import com.sabonim.timespan.core.ui.theme.Dimens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Перетаскивание строк списка за ручку. Пока тянут, строка едет за пальцем; когда
 * её середина заходит на соседнюю, они меняются местами ([onMove] по ключам). У края
 * экрана список сам прокручивается. Отпустили — [onDrop]: тогда порядок и
 * сохраняется, один раз, а не на каждом шаге.
 */
class ReorderState internal constructor(
    private val list: LazyListState,
    private val scope: CoroutineScope,
    private val edgePx: Float,
    private val canMove: (Any) -> Boolean,
    private val onMove: (from: Any, to: Any) -> Unit,
    private val onDrop: () -> Unit,
) {
    var dragging: Any? by mutableStateOf(null)
        private set

    /** Насколько строка сдвинута пальцем от своего места в списке. */
    var offset by mutableFloatStateOf(0f)
        private set

    private var autoScroll: Job? = null

    internal fun start(key: Any) {
        dragging = key
        offset = 0f
    }

    internal fun drag(delta: Float) {
        offset += delta
        swapIfOver()
        if (autoScroll?.isActive != true && edgeSpeed() != 0f) autoScroll = scope.launch { scrollAtEdge() }
    }

    internal fun end() {
        autoScroll?.cancel()
        autoScroll = null
        if (dragging == null) return
        dragging = null
        offset = 0f
        onDrop()
    }

    private fun dragged(): LazyListItemInfo? = dragging?.let { key -> list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } }

    private fun swapIfOver() {
        val item = dragged() ?: return
        val top = item.offset + offset
        val middle = (top + item.size / 2).toInt()
        val target = list.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key != item.key && canMove(it.key) && middle in it.offset until it.offset + it.size } ?: return
        // Список держится за первую видимую строку: если меняем её, он прыгнул бы под пальцем
        val first = list.firstVisibleItemIndex
        val firstOffset = list.firstVisibleItemScrollOffset
        onMove(item.key, target.key)
        if (item.index == first || target.index == first) scope.launch { list.scrollToItem(first, firstOffset) }
        // Строка встанет на место соседа — сдвиг пересчитать, чтобы она не прыгнула под пальцем
        offset = top - newTop(item, target)
    }

    private fun newTop(item: LazyListItemInfo, target: LazyListItemInfo): Int =
        if (target.index > item.index) target.offset + target.size - item.size else target.offset

    /** Строка у верхнего или нижнего края — со скоростью, растущей к самому краю; иначе 0. */
    private fun edgeSpeed(): Float {
        val item = dragged() ?: return 0f
        val info = list.layoutInfo
        val top = item.offset + offset
        val bottom = top + item.size
        return when {
            top < info.viewportStartOffset + edgePx -> -(info.viewportStartOffset + edgePx - top).coerceAtMost(edgePx) / edgePx
            bottom > info.viewportEndOffset - edgePx -> (bottom - (info.viewportEndOffset - edgePx)).coerceAtMost(edgePx) / edgePx
            else -> 0f
        }
    }

    private suspend fun scrollAtEdge() {
        while (scope.isActive && dragging != null) {
            val speed = edgeSpeed()
            if (speed == 0f) return
            val scrolled = list.scrollBy(speed * MAX_STEP_PX)
            if (scrolled == 0f) return // дошли до конца списка
            // Список уехал, палец — нет: строка остаётся под пальцем
            offset += scrolled
            swapIfOver()
            delay(FRAME_MS)
        }
    }

    private companion object {
        const val MAX_STEP_PX = 24f
        const val FRAME_MS = 16L
    }
}

@Composable
fun rememberReorderState(list: LazyListState, canMove: (Any) -> Boolean, onMove: (Any, Any) -> Unit, onDrop: () -> Unit): ReorderState {
    // Колбэки — свежие, состояние перетаскивания — то же самое между перерисовками
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val allowed by rememberUpdatedState(canMove)
    val scope = rememberCoroutineScope()
    val edge = with(LocalDensity.current) { Dimens.dragEdge.toPx() }
    return remember(list, scope, edge) { ReorderState(list, scope, edge, { allowed(it) }, { a, b -> move(a, b) }, { drop() }) }
}

/** Строка, которую можно тянуть: поверх соседей и сдвинута на палец. */
fun Modifier.reorderable(state: ReorderState, key: Any): Modifier =
    if (state.dragging == key) zIndex(1f).graphicsLayer { translationY = state.offset } else this

/** Ручка строки: за неё тянут (долгое нажатие не нужно — ручка для этого и есть). */
fun Modifier.dragHandle(state: ReorderState, key: Any): Modifier = pointerInput(state, key) {
    try {
        detectDragGestures(
            onDragStart = { state.start(key) },
            onDragEnd = { state.end() },
            onDragCancel = { state.end() },
            onDrag = { change, amount ->
                change.consume()
                state.drag(amount.y)
            },
        )
    } finally {
        // Строка ушла с экрана посреди жеста — ни onDragEnd, ни onDragCancel не придут:
        // закончить самим, иначе автопрокрутка не остановится, а новый порядок не сохранится
        if (state.dragging == key) state.end()
    }
}
