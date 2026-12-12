package com.sabonim.timespan.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import com.sabonim.timespan.core.ui.currentLocale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sabonim.timespan.data.settings.ThemeMode

// Цвета приложения. Менять оформление — только здесь (docs/code-rules.md, «Цвета»).
// Material-схема собрана из переменных макета пользователя (app_real.html,
// app_real_light.html; в комментариях — имена переменных), чтобы стандартные
// детали Material (кнопки, окна, поля, выключатели) сразу были в цветах макета.
// Сами «пультовые» детали (выпуклые, утопленные) берут ConsoleTheme.colors.

// internal: экран лицензий (OssLicensesMenuActivity.setTheme) берёт те же цвета
internal val LightColors = lightColorScheme(
    // Янтарь как цвет текста и значков: amber-text; на нём — белое
    primary = Color(0xFFB45309),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF78350F),
    inversePrimary = Color(0xFFFBBF24),
    secondary = Color(0xFF6B7280),
    onSecondary = Color(0xFFFFFFFF),
    // Выбранное (вкладка, таблетка) — вдавлено: pressed, надпись янтарная
    secondaryContainer = Color(0xFFDDE1E6),
    onSecondaryContainer = Color(0xFFB45309),
    tertiary = Color(0xFF10B981),
    onTertiary = Color(0xFFFFFFFF),
    // Фон — светло-серый экран макета (console-top → console-bottom, середина)
    background = Color(0xFFEEF0F3),
    onBackground = Color(0xFF1F2937),
    surface = Color(0xFFEEF0F3),
    onSurface = Color(0xFF1F2937),
    surfaceVariant = Color(0xFFDCE0E5),
    // Подписи: text-500
    onSurfaceVariant = Color(0xFF595E6A), // = ConsoleColors.text500 (вариант C)
    surfaceTint = Color(0xFFEEF0F3),
    // Выпуклые поверхности белые (card-top), утопленные — серые (well)
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F8FA),
    surfaceContainer = Color(0xFFF6F8FA),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFDCE0E5),
    inverseSurface = Color(0xFF1F2937),
    inverseOnSurface = Color(0xFFF6F8FA),
    outline = Color(0xFFB0B6BE),
    outlineVariant = Color(0xFFD3D8DE),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFFBBF24),
    onPrimary = Color(0xFF1C1917),
    primaryContainer = Color(0xFF3D2A08),
    onPrimaryContainer = Color(0xFFFCD34D),
    inversePrimary = Color(0xFFB45309),
    secondary = Color(0xFF9A938B),
    onSecondary = Color(0xFF1C1917),
    secondaryContainer = Color(0xFF161310),
    onSecondaryContainer = Color(0xFFFBBF24),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF1C1917),
    // Фон — тёплый тёмный экран макета (console-top → console-bottom, середина)
    background = Color(0xFF1E1A15),
    onBackground = Color(0xFFE7E5E4),
    surface = Color(0xFF1E1A15),
    onSurface = Color(0xFFE7E5E4),
    surfaceVariant = Color(0xFF17130F),
    onSurfaceVariant = Color(0xFF9A938B),
    surfaceTint = Color(0xFF1E1A15),
    surfaceContainerLowest = Color(0xFF100D0A),
    surfaceContainerLow = Color(0xFF211D18),
    surfaceContainer = Color(0xFF211D18),
    surfaceContainerHigh = Color(0xFF2A251F),
    surfaceContainerHighest = Color(0xFF302A23),
    inverseSurface = Color(0xFFE7E5E4),
    inverseOnSurface = Color(0xFF1C1917),
    outline = Color(0xFF5C564F),
    outlineVariant = Color(0xFF2E2821),
    error = Color(0xFFF87171),
    onError = Color(0xFF1C1917),
    scrim = Color(0xFF000000),
)

