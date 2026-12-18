package com.sabonim.timespan.platform.icons

import androidx.compose.runtime.Composable

/** Выбранное фото: прочитать его можно один раз, не сразу (галерея отдаёт файл не мгновенно). */
class PickedPhoto(val read: suspend () -> ByteArray)

/**
 * Окно выбора фото телефона. Возвращает «открыть окно»; выбрали фото — [onPicked],
 * закрыли без выбора — ничего. false из «открыть» — окно не открылось.
 * На iPhone — PHPickerViewController: разрешение на доступ к фото не нужно
 * (developer.apple.com/documentation/photosui/phpickerviewcontroller, прочитано 18.12.2026).
 */
@Composable
expect fun rememberPhotoPicker(onPicked: (PickedPhoto) -> Unit): () -> Boolean
