package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.resources.*

import com.sabonim.timespan.core.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.ContentScale

import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import com.sabonim.timespan.data.files.systemFileSystem
import kotlinx.coroutines.IO
import okio.Path
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.sabonim.timespan.data.files.ICONS_DIR
import com.sabonim.timespan.core.ui.LocalDarkTheme
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


/** Единственный способ нарисовать иконку активности (PLAN.md, «Ключевые компоненты»). */
@Composable
fun ActivityIconView(
    icon: ActivityIcon,
    colorKey: String,
    size: Dp,
    modifier: Modifier = Modifier,
    /** false — без цветного кружка, одна картинка (иконка лежит на своей подставке). */
    tinted: Boolean = true,
    /**
     * Картинка пака во весь [size], без полей под круг: кружка нет, срезать углы нечему
     * (таблетка дела — иконка вплотную к названию, решение пользователя 2026-11-18).
     */
    bare: Boolean = false,
) {
    val background = if (tinted) ActivityPalette.swatch(colorKey).color(LocalDarkTheme.current) else Color.Transparent
    // Фото — всегда в круге; остальное без кружка не обрезается
    val clip = !bare || icon is ActivityIcon.Photo
    Box(
        modifier = modifier
            .size(size)
            .then(if (clip) Modifier.clip(CircleShape) else Modifier)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        when (icon) {
            // Рисунок пака квадратный: с полями, чтобы углы не срезал круг
            is ActivityIcon.Pack -> PackIconImage(icon.key, if (bare) size else size * (1 - 2 * PACK_INSET))
            is ActivityIcon.Emoji -> {
                val fontSize = with(LocalDensity.current) { (size * (if (bare) BARE_EMOJI else 0.5f)).toSp() }
                // Имя эмодзи вслух не нужно: рядом всегда название дела («стопка книг, Чтение»)
                Text(text = icon.value, fontSize = fontSize, modifier = Modifier.clearAndSetSemantics {})
            }
            // Стикер — целиком, с полями внутри круга; фото — заполняет круг
            is ActivityIcon.Sticker -> IconFileImage(icon.fileName, size, ContentScale.Fit, Modifier.padding(size * STICKER_INSET))
            is ActivityIcon.Photo -> IconFileImage(icon.fileName, size, ContentScale.Crop, Modifier)
        }
    }
}

@Composable
fun ActivityIconView(activity: TrackedActivity, size: Dp, modifier: Modifier = Modifier, tinted: Boolean = true) =
    ActivityIconView(activity.icon, activity.colorKey, size, modifier, tinted)

/**
 * Единственный способ получить название активности: у «Свободы» без своего
 * названия оно из ресурсов, на языке интерфейса ([freedomDefault] — строка `freedom`: в композиции
 * её даёт `stringResource`, вне экрана — `getString`).
 */
fun activityName(activity: TrackedActivity, freedomDefault: String): String =
    if (activity.isFreedom && activity.name.isBlank()) freedomDefault else activity.name

@Composable
fun activityName(activity: TrackedActivity): String = activityName(activity, stringResource(Res.string.freedom))

/**
 * Название с иконкой для мест, где только текст (кнопки шторки):
 * «💼 Работа»; у пака, стикера и фото эмодзи нет — только название.
 */
fun activityLabel(activity: TrackedActivity, freedomDefault: String): String {
    val name = activityName(activity, freedomDefault)
    return (activity.icon as? ActivityIcon.Emoji)?.let { "${it.value} $name" } ?: name
}

@Composable
private fun IconFileImage(fileName: String, size: Dp, scale: ContentScale, inset: Modifier) {
    when (val loaded = rememberPictureFile(fileName, size)) {
        is IconLoad.Loaded -> Image(
            bitmap = loaded.bitmap,
            contentDescription = null,
            contentScale = scale,
            modifier = Modifier
                .size(size)
                .then(inset),
        )
        // Файл пропал или испорчен — иконка нового дела
        IconLoad.Failed -> PackIconImage(ActivityIcon.DEFAULT.key, size * (1 - 2 * PACK_INSET))
        null -> Unit
    }
}

/** Эмодзи без кружка — крупнее: полей под круг не нужно. */
private const val BARE_EMOJI = 0.7f

/** Поля стикера внутри круга — доля размера иконки: углы картинки не срезаются кругом. */
private const val STICKER_INSET = 0.12f

/** Поля иконки пака: рисунок занимает 6..90 из 96, при 0,12 его углы помещаются в круг. */
private const val PACK_INSET = 0.12f

/** Папка картинок дел (IconStore.dir) — даёт корень приложения из AppContainer. */
val LocalIconsDir = staticCompositionLocalOf<Path> { error("LocalIconsDir not provided") }

/**
 * Картинка из папки иконок (IconStore) — одна загрузка для иконок дел и картинки
 * помодоро. null — ещё читается; Failed — файла нет или он испорчен (рисующий
 * показывает замену: сердце из пака или помидорку).
 * Картинки в папке уже уменьшены до 512 точек (IconStore), поэтому читаются целиком
 * (`decodeToImageBitmap` — kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html).
 */
@Composable
internal fun rememberPictureFile(fileName: String, @Suppress("UNUSED_PARAMETER") size: Dp): IconLoad? {
    val dir = LocalIconsDir.current
    val result by produceState<IconLoad?>(null, fileName, dir) {
        value = withContext(Dispatchers.IO) {
            try {
                val path = dir / fileName
                if (!systemFileSystem.exists(path)) null
                else IconLoad.Loaded(systemFileSystem.read(path) { readByteArray() }.decodeToImageBitmap())
            } catch (e: Exception) {
                Log.w("Timespan", "picture file unreadable", e)
                null
            } ?: IconLoad.Failed.also { Log.w("Timespan", "picture file missing") }
        }
    }
    return result
}

internal sealed interface IconLoad {
    data class Loaded(val bitmap: ImageBitmap) : IconLoad
    data object Failed : IconLoad
}