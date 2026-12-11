package app.planner.data

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class FolderSnapshot(val folder: NoteFolderEntity, val childFolderIds: List<Long>, val noteIds: List<Long>)

/** Заметки и папки. Удаление возвращает копию, чтобы его можно было отменить кнопкой Undo. */
class NoteRepo(private val c: Context) {
    private val dao = AppDb.get(c).notes()

    fun observeNotes() = dao.observeNotes()
    fun observeFolders() = dao.observeFolders()

    suspend fun save(n: NoteEntity): Long = dao.put(n)

    suspend fun delete(id: Long): NoteEntity? {
        val n = dao.note(id) ?: return null
        dao.delete(id)
        return n
    }

    suspend fun restore(n: NoteEntity) { dao.put(n) }

    suspend fun saveFolder(f: NoteFolderEntity): Long = dao.putFolder(f)

    /**
     * Удалить папку. Всё, что в ней лежало (вложенные папки и заметки), не удаляется,
     * а поднимается на уровень выше — как при удалении папки в проводнике, если оставить содержимое.
     */
    suspend fun deleteFolder(id: Long): FolderSnapshot? {
        val f = dao.folder(id) ?: return null
        val kids = dao.childFolderIds(id)
        val ids = dao.idsIn(id)
        if (kids.isNotEmpty()) dao.setFolderParent(kids, f.parentId)
        if (ids.isNotEmpty()) dao.moveTo(ids, f.parentId)
        dao.deleteFolder(id)
        return FolderSnapshot(f, kids, ids)
    }

    suspend fun restoreFolder(s: FolderSnapshot) {
        dao.putFolder(s.folder)
        if (s.childFolderIds.isNotEmpty()) dao.setFolderParent(s.childFolderIds, s.folder.id)
        if (s.noteIds.isNotEmpty()) dao.moveTo(s.noteIds, s.folder.id)
    }

    /** Сохранить изменённую папку целиком (название, цвет, место). Для отмены — вызвать с прежней копией. */
    suspend fun updateFolder(f: NoteFolderEntity) { dao.putFolder(f) }

    // ---------- Фото и видео ----------

    fun observeMedia() = dao.observeMedia()

    /** Сохранить заметку вместе с вложениями: лишние строки убираются, новые (id = 0) добавляются. */
    suspend fun saveWithMedia(n: NoteEntity, media: List<MediaEntity>): Long {
        val id = dao.put(n)
        val keep = media.filter { it.id != 0L }.map { it.id }
        for (m in dao.mediaOf(id)) if (m.id !in keep) dao.deleteMedia(m.id)
        for (m in media) if (m.id == 0L) dao.putMedia(m.copy(noteId = id))
        return id
    }

    /** Вернуть вложения заметки в прежнее состояние (Undo). */
    suspend fun restoreMedia(noteId: Long, media: List<MediaEntity>) {
        dao.deleteMediaOf(noteId)
        dao.putMediaList(media.map { it.copy(noteId = noteId) })
    }

    suspend fun deleteNoteAndMedia(id: Long) {
        dao.delete(id)
        dao.deleteMediaOf(id)
    }

    /**
     * Копирует выбранный файл в закрытую папку приложения: выданная системой ссылка временная,
     * а файл должен остаться, даже если оригинал удалят из галереи.
     */
    suspend fun importMedia(uri: Uri): MediaEntity? = withContext(Dispatchers.IO) {
        val type = c.contentResolver.getType(uri) ?: ""
        val video = type.startsWith("video")
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: if (video) "mp4" else "jpg"
        val dir = File(c.filesDir, "media").apply { mkdirs() }
        val f = File(dir, UUID.randomUUID().toString() + "." + ext)
        try {
            val input = c.contentResolver.openInputStream(uri) ?: return@withContext null
            input.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        } catch (e: Exception) {
            f.delete()
            return@withContext null
        }
        MediaThumbs.load(f.absolutePath, video)   // сразу готовим превью, чтобы список открывался быстро
        MediaEntity(noteId = 0, path = f.absolutePath, video = video, addedAt = System.currentTimeMillis())
    }

    /** Записать готовый текст в файл, который человек выбрал в системном окне сохранения. */
    suspend fun writeText(uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
        try {
            c.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
        } catch (e: Exception) {
            false
        }
    }

    /** Уборка при запуске: вложения удалённых заметок и файлы, на которые никто не ссылается. */
    suspend fun cleanup() = withContext(Dispatchers.IO) {
        dao.deleteOrphanMedia()
        val used = dao.allMedia().flatMap { listOf(it.path, it.path + ".t.jpg") }.toSet()
        File(c.filesDir, "media").listFiles()?.forEach { if (it.absolutePath !in used) it.delete() }
    }
}
