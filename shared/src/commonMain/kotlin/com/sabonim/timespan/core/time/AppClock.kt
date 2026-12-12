package com.sabonim.timespan.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Часы логики: момент и пояс телефона. Замена `java.time.Clock` Android-версии —
 * имена те же ([instant], [zone], [millis]), чтобы перенесённый код читался так же.
 * Текущее время в логике — только через эти часы: тесты подставляют свои ([instant]
 * и [zone] меняются вручную).
 *
 * Instant и Clock — из стандартной библиотеки Kotlin (`kotlin.time`): kotlinx-datetime
 * 0.7+ перенёс их туда (github.com/Kotlin/kotlinx-datetime, CHANGELOG 0.7.0).
 */
abstract class AppClock {
    abstract fun instant(): Instant
    abstract val zone: TimeZone

    fun millis(): Long = instant().toEpochMilliseconds()
}

/**
 * Системные часы, которые замечают смену часового пояса: пояс читается каждый раз,
 * а не запоминается при создании — после перелёта сессии пишутся с новым поясом.
 */
object LiveZoneClock : AppClock() {
    override fun instant(): Instant = Clock.System.now()
    override val zone: TimeZone get() = TimeZone.currentSystemDefault()
}

/** Сегодняшняя дата на часах телефона (как `LocalDate.now(clock)`). */
fun AppClock.today(): LocalDate = instant().toLocalDateTime(zone).date

/** Время на циферблате телефона (как `LocalTime.now(clock)`). */
fun AppClock.timeOfDay(): LocalTime = instant().toLocalDateTime(zone).time
