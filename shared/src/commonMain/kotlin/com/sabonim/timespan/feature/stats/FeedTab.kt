package com.sabonim.timespan.feature.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.components.TomatoCount
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.components.QuietButton
import com.sabonim.timespan.core.ui.components.RowLine
import com.sabonim.timespan.core.ui.components.ValueStyle
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.domain.stats.DayStatsCalculator
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import com.sabonim.timespan.core.time.AppLocale

/**
 * «Общее → Все дни», в коде — лента дней (SPEC.md, «Статистика»): дата → иконки дел дня, самые долгие
 * первыми. Справа — помидорки дня и итог. Нажатие — открыть день.
 */
@Composable
internal fun FeedTab(
    feed: FeedUiState,
    today: LocalDate?,
    onOpenDay: (LocalDate) -> Unit,
    onLoadMore: () -> Unit,
) {
    if (feed.loading) return
    if (feed.days.isEmpty()) {
        EmptyText(stringResource(Res.string.stats_no_data))
        return
    }
    val now by rememberNow()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Dimens.screenPadding)) {
        itemsIndexed(feed.days, key = { _, it -> it.day.toEpochDay() }) { i, feedDay ->
            if (i > 0) RowLine()
            FeedRow(feedDay, today, now, onOpenDay)
        }
        if (feed.canLoadMore) {
            item {
                QuietButton(
                    stringResource(Res.string.stats_load_more),
                    onClick = onLoadMore,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.gapLarge),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedRow(feedDay: FeedDay, today: LocalDate?, now: Instant, onOpenDay: (LocalDate) -> Unit) {
    val resources = durationTexts()
    val locale = currentLocale()
    // Идёт ли в этом дне сессия сейчас — только тогда итог меняется каждую секунду
    val live = feedDay.entries.any { it.to == null }
    val stats = remember(feedDay, if (live) now else null) { DayStatsCalculator.compute(feedDay.day, feedDay.entries, now) }
    val c = ConsoleTheme.colors
    // Вслух — день, помидорки, итог и названия дел: иконки дел молчат (эмодзи — украшение), а названий
    // рядом с ними тут нет — без этого VoiceOver не сказал бы, чем был занят день
    val spoken = listOfNotNull(
        dayTitle(feedDay.day, today, locale),
        feedDay.pomodoros.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.stats_pomodoro_count, it, it) },
        DurationFormatter.words(resources, stats.total),
    ).plus(stats.totals.map { activityName(it.activity) })
        .joinToString(stringResource(Res.string.list_separator))
    // Макет: дата светлым, справа помидорки и итог моноширинными цифрами, ниже иконки дел
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(Res.string.calendar_open_day), role = Role.Button) { onOpenDay(feedDay.day) }
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(vertical = Dimens.gap + Dimens.gapSmall),
    ) {
        // Зазор между частями — иначе длинная дата («Domingo, 15 de noviembre») слипалась с итогом
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
            Text(
                dayTitle(feedDay.day, today, locale),
                // День и дата — моноширинным, как итог справа (решение пользователя 2026-11-25)
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFamily),
                color = c.text300,
                modifier = Modifier.weight(1f),
            )
            // Число помодоро дня (SPEC.md, «Лента дней»)
            if (feedDay.pomodoros > 0) {
                TomatoCount(feedDay.pomodoros, Dimens.tomatoInline)
            }
            // Без стрелки «›»: строка всё равно открывает день (решение пользователя 2026-11-25)
            Text(DurationFormatter.mono(DurationFormatter.words(resources, stats.total), locale), style = ValueStyle, color = c.text200)
        }
        Spacer(Modifier.height(Dimens.gap))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.gapSmall + Dimens.borderThin),
            verticalArrangement = Arrangement.spacedBy(Dimens.gapSmall),
        ) {
            stats.totals.forEach { ActivityIconView(it.activity, Dimens.feedIcon) }
        }
    }
}

/** «Сегодня», «Вчера» или коротко «Чт, 8 окт» (решение пользователя 2026-11-26: полная дата длинная). */
@Composable
internal fun dayTitle(day: LocalDate, today: LocalDate?, locale: AppLocale): String = when (day) {
    today -> stringResource(Res.string.stats_today)
    today?.minusDays(1) -> stringResource(Res.string.stats_yesterday)
    else -> DateFormatter.dayHeaderShort(day, locale).replaceFirstChar { it.titlecase() }
}
