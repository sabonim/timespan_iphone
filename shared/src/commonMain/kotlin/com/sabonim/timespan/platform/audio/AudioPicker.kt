package com.sabonim.timespan.platform.audio

import androidx.compose.runtime.Composable
import okio.Path

/** Выбранный звуковой файл: временная копия системы (её забирает NoiseFiles) и название для экрана. */
class PickedAudio(val path: Path, val name: String)

/**
 * Окно выбора звукового файла. Возвращает «открыть окно»; закрыли без выбора — ничего.
 * false из «открыть» — окно не открылось.
 */
@Composable
expect fun rememberAudioPicker(onPicked: (PickedAudio) -> Unit): () -> Boolean
