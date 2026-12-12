package com.sabonim.timespan.domain.tracking

import com.sabonim.timespan.core.time.DayAssigner
import com.sabonim.timespan.core.time.DaySplitter
import com.sabonim.timespan.core.time.DayRules
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.data.repo.SessionStore
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.core.time.AppClock
import kotlinx.datetime.LocalDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Чем кончилось переключение. [RESUMED] — новое не началось: ошибочную сессию стёрли, и прежняя
 * сессия той же активности идёт дальше — хвалить и желать успехов второй раз не за что.
 */
enum class SwitchResult { STARTED, RESUMED, ALREADY_CURRENT }

/**
 * Логический день сессии ([after]) и той, что шла прямо перед ней ([before]). Сон
 * начал новый день — [newDay]: так решает DayAssigner, а не календарь. Одно правило
 * для вечерней сводки и утреннего окна.
 */
data class DayChange(val before: LocalDate, val after: LocalDate) {
    val newDay: Boolean get() = after > before
}

/** Правила трекинга (SPEC.md, «Трекинг»). */
object TrackingRules {
    /** Короче — случайное нажатие: в историю не попадает (решение пользователя). */
    val MIN_SESSION: Duration = 10.seconds

    /**
     * Сон дольше — забыли переключить (решение пользователя 2026-11-24): сном остаётся «Норма сна»
     * от начала, остальное — «Свобода». Сон в следующие дни не уходит.
     */
    val LONGEST_SLEEP: Duration = 24.hours
}

/**
 * Единственный, кто меняет сессии (docs/code-rules.md, «Инвариант трекинга»):
 * сессии идут встык, открытая — не больше одной, логические дни пересчитаны.
 *
 * Переключиться можно и на архивную активность: кнопки в уведомлении
 * (этап 2) могли быть показаны до архивации.
 */
