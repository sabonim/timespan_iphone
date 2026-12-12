package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.resources.*
import androidx.compose.ui.text.TextStyle
import com.sabonim.timespan.core.ui.theme.AppText
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import com.sabonim.timespan.core.ui.theme.ConsoleColors
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Depth
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.tracking
import com.sabonim.timespan.core.ui.theme.MonoFamily

/**
 * Общие детали «пульта» из макета пользователя: выпуклая карточка, клавиши,
 * янтарная кнопка, таблетки выбора, вкладки в желобке, выключатель, галочка,
 * шапка экрана, заголовок, подпись раздела, меню, окно. Экраны берут их отсюда и сами объём не рисуют
 * (решение: общий вид — в одном месте). Цвета — [ConsoleTheme], тени — Depth.
 * Нажатая или выбранная деталь вдавливается — это и есть отклик на нажатие,
 * поэтому волны (ripple) у них нет.
 */

/** Заливка и объём детали: тени наружу под заливкой, внутрь — поверх. */
fun Modifier.console(shape: Shape, fill: Brush, depth: Depth): Modifier {
    var m = depth.drops.fold(this) { acc, s -> acc.dropShadow(shape, s) }
    m = m.background(fill, shape)
    return depth.insets.fold(m) { acc, s -> acc.innerShadow(shape, s) }
}

internal fun vertical(top: Color, bottom: Color) = Brush.verticalGradient(listOf(top, bottom))

/** Надпись-шильдик: моноширинная, заглавными, с разрядкой (lp-head, lp-eyebrow макета). */
@Composable
internal fun plate(text: String) = text.uppercase()

private val PlateStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontWeight = FontWeight.Medium)

// ---------- Карточка ----------

/** Выпуклая карточка (lp-well макета): внутри строки настроек, списки. */
@Composable
fun ConsoleCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.cardPad),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = ConsoleTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .console(CardShape, vertical(c.cardTop, c.cardBottom), c.depth.card)
            .padding(contentPadding),
        content = content,
    )
}

private val CardShape = RoundedCornerShape(Dimens.cardCorner)

// ---------- Клавиша ----------

/**
 * Клавиша: выпуклая, при нажатии и когда выбрана — вдавлена. Основа круглых
 * кнопок, тихих кнопок и таблеток выбора.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConsoleKey(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    selected: Boolean = false,
    small: Boolean = false,
    enabled: Boolean = true,
    role: Role = Role.Button,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = ConsoleTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val down = selected || pressed
    Box(
        // Палец попадает по 48 dp, даже если клавиша нарисована мельче (как у кнопок Material)
        Modifier
            .minimumInteractiveComponentSize()
            .then(modifier)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .then(
                if (down) Modifier.console(shape, SolidColor(c.pressed), c.depth.pressed)
                else Modifier.console(shape, vertical(c.knobTop, c.knobBottom), if (small) c.depth.raisedSmall else c.depth.raised),
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = role,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            // Вдавленное содержимое чуть опускается (макет: translateY 1px); у уже
            // вдавленной (выбранной) клавиши нажатие опускает ещё — иначе отклика не видно
            .offset(y = if (pressed) PRESS_SHIFT * 2 else if (down) PRESS_SHIFT else 0.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Второе место нажатия рядом с подписанной кнопкой (иконка над «Сменить иконку»): пальцу —
 * лишний простор, а TalkBack его пропускает — иначе он находит безымянную кнопку-дубль.
 */
fun Modifier.extraTapArea(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    semantics { hideFromAccessibility() }.clickable(enabled = enabled, onClick = onClick)

/** Круглая клавиша со значком: «назад», шапка главного экрана, «−». */
@Composable
fun RoundKey(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Dimens.roundKey,
    enabled: Boolean = true,
    selected: Boolean = false,
    tint: Color = ConsoleTheme.colors.text400,
    onLongClick: (() -> Unit)? = null,
) {
    ConsoleKey(onClick, modifier.size(size), enabled = enabled, selected = selected, onLongClick = onLongClick) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(size * ICON_SHARE))
    }
}

