package com.sabonim.timespan.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sabonim.timespan.core.time.AppLocale
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.hasLetterSpacing
import com.sabonim.timespan.core.ui.isRtl
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.jetbrains_mono
import com.sabonim.timespan.resources.play_bold
import com.sabonim.timespan.resources.play_regular
import com.sabonim.timespan.resources.plex_arabic_bold
import com.sabonim.timespan.resources.plex_arabic_light
import com.sabonim.timespan.resources.plex_arabic_regular
import org.jetbrains.compose.resources.Font

/**
 * Шрифты макета пользователя (Google Fonts, лицензия SIL OFL 1.1 — тексты в licenses/):
 * Play — основной текст и листочки часов, JetBrains Mono — цифры таймеров, кнопки и подписи-шильдики;
 * всё приложение — [timespanTypography]. Файлы лежат в composeResources/font: приложение без интернета.
 *
 * В арабском обе роли играет IBM Plex Sans Arabic (выбор пользователя 2026-11-26): у Play и JetBrains Mono
 * нет арабских букв и цифр ٠١٢. Поэтому [PlayFamily] и [MonoFamily] берутся из композиции — по языку приложения.
 *
 * В Compose Multiplatform `Font(ресурс)` — функция композиции
 * (kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html, «Fonts», прочитано 12.12.2026),
 * поэтому семейства здесь — геттеры @Composable, а не готовые значения, как на Android.
 */
private val PlayLatin: FontFamily
    @Composable get() = FontFamily(
        Font(Res.font.play_regular, FontWeight.Normal),
        Font(Res.font.play_bold, FontWeight.Bold),
    )

/** JetBrains Mono — один файл с осью толщины (variable font); толщина задаётся осью. */
private val MonoLatin: FontFamily
    @Composable get() = FontFamily(
        listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium).map { weight ->
            Font(Res.font.jetbrains_mono, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
        },
    )

/** IBM Plex Sans Arabic: тонкое, обычное, жирное. Латиница в нём тоже есть. */
private val PlexArabic: FontFamily
    @Composable get() = FontFamily(
        Font(Res.font.plex_arabic_light, FontWeight.Light),
        Font(Res.font.plex_arabic_regular, FontWeight.Normal),
        Font(Res.font.plex_arabic_bold, FontWeight.Bold),
    )

/** Основной шрифт: Play, в арабском — IBM Plex Sans Arabic. */
val PlayFamily: FontFamily @Composable get() = if (currentLocale().isRtl) PlexArabic else PlayLatin

/** Шрифт цифр и шильдиков: JetBrains Mono, в арабском — IBM Plex Sans Arabic. */
val MonoFamily: FontFamily @Composable get() = if (currentLocale().isRtl) PlexArabic else MonoLatin

/**
 * Основа любого стиля текста в приложении: свой стиль — только `AppText.copy(...)`, не `TextStyle(...)`.
 * Направление абзаца — по самому тексту, а не по экрану: арабский абзац справа налево, русский и
 * английский — слева направо, и на арабском экране тоже.
 */
val AppText = TextStyle(textDirection = TextDirection.Content)

private val Base = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.merge(AppText), displayMedium = t.displayMedium.merge(AppText), displaySmall = t.displaySmall.merge(AppText),
        headlineLarge = t.headlineLarge.merge(AppText), headlineMedium = t.headlineMedium.merge(AppText), headlineSmall = t.headlineSmall.merge(AppText),
        titleLarge = t.titleLarge.merge(AppText), titleMedium = t.titleMedium.merge(AppText), titleSmall = t.titleSmall.merge(AppText),
        bodyLarge = t.bodyLarge.merge(AppText), bodyMedium = t.bodyMedium.merge(AppText), bodySmall = t.bodySmall.merge(AppText),
        labelLarge = t.labelLarge.merge(AppText), labelMedium = t.labelMedium.merge(AppText), labelSmall = t.labelSmall.merge(AppText),
    )
}

/**
 * Шрифты всего приложения — по макету: текст, заголовки, таблетки и крупные цифры — Play; мелкие шильдики
 * и подписи осей (labelMedium, labelSmall) — JetBrains Mono с разрядкой. Мелкие подписи крупнее, чем
 * 9–10 px макета (решение пользователя: должны читаться на телефоне).
 */
