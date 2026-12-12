package com.sabonim.timespan.data.files

import com.sabonim.timespan.core.Log
import com.sabonim.timespan.data.db.dao.ActivityDao
import com.sabonim.timespan.data.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.Path

/**
 * Кто ссылается на файлы картинок: дела (иконки) и картинка помодоро. Одно место для
 * правила «файл живёт, пока на него ссылаются» — через него смена иконки или
 * картинки, удаление дела, уборка при запуске и бэкап (что сохранить, что оставить).
 *
 * Ссылки меняются в двух хранилищах (Room и настройки), а восстановление из бэкапа
 * идёт в фоне: все изменения ссылок — по одному, в [changing]. Иначе восстановление
 * посреди смены картинки удалило бы файл, на который через миг сошлётся настройка.
 */
class IconUsage(
    private val store: IconStore,
    private val activityDao: ActivityDao,
    private val settings: SettingsRepository,
) {
    private val mutex = Mutex()

    /** Изменить ссылки на картинки, не пересекаясь с другими такими изменениями. */
    suspend fun <T> changing(block: suspend Changes.() -> T): T = mutex.withLock { Changes().block() }

    /** Действия внутри [changing]; снаружи их нет — так блокировка не забудется. */
    inner class Changes internal constructor() {
        suspend fun used(): Set<String> = referenced(activityDao.iconFiles(), settings.current().pomodoro.picture)

        /** Картинка на месте (и черновику продлена жизнь)? Ссылку на пропавший файл не сохраняем. */
        suspend fun keep(fileName: String): Boolean = store.keep(fileName)

        /**
         * Ссылка ушла: файл удаляется, если больше никто на него не ссылается. Изменение
         * уже сохранено — сбой уборки не должен выглядеть как «не сохранилось»: лишний
         * файл уберёт [sweep].
         */
        suspend fun release(fileName: String?) {
            fileName ?: return
            try {
                if (fileName !in used()) store.delete(fileName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "icon file not released", e)
            }
        }

        /** Бэкап: картинки на место, всё, на что новые данные не ссылаются, — прочь. */
        suspend fun install(incoming: Path, used: Set<String>) = store.install(incoming, used)
    }

    /** Брошенные картинки: черновики старше суток и то, что не удалилось сразу. */
    suspend fun sweep() = changing { store.keepOnly(used(), keepDrafts = true) }

    companion object {
        private const val TAG = "Timespan"

        /** Правило «на что есть ссылки» — одно для живых данных и для файла бэкапа. */
        fun referenced(activityFiles: Collection<String>, pomodoroPicture: String?): Set<String> =
            activityFiles.toSet() + listOfNotNull(pomodoroPicture)
    }
}
