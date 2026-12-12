package com.sabonim.timespan.feature.tracker

import kotlinx.datetime.toLocalDateTime
import com.sabonim.timespan.core.time.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import com.sabonim.timespan.resources.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.sabonim.timespan.core.ui.durationTexts
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.LocalClock
import com.sabonim.timespan.core.ui.components.ClockPicker
import com.sabonim.timespan.core.ui.components.ConsoleTextField
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.components.SegmentedTabs
import com.sabonim.timespan.core.ui.components.TimeDialog
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.components.rememberClockState
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.rememberNow
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.tracking.StartTimeRules
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.LocalTime

private enum class StartMode { TIME, MINUTES }

/**
 * «Выбрать время…» (решение пользователя): либо во сколько началось — те же
 * часы, что у часа подъёма, — либо сколько минут уже. Под вводом — с какого
 * момента дело начнётся на самом деле: не раньше начала текущего (правило
 * TrackingService.switchTo). Набранное переживает поворот и выгрузку процесса.
 */
@Composable
fun StartTimeDialog(
    activity: TrackedActivity,
    currentStart: Instant?,
    onMinutes: (Long) -> Unit,
    onTime: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val zone = LocalClock.current.zone
    val now by rememberNow()
    var mode by rememberSaveable { mutableStateOf(StartMode.TIME) }
    var minutesText by rememberSaveable { mutableStateOf("") }
    val clock = rememberClockState(now.toLocalDateTime(zone).time)

    val minutes = minutesText.toLongOrNull()?.takeIf { it in 1..StartTimeRules.MAX_MINUTES_AGO }
    val requested: Instant? = when (mode) {
        StartMode.TIME -> StartTimeRules.startAt(clock.time, now, zone)
        StartMode.MINUTES -> minutes?.let { now.minus((it).minutes) }
    }
    val effective = requested?.let { StartTimeRules.effectiveStart(it, currentStart) }

    TimeDialog(
        title = stringResource(Res.string.start_dialog_title, activityName(activity)),
        confirmText = stringResource(Res.string.action_start),
        confirmEnabled = effective != null,
        onConfirm = {
            when (mode) {
                StartMode.TIME -> onTime(clock.time)
                StartMode.MINUTES -> onMinutes(checkNotNull(minutes))
            }
        },
        onDismiss = onDismiss,
    ) {
        val tabs: @Composable () -> Unit = {
            SegmentedTabs(
                labels = StartMode.entries.map { option ->
                    stringResource(
                        when (option) {
                            StartMode.TIME -> Res.string.start_mode_time
                            StartMode.MINUTES -> Res.string.start_mode_minutes
                        },
                    )
                },
                selected = mode.ordinal,
                onSelect = { mode = StartMode.entries[it] },
            )
        }
        val preview: @Composable () -> Unit = { Preview(effective, requested, now) }
        when (mode) {
            // Боком вкладки и «Начнётся в…» — слева от часов (решение пользователя 2026-11-18)
            StartMode.TIME -> ClockPicker(clock, above = { tabs() }, below = { preview() })
            StartMode.MINUTES -> {
                tabs()
                Spacer(Modifier.height(Dimens.gapLarge))
                ConsoleTextField(
                    value = minutesText,
                    // Только цифры и не длиннее суток в минутах
                    onValueChange = { text -> minutesText = text.filter(Char::isDigit).take(MAX_DIGITS) },
                    label = stringResource(Res.string.start_minutes_label),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                if (effective != null) Spacer(Modifier.height(Dimens.gap))
                preview()
            }
        }
    }
}

/** С какого момента дело начнётся на самом деле и сколько это назад; ничего не выбрано — пусто. */
@Composable
private fun Preview(effective: Instant?, requested: Instant?, now: Instant) {
    val zone = LocalClock.current.zone
    val locale = currentLocale()
    val resources = durationTexts()
    Column {
        if (effective != null) {
            Text(
                stringResource(
                    Res.string.start_preview,
                    DateFormatter.timeOfDay(effective, zone, locale),
                    DurationFormatter.words(resources, between(effective, now)),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = ConsoleTheme.colors.text300,
                modifier = Modifier.fillMaxWidth(),
            )
            if (effective != requested) {
                Text(
                    stringResource(Res.string.start_preview_clamped),
                    style = MaterialTheme.typography.bodySmall,
                    color = ConsoleTheme.colors.text500,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 1440 минут — четыре цифры. */
private const val MAX_DIGITS = 4
