package com.sabonim.timespan.data.settings

import com.sabonim.timespan.core.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sabonim.timespan.core.time.DayRules
import com.sabonim.timespan.data.backup.BackupSetting
import com.sabonim.timespan.data.files.isSafeIconName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Вид таймера на главном экране (SPEC.md), порядок — как в выборе по макету пользователя.
 * Хранится имя: порядок менять можно, имена — нет. Убранный вид («BIG», «Крупный»)
 * в старых настройках читается как вид по умолчанию (enumOrDefault), а из бэкапа не
 * восстанавливается — остаётся вид телефона, пользователь видит «восстановлено не всё».
 */
enum class TimerStyle { DOTS, DIGITAL, CLOCK, RING, WORMS, STEPS, DRUMS, FLIP, WORDS }

/**
 * Язык хранит не DataStore, а AppCompat (LanguageController).
 * «Онбординг пройден» — не флаг, а факт: в БД есть активности (ActivityRepository.observeHasAny).
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val timerStyle: TimerStyle = TimerStyle.DOTS,
    val dayFallbackHour: Int = DayRules.DEFAULT_FALLBACK_HOUR,
    /** Интервал «Вы всё ещё…?» в минутах; null — напоминания выключены. */
    val reminderIntervalMin: Int? = DEFAULT_REMINDER_INTERVAL_MIN,
    /** Час подъёма: утреннее приглашение и «не беспокоить до утра». */
    val wakeTime: LocalTime = DEFAULT_WAKE_TIME,
    val morningPromptEnabled: Boolean = true,
    val pomodoro: PomodoroSettings = PomodoroSettings(),
    /** Первый день недели; null — как принято в языке (WeekRules). */
    val weekStart: DayOfWeek? = null,
    /**
     * «Норма сна» (решение пользователя 2026-11-24): с ней сравнивается сон — похвала «Вы выспались!»,
     * «Выспались (…и больше)» и бледные полоски коротких ночей в «Сне». Одна на всё приложение.
     */
    val sleepGoal: Duration = DEFAULT_SLEEP_GOAL,
) {
    companion object {
        const val DEFAULT_REMINDER_INTERVAL_MIN = 15
        val DEFAULT_WAKE_TIME: LocalTime = LocalTime(7, 30)

        /** Норма сна: от получаса до 24 часов с шагом полчаса, по умолчанию 7 (решения пользователя 2026-11-24). */
        val SLEEP_GOAL_MINUTES: IntProgression = 30..1440 step 30
        const val DEFAULT_SLEEP_GOAL_MIN = 420
        val DEFAULT_SLEEP_GOAL: Duration = DEFAULT_SLEEP_GOAL_MIN.minutes

        /** Варианты интервала напоминаний (SPEC.md, «Напоминания и уведомления»). */
        val REMINDER_INTERVALS_MIN = listOf(10, 15, 20, 30, 45, 60, 90)
    }
}

/** Длины помодоро — число в шагах своего диапазона (SPEC.md, «Помодоро»). */
enum class PomodoroLength(val range: IntProgression, val default: Int) {
    FOCUS(5..120 step 5, 25),
    SHORT_BREAK(1..30, 5),
    LONG_BREAK(5..60, 15),

    /** Через сколько циклов (фокус + короткий перерыв) длинный перерыв. */
    LONG_BREAK_EVERY(1..20, 3),
}

/**
 * Переключатели помодоро (SPEC.md, «Помодоро»): у каждого свой ключ и значение
 * по умолчанию. [inheritsFrom] — переключатель прошлой версии, из которого этот
 * выделился: пока свой не выбран, действует выбор прежнего (человек выключал
 * сигналы — после обновления они не зазвучат сами).
 */
enum class PomodoroSwitch(val default: Boolean, val inheritsFrom: PomodoroSwitch? = null) {
    /** Перерыв начинается сам после фокуса. Прежний единый «автостарт следующей фазы». */
    AUTO_START_BREAKS(false),

    /** Уведомление о смене фазы, пока приложение закрыто; открыто — сообщение внизу экрана. */
    NOTIFICATIONS(true),

    /** Следующий помодоро серии начинается сам после короткого перерыва. */
    AUTO_START_FOCUS(false, inheritsFrom = AUTO_START_BREAKS),