/** Тихая кнопка (lp-btn-ghost): выпуклая таблетка с надписью-шильдиком. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
) {
    val c = ConsoleTheme.colors
    ConsoleKey(onClick, modifier.heightIn(min = Dimens.buttonHeight), enabled = enabled) {
        ButtonLabel(text, c.text400, icon)
    }
}

// ---------- Янтарная кнопка ----------

/** Главная кнопка (lp-btn-primary lp-btn-calm): янтарная таблетка, надпись-шильдик. */
@Composable
fun AmberButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = ConsoleTheme.colors
    AmberSurface(onClick, modifier.heightIn(min = Dimens.buttonHeight), CircleShape, enabled) {
        ButtonLabel(text, c.text900, icon?.let { { Icon(it, null, tint = c.text900, modifier = Modifier.size(Dimens.buttonIcon)) } })
    }
}

/** Круглая янтарная кнопка со значком: «+», «Добавить», «Сохранить». */
@Composable
fun AmberRoundButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Dimens.roundKey,
    enabled: Boolean = true,
) {
    AmberSurface(onClick, modifier.size(size), CircleShape, enabled) {
        Icon(icon, contentDescription, tint = ConsoleTheme.colors.text900, modifier = Modifier.size(size * ICON_SHARE))
    }
}

@Composable
private fun AmberSurface(
    onClick: () -> Unit,
    modifier: Modifier,
    shape: Shape,
    enabled: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = ConsoleTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val down by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .then(modifier)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .then(
                if (down) Modifier.console(shape, vertical(c.amber500, c.amber400), c.depth.primaryPressed)
                else Modifier.console(shape, vertical(c.amber300, c.amber600), c.depth.primary),
            )
            .combinedClickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun ButtonLabel(text: String, color: Color, icon: (@Composable () -> Unit)?) {
    Row(
        Modifier.padding(horizontal = Dimens.buttonPadSide, vertical = Dimens.gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
    ) {
        if (icon != null) CompositionLocalProvider(LocalContentColor provides color) { icon() }
        // Надпись — в одну строку: не влезает (английский на узком экране) — шрифт мельче, а не перенос
        // со значком, оторванным от текста (решение пользователя 2026-11-24)
        Text(
            plate(text),
            style = PlateStyle.copy(fontSize = 13.sp, letterSpacing = tracking(0.18f)),
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp),
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

// ---------- Выбор ----------

/**
 * Таблетка выбора (lp-chip): выпуклая; выбранная вдавлена, надпись янтарная.
 * [spoken] — подпись вслух вместо сокращения на экране («пн» → «понедельник»).
 */
@Composable
fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    padSide: Dp = Dimens.chipPadSide,
    spoken: String? = null,
) {
    val c = ConsoleTheme.colors
    ConsoleKey(
        onClick,
        modifier
            .heightIn(min = Dimens.chipHeight)
            .semantics { this.selected = selected },
        selected = selected,
        small = true,
        enabled = enabled,
        role = Role.RadioButton,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) c.amberText else c.text400,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .padding(horizontal = padSide)
                .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
        )
    }
}

/**
 * Вкладки в желобке (lp-segbar): невыбранные выпуклые, выбранная вдавлена.
 * [weights] — доли ширины (длинным надписям — больше, как в макете).
 */
@Composable
fun SegmentedTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    weights: List<Float> = List(labels.size) { 1f },
) {
    val c = ConsoleTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .console(CircleShape, SolidColor(c.well), c.depth.slot)
            .padding(Dimens.segPad)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.segPad),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(weights[i])
                    .heightIn(min = Dimens.segHeight)
                    .then(
                        if (on) Modifier.console(CircleShape, SolidColor(c.segPressed), c.depth.segPressed)
                        else Modifier.console(CircleShape, vertical(c.knobTop, c.knobBottom), c.depth.raised),
                    )
                    .selectable(selected = on, role = Role.Tab, interactionSource = null, indication = null) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    plate(label),
                    style = PlateStyle.copy(letterSpacing = tracking(0.06f), fontWeight = if (on) FontWeight.Medium else FontWeight.Normal),
                    color = if (on) c.amberText else c.text500,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp),
                    modifier = Modifier.padding(horizontal = Dimens.gapSmall),
                )
            }
        }
    }
}

