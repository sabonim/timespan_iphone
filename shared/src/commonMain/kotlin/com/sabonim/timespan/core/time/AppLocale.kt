package com.sabonim.timespan.core.time

/**
 * Язык приложения — замена `java.util.Locale` Android-версии. Язык передаётся явно,
 * а не берётся «по умолчанию»: язык процесса может быть языком телефона, а не приложения.
 *
 * [language] — код языка в нижнем регистре; старые коды Java приводятся к новым
 * («in» → «id»: так индонезийский зовёт Android). [country] — страна заглавными, может быть пустой
 * (язык, выбранный в приложении, приходит без неё: «fr», не «fr-FR»).
 */
class AppLocale(language: String, country: String = "") {
    val language: String = normalize(language.lowercase())
    val country: String = country.uppercase()

    /** Тег BCP 47: «ru», «fr-CA». */
    val tag: String get() = if (country.isEmpty()) language else "$language-$country"

    /**
     * С главной страной языка, если своей нет: «fr» → «fr-FR», «pt» → «pt-BR», «ar» → «ar-EG»
     * (правило ICU «likely subtags», в Android — `ULocale.addLikelySubtags`). От страны зависит
     * начало недели. На iPhone «likely subtags» из Kotlin не вызвать — таблица на языки приложения.
     */
    fun withRegion(): AppLocale =
        if (country.isNotEmpty()) this else LIKELY_REGION[language]?.let { AppLocale(language, it) } ?: this

    override fun equals(other: Any?): Boolean = other is AppLocale && other.tag == tag
    override fun hashCode(): Int = tag.hashCode()
    override fun toString(): String = tag

    companion object {
        val ENGLISH = AppLocale("en")
        val US = AppLocale("en", "US")
        val FRENCH = AppLocale("fr")
        val GERMAN = AppLocale("de")
        val GERMANY = AppLocale("de", "DE")

        /** «ru-RU», «pt», «fr_CA» → язык и страна; скрипт и прочие части тега отбрасываются. */
        fun forLanguageTag(tag: String): AppLocale {
            val parts = tag.split('-', '_').filter { it.isNotEmpty() }
            val language = parts.firstOrNull() ?: "en"
            val country = parts.drop(1).firstOrNull { it.length == 2 && it.all(Char::isLetter) || it.length == 3 && it.all(Char::isDigit) }
            return AppLocale(language, country.orEmpty())
        }

        private fun normalize(language: String): String = when (language) {
            "in" -> "id"
            "iw" -> "he"
            "ji" -> "yi"
            else -> language
        }

        /**
         * Главная страна языка по CLDR likelySubtags (unicode.org/cldr, supplemental/likelySubtags.xml):
         * для языков приложения и соседних.
         */
        private val LIKELY_REGION = mapOf(
            "en" to "US", "ru" to "RU", "de" to "DE", "es" to "ES", "fr" to "FR", "it" to "IT",
            "pt" to "BR", "ar" to "EG", "hi" to "IN", "id" to "ID", "ja" to "JP", "ko" to "KR",
            "th" to "TH", "vi" to "VN", "zh" to "CN", "tr" to "TR", "uk" to "UA", "pl" to "PL",
            "nl" to "NL", "he" to "IL", "fa" to "IR",
        )
    }
}
