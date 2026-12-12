package com.sabonim.timespan.core.ui.theme

import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.StringResource
import androidx.compose.ui.graphics.Color

/**
 * Цвета активностей. В БД хранится ключ, цвет подбирается под тему
 * (docs/code-rules.md, «Цвета»). Ключи не переименовывать — они в данных пользователя.
 */
object ActivityPalette {

    /**
     * [light]/[dark] — бледный фон иконки под тему; [chart] — насыщенный цвет
     * для диаграмм: бледные куски рядом не различались бы. Средняя яркость
     * [chart] читается и на светлом, и на тёмном фоне. [name] — название для TalkBack.
     */
    data class Swatch(val key: String, val light: Color, val dark: Color, val chart: Color, val name: StringResource) {
        fun color(darkTheme: Boolean): Color = if (darkTheme) dark else light
    }

    val swatches: List<Swatch> = listOf(
        Swatch("red", Color(0xFFFFDAD6), Color(0xFF5C1A15), Color(0xFFE5534B), Res.string.color_red),
        Swatch("orange", Color(0xFFFFDCC2), Color(0xFF5A2E0B), Color(0xFFF08A3C), Res.string.color_orange),
        Swatch("amber", Color(0xFFFFE7A8), Color(0xFF4F3B00), Color(0xFFE8B931), Res.string.color_amber),
        Swatch("lime", Color(0xFFE2F2A8), Color(0xFF344300), Color(0xFF9BC53D), Res.string.color_lime),
        Swatch("green", Color(0xFFC8EFC4), Color(0xFF1C4A1F), Color(0xFF4CAF68), Res.string.color_green),
        Swatch("teal", Color(0xFFB9EFE4), Color(0xFF0F4A42), Color(0xFF26A69A), Res.string.color_teal),
        Swatch("cyan", Color(0xFFBDEBF5), Color(0xFF0A4553), Color(0xFF29B6D6), Res.string.color_cyan),
        Swatch("sky", Color(0xFFCFE5FF), Color(0xFF123A5C), Color(0xFF4A9FE8), Res.string.color_sky),
        Swatch("blue", Color(0xFFD6E0FF), Color(0xFF1E3366), Color(0xFF4F6FE0), Res.string.color_blue),
        Swatch("indigo", Color(0xFFDEDBFF), Color(0xFF2E2A6B), Color(0xFF6C63D9), Res.string.color_indigo),
        Swatch("violet", Color(0xFFEBDCFF), Color(0xFF45286B), Color(0xFF9C5FD6), Res.string.color_violet),
        Swatch("pink", Color(0xFFFFD8EC), Color(0xFF5E1F45), Color(0xFFE05FA0), Res.string.color_pink),
        Swatch("brown", Color(0xFFEADBD0), Color(0xFF4A362A), Color(0xFF9C7A63), Res.string.color_brown),
        Swatch("slate", Color(0xFFDDE3EA), Color(0xFF333D47), Color(0xFF7A8794), Res.string.color_slate),
    )

    const val DEFAULT_KEY = "indigo"

    private val byKey = swatches.associateBy { it.key }

    fun swatch(key: String): Swatch = byKey[key] ?: byKey.getValue(DEFAULT_KEY)
}
