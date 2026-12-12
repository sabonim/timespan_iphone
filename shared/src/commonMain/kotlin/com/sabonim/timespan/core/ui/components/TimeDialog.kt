package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.ui.systemUses24Hour
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.sabonim.timespan.core.ui.theme.Dimens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerLayoutType
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import com.sabonim.timespan.core.ui.windowSizeDp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.MonoFamily
import kotlinx.datetime.LocalTime

/**
 * Единственное окно выбора времени в приложении (час подъёма, «во сколько
 * началось», правка ленты дня) — окно пульта [ConsoleDialog].
 *
 * Часы сами выбирают раскладку по размеру экрана и боком становятся широкими
 * (у AlertDialog окно оставалось узким и циферблат обрезался — найдено
 * пользователем), поэтому окно во всю ширину; заголовок и кнопки видны всегда,
 * середина прокручивается, если боком не хватает высоты. Пояснения и прочее рядом
 * с часами — через `above`/`below` у [ClockPicker], чтобы боком они встали слева.
 */
@Composable
fun TimeDialog(
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ConsoleDialog(
        title = title,
        confirm = confirmText,
        onConfirm = onConfirm,
        confirmEnabled = confirmEnabled,
        dismiss = stringResource(Res.string.action_cancel),
        onDismissRequest = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/**
 * Выбранное на часах время. Обёртка над TimePickerState: тот помечен в
 * Material 3 экспериментальным — пусть его касается только этот файл.
 */
@OptIn(ExperimentalMaterial3Api::class)
class ClockState internal constructor(internal val picker: TimePickerState) {
    val time: LocalTime get() = LocalTime(picker.hour, picker.minute)
}

/** 24 или 12 часов — как в настройках телефона; переживает поворот. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberClockState(initial: LocalTime): ClockState = ClockState(
    rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = systemUses24Hour(),
    ),
)

/**
 * Часы-циферблат; раскладку (узкая / широкая) выбирают сами по экрану. Сами часы —
 * Material, вид — пульта: циферблат лежит на корпусе часов со стрелкой ([ClockBody]:
 * ободок и фон, без рисок — решение пользователя), цифры времени без подложки
 * (выбранная — янтарная), стрелка янтарная, цифры моноширинные, как на табло.
 *
 * Свой круг Material прозрачный, а корпус подложен под него снизу: место круга в
 * раскладке TimePicker — внизу по центру с полем [DIAL_BOTTOM] (узкая) или ровно у
 * правого края по центру высоты (широкая; раньше круг был сдвинут на 8 dp вправо и
 * вверх, после обновления material3 — нет, корпус съехал с цифр — найдено пользователем
 * 2026-11-18). Сверено снимками; после обновления material3 — сверить снова.
 *
 * Боком часы не помещаются по высоте окна, на узком экране (360 dp и меньше) — по ширине:
 * уменьшаем их целиком ([fitScale]), касания уменьшаются вместе с рисунком (слой).
 *
 * Что ещё есть в окне рядом с часами (вкладки, подпись, «Начнётся в…») — [above] и
 * [below]: прямо — над и под часами, боком — столбиком слева, на пустом месте у цифр
 * времени (решение пользователя 2026-11-18). Иначе боком им не хватало высоты: низ
 * циферблата уходил под кнопки, «Начнётся в…» было видно только прокруткой.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockPicker(
    state: ClockState,
    above: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    val layout = TimePickerDefaults.layoutType()
    if (layout == TimePickerLayoutType.Vertical) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (above != null) {
                above()
                Spacer(Modifier.height(Dimens.gapLarge))
            }
            Dial(state, layout)
            if (below != null) {
                Spacer(Modifier.height(Dimens.gap))
                below()
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gapLarge)) {
            if (above != null || below != null) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.gapLarge)) {
                    above?.invoke()
                    below?.invoke()
                }
            }
            Dial(state, layout)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dial(state: ClockState, layout: TimePickerLayoutType) {
    val vertical = layout == TimePickerLayoutType.Vertical
    // Поля под корпус: он шире круга Material на [ring] с каждой стороны
    val ring = (DIAL * BODY_TO_DIAL - DIAL) / 2
    // Снизу — место под тень корпуса: середина окна прокручивается и обрезает всё, что
    // за её краем, — тень резалась над кнопками (замечание пользователя)
    val bezelBelow = if (vertical) ring - DIAL_BOTTOM else ring
    val bottom = maxOf(ring, SHADOW_BELOW + bezelBelow)
    // Высота окна без заголовка, кнопок и полей — сколько остаётся часам
    val room = windowSizeDp().height - DIALOG_CHROME
    // Узкий экран (360 dp и меньше): часы с корпусом шире окна — уменьшаем их целиком, как боком
    // (решение пользователя 2026-11-24). Сжатый по ширине TimePicker сдвигал кружок выбранного часа с цифры
    BoxWithConstraints(if (vertical) Modifier.fillMaxWidth() else Modifier, contentAlignment = Alignment.Center) {
        val byWidth = if (vertical) maxWidth / (DIAL + ring * 2) else 1f
        val byHeight = if (vertical) 1f else room / (DIAL + ring + bottom)
        val scale = minOf(byWidth, byHeight).coerceIn(MIN_SCALE, 1f)
        DialBody(state, layout, ring, bottom, scale)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialBody(state: ClockState, layout: TimePickerLayoutType, ring: Dp, bottom: Dp, scale: Float) {
    val c = ConsoleTheme.colors
    val type = MaterialTheme.typography
    val vertical = layout == TimePickerLayoutType.Vertical
    Box(
        Modifier
            .fitScale(scale)
            .padding(start = ring, top = ring, end = ring, bottom = bottom),
    ) {
        // Размер задают часы, корпус выходит за них на [ring] — под него поля снаружи
        Box(Modifier.matchParentSize(), contentAlignment = if (vertical) Alignment.BottomCenter else Alignment.CenterEnd) {
            ClockBody(
                DIAL,
                Modifier
                    .wrapContentSize(unbounded = true)
                    .offset(
                        x = if (vertical) 0.dp else ring,
                        y = if (vertical) ring - DIAL_BOTTOM else 0.dp,
                    ),
            )
        }
        // Двоеточие TimePicker красит цветом onSurface — делаем его как невыбранные цифры (решение пользователя)
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.copy(onSurface = c.text500),
            typography = type.copy(displayLarge = type.displayLarge.copy(fontFamily = MonoFamily)),
        ) {
            TimePicker(
                state = state.picker,
                layoutType = layout,
                colors = TimePickerDefaults.colors(
                    clockDialColor = Color.Transparent,
                    clockDialSelectedContentColor = c.text900,
                    clockDialContentColor = c.text400,
                    selectorColor = c.amber500,
                    containerColor = Color.Transparent,
                    periodSelectorBorderColor = c.line,
                    periodSelectorSelectedContainerColor = c.pressed,
                    periodSelectorContainerColor = Color.Transparent,
                    periodSelectorSelectedContentColor = c.amberText,
                    periodSelectorContentColor = c.text500,
                    timeSelectorSelectedContainerColor = Color.Transparent,
                    timeSelectorContainerColor = Color.Transparent,
                    timeSelectorSelectedContentColor = c.amberText,
                    timeSelectorContentColor = c.text500,
                ),
            )
        }
    }
}

/** Круг циферблата Material (ClockDialContainerSize) и его место в раскладках. */
private val DIAL = 256.dp
private val DIAL_BOTTOM = 24.dp

/** Заголовок, кнопки, поля окна и полосы системы — часть высоты экрана, что не достаётся часам. */
private val DIALOG_CHROME = 190.dp
private const val MIN_SCALE = 0.6f

/** Уменьшить всё целиком (и место в раскладке, и рисунок, и касания) в [scale] раз. */
private fun Modifier.fitScale(scale: Float): Modifier = if (scale >= 1f) this else layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    layout((placeable.width * scale).roundToInt(), (placeable.height * scale).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** Насколько тень корпуса (ConsoleDepth.bezel: сдвиг 26 + размытие 30 − сжатие 16) уходит ниже него. */
private val SHADOW_BELOW = 40.dp
