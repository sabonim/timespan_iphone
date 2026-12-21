package com.sabonim.timespan.core.ui.components

import com.sabonim.timespan.resources.*

import com.sabonim.timespan.core.Log
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.painter.Painter
import org.jetbrains.compose.resources.decodeToSvgPainter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.sabonim.timespan.core.ui.theme.ConsoleTheme

import androidx.compose.ui.unit.Dp

import com.sabonim.timespan.domain.model.ActivityIcon


/** Иконка пака: ключ — имя файла `composeResources/files/icon_pack/<key>.svg`, название — для VoiceOver. */
data class PackIcon(val key: String, val name: StringResource)

/**
 * Пак иконок пользователя (SPEC.md, «Иконки активностей»): порядок — как в окне выбора,
 * по темам. Новая иконка пака — сюда и в strings.xml (pack_<key>); файлы копирует
 * design/icon_pack/sync_pack.py. Список и папка сверяются тестом (IconPackTest).
 */
object IconPack {
    const val DIR = "icon_pack"

    val entries: List<PackIcon> = listOf(
        // люди
        PackIcon("smile", Res.string.pack_smile), PackIcon("heart", Res.string.pack_heart), PackIcon("team", Res.string.pack_team),
        PackIcon("kids", Res.string.pack_kids), PackIcon("baby", Res.string.pack_baby), PackIcon("stroller", Res.string.pack_stroller),
        PackIcon("girl", Res.string.pack_girl), PackIcon("boy", Res.string.pack_boy), PackIcon("girlface", Res.string.pack_girlface),
        PackIcon("boyface", Res.string.pack_boyface), PackIcon("doll", Res.string.pack_doll), PackIcon("duck", Res.string.pack_duck),
        PackIcon("toys", Res.string.pack_toys), PackIcon("cat", Res.string.pack_cat), PackIcon("dog", Res.string.pack_dog),
        // спорт
        PackIcon("run", Res.string.pack_run), PackIcon("walk", Res.string.pack_walk), PackIcon("hiking", Res.string.pack_hiking),
        PackIcon("bicycle", Res.string.pack_bicycle), PackIcon("bike", Res.string.pack_bike), PackIcon("swim", Res.string.pack_swim),
        PackIcon("dumb", Res.string.pack_dumb), PackIcon("gymbag", Res.string.pack_gymbag), PackIcon("sneaker", Res.string.pack_sneaker),
        PackIcon("yoga", Res.string.pack_yoga), PackIcon("asana", Res.string.pack_asana), PackIcon("stretch", Res.string.pack_stretch),
        PackIcon("dance", Res.string.pack_dance),
        // дом
        PackIcon("house", Res.string.pack_house), PackIcon("sofa", Res.string.pack_sofa), PackIcon("bath", Res.string.pack_bath),
        PackIcon("shower", Res.string.pack_shower), PackIcon("handwash", Res.string.pack_handwash), PackIcon("toothbrush", Res.string.pack_toothbrush),
        PackIcon("touch", Res.string.pack_touch), PackIcon("broom", Res.string.pack_broom), PackIcon("washer", Res.string.pack_washer),
        PackIcon("iron", Res.string.pack_iron), PackIcon("hanger", Res.string.pack_hanger), PackIcon("pot", Res.string.pack_pot),
        PackIcon("cutlery", Res.string.pack_cutlery), PackIcon("mug", Res.string.pack_mug), PackIcon("bottle", Res.string.pack_bottle),
        PackIcon("tomato", Res.string.pack_tomato), PackIcon("plant", Res.string.pack_plant), PackIcon("tools", Res.string.pack_tools),
        PackIcon("hammer", Res.string.pack_hammer),
        // работа и учёба
        PackIcon("case", Res.string.pack_case), PackIcon("vest", Res.string.pack_vest), PackIcon("laptop", Res.string.pack_laptop),
        PackIcon("phone", Res.string.pack_phone), PackIcon("call", Res.string.pack_call), PackIcon("video", Res.string.pack_video),
        PackIcon("chat", Res.string.pack_chat), PackIcon("envelope", Res.string.pack_envelope), PackIcon("mailpen", Res.string.pack_mailpen),
        PackIcon("notes", Res.string.pack_notes), PackIcon("paper", Res.string.pack_paper), PackIcon("bills", Res.string.pack_bills),
        PackIcon("trading", Res.string.pack_trading), PackIcon("news", Res.string.pack_news), PackIcon("learn", Res.string.pack_learn),
        PackIcon("gradcap", Res.string.pack_gradcap), PackIcon("book", Res.string.pack_book), PackIcon("reading", Res.string.pack_reading),
        PackIcon("language", Res.string.pack_language),
        // досуг
        PackIcon("melody", Res.string.pack_melody), PackIcon("guitar", Res.string.pack_guitar), PackIcon("piano", Res.string.pack_piano),
        PackIcon("sing", Res.string.pack_sing), PackIcon("mic", Res.string.pack_mic), PackIcon("tv", Res.string.pack_tv),
        PackIcon("clapper", Res.string.pack_clapper), PackIcon("theater", Res.string.pack_theater), PackIcon("camera", Res.string.pack_camera),
        PackIcon("gamepad", Res.string.pack_gamepad), PackIcon("brush", Res.string.pack_brush), PackIcon("brush2", Res.string.pack_brush2),
        PackIcon("scissors", Res.string.pack_scissors), PackIcon("yarn", Res.string.pack_yarn), PackIcon("wine", Res.string.pack_wine),
        PackIcon("beer", Res.string.pack_beer),
        // покупки и дорога
        PackIcon("shop", Res.string.pack_shop), PackIcon("eshop", Res.string.pack_eshop), PackIcon("basket", Res.string.pack_basket),
        PackIcon("kraftbag", Res.string.pack_kraftbag), PackIcon("backpack", Res.string.pack_backpack), PackIcon("car", Res.string.pack_car),
        PackIcon("car2", Res.string.pack_car2), PackIcon("taxi", Res.string.pack_taxi), PackIcon("bus", Res.string.pack_bus),
        PackIcon("train", Res.string.pack_train), PackIcon("motorcycle", Res.string.pack_motorcycle), PackIcon("scooter", Res.string.pack_scooter),
        PackIcon("plane", Res.string.pack_plane), PackIcon("compass", Res.string.pack_compass), PackIcon("palm", Res.string.pack_palm),
        // здоровье и природа
        PackIcon("doctor", Res.string.pack_doctor), PackIcon("pills", Res.string.pack_pills), PackIcon("drop", Res.string.pack_drop),
        PackIcon("fire", Res.string.pack_fire), PackIcon("flower", Res.string.pack_flower), PackIcon("tree", Res.string.pack_tree),
        PackIcon("moon", Res.string.pack_moon),
    )