/**
 * Выключатель (lp-switch): дорожка утоплена, ручка выпуклая; включён — ручка янтарная справа.
 * [label] — что включается: TalkBack читает его вместе с ролью и состоянием (без него —
 * «выключатель, вкл.» неизвестно чего); обязателен, чтобы безымянных не было.
 */
@Composable
fun ConsoleSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = ConsoleTheme.colors
    val knob = Dimens.switchHeight - SWITCH_GAP * 2
    val x by animateDpAsState(if (checked) Dimens.switchWidth - knob - SWITCH_GAP else SWITCH_GAP, label = "switch")
    val toggle = if (onCheckedChange != null) {
        Modifier
            .semantics { contentDescription = label }
            .toggleable(checked, enabled = enabled, role = Role.Switch, interactionSource = null, indication = null, onValueChange = onCheckedChange)
    } else Modifier
    Box(modifier.minimumInteractiveComponentSize().then(toggle).alpha(if (enabled) 1f else DISABLED_ALPHA), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(Dimens.switchWidth, Dimens.switchHeight)
                .console(CircleShape, SolidColor(c.well), c.depth.inset),
        ) {
            Box(
                Modifier
                    .offset(x = x, y = SWITCH_GAP)
                    .size(knob)
                    .then(
                        if (checked) Modifier.console(CircleShape, vertical(c.amber300, c.amber600), c.depth.primaryGlow)
                        else Modifier.console(CircleShape, vertical(c.knobTop, c.knobBottom), c.depth.raisedSmall),
                    ),
            )
        }
    }
}

/** Галочка (chk макета): пустая — ямка, отмеченная — янтарная с галкой. [label] — как у [ConsoleSwitch]. */
@Composable
fun ConsoleCheck(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = ConsoleTheme.colors
    val shape = RoundedCornerShape(Dimens.checkCorner)
    val toggle = if (onCheckedChange != null) {
        Modifier.semantics { contentDescription = label }.toggleable(checked, enabled = enabled, role = Role.Checkbox, interactionSource = null, indication = null, onValueChange = onCheckedChange)
    } else Modifier
    Box(modifier.minimumInteractiveComponentSize().then(toggle).alpha(if (enabled) 1f else DISABLED_ALPHA), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(Dimens.check)
                .then(
                    if (checked) Modifier.console(shape, vertical(c.amber300, c.amber600), c.depth.primaryGlow)
                    else Modifier.console(shape, SolidColor(c.slot), c.depth.slot),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(AppIcons.Check, null, tint = c.text900, modifier = Modifier.size(Dimens.check * ICON_SHARE))
        }
    }
}

/**
 * Плитка-образец (lp-channel макета): вид таймера, циферблат помодоро. Выпуклая;
 * выбранная вдавлена, подпись янтарная.
 */
@Composable
fun SampleTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = ConsoleTheme.colors
    ConsoleKey(
        onClick,
        modifier.semantics { this.selected = selected },
        shape = RoundedCornerShape(Dimens.sampleCorner),
        selected = selected,
        role = Role.RadioButton,
    ) {
        Column(Modifier.padding(Dimens.gap), horizontalAlignment = Alignment.CenterHorizontally) {
            // Образец молчит: его время вслух — лишний шум, плитку называет подпись
            Box(Modifier.clearAndSetSemantics {}) { content() }
            Text(
                plate(label),
                style = PlateStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking(0.14f)),
                color = if (selected) c.amberText else c.text500,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.padding(top = Dimens.gapSmall),
            )
        }
    }
}

