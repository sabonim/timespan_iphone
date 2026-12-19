package com.sabonim.timespan.core.time

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/*
 * То, что в `java.time` было одной функцией, а в kotlinx-datetime 0.8 собирается из двух-трёх.
 * Одно место — чтобы перенесённые из Android-версии правила читались почти так же, как там.
 * API сверено с kotlinx-datetime 0.8.0 (github.com/Kotlin/kotlinx-datetime, README и сам jar).
 */

// --- Дни ---

fun LocalDate.plusDays(days: Long): LocalDate = plus(days, DateTimeUnit.DAY)
fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)
fun LocalDate.minusDays(days: Long): LocalDate = minus(days, DateTimeUnit.DAY)
fun LocalDate.minusDays(days: Int): LocalDate = minus(days, DateTimeUnit.DAY)
fun LocalDate.plusWeeks(weeks: Long): LocalDate = plus(weeks * 7, DateTimeUnit.DAY)
fun LocalDate.minusWeeks(weeks: Long): LocalDate = minus(weeks * 7, DateTimeUnit.DAY)
fun LocalDate.plusMonths(months: Long): LocalDate = plus(months, DateTimeUnit.MONTH)
fun LocalDate.minusMonths(months: Long): LocalDate = minus(months, DateTimeUnit.MONTH)

/** Номер дня от 1970-01-01 — так логический день лежит в БД (колонка `logicalDay`). */
fun LocalDate.toEpochDay(): Long = toEpochDays()

fun epochDay(day: Long): LocalDate = LocalDate.fromEpochDays(day)

/** Дней от [this] до [other] (как `ChronoUnit.DAYS.between`). */
fun LocalDate.daysTo(other: LocalDate): Long = (other.toEpochDays() - toEpochDays())

/** Ближайший [day] не позже этой даты (как `TemporalAdjusters.previousOrSame`). */
fun LocalDate.previousOrSame(day: DayOfWeek): LocalDate {
    val back = (dayOfWeek.isoDayNumber - day.isoDayNumber + 7) % 7
    return minusDays(back)
}

/** Ближайший [day] не раньше этой даты (как `TemporalAdjusters.nextOrSame`). */
fun LocalDate.nextOrSame(day: DayOfWeek): LocalDate {
    val ahead = (day.isoDayNumber - dayOfWeek.isoDayNumber + 7) % 7
    return plusDays(ahead)
}

/** День недели через [days] дней (как `DayOfWeek.plus`). */
fun DayOfWeek.plusDays(days: Long): DayOfWeek =
    DayOfWeek((((isoDayNumber - 1 + days) % 7 + 7) % 7 + 1).toInt())

// --- Месяцы ---

fun YearMonth.atDay(day: Int): LocalDate = LocalDate(year, month, day)
fun YearMonth.plusMonths(months: Long): YearMonth = firstDay.plus(DatePeriod(months = months.toInt())).yearMonth
fun YearMonth.minusMonths(months: Long): YearMonth = plusMonths(-months)
val LocalDate.monthValue: Int get() = month.ordinal + 1
fun LocalDate.lengthOfMonth(): Int = yearMonth.numberOfDays
fun LocalDate.withDayOfMonth(day: Int): LocalDate = LocalDate(year, month, day)

// --- Пояс и момент ---

fun Instant.toDate(zone: TimeZone): LocalDate = toLocalDateTime(zone).date
fun Instant.toTime(zone: TimeZone): LocalTime = toLocalDateTime(zone).time

/** Время на циферблате [time] в день [date] в поясе [zone] (как `date.atTime(time).atZone(zone).toInstant()`). */
fun LocalDate.at(time: LocalTime, zone: TimeZone): Instant = atTime(time).toInstant(zone)

/**
 * Сдвиг по циферблату, а не по прошедшему времени (как `LocalDateTime.minusHours` в `java.time`):
 * у LocalDateTime в kotlinx-datetime нет арифметики, считаем в UTC — там нет переводов часов.
 */
fun LocalDateTime.minusHours(hours: Int): LocalDateTime =
    (toInstant(TimeZone.UTC) - hours.hours).toLocalDateTime(TimeZone.UTC)

fun LocalDateTime.plusHours(hours: Int): LocalDateTime = minusHours(-hours)

/** Пояс по имени из БД (как `ZoneId.of`). */
fun zoneOf(id: String): TimeZone = TimeZone.of(id)

// --- Длительности ---

/** Как `Duration.between(start, end)`. */
fun between(start: Instant, end: Instant): Duration = end - start

fun Duration.coerceAtLeastZero(): Duration = if (isNegative()) Duration.ZERO else this

/** Как `java.time.Duration.toMinutes()`: целые минуты, отрицательное — вниз к нулю. */
fun Duration.toMinutes(): Long = inWholeMinutes
fun Duration.toMillis(): Long = inWholeMilliseconds
fun Duration.toHours(): Long = inWholeHours

/** Нулевая ли длительность (как `java.time.Duration.isZero`). */
val Duration.isZero: Boolean get() = this == Duration.ZERO

fun instantOfEpochMilli(ms: Long): Instant = Instant.fromEpochMilliseconds(ms)

/** Начало минуты (как `instant.truncatedTo(ChronoUnit.MINUTES)`); до 1970 — тоже вниз. */
fun Instant.truncatedToMinutes(): Instant = Instant.fromEpochSeconds(epochSeconds.floorDiv(60L) * 60L)

/**
 * Все моменты с временем на циферблате [this] в поясе [zone], по порядку (как пара
 * `withEarlierOffsetAtOverlap` / `withLaterOffsetAtOverlap` у `ZonedDateTime`): при переводе
 * часов назад их два; в «дыре» при переводе вперёд — один, сдвинутый вперёд (как `toInstant(zone)`).
 * В kotlinx-datetime 0.8 выбора смещения при наложении нет — перебираем смещения пояса рядом.
 */
fun LocalDateTime.instantsIn(zone: TimeZone): List<Instant> {
    val guess = toInstant(zone)
    val offsets = listOf(guess - 1.days, guess, guess + 1.days).map { zone.offsetAt(it) }.distinct()
    val exact = offsets.map { toInstant(it) }.filter { it.toLocalDateTime(zone) == this }.distinct().sorted()
    return exact.ifEmpty { listOf(guess) }
}
