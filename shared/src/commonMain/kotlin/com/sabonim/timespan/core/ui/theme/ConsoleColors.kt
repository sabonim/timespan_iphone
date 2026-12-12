package com.sabonim.timespan.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Цвета «пульта» из макета пользователя (C:\drupalanya\Site_design_OrangeGray-dark,
 * app_real.html и app_real_light.html): утопленные панели, лампочки, часы.
 * Material-схема этих оттенков не знает, поэтому они здесь, рядом с ней; берутся
 * через [ConsoleTheme.colors]. Имена — как переменные CSS макета, чтобы сверять.
 */
data class ConsoleColors(
    // Янтарь
    val amber200: Color,
    val amber400: Color,
    val amber500: Color,
    val amber600: Color,
    val amber700: Color,
    val amber900: Color,
    val amberGlow: Color,
    val amberText: Color,
    val amber300: Color,

    /** Янтарная плашка в шапке страницы (amber-tint). */
    val amberTint: Color,

    // Текст: 100 — крупные цифры и заголовки … 600 — самые тихие подписи,
    // 700 — ручки перетаскивания, 900 — текст на янтарной кнопке
    val text100: Color,
    val text200: Color,
    val text300: Color,
    val text400: Color,
    val text500: Color,
    val text600: Color,
    val text700: Color,
    val text900: Color,

    // Линии: обычная, разделитель в карточке, разделитель под заголовком
    val line: Color,
    val lineSoft: Color,
    val lineMid: Color,

    /** «Хорошо» (зелёная галочка). */
    val ok: Color,

    // Пометки сравнения с прошлым периодом (решение пользователя 2026-11-24, вариант А): обводка
    // и бледный фон — цвет полосок дел (зелёный, красный, «небесный» ActivityPalette), текст и
    // стрелка — тот же цвет; в светлой теме текст темнее — контраст 4,5:1
    val changeUp: Color,
    val changeUpText: Color,
    val changeDown: Color,
    val changeDownText: Color,
    val changeNew: Color,
    val changeNewText: Color,
    // «=» — жёлтая, тоже в рамке (решение пользователя 2026-11-25; цвет полосок дел «янтарь»)
    val changeSame: Color,
    val changeSameText: Color,

    // Выпуклое: карточка и клавиша (сверху вниз); вдавленное: кнопка и вкладка в ряду
    val cardTop: Color,
    val cardBottom: Color,
    val knobTop: Color,
    val knobBottom: Color,
    val pressed: Color,
    val segPressed: Color,

    /** Серое кольцо прогресса. */
    val ringTrack: Color,

    /** Пустой кружок календаря — чуть отличается от погасшей лампочки. */
    val calDotOff: Color,

    /** С чем смешивается цвет занятия в заливках кружков и полос. */
    val tintBase: Color,

    // Утопленная панель: рамка (сверху вниз), дно, винты; тени внутрь — сильная и мягкая
    val frameTop: Color,
    val frameBottom: Color,
    val well: Color,
    val slot: Color,
    val edgeLite: Color,
    val shadeDeep: Color,
    val shadeSoft: Color,
    val screwLine: Color,

    // Лампочки: погасшая, горящая ровная; объёмная горящая — переходы от блика к тени
    val ledOff: Color,
    /** Светлая кромка под погасшей лампочкой (как `0 1px 0` у лампочек сайта). */
    val ledRim: Color,
    val ledOn: Color,
    val ledLit: List<Pair<Float, Color>>,

    // Корпус круглых часов: светлый (червячки) и тёмный (ступеньки)
    val bezel1: Color,
    val bezel2: Color,
    val bezel3: Color,
    val bezelDark1: Color,
    val bezelDark2: Color,
    val bezelShadow: Color,

    // Часы со стрелкой: циферблат, его обод, риски, стрелки (секундная — янтарная)
    val dial: Color,
    val dialRim: Color,
    val dialTick: Color,
    val dialTickBig: Color,
    val handHour: Color,
    val handMinute: Color,

    // Кольцо (pomo-* макета): риски шкалы, пунктирный круг, секунды в середине
    val ringTick: Color,
    val ringDash: Color,
    val ringSeconds: Color,

    /** Тень кольца дня в статистике (sh-donut). */
    val donutShade: Color,

    /** Кусок кольца дня — переливом: начало светлее цвета дела на эту долю (к белому)… */
    val donutLight: Float,

    /** …конец темнее на эту долю (к чёрному). */
    val donutDeep: Float,


    /** Цифры на закрашенном цветом дела (день в календаре) — белые в обеих темах (макет). */
    val onFill: Color,

    // Червячки
    val wormFace: Color,
    val wormRim: Color,
    val wormRimEdge: Color,
    val wormHub1: Color,
    val wormHub2: Color,
    val wormHour: Color,
    val wormMinute: Color,

    // Ступеньки: от тени ступеньки к свету; блик
    val steps: List<Color>,
    val stepGloss: Color,
    val stepShadow: Color,


    // Перекидные листочки
    val flipTop1: Color,
    val flipTop2: Color,
    val flipBottom1: Color,
    val flipBottom2: Color,
    val flipNumber1: Color,
    val flipNumber2: Color,
    val flipSheet: Color,

    /** Тени краёв стопки (ближний, дальний) и тень под нижней половиной листа — без них стопка сливается с листом. */
    val flipSheetShadow1: Color,
    val flipSheetShadow2: Color,
    val flipDrop: Color,
    val flipHighlight: Color,
    val flipHinge: Color,
    val flipHingeLite: Color,
    val flipFallShade: Color,

    /** Падающий лист темнеет (в макете — яркость 0,82). */
    val flipDim: Color,

    /** Тени выпуклого и вдавленного — [ConsoleDepth]. */
    val depth: ConsoleDepth,
)

