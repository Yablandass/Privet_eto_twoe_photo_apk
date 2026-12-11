@file:OptIn(ExperimentalMaterial3Api::class)

package app.planner.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.AppViewModel
import app.planner.data.ExportNote
import app.planner.data.MediaEntity
import app.planner.data.NoteEntity
import app.planner.data.NoteExport
import app.planner.data.NoteFolderEntity
import app.planner.data.NoteRepo
import app.planner.logic.EventColors
import app.planner.logic.Rich
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val STAMP = SimpleDateFormat("dd.MM HH:mm", Locale("ru"))

// ---------- Дерево папок ----------

/** Все папки внутри [id] на любой глубине (сама папка не входит). */
private fun descendants(folders: List<NoteFolderEntity>, id: Long): Set<Long> {
    val out = HashSet<Long>()
    val queue = ArrayDeque<Long>()
    queue.add(id)
    while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        for (f in folders) if (f.parentId == cur && out.add(f.id)) queue.add(f.id)
    }
    return out
}

/** Цепочка папок от корня до [id]: «Яблоко → Семечки». Защита от зацикливания — не больше 30 шагов. */
private fun pathOf(folders: List<NoteFolderEntity>, id: Long): List<NoteFolderEntity> {
    val out = ArrayList<NoteFolderEntity>()
    var cur = id
    var guard = 0
    while (cur != 0L && guard++ < 30) {
        val f = folders.firstOrNull { it.id == cur } ?: break
        out.add(0, f)
        cur = f.parentId
    }
    return out
}

private fun pathText(folders: List<NoteFolderEntity>, id: Long): String =
    pathOf(folders, id).joinToString(" / ") { it.name }

/** Дерево папок «в строку» для выбора: сама папка и глубина вложенности. */
private fun flatten(folders: List<NoteFolderEntity>, parent: Long = 0L, depth: Int = 0): List<Pair<NoteFolderEntity, Int>> {
    if (depth > 30) return emptyList()
    val out = ArrayList<Pair<NoteFolderEntity, Int>>()
    for (f in folders.filter { it.parentId == parent }.sortedBy { it.name.lowercase() }) {
        out.add(f to depth)
        out.addAll(flatten(folders, f.id, depth + 1))
    }
    return out
}

