package com.sabonim.timespan.core.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class DurationFormatterTest {

    /**
     * Тексты `duration_*` русской, английской и тайской версий Android-ресурсов (values-ru, values, values-th):
     * сами ресурсы переносятся в блоке 2, здесь проверяется правило выбора слов.
     */
    private class Texts(val h: String, val m: String, val less: String) : DurationTexts {
        override fun hours(hours: Long) = "$hours$h"
        override fun minutes(minutes: Long) = "$minutes$m"
        override fun hoursMinutes(hours: Long, minutes: Long) = "${hours(hours)} ${minutes(minutes)}"
        override fun lessThanMinute() = less
    }

    private val ru = Texts("ч", "мин", "меньше минуты")
    private val en = Texts("h", "m", "less than a minute")
    private val th = Texts("⁠ชม.", "⁠นาที", "")

    @Test
    fun digital() {
        assertEquals("00:00:00", DurationFormatter.digital(Duration.ZERO, AppLocale.ENGLISH))
        assertEquals("01:23:45", DurationFormatter.digital(5025.seconds, AppLocale.ENGLISH))
        assertEquals("100:00:00", DurationFormatter.digital(100.hours, AppLocale.ENGLISH))
        assertEquals("00:00:00", DurationFormatter.digital((-5).seconds, AppLocale.ENGLISH))
    }

    @Test
    fun wordsRussian() {
        assertEquals("меньше минуты", DurationFormatter.words(ru, 59.seconds))
        assertEquals("5мин", DurationFormatter.words(ru, 5.minutes))
        assertEquals("2ч", DurationFormatter.words(ru, 2.hours))
        assertEquals("1ч 23мин", DurationFormatter.words(ru, 83.minutes))
    }

    @Test
    fun `two lines for the day ring - hours big - minutes below`() {
        assertEquals("18ч" to "1мин", DurationFormatter.wordsTwoLines(ru, (18 * 60 + 1).minutes))
        // Без часов или без минут — одна строка
        assertEquals("2ч" to null, DurationFormatter.wordsTwoLines(ru, 2.hours))
        assertEquals("45мин" to null, DurationFormatter.wordsTwoLines(ru, 45.minutes))
    }

    @Test
    fun `thai monospace figures drop the dot of hours - words keep it`() {
        val words = DurationFormatter.words(th, (7 * 60 + 45).minutes)
        assertEquals("7⁠ชม. 45⁠นาที", words)
        assertEquals("7⁠ชม 45⁠นาที", DurationFormatter.mono(words, AppLocale.forLanguageTag("th")))
        // Другие языки не трогаются
        assertEquals("1h 23m.", DurationFormatter.mono("1h 23m.", AppLocale.ENGLISH))
    }

    @Test
    fun wordsEnglish() {
        assertEquals("1h 23m", DurationFormatter.words(en, 83.minutes))
        assertEquals("45m", DurationFormatter.words(en, 45.minutes))
    }

    @Test
    fun `countdown rounds seconds up - starts at full length - shows zero only at the end`() {
        assertEquals("25:00", DurationFormatter.countdown(25.minutes, AppLocale.ENGLISH))
        assertEquals("25:00", DurationFormatter.countdown(24.minutes + 59.seconds + 1.milliseconds, AppLocale.ENGLISH))
        assertEquals("00:01", DurationFormatter.countdown(1.milliseconds, AppLocale.ENGLISH))
        assertEquals("00:00", DurationFormatter.countdown(Duration.ZERO, AppLocale.ENGLISH))
        assertEquals("00:00", DurationFormatter.countdown((-5).seconds, AppLocale.ENGLISH))
        assertEquals("1:00:00", DurationFormatter.countdown(1.hours, AppLocale.ENGLISH))
        assertEquals("1:00:00", DurationFormatter.countdown(59.minutes + 59.seconds + 500.milliseconds, AppLocale.ENGLISH))
    }
}
