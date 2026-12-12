package com.sabonim.timespan.core.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Слова длительности на языке приложения — строки `duration_*` (в Android — ресурсы
 * `R.string.duration_*`). Тексты на 15 языков переносятся в блоке 2; до тех пор расчёты
 * получают их через этот интерфейс.
 */
interface DurationTexts {
    /** «%d ч» */
    fun hours(hours: Long): String
    /** «%d мин» */
    fun minutes(minutes: Long): String
    /** «%1$d ч %2$d мин» */
    fun hoursMinutes(hours: Long, minutes: Long): String
    /** «< 1 мин» */
    fun lessThanMinute(): String
}

/**
 * Единственный формат длительностей в приложении (из Android-версии, core/time/DurationFormatter.kt).
 * Цифры часов — языка [AppLocale] из параметра ([Digits]): по-арабски «٠١:٢٣:٤٥».
 */
object DurationFormatter {

    /** `01:23:45`. Больше 99 часов — часы просто становятся длиннее. */
    fun digital(duration: Duration, locale: AppLocale): String {
        val total = duration.coerceAtLeastZero().inWholeSeconds
        return Digits.of("${two(total / 3600)}:${two(total % 3600 / 60)}:${two(total % 60)}", locale)
    }

    /**
     * Обратный отсчёт: `24:59`, от часа — `1:59:59`. Секунды округляются вверх:
     * отсчёт начинается с полной длины (25:00) и показывает 00:00 ровно в конце.
     */
    fun countdown(remaining: Duration, locale: AppLocale): String {
        val total = ceilSeconds(remaining)
        val hours = total / 3600
        val text = if (hours > 0) "$hours:${two(total % 3600 / 60)}:${two(total % 60)}"
        else "${two(total / 60)}:${two(total % 60)}"
        return Digits.of(text, locale)
    }

    /**
     * Обратный отсчёт всегда в минутах и секундах: `24:59`, от часа — `89:59`.
     * Для часов из точек: там две группы цифр, и «1:00» читалось бы как минута.
     * Секунды округляются вверх, как в [countdown].
     */
    fun countdownMinutes(remaining: Duration, locale: AppLocale): String {
        val total = ceilSeconds(remaining)
        return Digits.of("${two(total / 60)}:${two(total % 60)}", locale)
    }

    /**
     * То же, что [words], двумя частями для середины кольца дня (макет): крупно
     * «23 ч», под ним мельче «1 мин»; без часов или без минут — одна часть.
     */
    fun wordsTwoLines(texts: DurationTexts, duration: Duration): Pair<String, String?> {
        val totalMinutes = duration.coerceAtLeastZero().inWholeMinutes
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours == 0L || minutes == 0L) {
            words(texts, duration) to null
        } else {
            texts.hours(hours) to texts.minutes(minutes)
        }
    }

    /**
     * [words] на экране моноширинным шрифтом (MonoFamily): в тайском «ชม.» без точки. Тайские буквы
     * берутся из системного шрифта, а точка — из JetBrains Mono, с широкой ячейкой, и «7ชม .» выглядело
     * отбитым пробелом (решение пользователя 2026-11-29). Обычным шрифтом и для чтения вслух — с точкой:
     * без неё «ชม» — другое слово («смотреть»).
     */
    fun mono(text: String, locale: AppLocale): String =
        if (locale.language == THAI) text.replace(THAI_HOURS_DOTTED, THAI_HOURS) else text

    /** «1 ч 23 мин» / «1 h 23 min»; меньше минуты — отдельной строкой. */
    fun words(texts: DurationTexts, duration: Duration): String {
        val totalMinutes = duration.coerceAtLeastZero().inWholeMinutes
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            totalMinutes == 0L -> texts.lessThanMinute()
            hours == 0L -> texts.minutes(minutes)
            minutes == 0L -> texts.hours(hours)
            else -> texts.hoursMinutes(hours, minutes)
        }
    }

    /** Целые секунды с округлением вверх (как `seconds + (nano > 0)` в `java.time`). */
    private fun ceilSeconds(remaining: Duration): Long {
        val left = remaining.coerceAtLeastZero()
        val whole = left.inWholeSeconds
        return if (left > whole.seconds) whole + 1 else whole
    }

    private fun two(n: Long): String = n.toString().padStart(2, '0')

    private const val THAI = "th"
    private const val THAI_HOURS = "ชม"
    private const val THAI_HOURS_DOTTED = "ชม."
}
