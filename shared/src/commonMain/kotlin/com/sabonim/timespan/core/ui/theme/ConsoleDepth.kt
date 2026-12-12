package com.sabonim.timespan.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * Объём детали: тени наружу ([drops], под деталью) и внутрь ([insets], поверх
 * заливки). Переписаны из теней макета (`--sh-*` в app_real.html и
 * app_real_light.html): CSS «0 4px 10px -2px цвет» = смещение вниз 4, размытие 10,
 * сжатие 2. Рисует их `Modifier.console` (core/ui/components/Console.kt).
 */
@Immutable
data class Depth(val drops: List<Shadow> = emptyList(), val insets: List<Shadow> = emptyList())

/** Все виды объёма макета; у каждой темы свои значения. */
@Immutable
data class ConsoleDepth(
    /** Выпуклая клавиша (sh-raised). */
    val raised: Depth,
    /** Выпуклая мелкая — таблетка, ручка выключателя (sh-raised-sm). */
    val raisedSmall: Depth,
    /** Вдавленная — нажатая или выбранная (sh-pressed). */
    val pressed: Depth,
    /** Выбранная вкладка в желобке (sh-seg-pressed). */
    val segPressed: Depth,
    /** Выпуклая карточка (sh-card). */
    val card: Depth,
    /** Желобок, пустая галочка (sh-slot). */
    val slot: Depth,
    /** Утопленная панель, дорожка выключателя (sh-inset + светлая кромка снизу). */
    val inset: Depth,
    /** Янтарная кнопка (sh-primary-calm: в макете все главные кнопки «спокойные»). */
    val primary: Depth,
    /** Янтарная ручка включённого выключателя, галочка (sh-primary — со свечением). */
    val primaryGlow: Depth,
    /** Нажатая янтарная (sh-primary-pressed). */
    val primaryPressed: Depth,
    /**
     * Всплывающее меню (lp-well + sh-popup). Тень короче, чем в макете (там 50 px):
     * окно меню обрезает всё, что за его краем, — запас под тень даёт ConsoleMenu.
     */
    val popup: Depth,
    /** Корпус часов со стрелкой (sh-bezel). */
    val bezel: Depth,
    /** Вогнутая полоска дня (sh-slot снаружи, sh-bar-in внутри). */
    val bar: Depth,
    /** Ямка кубика помодоро (sh-cell). */
    val cell: Depth,
    /** Сам кубик (sh-cube). */
    val cube: Depth,
    /** Колбы песочных часов: тени внутрь (фильтр mnIn макета, σ 6 и 1 → размытие 12 и 2). */
    val glass: Depth,
)

private fun s(color: Color, radius: Float, y: Float, spread: Float = 0f) =
    Shadow(radius = radius.dp, color = color, spread = spread.dp, offset = DpOffset(0.dp, y.dp))

private fun black(a: Float) = Color.Black.copy(alpha = a)
private fun white(a: Float) = Color.White.copy(alpha = a)

private val Amber300 = Color(0xFFFCD34D)
private val Amber600 = Color(0xFFD97706)
private val Amber700 = Color(0xFFB45309)
private val Amber800 = Color(0xFF92400E)

