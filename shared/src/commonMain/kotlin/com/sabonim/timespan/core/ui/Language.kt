package com.sabonim.timespan.core.ui

import androidx.compose.runtime.Composable
import com.sabonim.timespan.core.time.AppLocale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * Язык приложения. На Android его хранил AppCompat; здесь — способ из документации Compose Multiplatform
 * (kotlinlang.org/docs/multiplatform/compose-resource-environment.html, «Locale», прочитано 12.12.2026):
 * [LocalAppLocale.Provider] кладёт выбранный язык в настройки iOS (`AppleLanguages`), ресурсы Compose
 * читают его оттуда, а экраны перерисовываются через CompositionLocal. Документация называет этот способ
 * временным (PLAN.md, раздел 5, риск 6).
 */

/** Язык интерфейса. [tag] пустой — «как в системе». Порядок — порядок в списке выбора. */
enum class AppLanguage(val tag: String) { SYSTEM(""), RU("ru"), EN("en"), DE("de"), ES("es"), IT("it"), FR("fr"), PT("pt"), ID("id"), AR("ar"), JA("ja"), KO("ko"), TH("th"), VI("vi"), HI("hi") }

/** Где запомнен выбор («как в системе» или язык) — свой ключ, а не `AppleLanguages`: тот смешан с языками телефона. */
expect object LanguageStore {
    fun load(): String?
    fun save(tag: String?)
}

/**
 * Язык, на котором говорят ресурсы, — по документации (см. начало файла). [current] — тег языка
 * («ru», «en-US»): выбранный в приложении или первый язык телефона.
 */
expect object LocalAppLocale {
    val current: String
        @Composable get

    @Composable
    fun Provider(value: String?, content: @Composable () -> Unit)
}

object LanguageController {
    private val _language = MutableStateFlow(read())

    /** Выбранный язык; экран перерисовывается, когда он меняется (корень приложения слушает). */
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _changes = MutableStateFlow(0)

    /** Смена языка в приложении — для тех, кто пишет тексты вне экранов (уведомления). */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    fun current(): AppLanguage = _language.value

    fun set(language: AppLanguage) {
        LanguageStore.save(language.tag.ifEmpty { null })
        _language.value = language
        _changes.value += 1
    }

    private fun read(): AppLanguage {
        val tag = LanguageStore.load() ?: return AppLanguage.SYSTEM
        return AppLanguage.entries.firstOrNull { it != AppLanguage.SYSTEM && it.tag == tag } ?: AppLanguage.SYSTEM
    }
}

private val SUPPORTED = AppLanguage.entries.map { it.tag }.filter { it.isNotEmpty() }.toSet()

/**
 * Язык, на котором приложение на самом деле говорит: выбранный или язык телефона, если перевод есть;
 * иначе английский (тексты по умолчанию — английские, как на Android).
 */
fun spokenLocale(tag: String): AppLocale {
    val locale = AppLocale.forLanguageTag(tag)
    return if (locale.language in SUPPORTED) locale else AppLocale.ENGLISH
}

/** Письмо справа налево (на Android — `R.bool.rtl_language` в values-ar). */
val AppLocale.isRtl: Boolean get() = language == "ar"

/**
 * Бывает ли разрядка букв (на Android — `R.bool.letter_spacing`): нет в арабском, хинди, японском,
 * корейском и тайском.
 */
val AppLocale.hasLetterSpacing: Boolean get() = language !in setOf("ar", "hi", "ja", "ko", "th")

/** Язык ресурсов вне экрана (уведомления): на iPhone — первый из `AppleLanguages`, куда кладётся выбор. */
expect fun resourceLanguageTag(): String