class TrackingService(
    private val store: SessionStore,
    private val activities: ActivityRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) {

    /**
     * Переключиться на активность.
     *
     * Текущая сессия считается ошибкой и заменяется целиком, если она
     * оказалась бы короче [TrackingRules.MIN_SESSION] (случайное нажатие) или
     * «начал N минут назад» уходит раньше её начала. Новая активность тогда
     * начинается с начала ошибочной; если перед ошибочной шла та же активность —
     * она просто продолжается, без двух одинаковых сессий подряд.
     *
     * @param startedAgo «начал N минут назад».
     */
    suspend fun switchTo(activityId: Long, startedAgo: Duration = Duration.ZERO): SwitchResult {
        require(!startedAgo.isNegative()) { "startedAgo must not be negative" }
        val current = settings.current()
        val fallbackHour = current.dayFallbackHour
        return store.transaction {
            checkNotNull(activities.get(activityId)) { "activity $activityId missing" }
            val now = clock.instant()
            // Переключение из шторки, без входа в приложение: забытый сон сначала обрезается
            trimForgottenSleepInTransaction(current.sleepGoal, fallbackHour, now)
            val open = store.open()
            if (open?.activityId == activityId) return@transaction SwitchResult.ALREADY_CURRENT

            var start = now.minus(startedAgo)
            val changedFrom = minOf(open?.start ?: start, start)
            if (open == null) {
                store.insertOpen(activityId, start, clock.zone)
            } else if (start - open.start >= TrackingRules.MIN_SESSION) {
                store.close(open.id, start)
                store.insertOpen(activityId, start, clock.zone)
            } else {
                start = open.start
                store.delete(open.id)
                val previous = store.closedEndingAt(start)
                if (previous?.activityId == activityId) {
                    store.reopen(previous.id)
                    recomputeDaysInTransaction(minOf(changedFrom, previous.start).minus(DayRules.RECOMPUTE_MARGIN), fallbackHour, now)
                    return@transaction SwitchResult.RESUMED
                } else {
                    store.insertOpen(activityId, start, clock.zone)
                }
            }
            recomputeDaysInTransaction(changedFrom.minus(DayRules.RECOMPUTE_MARGIN), fallbackHour, now)
            SwitchResult.STARTED
        }
    }

    suspend fun goFree(): SwitchResult = switchTo(activities.freedom().id)

    /**
     * Правка ленты дня (TimelinePlanner) — одна транзакция, затем пересчёт дней.
     *
     * Если правка накроет дела целиком, ничего не записывается: вернётся
     * [EditOutcome.NeedsConfirm] со списком. Повтор с [confirmedRemoved] (id из
     * этого списка) записывает — только если пропадает ровно то, что человек
     * видел: история могла измениться между предупреждением и «Изменить».
     *
     * Порядок записи бережёт триггер «одна открытая сессия»: сначала удаления и
     * закрытые сессии, идущая — последней.
     * @throws TimelineEditException правку нельзя сделать (причина — для человека).
     */
    suspend fun apply(edit: TimelineEdit, confirmedRemoved: Set<Long> = emptySet()): EditOutcome {
        val current = settings.current()
        val fallbackHour = current.dayFallbackHour
        return store.transaction {
            val now = clock.instant()
            val (activityId, from, to) = resolve(edit, now) ?: return@transaction EditOutcome.Unchanged
            val window = store.window(from, to)
            val plan = TimelinePlanner.plan(window, activityId, from, to, now, clock.zone)

            // Само правимое дело не «пропадает» — при смене дела оно просто становится другим
            val removed = plan.removed.filter { it.id != edit.sessionId }
            if (!confirmedRemoved.containsAll(removed.map { it.id })) {
                return@transaction EditOutcome.NeedsConfirm(
                    removed.map { SessionEntry(it, checkNotNull(activities.get(it.activityId)) { "activity of session ${it.id} missing" }) },
                )
            }

            write(window, plan)
            val changedFrom = minOf(from, window.firstOrNull()?.start ?: from)
            recomputeDaysInTransaction(changedFrom.minus(DayRules.RECOMPUTE_MARGIN), fallbackHour, now)
            // Правка могла сделать сон длиннее суток (сдвинули конец, сменили дело на «Сон»)
            trimForgottenSleepInTransaction(current.sleepGoal, fallbackHour, now)
            EditOutcome.Applied
        }
    }

    /**
     * Записать план правки поверх [window]. Порядок бережёт триггер «одна открытая сессия»:
     * сначала удаления и закрытые сессии, идущая — последней.
     */
    private suspend fun write(window: List<Session>, plan: TimelinePlan) {
        val keptIds = plan.result.mapNotNull { it.id }.toSet()
        window.filter { it.id !in keptIds }.forEach { store.delete(it.id) }
        val (running, closed) = plan.result.partition { it.end == null }
        (closed + running).forEach { p ->
            val old = p.id?.let { id -> window.first { it.id == id } }
            when {
                old == null -> store.insert(p.activityId, p.start, p.end, p.zone)
                old.activityId != p.activityId || old.start != p.start || old.end != p.end ->
                    store.update(old.id, p.activityId, p.start, p.end)
            }
        }
    }

    /**
     * Забытый сон (SPEC.md, «Граница дня»): сон длиннее [TrackingRules.LONGEST_SLEEP] — сном остаётся
     * «Норма сна» от начала, остальное становится «Свободой». Вызывается при входе в приложение
     * (идущий сон — решение пользователя: не будильником), при переключении и после правок и
     * восстановления. «Свобода» короче [TrackingRules.MIN_SESSION] (норма 24 ч, сон чуть длиннее
     * суток) не записывается — такой сон остаётся как есть. У идущего сна id переходит к «Свободе»
     * (TimelinePlanner): на нём держатся напоминание в шторке и тишина «до смены».
     */
    suspend fun trimForgottenSleep() {
        val current = settings.current()
        store.transaction { trimForgottenSleepInTransaction(current.sleepGoal, current.dayFallbackHour, clock.instant()) }
    }

    private suspend fun trimForgottenSleepInTransaction(sleepGoal: Duration, fallbackHour: Int, now: Instant) {
        // Отбор — в запросе: короткий хвост и сон, кончившийся «в будущем», не находятся каждый раз заново
        val forgotten = store.forgottenSleep(TrackingRules.LONGEST_SLEEP, sleepGoal, TrackingRules.MIN_SESSION, now)
        if (forgotten.isEmpty()) return
        val freedom = activities.freedom().id
        for (sleep in forgotten) {
            val cut = sleep.start.plus(sleepGoal)
            // Тот же путь, что правка ленты: «Свобода» склеится с «Свободой» сразу после сна
            val window = store.window(cut, sleep.end)
            write(window, TimelinePlanner.plan(window, freedom, cut, sleep.end, now, sleep.zone))
        }
        recomputeDaysInTransaction(forgotten.first().start.minus(DayRules.RECOMPUTE_MARGIN), fallbackHour, now)
    }

    /**
     * Правка → «записать дело на отрезок [from, to]» (to = null — до сейчас и дальше);
     * null — правка ничего не меняет (то же время или то же дело: повторное нажатие, «ОК» без изменений).
     */
    private suspend fun resolve(edit: TimelineEdit, now: Instant): Triple<Long, Instant, Instant?>? {
        val s = store.get(edit.sessionId) ?: reject(TimelineEditException.Reason.GONE)
        val sessionEnd = s.end ?: now
        return when (edit) {
            is TimelineEdit.ChangeActivity -> {
                requireActivity(edit.activityId)
                if (edit.activityId == s.activityId) null else Triple(edit.activityId, s.start, s.end)
            }
            is TimelineEdit.MoveStart -> when {
                edit.start == s.start -> null
                edit.start > now -> reject(TimelineEditException.Reason.IN_FUTURE)
                edit.start >= sessionEnd -> reject(TimelineEditException.Reason.EMPTY)
                edit.start < s.start -> Triple(s.activityId, edit.start, s.start)
                else -> {
                    // Начало позже — время до него забирает предыдущее дело
                    val previous = store.closedEndingAt(s.start) ?: reject(TimelineEditException.Reason.NO_PREVIOUS)
                    Triple(previous.activityId, s.start, edit.start)
                }
            }
            is TimelineEdit.MoveEnd -> {
                val end = s.end ?: reject(TimelineEditException.Reason.RUNNING)
                when {
                    edit.end == end -> null
                    edit.end > now -> reject(TimelineEditException.Reason.IN_FUTURE)
                    edit.end <= s.start -> reject(TimelineEditException.Reason.EMPTY)
                    edit.end > end -> Triple(s.activityId, end, edit.end)
                    else -> {
                        // Конец раньше — время после него забирает следующее дело (у закрытой оно всегда есть)
                        val next = checkNotNull(store.startingAt(end)) { "closed session ${s.id} has no next" }
                        Triple(next.activityId, edit.end, end)
                    }
                }
            }
            is TimelineEdit.InsertInside -> when {
                edit.from >= edit.to -> reject(TimelineEditException.Reason.EMPTY)
                edit.to > now -> reject(TimelineEditException.Reason.IN_FUTURE)
                edit.from < s.start || edit.to > sessionEnd -> reject(TimelineEditException.Reason.OUTSIDE_SESSION)
                else -> {
                    requireActivity(edit.activityId)
                    if (edit.activityId == s.activityId) null else Triple(edit.activityId, edit.from, edit.to)
                }
            }
        }
    }

    /** Выбранное дело могли удалить, пока окно было открыто (или до восстановления после выгрузки). */
    private suspend fun requireActivity(id: Long) {
        activities.get(id) ?: reject(TimelineEditException.Reason.GONE)
    }

    private fun reject(reason: TimelineEditException.Reason): Nothing = throw TimelineEditException(reason)

    /**
     * Изменить дело. Сменилась галочка «Сон» — пересчитать логические дни: сон
     * делит дни (DayAssigner), прошлые ночи теперь считаются иначе. Путь карточки дела
     * («Сон» ставят только в ней); галочки «Моих активностей» идут через [setFlags] — тот же
     * [editActivity].
     */
    suspend fun updateActivity(id: Long, draft: ActivityDraft) = editActivity(id) { draft }

    /**
     * Галочка из «Моих активностей» («Серия», «Поддержка»): меняется только переданная, другие —
     * как в БД сейчас. [isSleep] в списке не ставят (столбца нет) — он для тестов забытого сна.
     */
    suspend fun setFlags(id: Long, isSleep: Boolean? = null, needsSupport: Boolean? = null, tracksStreak: Boolean? = null) = editActivity(id) {
        it.copy(
            isSleep = isSleep ?: it.isSleep,
            needsSupport = needsSupport ?: it.needsSupport,
            tracksStreak = tracksStreak ?: it.tracksStreak,
        )
    }

    /** Изменение и пересчёт дней — одной транзакцией: не пересчиталось — не сохранилось, и человек это видит. */
    private suspend fun editActivity(id: Long, change: (ActivityDraft) -> ActivityDraft) {
        val current = settings.current()
        activities.edit(id, change) { before, after ->
            if (before.isSleep != after.isSleep) {
                val now = clock.instant()
                recomputeDaysInTransaction(Instant.fromEpochMilliseconds(0), current.dayFallbackHour, now)
                // Дело стало «Сном» — его долгие сессии теперь забытый сон
                if (after.isSleep) trimForgottenSleepInTransaction(current.sleepGoal, current.dayFallbackHour, now)
            }
        }
    }

    /** Дни сессии [sessionId] и той, что закончилась в её начале; null — сессии нет (стёрта как случайная) или она первая. */
    suspend fun dayChange(sessionId: Long): DayChange? = store.transaction {
        val session = store.get(sessionId) ?: return@transaction null
        val before = store.closedEndingAt(session.start) ?: return@transaction null
        DayChange(before.logicalDay, session.logicalDay)
    }

    /** Правило границы дня новее, чем то, по которому посчитана история, — пересчитать её один раз. */
    suspend fun recomputeIfRulesChanged() {
        if (settings.dayRulesVersion() >= DayRules.VERSION) return
        recomputeAllDays()
        settings.setDayRulesVersion(DayRules.VERSION)
    }

    /** После смены запасного часа границы дня — пересчитать всю историю. */
    suspend fun recomputeAllDays() {
        val fallbackHour = settings.current().dayFallbackHour
        store.transaction { recomputeDaysInTransaction(Instant.fromEpochMilliseconds(0), fallbackHour, clock.instant()) }
    }

    private suspend fun recomputeDaysInTransaction(from: Instant, fallbackHour: Int, now: Instant) {
        val rows = store.dayRowsFrom(from)
        if (rows.isEmpty()) return
        val days = DayAssigner.assign(
            sessions = rows.map { it.session },
            // День сессии перед окном — её последнего куска: долгая сессия заходит в следующие дни (DaySplitter)
            previousDay = store.lastBefore(from)?.let { DaySplitter.lastDay(it.start, it.end, it.zone, it.logicalDay, fallbackHour, now) },
            fallbackHour = fallbackHour,
            now = now,
        )
        rows.forEach { row ->
            val day = checkNotNull(days[row.session.id])
            if (day != row.logicalDay) store.setLogicalDay(row.session.id, day)
        }
    }
}