@Composable
fun isAppInDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun TimespanTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    // Значки строки состояния iPhone по теме приложения — TODO блок 3 (смена темы внутри приложения):
    // на Android их перекрашивал WindowCompat; здесь при теме не как у телефона они пока системного цвета.
    CompositionLocalProvider(LocalConsoleColors provides if (darkTheme) DarkConsoleColors else LightConsoleColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = timespanTypography(currentLocale()),
            content = content,
        )
    }
}

/** Отступы и размеры. Новые числа в разметке — сюда, а не по месту. */
object Dimens {
    val screenPadding = 16.dp
    val gapSmall = 4.dp
    val gap = 8.dp
    val gapLarge = 16.dp
    val gapHuge = 32.dp
    val iconRow = 40.dp

    /** Таблетка выбранного дела в ленте «Активности» — не шире: длинное название обрезается. */
    val statsPillMax = 200.dp
    val iconTile = 56.dp
    /** Иконка в таблетке без кружка: как рисунок пака занимал прежний кружок 32 dp. */
    val iconPillBare = 26.dp
    val pillGap = 8.dp
    /** Между иконкой без кружка и названием в таблетке (решение пользователя: ближе к тексту). */
    val pillIconGap = 6.dp
    /**
     * Запас под тень у края прокрутки (`consoleScroll`): прокрутка обрезает всё за
     * своим краем, а тень выпуклой клавиши уходит вниз на ~12 dp.
     */
    val shadowRoom = 16.dp
    /** Запас прокрутки сверху: тени вверх уходят на 4 dp (raised), больше — заезд под шапку. */
    val shadowRoomTop = 4.dp
    /** Насколько провести пальцем вбок, чтобы перелистнуть день. */
    val swipeDistance = 56.dp
    val iconHero = 88.dp
    /** Часы со стрелкой на первой странице онбординга. */
    val welcomeClock = 150.dp
    /** Выпуклая карточка (макет: r-3xl) и поля внутри неё. */
    val cardCorner = 24.dp
    val cardPad = 14.dp

    /**
     * Детали «пульта» (Console.kt). Макет нарисован на 352 px ширины, телефон —
     * около 411 dp, поэтому размеры макета здесь чуть крупнее (×1,15).
     */
    val roundKey = 44.dp
    val roundKeySmall = 36.dp
    val buttonHeight = 48.dp
    val buttonIcon = 18.dp
    /** Иконка «Свободы» на её кнопке — в кружке, поэтому крупнее значка кнопки. */
    val freedomButtonIcon = 24.dp
    val buttonPadSide = 20.dp
    val chipHeight = 36.dp
    val chipPadSide = 14.dp
    /** Значок паузы в плашке помодоро (макет: 12 px × 1,15). */
    val chipPauseIcon = 14.dp
    val segPad = 4.dp
    /** Вкладка: с желобком (2 × segPad) — 48 dp, палец попадает. */
    val segHeight = 40.dp
    val switchWidth = 46.dp
    val switchHeight = 26.dp
    val check = 22.dp
    val checkCorner = 7.dp
    val headerPadVertical = 8.dp
    val headerGap = 10.dp
    val rowPad = 14.dp
    val cardGap = 12.dp

    /** Всплывающее меню (ConsoleMenu): пункт — палец попадает. */
    val menuMinWidth = 220.dp
    val menuPad = 6.dp
    val menuItemHeight = 44.dp
    val menuItemPadSide = 12.dp
    /** Пункт в меню из двух колонок (языки): уже, чтобы «Bahasa Indonesia» влезала в строку на 360 dp. */
    val menuItemPadSideNarrow = 6.dp
    val menuItemCorner = 10.dp
    val menuHeaderIcon = 15.dp

    /** Строка идущего дела над часами: зазор между иконкой и названием. */
    val nowHeadingGap = 10.dp

    /** Круглая янтарная «Добавить» в углу (макет: 48 px). */
    val fab = 56.dp

