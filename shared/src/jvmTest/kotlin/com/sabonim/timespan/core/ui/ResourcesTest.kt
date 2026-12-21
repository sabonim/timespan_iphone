package com.sabonim.timespan.core.ui

import com.sabonim.timespan.core.time.AppLocale
import com.sabonim.timespan.core.ui.components.IconPack
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.feature.onboarding.PRESETS
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import com.sabonim.timespan.core.time.DurationFormatter
import org.w3c.dom.Element

/**
 * Ресурсы блока 2 прямо по файлам composeResources: тексты 15 языков перенесены без потерь
 * (те же строки и подстановки, что в английском), пак иконок совпадает со списком в коде.
 * На Android это проверяли IconPackTest и сама сборка ресурсов.
 */
class ResourcesTest {

    private val resources = File("src/commonMain/composeResources")

    private fun values(dir: String): Map<String, List<String>> {
        val file = File(resources, "$dir/strings.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val result = mutableMapOf<String, List<String>>()
        val root = doc.documentElement
        for (i in 0 until root.childNodes.length) {
            val node = root.childNodes.item(i) as? Element ?: continue
            val name = node.getAttribute("name")
            result[name] = when (node.tagName) {
                "string" -> listOf(node.textContent)
                else -> (0 until node.getElementsByTagName("item").length).map { node.getElementsByTagName("item").item(it).textContent }
            }
        }
        return result
    }

    private val languages = listOf("ru", "de", "es", "it", "fr", "pt", "id", "ar", "ja", "ko", "th", "vi", "hi")

    private val placeholder = Regex("""%\d+\$[sd]""")

    private fun placeholders(text: String): Set<String> = placeholder.findAll(text).map { it.value }.toSet()

    @Test
    fun `every language has every translatable string with the same placeholders`() {
        val en = values("values")
        // Не переводятся (на Android — translatable=false): названия языков и адреса — их нет ни в одном
        // переводе; строки без слов («(%1$s)», «%1$s, %2$s») — язык может дать свою, а может и нет
        val translations = languages.associateWith { values("values-$it") }
        val noWords = en.filter { (_, texts) -> texts.none { text -> text.replace(placeholder, "").any(Char::isLetter) } }.keys
        // Без переводов — только этот список: новая строка без переводов роняет тест, а не проходит молча
        val notTranslatable = setOf("app_name", "help_vendor_site", "help_vendor_site_url", "pomodoro_summary_series", "about_version") +
            en.keys.filter { it.startsWith("language_name_") }
        val untranslated = noWords + notTranslatable
        val forgotten = en.keys.filter { key -> key !in untranslated && translations.values.none { key in it } }
        assertTrue(forgotten.isEmpty(), "no translation in any language: $forgotten")
        languages.forEach { lang ->
            val tr = translations.getValue(lang)
            (en.keys - untranslated).forEach { key ->
                val texts = assertNotNull(tr[key], "$lang: no $key")
                val expected = en.getValue(key).flatMap(::placeholders).toSet()
                // У множественных чисел подстановка может быть не в каждой форме («one» без числа)
                val actual = texts.flatMap(::placeholders).toSet()
                assertTrue(actual.all { it in expected }, "$lang $key: $actual vs $expected")
                if (en.getValue(key).size == 1) assertEquals(expected, actual, "$lang $key")
            }
        }
    }

    @Test
    fun `no Android escapes or unsupported formats are left`() {
        (listOf("values") + languages.map { "values-$it" }).forEach { dir ->
            val text = File(resources, "$dir/strings.xml").readText()
            listOf("\\'", "\\\"", "%%").forEach { assertTrue(it !in text, "$dir has $it") }
            assertTrue(Regex("""%[sd]""").find(text) == null, "$dir has a format without a number")
        }
        assertTrue(!File(resources, "values-in").exists(), "Indonesian is values-id")
    }

    @Test
    fun `duration words from the templates, in Russian and English`() {
        fun texts(lang: String): TemplateDurationTexts {
            val v = values(if (lang == "en") "values" else "values-$lang")
            fun t(key: String) = v.getValue(key).single().replace("%1\$d", "\u0000A").replace("%2\$d", "\u0000B")
            return TemplateDurationTexts(AppLocale(lang), t("duration_hours"), t("duration_minutes"), t("duration_hours_minutes"), t("duration_less_than_minute"))
        }
        assertEquals("1ч 5мин", DurationFormatter.words(texts("ru"), 65.minutes))
        assertEquals("1h 5m", DurationFormatter.words(texts("en"), 65.minutes))
        assertEquals("45m", DurationFormatter.words(texts("en"), 45.minutes))
        // Арабский — цифрами «٠١٢» (решение пользователя 2026-11-26)
        assertTrue(DurationFormatter.words(texts("ar"), 65.minutes).contains('١'))
    }

    @Test
    fun `the pack list and the folder match, every icon is 96x96 and named in every language`() {
        val files = File(resources, "files/${IconPack.DIR}").list().orEmpty().map { it.removeSuffix(".svg") }.toSet()
        val keys = IconPack.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size, "keys repeat")
        assertEquals(files, keys.toSet())
        keys.forEach { key ->
            assertTrue(ActivityIcon.isPackKey(key), key)
            assertTrue(File(resources, "files/${IconPack.DIR}/$key.svg").readText().contains("viewBox=\"0 0 96 96\""), key)
        }
        (listOf("values") + languages.map { "values-$it" }).forEach { dir ->
            val v = values(dir)
            keys.forEach { assertNotNull(v["pack_$it"], "$dir: pack_$it") }
        }
        assertNotNull(IconPack.find(ActivityIcon.DEFAULT.key))
        assertNotNull(IconPack.find("tomato"))
    }