/** Заметки: папки как в проводнике, закрепление, цвет, поиск, форматирование, фото и видео. */
@Composable
fun NotesScreen(app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit, onLists: () -> Unit = {}) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext
    val repo = remember { NoteRepo(ctx) }
    val scope = rememberCoroutineScope()

    val notesFlow = remember { repo.observeNotes() }
    val notes by notesFlow.collectAsStateWithLifecycle(emptyList())
    val foldersFlow = remember { repo.observeFolders() }
    val folders by foldersFlow.collectAsStateWithLifecycle(emptyList())

    val mediaFlow = remember { repo.observeMedia() }
    val allMedia by mediaFlow.collectAsStateWithLifecycle(emptyList())
    val mediaByNote = remember(allMedia) { allMedia.groupBy { it.noteId } }
    var viewer by remember { mutableStateOf<MediaEntity?>(null) }   // фото/видео на весь экран

    // Экспорт: что выгружаем и в каком формате; файл выбирается в системном окне сохранения
    var exportAsk by remember { mutableStateOf<List<ExportNote>?>(null) }
    var exportPending by remember { mutableStateOf<List<ExportNote>>(emptyList()) }
    fun pack(n: NoteEntity) = ExportNote(n, if (n.folderId == 0L) null else pathText(folders, n.folderId), mediaByNote[n.id] ?: emptyList())
    val txtSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val ok = repo.writeText(uri, NoteExport.txt(exportPending))
            Toast.makeText(ctx, if (ok) "Файл сохранён" else "Не удалось сохранить файл", Toast.LENGTH_SHORT).show()
        }
    }
    val htmlSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        if (uri != null) scope.launch {
            val ok = repo.writeText(uri, NoteExport.html(exportPending))
            Toast.makeText(ctx, if (ok) "Файл сохранён" else "Не удалось сохранить файл", Toast.LENGTH_SHORT).show()
        }
    }
    fun fileName(list: List<ExportNote>): String =
        if (list.size == 1) list[0].note.title.trim().ifEmpty { "Заметка" }.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").take(40).ifBlank { "Заметка" }
        else "Заметки"

    var query by remember { mutableStateOf("") }
    var current by remember { mutableLongStateOf(0L) }          // открытая папка, 0 — корень
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var viewingId by remember { mutableStateOf<Long?>(null) }   // открыт режим чтения
    // Окно папки: null — закрыто; NoteFolderEntity(id = 0) — новая; иначе правка названия и цвета
    var folderDialog by remember { mutableStateOf<NoteFolderEntity?>(null) }
    var moveDialog by remember { mutableStateOf<NoteFolderEntity?>(null) }

    if (creating || editing != null) {
        NoteEditor(
            initial = editing,
            initialMedia = mediaByNote[editing?.id ?: -1L] ?: emptyList(),
            onImport = { uri -> repo.importMedia(uri) },
            defaultFolder = current,   // новая заметка создаётся в открытой папке
            folders = folders,
            onClose = { creating = false; editing = null },
            onSave = { n, media ->
                val old = editing
                val oldMedia = if (old == null) emptyList() else (mediaByNote[old.id] ?: emptyList())
                creating = false; editing = null
                scope.launch {
                    val id = repo.saveWithMedia(n, media)
                    if (old == null) app.pushUndo { repo.deleteNoteAndMedia(id) }
                    else app.pushUndo { repo.restore(old); repo.restoreMedia(old.id, oldMedia) }
                    viewingId = id
                    Toast.makeText(ctx, "Сохранено ✓", Toast.LENGTH_SHORT).show()
                }
            },
            onDelete = { n ->
                creating = false; editing = null
                scope.launch {
                    val gone = repo.delete(n.id)
                    if (gone != null) app.pushUndo { repo.restore(gone) }
                }
            }
        )
        return
    }

    exportAsk?.let { list ->
        AlertDialog(
            onDismissRequest = { exportAsk = null },
            title = { Text("Экспорт") },
            text = {
                Text(
                    "Выбери формат. Потом откроется окно, где нужно выбрать место для файла. " +
                        "Фото попадут только в HTML, видео в файлы не входят."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    exportPending = list; exportAsk = null
                    htmlSaver.launch(fileName(list) + ".html")
                }) { Text("Страница (.html)", color = c.accent) }
            },
            dismissButton = {
                TextButton(onClick = {
                    exportPending = list; exportAsk = null
                    txtSaver.launch(fileName(list) + ".txt")
                }) { Text("Текст (.txt)", color = c.accent) }
            }
        )
    }

    val viewing = notes.firstOrNull { it.id == viewingId }
    if (viewing != null) {
        BackHandler { viewingId = null }
        viewer?.let { MediaViewer(it) { viewer = null } }
        NoteView(
            viewing, if (viewing.folderId == 0L) null else pathText(folders, viewing.folderId),
            media = mediaByNote[viewing.id] ?: emptyList(), onOpenMedia = { viewer = it },
            onBack = { viewingId = null },
            onEdit = { editing = viewing; viewingId = null },
            onExport = { exportAsk = listOf(pack(viewing)) },
            onCopy = {
                copyRich(ctx, viewing.title, viewing.body, Rich.parse(viewing.spans))
                Toast.makeText(ctx, "Скопировано", Toast.LENGTH_SHORT).show()
            },
            // Галочка сохраняется сразу; время изменения не трогаем, чтобы заметка не прыгала по списку
            onToggleLine = { i -> scope.launch { repo.save(viewing.copy(body = toggleCheck(viewing.body, i))) } }
        )
        return
    }

    val q = query.trim()
    val searching = q.isNotEmpty()
    val curFolder = folders.firstOrNull { it.id == current }
    val parentOfCurrent = curFolder?.parentId ?: 0L
    val subFolders = if (searching) emptyList() else folders.filter { it.parentId == current }.sortedBy { it.name.lowercase() }
    val shown = if (searching) notes.filter { it.title.contains(q, ignoreCase = true) || it.body.contains(q, ignoreCase = true) }
    else notes.filter { it.folderId == current }
    val notesByFolder = remember(notes) { notes.groupBy { it.folderId } }

    // Назад из папки — на уровень выше, как в проводнике
    BackHandler(enabled = current != 0L && !searching) { current = parentOfCurrent }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(
            if (current == 0L || curFolder == null) "Заметки" else curFolder.name,
            { if (current != 0L && curFolder != null) current = parentOfCurrent else onBack() },
            onHome
        )
        OutlinedTextField(
            query, { query = it }, singleLine = true, placeholder = { Text("Поиск по всем заметкам") },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 0.dp)
        )
        // Путь «Заметки › Яблоко › Семечки»: каждое звено нажимается
        if (!searching && current != 0L) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { current = 0L }) { Text("Заметки", color = c.accent) }
                pathOf(folders, current).forEach { f ->
                    Text("›", color = c.text.copy(alpha = .6f))
                    TextButton(onClick = { current = f.id }) { Text(f.name, color = c.accent) }
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!searching) {
                TextButton(onClick = { folderDialog = NoteFolderEntity(name = "", parentId = current) }) {
                    Text("+ Папка", color = c.accent)
                }
            }
            TextButton(onClick = onLists) { Text("☑ Списки", color = c.accent) }
            TextButton(onClick = { exportAsk = shown.map { pack(it) } }, enabled = shown.isNotEmpty()) {
                Text("Экспорт (${shown.size})", color = c.accent)
            }
        }
        Button(
            onClick = { creating = true },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
        ) { Text("+ Новая заметка") }

        if (subFolders.isEmpty() && shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        searching -> "Ничего не найдено."
                        current != 0L -> "В этой папке пока пусто."
                        else -> "Заметок пока нет. Нажми «+ Новая заметка»."
                    },
                    color = c.text.copy(alpha = .7f)
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp)) {
                items(subFolders, key = { "f" + it.id }) { f ->
                    FolderRow(
                        f, folders.count { it.parentId == f.id }, notesByFolder[f.id]?.size ?: 0,
                        onOpen = { current = f.id },
                        onEdit = { folderDialog = f },
                        onMove = { moveDialog = f },
                        onDelete = {
                            scope.launch {
                                val snap = repo.deleteFolder(f.id)
                                if (snap != null) app.pushUndo { repo.restoreFolder(snap) }
                            }
                        }
                    )
                }
                items(shown, key = { "n" + it.id }) { n ->
                    NoteCard(
                        n, if (searching && n.folderId != 0L) pathText(folders, n.folderId) else null,
                        mediaByNote[n.id] ?: emptyList(),
                        onOpen = { viewingId = n.id },
                        onEdit = { editing = n },
                        onPin = {
                            scope.launch {
                                repo.save(n.copy(pinned = !n.pinned))
                                app.pushUndo { repo.restore(n) }
                            }
                        },
                        onDelete = {
                            scope.launch {
                                val gone = repo.delete(n.id)
                                if (gone != null) app.pushUndo { repo.restore(gone) }
                            }
                        }
                    )
                }
            }
        }
    }

    folderDialog?.let { f ->
        var name by remember(f) { mutableStateOf(f.name) }
        var color by remember(f) { mutableIntStateOf(f.colorIdx) }
        AlertDialog(
            onDismissRequest = { folderDialog = null },
            title = { Text(if (f.id == 0L) "Новая папка" else "Изменить папку") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                    Text("Цвет")
                    ColorRow(color) { color = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    if (n.isEmpty()) return@TextButton
                    folderDialog = null
                    scope.launch {
                        if (f.id == 0L) {
                            val id = repo.saveFolder(NoteFolderEntity(name = n, parentId = f.parentId, colorIdx = color))
                            app.pushUndo { repo.deleteFolder(id) }
                        } else {
                            repo.updateFolder(f.copy(name = n, colorIdx = color))
                            app.pushUndo { repo.updateFolder(f) }
                        }
                    }
                }) { Text("Готово", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { folderDialog = null }) { Text("Отмена") } }
        )
    }

    moveDialog?.let { f ->
        FolderPickDialog(
            title = "Переместить «${f.name}»", folders = folders, excluded = descendants(folders, f.id) + f.id,
            selected = f.parentId, rootLabel = "Заметки (корень)",
            onPick = { target ->
                moveDialog = null
                if (target != f.parentId) scope.launch {
                    repo.updateFolder(f.copy(parentId = target))
                    app.pushUndo { repo.updateFolder(f) }
                }
            },
            onDismiss = { moveDialog = null }
        )
    }
}