val DarkConsoleDepth = ConsoleDepth(
    raised = Depth(listOf(s(black(0.75f), 10f, 4f, -2f), s(black(0.6f), 2f, 1f)), listOf(s(white(0.09f), 1f, 1f))),
    raisedSmall = Depth(listOf(s(black(0.7f), 5f, 2f, -1f), s(black(0.5f), 1f, 1f)), listOf(s(white(0.08f), 1f, 1f))),
    pressed = Depth(listOf(s(white(0.06f), 0f, 1f)), listOf(s(black(0.7f), 5f, 2f), s(black(0.6f), 2f, 1f))),
    segPressed = Depth(insets = listOf(s(black(0.8f), 5f, 2f), s(black(0.6f), 2f, 1f))),
    card = Depth(
        listOf(s(black(0.5f), 3f, 3f, -1.5f), s(black(0.6f), 14f, 12f, -6f), s(black(0.5f), 2f, 1f)),
        listOf(s(white(0.07f), 1f, 1f)),
    ),
    slot = Depth(listOf(s(white(0.06f), 0f, 1f)), listOf(s(black(0.8f), 3f, 1f))),
    inset = Depth(listOf(s(white(0.06f), 0f, 1f)), listOf(s(black(0.7f), 10f, 2f), s(black(0.6f), 2f, 1f))),
    primary = Depth(listOf(s(black(0.7f), 5f, 2f, -1f), s(black(0.5f), 1f, 1f)), listOf(s(white(0.6f), 1f, 1f))),
    primaryGlow = Depth(listOf(s(Amber300.copy(alpha = 0.3f), 12f, 4f, -2f), s(black(0.6f), 2f, 1f)), listOf(s(white(0.45f), 4f, 2f))),
    primaryPressed = Depth(listOf(s(white(0.06f), 0f, 1f)), listOf(s(Amber800.copy(alpha = 0.6f), 5f, 2f), s(black(0.3f), 1f, 1f))),
    popup = Depth(listOf(s(black(0.85f), 16f, 8f, -4f), s(black(0.5f), 2f, 1f)), listOf(s(white(0.07f), 1f, 1f))),
    bezel = Depth(listOf(s(black(0.9f), 30f, 26f, -16f), s(black(0.5f), 12f, 6f)), listOf(s(black(0.5f), 12f, -6f), s(white(0.08f), 6f, 3f))),
    bar = Depth(listOf(s(white(0.06f), 0f, 1f)), listOf(s(black(0.6f), 3f, 2f), s(black(0.4f), 1f, 1f))),
    cell = Depth(listOf(s(white(0.06f), 0f, 1f)), listOf(s(black(0.75f), 7f, 4f), s(black(0.6f), 2f, 1f))),
    cube = Depth(listOf(s(black(0.7f), 10f, 4f, -2f), s(black(0.5f), 2f, 1f)), listOf(s(white(0.6f), 1f, 1f))),
    glass = Depth(insets = listOf(s(black(0.75f), 12f, 3f), s(black(0.6f), 2f, 1f))),
)

val LightConsoleDepth = ConsoleDepth(
    raised = Depth(listOf(s(black(0.14f), 10f, 4f, -2f), s(black(0.06f), 2f, 1f)), listOf(s(Color.White, 1f, 1f))),
    raisedSmall = Depth(listOf(s(black(0.13f), 5f, 2f, -1f), s(black(0.05f), 1f, 1f)), listOf(s(Color.White, 1f, 1f))),
    pressed = Depth(listOf(s(Color.White, 0f, 1f)), listOf(s(black(0.16f), 5f, 2f), s(black(0.10f), 2f, 1f))),
    segPressed = Depth(insets = listOf(s(black(0.2f), 5f, 2f), s(black(0.12f), 2f, 1f))),
    card = Depth(
        listOf(s(black(0.07f), 3f, 3f, -1.5f), s(black(0.08f), 14f, 12f, -6f), s(black(0.04f), 2f, 1f)),
        listOf(s(Color.White, 5f, 2f)),
    ),
    slot = Depth(listOf(s(Color.White, 0f, 1f)), listOf(s(black(0.14f), 3f, 1f))),
    inset = Depth(listOf(s(Color.White, 0f, 1f)), listOf(s(black(0.08f), 8f, 2f), s(black(0.1f), 2f, 1f))),
    primary = Depth(listOf(s(black(0.13f), 5f, 2f, -1f), s(black(0.05f), 1f, 1f)), listOf(s(white(0.6f), 1f, 1f))),
    primaryGlow = Depth(listOf(s(Amber600.copy(alpha = 0.4f), 10f, 4f, -2f), s(Amber700.copy(alpha = 0.2f), 2f, 1f)), listOf(s(white(0.45f), 4f, 2f))),
    primaryPressed = Depth(listOf(s(Color.White, 0f, 1f)), listOf(s(Amber800.copy(alpha = 0.45f), 5f, 2f), s(black(0.15f), 1f, 1f))),
    popup = Depth(listOf(s(black(0.25f), 16f, 8f, -4f), s(black(0.06f), 2f, 1f)), listOf(s(Color.White, 5f, 2f))),
    bezel = Depth(listOf(s(black(0.35f), 30f, 26f, -16f), s(black(0.07f), 12f, 6f)), listOf(s(black(0.08f), 12f, -6f), s(Color.White, 7f, 4f))),
    bar = Depth(listOf(s(Color.White, 0f, 1f)), listOf(s(black(0.16f), 3f, 2f), s(black(0.08f), 1f, 1f))),
    cell = Depth(listOf(s(Color.White, 0f, 1f)), listOf(s(black(0.2f), 7f, 4f), s(black(0.14f), 2f, 1f))),
    cube = Depth(listOf(s(black(0.14f), 10f, 4f, -2f), s(black(0.06f), 2f, 1f)), listOf(s(white(0.75f), 1f, 1f))),
    glass = Depth(insets = listOf(s(black(0.16f), 12f, 3f), s(black(0.12f), 2f, 1f))),
)
