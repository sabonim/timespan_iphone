package com.sabonim.timespan.platform.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.sabonim.timespan.platform.system.topViewController
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.darwin.NSObject

/**
 * UIDocumentPickerViewController с asCopy в обе стороны (developer.apple.com/documentation/uikit/
 * uidocumentpickerviewcontroller и …/uidocumentpickerdelegate, прочитано 24.12.2026): при сохранении
 * система сама копирует готовый файл туда, куда укажет человек, при открытии — отдаёт временную копию.
 * Чужих файлов приложение не трогает, поэтому security-scoped доступ не нужен.
 */
@Composable
actual fun rememberBackupPicker(): BackupPicker = remember { IosBackupPicker() }

private class IosBackupPicker : BackupPicker {
    // Делегат окна iOS держит слабо — держим его сами, пока жив экран
    private var delegate: BackupPickerDelegate? = null

    override fun save(path: Path, onDone: (Boolean) -> Unit): Boolean =
        present(
            UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(path.toString())), asCopy = true),
            BackupPickerDelegate { onDone(it != null) },
        )

    /**
     * Любые файлы, а не только .json: облака не всегда знают тип (как на Android), проверяет сам бэкап.
     * UTType.data — любой файл, но не папка (developer.apple.com/documentation/uniformtypeidentifiers).
     */
    override fun open(onPicked: (Path) -> Unit): Boolean =
        present(
            UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeData), asCopy = true),
            BackupPickerDelegate { url -> url?.path?.let { onPicked(it.toPath()) } },
        )

    private fun present(picker: UIDocumentPickerViewController, answer: BackupPickerDelegate): Boolean {
        val top = topViewController() ?: return false
        delegate = answer
        picker.delegate = answer
        top.presentViewController(picker, animated = true, completion = null)
        return true
    }
}

/** [onAnswer] — адрес файла или null, если окно закрыли без выбора. */
private class BackupPickerDelegate(private val onAnswer: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        onAnswer(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onAnswer(null)
    }
}
