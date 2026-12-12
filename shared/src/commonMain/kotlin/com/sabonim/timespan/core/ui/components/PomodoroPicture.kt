package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.resources.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.unit.Dp
import com.sabonim.timespan.core.ui.theme.Dimens

/**
 * Картинка помодоро (SPEC.md, «Помодоро»): своя из настроек или «помидорка за
 * ноутбуком». Своя пропала (файл испорчен) — снова помидорка, а не пустое место.
 * Одна на экран таймера и образец в настройках («Отличная работа!» — всегда с кубком).
 */
@Composable
fun PomodoroPicture(fileName: String?, modifier: Modifier = Modifier, maxWidth: Dp = Dimens.pomodoroPicture) {
    val sized = modifier
        .widthIn(max = maxWidth)
        .fillMaxWidth()
    val loaded = fileName?.let { rememberPictureFile(it, maxWidth) }
    when {
        loaded is IconLoad.Loaded -> Image(loaded.bitmap, contentDescription = null, contentScale = ContentScale.Fit, modifier = sized)
        // Своя ещё читается — не мигать помидоркой
        fileName != null && loaded == null -> Box(sized)
        else -> Image(painterResource(Res.drawable.pomodoro_tomato_laptop), contentDescription = null, modifier = sized)
    }
}
