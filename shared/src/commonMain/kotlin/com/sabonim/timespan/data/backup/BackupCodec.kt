package com.sabonim.timespan.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Файл бэкапа ↔ текст JSON. Чужой или испорченный файл — понятная ошибка, а не падение. */
object BackupCodec {

    // Поля, которых эта версия не знает (файл из новой версии того же формата), не мешают
    private val json = Json {
        ignoreUnknownKeys = true
        // «app» и «format» — значения по умолчанию: без этого их не было бы в файле, и свой бэкап не узнавался
        encodeDefaults = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** Сначала только «чей файл и какой формат»: файл новой версии мог поменять остальное до неузнаваемости. */
    @Serializable
    private data class Header(val app: String? = null, val format: Int? = null)

    fun decode(text: String): BackupFile = try {
        val header = json.decodeFromString(Header.serializer(), text)
        if (header.app != BackupFile.APP || header.format == null) throw BackupException(BackupException.Reason.NOT_BACKUP)
        if (header.format > BackupFile.FORMAT) throw BackupException(BackupException.Reason.NEWER)
        json.decodeFromString(BackupFile.serializer(), text)
    } catch (e: SerializationException) {
        throw BackupException(BackupException.Reason.NOT_BACKUP, e)
    } catch (e: IllegalArgumentException) {
        throw BackupException(BackupException.Reason.NOT_BACKUP, e)
    }
}