// ---------- Надписи ----------

/** Шапка экрана: круглая «назад», название шильдиком, справа — свои кнопки. */
@Composable
fun ConsoleTopBar(
    title: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = Dimens.screenPadding, vertical = Dimens.headerPadVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.headerGap),
    ) {
        if (onBack != null) {
            RoundKey(AppIcons.ArrowBack, stringResource(Res.string.action_back), onBack)
        }
        if (title != null) {
            Text(
                plate(title),
                style = PlateStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking(0.16f)),
                color = ConsoleTheme.colors.text200,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
        } else {
            Box(Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.headerGap), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/**
 * Заголовок экрана или окна (lp-head макета): шильдик светлым, «ПОМОДОРО В ПРОЦЕССЕ»,
 * «ОТЛИЧНАЯ РАБОТА!». Размер — [Dimens] (headScreen, headPraise…).
 */
@Composable
fun ConsoleHeadline(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    Text(
        plate(text),
        style = PlateStyle.copy(fontSize = size, fontWeight = FontWeight.Normal, letterSpacing = tracking(0.16f), lineHeight = size * HEAD_LINE),
        color = ConsoleTheme.colors.text200,
        textAlign = textAlign,
        modifier = modifier.semantics { heading() },
    )
}

/** Подпись раздела (lp-eyebrow): шильдик, янтарный. */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = ConsoleTheme.colors.amberText,
    textAlign: TextAlign? = null,
) {
    Text(
        plate(text),
        style = LocalTextStyle.current.merge(PlateStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking(LABEL_SPACING))),
        color = color,
        textAlign = textAlign,
        modifier = modifier.semantics { heading() },
    )
}

/**
 * Ссылка-шильдик со стрелкой (янтарная, как «Если напоминания не приходят →» в макете);
 * без стрелки ([arrow] = false) — «СМЕНИТЬ ИКОНКУ» под иконкой дела. [spoken] — подпись вслух,
 * когда короткой надписи без соседнего текста не понять («Разрешить» — что именно).
 */
@Composable
fun LinkLabel(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    arrow: Boolean = true,
    enabled: Boolean = true,
    spoken: String? = null,
) {
    val c = ConsoleTheme.colors
    Row(
        modifier
            .heightIn(min = Dimens.chipHeight)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
    ) {
        // Длинная ссылка — обычным шрифтом, как длинные бирки ([isSentence])
        val sentence = isSentence(text)
        Text(
            if (sentence) text else plate(text),
            style = if (sentence) MaterialTheme.typography.bodyMedium else PlateStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking(0.16f)),
            color = c.amberText,
            modifier = Modifier
                .weight(1f, fill = false)
                .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
        )
        if (arrow) Icon(AppIcons.ArrowForward, null, tint = c.amberText, modifier = Modifier.size(Dimens.buttonIcon))
    }
}

/**
 * Пояснение в утопленной панели с винтами внизу (макет: «Как это работает» в «Моих
 * активностях», «Как работает метод» в помодоро): значок и янтарная подпись, под ними текст.
 */
@Composable
fun AboutPanel(title: String, text: String, icon: @Composable () -> Unit, modifier: Modifier = Modifier) {
    InsetPanel(modifier.fillMaxWidth(), screwsBelow = true) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = Dimens.cardPad, end = Dimens.cardPad, top = Dimens.cardGap, bottom = Dimens.panelPadBottom + Dimens.gap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
                icon()
                SectionLabel(title)
            }
            Spacer(Modifier.height(Dimens.gap))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = ConsoleTheme.colors.text400)
        }
    }
}

/**
 * Поле ввода (lp-field макета): утоплено, курсор янтарный; над ним — бирка [label]
 * («НАЗВАНИЕ»). [modifier] — у самого поля (фокус, приём стикеров). Бирка — и имя поля
 * для TalkBack (иначе он говорит лишь «поле ввода»), поэтому обязательна.
 */
