package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.ui.AppLanguage
import com.sabonim.timespan.core.ui.LanguageController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource

import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.data.settings.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import androidx.compose.foundation.selection.selectableGroup
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.Dp

/**
 * Язык — выпадающим списком (решение пользователя 2026-11-18: языков станет много,
 * таблетки в ряд не поместятся): клавиша с текущим языком и стрелкой, по нажатию —
 * меню пульта; каждый язык назван на нём самом.
 */
@Composable
fun LanguagePicker(modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    var current by remember { mutableStateOf(LanguageController.current()) }
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        ConsoleKey(
            onClick = { open = true },
            modifier = Modifier.heightIn(min = Dimens.chipHeight),
            small = true,
            role = Role.DropdownList,
        ) {
            Row(
                Modifier.padding(start = Dimens.chipPadSide, end = Dimens.gap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.gapSmall),
            ) {
                // Вслух — «Язык: English»: одно название языка не говорит, что это за список
                val spoken = stringResource(Res.string.language_spoken, languageName(current))
                Text(
                    languageName(current),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.amberText,
                    maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = spoken },
                )
                Icon(AppIcons.KeyboardArrowDown, contentDescription = null, tint = c.text500, modifier = Modifier.size(Dimens.buttonIcon))
            }
        }
        ConsoleMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun Item(language: AppLanguage, padSide: Dp = Dimens.menuItemPadSide) = ConsoleMenuItem(
                text = languageName(language),
                selected = language == current,
                padSide = padSide,
                onClick = {
                    open = false
                    if (language != current) {
                        current = language
                        LanguageController.set(language)
                    }
                },
            )
            // «Как в системе» — во всю ширину, языки — в две колонки сверху вниз (решение пользователя 2026-12-05):
            // 16 пунктов в столбик на 360×640 не влезали, хинди было видно только прокруткой
            Item(AppLanguage.SYSTEM)
            val languages = AppLanguage.entries - AppLanguage.SYSTEM
            val leftCount = (languages.size + 1) / 2
            Row(Modifier.fillMaxWidth()) {
                listOf(languages.take(leftCount), languages.drop(leftCount)).forEach { column ->
                    Column(Modifier.weight(1f)) { column.forEach { Item(it, Dimens.menuItemPadSideNarrow) } }
                }
            }
        }
    }
}

@Composable
private fun languageName(language: AppLanguage): String = when (language) {
    AppLanguage.SYSTEM -> stringResource(Res.string.language_system)
    AppLanguage.RU -> stringResource(Res.string.language_name_ru)
    AppLanguage.EN -> stringResource(Res.string.language_name_en)
    AppLanguage.DE -> stringResource(Res.string.language_name_de)
    AppLanguage.ES -> stringResource(Res.string.language_name_es)
    AppLanguage.IT -> stringResource(Res.string.language_name_it)
    AppLanguage.FR -> stringResource(Res.string.language_name_fr)
    AppLanguage.PT -> stringResource(Res.string.language_name_pt)
    AppLanguage.ID -> stringResource(Res.string.language_name_id)
    AppLanguage.AR -> stringResource(Res.string.language_name_ar)
    AppLanguage.JA -> stringResource(Res.string.language_name_ja)
    AppLanguage.KO -> stringResource(Res.string.language_name_ko)
    AppLanguage.TH -> stringResource(Res.string.language_name_th)
    AppLanguage.VI -> stringResource(Res.string.language_name_vi)
    AppLanguage.HI -> stringResource(Res.string.language_name_hi)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemePicker(current: ThemeMode, onSelect: (ThemeMode) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier = modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Dimens.gap), verticalArrangement = Arrangement.spacedBy(Dimens.gap)) {
        ThemeMode.entries.forEach { mode ->
            ChoiceChip(
                text = stringResource(
                    when (mode) {
                        ThemeMode.SYSTEM -> Res.string.theme_system
                        ThemeMode.LIGHT -> Res.string.theme_light
                        ThemeMode.DARK -> Res.string.theme_dark
                    },
                ),
                selected = mode == current,
                onClick = { onSelect(mode) },
            )
        }
    }
}
