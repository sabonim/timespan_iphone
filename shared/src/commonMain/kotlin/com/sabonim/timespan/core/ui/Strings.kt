package com.sabonim.timespan.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.sabonim.timespan.core.time.AppLocale
import com.sabonim.timespan.core.time.Digits
import com.sabonim.timespan.core.time.DurationTexts
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.duration_hours
import com.sabonim.timespan.resources.duration_hours_minutes
import com.sabonim.timespan.resources.duration_less_than_minute
import com.sabonim.timespan.resources.duration_minutes
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/*
 * Слова длительности из ресурсов (`duration_*` на 15 языков) для DurationFormatter ядра.
 * На Android их давал `Resources.getString` в любой момент; в Compose Multiplatform строки берутся
 * либо в композиции (`stringResource`), либо в корутине (`getString`) —
 * kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html (прочитано 12.12.2026).
 * Поэтому шаблон берётся один раз с метками вместо чисел, а числа подставляются потом.
 * Числа — цифрами языка ([Digits]): Android подставлял их через String.format с языком ресурсов.
 */

private const val FIRST = "\u0000A"
private const val SECOND = "\u0000B"

/** Слова длительности из готовых шаблонов (метки [FIRST]/[SECOND] вместо чисел). */
class TemplateDurationTexts(
    private val locale: AppLocale,
    private val hoursTemplate: String,
    private val minutesTemplate: String,
    private val hoursMinutesTemplate: String,
    private val lessThanMinute: String,
) : DurationTexts {
    override fun hours(hours: Long): String = fill(hoursTemplate, hours)
    override fun minutes(minutes: Long): String = fill(minutesTemplate, minutes)
    override fun hoursMinutes(hours: Long, minutes: Long): String = fill(hoursMinutesTemplate, hours, minutes)
    override fun lessThanMinute(): String = lessThanMinute

    private fun fill(template: String, first: Long, second: Long = 0): String =
        template.replace(FIRST, Digits.of(first, locale)).replace(SECOND, Digits.of(second, locale))
}

/** Слова длительности на языке экрана. */
@Composable
fun durationTexts(): DurationTexts {
    val locale = currentLocale()
    val h = stringResource(Res.string.duration_hours, FIRST)
    val m = stringResource(Res.string.duration_minutes, FIRST)
    val hm = stringResource(Res.string.duration_hours_minutes, FIRST, SECOND)
    val less = stringResource(Res.string.duration_less_than_minute)
    return remember(locale, h, m, hm, less) { TemplateDurationTexts(locale, h, m, hm, less) }
}

/** То же вне экрана (уведомления, сообщения): язык — тот, что выбран в приложении сейчас. */
suspend fun loadDurationTexts(locale: AppLocale): DurationTexts = TemplateDurationTexts(
    locale,
    getString(Res.string.duration_hours, FIRST),
    getString(Res.string.duration_minutes, FIRST),
    getString(Res.string.duration_hours_minutes, FIRST, SECOND),
    getString(Res.string.duration_less_than_minute),
)