    private val byKey = entries.associateBy { it.key }

    /** Ключи пака. */
    val keys: Set<String> = byKey.keys

    fun find(key: String): PackIcon? = byKey[key]
}

/**
 * Картинка иконки пака (SVG с градиентами). На iPhone SVG рисует сам Compose Multiplatform
 * (`decodeToSvgPainter` — kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html,
 * «Drawables», прочитано 12.12.2026); файлы читаются из ресурсов один раз за жизнь процесса
 * ([PackSvgs.preload] при запуске — без пустого кадра). Ключа нет в паке или файл испорчен — сердце.
 */
@Composable
fun PackIconImage(key: String, size: Dp, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val cached = PackSvgs.cached(key)
    val ready: PackSvgs.Loaded? = cached ?: produceState<PackSvgs.Loaded?>(null, key) { value = PackSvgs.load(key) }.value
    val painter: Painter? = ready?.let { remember(key, density, it) { it.painter(density) } }
    when {
        painter != null -> Image(painter, contentDescription = null, modifier = modifier.size(size))
        // Файл прочитан, но Compose не смог его разобрать — тоже сердце
        ready != null && key != ActivityIcon.DEFAULT_PACK_KEY -> PackIconImage(ActivityIcon.DEFAULT_PACK_KEY, size, modifier)
        else -> androidx.compose.foundation.layout.Box(modifier.size(size))
    }
}
/**
 * Помидорка помодоро в приложении — помидор из пака (решение пользователя 2026-11-17;
 * прежний эмодзи 🍅 — design/old_icons). В уведомлениях остаётся эмодзи: там только текст.
 */
@Composable
fun Tomato(size: Dp, modifier: Modifier = Modifier) = PackIconImage(TOMATO_KEY, size, modifier)

/** Несколько помидорок подряд, много — «🍅×7»: строка не должна расползаться. */
@Composable
fun TomatoCount(count: Int, size: Dp, modifier: Modifier = Modifier) {
    val spoken = pluralStringResource(Res.plurals.stats_pomodoro_count, count, count)
    Row(modifier.clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically) {
        if (count <= MAX_TOMATOES_IN_ROW) {
            repeat(count) { Tomato(size) }
        } else {
            Tomato(size)
            Text(stringResource(Res.string.stats_pomodoro_times, count), style = MaterialTheme.typography.bodySmall, color = ConsoleTheme.colors.text400)
        }
    }
}

private const val TOMATO_KEY = "tomato"
private const val MAX_TOMATOES_IN_ROW = 5

/** Байты SVG пака на всё время процесса: 104 файла по 1–3 КБ. */
object PackSvgs {
    private val mutex = Mutex()
    private var bytes: Map<String, Loaded> = emptyMap()

    /** Уже прочитанная иконка (или сердце вместо испорченной); null — ещё не читали. */
    fun cached(key: String): Loaded? = when (val own = bytes[key]) {
        is Loaded.Ok -> own
        Loaded.Failed -> bytes[ActivityIcon.DEFAULT_PACK_KEY]
        null -> null
    }

    /** Прочитать весь пак заранее (при запуске приложения). */
    suspend fun preload() {
        IconPack.entries.forEach { load(it.key) }
    }

    /** Файл иконки; нет его или испорчен — сердце (его наличие проверяет тест пака). */
    suspend fun load(key: String): Loaded {
        val own = read(key)
        return if (own is Loaded.Ok) own else read(ActivityIcon.DEFAULT_PACK_KEY)
    }

    private suspend fun read(key: String): Loaded = mutex.withLock {
        bytes[key] ?: run {
            val result = try {
                if (key !in IconPack.keys) Loaded.Failed
                else Loaded.Ok(Res.readBytes("files/${IconPack.DIR}/$key.svg"))
            } catch (e: Exception) {
                Log.w("Timespan", "pack icon missing: $key", e)
                Loaded.Failed
            }
            bytes = bytes + (key to result)
            result
        }
    }

    sealed interface Loaded {
        fun painter(density: Density): Painter?

        class Ok(val svg: ByteArray) : Loaded {
            override fun painter(density: Density): Painter? = try {
                svg.decodeToSvgPainter(density)
            } catch (e: Exception) {
                Log.w("Timespan", "pack icon broken", e)
                null
            }
        }

        data object Failed : Loaded {
            override fun painter(density: Density): Painter? = null
        }
    }
}