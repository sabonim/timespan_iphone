package com.sabonim.timespan.feature.settings

import androidx.compose.runtime.Composable
import com.sabonim.timespan.core.ui.components.CardDivider
import com.sabonim.timespan.core.ui.components.ExpandableSection
import com.sabonim.timespan.core.ui.components.SettingsLinkRow
import com.sabonim.timespan.platform.system.FEEDBACK_ADDRESS
import com.sabonim.timespan.platform.system.FeedbackEmail
import com.sabonim.timespan.platform.system.appVersion
import com.sabonim.timespan.platform.system.deviceInfo
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * «О приложении». Как в Android-версии: «Написать нам» — письмо в почтовой программе
 * телефона с версией приложения, моделью телефона и версией iOS внизу (человек видит его до
 * отправки); почты нет — страница связи на сайте. «О нас» и «Политика конфиденциальности» —
 * страницы сайта. Чего на iPhone пока нет: «Оценить в Google Play», отчётов о сбоях и
 * «Настроек конфиденциальности» рекламы — до App Store (PLAN.md, блок 9); «Лицензий» — блок 8.
 * [onOpenPage] — открыть страницу в браузере; адрес — на языке приложения (ресурс).
 */
@Composable
fun aboutSection(onOpenPage: (url: String) -> Unit, onContact: (FeedbackEmail) -> Unit): ExpandableSection {
    val developerUrl = stringResource(Res.string.about_developer_url)
    val privacyUrl = stringResource(Res.string.about_privacy_policy_url)
    val (model, system) = deviceInfo()
    val email = FeedbackEmail(
        address = FEEDBACK_ADDRESS,
        subject = stringResource(Res.string.feedback_subject, appVersion().first),
        body = stringResource(Res.string.feedback_body, model, system),
        fallbackUrl = stringResource(Res.string.about_contact_url),
    )
    return ExpandableSection(stringResource(Res.string.settings_about)) {
        SettingsLinkRow(stringResource(Res.string.about_contact)) { onContact(email) }
        CardDivider()
        SettingsLinkRow(stringResource(Res.string.about_developer)) { onOpenPage(developerUrl) }
        CardDivider()
        SettingsLinkRow(stringResource(Res.string.about_privacy_policy)) { onOpenPage(privacyUrl) }
    }
}
