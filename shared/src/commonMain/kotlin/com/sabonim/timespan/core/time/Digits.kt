package com.sabonim.timespan.core.time

/**
 * Цифры языка приложения: по-арабски «٠١٢…» (решение пользователя 2026-11-26), по-русски и
 * по-английски — 0–9. Здесь — числа, собранные в коде: часы, номера дней, подписи шкал. Правило
 * одно — цифры, которыми язык пишет числа (у системы — [PlatformDates.zeroDigit]).
 * Язык передаётся явно: язык процесса по умолчанию может быть языком телефона, а не приложения.
 */
object Digits {

    /** Цифры 0–9 в [text] — цифрами языка [locale]; остальные знаки как есть. */
    fun of(text: String, locale: AppLocale): String {
        val zero = zeroOf(locale)
        if (zero == '0') return text
        return buildString(text.length) { text.forEach { append(if (it in '0'..'9') zero + (it - '0') else it) } }
    }

    fun of(number: Long, locale: AppLocale): String = of(number.toString(), locale)

    fun of(number: Int, locale: AppLocale): String = of(number.toString(), locale)

    /**
     * Ноль языка — запомнен для последнего языка: Digits зовут на каждом тике таймера, а спрашивать
     * систему — это каждый раз новый форматтер чисел. Пара заменяется целиком, поэтому чтение
     * из другого потока видит либо старую, либо новую пару, но не половину.
     */
    private var lastZero: Pair<String, Char>? = null

    private fun zeroOf(locale: AppLocale): Char {
        lastZero?.let { (tag, zero) -> if (tag == locale.tag) return zero }
        return PlatformDates.zeroDigit(locale).also { lastZero = locale.tag to it }
    }
}