private fun typography(play: FontFamily, mono: FontFamily): Typography {
    fun TextStyle.play() = copy(fontFamily = play)
    return Typography(
        displayLarge = Base.displayLarge.play(),
        displayMedium = Base.displayMedium.play(),
        displaySmall = Base.displaySmall.play(),
        headlineLarge = Base.headlineLarge.play(),
        headlineMedium = Base.headlineMedium.play(),
        headlineSmall = Base.headlineSmall.play(),
        // titleLarge — и название дела, и заголовки окон, поэтому Play
        titleLarge = Base.titleLarge.play(),
        titleMedium = Base.titleMedium.play(),
        titleSmall = Base.titleSmall.play(),
        bodyLarge = Base.bodyLarge.play(),
        bodyMedium = Base.bodyMedium.play(),
        bodySmall = Base.bodySmall.copy(fontFamily = play, fontSize = 13.sp, lineHeight = 18.sp),
        // labelLarge — надписи таблеток выбора и кнопок Material: в макете таблетки — Play
        labelLarge = Base.labelLarge.play(),
        labelMedium = Base.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.Normal, letterSpacing = 0.06.em),
        labelSmall = Base.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.08.em),
    )
}

/**
 * Разрядка букв [em] — только в языках, где она бывает ([hasLetterSpacing]): нет в арабском (рвёт связи
 * букв), японском и корейском (знаки и слоги и так стоят в своих квадратах), тайском и хинди.
 * Своя разрядка в стиле — только через эту функцию.
 */
@Composable
fun tracking(em: Float): TextUnit = if (currentLocale().hasLetterSpacing) em.em else 0.em

/** Шрифты без разрядки (см. [tracking]), шрифт — [family] (null — свой у каждого стиля). */
private fun Typography.flat(family: FontFamily?): Typography = run {
    fun TextStyle.flat() = copy(fontFamily = family ?: fontFamily, letterSpacing = 0.em)
    Typography(
        displayLarge = displayLarge.flat(), displayMedium = displayMedium.flat(), displaySmall = displaySmall.flat(),
        headlineLarge = headlineLarge.flat(), headlineMedium = headlineMedium.flat(), headlineSmall = headlineSmall.flat(),
        titleLarge = titleLarge.flat(), titleMedium = titleMedium.flat(), titleSmall = titleSmall.flat(),
        bodyLarge = bodyLarge.flat(), bodyMedium = bodyMedium.flat(), bodySmall = bodySmall.flat(),
        labelLarge = labelLarge.flat(), labelMedium = labelMedium.flat(), labelSmall = labelSmall.flat(),
    )
}

/**
 * Для японского, корейского (и тайского, хинди — ради отсутствия разрядки): шрифты те же, разрядки нет,
 * перенос — по фразам, а не между любыми двумя знаками («お / 尋ねします»).
 */
private fun Typography.unspaced(): Typography = flat(null).run {
    // Перенос по фразам (LineBreak.WordBreak.Phrase) в Compose Multiplatform задать нельзя (конструктор LineBreak
    // закрыт) — остаются заголовочный и абзацный переносы; японский и корейский сверить на телефоне (блок 8)
    fun TextStyle.phrases(base: LineBreak) = copy(lineBreak = base)
    fun TextStyle.short() = phrases(LineBreak.Heading)
    fun TextStyle.long() = phrases(LineBreak.Paragraph)
    Typography(
        displayLarge = displayLarge.short(), displayMedium = displayMedium.short(), displaySmall = displaySmall.short(),
        headlineLarge = headlineLarge.short(), headlineMedium = headlineMedium.short(), headlineSmall = headlineSmall.short(),
        titleLarge = titleLarge.short(), titleMedium = titleMedium.short(), titleSmall = titleSmall.short(),
        bodyLarge = bodyLarge.long(), bodyMedium = bodyMedium.long(), bodySmall = bodySmall.long(),
        labelLarge = labelLarge.short(), labelMedium = labelMedium.short(), labelSmall = labelSmall.short(),
    )
}

/** Шрифты приложения для языка [locale]: арабский — Plex без разрядки, языки без разрядки — с переносом по фразам. */
@Composable
fun timespanTypography(locale: AppLocale): Typography {
    val play = PlayLatin
    val mono = MonoLatin
    val arabic = PlexArabic
    return remember(locale, play, mono, arabic) {
        when {
            locale.isRtl -> typography(play, mono).flat(arabic)
            !locale.hasLetterSpacing -> typography(play, mono).unspaced()
            else -> typography(play, mono)
        }
    }
}
