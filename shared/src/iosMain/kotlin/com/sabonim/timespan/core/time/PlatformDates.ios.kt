package com.sabonim.timespan.core.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierBuddhist
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSFormattingContextMiddleOfSentence
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.numberWithInt
import platform.Foundation.timeZoneWithName

/**
 * Даты словами средствами iOS (Foundation, на ICU и CLDR, как Android):
 * - шаблон по набору частей — `NSDateFormatter.dateFormatFromTemplate(_:options:locale:)`,
 *   developer.apple.com/documentation/foundation/dateformatter/dateformat(fromtemplate:options:locale:);
 * - буддийский год — календарь `NSCalendarIdentifierBuddhist`,
 *   developer.apple.com/documentation/foundation/nscalendar/identifier/buddhist;
 * - названия дней — `standaloneWeekdaySymbols`, первый день недели — `NSCalendar.firstWeekday` (1 — воскресенье).
 * Вызов Foundation из Kotlin — kotlinlang.org/docs/native-objc-interop.html.
 */
internal actual object PlatformDates {

    actual fun bestPattern(skeleton: String, locale: AppLocale): String =
        NSDateFormatter.dateFormatFromTemplate(skeleton, 0u, locale.ns) ?: skeleton

    actual fun format(date: LocalDate, pattern: String, locale: AppLocale, buddhistYear: Boolean): String {
        val formatter = NSDateFormatter()
        formatter.locale = locale.ns
        formatter.calendar = calendar(if (buddhistYear) NSCalendarIdentifierBuddhist else NSCalendarIdentifierGregorian, locale)
        formatter.timeZone = UTC
        formatter.dateFormat = pattern
        // Без заглавной в начале: iOS по умолчанию пишет «Пн, 23 ноя», Android — «пн, 23 ноя»; где заглавная
        // нужна («Сентябрь 2026»), её ставит DateFormatter. developer.apple.com/documentation/foundation/formatter/context
        formatter.formattingContext = NSFormattingContextMiddleOfSentence
        return formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(date.toEpochDays() * SECONDS_PER_DAY))
    }

    actual fun shortTime(time: LocalTime, locale: AppLocale): String {
        val formatter = NSDateFormatter()
        formatter.locale = locale.ns
        formatter.calendar = calendar(NSCalendarIdentifierGregorian, locale)
        formatter.timeZone = UTC
        formatter.dateStyle = NSDateFormatterNoStyle
        formatter.timeStyle = NSDateFormatterShortStyle
        return formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(time.toSecondOfDay().toDouble()))
    }

    actual fun weekdayName(day: DayOfWeek, locale: AppLocale, short: Boolean): String {
        val formatter = NSDateFormatter()
        formatter.locale = locale.ns
        formatter.calendar = calendar(NSCalendarIdentifierGregorian, locale)
        val names = if (short) formatter.shortStandaloneWeekdaySymbols else formatter.standaloneWeekdaySymbols
        // Foundation: 0 — воскресенье … 6 — суббота
        return names[day.isoDayNumber % 7] as String
    }

    actual fun zeroDigit(locale: AppLocale): Char {
        val formatter = NSNumberFormatter()
        formatter.locale = locale.ns
        return formatter.stringFromNumber(NSNumber.numberWithInt(0))?.firstOrNull() ?: '0'
    }

    actual fun firstDayOfWeek(locale: AppLocale): DayOfWeek {
        // Foundation: 1 — воскресенье … 7 — суббота
        val first = calendar(NSCalendarIdentifierGregorian, locale).firstWeekday.toInt()
        return DayOfWeek((first + 5) % 7 + 1)
    }

    private fun calendar(identifier: String?, locale: AppLocale): NSCalendar {
        val calendar = checkNotNull(NSCalendar(calendarIdentifier = checkNotNull(identifier))) { "calendar $identifier" }
        calendar.locale = locale.ns
        calendar.timeZone = UTC
        return calendar
    }

    // Ключевые слова локали в Foundation — после «@»: «ar@numbers=arab»
    private val AppLocale.ns: NSLocale
        get() = NSLocale(localeIdentifier = tag.replace('-', '_') + if (arabicDigits) "@numbers=arab" else "")
    private val UTC: NSTimeZone = checkNotNull(NSTimeZone.timeZoneWithName("UTC"))
    private const val SECONDS_PER_DAY = 86_400.0
}
