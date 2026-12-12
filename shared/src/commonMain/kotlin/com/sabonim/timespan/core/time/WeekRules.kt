package com.sabonim.timespan.core.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** Начало недели (решение пользователя: любой день; не выбран — как принято у языка). */
object WeekRules {

    /**
     * Начало недели зависит от страны, а язык, выбранный в приложении, приходит без неё («fr», не «fr-FR»):
     * тогда берётся главная страна языка ([AppLocale.withRegion]) — во Франции неделя с понедельника.
     */
    fun firstDay(chosen: DayOfWeek?, locale: AppLocale): DayOfWeek =
        chosen ?: PlatformDates.firstDayOfWeek(locale.withRegion())

    /** Начало недели, в которую попадает [date]. */
    fun weekStart(date: LocalDate, firstDay: DayOfWeek): LocalDate = date.previousOrSame(firstDay)

    /** Семь дней недели по порядку, начиная с [firstDay]. */
    fun days(firstDay: DayOfWeek): List<DayOfWeek> = (0L until 7L).map { firstDay.plusDays(it) }
}
