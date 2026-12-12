package com.sabonim.timespan.core.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.yearMonth
import kotlin.time.Instant

/**
 * Единственный формат дат и времени суток в приложении. Перенесён из Android-версии
 * (core/time/DateFormatter.kt); шаблоны и названия даёт система ([PlatformDates]),
 * правила поверх — те же.
 */
object DateFormatter {

    /** Время суток в формате языка: «9:41» / «9:41 AM». */
    fun timeOfDay(instant: Instant, zone: TimeZone, locale: AppLocale): String = timeOfDay(instant.toTime(zone), locale)

    /** Время на циферблате в формате языка: «7:30» / «7:30 AM». */
    fun timeOfDay(time: LocalTime, locale: AppLocale): String = PlatformDates.shortTime(time, locale)

    /** Начало часа в формате языка: «04:00» / «4:00 AM». */
    fun hourOfDay(hour: Int, locale: AppLocale): String = timeOfDay(LocalTime(hour, 0), locale)

    /**
     * Час на шкалах суток (неделя, месяц, «В какие часы», «Сон»): «0 · 6 · 12 · 18 · 24» на любом
     * языке; [hour] — 0..24, 24 — конец суток. Решение пользователя 2026-11-24: «6 AM · 12 PM» на
     * узком экране слипались — шкала везде как в русском. Цифры — языка ([Digits]).
     */
    fun hourMark(hour: Int, locale: AppLocale): String = Digits.of(hour, locale)

    /**
     * День в заголовке статистики: «четверг, 8 октября» / «Thursday, October 8».
     * Порядок частей — как принято в языке (система подбирает шаблон сама).
     */
    fun dayHeader(date: LocalDate, locale: AppLocale): String = format(date, "EEEEdMMMM", locale)

    /**
     * Коротко, в списке «Всех дней»: «пн, 26 ноя» / «Mon, Nov 26» / «Mo, 26. Nov» — без точек
     * сокращения (решение пользователя 2026-11-26), кроме тайского ([noAbbreviationDots]).
     * В арабском у языка коротких названий нет — как полная.
     */
    fun dayHeaderShort(date: LocalDate, locale: AppLocale): String = format(date, "EEEdMMM", locale).shortMonths(locale)

    /** «16 ноября» / «November 16» — к словам «Сегодня», «Вчера» в заголовке дня. */
    fun dayMonth(date: LocalDate, locale: AppLocale): String = format(date, "dMMMM", locale)

    /**
     * Короткая дата у рекордов: «3 окт» / «Oct 3»; год — только если он не тот, что у [today]
     * («12 мая 2025» / «May 12, 2025»).
     */
    fun dayShort(date: LocalDate, today: LocalDate, locale: AppLocale): String =
        format(date, if (date.year == today.year) "dMMM" else "dMMMyyyy", locale).shortMonths(locale)

    /**
     * С какого момента идёт дело: «06:05»; началось не сегодня ([today] — дата на часах) — с датой:
     * «06:05 18 ноя» / «6:05 AM Nov 18» (решение пользователя 2026-11-24: забытый «Сон» был виден
     * только как «с 06:05»).
     */
    fun since(start: Instant, zone: TimeZone, today: LocalDate, locale: AppLocale): String {
        val time = timeOfDay(start, zone, locale)
        val date = start.toDate(zone)
        return if (date == today) time else "$time ${dayShort(date, today, locale)}"
    }

    /**
     * День в строке «Недели» и «Месяца»: «пн, 5» / «Mon 5» — месяц уже в заголовке (решение пользователя).
     * Без точки сокращения, как у месяцев и дней недели: немецкое «Fr, 6.», не «Fr., 6.».
     * По-вьетнамски — «T2 16», «CN 22», как в календарях и расписаниях: язык даёт длинное «Th 2, ngày 16»,
     * оно сжимало полоски на узком экране (решение пользователя 2026-11-30).
     */
    fun weekdayAndDay(date: LocalDate, locale: AppLocale): String =
        if (locale.language == VIETNAMESE) "${vietnameseWeekday(date.dayOfWeek)} ${date.day}"
        else format(date, "EEEd", locale).noAbbreviationDots(locale)

    /** «T2»…«T7» — «thứ hai»…«thứ bảy» (понедельник — второй день), воскресенье — «CN» (chủ nhật). */
    private fun vietnameseWeekday(day: DayOfWeek): String =
        if (day == DayOfWeek.SUNDAY) "CN" else "T${day.isoDayNumber + 1}"

    /** Неделя в заголовке: «5 окт – 11 окт» / «Oct 5 – Oct 11». */
    fun weekRange(start: LocalDate, end: LocalDate, locale: AppLocale): String {
        // Внутри даты — неразрывный пробел: на узком экране переносится только «–», а не «5 / Nov»
        // (индонезийское «23 Okt – 5 Nov» в карточке сна)
        fun unbroken(date: LocalDate) = format(date, "dMMM", locale).replace(' ', ' ')
        return "${unbroken(start)}${rangeDash(locale, spaced = true)}${unbroken(end)}".shortMonths(locale)
    }

    /**
     * Тире между датами: « – », у дней одного месяца — «–» без пробелов; по-японски — «～» без пробелов
     * всегда (так пишут диапазоны в Японии: «10月1日～24日»); по-корейски — тильда «~», как пишут в Корее
     * («10월 1일~24일», «11월 16일 ~ 11월 22일»).
     */
    private fun rangeDash(locale: AppLocale, spaced: Boolean): String = when {
        locale.language == JAPANESE -> "～"
        locale.language == KOREAN -> if (spaced) " ~ " else "~"
        spaced -> " – "
        else -> "–"
    }

