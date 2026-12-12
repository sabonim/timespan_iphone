package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.resources.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily

/**
 * Похвала окошком (SPEC.md, «Похвала»; макет «С добрым утром»): картинка, заголовок-шильдик,
 * подпись, [extra] (вчерашний день) и янтарная «Вперёд!» внизу со значком [doneIcon]. Карточка
 * посреди экрана, как остальные окна, — не на весь экран (решение пользователя 2026-11-24);
 * не влезает — середина прокручивается, кнопка видна всегда. Без анимаций (решение пользователя).
 */
@Composable
fun PraiseScreen(
    title: String,
    text: AnnotatedString?,
    doneIcon: ImageVector,
    onDone: () -> Unit,
    picture: @Composable () -> Unit,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    ConsoleDialogCard(onDone) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .consoleScroll(rememberScrollState()),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                picture()
                Spacer(Modifier.height(Dimens.gapLarge))
                ConsoleHeadline(title, Dimens.headDialog, textAlign = TextAlign.Center)
                if (text != null) {
                    Spacer(Modifier.height(Dimens.gap))
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = ConsoleTheme.colors.text400, textAlign = TextAlign.Center)
                }
            }
            extra()
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        // «Вперёд!», как в «Поддержке» (решение пользователя 2026-11-25; раньше «Готово»)
        AmberButton(stringResource(Res.string.praise_go), onDone, Modifier.fillMaxWidth(), icon = doneIcon)
    }
}

/**
 * Подпись со значением моноширинными цифрами светлее остального (lp-value макета):
 * «Вы сосредоточенно работали **1ч 40мин**.» [value] должен входить в [text].
 */
@Composable
fun valueText(text: String, value: String): AnnotatedString {
    val c = ConsoleTheme.colors
    val at = text.indexOf(value)
    return buildAnnotatedString {
        append(text)
        if (at >= 0) addStyle(SpanStyle(fontFamily = MonoFamily, color = c.text200), at, at + value.length)
    }
}

/** Итог в утопленной панели (макет «Серия завершена»): крупное янтарное число, под ним бирка. */
@Composable
fun StatPanel(value: String, label: String, modifier: Modifier = Modifier) {
    val amber = ConsoleTheme.colors.amberText
    InsetPanel(modifier, screws = false) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.cardPad + Dimens.gapSmall, horizontal = Dimens.gap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.gap),
        ) {
            Text(value, style = digitalStyle(Dimens.statValue), color = amber, maxLines = 1)
            TagLabel(label, value = label, valueColor = amber, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Поддержка в начале дела (решение пользователя; вид — макет «Поддержка»): сверху
 * пожелание, ниже цитата дня в утопленной панели и иконка дела на выпуклом кружке с
 * названием, внизу длинная «Вперёд!». Окно-карточка, как меню, только крупнее, — не во
 * весь экран (решение пользователя); не влезает — середина прокручивается.
 * [icon] — картинка без своего цветного кружка: подставка — серый кружок.
 */
@Composable
fun SupportScreen(phrase: String, quote: String, author: String?, name: String, onGo: () -> Unit, icon: @Composable () -> Unit) {
    val c = ConsoleTheme.colors
    ConsoleDialogCard(onGo) {
        ConsoleHeadline(phrase, Dimens.headSupport)
        Spacer(Modifier.height(Dimens.gapLarge))
        Column(
            Modifier
                .weight(1f, fill = false)
                .consoleScroll(rememberScrollState()),
        ) {
        InsetPanel(Modifier.fillMaxWidth(), screwsBelow = true) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Dimens.cardPad + Dimens.gap, end = Dimens.cardPad + Dimens.gap, top = Dimens.cardPad, bottom = Dimens.panelPadBottom),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
                    Icon(
                        vectorResource(Res.drawable.ic_quote),
                        null,
                        tint = c.amberText.copy(alpha = QUOTE_ICON_ALPHA),
                        modifier = Modifier.size(Dimens.menuHeaderIcon),
                    )
                    SectionLabel(stringResource(Res.string.praise_quote_title), color = c.text500)
                }
                Spacer(Modifier.height(Dimens.gapLarge))
                Text(
                    quote,
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = MaterialTheme.typography.bodyLarge.fontSize * QUOTE_LINE),
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Light,
                    color = c.text200,
                )
                if (author != null) {
                    Spacer(Modifier.height(Dimens.cardGap))
                    TagLabel(author, value = author, valueColor = c.amberText)
                }
            }
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            RaisedDisc(size = Dimens.supportDisc) { icon() }
            Spacer(Modifier.height(Dimens.cardGap))
            Text(
                name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Light,
                color = c.text100,
                textAlign = TextAlign.Center,
            )
        }
        }
        Spacer(Modifier.height(Dimens.gapLarge))
        AmberButton(stringResource(Res.string.praise_go), onGo, Modifier.fillMaxWidth(), icon = AppIcons.ArrowForward)
    }
}

private const val QUOTE_ICON_ALPHA = 0.7f

/** Высота строки цитаты — доля размера шрифта (макет: leading 1.6). */
private const val QUOTE_LINE = 1.6f
