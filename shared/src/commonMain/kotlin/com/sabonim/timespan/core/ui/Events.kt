package com.sabonim.timespan.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Одноразовые события ViewModel → экран (переход назад, «готово»).
 * ViewModel отдаёт `Channel.receiveAsFlow()`, экран слушает здесь.
 * Колбэки навигации в ViewModel не передаются: после пересоздания экрана
 * они указывали бы на старый NavController.
 */
@Composable
fun <T> ObserveEvents(events: Flow<T>, onEvent: (T) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val handler by rememberUpdatedState(onEvent)
    LaunchedEffect(events, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            withContext(Dispatchers.Main.immediate) { events.collect { handler(it) } }
        }
    }
}

// AppResources Android-версии (ресурсы на языке приложения для ViewModel) не нужен: `getString` из
// Compose-ресурсов берёт язык из настроек iOS, куда его кладёт LocalAppLocale (Language.kt).
