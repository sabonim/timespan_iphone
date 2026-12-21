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
import androidx.compose.ui.text.input.TextFieldValue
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
 * (клавиатура вставляет эмодзи целиком, со всеми частями). Буквы, цифры и знаки иконкой
 * не становятся — поле очищается: клавиатура может открыться буквенной. Пока идёт набор
 * с подбором (японский, корейский) — ждём, чем он кончится.
 */
@Composable
fun EmojiGrid(onPicked: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    val focus = remember { FocusRequester() }
    var field by remember { mutableStateOf(TextFieldValue("")) }
    val text = field.text
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(modifier.padding(Dimens.screenPadding), contentAlignment = Alignment.TopCenter) {
        BasicTextField(
            value = field,
            onValueChange = { value ->
                if (value.composition != null) {
                    field = value
                } else {
                    val emoji = pickedEmoji(value.text)
                    field = if (emoji != null) value else TextFieldValue("")
                    emoji?.let(onPicked)
                }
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
 * Набранный текст — эмодзи? Тогда он сам (без пробелов по краям), иначе null.
 * Эмодзи — хотя бы один знак из блоков эмодзи Unicode и ни одной буквы; цифра — только
 * в «клавише» (1️⃣ = «1», FE0F, 20E3). Блоки — unicode.org/Public/emoji/latest/emoji-sequences.txt.
 */
internal fun pickedEmoji(text: String): String? {
    val value = text.trim()
    if (value.isEmpty()) return null
    val keycap = '\u20E3' in value
    var hasEmoji = false
    var i = 0
    while (i < value.length) {
        val ch = value[i]
        val code: Int
        if (ch.isHighSurrogate() && i + 1 < value.length && value[i + 1].isLowSurrogate()) {
            code = 0x10000 + ((ch.code - 0xD800) shl 10) + (value[i + 1].code - 0xDC00)
            i += 2
        } else {
            code = ch.code
            i += 1
            // Сначала список эмодзи: ℹ (2139) по Unicode — буква (категория Ll)
            if (!isEmojiCode(code) && (ch.isLetter() || ch.isWhitespace())) return null
            if (ch.isDigit() || ch == '#' || ch == '*') {
                if (!keycap) return null
                continue
            }
        }
        if (isEmojiCode(code)) hasEmoji = true
    }
    return if (hasEmoji) value else null
}

private fun isEmojiCode(code: Int): Boolean =
    code >= 0x1F000 && code <= 0x1FAFF || // смайлы, люди, животные, еда, транспорт, флаги, символы
        code in 0x2600..0x27BF || // ☀ ☕ ✈ ✏ ❤ и другие
        code in 0x2300..0x23FF || // ⌚ ⏰ ⏳
        code in 0x2B00..0x2BFF || // ⬆ ⭐ ⭕
        code in 0x2190..0x21FF || code in 0x2934..0x2935 || // стрелки
        code in 0x25A0..0x25FF || // ▶ ◀ ◻
        code == 0x20E3 || code == 0x00A9 || code == 0x00AE || code == 0x203C || code == 0x2049 ||
        code == 0x2122 || code == 0x2139 || code == 0x24C2 || code == 0x3030 || code == 0x303D ||
        code == 0x3297 || code == 0x3299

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
