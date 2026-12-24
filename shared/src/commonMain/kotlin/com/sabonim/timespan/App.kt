package com.sabonim.timespan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.ui.LanguageController
import com.sabonim.timespan.core.ui.LocalAppContainer
import com.sabonim.timespan.core.ui.LocalAppLocale
import com.sabonim.timespan.core.ui.LocalClock
import com.sabonim.timespan.core.ui.LocalDarkTheme
import com.sabonim.timespan.core.ui.ObserveEvents
import com.sabonim.timespan.core.ui.components.ConsoleMessage
import com.sabonim.timespan.core.ui.components.LocalIconsDir
import com.sabonim.timespan.core.ui.components.appLayoutDirection
import com.sabonim.timespan.core.ui.theme.TimespanTheme
import com.sabonim.timespan.core.ui.theme.isAppInDarkTheme
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.data.settings.ThemeMode
import com.sabonim.timespan.feature.navigation.TimespanNavHost
import com.sabonim.timespan.feature.pomodoro.PomodoroPrompts
import com.sabonim.timespan.feature.praise.PraisePrompts
import com.sabonim.timespan.platform.system.applyWindowTheme
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_load_failed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.getString

private const val THEME_ATTEMPTS = 50
private val THEME_RETRY = 100.milliseconds

private data class RootState(val themeMode: ThemeMode, val onboardingDone: Boolean)

/**
 * Корень приложения (на Android — MainActivity и TimespanRoot): части приложения, язык, тема,
 * сообщения снизу экрана и переходы между экранами.
 */
@Composable
fun App(container: AppContainer) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(container, lifecycle) {
        val stopListening = container.foreground.start(lifecycle)
        container.start()
        onDispose { stopListening() }
    }
    val language by LanguageController.language.collectAsStateWithLifecycle()
    // Сообщения — вне языка: смена языка пересоздаёт экран, и сообщение, пришедшее в этот миг, пропало бы.
    // Слушаем с самого начала, ещё до загрузки настроек
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    ObserveEvents(container.messages.messages) { message ->
        scope.launch { snackbar.showSnackbar(getString(message.text, *message.args.toTypedArray())) }
    }
    // Язык меняется — весь экран перерисовывается на новом (Language.kt)
    LocalAppLocale.Provider(language.tag.ifEmpty { null }) {
        key(language) {
            CompositionLocalProvider(
                LocalAppContainer provides container,
                LocalClock provides container.clock,
                LocalIconsDir provides container.iconStore.dir,
                LocalLayoutDirection provides appLayoutDirection(),
            ) {
                Root(container, snackbar)
            }
        }
    }
}

@Composable
private fun Root(container: AppContainer, snackbar: SnackbarHostState) {
    val stateFlow = remember(container) {
        combine(container.settings.settings, container.activities.observeHasAny()) { s, hasAny -> RootState(s.themeMode, hasAny) }
            // Не смогли прочитать БД — всё равно показываем приложение; сбой уже на экране
            .catchReporting(container.messages, Res.string.error_load_failed, RootState(ThemeMode.SYSTEM, onboardingDone = true))
    }
    val loaded by stateFlow.collectAsStateWithLifecycle(null)
    val state = loaded ?: return
    // Значки строки состояния и системные окна — в теме приложения, а не телефона
    // При запуске окна может ещё не быть — пробуем снова, пока оно не появится (до 5 секунд)
    LaunchedEffect(state.themeMode) {
        repeat(THEME_ATTEMPTS) {
            if (applyWindowTheme(state.themeMode)) return@LaunchedEffect
            delay(THEME_RETRY)
        }
    }
    val dark = isAppInDarkTheme(state.themeMode)
    CompositionLocalProvider(LocalDarkTheme provides dark) {
        TimespanTheme(darkTheme = dark) {
            // Surface задаёт цвет текста по теме для всех экранов, включая онбординг
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize()) {
                    // Стартовый экран выбирается один раз: дальше переходы делает NavHost
                    val onboardingDone = remember { state.onboardingDone }
                    TimespanNavHost(onboardingDone = onboardingDone)
                    // Окна поверх любого экрана: конец фазы, итоги, похвала
                    PomodoroPrompts()
                    PraisePrompts()
                    SnackbarHost(
                        snackbar,
                        Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding(),
                    ) { data -> ConsoleMessage(data.visuals.message) }
                }
            }
        }
    }
}