/** Ряд цветов: «нет» и шесть цветов. */
@Composable
private fun ColorRow(selected: Int, onPick: (Int) -> Unit) {
    val c = LocalPanel.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).border(if (selected == -1) 3.dp else 1.dp, c.text.copy(alpha = if (selected == -1) 1f else .4f), CircleShape)
                .clickable { onPick(-1) },
            contentAlignment = Alignment.Center
        ) { Text("–", color = c.text) }
        EventColors.list.indices.forEach { i ->
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Color(EventColors.list[i]))
                    .border(if (selected == i) 3.dp else 0.dp, c.text, CircleShape)
                    .clickable { onPick(i) }
            )
        }
    }
}

/** Выбор папки из дерева. Исключённые папки не показываются (нельзя переместить папку саму в себя). */
@Composable
private fun FolderPickDialog(
    title: String, folders: List<NoteFolderEntity>, excluded: Set<Long>, selected: Long, rootLabel: String,
    onPick: (Long) -> Unit, onDismiss: () -> Unit
) {
    val c = LocalPanel.current
    val rows = flatten(folders).filter { it.first.id !in excluded }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().clickable { onPick(0L) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected == 0L, { onPick(0L) })
                    Text(rootLabel)
                }
                rows.forEach { (f, depth) ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = (depth * 18).dp).clickable { onPick(f.id) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected == f.id, { onPick(f.id) })
                        Text("📁 " + f.name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть", color = c.accent) } }
    )
}

