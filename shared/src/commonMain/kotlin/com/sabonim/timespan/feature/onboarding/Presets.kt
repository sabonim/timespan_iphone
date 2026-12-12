package com.sabonim.timespan.feature.onboarding

import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.StringResource

/**
 * Готовый набор активностей для онбординга. Иконка — из пака ([packKey], у каждого дела
 * своя, без повторов — решение пользователя 2026-11-17). Название берётся на языке
 * интерфейса в момент создания.
 */
data class Preset(
    val key: String,
    val packKey: String,
    val nameRes: StringResource,
    val colorKey: String,
    val isSleep: Boolean = false,
    val needsSupport: Boolean = false,
    /** Отмечена по умолчанию — самые частые. */
    val suggested: Boolean = false,
)

val PRESETS: List<Preset> = listOf(
    Preset("toilet", "handwash", Res.string.preset_toilet, "sky", suggested = true),
    Preset("shower", "shower", Res.string.preset_shower, "cyan"),
    Preset("workout", "dumb", Res.string.preset_workout, "orange", suggested = true),
    Preset("yoga", "yoga", Res.string.preset_yoga, "teal"),
    Preset("run", "run", Res.string.preset_run, "green"),
    Preset("bicycle", "bicycle", Res.string.preset_bicycle, "lime"),
    Preset("swim", "swim", Res.string.preset_swim, "cyan"),
    Preset("cooking", "pot", Res.string.preset_cooking, "amber", suggested = true),
    Preset("eating", "cutlery", Res.string.preset_eating, "lime", suggested = true),
    Preset("coffee", "mug", Res.string.preset_coffee, "brown"),
    Preset("music", "melody", Res.string.preset_music, "violet"),
    Preset("feed", "phone", Res.string.preset_feed, "pink", suggested = true),
    Preset("tv", "tv", Res.string.preset_tv, "indigo"),
    Preset("games", "gamepad", Res.string.preset_games, "violet"),
    Preset("reading", "book", Res.string.preset_reading, "green", needsSupport = true),
    Preset("study", "gradcap", Res.string.preset_study, "blue", needsSupport = true),
    Preset("languages", "language", Res.string.preset_languages, "sky", needsSupport = true),
    Preset("work", "case", Res.string.preset_work, "slate", needsSupport = true, suggested = true),
    Preset("computer", "laptop", Res.string.preset_computer, "blue", needsSupport = true),
    Preset("meeting", "team", Res.string.preset_meeting, "red", needsSupport = true),
    Preset("call", "call", Res.string.preset_call, "teal"),
    Preset("driving", "car", Res.string.preset_driving, "red", suggested = true),
    Preset("transport", "bus", Res.string.preset_transport, "amber"),
    Preset("walk", "walk", Res.string.preset_walk, "green"),
    Preset("shopping", "basket", Res.string.preset_shopping, "orange"),
    Preset("cleaning", "broom", Res.string.preset_cleaning, "cyan"),
    Preset("laundry", "washer", Res.string.preset_laundry, "sky"),
    Preset("kids", "kids", Res.string.preset_kids, "pink"),
    Preset("pet", "dog", Res.string.preset_pet, "brown"),
    Preset("friends", "chat", Res.string.preset_friends, "sky"),
    Preset("hobby", "brush", Res.string.preset_hobby, "violet"),
    Preset("health", "doctor", Res.string.preset_health, "red"),
    Preset("rest", "sofa", Res.string.preset_rest, "lime"),
    Preset("sleep", "moon", Res.string.preset_sleep, "indigo", isSleep = true, suggested = true),
)
