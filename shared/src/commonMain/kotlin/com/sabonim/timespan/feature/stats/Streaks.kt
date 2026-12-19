package com.sabonim.timespan.feature.stats

import com.sabonim.timespan.core.ui.components.ConsoleCard
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import com.sabonim.timespan.core.ui.components.consoleScroll
import com.sabonim.timespan.core.ui.rememberNow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.components.AboutPanel
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.Led
import com.sabonim.timespan.core.ui.components.RowLine
import com.sabonim.timespan.core.ui.components.TagLabel
import com.sabonim.timespan.core.ui.components.ValueStyle
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.stats.ActivityCalendar
import com.sabonim.timespan.domain.stats.Streak
import com.sabonim.timespan.domain.stats.StreakRules
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/** Серия одной активности для списка: сама серия и лампочки последних [LAMP_DAYS] дней. */
internal data class StreakRow(val activity: TrackedActivity, val streak: Streak, val lamps: List<Boolean>)

/** Действующие активности с «Серией» ([activities], по порядку главного экрана) и их история [sessions]. */
data class StreakHistory(val activities: List<TrackedActivity>, val sessions: List<SessionEntry>)

/**
 * По строке на каждую активность с «Серией» — и на ту, у которой истории ещё нет (серия 0,
 * лампочки погашены). Порядок — как на главном экране.
 */
internal fun streakRows(history: StreakHistory, today: LocalDate, now: Instant): List<StreakRow> {
    val byActivity = history.sessions.groupBy { it.activity.id }
    return history.activities
        .sortedBy { it.sortOrder }
        .map { activity ->
            val byDay = ActivityCalendar.byDay(byActivity[activity.id].orEmpty(), activity.id, now)
            StreakRow(activity, StreakRules.streak(byDay, today), StreakRules.lamps(byDay, today, LAMP_DAYS))
        }
}

/**
 * Вкладка «Серии» — между «Активностью» и «Сном» (SPEC.md, «Статистика» → «Серии»; решение
 * пользователя 2026-11-25, раньше блок стоял в «Дне» под кольцом): сверху «Как считается»,
 * ниже у каждой активности с «Серией» — рекорд, лампочки последнего месяца и сколько дней идёт серия.
 * [history] — активности с «Серией» и их история; null — ещё читается (пусто, а не «серий нет»).
 */
@Composable
internal fun StreaksTab(history: StreakHistory?, today: LocalDate) {
    // Серии меняются раз в минуту, не чаще: день засчитывается с 10-й минуты
    val now = rememberNow().value
    val minute = now.epochSeconds / SECONDS_IN_MINUTE
    val rows = remember(history, today, minute) { history?.let { streakRows(it, today, now) } }
    Column(
        Modifier
            .fillMaxSize()
            .consoleScroll(rememberScrollState())
            // Отступы — как у «Сна»
            .padding(Dimens.screenPadding),
    ) {
        AboutPanel(
            title = stringResource(Res.string.streaks_how_title),
            text = stringResource(Res.string.streaks_how_text, DurationFormatter.words(durationTexts(), StreakRules.MIN_DAY)),
            icon = { Icon(AppIcons.InfoOutlined, contentDescription = null, tint = ConsoleTheme.colors.amberText, modifier = Modifier.size(Dimens.helpIcon)) },
        )
        Spacer(Modifier.height(Dimens.gapLarge))
        when {
            rows == null -> Unit
            rows.isEmpty() -> EmptyText(stringResource(Res.string.streaks_empty))
            else -> {
                // Список — на выпуклой карточке, пояснение над ним утоплено (решение пользователя 2026-11-25)
                ConsoleCard(contentPadding = PaddingValues(horizontal = Dimens.cardPad, vertical = Dimens.gapSmall)) {
                    rows.forEachIndexed { i, row ->
                        if (i > 0) RowLine()
                        StreakLine(row)
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakLine(row: StreakRow) {
    val c = ConsoleTheme.colors
    val name = activityName(row.activity)
    // На экране дни коротко — «12д», «12 j» (решение пользователя 2026-11-26), вслух — полностью
    val record = stringResource(Res.string.streak_record_value, pluralStringResource(Res.plurals.days_short, row.streak.record, row.streak.record))
    // Нет серии — на экране тоже «0д», а не «нет серии»: длинная фраза сжимала лампочки
    // (решение пользователя 2026-11-28); вслух по-прежнему «нет серии»
    val current = pluralStringResource(Res.plurals.days_short, row.streak.current, row.streak.current)
    val spoken = stringResource(
        Res.string.streak_row_spoken,
        name,
        if (row.streak.current > 0) pluralStringResource(Res.plurals.streak_days, row.streak.current, row.streak.current) else stringResource(Res.string.streak_none),
        stringResource(Res.string.streak_record_value, pluralStringResource(Res.plurals.streak_days, row.streak.record, row.streak.record)),
    )
    // Строка: иконка; справа от неё сверху — название и рекорд, снизу — лампочки дней и сколько дней идёт
    // серия (решение пользователя 2026-11-25: лампочки под названием, рекорд справа, дней в лампочках много)
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(vertical = Dimens.gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gap + Dimens.gapSmall),
    ) {
        ActivityIconView(row.activity, Dimens.timelineIcon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.gapSmall)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, color = c.text200, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TagLabel(record, record, valueHighlighted = false)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
                // Лампочки делят ширину поровну: на узком экране плотнее, боком — реже
                Row(Modifier.weight(1f)) {
                    row.lamps.forEach { lit ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Led(lit, size = Dimens.streakLamp) }
                    }
                }
                Text(
                    current,
                    style = ValueStyle,
                    color = if (row.streak.current > 0) c.amberText else c.text600,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = Dimens.streakValueColumn),
                )
            }
        }
    }
}

/** Сколько последних дней в лампочках (решение пользователя 2026-11-25; было 7). */
private const val LAMP_DAYS = 31
private const val SECONDS_IN_MINUTE = 60L
