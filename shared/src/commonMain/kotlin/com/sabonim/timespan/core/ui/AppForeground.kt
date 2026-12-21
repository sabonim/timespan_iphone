package com.sabonim.timespan.core.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Видно ли приложение на экране — один источник для всех, кому это важно:
 * «С возвращением!», напоминания (не приходят, пока приложение открыто),
 * ошибки (снизу экрана или уведомлением), строгий режим помодоро.
 *
 * На iPhone слушает жизнь экрана Compose (`LocalLifecycleOwner` корня): уход приложения в фон —
 * ON_STOP, возврат — ON_START (kotlinlang.org/docs/multiplatform/compose-lifecycle.html, таблица iOS,
 * прочитано 12.12.2026). Экран у приложения один, поэтому это и есть «приложение видно».
 */
class AppForeground constructor() {
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    /**
     * Видимость уже известна. Процесс только что поднялся — «не видно» значит
     * «ещё не знаем»: строгий режим не должен пугать предупреждением при запуске.
     */
    private val _known = MutableStateFlow(false)
    val known: StateFlow<Boolean> = _known.asStateFlow()

    /**
     * Приложение само открыло чужой экран (настройки телефона, список звуков) —
     * это не уход из приложения. Сбрасывается, когда приложение снова на экране.
     */
    private val _ownScreen = MutableStateFlow(false)
    val ownScreen: StateFlow<Boolean> = _ownScreen.asStateFlow()

    /**
     * Вызывается из корня приложения (главный поток) с жизнью его экрана. Возвращает, как
     * перестать слушать: экран Compose могут создать заново, и старый не должен влиять на видимость.
     */
    fun start(lifecycle: Lifecycle): () -> Unit {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> setVisible(true)
                Lifecycle.Event.ON_STOP -> setVisible(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        return { lifecycle.removeObserver(observer) }
    }

    /** Перед тем как открыть чужой экран из приложения. */
    fun leavingForOwnScreen() {
        _ownScreen.value = true
    }

    /**
     * Ничего не открылось — мы остались на месте. Без сброса следующий настоящий уход
     * (кнопка «Домой» в строгом помодоро) засчитался бы как «свой экран».
     */
    fun stayedInApp() {
        _ownScreen.value = false
    }

    fun setVisible(visible: Boolean) {
        if (visible) _ownScreen.value = false
        _known.value = true
        _visible.value = visible
    }
}

/** Видимость приложения для композиций (из MainActivity): им нужно пометить «открываю свой экран». */
val LocalAppForeground = staticCompositionLocalOf<AppForeground> { error("LocalAppForeground not provided") }