    val pillBorderSelected = 1.5.dp
    val helpIcon = 18.dp
    val sampleCorner = 14.dp
    val tileCorner = 16.dp
    val borderSelected = 2.dp
    /**
     * Столбцы «Серия», «Поддержка» — по ширине надписи шапки, без запаса: столбцы стоят
     * плотно, справа от «ПОДДЕРЖ.» пусто не остаётся (решение пользователя 2026-11-25).
     * Это наименьшая ширина: надпись длиннее (немецкое «ZUSPRUCH») расширяет столбец (`rememberFlagColumns`).
     */
    val flagStreakColumn = 60.dp
    val flagSupportColumn = 76.dp

    /** Строка «Моих активностей»: иконка (макет 28 px × 1,15), ширина ручки. */
    val activityRowIcon = 32.dp
    val activityRowHeight = 48.dp
    val dragHandleWidth = 36.dp
    val dragHandleIcon = 18.dp

    /** Поле ввода (lp-field макета, r-xl). */
    val fieldCorner = 14.dp
    val fieldPadSide = 14.dp
    val fieldHeight = 48.dp
    val borderThin = 1.dp
    val borderThick = 3.dp
    val colorSwatch = 40.dp
    /** Обводка кружка палитры (у выбранного — borderSelected). */
    val swatchRing = 1.5.dp
    val emojiPickerHeight = 420.dp
    /** Клетка и рисунок иконки пака в окне выбора. */
    val packCell = 64.dp
    val packIcon = 44.dp
    /** Помидорка пака: в строке текста (статистика), в плашке отсчёта, на клавише шапки, в окне. */
    val tomatoInline = 18.dp
    val tomatoChip = 22.dp
    val tomatoKey = 28.dp
    val tomatoDialog = 32.dp

    /** Ручка шторки снизу — утопленная прорезь. */
    val sheetHandleWidth = 40.dp
    val sheetHandleHeight = 6.dp

    /** Отступ окна от краёв экрана. */
    val dialogMargin = 16.dp

    /** Статистика: кольцо дня, точка цвета в легенде, колонки ленты. */
    val donutSize = 212.dp
    val totalsRow = 44.dp
    /** Столбики «Сводки» (по неделям, по дням недели): высота желобка. */
    val summaryBars = 64.dp
    /** Список серий во вкладке «Серии»: лампочка дня (их 31 в строке) и место под «12 дней». */
    val streakLamp = 6.dp
    val streakValueColumn = 56.dp
    /** Зазор вокруг кружка дня в календаре: кружок — около 3/4 клетки (макет). */
    val calendarDayGap = 6.dp
    /** Предел клетки дня (с зазором): на телефоне стоймя клетка ~50 dp, боком не растёт дальше. */
    val calendarDayCellMax = 56.dp
    /** Иконки дел в «Ленте» (макет: 26 px × 1,15). */
    val feedIcon = 32.dp
    val timelineRow = 60.dp
    val timeColumn = 52.dp
    val timelineIcon = 34.dp
    val donutTotalBig = 46.sp
    val donutTotalSmall = 20.sp
    val legendDot = 12.dp
    val iconSmall = 28.dp
    val percentColumn = 48.dp
    val intervalColumn = 116.dp
    val dayLabelColumn = 56.dp
    val dayTotalColumn = 80.dp
    val dayBarHeight = 14.dp


    /** Календарь активности: рамка выбранного дела и «сегодня»; тепловая карта — клетка 14 dp с зазором (решение пользователя). */
    val selectionRing = 2.dp
    val heatmapCellMax = 17.dp
    val heatmapLegendCell = 14.dp
    val heatmapGap = 3.dp
    val heatmapLabelColumn = 36.dp
    val stepperValue = 88.dp
    val soundNameMax = 160.dp
    /** Клавиши помодоро (макет: 56 px × 1,15), картинка (170 px), цифры в кольце (40 px). */
    val pomodoroButton = 64.dp
    val pomodoroPicture = 196.dp
    val pomodoroRingDigits = 46.sp

