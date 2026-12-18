package com.sabonim.timespan.platform.icons

import androidx.compose.runtime.Composable

/** На компьютере окна выбора фото нет — сборка только для тестов. */
@Composable
actual fun rememberPhotoPicker(onPicked: (PickedPhoto) -> Unit): () -> Boolean = { false }