@Composable
fun ConsoleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val c = ConsoleTheme.colors
    FieldWithLabel(label) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = keyboardOptions,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text200),
            cursorBrush = SolidColor(c.amber500),
            modifier = modifier.fieldLook(c).semantics { contentDescription = label },
            decorationBox = { field -> FieldPadding { field() } },
        )
    }
}

/** То же поле на [TextFieldState] — когда нужен приём картинок с клавиатуры (стикер). */
@Composable
fun ConsoleTextField(state: TextFieldState, label: String, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    FieldWithLabel(label) {
        BasicTextField(
            state = state,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text200),
            cursorBrush = SolidColor(c.amber500),
            modifier = modifier.fieldLook(c).semantics { contentDescription = label },
            decorator = { field -> FieldPadding { field() } },
        )
    }
}

@Composable
private fun FieldWithLabel(label: String, field: @Composable () -> Unit) {
    Column {
        // Бирку TalkBack не читает отдельно: это имя самого поля
        TagLabel(
            label,
            value = "",
            valueHighlighted = false,
            modifier = Modifier.padding(horizontal = Dimens.gapSmall, vertical = Dimens.gap).semantics { hideFromAccessibility() },
        )
        field()
    }
}

private fun Modifier.fieldLook(c: ConsoleColors): Modifier =
    fillMaxWidth()
        .heightIn(min = Dimens.fieldHeight)
        .console(RoundedCornerShape(Dimens.fieldCorner), SolidColor(c.well), c.depth.inset)

@Composable
private fun FieldPadding(field: @Composable () -> Unit) {
    Box(Modifier.padding(horizontal = Dimens.fieldPadSide), contentAlignment = Alignment.CenterStart) { field() }
}

/** Заголовок внутри карточки (раскрывающийся раздел, lp-head 12 px): шильдик, светлый. */
@Composable
fun CardHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        plate(text),
        style = PlateStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking(0.14f)),
        color = ConsoleTheme.colors.text200,
        modifier = modifier,
    )
}

/**
 * Подпись-бирка (lp-tag): шильдик блёклый, значение в нём светлее — «С 13:29»
 * у идущего дела — или [valueColor] («СЕССИЯ 1/4» — янтарным). [value] должен входить в [text].
 */
@Composable
fun TagLabel(
    text: String,
    value: String,
    modifier: Modifier = Modifier,
    valueHighlighted: Boolean = true,
    textAlign: TextAlign? = null,
    valueColor: Color = ConsoleTheme.colors.text300,
) {
    val c = ConsoleTheme.colors
    // Шильдик (капс с разрядкой) — только для коротких ярлыков; фраза длиннее трёх слов — обычным
    // шрифтом, как подсказки (решение пользователя 2026-11-24: «ВЫСПАЛИСЬ (7Ч И БОЛЬШЕ) — 12 НОЧЕЙ ИЗ 14» читалась трудно)
    val sentence = isSentence(text)
    val shown = if (sentence) text else plate(text)
    val at = if (valueHighlighted) shown.indexOf(if (sentence) value else plate(value)) else -1
    Text(
        buildAnnotatedString {
            append(shown)
            if (at >= 0) addStyle(SpanStyle(color = valueColor), at, at + value.length)
        },
        style = if (sentence) MaterialTheme.typography.bodyMedium else tagPlateStyle(),
        color = c.text500,
        textAlign = textAlign,
        modifier = modifier,
    )
}

/** Стиль бирки-шильдика [TagLabel] (капс с разрядкой) — и для замера её ширины ([rememberFlagColumns]). */
@Composable
internal fun tagPlateStyle(): TextStyle = PlateStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking(LABEL_SPACING))

