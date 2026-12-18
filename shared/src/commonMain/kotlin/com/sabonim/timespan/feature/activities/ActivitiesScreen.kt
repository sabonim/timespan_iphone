package com.sabonim.timespan.feature.activities

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.ui.appViewModel
import com.sabonim.timespan.core.ui.components.AboutPanel
import com.sabonim.timespan.core.ui.components.ActivityFlagBoxes
import com.sabonim.timespan.core.ui.components.ActivityFlagsHeader
import com.sabonim.timespan.core.ui.components.ActivityFlagsName
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.AmberRoundButton
import com.sabonim.timespan.core.ui.components.ConsoleTopBar
import com.sabonim.timespan.core.ui.components.ReorderState
import com.sabonim.timespan.core.ui.components.RowLine
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.components.dragHandle
import com.sabonim.timespan.core.ui.components.rememberReorderState
import com.sabonim.timespan.core.ui.components.reorderable
import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun ActivitiesRoute(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onCreate: () -> Unit,
    viewModel: ActivitiesViewModel = appViewModel { c -> ActivitiesViewModel(c.activities, c.tracking, c.messages) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ActivitiesScreen(
        state = state,
        actions = ActivitiesActions(
            onBack = onBack,
            onEdit = onEdit,
            onCreate = onCreate,
            onReorder = viewModel::reorder,
            onSupport = viewModel::setSupport,
            onStreak = viewModel::setStreak,
        ),
    )
}

data class ActivitiesActions(
    val onBack: () -> Unit,
    val onEdit: (Long) -> Unit,
    val onCreate: () -> Unit,
    /** Отпустили перетаскиваемую строку: все действующие сверху вниз. */
    val onReorder: (List<Long>) -> Unit,
    /** Галочки — каждая сама по себе: два быстрых нажатия не затирают друг друга. */
    val onSupport: (id: Long, Boolean) -> Unit,
    val onStreak: (id: Long, Boolean) -> Unit,
)

/**
 * «Мои активности» (решение пользователя, вид — по макету): сверху «Как это работает»
 * в утопленной панели, шапка столбцов «СЕРИЯ / ПОДДЕРЖ.» («Сон» — только в карточке дела); в строке слева ручка —
 * перетащить, справа галочки, сохраняются сразу; черты между строками. Архив — ниже,
 * без ручек и галочек: там дела не запускаются. В самом низу — «Свобода», тоже без
 * ручки и галочек (решение пользователя 2026-11-24). Внизу «ВСЕГО N ЗАНЯТИЙ» и «+».
 */
@Composable
fun ActivitiesScreen(state: ActivitiesUiState, actions: ActivitiesActions) {
    Scaffold(
        topBar = {
            ConsoleTopBar(stringResource(Res.string.activities_title), actions.onBack)
        },
        bottomBar = {
            if (!state.loading) BottomRow(state.active.size, actions.onCreate)
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        // Порядок на экране меняется сразу под пальцем, в БД — когда отпустили
        val order = remember(state.active) { mutableStateListOf(*state.active.toTypedArray()) }
        val list = rememberLazyListState()
        val reorder = rememberReorderState(
            list,
            canMove = { key -> order.any { it.id == key } },
            onMove = { from, to ->
                val i = order.indexOfFirst { it.id == from }
                val j = order.indexOfFirst { it.id == to }
                if (i >= 0 && j >= 0) order.add(j, order.removeAt(i))
            },
            onDrop = { actions.onReorder(order.map { it.id }) },
        )
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            state = list,
            contentPadding = PaddingValues(horizontal = Dimens.screenPadding),
        ) {
            item(key = HEADER) {
                HowItWorks(Modifier.padding(vertical = Dimens.gap))
                ActivityFlagsHeader(Modifier.padding(vertical = Dimens.gap))
                RowLine()
            }
            // Для VoiceOver — «Переместить выше/ниже»: перетаскивать он не умеет
            val moveBy: (Int, Int) -> Unit = { index, delta ->
                val target = index + delta
                if (index in order.indices && target in order.indices) {
                    order.add(target, order.removeAt(index))
                    actions.onReorder(order.map { it.id })
                }
            }
            itemsIndexed(order, key = { _, it -> it.id }) { index, activity ->
                ActiveRow(
                    activity,
                    reorder,
                    actions,
                    onMoveUp = if (index > 0) ({ moveBy(index, -1) }) else null,
                    onMoveDown = if (index < order.lastIndex) ({ moveBy(index, 1) }) else null,
                )
            }
            if (state.archived.isNotEmpty()) {
                item(key = ARCHIVE) {
                    SectionLabel(
                        stringResource(Res.string.activities_archive),
                        Modifier.padding(start = Dimens.gapSmall, top = Dimens.gapLarge, bottom = Dimens.gap),
                    )
                    RowLine()
                }
                items(state.archived, key = { it.id }) { activity ->
                    PlainRow(activity, ConsoleTheme.colors.text500, actions.onEdit)
                }
            }
            state.freedom?.let { freedom ->
                item(key = FREEDOM) {
                    SectionLabel(
                        stringResource(Res.string.activities_freedom_section),
                        Modifier.padding(start = Dimens.gapSmall, top = Dimens.gapLarge, bottom = Dimens.gap),
                    )
                    RowLine()
                    PlainRow(freedom, ConsoleTheme.colors.text300, actions.onEdit)
                }
            }
        }
    }
}

/** Строка без ручки и галочек (архив, «Свобода»): только открыть карточку. */
@Composable
private fun PlainRow(activity: TrackedActivity, nameColor: Color, onEdit: (Long) -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.activityRowHeight)
                .clickable(role = Role.Button) { onEdit(activity.id) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Место ручки — пустое: иконки стоят ровно под иконками выше
            Spacer(Modifier.width(Dimens.dragHandleWidth))
            ActivityIconView(activity, Dimens.activityRowIcon)
            RowName(activityName(activity), nameColor)
        }
        RowLine()
    }
}