    // Skia (им Compose рисует SVG на iPhone) красит чёрным градиент «по размеру фигуры»
    // на <ellipse> и на прямой линии без высоты или ширины (найдено на телефоне 18.12.2026,
    // проверено отрисовкой всех иконок тем же Skia). Такие овалы рисуем через <path>,
    // ручки — <rect>. Овал одного цвета или с градиентом в координатах картинки
    // (gradientUnits="userSpaceOnUse") Skia рисует правильно.
    @Test
    fun `pack icons avoid shapes Skia paints black`() {
        val ellipseInGroup = Regex("""(<g[^>]*>)(?:(?!</g>).)*<ellipse""", RegexOption.DOT_MATCHES_ALL)
        IconPack.entries.forEach { icon ->
            val svg = File(resources, "files/${IconPack.DIR}/${icon.key}.svg").readText()
            // градиент «по размеру фигуры»: url(#…), у которого нет userSpaceOnUse
            fun boxGradient(tag: String): String? =
                Regex("""url\(#([^)]+)\)""").findAll(tag).map { it.groupValues[1] }.firstOrNull { id ->
                    !Regex("""<linearGradient id="$id"[^>]*>""").find(svg)?.value.orEmpty().contains("userSpaceOnUse")
                }
            Regex("<ellipse[^>]*>").findAll(svg).forEach {
                assertEquals(null, boxGradient(it.value), "${icon.key}: <ellipse> with gradient")
            }
            ellipseInGroup.findAll(svg).forEach {
                assertEquals(null, boxGradient(it.groupValues[1]), "${icon.key}: <ellipse> in a gradient group")
            }
            Regex("<path[^>]*>").findAll(svg).map { it.value }
                .filter { it.contains("stroke=\"url(#") && isFlatLine(it) }
                .forEach { assertEquals(null, boxGradient(it), "${icon.key}: straight line with gradient") }
        }
    }

    // Путь только из отрезков (M, L, H, V), у которого нет высоты или нет ширины.
    private fun isFlatLine(path: String): Boolean {
        val d = Regex("""\sd="([^"]*)"""").find(path)?.groupValues?.get(1) ?: return false
        if (!Regex("""[MmLlHhVv\d.,\s-]+""").matches(d)) return false
        var x = 0.0; var y = 0.0
        val xs = mutableListOf<Double>(); val ys = mutableListOf<Double>()
        Regex("""([MmLlHhVv])([^MmLlHhVv]*)""").findAll(d).forEach { m ->
            val n = Regex("""-?[\d.]+""").findAll(m.groupValues[2]).map { it.value.toDouble() }.toList()
            when (m.groupValues[1]) {
                "M", "L" -> n.chunked(2).forEach { (a, b) -> x = a; y = b; xs += x; ys += y }
                "m", "l" -> n.chunked(2).forEach { (a, b) -> x += a; y += b; xs += x; ys += y }
                "H" -> n.forEach { x = it; xs += x; ys += y }
                "h" -> n.forEach { x += it; xs += x; ys += y }
                "V" -> n.forEach { y = it; xs += x; ys += y }
                "v" -> n.forEach { y += it; xs += x; ys += y }
            }
        }
        return xs.isNotEmpty() && (xs.max() == xs.min() || ys.max() == ys.min())
    }

    @Test
    fun `onboarding presets - each its own pack icon, no repeats`() {
        val keys = PRESETS.map { it.packKey }
        assertEquals(keys.size, keys.toSet().size, "pack icons repeat")
        keys.forEach { assertNotNull(IconPack.find(it), it) }
    }

    @Test
    fun `language traits - only Arabic is mirrored, no letter spacing in five languages`() {
        assertEquals(listOf("ar"), languages.filter { AppLocale(it).isRtl })
        assertEquals(setOf("ar", "hi", "ja", "ko", "th"), (languages + "en").filterNot { AppLocale(it).hasLetterSpacing }.toSet())
        assertEquals(AppLocale.ENGLISH, spokenLocale("uk-UA"))
        assertEquals("pt", spokenLocale("pt-BR").language)
        assertEquals("id", spokenLocale("in").language)
    }
}
