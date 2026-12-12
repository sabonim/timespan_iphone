package com.sabonim.timespan.core.ui.components

import org.jetbrains.compose.resources.StringResource
import com.sabonim.timespan.resources.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import kotlin.math.roundToInt

/**
 * Что выбрали в окне иконки. Вкладки «Стикер» и «Фото» Android-версии переносятся в блоке 3
 * (PLAN.md: стикер — по решению пользователя, фото — окно выбора фото iPhone).
 */
data class IconPickerActions(
    val onPack: (key: String) -> Unit,
    val onEmoji: (String) -> Unit,
    val onDismiss: () -> Unit,
)

private enum class IconTab(val title: StringResource) {
    PACK(Res.string.icon_tab_pack),
    EMOJI(Res.string.icon_tab_emoji),
}

/**
 * Окно выбора иконки дела — вкладки «Иконки / Эмодзи / Стикер / Фото» (решение пользователя,
 * вариант Б; «Иконки» — пак пользователя, первой; SPEC.md, «Иконки активностей»).
 */
@Composable
fun IconPickerSheet(actions: IconPickerActions) {
    val tabs = IconTab.entries
    var tab by rememberSaveable { mutableIntStateOf(0) }
    ConsoleSheet(onDismissRequest = actions.onDismiss) {
        SegmentedTabs(
            labels = tabs.map { stringResource(it.title) },
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(Dimens.emojiPickerHeight),
        ) {
            when (tabs[tab.coerceIn(tabs.indices)]) {
                IconTab.PACK -> PackGrid(actions.onPack, Modifier.fillMaxSize())
                IconTab.EMOJI -> EmojiGrid(actions.onEmoji, Modifier.fillMaxSize())
            }
        }
    }
}

/** Сетка иконок пака — в порядке [IconPack.entries] (по темам). */
@Composable
internal fun PackGrid(onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(Dimens.packCell),
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
    ) {
        items(IconPack.entries, key = { it.key }) { icon ->
            val name = stringResource(icon.name)
            Box(
                Modifier
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onPick(icon.key) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                PackIconImage(icon.key, Dimens.packIcon)
            }
        }
    }
}