/**
 * Больше [PLATE_MAX_WORDS] слов (числа тоже слова, «—» и «·» — нет) — это фраза, а не ярлык. В японском
 * пробелов между словами нет, и целое предложение считалось одним словом — шильдиком; там фраза — больше
 * [PLATE_MAX_CJK] знаков иероглифами и каной (японское слово — два-три знака). В тайском тоже нет пробелов
 * между словами (пробел — между фразами): фраза — больше [PLATE_MAX_THAI] тайских букв без значков над и под
 * строкой (тайское слово — четыре-пять букв). Во вьетнамском наоборот: пробел — между слогами, слово — обычно
 * два слога, и короткая подпись «Mỗi ngày có làm» считалась фразой; во вьетнамском тексте (его выдают буквы,
 * которых нет в других языках, [isVietnamese]) фраза — больше [PLATE_MAX_VI_SYLLABLES] слогов.
 */
internal fun isSentence(text: String): Boolean =
    text.split(WHITESPACE).count { word -> word.any { it.isLetterOrDigit() } } >
        (if (isVietnamese(text)) PLATE_MAX_VI_SYLLABLES else PLATE_MAX_WORDS) ||
        text.count { it.code in CJK_SCRIPTS_START..CJK_SCRIPTS_END || isIdeograph(it) } > PLATE_MAX_CJK ||
        text.count { it.code in THAI_START..THAI_END && it.category != CharCategory.NON_SPACING_MARK } > PLATE_MAX_THAI

/**
 * Иероглиф (как `Character.isIdeographic` Java, которого нет в общем коде Kotlin): блоки CJK Unified
 * Ideographs, расширение A и совместимые иероглифы (unicode.org/charts) — для подписей их хватает.
 */
private fun isIdeograph(c: Char): Boolean = c.code in 0x3400..0x4DBF || c.code in 0x4E00..0x9FFF || c.code in 0xF900..0xFAFF

private val WHITESPACE = Regex("""\s+""")
private const val PLATE_MAX_WORDS = 3
private const val PLATE_MAX_CJK = 8
private const val PLATE_MAX_THAI = 15
private const val PLATE_MAX_VI_SYLLABLES = 4

/**
 * Буквы только вьетнамского письма: ă, đ, ơ, ư и гласные с тоном из блока Latin Extended Additional
 * (U+1EA0–U+1EF9: ạ, ế, ữ…). «Số ngày có làm» — вьетнамский; «Café», «Português» — нет.
 */
private fun isVietnamese(text: String): Boolean =
    text.any { it.code in VI_TONED_START..VI_TONED_END || it.lowercaseChar() in VI_LETTERS }

private const val VI_TONED_START = 0x1EA0
private const val VI_TONED_END = 0x1EF9
private const val VI_LETTERS = "ăđơư"
/** Хирагана и катакана (U+3040–U+30FF). */
private const val CJK_SCRIPTS_START = 0x3040
private const val CJK_SCRIPTS_END = 0x30FF
/** Тайское письмо (U+0E00–U+0E7F). */
private const val THAI_START = 0x0E00
private const val THAI_END = 0x0E7F

/**
 * Разрядка подписей-шильдиков (ярлыки разделов, бирки). Была 0,2 em — везде, кроме меню, выглядела
 * слишком разреженной (решение пользователя 2026-11-24).
 */
private const val LABEL_SPACING = 0.12f

/** Выпуклый кружок без нажатия (ico-raised): подставка под иконку дела. */
@Composable
fun RaisedDisc(modifier: Modifier = Modifier, size: Dp = Dimens.roundKey, content: @Composable BoxScope.() -> Unit) {
    val c = ConsoleTheme.colors
    Box(
        modifier
            .size(size)
            .console(CircleShape, vertical(c.knobTop, c.knobBottom), c.depth.raised),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

// ---------- Меню ----------

/**
 * Всплывающее меню пульта (lp-well popup макета): выпуклая карточка с пунктами.
 * Окно и место у якоря — от Material (DropdownMenu), вид — свой: у Material
 * подложка прозрачная, без тени, карточку и тень рисуем сами с запасом по краям.
 */
@Composable
fun ConsoleMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = ConsoleTheme.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier
                .padding(horizontal = MENU_SHADOW_ROOM)
                .padding(top = MENU_SHADOW_TOP, bottom = MENU_SHADOW_BOTTOM)
                .widthIn(min = Dimens.menuMinWidth)
                .console(CardShape, vertical(c.cardTop, c.cardBottom), c.depth.popup)
                .padding(Dimens.menuPad)
                .width(IntrinsicSize.Max),
            content = content,
        )
    }
}

