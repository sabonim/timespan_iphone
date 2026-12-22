package com.sabonim.timespan.feature.praise

import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.*
import com.sabonim.timespan.core.ui.durationTexts
import com.sabonim.timespan.core.ui.appViewModel
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.ConsoleDialogText
import com.sabonim.timespan.core.ui.components.LedRow
import com.sabonim.timespan.core.ui.components.DayTotals
import com.sabonim.timespan.core.ui.components.PraiseScreen
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.SupportScreen
import com.sabonim.timespan.core.ui.components.ValueStyle
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.components.valueText
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.praise.Praise
import com.sabonim.timespan.domain.stats.DayStats
import com.sabonim.timespan.domain.praise.PraiseRules

/** Ставится один раз в корне приложения (App.kt): похвалы по очереди. */
@Composable
fun PraisePrompts(viewModel: PraiseViewModel = appViewModel { c -> PraiseViewModel(c.praise, c.stats, c.messages, c.clock) }) {
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val praise = queue.firstOrNull() ?: return
    // Утро после ночного сна — с итогом вчерашнего дня (решение пользователя)
    val summary = (praise as? Praise.Slept)?.summaryDay?.let { day ->
        val flow = remember(day) { viewModel.daySummary(day) }
        flow.collectAsStateWithLifecycle(null).value
    }
    PraiseView(praise, summary, viewModel::done)
}

/** Одна похвала; [summary] — итог вчерашнего дня для «С добрым утром». Без ViewModel — для теста. */
@Composable
internal fun PraiseView(praise: Praise, summary: DayStats?, onDone: () -> Unit) {
    when (praise) {
        is Praise.Slept -> {
            val resources = durationTexts()
            val slept = DurationFormatter.words(resources, praise.slept)
            PraiseScreen(
                title = stringResource(if (praise.wellRested) Res.string.praise_slept_title else Res.string.praise_morning_title),
                text = valueText(stringResource(Res.string.praise_slept_text, slept), slept),
                doneIcon = vectorResource(Res.drawable.ic_sun),
                onDone = onDone,
                // Помидорка на ракете (решение пользователя 2026-11-18; раньше — сонная из макета)
                picture = { Image(painterResource(Res.drawable.praise_tomato_rocket), null, Modifier.width(Dimens.praisePictureSmall)) },
            ) {
                if (summary != null && summary.totals.isNotEmpty()) {
                    Spacer(Modifier.height(Dimens.gapLarge))
                    // «ВЧЕРА» слева, итог справа (макет)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.gapSmall),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionLabel(stringResource(Res.string.praise_yesterday), Modifier.weight(1f))
                        val total = DurationFormatter.words(resources, summary.total)
                        Text(
                            DurationFormatter.mono(total, currentLocale()),
                            Modifier.semantics { contentDescription = total },
                            style = ValueStyle,
                            color = ConsoleTheme.colors.text300,
                        )
                    }
                    Spacer(Modifier.height(Dimens.gap))
                    DayTotals(summary, dots = false)
                }
            }
        }
        is Praise.GoodNight -> ConsoleDialog(
            title = stringResource(Res.string.praise_good_night_title),
            confirm = stringResource(Res.string.praise_good_night_ok),
            onConfirm = onDone,
            onDismissRequest = onDone,
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(painterResource(Res.drawable.praise_tomato_sleep), null, Modifier.width(Dimens.praisePictureSmall))
            }
        }
        is Praise.StreakDay -> {
            val record = pluralStringResource(Res.plurals.streak_days, praise.record, praise.record)
            // Сегодняшний день длиннее прежнего рекорда — про рекорд говорим иначе
            val tail = if (praise.record >= praise.ordinal) stringResource(Res.string.praise_streak_record, record) else stringResource(Res.string.praise_streak_best)
            ConsoleDialog(
                title = stringResource(Res.string.praise_streak_title, praise.ordinal),
                confirm = stringResource(Res.string.praise_streak_ok),
                onConfirm = onDone,
                onDismissRequest = onDone,
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
                    // Помидорка с кубком — как в «Отличной работе!»
                    Image(painterResource(Res.drawable.pomodoro_tomato_cup), null, Modifier.width(Dimens.praisePictureSmall))
                    ConsoleDialogText(stringResource(Res.string.praise_streak_text, activityName(praise.activity), tail), Modifier.fillMaxWidth())
                    LedRow(STREAK_LAMPS, minOf(praise.ordinal, STREAK_LAMPS))
                }
            }
        }
        is Praise.Support -> {
            // Фраза и цитата сменяются (решение пользователя): какие — по времени начала дела
            val phrases = stringArrayResource(Res.array.praise_support)
            val quotes = stringArrayResource(Res.array.praise_quotes)
            val pick = PraiseRules.pick(praise.seed, phrases.size, quotes.size)
            val quote = PraiseRules.quote(quotes[pick.quote])
            SupportScreen(
                phrase = phrases[pick.phrase],
                quote = quote.text,
                author = quote.author,
                name = activityName(praise.activity),
                onGo = onDone,
                icon = { ActivityIconView(praise.activity, Dimens.supportIcon, tinted = false) },
            )
        }
    }
}

/** Лампочки в окне похвалы за серию — неделя. */
private const val STREAK_LAMPS = 7
