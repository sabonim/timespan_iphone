package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.core.time.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.StringResource
import com.sabonim.timespan.core.time.DurationFormatter
import kotlin.time.Duration
import com.sabonim.timespan.core.time.AppLocale

/**
 * Правила новых часов из макета пользователя (точки, барабаны, червячки, ступеньки) —
 * без рисования, чтобы проверять тестами. Рисуют их `ClockFaces.kt`.
 */

/** Шрифт 5×7 для часов из точек (как в макете). Двоеточие — одна колонка. */
internal object DotFont {
    const val ROWS = 7

    private val glyphs: Map<Char, List<String>> = mapOf(
        '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
        '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
        '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        // Арабские цифры (решение пользователя 2026-11-26: на арабском — «٠١٢…», и на часах)
        '٠' to listOf("00000", "00000", "00100", "01110", "00100", "00000", "00000"),
        '١' to listOf("00100", "00100", "00100", "00100", "00100", "00100", "00100"),
        '٢' to listOf("10001", "01110", "01000", "01000", "01000", "01000", "01000"),
        '٣' to listOf("10101", "01010", "01000", "01000", "01000", "01000", "01000"),
        '٤' to listOf("00111", "01000", "00110", "01000", "10000", "10000", "01111"),
        '٥' to listOf("00000", "00100", "01010", "10001", "10001", "10001", "01110"),
        '٦' to listOf("11110", "00010", "00010", "00010", "00010", "00010", "00010"),
        '٧' to listOf("10001", "10001", "01010", "01010", "01010", "00100", "00100"),
        '٨' to listOf("00100", "00100", "01010", "01010", "01010", "10001", "10001"),
        '٩' to listOf("01110", "10001", "10001", "01111", "00001", "00001", "00001"),
        ':' to listOf("0", "0", "1", "0", "1", "0", "0"),
    )

    /** Ширина надписи в точках: знаки через пустую колонку. */
    fun columns(text: String): Int = text.sumOf { glyph(it).first().length } + (text.length - 1).coerceAtLeast(0)

    /** Горящие точки: (строка, колонка). */
    fun lit(text: String): Set<Pair<Int, Int>> {
        val on = mutableSetOf<Pair<Int, Int>>()
        var column = 0
        text.forEach { char ->
            val rows = glyph(char)
            rows.forEachIndexed { row, bits -> bits.forEachIndexed { k, bit -> if (bit == '1') on += row to column + k } }
            column += rows.first().length + 1
        }
        return on
    }

    /** Свой рисунок у 0–9 и арабских ٠–٩; цифры другой письменности, для которой рисунка нет, — как 0–9. */
    private fun glyph(char: Char): List<String> {
        glyphs[char]?.let { return it }
        val key = if (char.isDigit()) '0' + char.digitToInt() else char
        return glyphs[key] ?: error("no dot glyph for '$char'")
    }
}

/** Полоса из 60 точек под цифрами. */
internal object DotBar {
    const val DOTS = 60

    /** Таймер: горит столько точек, сколько секунд в текущей минуте. */
    fun elapsed(elapsed: Duration): Int = (elapsed.coerceAtLeast(Duration.ZERO).inWholeSeconds % DOTS).toInt()

    /**
     * Помодоро: горит доля оставшегося, гаснет справа налево (макет: вверх до целой
     * точки). В целых числах: в дробях ровно 31/60 давало 31,000…04 и лишнюю точку.
     */
    fun remaining(remaining: Duration, length: Duration): Int {
        val total = length.toMillis()
        if (total <= 0) return 0
        val left = remaining.coerceAtLeast(Duration.ZERO).toMillis().coerceAtMost(total)
        return ((left * DOTS + total - 1) / total).toInt()
    }
}

/**
 * Какое время какие часы показывают — из строк [DurationFormatter], одно правило
 * для таймера главного экрана и помодоро.
 */
internal object ClockText {
    /** Таймер: «01:23:45» → часы, минуты, секунды (цифры языка [locale]). */
    fun timerGroups(elapsed: Duration, locale: AppLocale): List<String> = DurationFormatter.digital(elapsed, locale).split(':')

    /** Таймер точками: часы и минуты; секунды показывает полоса. */
    fun timerDots(elapsed: Duration, locale: AppLocale): String = timerGroups(elapsed, locale).take(2).joinToString(":")

    /** Помодоро: «24:37», от часа — «1:59:59». */
    fun pomodoroGroups(remaining: Duration, locale: AppLocale): List<String> = DurationFormatter.countdown(remaining, locale).split(':')

    /** Помодоро точками: всегда минуты и секунды («89:59»), чтобы смысл цифр не менялся на часе. */
    fun pomodoroDots(remaining: Duration, locale: AppLocale): String = DurationFormatter.countdownMinutes(remaining, locale)

    /** Подписи листочков: три группы — «ЧАС / МИН / СЕК», две — «МИН / СЕК». */
    fun labels(groupCount: Int): List<StringResource> =
        listOf(Res.string.clock_label_hours, Res.string.clock_label_minutes, Res.string.clock_label_seconds).takeLast(groupCount)
}

/**
 * Барабан с цифрами: лента едет на соседнюю цифру — вниз, когда время растёт,
 * вверх при обратном отсчёте; через 9→0 (или 5→0) — дальше в ту же сторону.
 * Позиция хранится «без обёртки» (может уйти за 9 и ниже 0) — так прокрутка
 * всегда идёт в нужную сторону.
 */
internal object DrumRoll {

    /**
     * Куда ехать с позиции [position] (без обёртки), чтобы показать [digit] на
     * барабане из [base] цифр. Соседняя цифра — новая позиция; скачок больше
     * чем на одну (смена фазы помодоро, первое появление) — null: встать сразу.
     */
    fun next(position: Int, digit: Int, base: Int, countingDown: Boolean): Int? {
        val current = Math.floorMod(position, base)
        if (current == digit) return position
        val step = if (countingDown) -Math.floorMod(current - digit, base) else Math.floorMod(digit - current, base)
        return if (step == 1 || step == -1) position + step else null
    }

    /** Сколько цифр на барабане: десятки минут и секунд — 0…5, остальные — 0…9. */
    fun base(groupIndex: Int, groupCount: Int, digitIndex: Int, groupLength: Int): Int {
        val isHours = groupCount == 3 && groupIndex == 0
        val isTens = digitIndex == groupLength - 2
        return if (!isHours && isTens) 6 else 10
    }
}

/**
 * Углы стрелок для червячков и ступенек: сколько идёт дело, как на циферблате
 * (часы — на 12-часовом круге, минуты — на часовом). Градусы от «12» по часовой.
 */
internal object ElapsedHands {
    fun hourDegrees(elapsed: Duration): Float {
        val minutes = elapsed.coerceAtLeast(Duration.ZERO).toMinutes()
        return ((minutes / 60) % 12 + (minutes % 60) / 60f) * 30f
    }

    fun minuteDegrees(elapsed: Duration): Float = (elapsed.coerceAtLeast(Duration.ZERO).toMinutes() % 60) * 6f
}
