package com.sabonim.timespan.platform.noise

import com.sabonim.timespan.core.Log
import com.sabonim.timespan.data.files.isSafeIconName
import com.sabonim.timespan.data.files.systemFileSystem
import com.sabonim.timespan.data.settings.PomodoroNoise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.IOException
import okio.Path
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Файлы шума в папке приложения:
 * - свой файл человека — копия (на Android хранился только доступ к файлу; на iPhone копию отдаёт
 *   само окно выбора, и шум не пропадёт, если оригинал удалить или файл лежал в облаке);
 * - готовый шум — кусок [NoiseLoop], который играется по кругу; считается один раз на вид.
 */
class NoiseFiles(private val dir: Path) {
    private val fs = systemFileSystem

    /** Забрать выбранный файл себе (исходный — временная копия системы). Возвращает имя для настроек. */
    @OptIn(ExperimentalUuidApi::class)
    suspend fun keep(picked: Path): String = withContext(Dispatchers.IO) {
        fs.createDirectories(dir)
        val extension = picked.name.substringAfterLast('.', "").filter(Char::isLetterOrDigit)
        val name = OWN + Uuid.random() + if (extension.isEmpty()) "" else ".$extension"
        try {
            fs.atomicMove(picked, dir / name)
        } catch (_: IOException) {
            fs.copy(picked, dir / name)
        }
        name
    }

    /** Файл больше не нужен. Не удалился — уберёт [sweep]. */
    suspend fun release(name: String) = withContext(Dispatchers.IO) {
        if (isSafeIconName(name)) delete(dir / name)
    }

    /** Брошенные копии: выбрали файл, а настройка не записалась. */
    suspend fun sweep(used: String?) = withContext(Dispatchers.IO) {
        fs.listOrNull(dir)?.filter { it.name.startsWith(OWN) && it.name != used }?.forEach(::delete)
    }

    /** Где лежит звук вида [noise]; null — своего файла нет. */
    suspend fun path(noise: PomodoroNoise, own: String?): Path? = withContext(Dispatchers.Default) {
        if (noise == PomodoroNoise.FILE) {
            own?.takeIf(::isSafeIconName)?.let { dir / it }?.takeIf(fs::exists)
        } else {
            generated(noise)
        }
    }

    private fun generated(noise: PomodoroNoise): Path {
        val file = dir / "$GENERATED${noise.name}.wav"
        if (fs.exists(file)) return file
        fs.createDirectories(dir)
        // Прежний вид места не занимает: кусок шума — около 4 МБ
        fs.list(dir).filter { it.name.startsWith(GENERATED) }.forEach(::delete)
        val temp = dir / "$GENERATED${noise.name}.part"
        fs.write(temp) { write(NoiseLoop.wav(noise)) }
        fs.atomicMove(temp, file)
        return file
    }

    private fun delete(file: Path) {
        try {
            fs.delete(file)
        } catch (e: IOException) {
            Log.w("Timespan", "noise file not deleted", e)
        }
    }

    private companion object {
        const val OWN = "own-"

        /** Поменяли звучание шума — поменять и номер: иначе останется прежний файл. */
        const val GENERATED = "noise1-"
    }
}
