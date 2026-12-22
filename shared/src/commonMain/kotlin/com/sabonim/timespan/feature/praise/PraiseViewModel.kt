package com.sabonim.timespan.feature.praise

import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_load_failed
import androidx.lifecycle.ViewModel
import com.sabonim.timespan.core.ui.PraiseOverlay
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.data.repo.StatsRepository
import com.sabonim.timespan.domain.praise.Praise
import com.sabonim.timespan.domain.stats.DayStats
import com.sabonim.timespan.domain.stats.EveningSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/** Очередь похвал поверх приложения (SPEC.md, «Похвала»). */
class PraiseViewModel(
    private val overlay: PraiseOverlay,
    private val stats: StatsRepository,
    private val messages: UserMessages,
    private val clock: AppClock,
) : ViewModel() {
    val queue: StateFlow<List<Praise>> = overlay.current

    fun done() = overlay.dismissFirst()

    /** Итог дня [day] для утреннего окна — тот же расчёт, что в вечерней сводке (закрытые сессии). */
    fun daySummary(day: LocalDate): Flow<DayStats?> = stats.observeDays(day, day)
        .map<_, DayStats?> { entries -> EveningSummary.stats(day, entries, clock.instant()) }
        // Не прочитали — окно без итога, но со сном; человек узнает о сбое
        .catchReporting(messages, Res.string.error_load_failed, null)
}