private val Amber200 = Color(0xFFFDE68A)
private val Amber300 = Color(0xFFFCD34D)
private val Amber400 = Color(0xFFFBBF24)
private val Amber500 = Color(0xFFF59E0B)
private val Amber600 = Color(0xFFD97706)
private val Amber700 = Color(0xFFB45309)
private val Amber900 = Color(0xFF78350F)

// Те же, что полоски дел «green», «red», «sky» (ActivityPalette.chart)
private val ChangeGreen = Color(0xFF4CAF68)
private val ChangeRed = Color(0xFFE5534B)
private val ChangeBlue = Color(0xFF4A9FE8)
private val ChangeYellow = Color(0xFFE8B931)

val DarkConsoleColors = ConsoleColors(
    amber200 = Amber200,
    amber400 = Amber400,
    amber500 = Amber500,
    amber600 = Amber600,
    amber700 = Amber700,
    amber900 = Amber900,
    amberGlow = Amber300.copy(alpha = 0.45f),
    amberText = Amber400,
    amber300 = Amber300,
    amberTint = Amber300.copy(alpha = 0.06f),
    text100 = Color(0xFFF5F5F4),
    text200 = Color(0xFFE7E5E4),
    text300 = Color(0xFFD6D3D1),
    text400 = Color(0xFFB8B2AB),
    text500 = Color(0xFF9A938B),
    // Темнее макета (#7D766F): контраст текста не ниже 4,5:1 (WCAG AA) — вариант C, решение пользователя
    text600 = Color(0xFF918B85),
    text700 = Color(0xFF5C564F),
    text900 = Color(0xFF1C1917),
    line = Color(0xFF2E2821),
    lineSoft = Color.White.copy(alpha = 0.06f),
    lineMid = Color.White.copy(alpha = 0.1f),
    ok = Color(0xFF34D399),
    changeUp = ChangeGreen,
    changeUpText = ChangeGreen,
    changeDown = ChangeRed,
    changeDownText = ChangeRed,
    changeNew = ChangeBlue,
    changeNewText = ChangeBlue,
    changeSame = ChangeYellow,
    changeSameText = ChangeYellow,
    cardTop = Color(0xFF2A251F),
    cardBottom = Color(0xFF211D18),
    knobTop = Color(0xFF302A23),
    knobBottom = Color(0xFF221E19),
    pressed = Color(0xFF161310),
    segPressed = Color(0xFF100D0A),
    ringTrack = Color(0xFF2E2821),
    calDotOff = Color(0xFF36302A),
    tintBase = Color(0xFF1C1814),
    frameTop = Color(0xFF050403),
    frameBottom = Color(0xFF3A3229),
    well = Color(0xFF17130F),
    slot = Color(0xFF100D0A),
    edgeLite = Color.White.copy(alpha = 0.06f),
    shadeDeep = Color.Black.copy(alpha = 0.7f),
    shadeSoft = Color.Black.copy(alpha = 0.6f),
    screwLine = Color.Black.copy(alpha = 0.85f),
    ledOff = Color(0xFF3A332B),
    // Тёплая, светлее погасшей лампочки — иначе читается тенью (вариант Г,
    // решение пользователя 2026-11-28, design/review/dots/dark-variants.html)
    ledRim = Color(0xFF6B6359),
    ledOn = Amber400,
    ledLit = listOf(0f to Amber200, 0.18f to Amber400, 0.4f to Amber500, 0.78f to Amber700, 1f to Amber900),
    bezel1 = Color(0xFF3A332B),
    bezel2 = Color(0xFF2A251F),
    bezel3 = Color(0xFF120F0C),
    // Ободок ступенек светлее макета (решение пользователя)
    bezelDark1 = Color(0xFF7D7368),
    bezelDark2 = Color(0xFF2C2620),
    bezelShadow = Color.Black.copy(alpha = 0.9f),
    dial = Color(0xFF1A1612),
    dialRim = Color(0xFF2E2821),
    dialTick = Color(0xFF4A433B),
    dialTickBig = Color(0xFF8A8279),
    handHour = Color(0xFFD6D3D1),
    handMinute = Color(0xFF9A938B),
    ringTick = Color.White.copy(alpha = 0.07f),
    ringDash = Color.White.copy(alpha = 0.16f),
    ringSeconds = Amber400,
    donutShade = Color.Black.copy(alpha = 0.6f),
    // Без светлого начала, к концу на 30 % темнее (вариант «Г», решение пользователя
    // 2026-11-18: в тёмной теме прежнее кольцо — «слишком ярко»)
    donutLight = 0f,
    donutDeep = 0.3f,
    onFill = Color.White,
    wormFace = Color(0xFF0B0B0B),
    wormRim = Color(0xFF1A1A1A),
    wormRimEdge = Color(0xFF000000),
    wormHub1 = Color(0xFF1F1F1F),
    wormHub2 = Color(0xFF050505),
    wormHour = Amber400,
    wormMinute = Amber400,
    steps = listOf(
        Color(0xFF0B0907), Color(0xFF141210), Color(0xFF1B1814),
        Color(0xFF221E1A), Color(0xFF2A2520), Color(0xFF342E27),
    ),
    stepGloss = Color.White.copy(alpha = 0.08f),
    stepShadow = Color.Black.copy(alpha = 0.5f),
    flipTop1 = Color(0xFF2A251F),
    flipTop2 = Color(0xFF231F1A),
    flipBottom1 = Color(0xFF302A23),
    flipBottom2 = Color(0xFF29241E),
    flipNumber1 = Color(0xFFE7E5E4),
    flipNumber2 = Color(0xFFA8A29E),
    flipSheet = Color(0xFF1A1612),
    flipSheetShadow1 = Color.Black.copy(alpha = 0.6f),
    flipSheetShadow2 = Color.Black.copy(alpha = 0.7f),
    flipDrop = Color.Black.copy(alpha = 0.6f),
    flipHighlight = Color.White.copy(alpha = 0.07f),
    flipHinge = Color.Black.copy(alpha = 0.65f),
    flipHingeLite = Color.White.copy(alpha = 0.05f),
    flipFallShade = Color.Black.copy(alpha = 0.4f),
    flipDim = Color.Black.copy(alpha = 0.18f),
    depth = DarkConsoleDepth,
)