    /** Песочные часы «минимал» (рисунок 220 × 300 на 236 px ширины, × 1,15). */
    val hourglassWidth = 272.dp

    /** Кубики помодоро (макет: 37 px, зазор 8, углы 12; × 1,15). */
    val cube = 42.dp
    val cubeGap = 9.dp
    val cubeCorner = 14.dp

    /** Лампочки «пройдено циклов» в окне помодоро (макет: 10 px, зазор 6). */
    val led = 11.dp
    val ledGap = 7.dp

    /** Заголовки-шильдики (lp-head макета 16, 22, 17, 15 px; × 1,15). */
    val headScreen = 18.sp
    val headPraise = 25.sp

    /** Крупный значок над заголовком онбординга (колокольчик). */
    val heroIcon = 96.dp
    val headDialog = 19.sp
    val headSupport = 17.sp

    /** Окно пульта (ConsoleDialog): поля внутри карточки (макет: 20 px). */
    val dialogPad = 22.dp

    /** Картинка похвалы в окошке (макет: сонная помидорка 170 × 150) и подставка иконки «Поддержки» (190 px, иконка 80). */
    val praisePictureSmall = 170.dp

    /** Число в итогах помодоро (макет: 40 px × 1,15). */
    val statValue = 46.sp
    /** «Поддержка»: кружок меньше макета, картинка без своего фона крупнее (решение пользователя). */
    val supportDisc = 132.dp
    val supportIcon = 112.dp

    /** Образец картинки помодоро в настройках. */
    val pomodoroPictureSample = 120.dp
    /** «чч:мм:сс» в утопленной панели (макет: 46 px × 1,15). */
    val timerDigitalSize = 54.sp
    val digitalPadTop = 22.dp
    val digitalPadBottom = 32.dp

    /**
     * Часы со стрелкой (корпус 210 px макета) и кольцо (вогнутый круг 224 px + рамка 4 px),
     * × 1,15; в образце настроек уменьшаются целиком (FitInside).
     */
    val handClock = 242.dp
    val glowRing = 258.dp
    val glowRingFrame = 5.dp
    val glowRingDigits = 32.sp

    /** Полоса у края списка: тащат строку туда — список сам прокручивается. */
    val dragEdge = 56.dp

    /**
     * Образцы в настройках (макет: плитка 94 px у вида таймера, две в ряд, и 84 px у
     * циферблата помодоро, три в ряд; × 1,15) — высота картинки без подписи.
     */
    val timerSampleTile = 76.dp
    val pomodoroFaceSample = 64.dp

    /**
     * Часы из макета пользователя (точки, барабаны, перекидные, червячки, ступеньки):
     * размеры как в макете; в узком месте часы уменьшаются целиком (FitInside).
     */
    val panelCorner = 24.dp
    val panelPadTop = 36.dp
    val panelPadBottom = 24.dp
    val panelPadSide = 16.dp
    val screw = 10.dp
    val screwInset = 12.dp
    val dot = 8.dp
    val dotGap = 3.2.dp
    val barDot = 5.dp
    val barTop = 16.dp
    /** Барабаны — в полтора раза крупнее макета (решение пользователя). */
    val drumWidth = 57.dp
    val drumHeight = 96.dp
    val drumLine = 69.dp
    val drumCorner = 9.dp
    val drumGap = 6.dp
    val drumSepDot = 6.dp
    val drumSepGap = 15.dp
    val drumSepPad = 7.dp
    val drumDigits = 57.sp
    /** Листочки — вдвое крупнее макета (решение пользователя); не влезут — FitInside уменьшит. */
    val flipWidth = 168.dp
    val flipWidthWide = 232.dp
    val flipHeight = 160.dp
    val flipCorner = 20.dp
    val flipGap = 20.dp
    val flipLabelTop = 18.dp
    val flipStack = 12.dp
    val flipDigits = 108.sp
    val flipLabel = 20.sp
    val dialClock = 255.dp
}