/** Заголовок меню (lp-eyebrow со значком): не нажимается. */
@Composable
fun ConsoleMenuHeader(text: String, icon: ImageVector? = null) {
    val c = ConsoleTheme.colors
    Row(
        Modifier
            .padding(horizontal = Dimens.menuItemPadSide, vertical = Dimens.gap)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
    ) {
        if (icon != null) Icon(icon, null, tint = c.amberText.copy(alpha = HEADER_ICON_ALPHA), modifier = Modifier.size(Dimens.menuHeaderIcon))
        Text(plate(text), style = PlateStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking(LABEL_SPACING)), color = c.text400)
    }
}

/**
 * Пункт меню: светлый текст; [selected] — вдавлен, надпись янтарная (lp-seg-on),
 * так видно, что сейчас действует. [trailing] — блёклая цифра справа «(07:30)». [padSide] — отступ надписи
 * от краёв пункта (в меню из двух колонок — уже).
 */
@Composable
fun ConsoleMenuItem(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    trailing: String? = null,
    padSide: Dp = Dimens.menuItemPadSide,
) {
    val c = ConsoleTheme.colors
    val shape = RoundedCornerShape(Dimens.menuItemCorner)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.menuItemHeight)
            .then(if (selected) Modifier.console(shape, SolidColor(c.pressed), c.depth.pressed) else Modifier)
            .clip(shape)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = padSide),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gapSmall),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) c.amberText else c.text300,
        )
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.bodyLarge.merge(PlateStyle.copy(fontWeight = FontWeight.Normal)), color = c.text500)
        }
    }
}

/** Черта между группами пунктов. */
@Composable
fun ConsoleMenuDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.menuItemPadSide, vertical = Dimens.gapSmall)
            .height(Dimens.borderThin)
            .background(ConsoleTheme.colors.lineSoft),
    )
}

// ---------- Окно ----------

/**
 * Окно пульта (popup макета, «Круг помодоро пройден») — все окна приложения:
 * выпуклая карточка поверх затемнения; значок и заголовок, пояснение, [content]
 * (лампочки, часы, поле), справа внизу — тихая кнопка [dismiss] и янтарная [confirm]
 * (без неё — окно только с тихой, например выбор дела). Заголовок и кнопки видны
 * всегда, середина прокручивается, если не влезает (боком). Закрывается и мимо
 * кнопок — [onDismissRequest].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConsoleDialog(
    title: String,
    confirm: String?,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    dismiss: String? = null,
    onDismiss: () -> Unit = onDismissRequest,
    text: String? = null,
    confirmEnabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = ConsoleTheme.colors
    ConsoleDialogCard(onDismissRequest, verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
                icon?.invoke()
                ConsoleHeadline(title, Dimens.headDialog)
            }
            if (text != null || content != null) {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .consoleScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
                ) {
                    if (text != null) ConsoleDialogText(text)
                    content?.invoke(this)
                }
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.gap, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(Dimens.gap),
            ) {
                if (dismiss != null) QuietButton(dismiss, onDismiss)
                if (confirm != null) AmberButton(confirm, onConfirm, enabled = confirmEnabled)
            }
    }
}

/** Пояснение в окне (под заголовком, у часов выбора времени). */
@Composable
fun ConsoleDialogText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = ConsoleTheme.colors.text400)
}

/**
 * Карточка окна поверх экрана — как всплывающее меню, только крупнее и посередине:
 * выпуклая, с тенью, не во весь экран. Одна на все окна ([ConsoleDialog], «Поддержка»).
 */
