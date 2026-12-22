package com.sabonim.timespan.platform.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.sabonim.timespan.platform.system.topViewController
import okio.Path.Companion.toPath
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.darwin.NSObject

/**
 * UIDocumentPickerViewController с asCopy: система отдаёт временную копию — «чтобы сохранить, перенесите
 * файл в папку приложения» (developer.apple.com/documentation/uikit/uidocumentpickerdelegate/
 * documentpicker(_:didpickdocumentsat:), прочитано 22.12.2026).
 */
@Composable
actual fun rememberAudioPicker(onPicked: (PickedAudio) -> Unit): () -> Boolean {
    val current by rememberUpdatedState(onPicked)
    // Делегат окна iOS держит слабо — держим его сами, пока жив экран
    val delegate = remember { AudioPickerDelegate { current(it) } }
    return remember(delegate) { { delegate.present() } }
}

private class AudioPickerDelegate(private val onPicked: (PickedAudio) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    fun present(): Boolean {
        val top = topViewController() ?: return false
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeAudio), asCopy = true)
        picker.delegate = this
        top.presentViewController(picker, animated = true, completion = null)
        return true
    }

    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
        val path = url.path ?: return
        onPicked(PickedAudio(path.toPath(), url.lastPathComponent.orEmpty()))
    }
}
