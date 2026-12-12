package com.sabonim.timespan.feature.activities

import com.sabonim.timespan.resources.*
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.activityName

/** Подтверждение «Удалить»: без истории — удаление, с историей — архив (сказано заранее). */
@Composable
fun RemoveActivityDialog(request: RemovalRequest, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val name = activityName(request.activity)
    ConsoleDialog(
        title = stringResource(
            if (request.hasHistory) Res.string.activity_remove_archive_title else Res.string.activity_remove_delete_title,
            name,
        ),
        text = if (request.hasHistory) stringResource(Res.string.activity_archive_hint) else null,
        confirm = stringResource(if (request.hasHistory) Res.string.activity_archive else Res.string.action_delete),
        onConfirm = onConfirm,
        dismiss = stringResource(Res.string.action_cancel),
        onDismissRequest = onDismiss,
    )
}
