package app.planner.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.planner.data.MediaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Небольшая память для уже загруженных превью, чтобы список не мигал при прокрутке. */
private object ThumbCache : LruCache<String, ImageBitmap>(24)

/** Картинка уменьшается при чтении (inSampleSize), чтобы большие фото не съедали память. */
private fun decodeImage(path: String, maxDim: Int): Bitmap? {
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

@Composable
private fun rememberThumb(m: MediaEntity, maxDim: Int): ImageBitmap? {
    val key = m.path + "@" + maxDim
    val bmp by produceState<ImageBitmap?>(ThumbCache.get(key), key) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                val b = if (m.video) decodeVideoFrame(m.path) else decodeImage(m.path, maxDim)
                b?.asImageBitmap()?.also { ThumbCache.put(key, it) }
            }
        }
    }
    return bmp
}

/**
 * Превью фото или видео. [square] — квадрат/прямоугольник с обрезкой по краям (для списков);
 * иначе — во всю ширину с естественной пропорцией (для режима чтения).
 */
@Composable
fun MediaThumb(m: MediaEntity, modifier: Modifier = Modifier, square: Boolean = true, onClick: () -> Unit) {
    val bmp = rememberThumb(m, 1080)
    val shape = RoundedCornerShape(14.dp)
    val sized = if (!square && bmp != null) {
        modifier.fillMaxWidth().aspectRatio((bmp.width.toFloat() / bmp.height).coerceIn(0.6f, 2f))
    } else modifier
    Box(sized.clip(shape).background(Color(0x22000000)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (m.video) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(22.dp)) {
                    val p = Path().apply { moveTo(size.width * 0.2f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * 0.2f, size.height); close() }
                    drawPath(p, Color.White)
                }
            }
        }
    }
}

/** Просмотр на весь экран: фото или видео с кнопками управления. */
@Composable
fun MediaViewer(m: MediaEntity, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (m.video) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoPath(m.path)
                            val mc = MediaController(ctx)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setOnPreparedListener { start() }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.stopPlayback() }
                )
            } else {
                val bmp = rememberThumb(m, 2048)
                bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
                Text("✕", color = Color.White, fontSize = 24.sp)
            }
        }
    }
}
