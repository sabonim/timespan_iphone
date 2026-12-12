package com.sabonim.timespan.data.repo

import com.sabonim.timespan.core.time.DaySplitter
import com.sabonim.timespan.data.db.dao.PomodoroDao
import com.sabonim.timespan.data.db.dao.SessionDao
import com.sabonim.timespan.data.db.entity.SessionWithActivity
import com.sabonim.timespan.data.db.toDomain
import com.sabonim.timespan.data.db.toEntry
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.SessionEntry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.core.time.epochDay
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.toEpochDay
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/**
 * Чтение истории для статистики. День — логический (DayAssigner), а не
 * календарный: ночь до подъёма и вечер после полуночи — в своём дне. Долгая сессия
 * приходит кусками по дням (DaySplitter) — у каждого куска свой [SessionEntry.day].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsRepository(
    private val sessionDao: SessionDao,
    private val pomodoroDao: PomodoroDao,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) {
    /** Куски сессий логических дней [from]..[to] по порядку начала; идущий — без конца. */
    fun observeDays(from: LocalDate, to: LocalDate): Flow<List<SessionEntry>> =
        // Долгая сессия начата в одном из прошлых дней, а кусок у неё в этих: берётся всякая, что
        // кончилась не раньше чем за сутки до [from] (с запасом на пояс), лишние куски отсеиваются
        sessionDao.observeDaysTouching(from.toEpochDay(), to.toEpochDay(), from.minusDays(2).toEpochDay() * MILLIS_IN_DAY)
            .split { it.day in from..to }

    /** Сессии, задевающие [from, to) по времени, по порядку начала — для «Ритма» (шкала суток). Не режутся: шкала сама по часам. */
    fun observeWindow(from: Instant, to: Instant): Flow<List<SessionEntry>> =
        sessionDao.observeWindow(from.toEpochMilliseconds(), to.toEpochMilliseconds()).map { rows -> rows.map { it.toEntry() } }

    /** Фокусы помодоро, задевающие [from, to); to = null — до сейчас и дальше. */
    fun observeFocus(from: Instant, to: Instant?): Flow<List<PomodoroSegment>> =
        pomodoroDao.observeFocus(from.toEpochMilliseconds(), to?.toEpochMilliseconds() ?: Long.MAX_VALUE).map { rows -> rows.map { it.toDomain() } }

    /** Вся история одной активности кусками по дням — для её «Сводки». */
    fun observeActivity(activityId: Long): Flow<List<SessionEntry>> = sessionDao.observeActivity(activityId).split()

    /** То же разом. */
    suspend fun activitySessions(activityId: Long): List<SessionEntry> {
        val fallbackHour = settings.current().dayFallbackHour
        val now = clock.instant()
        return sessionDao.forActivity(activityId).flatMap { split(it, fallbackHour, now) }
    }

    /** Вся история действующих активностей с «Серией» кусками по дням — для списка серий во вкладке «День». */
    fun observeStreakSessions(): Flow<List<SessionEntry>> = sessionDao.observeStreakSessions().split()

    /** Самый ранний день истории; null — истории нет. */
    fun observeFirstDay(): Flow<LocalDate?> = sessionDao.observeFirstDay().map { it?.let(::epochDay) }

    /**
     * «Сегодня» — день последнего куска идущей сессии: забыли переключить «Сон» на неделю —
     * сегодня всё равно сегодняшняя дата. Сессий нет — null.
     */
    fun observeToday(): Flow<LocalDate?> =
        combine(sessionDao.observeOpenWithActivity(), fallbackHours()) { open, hour -> open to hour }
            .flatMapLatest { (open, hour) ->
                val session = open?.toEntry()?.session ?: return@flatMapLatest flowOf(null)
                ticks().map { now -> DaySplitter.lastDay(session.start, session.end, session.zone, session.logicalDay, hour, now) }
            }
            .distinctUntilChanged()

    /**
     * Строки → куски по дням. Идёт сессия — куски пересчитываются раз в минуту: пройдёт граница
     * дня, и появится новый; выдаётся только изменившееся.
     */
    private fun Flow<List<SessionWithActivity>>.split(keep: (SessionEntry) -> Boolean = { true }): Flow<List<SessionEntry>> =
        combine(this, fallbackHours()) { rows, hour -> rows to hour }
            .flatMapLatest { (rows, hour) ->
                val times = if (rows.any { it.session.endMs == null }) ticks() else flowOf(clock.instant())
                times.map { now -> rows.flatMap { split(it, hour, now) }.filter(keep) }
            }
            .distinctUntilChanged()

    private fun split(row: SessionWithActivity, fallbackHour: Int, now: Instant): List<SessionEntry> {
        val entry = row.toEntry()
        val s = entry.session
        val pieces = DaySplitter.pieces(s.start, s.end, s.zone, s.logicalDay, fallbackHour, now)
        if (pieces.size == 1) return listOf(entry)
        return pieces.map { entry.copy(day = it.day, from = it.from, to = it.to) }
    }

    private fun fallbackHours(): Flow<Int> = settings.settings.map { it.dayFallbackHour }.distinctUntilChanged()

    /** Сейчас — и дальше на границе каждой минуты. */
    private fun ticks(): Flow<Instant> = flow {
        while (true) {
            emit(clock.instant())
            delay(MILLIS_IN_MINUTE - clock.millis() % MILLIS_IN_MINUTE)
        }
    }

    private companion object {
        const val MILLIS_IN_MINUTE = 60_000L
        const val MILLIS_IN_DAY = 86_400_000L
    }
}
