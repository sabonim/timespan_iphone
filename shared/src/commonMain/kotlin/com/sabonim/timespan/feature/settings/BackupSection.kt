package com.sabonim.timespan.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sabonim.timespan.core.ui.components.CardDivider
import com.sabonim.timespan.core.ui.components.ExpandableSection
import com.sabonim.timespan.core.ui.components.SettingsLinkRow
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * «Данные» (SPEC.md): сохранить всё в файл и восстановить из файла. Раздел стоит на своём
 * месте, но строки выключены: сохранение через «Файлы» iPhone и чтение файла Android-версии —
 * блок 7 (PLAN.md).
 */
@Composable
fun backupSection(): ExpandableSection =
    ExpandableSection(stringResource(Res.string.settings_data)) {
        Text(
            stringResource(Res.string.backup_about),
            style = MaterialTheme.typography.bodyMedium,
            color = ConsoleTheme.colors.text500,
            modifier = Modifier.padding(vertical = Dimens.gap),
        )
        SettingsLinkRow(stringResource(Res.string.backup_save), enabled = false) {}
        CardDivider()
        SettingsLinkRow(stringResource(Res.string.backup_restore), enabled = false) {}
    }
