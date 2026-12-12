package com.sabonim.timespan.core.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * Даты словами — средствами системы: на iPhone — Foundation (NSDateFormatter, NSCalendar,
 * NSNumberFormatter), в тестах на Windows — ICU4J (те же данные CLDR и тот же подбор
 * шаблона, что `DateFormat.getBestDateTimePattern` Android-версии). Правила поверх
 * (без точек сокращения, без «г.», тире диапазонов) — общие, в [DateFormatter].
 */
internal expect object PlatformDates {

    /** Шаблон даты языка для набора частей [skeleton] («dMMMM» → «d MMMM» / «MMMM d»). */
    fun bestPattern(skeleton: String, locale: AppLocale): String

    /**
     * Дата по шаблону [pattern] (синтаксис шаблонов Unicode/CLDR) цифрами языка;
     * [buddhistYear] — год буддийской эры (по-тайски, +543).
     */
    fun format(date: LocalDate, pattern: String, locale: AppLocale, buddhistYear: Boolean): String

    /** Время суток кратко, как принято в языке: «9:41» / «9:41 AM»; цифры языка. */
    fun shortTime(time: LocalTime, locale: AppLocale): String

    /** Название дня недели «отдельно стоящее» (не в дате): полное или краткое. */
    fun weekdayName(day: DayOfWeek, locale: AppLocale, short: Boolean): String

    /** Ноль в цифрах языка: «0», по-арабски «٠». */
    fun zeroDigit(locale: AppLocale): Char

    /** Первый день недели в стране [locale] (страна уже подставлена — [AppLocale.withRegion]). */
    fun firstDayOfWeek(locale: AppLocale): DayOfWeek
}

/**
 * Арабский — восточноарабскими цифрами «٠١٢…» (решение пользователя 2026-11-26), как было на Android.
 * В новых данных CLDR у «ar» по умолчанию латинские цифры, поэтому система цифр задаётся явно
 * (расширение «-u-nu-arab», unicode.org/reports/tr35/#UnicodeNumberSystemIdentifier).
 */
internal val AppLocale.arabicDigits: Boolean get() = language == "ar"
