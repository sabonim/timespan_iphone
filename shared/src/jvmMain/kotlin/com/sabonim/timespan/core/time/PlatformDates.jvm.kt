package com.sabonim.timespan.core.time

import com.ibm.icu.text.DateFormat
import com.ibm.icu.text.DateFormatSymbols
import com.ibm.icu.text.DateTimePatternGenerator
import com.ibm.icu.text.DecimalFormatSymbols
import com.ibm.icu.text.SimpleDateFormat
import com.ibm.icu.util.BuddhistCalendar
import com.ibm.icu.util.Calendar
import com.ibm.icu.util.GregorianCalendar
import com.ibm.icu.util.TimeZone
import com.ibm.icu.util.ULocale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber

/**
 * Для тестов на Windows: ICU4J — та же библиотека, на которой стоят даты Android
 * (developer.android.com/guide/topics/resources/internationalization) и NSDateFormatter
 * iPhone. API — unicode-org.github.io/icu/userguide/format_parse/datetime/
 * (DateTimePatternGenerator.getBestPattern, SimpleDateFormat).
 */
internal actual object PlatformDates {

    actual fun bestPattern(skeleton: String, locale: AppLocale): String =
        DateTimePatternGenerator.getInstance(locale.icu).getBestPattern(skeleton)

    actual fun format(date: LocalDate, pattern: String, locale: AppLocale, buddhistYear: Boolean): String {
        val calendar: Calendar = if (buddhistYear) BuddhistCalendar(UTC, locale.icu) else GregorianCalendar(UTC, locale.icu)
        calendar.clear()
        calendar.timeInMillis = date.toEpochDays() * MS_PER_DAY
        val format = SimpleDateFormat(pattern, locale.icu)
        format.calendar = calendar
        return format.format(calendar.time)
    }

    actual fun shortTime(time: LocalTime, locale: AppLocale): String {
        val format = DateFormat.getTimeInstance(DateFormat.SHORT, locale.icu)
        format.timeZone = UTC
        return format.format(java.util.Date(time.toMillisecondOfDay().toLong()))
    }

    actual fun weekdayName(day: DayOfWeek, locale: AppLocale, short: Boolean): String {
        val names = DateFormatSymbols(locale.icu).getWeekdays(
            DateFormatSymbols.STANDALONE,
            if (short) DateFormatSymbols.ABBREVIATED else DateFormatSymbols.WIDE,
        )
        // ICU: 1 — воскресенье … 7 — суббота
        return names[day.isoDayNumber % 7 + 1]
    }

    actual fun zeroDigit(locale: AppLocale): Char = DecimalFormatSymbols.getInstance(locale.icu).zeroDigit

    actual fun firstDayOfWeek(locale: AppLocale): DayOfWeek {
        // ICU: 1 — воскресенье
        val first = Calendar.getInstance(locale.icu).firstDayOfWeek
        return DayOfWeek((first + 5) % 7 + 1)
    }

    private val AppLocale.icu: ULocale get() = ULocale.forLanguageTag(if (arabicDigits) "$tag-u-nu-arab" else tag)
    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")
    private const val MS_PER_DAY = 86_400_000L
}