val LightConsoleColors = ConsoleColors(
    amber200 = Amber200,
    amber400 = Amber400,
    amber500 = Amber500,
    amber600 = Amber600,
    amber700 = Amber700,
    amber900 = Amber900,
    amberGlow = Amber500.copy(alpha = 0.45f),
    // Серые подписи и янтарный текст темнее макета: контраст не ниже 4,5:1 (WCAG AA) и
    // в утопленных панелях — вариант C, решение пользователя
    amberText = Color(0xFF994608),
    amber300 = Amber300,
    amberTint = Amber500.copy(alpha = 0.06f),
    text100 = Color(0xFF1F2937),
    text200 = Color(0xFF1F2937),
    text300 = Color(0xFF374151),
    text400 = Color(0xFF4B5563),
    text500 = Color(0xFF595E6A),
    text600 = Color(0xFF5A5E66),
    text700 = Color(0xFFB0B6BE),
    text900 = Color(0xFF1F2937),
    line = Color(0xFFE5E7EB),
    lineSoft = Color.Black.copy(alpha = 0.06f),
    lineMid = Color.Black.copy(alpha = 0.09f),
    ok = Color(0xFF10B981),
    changeUp = ChangeGreen,
    changeUpText = Color(0xFF1E6B34),
    changeDown = ChangeRed,
    changeDownText = Color(0xFFB3261E),
    changeNew = ChangeBlue,
    changeNewText = Color(0xFF1F5FA8),
    changeSame = ChangeYellow,
    changeSameText = Color(0xFF8A6500),
    cardTop = Color(0xFFFFFFFF),
    cardBottom = Color(0xFFEFF1F4),
    knobTop = Color(0xFFFFFFFF),
    knobBottom = Color(0xFFE9ECEF),
    pressed = Color(0xFFDDE1E6),
    segPressed = Color(0xFFD3D8DE),
    ringTrack = Color(0xFFD3D8DE),
    calDotOff = Color(0xFFC3C8CF),
    tintBase = Color(0xFFFFFFFF),
    frameTop = Color(0xFFC8CDD3),
    frameBottom = Color(0xFFFFFFFF),
    well = Color(0xFFDCE0E5),
    slot = Color(0xFFDCE0E5),
    edgeLite = Color.White,
    shadeDeep = Color.Black.copy(alpha = 0.14f),
    shadeSoft = Color.Black.copy(alpha = 0.08f),
    screwLine = Color.Black.copy(alpha = 0.25f),
    ledOff = Color(0xFFD1D5DB),
    // Белая (решение пользователя 2026-11-28; с 2026-11-26 была светло-серая #F6F7F9)
    ledRim = Color.White,
    ledOn = Amber500,
    // В светлой — без блика; середина между светлым янтарём (Amber300–500) и прежним
    // оранжевым (решение пользователя 2026-11-18: жёлтый слишком светлый, оранжевый — тёмный)
    ledLit = listOf(0f to Color(0xFFF8BA2E), 0.55f to Color(0xFFF0A81C), 1f to Color(0xFFE38A0A)),
    bezel1 = Color(0xFFFFFFFF),
    bezel2 = Color(0xFFF3F4F6),
    bezel3 = Color(0xFFD5D9DE),
    // Ободок ступенек светлее макета (решение пользователя)
    bezelDark1 = Color(0xFFBCBFC3),
    bezelDark2 = Color(0xFF7A7D82),
    bezelShadow = Color.Black.copy(alpha = 0.38f),
    dial = Color(0xFFFFFFFF),
    dialRim = Color(0xFFE5E7EB),
    dialTick = Color(0xFFD4D4D4),
    dialTickBig = Color(0xFF9CA3AF),
    handHour = Color(0xFF6B7280),
    handMinute = Color(0xFF9CA3AF),
    ringTick = Color.Black.copy(alpha = 0.09f),
    ringDash = Color.Black.copy(alpha = 0.14f),
    ringSeconds = Amber600,
    donutShade = Color.Black.copy(alpha = 0.13f),
    donutLight = 0.45f,
    donutDeep = 0f,
    onFill = Color.White,
    wormFace = Color(0xFF0B0B0B),
    wormRim = Color(0xFF1A1A1A),
    wormRimEdge = Color(0xFF000000),
    wormHub1 = Color(0xFF1F1F1F),
    wormHub2 = Color(0xFF050505),
    wormHour = Color(0xFFFFFFFF),
    wormMinute = Color(0xFFE5E5E5),
    steps = listOf(
        Color(0xFFC4C7CB), Color(0xFFDCDEE1), Color(0xFFEBECEE),
        Color(0xFFF4F5F6), Color(0xFFFAFAFB), Color(0xFFFFFFFF),
    ),
    stepGloss = Color.White.copy(alpha = 0.55f),
    stepShadow = Color.Black.copy(alpha = 0.14f),
    flipTop1 = Color(0xFFECEEF1),
    flipTop2 = Color(0xFFE2E5E9),
    flipBottom1 = Color(0xFFFBFBFC),
    flipBottom2 = Color(0xFFF2F3F5),
    flipNumber1 = Color(0xFF5F6474),
    flipNumber2 = Color(0xFF8A8FA0),
    flipSheet = Color(0xFFF3F4F6),
    flipSheetShadow1 = Color.Black.copy(alpha = 0.12f),
    flipSheetShadow2 = Color.Black.copy(alpha = 0.14f),
    flipDrop = Color.Black.copy(alpha = 0.1f),
    flipHighlight = Color.White.copy(alpha = 0.9f),
    flipHinge = Color.Black.copy(alpha = 0.07f),
    flipHingeLite = Color.White.copy(alpha = 0.8f),
    flipFallShade = Color.Black.copy(alpha = 0.12f),
    flipDim = Color.Black.copy(alpha = 0.06f),
    depth = LightConsoleDepth,
)

val LocalConsoleColors = staticCompositionLocalOf { LightConsoleColors }

object ConsoleTheme {
    val colors: ConsoleColors
        @Composable @ReadOnlyComposable get() = LocalConsoleColors.current
}
