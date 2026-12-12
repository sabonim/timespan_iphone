package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.resources.*
import androidx.compose.ui.text.TextStyle
import com.sabonim.timespan.core.ui.theme.AppText
import com.sabonim.timespan.core.time.DurationTexts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.currentLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.core.ui.theme.MonoFamily
import com.sabonim.timespan.domain.stats.ActivityTotal
import com.sabonim.timespan.domain.stats.DayStats
import kotlin.math.roundToInt

/**
 * Итоги дня по делам в выпуклой карточке (макет): точка цвета, иконка, название,
 * время, процент; между строками тонкие черты. Одна таблица для «Дня» в статистике
 * и для утреннего окна с итогом вчерашнего дня ([dots] = false — там без точек).
 */
@Composable
fun DayTotals(stats: DayStats, modifier: Modifier = Modifier, dots: Boolean = true) {
    val resources = durationTexts()
    val c = ConsoleTheme.colors
    // Список — в утопленной панели, как все числа и списки статистики (решение пользователя 2026-11-24)
    NumbersPanel(modifier) {
        stats.totals.forEachIndexed { i, total ->
            if (i > 0) RowLine()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.totalsRow),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
            ) {
                if (dots) {
                    Box(
                        Modifier
                            .size(Dimens.legendDot)
                            .background(ActivityPalette.swatch(total.activity.colorKey).chart, CircleShape),
                    )
                }
                ActivityIconView(total.activity, Dimens.iconSmall)
                Text(
                    activityName(total.activity),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.text300,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val time = DurationFormatter.words(resources, total.duration)
                Text(
                    DurationFormatter.mono(time, currentLocale()),
                    Modifier.semantics { contentDescription = time },
                    style = ValueStyle,
                    color = c.text200,
                )
                Text(
                    percentLabel(total),
                    style = PercentStyle,
                    color = c.text500,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(Dimens.percentColumn),
                )
            }
        }
    }
}

/** Тонкая черта между строками списка (border-neutral-800/30 макета). */
@Composable
fun RowLine(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(Dimens.borderThin)
            .background(ConsoleTheme.colors.lineSoft),
    )
}

/** Цифры в таблицах (lp-value): моноширинные, крупнее макета — читаются на телефоне. */
val ValueStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontSize = 14.sp)
private val PercentStyle: TextStyle @Composable get() = AppText.copy(fontFamily = MonoFamily, fontSize = 12.sp)

private const val PERCENT = 100

/** Доля дела в дне: «12%»; меньше процента, но было — «<1%»: «0%» читался как «не было» (решение пользователя 2026-11-24). */
@Composable
fun percentLabel(total: ActivityTotal): String {
    val percent = (total.share * PERCENT).roundToInt()
    return if (percent == 0 && !total.duration.isZero) stringResource(Res.string.stats_percent_below_one) else stringResource(Res.string.stats_percent, percent)
}
