package com.sabonim.timespan.domain.praise

import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.stats.Streak
import com.sabonim.timespan.domain.tracking.DayChange
import com.sabonim.timespan.domain.tracking.TrackingRules
import kotlinx.datetime.LocalDate
import kotlin.time.Duration
import kotlin.time.Instant

/** Похвала на весь экран (SPEC.md, «Похвала»): крупная иконка дела и подпись. */
sealed interface Praise {
    val activity: TrackedActivity

    /**
     * Проснулись (решение пользователя): поспали не меньше нормы сна (AppSettings.sleepGoal) —
     * «Вы выспались!» ([wellRested]), меньше, но сон начал новый день — «С добрым
     * утром!». Начал новый день — итог закончившегося дня [summaryDay].
     */
    data class Slept(
        override val activity: TrackedActivity,
        val slept: Duration,
        val wellRested: Boolean,
        val summaryDay: LocalDate?,
    ) : Praise

    /**
     * Начали дело с «Поддержкой». Фраз и цитат несколько (решение пользователя), они
     * сменяют друг друга: какие взять — [PraiseRules.pick] по [seed] (тексты в ресурсах).
     */
    data class Support(override val activity: TrackedActivity, val seed: Long) : Praise

    /**
     * «Круглый» день серии у дела с «Серией»: сегодня [ordinal]-й день подряд; [record] — самая
     * длинная серия до сих пор (SPEC.md, «Статистика» → «Серии»).
     */
    data class StreakDay(override val activity: TrackedActivity, val ordinal: Int, val record: Int) : Praise

    /** Легли спать — окно «Спокойной ночи» со спящей помидоркой (решение пользователя 2026-11-18). */
    data class GoodNight(override val activity: TrackedActivity) : Praise
}

/** Номера пожелания и цитаты в своих списках. */
data class SupportPick(val phrase: Int, val quote: Int)

/** Цитата и строка автора («— Оливер Голдсмит»); автора может не быть. */
data class Quote(val text: String, val author: String?)

/** Когда хвалить — чистые правила. */
object PraiseRules {

    /**
     * После переключения с [previous] на [next] в [switchedAt]: сначала за сон (он
     * был раньше), потом за серию и пожелание к новому делу. [sleepDays] — дни закрытого сна и
     * дела перед ним (TrackingService.dayChange): начал ли сон новый день, решает
     * DayAssigner, как и для вечерней сводки, — а не календарь. Случайное нажатие
     * «Сна» (сессия стёрта — null), вечерняя дрёма, дневной сон — дня не начинают.
     * [sleepGoal] — норма сна из настроек: поспали не меньше — «Вы выспались!».
     */
    fun afterSwitch(
        previous: CurrentSession?,
        next: TrackedActivity,
        switchedAt: Instant,
        sleepGoal: Duration,
        sleepDays: DayChange? = null,
        /** Серия нового дела, если сегодня её «круглый» день (StreakRules.milestoneToday). */
        streakDay: Streak? = null,
    ): List<Praise> = buildList {
        val slept = previous?.takeIf { it.activity.isSleep && !next.isSleep }?.let { switchedAt - it.session.start }
        // Сон дольше суток — забыли переключить (решение пользователя): ни похвалы, ни итога прошлого дня
        if (previous != null && slept != null && slept <= TrackingRules.LONGEST_SLEEP) {
            val newDay = sleepDays?.newDay == true
            val wellRested = slept >= sleepGoal
            if (wellRested || newDay) add(Praise.Slept(previous.activity, slept, wellRested, summaryDay = sleepDays?.before?.takeIf { newDay }))
        }
        // Со сна на сон (два дела «Сон») — не ложились заново
        if (next.isSleep && previous?.activity?.isSleep != true) add(Praise.GoodNight(next))
        // За серию — после сна и перед пожеланием: пожелание провожает в дело последним
        if (streakDay != null) add(Praise.StreakDay(next, streakDay.todayOrdinal, streakDay.record))
        if (next.needsSupport) add(Praise.Support(next, switchedAt.epochSeconds))
    }

    /**
     * Пожелание и цитата по [seed] — независимо друг от друга: цитата берёт номер
     * после деления на число фраз, иначе при общем делителе длин списков часть
     * сочетаний не выпадала бы никогда.
     */
    fun pick(seed: Long, phrases: Int, quotes: Int): SupportPick = SupportPick(
        phrase = seed.mod(phrases.toLong()).toInt(),
        quote = seed.floorDiv(phrases.toLong()).mod(quotes.toLong()).toInt(),
    )

    /**
     * Цитата из ресурсов — «текст\n— Автор»: автора макет пишет отдельной строкой
     * янтарным шильдиком (с тире, как в ресурсах). Без второй строки — автора нет.
     */
    fun quote(item: String): Quote {
        val cut = item.lastIndexOf('\n')
        if (cut < 0) return Quote(item.trim(), null)
        return Quote(item.substring(0, cut).trim(), item.substring(cut + 1).trim().ifEmpty { null })
    }
}
