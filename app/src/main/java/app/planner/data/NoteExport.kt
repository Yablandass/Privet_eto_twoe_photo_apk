package app.planner.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.planner.logic.Rich
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Заметка вместе с названием папки и вложениями — всё, что нужно для экспорта. */
class ExportNote(val note: NoteEntity, val folder: String?, val media: List<MediaEntity>)

/** Экспорт заметок в обычный текст и в одну HTML-страницу. Работает без интернета. */
object NoteExport {
    private fun stamp(ms: Long): String = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru")).format(Date(ms))

    fun txt(list: List<ExportNote>): String = buildString {
        list.forEachIndexed { i, e ->
            if (i > 0) append("\n\n==============================\n\n")
            append(e.note.title.ifBlank { "Без названия" }).append('\n')
            val meta = listOfNotNull(e.folder?.let { "Папка: $it" }, "Изменено: " + stamp(e.note.updatedAt)).joinToString(" · ")
            append(meta).append("\n\n")
            append(e.note.body)
            if (e.media.isNotEmpty()) {
                val photos = e.media.count { !it.video }
                val videos = e.media.count { it.video }
                append("\n\n[Вложения: фото — $photos, видео — $videos. В текстовый файл они не входят.]")
            }
        }
        append('\n')
    }

    private fun esc(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Фото уменьшается до 1280 пикселей и встраивается в страницу, чтобы файл открывался сам по себе. */
    private fun imageData(path: String): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1280 || bounds.outHeight / (sample * 2) >= 1280) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
        bmp.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    suspend fun html(list: List<ExportNote>): String = withContext(Dispatchers.IO) {
        buildString {
            append("<!DOCTYPE html><html lang=\"ru\"><head><meta charset=\"utf-8\">")
            append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>Заметки</title><style>")
            append("body{font-family:sans-serif;max-width:720px;margin:24px auto;padding:0 16px;line-height:1.5;color:#222}")
            append("article{border-bottom:1px solid #ccc;padding-bottom:24px;margin-bottom:24px}")
            append(".meta{color:#777;font-size:13px}img{max-width:100%;border-radius:10px;margin:8px 0;display:block}")
            append("p{margin:4px 0}.done{color:#888;text-decoration:line-through}")
            append("</style></head><body>")
            for (e in list) {
                append("<article><h1>").append(esc(e.note.title.ifBlank { "Без названия" })).append("</h1>")
                val meta = listOfNotNull(e.folder?.let { "Папка: " + esc(it) }, "Изменено: " + stamp(e.note.updatedAt)).joinToString(" · ")
                append("<div class=\"meta\">").append(meta).append("</div>")
                val body = e.note.body
                val spans = Rich.parse(e.note.spans)
                var off = 0
                for (line in body.split("\n")) {
                    val ls = off
                    val le = ls + line.length
                    off = le + 1
                    val isHeading = line.isNotEmpty() && spans.any { it.type == 'h' && it.start <= ls && it.end >= le }
                    when {
                        line.isEmpty() -> append("<br>")
                        line.startsWith("☐ ") -> append("<p>☐ ").append(Rich.htmlRange(body, spans, ls + 2, le)).append("</p>")
                        line.startsWith("☑ ") -> append("<p class=\"done\">☑ ").append(Rich.htmlRange(body, spans, ls + 2, le)).append("</p>")
                        line.startsWith("• ") -> append("<p>• ").append(Rich.htmlRange(body, spans, ls + 2, le)).append("</p>")
                        isHeading -> append("<h2>").append(Rich.htmlRange(body, spans, ls, le, headingAsBold = false)).append("</h2>")
                        else -> append("<p>").append(Rich.htmlRange(body, spans, ls, le)).append("</p>")
                    }
                }
                var videos = 0
                for (m in e.media) {
                    if (m.video) { videos++; continue }
                    imageData(m.path)?.let { append("<img src=\"").append(it).append("\" alt=\"\">") }
                }
                if (videos > 0) append("<p class=\"meta\">Видео в заметке: $videos (в страницу не входят).</p>")
                append("</article>")
            }
            append("</body></html>")
        }
    }
}