    /** Звук телефона при смене фазы. Раньше звук шёл вместе с уведомлением. */
    SOUND(true, inheritsFrom = NOTIFICATIONS),

    VIBRATION(true, inheritsFrom = NOTIFICATIONS),

    /** Экран не гаснет, пока идёт помодоро. */
    KEEP_SCREEN_ON(false),

    /** Строгий режим: фокус без пауз, уход в другое приложение отменяет его через 10 с. */
    STRICT_MODE(false),

    /**
     * «Не беспокоить» телефона на время фокуса — только Android: приложение на iPhone режим включить не
     * может, вместо переключателя подсказка (решение пользователя 22.12.2026). Остаётся ради файла бэкапа.
     */
    DO_NOT_DISTURB(false),

    /** Фоновый шум и в перерывах, не только в фокусе (решение пользователя). */
    NOISE_IN_BREAKS(false),
}

/**
 * Вид циферблата помодоро, порядок — как в макете пользователя; «песочные часы» и
 * «сетка» (кубики) — без цифр. Убранные «DIGITS» (Цифры) и «TIDE» (Прилив) в старых
 * настройках читаются как «дуга» (enumOrDefault); из бэкапа — как у [TimerStyle].
 */
enum class PomodoroFace { ARC, HOURGLASS, GRID, DOTS, DRUMS, FLIP }

/** Фоновый шум во время фокуса (решение пользователя); его генерирует приложение, файлы не нужны. */
enum class PomodoroNoise {
    OFF, WHITE, PINK, BROWN, BLUE, VIOLET, GREY, GREEN, RAIN, WIND,

    /** Свой аудиофайл с телефона, по кругу (решение пользователя); адрес — [PomodoroSettings.noiseFile]. */
    FILE,
}

/** Чей звук: начала фокуса или начала перерыва. */
enum class PomodoroSound { FOCUS, BREAK }

data class PomodoroSettings(
    val lengths: Map<PomodoroLength, Int> = PomodoroLength.entries.associateWith { it.default },
    val switches: Map<PomodoroSwitch, Boolean> = PomodoroSwitch.entries.associateWith { it.default },
    /** Мелодии фаз — ключи PomodoroMelody; нет записи — мелодия по умолчанию. */
    val sounds: Map<PomodoroSound, String> = emptyMap(),
    val face: PomodoroFace = PomodoroFace.ARC,
    val noise: PomodoroNoise = PomodoroNoise.OFF,
    /** Своя картинка на экране помодоро — файл в папке иконок (IconStore); null — помидорка. */
    val picture: String? = null,
    /** Свой аудиофайл для шума — имя копии в папке приложения (NoiseFiles). */
    val noiseFile: String? = null,
    /** Его название — показать в настройках. */
    val noiseFileName: String? = null,
) {
    operator fun get(length: PomodoroLength): Int = lengths[length] ?: length.default

    operator fun get(switch: PomodoroSwitch): Boolean = switches[switch] ?: switch.default
}

