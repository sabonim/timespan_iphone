package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.core.time.AppLocale
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.clock_label_hours
import com.sabonim.timespan.resources.clock_label_minutes
import com.sabonim.timespan.resources.clock_label_seconds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ClockRulesTest {

    @Test
    fun `dot clock is 25 dots wide like the mockup`() {
        assertEquals(25, DotFont.columns("01:24"))
        // Час без нуля впереди (помодоро дольше часа) — уже
        assertEquals(19, DotFont.columns("1:59"))
    }

    @Test
    fun `dots light up where the glyph has them`() {
        val lit = DotFont.lit("1:")
        // «1»: верх ножки — третья колонка первой строки; двоеточие — колонка 6, строки 2 и 4
        assertTrue(0 to 2 in lit)
        assertTrue(2 to 6 in lit && 4 to 6 in lit)
        assertEquals(10 + 2, lit.size)
    }

    @Test
    fun `arabic digits have their own dot glyphs`() {
        // Решение пользователя 2026-11-26: на арабском часы пишут «٠١:٢٤», а не латинские 0–9 точками
        val arabic = "٠١٢٣٤٥٦٧٨٩".map { DotFont.lit(it.toString()) }
        arabic.forEach { lit -> assertTrue(lit.all { (row, col) -> row in 0..6 && col in 0..4 }) }
        assertEquals(10, arabic.toSet().size, "все десять различаются")
        assertTrue(arabic.none { it == DotFont.lit("0") || it == DotFont.lit("2") }, "не латинские рисунки")
    }

    @Test
    fun `digits of a script without own glyphs draw like latin ones`() {
        // Персидские цифры ۰۱۲…: своего рисунка нет — как 0–9, а не падение
        assertEquals(DotFont.lit("01:24"), DotFont.lit("۰۱:۲۴"))
    }

    @Test
    fun `arabic clock groups use arabic digits`() {
        val arabic = AppLocale.forLanguageTag("ar")
        assertEquals(listOf("٠١", "٢٣", "٤٥"), ClockText.timerGroups(5025.seconds, arabic))
        assertEquals("٢٤:٣٧", ClockText.pomodoroDots((24 * 60 + 37).seconds, arabic))
    }

    @Test
    fun `timer bar shows seconds of the current minute`() {
        assertEquals(37, DotBar.elapsed((3600 + 24 * 60 + 37).seconds))
        assertEquals(0, DotBar.elapsed(5.minutes))
    }

    @Test
    fun `pomodoro bar rounds remaining dots up so the last second still shows one`() {
        val length = 25.minutes
        assertEquals(60, DotBar.remaining((24 * 60 + 37).seconds, length))
        assertEquals(1, DotBar.remaining(1.seconds, length))
        assertEquals(0, DotBar.remaining(Duration.ZERO, length))
        assertEquals(0, DotBar.remaining(5.minutes, Duration.ZERO))
        // Длину фазы укоротили посреди фазы — не больше 60
        assertEquals(60, DotBar.remaining(30.minutes, length))
    }

    @Test
    fun `exactly k sixtieths left lights exactly k dots - one millisecond more lights k + 1`() {
        // В дробях 31/60 давало 31,000…04 и лишнюю точку — при любой длине
        listOf(1L, 25L, 50L, 90L, 120L).forEach { minutes ->
            val length = minutes.minutes
            for (k in 0..60) {
                val left = length * k / 60
                assertEquals(k, DotBar.remaining(left, length), "$minutes min, $k/60")
                if (k < 60) assertEquals(k + 1, DotBar.remaining(left + 1.milliseconds, length), "$minutes min, $k/60 + 1 ms")
            }
        }
    }

    @Test
    fun `timer dots show hours and minutes - drums and cards get all three groups`() {
        val elapsed = 123.hours + 4.minutes + 5.seconds
        assertEquals("123:04", ClockText.timerDots(elapsed, AppLocale.ENGLISH))
        assertEquals(listOf("123", "04", "05"), ClockText.timerGroups(elapsed, AppLocale.ENGLISH))
        assertEquals(5, DotBar.elapsed(elapsed))
    }

    @Test
    fun `pomodoro dots always show minutes and seconds - even over an hour`() {
        assertEquals("60:00", ClockText.pomodoroDots(1.hours, AppLocale.ENGLISH))
        assertEquals("59:59", ClockText.pomodoroDots(3599.seconds, AppLocale.ENGLISH))
        // Секунды вверх, как в отсчёте: 1:59:59,4 — это ещё «120:00»
        assertEquals("120:00", ClockText.pomodoroDots(7199.seconds + 400.milliseconds, AppLocale.ENGLISH))
        // Барабаны и листочки над часом — три группы
        assertEquals(listOf("1", "59", "59"), ClockText.pomodoroGroups(7199.seconds, AppLocale.ENGLISH))
        assertEquals(listOf("24", "37"), ClockText.pomodoroGroups((24 * 60 + 37).seconds, AppLocale.ENGLISH))
    }

    @Test
    fun `flip labels match the groups`() {
        assertEquals(
            listOf(Res.string.clock_label_minutes, Res.string.clock_label_seconds),
            ClockText.labels(2),
        )
        assertEquals(
            listOf(Res.string.clock_label_hours, Res.string.clock_label_minutes, Res.string.clock_label_seconds),
            ClockText.labels(3),
        )
    }

    @Test
    fun `every digit glyph fits 5 by 7 and all ten differ`() {
        val patterns = (0..9).map { DotFont.lit(it.toString()) }
        patterns.forEach { lit -> assertTrue(lit.all { (row, col) -> row in 0..6 && col in 0..4 }) }
        assertEquals(10, patterns.toSet().size)
    }

    @Test
    fun `drum rolls on through the wrap in the direction of time`() {
        // Растёт: 9 → 0 — дальше вниз, а не назад через все цифры
        assertEquals(10, DrumRoll.next(position = 9, digit = 0, base = 10, countingDown = false))
        // Обратный отсчёт: 0 → 5 на барабане секунд-десятков — дальше вверх
        assertEquals(-1, DrumRoll.next(position = 0, digit = 5, base = 6, countingDown = true))
        // Позиция без обёртки: 19 показывает 9, следующая — 20
        assertEquals(20, DrumRoll.next(position = 19, digit = 0, base = 10, countingDown = false))
        assertEquals(4, DrumRoll.next(position = 4, digit = 4, base = 10, countingDown = false))
    }

    @Test
    fun `drum never rolls against the direction of time`() {
        // Обратный отсчёт: обычный шаг вниз
        assertEquals(4, DrumRoll.next(position = 5, digit = 4, base = 10, countingDown = true))
        // Отрицательная позиция (после 0 → 5) едет дальше вниз
        assertEquals(-2, DrumRoll.next(position = -1, digit = 4, base = 6, countingDown = true))
        // Шаг против времени — не кратчайший путь назад, а встать сразу
        assertNull(DrumRoll.next(position = 4, digit = 5, base = 10, countingDown = true))
        assertNull(DrumRoll.next(position = 5, digit = 4, base = 10, countingDown = false))
    }

    @Test
    fun `a jump of more than one digit snaps instead of spinning`() {
        assertNull(DrumRoll.next(position = 0, digit = 2, base = 6, countingDown = true))
        assertNull(DrumRoll.next(position = 3, digit = 1, base = 10, countingDown = false))
    }

    @Test
    fun `tens of minutes and seconds go to 5 - hours to 9`() {
        // «00:05:27»: часы, минуты, секунды
        assertEquals(10, DrumRoll.base(groupIndex = 0, groupCount = 3, digitIndex = 0, groupLength = 2))
        assertEquals(6, DrumRoll.base(groupIndex = 1, groupCount = 3, digitIndex = 0, groupLength = 2))
        assertEquals(10, DrumRoll.base(groupIndex = 1, groupCount = 3, digitIndex = 1, groupLength = 2))
        // «24:37» помодоро: минуты, секунды
        assertEquals(6, DrumRoll.base(groupIndex = 0, groupCount = 2, digitIndex = 0, groupLength = 2))
        // «123:04:05» — сотни часов
        assertEquals(10, DrumRoll.base(groupIndex = 0, groupCount = 3, digitIndex = 1, groupLength = 3))
    }

    @Test
    fun `hands follow elapsed time on a 12 hour dial`() {
        val elapsed = 13.hours + 24.minutes + 37.seconds
        assertEquals((1 + 24 / 60f) * 30, ElapsedHands.hourDegrees(elapsed), 0.001f)
        assertEquals(144f, ElapsedHands.minuteDegrees(elapsed), 0.001f)
    }
}
