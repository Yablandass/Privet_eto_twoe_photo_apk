package app.planner.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import java.io.File

/**
 * Маленькие превью фото и видео лежат рядом с оригиналом (файл + ".t.jpg") и создаются один раз.
 * Так список заметок не достаёт кадр из видео при каждом показе — раньше из-за этого превью грузились долго.
 */
object MediaThumbs {
    const val THUMB_SIZE = 960

    fun thumbFile(path: String): File = File("$path.t.jpg")

    /** Картинка читается уменьшенной (inSampleSize), чтобы большие фото не съедали память. */
    fun decodeImage(path: String, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun decodeVideoFrame(path: String): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            r.getFrameAtTime(0)
        } catch (e: Exception) {
            null
        } finally {
            try { r.release() } catch (e: Exception) { }
        }
    }

    /** Загрузить превью; если файла превью ещё нет, создать его. Вызывать не из главного потока. */
    fun load(path: String, video: Boolean): Bitmap? {
        val tf = thumbFile(path)
        if (tf.exists()) {
            BitmapFactory.decodeFile(tf.absolutePath)?.let { return it }
        }
        val src = (if (video) decodeVideoFrame(path) else decodeImage(path, THUMB_SIZE)) ?: return null
        val scaled = if (maxOf(src.width, src.height) > THUMB_SIZE) {
            val k = THUMB_SIZE.toFloat() / maxOf(src.width, src.height)
            Bitmap.createScaledBitmap(src, (src.width * k).toInt().coerceAtLeast(1), (src.height * k).toInt().coerceAtLeast(1), true)
        } else src
        try {
            tf.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        } catch (e: Exception) {
            tf.delete()
        }
        return scaled
    }
}
