package com.sabonim.timespan.feature.settings

import androidx.compose.runtime.Composable
import com.sabonim.timespan.core.ui.components.CardDivider
import com.sabonim.timespan.core.ui.components.ExpandableSection
import com.sabonim.timespan.core.ui.components.SettingsLinkRow
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * «О приложении». Из Android-версии оставлены страницы сайта: «Написать нам», «О нас»,
 * «Политика конфиденциальности». Чего на iPhone пока нет:
 * - письма на почту: адреса нет в коде — репозиторий открытый; «Написать нам» открывает
 *   страницу связи на сайте (на Android она — запасной путь, когда нет почты). Вернуть
 *   письмо — по решению пользователя;
 * - «Оценить в Google Play», отчётов о сбоях и «Настроек конфиденциальности» рекламы —
 *   до App Store (PLAN.md, блок 9); «Лицензий» — блок 8.
 * [onOpenPage] — открыть страницу в браузере; адрес — на языке приложения (ресурс).
 */
@Composable
fun aboutSection(onOpenPage: (url: String) -> Unit): ExpandableSection {
    val contactUrl = stringResource(Res.string.about_contact_url)
    val developerUrl = stringResource(Res.string.about_developer_url)
    val privacyUrl = stringResource(Res.string.about_privacy_policy_url)
    return ExpandableSection(stringResource(Res.string.settings_about)) {
        SettingsLinkRow(stringResource(Res.string.about_contact)) { onOpenPage(contactUrl) }
        CardDivider()
        SettingsLinkRow(stringResource(Res.string.about_developer)) { onOpenPage(developerUrl) }
        CardDivider()
        SettingsLinkRow(stringResource(Res.string.about_privacy_policy)) { onOpenPage(privacyUrl) }
    }
}
