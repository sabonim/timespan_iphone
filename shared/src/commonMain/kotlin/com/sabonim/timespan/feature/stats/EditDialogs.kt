package com.sabonim.timespan.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.core.time.DateFormatter
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.ActivityPill
import com.sabonim.timespan.core.ui.components.ClockPicker
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.ConsoleDialogText
import com.sabonim.timespan.core.ui.components.InsetPanel
import com.sabonim.timespan.core.ui.components.RowLine
import com.sabonim.timespan.core.ui.components.TimeDialog
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.components.rememberClockState
import com.sabonim.timespan.core.ui.currentLocale
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlin.time.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

/**
 * Окна правки ленты дня — по шагу из StatsViewModel.
 * [choices] и [lookup] = null — ещё читаются (после выгрузки процесса шаг
 * восстановлен раньше данных): окно ждёт, а не закрывается.
 */
@Composable
internal fun EditDialogs(
    step: EditStep,
    dayLoaded: Boolean,
    entries: List<SessionEntry>,
    choices: List<TrackedActivity>?,
    lookup: List<TrackedActivity>?,
    onActivityChosen: (Long) -> Unit,
    onTimePicked: (LocalTime) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onMissing: () -> Unit,
) {
    if (!dayLoaded || choices == null || lookup == null) return
    when (step) {
        is EditStep.ChooseActivity -> ActivityChoiceDialog(choices, onActivityChosen, onDismiss)
        is EditStep.PickTime -> {
            // Вставка — про выбранное дело (может быть и архивным), правка границы — про само дело
            val subject = if (step.activityId != null) {
                lookup.firstOrNull { it.id == step.activityId }
            } else {
                entries.firstOrNull { it.session.id == step.sessionId }?.activity
            }
            if (subject == null) {
                // Данные загружены, а дела нет — его изменили с другого экрана
                LaunchedEffect(step) { onMissing() }
                return
            }
            val name = activityName(subject)
            val title = when (step.target) {
                TimeTarget.START -> stringResource(Res.string.edit_start_title, name)
                TimeTarget.END -> stringResource(Res.string.edit_end_title, name)
                TimeTarget.INSERT_FROM -> stringResource(Res.string.edit_insert_from_title, name)
                TimeTarget.INSERT_TO -> stringResource(Res.string.edit_insert_to_title, name)
            }
            // Вставка — только внутри дела (решение пользователя): границы видны заранее
            val host = entries.firstOrNull { it.session.id == step.sessionId }?.session
            val subtitle = if (host != null && (step.target == TimeTarget.INSERT_FROM || step.target == TimeTarget.INSERT_TO)) {
                val zone = zoneOf(step.zoneId)
                val locale = currentLocale()
                stringResource(
                    Res.string.edit_insert_bounds,
                    DateFormatter.timeOfDay(host.start, zone, locale),
                    host.end?.let { DateFormatter.timeOfDay(it, zone, locale) } ?: stringResource(Res.string.stats_now),
                )
            } else {
                null
            }
            PickTimeDialog(step, title, subtitle, onTimePicked, onDismiss)
        }
        is EditStep.Confirm -> ConfirmDialog(step, lookup, onConfirm, onDismiss)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityChoiceDialog(activities: List<TrackedActivity>, onChosen: (Long) -> Unit, onDismiss: () -> Unit) {
    // Дел может быть много, боком высоты мало — середину окна прокручивает само окно
    ConsoleDialog(
        title = stringResource(Res.string.edit_choose_activity),
        confirm = null,
        onConfirm = {},
        dismiss = stringResource(Res.string.action_cancel),
        onDismissRequest = onDismiss,
    ) {
        // Таблетки дел — как на главном экране
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
            verticalArrangement = Arrangement.spacedBy(Dimens.gap),
        ) {
            activities.forEach { activity ->
                ActivityPill(activity, selected = false, onClick = { onChosen(activity.id) })
            }
        }
    }
}

@Composable
private fun PickTimeDialog(step: EditStep.PickTime, title: String, subtitle: String?, onPicked: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val zone = zoneOf(step.zoneId)
    // Новый шаг — новые часы: у «с» и «до» вставки разное начальное время
    val clock = key(step) {
        rememberClockState(Instant.fromEpochMilliseconds(step.initialMs).toTime(zone))
    }
    TimeDialog(
        title = title,
        confirmText = stringResource(Res.string.action_ok),
        onConfirm = { onPicked(clock.time) },
        onDismiss = onDismiss,
    ) {
        // Пояснение — у часов: боком оно встаёт слева от них, а не над ними
        ClockPicker(clock, above = subtitle?.let { text -> { ConsoleDialogText(text, Modifier.fillMaxWidth()) } })
    }
}

@Composable
private fun ConfirmDialog(step: EditStep.Confirm, activities: List<TrackedActivity>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val locale = currentLocale()
    ConsoleDialog(
        title = stringResource(Res.string.edit_confirm_title),
        text = stringResource(Res.string.edit_confirm_text),
        confirm = stringResource(Res.string.edit_confirm_yes),
        onConfirm = onConfirm,
        dismiss = stringResource(Res.string.action_cancel),
        onDismissRequest = onDismiss,
    ) {
        // Что пропадёт — в утопленной панели, строками через черту (как лента дня)
        InsetPanel(Modifier.fillMaxWidth(), screws = false) {
            Column(Modifier.padding(horizontal = Dimens.cardPad, vertical = Dimens.gap)) {
                step.removed.forEachIndexed { i, row ->
                    if (i > 0) RowLine()
                    val activity = activities.firstOrNull { it.id == row.activityId }
                    val zone = zoneOf(row.zoneId)
                    Row(Modifier.padding(vertical = Dimens.gap), verticalAlignment = Alignment.CenterVertically) {
                        if (activity != null) {
                            ActivityIconView(activity, Dimens.iconSmall)
                            Spacer(Modifier.width(Dimens.gap))
                        }
                        Text(
                            stringResource(
                                Res.string.edit_removed_row,
                                activity?.let { activityName(it) }.orEmpty(),
                                DateFormatter.timeOfDay(Instant.fromEpochMilliseconds(row.startMs), zone, locale),
                                DateFormatter.timeOfDay(Instant.fromEpochMilliseconds(row.endMs), zone, locale),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ConsoleTheme.colors.text300,
                        )
                    }
                }
            }
        }
    }
}
