package com.sabonim.timespan.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sabonim.timespan.core.Log
import com.sabonim.timespan.core.ui.LocalAppContainer
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.icons.CircleCrop
import com.sabonim.timespan.domain.icons.CropSquare
import com.sabonim.timespan.platform.icons.CropPhoto
import com.sabonim.timespan.platform.icons.PickedPhoto
import com.sabonim.timespan.platform.icons.rememberPhotoPicker
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Что выбрали в окне иконки. Фото может не быть (онбординг): вкладки тогда нет —
 * картинку-файл там негде хранить до создания дела.
 *
 * Вкладки «Стикер» Android-версии нет: на iPhone нет клавиатуры Gboard со стикерами
 * (PLAN.md, раздел 4; решение — за пользователем, пока вкладка убрана).
 */
data class IconPickerActions(
    val onPack: (key: String) -> Unit,
    val onEmoji: (String) -> Unit,
    val onPhoto: ((PickedPhoto) -> Unit)? = null,
    val onDismiss: () -> Unit,
)

private enum class IconTab(val title: StringResource) {
    PACK(Res.string.icon_tab_pack),
    EMOJI(Res.string.icon_tab_emoji),
    PHOTO(Res.string.icon_tab_photo),
}

/**
 * Окно выбора иконки дела — вкладки «Иконки / Эмодзи / Фото» (решение пользователя,
 * вариант Б; «Иконки» — пак пользователя, первой; SPEC.md, «Иконки активностей»).
 */
@Composable
fun IconPickerSheet(actions: IconPickerActions) {
    val tabs = IconTab.entries.filter { it != IconTab.PHOTO || actions.onPhoto != null }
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
                IconTab.PHOTO -> PhotoTab(checkNotNull(actions.onPhoto))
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

@Composable
private fun PhotoTab(onPhoto: (PickedPhoto) -> Unit) {
    val container = LocalAppContainer.current
    val pick = rememberPhotoPicker(onPhoto)
    Column(
        Modifier
            .fillMaxSize()
            .consoleScroll(rememberScrollState())
            .padding(Dimens.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(Res.string.icon_photo_hint), style = MaterialTheme.typography.bodyMedium, color = ConsoleTheme.colors.text400)
        Spacer(Modifier.height(Dimens.gapLarge))
        AmberButton(stringResource(Res.string.icon_photo_pick), onClick = {
            // Окно выбора фото — своё окно приложения, а не уход (строгий режим помодоро)
            container.foreground.leavingForOwnScreen()
            if (!pick()) {
                container.foreground.stayedInApp()
                container.messages.inform(Res.string.error_no_photo_picker)
            }
        })
    }
}

/**
 * Обрезка фото в круг: двигать пальцем, разводить пальцы — крупнее. Что в круге,
 * то и иконка; расчёт — [CircleCrop], одинаковый для экрана и файла.
 * [photo] = null — фото ещё читается.
 */
@Composable
fun PhotoCropDialog(photo: CropPhoto?, busy: Boolean, onDone: (CropSquare) -> Unit, onCancel: () -> Unit) {
    // Сдвиг — в долях окна: после поворота экрана окно другого размера
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var shiftX by rememberSaveable { mutableFloatStateOf(0f) }
    var shiftY by rememberSaveable { mutableFloatStateOf(0f) }
    var window by remember { mutableFloatStateOf(0f) }
    val image = remember(photo) {
        photo?.let {
            try {
                it.jpeg.decodeToImageBitmap()
            } catch (e: Exception) {
                // Сами только что записали JPEG — сюда не попасть; на всякий случай без падения
                Log.w("Timespan", "crop photo not decoded", e)
                null
            }
        }
    }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier
                    .safeDrawingPadding()
                    .padding(Dimens.screenPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ConsoleHeadline(stringResource(Res.string.photo_crop_title), Dimens.headScreen, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Dimens.gap))
                Text(
                    stringResource(Res.string.photo_crop_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ConsoleTheme.colors.text400,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Dimens.gapLarge))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (photo == null || image == null) {
                        ConsoleProgress()
                    } else {
                        BoxWithConstraints(Modifier.aspectRatio(1f)) {
                            val side = constraints.maxWidth.toFloat()
                            SideEffect { window = side }
                            CropCanvas(image, photo.width, photo.height, side, zoom, shiftX * side, shiftY * side) { newZoom, x, y ->
                                zoom = newZoom
                                shiftX = x / side
                                shiftY = y / side
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Dimens.gapLarge))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.gap, Alignment.End)) {
                    QuietButton(stringResource(Res.string.action_cancel), onCancel)
                    AmberButton(
                        stringResource(Res.string.action_ok),
                        onClick = {
                            if (photo != null && window > 0f) {
                                onDone(CircleCrop.square(photo.width, photo.height, window, zoom, shiftX * window, shiftY * window))
                            }
                        },
                        enabled = photo != null && image != null && !busy,
                    )
                }
            }
        }
    }
}

/**
 * Фото в окне. Размеры для расчёта — [width] × [height] фото (как у файла), а рисуется
 * [image] во весь этот прямоугольник: так экран и сохранение считают одинаково.
 */
@Composable
private fun CropCanvas(
    image: ImageBitmap,
    width: Int,
    height: Int,
    window: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    onChange: (Float, Float, Float) -> Unit,
) {
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA)
    val ring = ConsoleTheme.colors.amber500
    val ringWidth = with(LocalDensity.current) { Dimens.borderThick.toPx() }
    // Жест читает текущие значения, а не те, что были при первом показе
    val current by rememberUpdatedState(Triple(zoom, offsetX, offsetY))
    Canvas(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(image, window) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    val (z, x, y) = current
                    val newZoom = (z * gestureZoom).coerceIn(1f, CircleCrop.MAX_ZOOM)
                    val (cx, cy) = CircleCrop.clampOffset(width, height, window, newZoom, x + pan.x, y + pan.y)
                    onChange(newZoom, cx, cy)
                }
            },
    ) {
        val s = CircleCrop.scale(width, height, window, zoom)
        val (dx, dy) = CircleCrop.clampOffset(width, height, window, zoom, offsetX, offsetY)
        val w = width * s
        val h = height * s
        drawImage(
            image,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(((window - w) / 2 + dx).roundToInt(), ((window - h) / 2 + dy).roundToInt()),
            dstSize = IntSize(w.roundToInt(), h.roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
        // Затемнить всё вне круга: прямоугольник минус круг
        val bounds = Rect(0f, 0f, size.width, size.height)
        drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(bounds); addOval(bounds) }, scrim)
        drawCircle(ring, radius = size.minDimension / 2 - ringWidth / 2, style = Stroke(ringWidth))
    }
}

private const val SCRIM_ALPHA = 0.6f