@Composable
private fun FolderRow(
    f: NoteFolderEntity, subCount: Int, noteCount: Int,
    onOpen: () -> Unit, onEdit: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit
) {
    val c = LocalPanel.current
    val bg = if (f.colorIdx >= 0) Color(EventColors.list[f.colorIdx]).copy(alpha = 0.35f).compositeOver(c.surface) else c.surface
    var menu by remember { mutableStateOf(false) }
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onOpen),
        color = bg, shape = RoundedCornerShape(14.dp)
    ) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("📁", fontSize = 24.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(f.name, color = c.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("папок: $subCount · заметок: $noteCount", color = c.text.copy(alpha = .65f), fontSize = 12.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = c.text, fontSize = 20.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Изменить (название, цвет)") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Переместить…") }, onClick = { menu = false; onMove() })
                    DropdownMenuItem(text = { Text("Удалить папку") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun NoteCard(
    n: NoteEntity, folderPath: String?, media: List<MediaEntity>,
    onOpen: () -> Unit, onEdit: () -> Unit, onPin: () -> Unit, onDelete: () -> Unit
) {
    val c = LocalPanel.current
    val bg = if (n.colorIdx >= 0) Color(EventColors.list[n.colorIdx]).copy(alpha = 0.28f).compositeOver(c.surface) else c.surface
    var menu by remember { mutableStateOf(false) }
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onOpen),
        color = bg, shape = RoundedCornerShape(14.dp)
    ) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                if (media.isNotEmpty()) {
                    // Крупное превью первого фото или видео
                    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        MediaThumb(media.first(), Modifier.fillMaxWidth().height(150.dp), onClick = onOpen)
                        if (media.size > 1) {
                            Text(
                                "+${media.size - 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                                    .background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    (if (n.pinned) "📎 " else "") + n.title.ifBlank { "Без названия" },
                    color = c.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (n.body.isNotBlank()) {
                    Text(n.body, color = c.text.copy(alpha = .8f), fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                val meta = listOfNotNull(folderPath, STAMP.format(Date(n.updatedAt))).joinToString(" · ")
                Text(meta, color = c.text.copy(alpha = .6f), fontSize = 11.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = c.text, fontSize = 20.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Изменить") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text(if (n.pinned) "Открепить" else "Закрепить") }, onClick = { menu = false; onPin() })
                    DropdownMenuItem(text = { Text("Удалить") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

/** Редактор заметки с кнопкой «Сохранить». При выходе с несохранёнными изменениями спрашивает, что делать. */
@Composable
private fun NoteEditor(
    initial: NoteEntity?, initialMedia: List<MediaEntity>, onImport: suspend (android.net.Uri) -> MediaEntity?,
    defaultFolder: Long, folders: List<NoteFolderEntity>,
    onClose: () -> Unit, onSave: (NoteEntity, List<MediaEntity>) -> Unit, onDelete: (NoteEntity) -> Unit
) {
    val c = LocalPanel.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var body by remember { mutableStateOf(TextFieldValue(initial?.body ?: "")) }
    var spans by remember { mutableStateOf(Rich.parse(initial?.spans ?: "")) }
    val media = remember { mutableStateListOf<MediaEntity>().apply { addAll(initialMedia) } }
    var preview by remember { mutableStateOf<MediaEntity?>(null) }
    var folderId by remember { mutableLongStateOf(initial?.folderId ?: defaultFolder) }
    var color by remember { mutableIntStateOf(initial?.colorIdx ?: -1) }
    var pinned by remember { mutableStateOf(initial?.pinned ?: false) }
    var askLeave by remember { mutableStateOf(false) }
    var pickFolder by remember { mutableStateOf(false) }

    // Системный выбор фото и видео: отдельных разрешений не нужно
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        scope.launch {
            var n = 0
            for (u in uris) onImport(u)?.let { media.add(it); n++ }
            if (uris.isNotEmpty()) Toast.makeText(ctx, if (n > 0) "Добавлено: $n" else "Не удалось добавить файл", Toast.LENGTH_SHORT).show()
        }
    }

    val hasChanges = if (initial == null) {
        title.isNotBlank() || body.text.isNotBlank() || media.isNotEmpty()
    } else {
        title.trim() != initial.title || body.text != initial.body || Rich.encode(spans) != initial.spans ||
            folderId != initial.folderId || color != initial.colorIdx || pinned != initial.pinned ||
            media.map { it.id } != initialMedia.map { it.id }
    }

    fun save() {
        if (title.isBlank() && body.text.isBlank() && media.isEmpty()) {
            Toast.makeText(ctx, "Заметка пустая", Toast.LENGTH_SHORT).show()
            return
        }
        onSave(
            NoteEntity(
                id = initial?.id ?: 0L, title = title.trim(), body = body.text, folderId = folderId,
                pinned = pinned, colorIdx = color, updatedAt = System.currentTimeMillis(), spans = Rich.encode(spans)
            ),
            media.toList()
        )
    }

    fun leave() { if (hasChanges) askLeave = true else onClose() }

    // Любое изменение текста: двигаем форматирование вслед за текстом
    fun applyText(nv: TextFieldValue) {
        spans = Rich.adjust(body.text, nv.text, spans)
        body = nv
    }

    fun toggleStyle(type: Char) {
        val s = body.selection.min
        val e = body.selection.max
        if (s == e) {
            Toast.makeText(ctx, "Сначала выдели слово или фразу", Toast.LENGTH_SHORT).show()
            return
        }
        spans = Rich.toggle(spans, type, s, e)
    }

    BackHandler { leave() }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(if (initial == null) "Новая заметка" else "Изменить заметку", { leave() }, null)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(onClick = { save() }, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)) {
                Text("Сохранить")
            }
            Text(
                if (hasChanges) "● есть несохранённые изменения" else "✓ всё сохранено",
                color = c.text.copy(alpha = .7f), fontSize = 12.sp
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Заголовок") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            // Панель форматирования: подсвечена та кнопка, чей стиль уже есть у выделенного текста
            val selS = body.selection.min
            val selE = body.selection.max
            val (lineS, lineE) = currentLine(body.text, body.selection.start)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selS < selE && Rich.covered(spans, 'b', selS, selE), { toggleStyle('b') }, label = { Text("Ж") })
                FilterChip(selS < selE && Rich.covered(spans, 'i', selS, selE), { toggleStyle('i') }, label = { Text("К") })
                FilterChip(selS < selE && Rich.covered(spans, 'u', selS, selE), { toggleStyle('u') }, label = { Text("Ч") })
                FilterChip(selS < selE && Rich.covered(spans, 's', selS, selE), { toggleStyle('s') }, label = { Text("З") })
                FilterChip(
                    lineS < lineE && Rich.covered(spans, 'h', lineS, lineE),
                    {
                        if (lineS < lineE) spans = Rich.toggle(spans, 'h', lineS, lineE)
                        else Toast.makeText(ctx, "Сначала напиши строку", Toast.LENGTH_SHORT).show()
                    },
                    label = { Text("Заголовок") }
                )
                AssistChip(onClick = { applyText(toggleLinePrefix(body, BULLET)) }, label = { Text("• Список") })
                AssistChip(onClick = { applyText(toggleLinePrefix(body, BOX_OFF)) }, label = { Text("☐ Чек-лист") })
                AssistChip(onClick = {
                    copyRich(ctx, title, body.text, spans)
                    Toast.makeText(ctx, "Скопировано", Toast.LENGTH_SHORT).show()
                }, label = { Text("Копировать") })
            }
            Text("Ж — жирный, К — курсив, Ч — подчёркнутый, З — зачёркнутый. Сначала выдели текст.", color = c.text.copy(alpha = .55f), fontSize = 11.sp)
            OutlinedTextField(
                body, { applyText(smartEdit(body, it)) }, label = { Text("Текст") }, minLines = 8,
                visualTransformation = RichTransformation(spans), modifier = Modifier.fillMaxWidth()
            )

            Text("Фото и видео", color = c.accent, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                media.toList().forEach { m ->
                    Box {
                        MediaThumb(m, Modifier.size(130.dp), onClick = { preview = m })
                        TextButton(
                            onClick = { media.remove(m) },
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) { Text("✕", color = Color.White, fontSize = 18.sp) }
                    }
                }
            }
            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Добавить фото или видео", color = c.accent) }
            preview?.let { MediaViewer(it) { preview = null } }

            Text("Цвет", color = c.accent, fontWeight = FontWeight.Bold)
            ColorRow(color) { color = it }

            Text("Папка", color = c.accent, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { pickFolder = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (folderId == 0L) "Без папки" else "📁 " + pathText(folders, folderId), color = c.text)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Закрепить сверху", color = c.text, modifier = Modifier.weight(1f))
                Switch(pinned, { pinned = it })
            }

            Button(
                onClick = { save() }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text("Сохранить") }
            if (initial != null) {
                OutlinedButton(onClick = { onDelete(initial) }, modifier = Modifier.fillMaxWidth()) { Text("Удалить заметку", color = c.accent) }
            }
            Spacer(Modifier.height(80.dp))
        }
    }

    if (pickFolder) {
        FolderPickDialog(
            title = "В какую папку положить?", folders = folders, excluded = emptySet(), selected = folderId,
            rootLabel = "Без папки",
            onPick = { folderId = it; pickFolder = false },
            onDismiss = { pickFolder = false }
        )
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text("Сохранить изменения?") },
            text = { Text("В заметке есть несохранённые изменения.") },
            confirmButton = { TextButton(onClick = { askLeave = false; save() }) { Text("Сохранить", color = c.accent) } },
            dismissButton = {
                Row {
                    TextButton(onClick = { askLeave = false; onClose() }) { Text("Не сохранять") }
                    TextButton(onClick = { askLeave = false }) { Text("Продолжить") }
                }
            }
        )
    }
}
