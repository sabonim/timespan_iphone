package com.sabonim.timespan.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabonim.timespan.AppContainer

/** Части приложения для экранов (корень приложения кладёт их сюда). */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("LocalAppContainer not provided") }

/**
 * ViewModel экрана с частями из [AppContainer] — замена `hiltViewModel()` Android-версии.
 * `viewModel { … }` с функцией создания — kotlinlang.org/docs/multiplatform/compose-viewmodel.html
 * (прочитано 12.12.2026); [CreationExtras] нужны тем, кому нужен SavedStateHandle (`createSavedStateHandle()`).
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: CreationExtras.(AppContainer) -> VM): VM {
    val container = LocalAppContainer.current
    return viewModel { create(container) }
}
