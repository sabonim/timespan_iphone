package com.sabonim.timespan.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Цифры языка приложения (Digits.kt): по-арабски ٠١٢…, решение пользователя 2026-11-26. */
class DigitsTest {
    private val arabic = AppLocale.forLanguageTag("ar")

    @Test
    fun `arabic writes eastern arabic digits - other languages keep 0-9`() {
        assertEquals("٢٠٢٦", Digits.of(2026, arabic))
        assertEquals("2026", Digits.of(2026, AppLocale.ENGLISH))
        assertEquals("2026", Digits.of(2026, AppLocale.forLanguageTag("ru")))
        // Не цифры — как есть
        assertEquals("٠٥:٠٧ – ١٢", Digits.of("05:07 – 12", arabic))
    }

    @Test
    fun `clock time uses the language from the parameter`() {
        // Язык процесса может быть языком телефона, а не приложения: часы берут язык из параметра.
        // (В Android-версии тест ещё менял Locale.setDefault; здесь языка «по умолчанию» в расчётах нет вовсе.)
        assertEquals("01:23:45", DurationFormatter.digital(5025.seconds, AppLocale.ENGLISH))
        assertEquals("٠١:٢٣:٤٥", DurationFormatter.digital(5025.seconds, arabic))
    }

    @Test
    fun `dates and times of day use the digits of the language`() {
        // Без цифр языка арабская дата вышла бы «8 أكتوبر»
        val date = LocalDate(2026, 10, 8)
        assertEquals("", DateFormatter.dayMonth(date, arabic).filter { it in '0'..'9' })
        assertEquals("", DateFormatter.timeOfDay(LocalTime(9, 41), arabic).filter { it in '0'..'9' })
        assertEquals("", DateFormatter.dayRange(LocalDate(2026, 10, 1), LocalDate(2026, 10, 24), arabic).filter { it in '0'..'9' })
        assertEquals("١٢", DateFormatter.hourMark(12, arabic))
        assertEquals("12", DateFormatter.hourMark(12, AppLocale.ENGLISH))
    }
}
