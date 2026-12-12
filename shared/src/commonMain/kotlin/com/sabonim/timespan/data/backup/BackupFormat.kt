package com.sabonim.timespan.data.backup

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Файл бэкапа (SPEC.md, «Данные»): всё, что человек записал, — дела, история,
 * помодоро, настройки и картинки-иконки. Свой формат, а не строки БД: схема
 * меняется с версиями приложения, а старый файл должен восстанавливаться.
 * [format] растёт при каждом несовместимом изменении; чтение старых версий —
 * в [BackupCodec].
 */
@Serializable
data class BackupFile(
    val app: String = APP,
    val format: Int = FORMAT,
    val exportedAtMs: Long,
    val activities: List<BackupActivity>,
    val sessions: List<BackupSession>,
    val pomodoro: List<BackupSegment>,
    val settings: List<BackupSetting>,
    val icons: List<BackupIcon>,
    /** Язык приложения (тег вроде «ru»); null — как в телефоне. Хранится не в настройках, а в системе (AppCompat). */
    val language: String? = null,
) {
    companion object {
        const val APP = "timespan"
        /** 2 — иконки пака (iconType PACK): прежняя версия приложения скажет «файл из более новой версии», а не «испорчен». */
        const val FORMAT = 2
    }
}

@Serializable
data class BackupActivity(
    val id: Long,
    val name: String,
    /** EMOJI / STICKER / PHOTO / PACK. */
    val iconType: String,
    /** Эмодзи, ключ иконки пака или имя файла картинки (сама картинка — в [BackupFile.icons]). */
    val iconValue: String,
    val colorKey: String,
    val sortOrder: Int,
    /** NORMAL / FREEDOM. */
    val kind: String,
    val isSleep: Boolean,
    val needsSupport: Boolean,
    /** «Серия». В файле поле зовётся blocksApps — как колонка в БД: старые бэкапы и старые версии читают его как раньше. */
    @SerialName("blocksApps") val tracksStreak: Boolean,
    val isArchived: Boolean,
    val createdAtMs: Long,
)

@Serializable
data class BackupSession(
    val id: Long,
    val activityId: Long,
    val startMs: Long,
    val endMs: Long?,
    val zoneId: String,
    val logicalDay: Long,
)

@Serializable
data class BackupSegment(
    val id: Long,
    val runStartMs: Long,
    val phase: String,
    val cycle: Int,
    val startMs: Long,
    val lengthMs: Long,
    val pausedMs: Long,
    val pausedAtMs: Long?,
    val endMs: Long?,
    val status: String,
    val closesRun: Boolean,
)

/** Одна настройка: имя ключа, тип и значение строкой. */
@Serializable
data class BackupSetting(val key: String, val type: String, val value: String) {
    companion object {
        const val BOOLEAN = "boolean"
        const val INT = "int"
        const val STRING = "string"
    }
}

/** Картинка-иконка: имя файла и содержимое в Base64. */
@Serializable
data class BackupIcon(val fileName: String, val base64: String)