    /**
     * Дни подряд словами — с чем сравнивают стрелки статистики: «1–24 октября» / «October 1–24»;
     * один день — «1 октября»; дни из разных месяцев — коротко, как неделя в заголовке («28 сен – 1 окт»).
     */
    fun dayRange(first: LocalDate, last: LocalDate, locale: AppLocale): String = when {
        first == last -> dayMonth(first, locale)
        first.yearMonth != last.yearMonth -> weekRange(first, last, locale)
        else -> {
            // Месяц называется один раз. Где в языке стоит число — по шаблону даты: «24 октября», «October 24»
            // или «10月24日» (по самой строке не понять: японская дата тоже начинается с цифры — месяца)
            val pattern = PlatformDates.bestPattern("dMMMM", locale)
            val dash = rangeDash(locale, spaced = false)
            val end = dayMonth(last, locale)
            if (pattern.indexOf('d') < pattern.indexOf('M')) {
                // Знак после числа — как у второй даты: немецкое «8.–12. November», русское «8–12 ноября»
                val mark = DAY_MARK.find(end)?.groupValues?.get(1).orEmpty()
                "${Digits.of(first.day, locale)}$mark$dash$end"
            } else {
                // Второе число — со своим знаком после него, если он есть: «October 1–24», «10月1日～24日»
                val dayPart = PlatformDates.format(last, pattern.substring(pattern.indexOf('d')), locale, buddhistYear = false)
                "${dayMonth(first, locale)}$dash$dayPart"
            }
        }
    }

    /** Месяц в заголовке: «Октябрь 2026» / «October 2026» / «พฤศจิกายน 2569». Форматируется первый день месяца. */
    fun month(month: YearMonth, locale: AppLocale): String =
        format(month.firstDay, "LLLLyyyy", locale).replaceFirstChar { it.titlecase() }

    /**
     * Дата по шаблону языка для набора частей [skeleton] — без пометы года: русское «2026 г.» пишем
     * просто «2026» (решение пользователя 2026-11-24). По-тайски год — буддийской эры, как пишут в
     * Таиланде: 2026 → «2569» (+543), без пометы «พ.ศ.». Все даты с названиями — только через него.
     */
    private fun format(date: LocalDate, skeleton: String, locale: AppLocale): String {
        val pattern = PlatformDates.bestPattern(skeleton, locale).replace(YEAR_MARK, "")
        val text = PlatformDates.format(date, pattern, locale, buddhistYear = locale.language == THAI)
        // По-русски даты строчными, как в Android-версии: «пн, 23 ноя». В словаре iOS сокращения дней —
        // с заглавной («Пн»); заглавная там, где нужна («Сентябрь 2026»), ставится отдельно
        return if (locale.language == RUSSIAN) text.lowercase() else text
    }

    /**
     * Сокращённый месяц в короткой дате (кроме него букв в ней нет) — без точки: «5 окт», а не «5 окт.»;
     * точка после числа («5. Okt») остаётся. По-русски — ещё и три буквы, как в карте года: язык
     * даёт «нояб», «сент», «февр», а нужно «ноя», «сен», «фев» (решения пользователя 2026-11-24).
     * Падеж при этом верный — «5 мая», а не «5 май», как вышло бы из названий карты года.
     */
    private fun String.shortMonths(locale: AppLocale): String {
        val plain = noAbbreviationDots(locale)
        return if (locale.language == RUSSIAN) plain.replace(WORD) { it.value.take(SHORT_MONTH_LETTERS) } else plain
    }

    /**
     * Без точек сокращения: «окт.» → «окт», «sam.» → «sam». В тайском точки — часть самого сокращения
     * («พ.ย.» — ноябрь, «จ.» — понедельник): без них выходит «พย», так не пишут — остаются.
     */
    private fun String.noAbbreviationDots(locale: AppLocale): String =
        if (locale.language == THAI) this else replace(ABBREVIATION_DOT, "")

    /** «'г'.» в шаблоне года вместе с пробелом перед ним (обычным или неразрывным). */
    private val YEAR_MARK = Regex("""[\s  ]*'г'\.?""")
    private val ABBREVIATION_DOT = Regex("""(?<=\p{L})\.""")
    private val WORD = Regex("""\p{L}+""")
    /** Точка сразу после числа дня в начале даты («12. November») — порядковое число по-немецки. */
    private val DAY_MARK = Regex("""^\p{Nd}+(\.?)""")
    private const val RUSSIAN = "ru"
    private const val JAPANESE = "ja"
    private const val KOREAN = "ko"
    private const val THAI = "th"
    private const val VIETNAMESE = "vi"
    private const val SHORT_MONTH_LETTERS = 3

    /**
     * Месяц у тепловой карты: «окт» / «Oct» — без точки (решение пользователя), поэтому из текстов
     * приложения ([names] — 12 коротких названий, ресурс `month_short`), а не из сокращений языка («окт.»).
     */
    fun monthShort(month: YearMonth, names: List<String>): String = names[month.month.ordinal]

    /** «понедельник» / «Monday» — с заглавной, для выбора дня. */
    fun dayOfWeek(day: DayOfWeek, locale: AppLocale): String =
        PlatformDates.weekdayName(day, locale, short = false).replaceFirstChar { it.titlecase() }

    /**
     * «Пн» / «Mon» — без точки сокращения, как месяцы ([shortMonths]): французское «sam.» в таблетке
     * начала недели обрезалось до «Sam».
     */
    fun dayOfWeekShort(day: DayOfWeek, locale: AppLocale): String =
        PlatformDates.weekdayName(day, locale, short = true).noAbbreviationDots(locale).replaceFirstChar { it.titlecase() }
}
