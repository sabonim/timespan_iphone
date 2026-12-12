package com.sabonim.timespan.core.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Часы на шкале суток — числами на любом языке.
 * Даты: сокращённый месяц без точки, год без «г.».
 */
class DateFormatterTest {

    @Test
    fun `hour marks are plain numbers up to 24 in any language`() {
        // Решение пользователя 2026-11-24: «6 AM · 12 PM» на узком экране слипались — везде как в русском
        assertEquals(listOf("0", "6", "12", "18", "24"), listOf(0, 6, 12, 18, 24).map { DateFormatter.hourMark(it, AppLocale.ENGLISH) })
    }

    private val ru = AppLocale.forLanguageTag("ru-RU")
    /** Язык из приложения — без страны, как у пользователя, выбравшего «Português». */
    private val portuguese = AppLocale.forLanguageTag("pt")
    /** «Bahasa Indonesia» из приложения — тег «id», без страны. */
    private val indonesian = AppLocale.forLanguageTag("id")
    private val today =LocalDate.parse("2026-11-24")

    @Test
    fun `short months carry no dot`() {
        assertEquals("3 окт", DateFormatter.dayShort(LocalDate.parse("2026-10-03"), today, ru))
        assertEquals("Oct 3", DateFormatter.dayShort(LocalDate.parse("2026-10-03"), today, AppLocale.US))
    }

    @Test
    fun `short weekdays carry no dot`() {
        // Французское «sam.» в таблетке начала недели обрезалось до «Sam»
        assertEquals("Sam", DateFormatter.dayOfWeekShort(DayOfWeek.SATURDAY, AppLocale.FRENCH))
        assertEquals("Пн", DateFormatter.dayOfWeekShort(DayOfWeek.MONDAY, ru))
        // Короткий заголовок дня во «Всех днях» — без точек, месяц по-русски в три буквы
        val monday = LocalDate.parse("2026-11-23")
        assertEquals("пн, 23 ноя", DateFormatter.dayHeaderShort(monday, ru))
        assertEquals("Mo, 23. Nov", DateFormatter.dayHeaderShort(monday, AppLocale.GERMAN))
        assertEquals("Mon, Nov 23", DateFormatter.dayHeaderShort(monday, AppLocale.US))
        // Во французском точка и у дня недели, и у месяца
        assertEquals("lun 23 nov", DateFormatter.dayHeaderShort(monday, AppLocale.FRENCH))
        // В португальском точка тоже и у дня недели, и у месяца
        assertEquals("seg, 23 de nov", DateFormatter.dayHeaderShort(monday, portuguese))
        // Индонезийский — как в Google Календаре: «Sen, 23 Nov», «3 Okt»
        assertEquals("Sen, 23 Nov", DateFormatter.dayHeaderShort(monday, indonesian))
        assertEquals("3 Okt", DateFormatter.dayShort(LocalDate.parse("2026-10-03"), today, indonesian))
        // Месяц, который язык сокращает длиннее трёх букв: «сент.» → «сен»
        assertEquals("ср, 23 сен", DateFormatter.dayHeaderShort(LocalDate.parse("2026-09-23"), ru))
        // И в строке «Недели»: немецкое «Fr., 6.» — без точки после сокращения, точка числа остаётся
        assertEquals("Fr, 6.", DateFormatter.weekdayAndDay(LocalDate.parse("2026-11-06"), AppLocale.GERMAN))
    }

