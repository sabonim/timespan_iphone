package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.resources.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.tracking
import com.sabonim.timespan.core.ui.theme.MonoFamily

/**
 * Строки экранов настроек: один вид на всё приложение — по макету пользователя:
 * янтарная подпись раздела, под ней выпуклая карточка со строками; название
 * строки — шильдик, пояснение — мелким серым под ним.
 */

/** Раздел верхнего уровня: подпись и карточка со строками; без подписи — продолжение раздела выше. */
@Composable
fun SettingsSection(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap)) {
        if (title != null) {
            SectionLabel(title, Modifier.padding(horizontal = Dimens.gapSmall))
            Spacer(Modifier.height(Dimens.gap))
        }
        ConsoleCard(contentPadding = PaddingValues(horizontal = Dimens.cardPad, vertical = Dimens.gapSmall), content = content)
    }
}

/** Подраздел внутри карточки (раскрывающегося раздела): подпись без своей карточки. */
@Composable
fun SettingsSubsection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(vertical = Dimens.gap)) {
        SectionLabel(title)
        Spacer(Modifier.height(Dimens.gap))
        content()
    }
}

/** Тонкая черта между строками в карточке (line-soft макета). */
@Composable
fun CardDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, color = ConsoleTheme.colors.lineSoft)
}

/** Раздел, который раскрывается по стрелке: название, содержимое и открыт ли он при первом показе. */
class ExpandableSection(
    val title: String,
    val initiallyExpanded: Boolean = false,
    val content: @Composable ColumnScope.() -> Unit,
)

/**
 * Разделы, которые раскрываются по стрелке (решение пользователя: категории в
 * основных настройках). Карточки — как в макете: свёрнутые разделы идут строками
 * одной карточки через черту, раскрытый раздел замыкает свою карточку, следующие —
 * в новой. Открытость переживает поворот и выгрузку процесса; список разделов
 * постоянный — открытость помнится по номеру.
 */
@Composable
fun ExpandableSettingsGroup(sections: List<ExpandableSection>, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(BooleanArray(sections.size) { sections[it].initiallyExpanded }) }
    val cards = settingsCards(sections.size, expanded)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
        cards.forEach { card ->
            ConsoleCard {
                card.forEachIndexed { n, i ->
                    if (n > 0) CardDivider()
                    ExpandableSectionBody(sections[i], expanded.getOrElse(i) { false }) {
                        expanded = expanded.copyOf(sections.size).also { it[i] = !it[i] }
                    }
                }
            }
        }
    }
}

/** Номера разделов по карточкам: раскрытый раздел замыкает свою карточку. */
internal fun settingsCards(count: Int, expanded: BooleanArray): List<List<Int>> = buildList {
    var card = mutableListOf<Int>()
    repeat(count) { i ->
        card += i
        if (expanded.getOrElse(i) { false }) {
            add(card)
            card = mutableListOf()
        }
    }
    if (card.isNotEmpty()) add(card)
}

@Composable
private fun ColumnScope.ExpandableSectionBody(section: ExpandableSection, expanded: Boolean, onToggle: () -> Unit) {
    val c = ConsoleTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(vertical = Dimens.rowPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CardHeading(section.title, Modifier.weight(1f).semantics { heading() })
        Icon(
            if (expanded) AppIcons.KeyboardArrowUp else AppIcons.KeyboardArrowDown,
            contentDescription = stringResource(if (expanded) Res.string.action_collapse else Res.string.action_expand),
            tint = if (expanded) c.amberText else c.text500,
        )
    }
    AnimatedVisibility(visible = expanded) {
        Column(Modifier.padding(bottom = Dimens.gap)) {
            CardDivider()
            section.content(this)
        }
    }
}

/** Переход на отдельный экран настроек или действие — строка со стрелкой. */
@Composable
fun SettingsLinkRow(title: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ROW_ALPHA)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = Dimens.rowPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
    ) {
        CardHeading(title, Modifier.weight(1f))
        Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = ConsoleTheme.colors.text500)
    }
}

private const val DISABLED_ROW_ALPHA = 0.38f

/** Название строки настроек — шильдик (lp-label макета). */
@Composable
fun RowLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = MonoFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            letterSpacing = tracking(0.08f),
        ),
        color = ConsoleTheme.colors.text300,
        modifier = modifier,
    )
}

/**
 * Название настройки, под ним серое пояснение ([hint]) или «?» рядом ([help]),
 * справа — управление ([trailing]).
 */
@Composable
fun SettingRow(
    title: String,
    hint: String? = null,
    help: String? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.gapSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RowLabel(title, Modifier.weight(1f, fill = false))
                if (help != null) HelpButton(title, help)
            }
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = ConsoleTheme.colors.text500)
            }
        }
        trailing()
    }
}

@Composable
fun SwitchSettingRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String? = null, help: String? = null) {
    SettingRow(title, hint, help) { ConsoleSwitch(checked = checked, onCheckedChange = onChange, label = title) }
}

/** «?» — пояснение в окне: длинный текст не загромождает список настроек. */
@Composable
fun HelpButton(title: String, text: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    // Значок без подложки (так тише в строке), палец попадает по 48 dp
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = { open = true }),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.HelpOutline,
            // С названием строки: «?» на экране несколько, вслух их иначе не различить
            contentDescription = stringResource(Res.string.action_explain, title),
            tint = ConsoleTheme.colors.text600,
            modifier = Modifier.size(Dimens.helpIcon),
        )
    }
    if (open) {
        ConsoleDialog(
            title = title,
            text = text,
            confirm = stringResource(Res.string.action_ok),
            onConfirm = { open = false },
            onDismissRequest = { open = false },
        )
    }
}

/**
 * «−  значение  +»: ширина значения постоянна, чтобы кнопки не прыгали. Подписи клавиш —
 * с названием строки («Меньше: Работа»): таких пар на экране несколько.
 */
@Composable
fun Stepper(
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    canDecrease: Boolean,
    canIncrease: Boolean,
    decreaseLabel: String,
    increaseLabel: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gapSmall)) {
        RoundKey(AppIcons.Remove, decreaseLabel, onDecrease, size = Dimens.roundKeySmall, enabled = canDecrease)
        Text(
            DurationFormatter.mono(value, currentLocale()),
            Modifier.widthIn(min = Dimens.stepperValue).semantics { contentDescription = value },
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFamily),
            color = ConsoleTheme.colors.text200,
            textAlign = TextAlign.Center,
        )
        // «+» — такая же клавиша, как «−» (решение пользователя 2026-11-24: янтарная читалась как «правильный ответ»)
        RoundKey(AppIcons.Add, increaseLabel, onIncrease, size = Dimens.roundKeySmall, enabled = canIncrease)
    }
}
