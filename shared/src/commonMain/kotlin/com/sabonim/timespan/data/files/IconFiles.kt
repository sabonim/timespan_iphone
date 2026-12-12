package com.sabonim.timespan.data.files

import com.sabonim.timespan.core.Log
import com.sabonim.timespan.core.time.AppClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.BufferedSink
import okio.IOException
import okio.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Папка картинок-иконок (стикеры, фото) внутри filesDir. Одна на приложение:
 * её читает иконка на экране, пишут бэкап и выбор картинки.
 */
const val ICONS_DIR = "icons"

/**
 * Имя картинки годится для файла в папке иконок: без пути, не «.» и не «..».
 * java.io.File в общем коде нет — разделители пути и NUL проверяются сами.
 */
fun isSafeIconName(name: String): Boolean =
    name.isNotBlank() && name != "." && name != ".." && name.none { it == '/' || it == '\\' || it == '\u0000' }

/**
 * Единственный, кто пишет и удаляет файлы иконок (docs/code-rules.md: «файлы живут и умирают с записью»);
 * картинки из бэкапа ставит тоже он ([install]). Читает их иконка на экране — по [ICONS_DIR].
 *
 * Правило жизни файла одно: он живёт, пока на него ссылаются — дело в БД или картинка
 * помодоро в настройках (кто ссылается — знает IconUsage). Только что выбранная картинка —
 * черновик, ссылки ещё нет: её бережёт [DRAFT_KEEP] (карточку могли закрыть системой и
 * вернуть). Брошенные черновики убирает [keepOnly].
 */
class IconStore(val dir: Path, private val clock: AppClock) {

    private val fs = systemFileSystem

    /** Записать новую картинку целиком (через временный файл — обрывок не останется иконкой); имя — новое. */
    @OptIn(ExperimentalUuidApi::class)
    suspend fun write(extension: String, writeTo: (BufferedSink) -> Unit): String = withContext(Dispatchers.IO) {
        createDir()
        val name = "${Uuid.random()}.$extension"
        val temp = dir / "$name$TEMP_SUFFIX"
        try {
            fs.write(temp) { writeTo(this) }
            try {
                fs.atomicMove(temp, dir / name)
            } catch (e: IOException) {
                throw IOException("icon file not renamed", e)
            }
        } finally {
            if (fs.exists(temp) && !deleted(temp)) Log.w(TAG, "temporary icon file not deleted")
        }
        name
    }

    /**
     * Картинка на месте? Есть — продлить ей жизнь черновика (вернулись к карточке
     * после выгрузки); нет — false, черновик должен это узнать, а не сохранить пустую ссылку.
     */
    suspend fun keep(name: String): Boolean = withContext(Dispatchers.IO) {
        if (!isSafeIconName(name)) return@withContext false
        val file = dir / name
        if (fs.metadataOrNull(file)?.isRegularFile != true) return@withContext false
        if (!touch(file, clock.millis())) Log.w(TAG, "icon draft time not updated")
        true
    }

    /** Картинки из бэкапа — на место (одноимённые заменяются), всё, что не [used], — прочь. */
    suspend fun install(incoming: Path, used: Set<String>) = withContext(Dispatchers.IO) {
        createDir()
        fs.listOrNull(incoming)?.forEach { file ->
            val target = dir / file.name
            try {
                fs.atomicMove(file, target)
            } catch (_: IOException) {
                fs.copy(file, target)
            }
        }
        // Как File.deleteRecursively: не удалилось — не ошибка восстановления
        try {
            fs.deleteRecursively(incoming, mustExist = false)
        } catch (_: IOException) {
        }
        // История заменена целиком — черновиков старых карточек больше нет
        keepOnly(used, keepDrafts = false)
    }

    /** Убрать картинку, на которую больше никто не ссылается. Не вышло — уберёт [keepOnly]. */
    suspend fun delete(name: String) = withContext(Dispatchers.IO) {
        if (!isSafeIconName(name)) {
            // В БД такого имени быть не может — значит, данные испорчены; имя в лог не пишем
            Log.w(TAG, "unsafe icon name not deleted")
            return@withContext
        }
        val file = dir / name
        if (fs.exists(file) && !deleted(file)) Log.w(TAG, "unused icon not deleted")
    }

    /**
     * Оставить только [used]. Свежие черновики (моложе [DRAFT_KEEP]) не трогать, если
     * [keepDrafts]; восстановление из бэкапа заменяет всё — там черновиков нет.
     */
    suspend fun keepOnly(used: Set<String>, keepDrafts: Boolean) = withContext(Dispatchers.IO) {
        val oldest = clock.millis() - DRAFT_KEEP.inWholeMilliseconds
        fs.listOrNull(dir)?.filter { it.name !in used && (!keepDrafts || lastModified(it) < oldest) }?.forEach { stale ->
            // Не удалилась — лишний файл ничему не мешает, попробуем в следующий раз
            if (!deleted(stale)) Log.w(TAG, "unused icon not deleted")
        }
    }

    /** Как `mkdirs() || isDirectory`: папки нет и не создалась — ошибка. */
    private fun createDir() {
        try {
            fs.createDirectories(dir)
        } catch (e: IOException) {
            throw IOException("icons folder not created", e)
        }
        if (fs.metadataOrNull(dir)?.isDirectory != true) throw IOException("icons folder not created")
    }

    /** Как `File.delete()`: false вместо исключения. */
    private fun deleted(path: Path): Boolean =
        try {
            fs.delete(path)
            true
        } catch (_: IOException) {
            false
        }

    /** Как `File.lastModified()`: 0 — не прочиталось. */
    private fun lastModified(path: Path): Long = fs.metadataOrNull(path)?.lastModifiedAtMillis ?: 0L

    companion object {
        /** Сколько живёт выбранная, но не сохранённая картинка. */
        val DRAFT_KEEP: Duration = 1.days
        private const val TEMP_SUFFIX = ".part"
        private const val TAG = "Timespan"
    }
}
