package com.sabonim.timespan.feature.stats

import com.sabonim.timespan.domain.stats.Night
import com.sabonim.timespan.domain.stats.SleepStats
import com.sabonim.timespan.domain.stats.StatsFixtures.at
import com.sabonim.timespan.domain.stats.StatsFixtures.berlin
import com.sabonim.timespan.domain.stats.StatsFixtures.day
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import com.sabonim.timespan.core.time.AppLocale
import com.sabonim.timespan.core.time.toTime

/** Шкала «Сна» — три подписи временем на часах, начало — самый ранний отход ко сну (решение пользователя 2026-11-24). */
class SleepAxisTest {

    private fun night(day: String, bed: String, wake: String): Night {
        val b = at(bed)
        val w = at(wake)
        val minutes = SleepStats.nightMinutes(b.toTime(berlin))
        return Night(day(day), b, w, minutes, minutes + (w - b).inWholeMinutes.toInt(), berlin, "blue")
    }

    private fun labels(vararg nights: Night) =
        axisLabels(checkNotNull(SleepStats.summary(nights.toList(), 7.hours)), AppLocale("ru"))

    @Test
    fun `after midnight - 00 - 08 - 16`() {
        assertEquals(listOf("00:00", "08:00", "16:00"), labels(night("2026-11-20", "2026-11-20T00:30", "2026-11-20T15:00")))
    }

    @Test
    fun `bed at 22 - scale starts at 22`() {
        assertEquals(listOf("22:00", "04:00", "10:00"), labels(night("2026-11-20", "2026-11-19T22:00", "2026-11-20T07:00")))
    }
}
