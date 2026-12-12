package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.resources.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.TrackedActivity

/**
 * Таблетка дела (chip-flat макета): выпуклая, тонкая обводка в цвет дела;
 * выбранная (идущее дело) вдавлена, подкрашена этим цветом и обведена ярче (не толще).
 * Иконка — без цветного кружка, вплотную к названию: цвет дела несёт одна обводка
 * (решение пользователя 2026-11-18).
 */
@Composable
fun ActivityPill(
    activity: TrackedActivity,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) = ActivityPill(activity.icon, activity.colorKey, activityName(activity), selected, onClick, modifier, onLongClick)

/**
 * Таблетка дела, которого ещё нет в БД (онбординг). [checkable] — таблетка-галочка:
 * нажатие отмечает дело, TalkBack слышит «флажок, отмечено», а не «выбрано».
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ActivityPill(
    icon: ActivityIcon,
    colorKey: String,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    checkable: Boolean = false,
) {
    val c = ConsoleTheme.colors
    val color = ActivityPalette.swatch(colorKey).chart
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier
            .semantics {
                if (checkable) toggleableState = ToggleableState(selected) else this.selected = selected
            }
            .then(
                // Нажатие вдавливает таблетку, как клавиши пульта (без волны — она квадратная)
                // Выбранная: обводка той же толщины, что у остальных, а вдавленность заметная —
                // глубокая тень вкладки (замечание пользователя: толще не надо, вогнутость не видна)
                if (selected || pressed) {
                    Modifier
                        .console(CircleShape, SolidColor(color.copy(alpha = SELECTED_TINT).compositeOver(c.pressed)), c.depth.segPressed)
                        .border(Dimens.borderThin, color, CircleShape)
                } else {
                    Modifier
                        .console(CircleShape, Brush.verticalGradient(listOf(c.knobTop, c.knobBottom)), c.depth.raisedSmall)
                        .border(Dimens.borderThin, color.copy(alpha = BORDER_ALPHA), CircleShape)
                },
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = if (checkable) Role.Checkbox else Role.Button,
                // Иначе TalkBack говорит голое «удерживайте» — непонятно, зачем
                onLongClickLabel = onLongClick?.let { stringResource(Res.string.action_more_actions) },
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(start = Dimens.gap, end = Dimens.gap + Dimens.gapSmall, top = Dimens.gapSmall, bottom = Dimens.gapSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.pillIconGap),
    ) {
        ActivityIconView(icon, colorKey, Dimens.iconPillBare, tinted = false, bare = true)
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = c.text300,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Макет: обводка — цвет дела на 45 %, заливка выбранной — 16 %. */
private const val BORDER_ALPHA = 0.45f
private const val SELECTED_TINT = 0.16f