/** «Как это работает» — утопленная панель с винтами внизу, как в макете. */
@Composable
private fun HowItWorks(modifier: Modifier = Modifier) {
    AboutPanel(
        title = stringResource(Res.string.activities_how_title),
        text = stringResource(Res.string.activities_how_text),
        icon = { Icon(AppIcons.InfoOutlined, contentDescription = null, tint = ConsoleTheme.colors.amberText, modifier = Modifier.size(Dimens.helpIcon)) },
        modifier = modifier,
    )
}

@Composable
private fun ActiveRow(
    activity: TrackedActivity,
    reorder: ReorderState,
    actions: ActivitiesActions,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
) {
    val moveUp = stringResource(Res.string.activities_move_up)
    val moveDown = stringResource(Res.string.activities_move_down)
    Column(Modifier.reorderable(reorder, activity.id)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.activityRowHeight)
                .clickable(role = Role.Button) { actions.onEdit(activity.id) }
                .semantics {
                    customActions = listOfNotNull(
                        onMoveUp?.let { move -> CustomAccessibilityAction(moveUp) { move(); true } },
                        onMoveDown?.let { move -> CustomAccessibilityAction(moveDown) { move(); true } },
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .dragHandle(reorder, activity.id)
                    .size(Dimens.dragHandleWidth, Dimens.activityRowHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                // Ручка — только для пальца; VoiceOver двигает строку действиями «Переместить…»
                Icon(
                    AppIcons.Menu,
                    contentDescription = null,
                    tint = ConsoleTheme.colors.text700,
                    modifier = Modifier.size(Dimens.dragHandleIcon),
                )
            }
            ActivityIconView(activity, Dimens.activityRowIcon)
            RowName(activity.name, ConsoleTheme.colors.text300)
            ActivityFlagBoxes(
                name = activity.name,
                needsSupport = activity.needsSupport,
                onSupport = { actions.onSupport(activity.id, it) },
                tracksStreak = activity.tracksStreak,
                onStreak = { actions.onStreak(activity.id, it) },
            )
        }
        RowLine()
    }
}

@Composable
private fun RowScope.RowName(name: String, color: Color) {
    ActivityFlagsName(name, color, Modifier.weight(1f).padding(horizontal = Dimens.cardGap))
}

/** Низ экрана: сколько дел и круглая янтарная «+». */
@Composable
private fun BottomRow(count: Int, onCreate: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TagLabel(
            pluralStringResource(Res.plurals.activities_total, count, count),
            value = "",
            valueHighlighted = false,
            modifier = Modifier.weight(1f),
        )
        AmberRoundButton(AppIcons.Add, stringResource(Res.string.activities_add), onCreate, size = Dimens.fab)
    }
}

private const val HEADER = "header"
private const val ARCHIVE = "archive"
private const val FREEDOM = "freedom"
