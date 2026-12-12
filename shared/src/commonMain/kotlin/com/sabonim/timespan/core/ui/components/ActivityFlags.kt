package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.resources.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.sabonim.timespan.core.ui.theme.Dimens

/**
 * Столбцы галочек — одни и те же в онбординге и в «Моих активностях» (SPEC.md,
 * «Иконки активностей»): шапка-бирка над столбцами и галочки в строке. Столбцы —
 * «Серия», «Поддержка»; «Сон» — только в карточке дела (решение пользователя 2026-11-26:
 * сон у готового «Сна» стоит сам, столбец отнимал место у названий).
 */
@Composable
fun ActivityFlagsHeader(modifier: Modifier = Modifier) {
    val columns = rememberFlagColumns()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        FlagTitle(stringResource(Res.string.flag_streak_short), columns.streak)
        FlagTitle(stringResource(Res.string.flag_support_short), columns.support)
    }
}

@Composable
private fun FlagTitle(text: String, width: Dp) {
    TagLabel(text, value = "", valueHighlighted = false, textAlign = TextAlign.Center, modifier = Modifier.width(width))
}

/**
 * Название дела в строке таблицы галочек: не влезает — переносится на вторую строку (с переносом
 * слова по слогам, как принято в языке), а не обрезается многоточием (решение пользователя
 * 2026-11-26; в остальных местах приложения длинное название по-прежнему обрезается).
 */
@Composable
fun ActivityFlagsName(name: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        name,
        style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto),
        color = color,
        maxLines = FLAG_NAME_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Галочки строки — под шапкой [ActivityFlagsHeader]; [name] — дело строки, для TalkBack («Серия: Чтение»). */
@Composable
fun ActivityFlagBoxes(
    name: String,
    tracksStreak: Boolean,
    needsSupport: Boolean,
    onStreak: (Boolean) -> Unit,
    onSupport: (Boolean) -> Unit,
) {
    val columns = rememberFlagColumns()
    FlagBox(tracksStreak, onStreak, stringResource(Res.string.flag_streak), name, columns.streak)
    FlagBox(needsSupport, onSupport, stringResource(Res.string.flag_support), name, columns.support)
}

@Composable
private fun FlagBox(checked: Boolean, onChange: (Boolean) -> Unit, flag: String, name: String, width: Dp) {
    ConsoleCheck(
        checked = checked,
        onCheckedChange = onChange,
        label = stringResource(Res.string.flag_for_activity, flag, name),
        modifier = Modifier.width(width),
    )
}

internal class FlagColumns(val streak: Dp, val support: Dp)

/**
 * Ширина столбца — по надписи шапки на языке приложения, но не уже [Dimens] (там — по русским
 * надписям, плотно, решение пользователя 2026-11-25). Иначе длинное слово ломалось посреди:
 * французское «SOMME / IL». Шапка и галочки берут одну и ту же ширину. К надписи шире
 * запаса — зазор [Dimens.gap]: без него соседние надписи слипались в одну строку
 * (индонезийское «RUNTUNAN SEMANGAT»).
 */
@Composable
internal fun rememberFlagColumns(): FlagColumns {
    val measurer = rememberTextMeasurer()
    val style = tagPlateStyle()
    val density = LocalDensity.current
    val streak = plate(stringResource(Res.string.flag_streak_short))
    val support = plate(stringResource(Res.string.flag_support_short))
    return remember(streak, support, style, density) {
        fun width(text: String, min: Dp): Dp =
            maxOf(min, with(density) { measurer.measure(text, style, softWrap = false).size.width.toDp() } + Dimens.gap)
        FlagColumns(
            streak = width(streak, Dimens.flagStreakColumn),
            support = width(support, Dimens.flagSupportColumn),
        )
    }
}

/** Длиннее двух строк название в таблице не бывает даже на немецком; дальше — многоточие. */
private const val FLAG_NAME_LINES = 2