class SettingsRepository(
    private val store: DataStore<Preferences>,
) {
    /**
     * Сбой чтения не подменяется настройками по умолчанию: они меняют поведение
     * (выключенные напоминания вдруг пошли бы каждые 15 минут). Сбой получает
     * читающий: экран показывает его и берёт запасное состояние (catchReporting),
     * SystemSync пропускает синхронизацию. Испорченный файл заменяет обработчик в DataModule.
     */
    val settings: Flow<AppSettings> = store.data.map { it.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    /**
     * Свой файл шума на этом телефоне уже выбран: адрес в бэкап не входит и восстановлением не
     * стирается — на том же телефоне шум после восстановления и так играет, просить выбрать не нужно.
     */
    suspend fun hasNoiseFile(): Boolean = store.data.first()[NOISE_FILE] != null

    /**
     * По какой версии правила «граница дня» посчитана история (DayRules.VERSION). Не
     * настройка человека — в бэкап не входит: после восстановления дни и так пересчитываются.
     */
    suspend fun dayRulesVersion(): Int = store.data.first()[DAY_RULES_VERSION] ?: 1

    suspend fun setDayRulesVersion(version: Int) = store.edit { it[DAY_RULES_VERSION] = version }

    /**
     * Файл настроек был испорчен и заменён пустым (createSettingsDataStore)? Отметка снимается:
     * сказать человеку об этом нужно один раз.
     */
    suspend fun takeResetNotice(): Boolean {
        // Обычный запуск — без записи файла
        if (store.data.first()[SETTINGS_RESET] != true) return false
        var reset = false
        store.edit { p ->
            reset = p[SETTINGS_RESET] == true
            p.remove(SETTINGS_RESET)
        }
        return reset
    }

    suspend fun setThemeMode(mode: ThemeMode) = store.edit { it[THEME_MODE] = mode.name }

    suspend fun setTimerStyle(style: TimerStyle) = store.edit { it[TIMER_STYLE] = style.name }

    suspend fun setDayFallbackHour(hour: Int) {
        require(hour in FALLBACK_HOUR_RANGE) { "fallback hour out of range: $hour" }
        store.edit { it[DAY_FALLBACK_HOUR] = hour }
    }

    /** null — выключить напоминания. */
    suspend fun setReminderInterval(minutes: Int?) {
        require(minutes == null || minutes in AppSettings.REMINDER_INTERVALS_MIN) { "unsupported interval: $minutes" }
        store.edit { it[REMINDER_INTERVAL_MIN] = minutes ?: REMINDERS_OFF }
    }

    suspend fun setWakeTime(time: LocalTime) = store.edit { it[WAKE_MINUTE_OF_DAY] = time.hour * 60 + time.minute }

    suspend fun setMorningPromptEnabled(enabled: Boolean) = store.edit { it[MORNING_PROMPT] = enabled }

    suspend fun setWeekStart(day: DayOfWeek) = store.edit { it[WEEK_START] = day.name }

    suspend fun setSleepGoal(minutes: Int) {
        require(minutes in AppSettings.SLEEP_GOAL_MINUTES) { "sleep goal out of range: $minutes" }
        store.edit { it[SLEEP_GOAL_MIN] = minutes }
    }

    /**
     * Норма сна на [steps] шагов по полчаса, в пределах от получаса до 24 часов. Прочитать и записать — в одной
     * правке: два быстрых нажатия «+» иначе оба прочли бы прежнее значение, и один шаг пропал бы.
     */
    suspend fun stepSleepGoal(steps: Int) = store.edit { p ->
        val range = AppSettings.SLEEP_GOAL_MINUTES
        val current = p[SLEEP_GOAL_MIN]?.takeIf { it in range } ?: AppSettings.DEFAULT_SLEEP_GOAL_MIN
        p[SLEEP_GOAL_MIN] = (current + steps * range.step).coerceIn(range.first, range.last)
    }

    suspend fun setPomodoroLength(length: PomodoroLength, value: Int) {
        require(value in length.range) { "pomodoro ${length.name} out of range: $value" }
        store.edit { it[length.key] = value }
    }

    suspend fun setPomodoroSwitch(switch: PomodoroSwitch, enabled: Boolean) = store.edit { prefs ->
        // Выделившиеся переключатели получают своё значение один раз — до того, как прежний
        // изменится; иначе они и дальше брали бы его у прежнего
        PomodoroSwitch.entries.filter { it.inheritsFrom == switch && prefs[it.key] == null }.forEach { child ->
            prefs[child.key] = prefs[switch.key] ?: child.default
        }
        prefs[switch.key] = enabled
    }

    suspend fun setPomodoroNoise(noise: PomodoroNoise) = store.edit { it[POMODORO_NOISE] = noise.name }

    /**
     * Свой файл шума — и сразу выбрать его. Адрес действует только на этом телефоне,
     * поэтому в бэкап не входит. Возвращает прежний адрес: его доступ отпускают.
     */
    suspend fun setNoiseFile(uri: String, name: String): String? {
        var previous: String? = null
        store.edit {
            previous = it[NOISE_FILE]
            it[NOISE_FILE] = uri
            it[NOISE_FILE_NAME] = name
            it[POMODORO_NOISE] = PomodoroNoise.FILE.name
        }
        return previous
    }

    suspend fun setPomodoroFace(face: PomodoroFace) = store.edit { it[POMODORO_FACE] = face.name }

    /**
     * [fileName] = null — снова помидорка. Возвращает прежнюю — прочитанную в той же
     * записи, а не раньше: её файл отпускает IconUsage.
     */
    suspend fun setPomodoroPicture(fileName: String?): String? {
        var previous: String? = null
        store.edit {
            previous = it[POMODORO_PICTURE]
            if (fileName == null) it.remove(POMODORO_PICTURE) else it[POMODORO_PICTURE] = fileName
        }
        return previous
    }

    /** [uri] = null — звук уведомлений по умолчанию. */
    suspend fun setPomodoroSound(sound: PomodoroSound, uri: String?) = store.edit {
        if (uri == null) it.remove(sound.key) else it[sound.key] = uri
    }

    private fun Preferences.toSettings() = AppSettings(
        themeMode = enumOrDefault(THEME_MODE, ThemeMode.SYSTEM),
        timerStyle = enumOrDefault(TIMER_STYLE, TimerStyle.DOTS),
        dayFallbackHour = (this[DAY_FALLBACK_HOUR] ?: DayRules.DEFAULT_FALLBACK_HOUR).let { hour ->
            if (hour in FALLBACK_HOUR_RANGE) {
                hour
            } else {
                Log.w(TAG, "stored day_fallback_hour out of range, using default")
                DayRules.DEFAULT_FALLBACK_HOUR
            }
        },
        reminderIntervalMin = when (val stored = this[REMINDER_INTERVAL_MIN]) {
            null -> AppSettings.DEFAULT_REMINDER_INTERVAL_MIN
            REMINDERS_OFF -> null
            in AppSettings.REMINDER_INTERVALS_MIN -> stored
            else -> AppSettings.DEFAULT_REMINDER_INTERVAL_MIN.also {
                Log.w(TAG, "stored reminder interval unsupported, using default")
            }
        },
        wakeTime = when (val minute = this[WAKE_MINUTE_OF_DAY]) {
            null -> AppSettings.DEFAULT_WAKE_TIME
            in 0 until MINUTES_PER_DAY -> LocalTime(minute / 60, minute % 60)
            else -> AppSettings.DEFAULT_WAKE_TIME.also { Log.w(TAG, "stored wake time out of range, using default") }
        },
        morningPromptEnabled = this[MORNING_PROMPT] ?: true,
        weekStart = this[WEEK_START]?.let { stored ->
            DayOfWeek.entries.firstOrNull { it.name == stored } ?: null.also { Log.w(TAG, "unknown week start, using locale") }
        },
        // Не из шагов (бэкап правили руками, файл из будущей версии) — норма по умолчанию
        sleepGoal = when (val stored = this[SLEEP_GOAL_MIN]) {
            null -> AppSettings.DEFAULT_SLEEP_GOAL_MIN
            in AppSettings.SLEEP_GOAL_MINUTES -> stored
            else -> AppSettings.DEFAULT_SLEEP_GOAL_MIN.also { Log.w(TAG, "stored sleep goal out of range, using default") }
        }.minutes,
        pomodoro = PomodoroSettings(
            lengths = PomodoroLength.entries.associateWith { length ->
                when (val stored = this[length.key]) {
                    null -> length.default
                    in length.range -> stored
                    else -> length.default.also { Log.w(TAG, "stored ${length.key.name} out of range, using default") }
                }
            },
            switches = PomodoroSwitch.entries.associateWith { switch ->
                this[switch.key] ?: switch.inheritsFrom?.let { this[it.key] } ?: switch.default
            },
            sounds = PomodoroSound.entries.mapNotNull { sound -> this[sound.key]?.let { sound to it } }.toMap(),
            face = enumOrDefault(POMODORO_FACE, PomodoroFace.ARC),
            // «Свой файл» без файла (восстановили бэкап на другом телефоне) — тишина, а не ошибка
            noise = enumOrDefault(POMODORO_NOISE, PomodoroNoise.OFF).takeUnless { it == PomodoroNoise.FILE && this[NOISE_FILE] == null }
                ?: PomodoroNoise.OFF,
            noiseFile = this[NOISE_FILE],
            noiseFileName = this[NOISE_FILE_NAME],
            picture = this[POMODORO_PICTURE]?.let { stored ->
                stored.takeIf(::isSafeIconName) ?: null.also { Log.w(TAG, "unsafe pomodoro picture name, using the tomato") }
            },
        ),
    )

    /**
     * Настройки для бэкапа (SPEC.md, «Данные»): только записанные — несохранённое
     * значит «по умолчанию» и так и восстановится. Состояние уведомлений
     * (NotificationStateRepository) — не настройки, в бэкап не входит.
     */
    suspend fun exportBackup(): List<BackupSetting> {
        val p = store.data.first()
        return booleanKeys().mapNotNull { key -> p[key]?.let { BackupSetting(key.name, BackupSetting.BOOLEAN, it.toString()) } } +
            intKeys().mapNotNull { key -> p[key]?.let { BackupSetting(key.name, BackupSetting.INT, it.toString()) } } +
            stringKeys().mapNotNull { key -> p[key]?.let { BackupSetting(key.name, BackupSetting.STRING, it) } }
    }

    /**
     * Заменить все настройки настройками из бэкапа. Незнакомый ключ (файл из
     * более новой версии) или не тот тип — пропускается: такая настройка
     * останется по умолчанию, остальные восстановятся. Возвращает, сколько
     * пропущено, — человек узнает, что восстановилось не всё.
     */
    suspend fun restoreBackup(settings: List<BackupSetting>): Int {
        var skipped = 0
        store.edit { p ->
            skipped = 0
            (booleanKeys() + intKeys() + stringKeys()).forEach { p.remove(it) }
            settings.forEach { setting ->
                val restored = when (setting.type) {
                    BackupSetting.BOOLEAN -> booleanKeys().firstOrNull { it.name == setting.key }
                        ?.let { key -> setting.value.toBooleanStrictOrNull()?.let { p[key] = it } }
                    BackupSetting.INT -> intKeys().firstOrNull { it.name == setting.key }
                        ?.let { key -> setting.value.toIntOrNull()?.takeIf { intChoices[key]?.contains(it) ?: true }?.let { p[key] = it } }
                    BackupSetting.STRING -> stringKeys().firstOrNull { it.name == setting.key }
                        ?.takeIf { key -> choices[key]?.contains(setting.value) ?: true }
                        ?.let { key -> p[key] = setting.value }
                    else -> null
                }
                if (restored == null) {
                    skipped++
                    // Имя ключа не личное: можно в лог
                    Log.w(TAG, "backup setting ${setting.key} skipped")
                }
            }
        }
        return skipped
    }

    /**
     * Настройки-выборы и их допустимые значения. Значение, которого больше нет (вид
     * часов убран в новой версии) или ещё нет (файл из будущей версии), из бэкапа
     * не берётся и считается пропущенным — человек узнает, что восстановилось не всё,
     * а не увидит молча вид по умолчанию.
     */
    private val choices: Map<Preferences.Key<String>, Set<String>> = mapOf(
        THEME_MODE to ThemeMode.entries.names(),
        TIMER_STYLE to TimerStyle.entries.names(),
        WEEK_START to DayOfWeek.entries.names(),
        POMODORO_FACE to PomodoroFace.entries.names(),
        POMODORO_NOISE to PomodoroNoise.entries.names(),
    )

    /** Числа с допустимыми значениями: другое из бэкапа не берётся и считается пропущенным, как у [choices]. */
    private val intChoices: Map<Preferences.Key<Int>, IntProgression> = mapOf(SLEEP_GOAL_MIN to AppSettings.SLEEP_GOAL_MINUTES)

    private fun List<Enum<*>>.names(): Set<String> = mapTo(mutableSetOf()) { it.name }

    private fun booleanKeys(): List<Preferences.Key<Boolean>> = listOf(MORNING_PROMPT) + PomodoroSwitch.entries.map { it.key }

    private fun intKeys(): List<Preferences.Key<Int>> =
        listOf(DAY_FALLBACK_HOUR, REMINDER_INTERVAL_MIN, WAKE_MINUTE_OF_DAY, SLEEP_GOAL_MIN) + PomodoroLength.entries.map { it.key }

    private fun stringKeys(): List<Preferences.Key<String>> =
        listOf(THEME_MODE, TIMER_STYLE, WEEK_START, POMODORO_FACE, POMODORO_NOISE, POMODORO_PICTURE) + PomodoroSound.entries.map { it.key }

    private val PomodoroSwitch.key: Preferences.Key<Boolean>
        get() = booleanPreferencesKey(
            when (this) {
                // Имя с прошлой версии: тогда это был единственный автостарт
                PomodoroSwitch.AUTO_START_BREAKS -> "pomodoro_auto_start"
                PomodoroSwitch.AUTO_START_FOCUS -> "pomodoro_auto_start_focus"
                PomodoroSwitch.SOUND -> "pomodoro_sound"
                PomodoroSwitch.VIBRATION -> "pomodoro_vibration"
                PomodoroSwitch.NOTIFICATIONS -> "pomodoro_notifications"
                PomodoroSwitch.KEEP_SCREEN_ON -> "pomodoro_keep_screen_on"
                PomodoroSwitch.STRICT_MODE -> "pomodoro_strict_mode"
                PomodoroSwitch.DO_NOT_DISTURB -> "pomodoro_do_not_disturb"
                PomodoroSwitch.NOISE_IN_BREAKS -> "pomodoro_noise_in_breaks"
            },
        )

    private val PomodoroSound.key: Preferences.Key<String>
        get() = when (this) {
            PomodoroSound.FOCUS -> FOCUS_SOUND
            PomodoroSound.BREAK -> BREAK_SOUND
        }

    private val PomodoroLength.key: Preferences.Key<Int>
        get() = intPreferencesKey(
            when (this) {
                PomodoroLength.FOCUS -> "pomodoro_focus_min"
                PomodoroLength.SHORT_BREAK -> "pomodoro_short_break_min"
                PomodoroLength.LONG_BREAK -> "pomodoro_long_break_min"
                PomodoroLength.LONG_BREAK_EVERY -> "pomodoro_long_break_every"
            },
        )

    private inline fun <reified E : Enum<E>> Preferences.enumOrDefault(key: Preferences.Key<String>, default: E): E {
        val stored = this[key] ?: return default
        return enumValues<E>().firstOrNull { it.name == stored } ?: default.also {
            // Имя ключа не личное: можно в лог
            Log.w(TAG, "unknown value for ${key.name}, using default")
        }
    }

    companion object {
        private const val TAG = "Timespan"
        val FALLBACK_HOUR_RANGE = 0..12
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val TIMER_STYLE = stringPreferencesKey("timer_style")
        private val DAY_FALLBACK_HOUR = intPreferencesKey("day_fallback_hour")
        private val REMINDER_INTERVAL_MIN = intPreferencesKey("reminder_interval_min")
        private val WAKE_MINUTE_OF_DAY = intPreferencesKey("wake_minute_of_day")
        private val MORNING_PROMPT = booleanPreferencesKey("morning_prompt")
        private val WEEK_START = stringPreferencesKey("week_start")
        private val SLEEP_GOAL_MIN = intPreferencesKey("sleep_goal_min")
        private val POMODORO_FACE = stringPreferencesKey("pomodoro_face")
        private val POMODORO_NOISE = stringPreferencesKey("pomodoro_noise")
        private val POMODORO_PICTURE = stringPreferencesKey("pomodoro_picture")
        private val DAY_RULES_VERSION = intPreferencesKey("day_rules_version")
        private val NOISE_FILE = stringPreferencesKey("pomodoro_noise_file")
        private val NOISE_FILE_NAME = stringPreferencesKey("pomodoro_noise_file_name")
        private val FOCUS_SOUND = stringPreferencesKey("pomodoro_focus_sound")
        private val BREAK_SOUND = stringPreferencesKey("pomodoro_break_sound")

        /**
         * Свои мелодии помодоро в настройках из бэкапа: адреса звуков того телефона, где сохраняли, —
         * на другом там может быть другая мелодия, человеку скажут выбрать заново.
         */
        fun hasPomodoroSoundsIn(settings: List<BackupSetting>): Boolean =
            settings.any { it.key == FOCUS_SOUND.name || it.key == BREAK_SOUND.name }

        /** В бэкапе выбран «Свой файл» шума: сам адрес файла в бэкап не входит (setNoiseFile). */
        fun hasNoiseFileIn(settings: List<BackupSetting>): Boolean =
            settings.any { it.key == POMODORO_NOISE.name && it.value == PomodoroNoise.FILE.name }

        /** Картинка помодоро в настройках из бэкапа: её файл тоже нужно оставить. */
        fun pomodoroPictureIn(settings: List<BackupSetting>): String? = settings.firstOrNull(::isPomodoroPicture)?.value

        fun isPomodoroPicture(setting: BackupSetting): Boolean = setting.key == POMODORO_PICTURE.name

        /** «Выключены» хранится явным значением: отсутствие ключа — это «по умолчанию». */
        private const val REMINDERS_OFF = 0
        private const val MINUTES_PER_DAY = 24 * 60
    }
}
