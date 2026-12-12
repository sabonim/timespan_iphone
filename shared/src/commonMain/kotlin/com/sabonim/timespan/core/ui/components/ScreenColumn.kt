package com.sabonim.timespan.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import com.sabonim.timespan.core.ui.theme.Dimens

/**
 * Столбец экрана не ниже окна (макет: mt-auto, flex-1): лишнее место получают дети
 * с `weight` или [verticalArrangement] — кнопка прижата к низу, картинка посередине
 * оставшегося; не влезает (телефон боком, крупный шрифт) — всё прокручивается вместе.
 */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier) {
        // Высота «не ниже окна» — минимум, а не точная: у Column без предела высоты
        // weight делит именно этот минимум
        Column(
            Modifier
                .fillMaxWidth()
                .consoleScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(contentPadding),
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            content = content,
        )
    }
}

/**
 * Прокрутка по вертикали с запасом под тени — единственная в приложении (вместо
 * `verticalScroll`). Прокрутка обрезает всё за своим краем, и тень клавиш, карточек,
 * часов у края резалась ровной чертой (замечание пользователя). Здесь окно прокрутки
 * шире и ниже своего места на [Dimens.shadowRoom], выше — на [Dimens.shadowRoomTop]
 * (тени падают вниз, вверх уходят на 4 dp; больше — и прокрученное заезжало под шапку
 * экрана: строки «Как прошёл день» под датой), а содержимое сдвинуто внутрь на столько
 * же: раскладка прежняя, а тень дорисовывается.
 *
 * Запас сверху и снизу открыт, только пока с той стороны прокручивать некуда (там
 * лишь отступ и тень). Есть куда — край режется ровно по своему месту: иначе
 * прокрученный текст рисовался в запасе, поверх соседа (кнопок окна под списком —
 * находка проверяющего 18.11). Прокрутка читается при рисовании — перерисовка без
 * пересчёта раскладки.
 */
fun Modifier.consoleScroll(state: ScrollState): Modifier = this
    .drawWithContent {
        val room = Dimens.shadowRoom.toPx()
        clipRect(
            left = -room,
            top = if (state.canScrollBackward) 0f else -Dimens.shadowRoomTop.toPx(),
            right = size.width + room,
            bottom = if (state.canScrollForward) size.height else size.height + room,
        ) { this@drawWithContent.drawContent() }
    }
    .layout { measurable, constraints ->
        val room = Dimens.shadowRoom.roundToPx()
        val top = Dimens.shadowRoomTop.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = 2 * room, vertical = room + top))
        layout((placeable.width - 2 * room).coerceAtLeast(0), (placeable.height - room - top).coerceAtLeast(0)) {
            placeable.place(-room, -top)
        }
    }
    .verticalScroll(state)
    .padding(start = Dimens.shadowRoom, end = Dimens.shadowRoom, top = Dimens.shadowRoomTop, bottom = Dimens.shadowRoom)