@Composable
fun ConsoleDialogCard(
    onDismissRequest: () -> Unit,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = ConsoleTheme.colors
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = Dimens.dialogMargin)
                .padding(horizontal = MENU_SHADOW_ROOM)
                .padding(top = MENU_SHADOW_TOP, bottom = MENU_SHADOW_BOTTOM)
                .fillMaxWidth()
                .console(CardShape, vertical(c.cardTop, c.cardBottom), c.depth.popup)
                .padding(Dimens.dialogPad),
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            content = content,
        )
    }
}

/**
 * Шторка снизу пульта (выбор иконки, эмодзи): окно и жесты — от Material
 * (ModalBottomSheet), вид — карточка пульта, ручка — утопленная прорезь.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsoleSheet(onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = ConsoleTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = Dimens.cardCorner, topEnd = Dimens.cardCorner),
        containerColor = c.cardBottom,
        contentColor = c.text300,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = Dimens.cardGap)
                    .size(Dimens.sheetHandleWidth, Dimens.sheetHandleHeight)
                    .console(CircleShape, SolidColor(c.slot), c.depth.slot),
            )
        },
        content = content,
    )
}

/**
 * Сообщение внизу экрана (ошибки, «сохранено»): янтарная плашка, как у [AmberButton], — в обеих темах
 * своя, как кнопки этой темы. Карточка цвета фона сливалась с экраном (замечание пользователя 2026-12-05).
 */
@Composable
fun ConsoleMessage(text: String, modifier: Modifier = Modifier) {
    val c = ConsoleTheme.colors
    Box(
        modifier
            .padding(Dimens.screenPadding)
            .fillMaxWidth()
            .console(CardShape, vertical(c.amber300, c.amber600), c.depth.primary)
            .padding(horizontal = Dimens.cardPad, vertical = Dimens.cardGap),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.text900)
    }
}

/** Круг ожидания (пока читается фото): янтарный, как лампочки. */
@Composable
fun ConsoleProgress(modifier: Modifier = Modifier) {
    CircularProgressIndicator(modifier, color = ConsoleTheme.colors.amber500, trackColor = ConsoleTheme.colors.ringTrack)
}

/** Запас вокруг карточки меню, чтобы окно не обрезало её тень. */
private val MENU_SHADOW_ROOM = 12.dp

/**
 * Окно меню обрезает всё за своим краем: тень popup (размытие 16, сдвиг вниз 8, сжатие 4)
 * уходит вниз на 20 dp и вверх на 4 — запас с припуском (замечание пользователя: тень под
 * меню строки «Как прошёл день» обрезалась, было 12 снизу и 0 сверху).
 */
private val MENU_SHADOW_BOTTOM = 22.dp
private val MENU_SHADOW_TOP = 6.dp

/** Высота строки заголовка — доля размера шрифта (lp-head: line-height 1.3). */
private const val HEAD_LINE = 1.3f
private const val HEADER_ICON_ALPHA = 0.8f

private const val DISABLED_ALPHA = 0.38f

/** Значок занимает чуть меньше половины клавиши (макет: 18 px в 40 px). */
private const val ICON_SHARE = 0.45f

private val SWITCH_GAP = 3.dp
private val PRESS_SHIFT = 1.dp

/**
 * Крупный значок, залитый янтарём с переливом сверху вниз (светлый → тёмный) — объёмный,
 * как лампочка пульта. Первый — колокольчик онбординга (решение пользователя, вариант 3).
 */
@Composable
fun AmberIcon(icon: ImageVector, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val c = ConsoleTheme.colors
    Icon(
        icon,
        contentDescription,
        modifier
            // Отдельный слой: перелив ложится только на сам значок (SrcIn), а не на фон под ним
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithCache {
                val fill = Brush.verticalGradient(listOf(c.amber300, c.amber500, c.amber700))
                onDrawWithContent {
                    drawContent()
                    drawRect(fill, blendMode = BlendMode.SrcIn)
                }
            },
    )
}
