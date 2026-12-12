package com.sabonim.timespan.core.ui

import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale

/**
 * Шаблон часа «j» в языке телефона: «a» в нём — 12-часовой формат
 * (`NSDateFormatter.dateFormatFromTemplate(_:options:locale:)`,
 * developer.apple.com/documentation/foundation/dateformatter/dateformat(fromtemplate:options:locale:);
 * `NSLocale.currentLocale` учитывает переключатель «24-часовой формат» в настройках iPhone).
 */
actual fun systemUses24Hour(): Boolean =
    NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale)?.contains('a') != true
