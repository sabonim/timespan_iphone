package com.sabonim.timespan.core.time

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Начало недели (решение пользователя: любой день; по умолчанию — как в языке). */
class WeekRulesTest {

    private val thursday = LocalDate.parse("2026-10-08")

    @Test
    fun `not chosen - as the language says`() {
        assertEquals(DayOfWeek.MONDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("ru-RU")))
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.US))
    }

    @Test
    fun `language chosen in the app has no country - the week starts as in its main country`() {
        // Язык из приложения приходит как «fr», без страны; во Франции и Испании неделя — с понедельника
        assertEquals(DayOfWeek.MONDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("fr")))
        assertEquals(DayOfWeek.MONDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("es")))
        assertEquals(DayOfWeek.MONDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("ru")))
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("en")))
        // Португальский — главная страна Бразилия, там неделя с воскресенья
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("pt")))
        // Индонезийский — по стране, Индонезия (по CLDR — с воскресенья); и старым кодом «in», которым его зовёт Android
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("id")))
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale("in")))
        // Японский — Япония, неделя с воскресенья (CLDR)
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("ja")))
        // Корейский — Корея, тоже с воскресенья (CLDR)
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("ko")))
        // Итальянский — Италия, с понедельника
        assertEquals(DayOfWeek.MONDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("it")))
        // Тайский — Таиланд, с воскресенья (CLDR)
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("th")))
        // Вьетнамский — Вьетнам, с понедельника (CLDR)
        assertEquals(DayOfWeek.MONDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("vi")))
        // Хинди — Индия, с воскресенья (CLDR)
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("hi")))
        // Страна есть — решает она: французский в Канаде — с воскресенья
        assertEquals(DayOfWeek.SUNDAY, WeekRules.firstDay(null, AppLocale.forLanguageTag("fr-CA")))
    }

    @Test
    fun `a chosen day wins over the language and starts the week`() {
        val first = WeekRules.firstDay(DayOfWeek.SATURDAY, AppLocale.forLanguageTag("ru-RU"))
        assertEquals(LocalDate.parse("2026-10-03"), WeekRules.weekStart(thursday, first))
        assertEquals(thursday, WeekRules.weekStart(thursday, DayOfWeek.THURSDAY))
        assertEquals(
            listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY),
            WeekRules.days(first).take(3),
        )
    }

    @Test
    fun `chosen day is stored - nothing stored means the language`() = runTest {
        TestEnvironment().use { env ->
            assertNull(env.settings.current().weekStart)
            env.settings.setWeekStart(DayOfWeek.WEDNESDAY)
            assertEquals(DayOfWeek.WEDNESDAY, env.settings.current().weekStart)
        }
    }

    @Test
    fun `an unknown stored day falls back to the language - no crash`() = runTest {
        TestEnvironment().use { env ->
            env.dataStore.edit { it[stringPreferencesKey("week_start")] = "FUNDAY" }
            assertNull(env.settings.current().weekStart)
        }
    }
}
