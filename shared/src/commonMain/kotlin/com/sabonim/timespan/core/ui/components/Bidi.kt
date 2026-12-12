package com.sabonim.timespan.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.isRtl
import androidx.compose.ui.unit.LayoutDirection

/*
 * Письмо справа налево (арабский и др.; SPEC.md, «Языки»). Экран зеркалится, только когда само
 * приложение говорит на таком языке ([appLayoutDirection]): Android зеркалит по языку телефона, и
 * арабский телефон без нашего перевода получал английский текст на зеркальном экране — подписи
 * прижаты не к тому краю. Направление абзаца — по самому тексту (Fonts.kt, AppText).
 * Row, отступы start/end, Alignment.Start,
 * `offset`, `placeRelative`, стрелки AutoMirrored и HorizontalPager зеркалятся сами. Не зеркалятся
 * рисунок в Canvas/drawBehind (координаты от левого края) и `place()` в своих Layout — их правило
 * задают функции этого файла:
 * - часы любого вида — всегда слева направо ([LeftToRight]): время пишут «24:37» и в арабском;
 * - шкалы времени в статистике (полоса суток, риски сна, подписи «0 · 6 · 12») — зеркально, как вся
 *   страница: время идёт от начала строки, как дни недели в столбиках ([mirroredInRtl]).
 */

/** Направление экрана по языку ресурсов приложения (Language.kt, isRtl), а не телефона. */
@Composable
fun appLayoutDirection(): LayoutDirection =
    if (currentLocale().isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

/** Содержимое раскладывается слева направо при любом языке — для часов и цифр времени. */
@Composable
fun LeftToRight(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}

/** Рисунок «от начала строки»: при письме справа налево отражается по горизонтали. */
inline fun DrawScope.mirroredInRtl(block: DrawScope.() -> Unit) {
    if (layoutDirection == LayoutDirection.Rtl) scale(scaleX = -1f, scaleY = 1f, pivot = center) { block() } else block()
}

/** Знак горизонтального сдвига пальца «к концу строки»: вправо при слева-направо, влево при справа-налево. */
fun LayoutDirection.towardEnd(dx: Float): Float = if (this == LayoutDirection.Rtl) -dx else dx

/** Градусы из радиан и обратно (в общем коде Kotlin нет `Math.toDegrees` Java). */
internal fun toDegrees(radians: Double): Double = radians * 180.0 / kotlin.math.PI

internal fun toRadians(degrees: Double): Double = degrees * kotlin.math.PI / 180.0
