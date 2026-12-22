package com.sabonim.timespan.platform.audio

import androidx.compose.runtime.Composable

/** На компьютере окна выбора файла нет — сборка только для тестов. */
@Composable
actual fun rememberAudioPicker(onPicked: (PickedAudio) -> Unit): () -> Boolean = { false }
