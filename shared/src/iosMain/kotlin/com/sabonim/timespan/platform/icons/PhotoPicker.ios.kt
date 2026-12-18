package com.sabonim.timespan.platform.icons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.sabonim.timespan.platform.system.topViewController
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.IOException
import platform.Foundation.NSItemProvider
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.darwin.NSObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * PHPickerViewController — окно выбора фото iPhone: доступ к галерее не нужен, окно рисует
 * система поверх приложения (developer.apple.com/documentation/photosui/phpickerviewcontroller).
 * Выбранное фото отдаёт NSItemProvider — данные копируются асинхронно
 * (…/foundation/nsitemprovider/loaddatarepresentation(fortypeidentifier:completionhandler:)).
 * Прочитано 18.12.2026.
 */
@Composable
actual fun rememberPhotoPicker(onPicked: (PickedPhoto) -> Unit): () -> Boolean {
    val current by rememberUpdatedState(onPicked)
    // Делегат окна iOS держит слабо — держим его сами, пока жив экран
    val delegate = remember { PhotoPickerDelegate { provider -> current(PickedPhoto { provider.loadImageData() }) } }
    return remember(delegate) { { delegate.present() } }
}

private class PhotoPickerDelegate(private val onPicked: (NSItemProvider) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    fun present(): Boolean {
        val top = topViewController() ?: return false
        val config = PHPickerConfiguration()
        config.filter = PHPickerFilter.imagesFilter
        config.selectionLimit = 1
        val picker = PHPickerViewController(configuration = config)
        picker.delegate = this
        top.presentViewController(picker, animated = true, completion = null)
        return true
    }

    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        // Пусто — закрыли без выбора
        val result = didFinishPicking.firstOrNull() as? PHPickerResult ?: return
        onPicked(result.itemProvider)
    }
}

private suspend fun NSItemProvider.loadImageData(): ByteArray = suspendCancellableCoroutine { cont ->
    val progress = loadDataRepresentationForTypeIdentifier(IMAGE_TYPE) { data, error ->
        if (data != null) {
            cont.resume(data.toByteArray())
        } else {
            cont.resumeWithException(IOException("photo not loaded: ${error?.localizedDescription}"))
        }
    }
    cont.invokeOnCancellation { progress.cancel() }
}

/** UTType.image — любая картинка, в том числе HEIC с камеры iPhone. */
private const val IMAGE_TYPE = "public.image"
