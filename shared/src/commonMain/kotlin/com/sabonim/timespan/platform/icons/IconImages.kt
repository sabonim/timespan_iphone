package com.sabonim.timespan.platform.icons

import com.sabonim.timespan.data.files.IconStore
import com.sabonim.timespan.domain.icons.CropSquare
import com.sabonim.timespan.domain.model.ActivityIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Фото в окне обрезки: JPEG и размер в точках. */
class CropPhoto(val jpeg: ByteArray, val width: Int, val height: Int)

/**
 * Своя картинка для иконки дела (SPEC.md, «Иконки активностей») — фото из галереи
 * (стикера с клавиатуры на iPhone нет, PLAN.md, раздел 4). Кладёт в [IconStore]
 * уменьшенную копию. Как IconImages Android-версии; картинки читает и пишет [ImageCodec].
 *
 * Отличие: копия фото для обрезки только в памяти. На Android она лежала на диске, чтобы
 * окно обрезки вернулось после выгрузки процесса; iPhone выгруженное приложение
 * запускает заново, без прежнего экрана, — возвращать некуда.
 */
class IconImages(private val store: IconStore) {

    /** Фото для обрезки: повёрнуто как снято, не крупнее [PREVIEW_MAX]. */
    suspend fun openForCrop(read: suspend () -> ByteArray): CropPhoto {
        val data = read()
        return withContext(Dispatchers.Default) {
            val photo = ImageCodec.upright(data, PREVIEW_MAX)
            CropPhoto(photo.jpeg, photo.width, photo.height)
        }
    }

    /** Квадрат [crop] из [photo] — в файл иконки; круг рисует сама иконка. */
    suspend fun savePhoto(photo: CropPhoto, crop: CropSquare): ActivityIcon.Photo {
        val jpeg = withContext(Dispatchers.Default) {
            val side = crop.side.roundToInt().coerceIn(1, minOf(photo.width, photo.height))
            val left = crop.left.roundToInt().coerceIn(0, photo.width - side)
            val top = crop.top.roundToInt().coerceIn(0, photo.height - side)
            ImageCodec.cropSquare(photo.jpeg, left, top, side, OUTPUT_PX)
        }
        return ActivityIcon.Photo(store.write("jpg") { it.write(jpeg) })
    }

    /**
     * Своя картинка помодоро: целиком, не крупнее [PICTURE_MAX]. В JPEG, поэтому прозрачный фон
     * станет сплошным (на Android картинка с прозрачностью сохранялась в PNG).
     */
    suspend fun savePicture(read: suspend () -> ByteArray): String {
        val data = read()
        val jpeg = withContext(Dispatchers.Default) { ImageCodec.upright(data, PICTURE_MAX).jpeg }
        return store.write("jpg") { it.write(jpeg) }
    }

    private companion object {
        const val PICTURE_MAX = 1280

        const val PREVIEW_MAX = 2048

        /** Сторона файла иконки: самая крупная иконка (похвала) на плотном экране — около 500 точек. */
        const val OUTPUT_PX = 512
    }
}