    @Test
    fun `russian short months are three letters - in the case the day asks for`() {
        // Язык даёт «нояб.», «сент.», «февр.» — в карте года месяцы по три буквы, в датах так же
        assertEquals("16\u00A0ноя – 22\u00A0ноя", DateFormatter.weekRange(LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-22"), ru))
        assertEquals("28\u00A0сен – 4\u00A0окт", DateFormatter.weekRange(LocalDate.parse("2026-09-28"), LocalDate.parse("2026-10-04"), ru))
        assertEquals("5 фев", DateFormatter.dayShort(LocalDate.parse("2026-02-05"), today, ru))
        assertEquals("5 мая", DateFormatter.dayShort(LocalDate.parse("2026-05-05"), today, ru))
        // Полные названия не режутся
        assertEquals("Сентябрь 2026", DateFormatter.month(YearMonth(2026, 9), ru))
    }

    @Test
    fun `the year stands without the Russian year mark`() {
        assertEquals("12 мая 2025", DateFormatter.dayShort(LocalDate.parse("2025-05-12"), today, ru))
        assertEquals("Ноябрь 2026", DateFormatter.month(YearMonth(2026, 11), ru))
        assertEquals("May 12, 2025", DateFormatter.dayShort(LocalDate.parse("2025-05-12"), today, AppLocale.US))
        assertEquals("November 2026", DateFormatter.month(YearMonth(2026, 11), AppLocale.US))
    }

    @Test
    fun `a run of days names the month once - wherever the language puts the day`() {
        val first = LocalDate.parse("2026-10-01")
        assertEquals("1–24 октября", DateFormatter.dayRange(first, LocalDate.parse("2026-10-24"), ru))
        assertEquals("October 1–24", DateFormatter.dayRange(first, LocalDate.parse("2026-10-24"), AppLocale.US))
        assertEquals("1 октября", DateFormatter.dayRange(first, first, ru))
        // В немецком число дня — с точкой, и у первого тоже: не «1–24. Oktober»
        assertEquals("1.–24. Oktober", DateFormatter.dayRange(first, LocalDate.parse("2026-10-24"), AppLocale.GERMAN))
        // Арабские цифры — тоже число в начале даты: месяц один раз, точки нет
        assertEquals("١–٢٤ أكتوبر", DateFormatter.dayRange(first, LocalDate.parse("2026-10-24"), AppLocale.forLanguageTag("ar")))
        // В португальском между числом и месяцем «de»: месяц всё равно один раз
        assertEquals("1–24 de outubro", DateFormatter.dayRange(first, LocalDate.parse("2026-10-24"), portuguese))
        assertEquals("1–24 Oktober", DateFormatter.dayRange(first, LocalDate.parse("2026-10-24"), indonesian))
        // Внутри даты пробел неразрывный: «5 Nov» не рвётся на узком экране, перенос — только у «–»
        assertEquals("23\u00A0Okt – 5\u00A0Nov", DateFormatter.dayRange(LocalDate.parse("2026-10-23"), LocalDate.parse("2026-11-05"), indonesian))
        // Дни из разных месяцев — коротко, как неделя в заголовке
        assertEquals("28\u00A0сен – 1\u00A0окт", DateFormatter.dayRange(LocalDate.parse("2026-09-28"), first, ru))
    }

    @Test
    fun `japanese dates read as in Japan - ranges with a wave dash`() {
        val ja = AppLocale.forLanguageTag("ja")
        val first = LocalDate.parse("2026-10-01")
        assertEquals("11月23日(月)", DateFormatter.dayHeaderShort(LocalDate.parse("2026-11-23"), ja))
        assertEquals("10月3日", DateFormatter.dayShort(LocalDate.parse("2026-10-03"), today, ja))
        assertEquals("2025年5月12日", DateFormatter.dayShort(LocalDate.parse("2025-05-12"), today, ja))
        assertEquals("2026年11月", DateFormatter.month(YearMonth(2026, 11), ja))
        // Диапазон по-японски — через «～» без пробелов; месяц один раз, а «日» у второго числа остаётся
        // (было бы «10月1日–24» — число без «日»)
        assertEquals("10月1日～24日", DateFormatter.dayRange(first, LocalDate.parse("2026-10-24"), ja))
        assertEquals("10月10日～11日", DateFormatter.dayRange(LocalDate.parse("2026-10-10"), LocalDate.parse("2026-10-11"), ja))
        assertEquals("9月28日～10月1日", DateFormatter.dayRange(LocalDate.parse("2026-09-28"), first, ja))
        assertEquals("11月16日～11月22日", DateFormatter.weekRange(LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-22"), ja))
    }

    @Test
    fun `korean dates read as in Korea - ranges with a tilde`() {
        val ko = AppLocale.forLanguageTag("ko")
        val first = LocalDate.parse("2026-10-01")
        assertEquals("2026년 11월", DateFormatter.month(YearMonth(2026, 11), ko))
        // Месяц один раз, «일» у второго числа остаётся; тильда — как пишут диапазоны в Корее
        assertEquals("10월 1일~24일", DateFormatter.dayRange(first, LocalDate.parse("2026-10-24"), ko))
        assertEquals("9월 28일 ~ 10월 1일", DateFormatter.dayRange(LocalDate.parse("2026-09-28"), first, ko))
    }

    @Test
    fun `italian dates read as in Italy`() {
        val it = AppLocale.forLanguageTag("it")
        val monday = LocalDate.parse("2026-11-23")
        assertEquals("lun 23 nov", DateFormatter.dayHeaderShort(monday, it))
        assertEquals("Novembre 2026", DateFormatter.month(YearMonth(2026, 11), it))
        assertEquals("1–24 ottobre", DateFormatter.dayRange(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-24"), it))
    }

    @Test
    fun `thai dates use the buddhist year and keep the dots of abbreviations`() {
        val th = AppLocale.forLanguageTag("th")
        val monday = LocalDate.parse("2026-11-23")
        // Год — буддийской эры (+543), как в Таиланде; «พ.ย.» и «จ.» — сокращения с точками, без них не пишут
        assertEquals("พฤศจิกายน 2569", DateFormatter.month(YearMonth(2026, 11), th))
        assertEquals("12 พ.ค. 2568", DateFormatter.dayShort(LocalDate.parse("2025-05-12"), today, th))
        assertEquals("3 ต.ค.", DateFormatter.dayShort(LocalDate.parse("2026-10-03"), today, th))
        assertOneOf(setOf("จ. 23 พ.ย.", "จันทร์ 23 พ.ย."), DateFormatter.dayHeaderShort(monday, th))
        assertOneOf(setOf("จ. 23", "จันทร์ 23"), DateFormatter.weekdayAndDay(monday, th))
        assertOneOf(setOf("จ.", "จันทร์"), DateFormatter.dayOfWeekShort(DayOfWeek.MONDAY, th))
        assertEquals("1–24 ตุลาคม", DateFormatter.dayRange(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-24"), th))
    }

    @Test
    fun `vietnamese dates read as in Vietnam`() {
        val vi = AppLocale.forLanguageTag("vi")
        val monday = LocalDate.parse("2026-11-23")
        // Как во вьетнамском Android: «thg» — сокращение «tháng», день недели — «Th 2» … «CN»
        assertEquals("Tháng 11 năm 2026", DateFormatter.month(YearMonth(2026, 11), vi))
        assertEquals("12 thg 5, 2025", DateFormatter.dayShort(LocalDate.parse("2025-05-12"), today, vi))
        assertEquals("3 thg 10", DateFormatter.dayShort(LocalDate.parse("2026-10-03"), today, vi))
        assertOneOf(setOf("Th 2, 23 thg 11", "Thứ 2, 23 thg 11"), DateFormatter.dayHeaderShort(monday, vi))
        assertEquals("Thứ Hai, 23 tháng 11", DateFormatter.dayHeader(monday, vi))
        assertEquals("CN", DateFormatter.dayOfWeekShort(DayOfWeek.SUNDAY, vi))
        // У полосок недели — коротко, как в календарях (решение пользователя 2026-11-30)
        assertEquals("T2 23", DateFormatter.weekdayAndDay(monday, vi))
        assertEquals("T7 28", DateFormatter.weekdayAndDay(LocalDate.parse("2026-11-28"), vi))
        assertEquals("CN 29", DateFormatter.weekdayAndDay(LocalDate.parse("2026-11-29"), vi))
        // Месяц один раз — число перед словом «tháng»
        assertEquals("1–24 tháng 10", DateFormatter.dayRange(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-24"), vi))
        assertEquals("16 thg 11 – 22 thg 11", DateFormatter.weekRange(LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-22"), vi))
    }

    @Test
    fun `hindi dates read as in India`() {
        val hi = AppLocale.forLanguageTag("hi")
        val monday = LocalDate.parse("2026-11-23")
        // Как в хинди-Android: цифры латинские, сокращения — со знаком «॰» (не точка: «नव» без него — «новый»),
        // он остаётся, как точки в тайском
        assertEquals("नवंबर 2026", DateFormatter.month(YearMonth(2026, 11), hi))
        assertEquals("12 मई 2025", DateFormatter.dayShort(LocalDate.parse("2025-05-12"), today, hi))
        assertOneOf(setOf("3 अक्तू॰", "3 अक्टू॰"), DateFormatter.dayShort(LocalDate.parse("2026-10-03"), today, hi))
        assertEquals("सोम, 23 नव॰", DateFormatter.dayHeaderShort(monday, hi))
        assertEquals("सोमवार, 23 नवंबर", DateFormatter.dayHeader(monday, hi))
        assertEquals("रवि", DateFormatter.dayOfWeekShort(DayOfWeek.SUNDAY, hi))
        assertEquals("सोम 23", DateFormatter.weekdayAndDay(monday, hi))
        assertOneOf(setOf("1–24 अक्तूबर", "1–24 अक्टूबर"), DateFormatter.dayRange(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-24"), hi))
        assertEquals("16 नव॰ – 22 नव॰", DateFormatter.weekRange(LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-22"), hi))
    }

    @Test
    fun `a dot after the day number stays`() {
        // В немецком точка — часть числа («3. Okt.»): уходит только та, что после сокращения
        assertEquals("3. Okt", DateFormatter.dayShort(LocalDate.parse("2026-10-03"), today, AppLocale.GERMANY))
    }

    /**
     * Сокращения, которые в данных CLDR разных лет пишутся по-разному: первое — как в Android-версии,
     * второе — как в новых данных ICU (тайское «จันทร์» вместо «จ.», вьетнамское «Thứ 2» вместо «Th 2»,
     * хинди «अक्टू» вместо «अक्तू»). Что показывает iPhone — сверяем снимками; оставить ли системное
     * написание — решение пользователя в блоке 8 (PLAN.md).
     */
    private fun assertOneOf(expected: Set<String>, actual: String) =
        kotlin.test.assertTrue(actual in expected, "expected one of $expected but was <$actual>")
}
