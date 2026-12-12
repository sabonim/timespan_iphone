package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.resources.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import com.sabonim.timespan.core.ui.theme.ConsoleTheme

import com.sabonim.timespan.core.ui.theme.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sabonim.timespan.core.ui.LocalDarkTheme
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.Dimens

/**
 * Эмодзи — с клавиатуры iPhone (PLAN.md, раздел 4: окна выбора эмодзи от Google здесь нет).
 * Поле получает фокус само, клавиатура открывается; первый набранный эмодзи и становится иконкой
 * (клавиатура вставляет эмодзи целиком, со всеми частями).
 */
@Composable
fun EmojiGrid(onPicked: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(modifier.padding(Dimens.screenPadding), contentAlignment = Alignment.TopCenter) {
        BasicTextField(
            value = text,
            onValueChange = { value ->
                text = value
                value.trim().takeIf { it.isNotEmpty() }?.let(onPicked)
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.displayMedium.copy(textAlign = TextAlign.Center, color = c.text900),
            cursorBrush = SolidColor(c.amber500),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center) {
                    if (text.isEmpty()) Text(stringResource(Res.string.emoji_pick_hint), style = MaterialTheme.typography.displayMedium)
                    inner()
                }
            },
        )
    }
}

/**
 * Палитра цвета дела из [ActivityPalette] (макет: «ЦВЕТ ОБВОДКИ», по 7 в ряд):
 * кружок — фон иконки под тему, обводка — цвет дела; у выбранного обводка
 * толще и галочка того же цвета.
 */
@Composable
fun ColorKeyPicker(selectedKey: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
    ) {
        ActivityPalette.swatches.chunked(SWATCHES_PER_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { swatch ->
                    val selected = swatch.key == selectedKey
                    val name = stringResource(swatch.name)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .size(Dimens.colorSwatch)
                                .clip(CircleShape)
                                .background(swatch.color(dark))
                                .border(
                                    if (selected) Dimens.borderSelected else Dimens.swatchRing,
                                    if (selected) swatch.chart else swatch.chart.copy(alpha = RING_ALPHA),
                                    CircleShape,
                                )
                                .selectable(selected = selected, role = Role.RadioButton) { onSelect(swatch.key) }
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(AppIcons.Check, contentDescription = null, tint = swatch.chart, modifier = Modifier.size(Dimens.buttonIcon))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val SWATCHES_PER_ROW = 7

/** Обводка невыбранного кружка — цвет дела наполовину (макет: 55 %). */
private const val RING_ALPHA = 0.55f
