package com.sabonim.timespan.platform.system

import com.sabonim.timespan.data.settings.ThemeMode

/**
 * Тема приложения — и для того, что рисует сам телефон: значки строки состояния (часы,
 * батарея), окно выбора фото, клавиатура. Без этого при светлой теме приложения и тёмной
 * телефона значки строки состояния белые на светлом фоне. «Как в системе» — снять своё.
 */
/** false — окна ещё нет (приложение только запускается): повторить чуть позже. */
expect fun applyWindowTheme(mode: ThemeMode): Boolean

/** Версия приложения для «О приложении»: «0.0.1» и номер сборки. */
expect fun appVersion(): Pair<String, String>

/**
 * Экран для снимка в симуляторе на GitHub: `xcrun simctl launch … -timespanDemo settings`.
 * Только параметр запуска — с экрана телефона приложение так не открыть. null — обычный запуск.
 */
expect fun demoScreen(): String?

/** Не гасить экран, пока приложение на нём (на Android — View.keepScreenOn). Только с главного потока. */
expect fun setKeepScreenOn(on: Boolean)
