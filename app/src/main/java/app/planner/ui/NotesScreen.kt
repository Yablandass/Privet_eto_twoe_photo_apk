package app.planner.ui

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
import android.widget.Toast
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.AppViewModel
import app.planner.data.MediaEntity
import app.planner.data.ExportNote
import app.planner.data.NoteExport
import app.planner.data.NoteEntity
import app.planner.data.NoteFolderEntity
import app.planner.data.NoteRepo
import app.planner.logic.EventColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ALL = -1L      // выбрано «Все заметки»
private const val NO_FOLDER = 0L // выбрано «Без папки»

private val STAMP = SimpleDateFormat("dd.MM HH:mm", Locale("ru"))

/** Заметки: список, папки, закрепление, цвет, поиск. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit) {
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
    fun pack(n: NoteEntity) = ExportNote(n, folders.firstOrNull { it.id == n.folderId }?.name, mediaByNote[n.id] ?: emptyList())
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
    var selected by remember { mutableLongStateOf(ALL) }
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var viewingId by remember { mutableStateOf<Long?>(null) }   // открыт режим чтения
    val clipboard = LocalClipboardManager.current
    // Окно папки: null — закрыто; NoteFolderEntity(id = 0) — новая; иначе переименование
    var folderDialog by remember { mutableStateOf<NoteFolderEntity?>(null) }

    if (creating || editing != null) {
        NoteEditor(
            initial = editing,
            initialMedia = mediaByNote[editing?.id ?: -1L] ?: emptyList(),
            onImport = { uri -> repo.importMedia(uri) },
            // Новая заметка создаётся сразу в выбранной папке
            defaultFolder = if (selected > 0) selected else 0L,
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
            viewing, folders.firstOrNull { it.id == viewing.folderId }?.name,
            media = mediaByNote[viewing.id] ?: emptyList(), onOpenMedia = { viewer = it },
            onBack = { viewingId = null },
            onEdit = { editing = viewing; viewingId = null },
            onExport = { exportAsk = listOf(pack(viewing)) },
            onCopy = {
                clipboard.setText(AnnotatedString(plainText(viewing.title + "\n\n" + viewing.body)))
                Toast.makeText(ctx, "Скопировано", Toast.LENGTH_SHORT).show()
            },
            // Галочка сохраняется сразу; время изменения не трогаем, чтобы заметка не прыгала по списку
            onToggleLine = { i -> scope.launch { repo.save(viewing.copy(body = toggleCheck(viewing.body, i))) } }
        )
        return
    }

    val q = query.trim()
    val shown = notes.filter { n ->
        (selected == ALL || n.folderId == selected) &&
            (q.isEmpty() || n.title.contains(q, ignoreCase = true) || n.body.contains(q, ignoreCase = true))
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Заметки", onBack, onHome)
        OutlinedTextField(
            query, { query = it }, singleLine = true, placeholder = { Text("Поиск по заметкам") },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 0.dp)
        )
        // Папки
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp, 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected == ALL, { selected = ALL }, label = { Text("Все") })
            FilterChip(selected == NO_FOLDER, { selected = NO_FOLDER }, label = { Text("Без папки") })
            folders.forEach { f -> FilterChip(selected == f.id, { selected = f.id }, label = { Text(f.name) }) }
            AssistChip(onClick = { folderDialog = NoteFolderEntity(name = "") }, label = { Text("+ Папка") })
        }
        val cur = folders.firstOrNull { it.id == selected }
        if (cur != null) {
            Row(Modifier.padding(horizontal = 12.dp)) {
                TextButton(onClick = { folderDialog = cur }) { Text("Переименовать папку", color = c.accent) }
                TextButton(onClick = {
                    selected = ALL
                    scope.launch {
                        val snap = repo.deleteFolder(cur.id)
                        if (snap != null) app.pushUndo { repo.restoreFolder(snap) }
                    }
                }) { Text("Удалить папку", color = c.accent) }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp)) {
            TextButton(onClick = { exportAsk = shown.map { pack(it) } }, enabled = shown.isNotEmpty()) {
                Text("Экспорт показанных заметок (${shown.size})", color = c.accent)
            }
        }
        Button(
            onClick = { creating = true },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
        ) { Text("+ Новая заметка") }

        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (notes.isEmpty()) "Заметок пока нет. Нажми «+ Новая заметка»."
                    else "Ничего не найдено.",
                    color = c.text.copy(alpha = .7f)
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp)) {
                items(shown, key = { it.id }) { n ->
                    NoteCard(
                        n, folders.firstOrNull { it.id == n.folderId }?.name, mediaByNote[n.id] ?: emptyList(),
                        onOpen = { viewingId = n.id },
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
        AlertDialog(
            onDismissRequest = { folderDialog = null },
            title = { Text(if (f.id == 0L) "Новая папка" else "Переименовать папку") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    if (n.isEmpty()) return@TextButton
                    folderDialog = null
                    scope.launch {
                        if (f.id == 0L) {
                            val id = repo.saveFolder(NoteFolderEntity(name = n))
                            selected = id
                            app.pushUndo { repo.deleteFolder(id) }
                        } else {
                            repo.renameFolder(f, n)
                            app.pushUndo { repo.saveFolder(f) }
                        }
                    }
                }) { Text("Готово", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { folderDialog = null }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun NoteCard(n: NoteEntity, folderName: String?, media: List<MediaEntity>, onOpen: () -> Unit, onPin: () -> Unit, onDelete: () -> Unit) {
    val c = LocalPanel.current
    val bg = if (n.colorIdx >= 0) Color(EventColors.argb(n.colorIdx)).copy(alpha = 0.28f).compositeOver(c.surface) else c.surface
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
                    (if (n.pinned) "★ " else "") + n.title.ifBlank { "Без названия" },
                    color = c.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (n.body.isNotBlank()) {
                    Text(plainText(n.body), color = c.text.copy(alpha = .8f), fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                val meta = listOfNotNull(folderName, STAMP.format(Date(n.updatedAt))).joinToString(" · ")
                Text(meta, color = c.text.copy(alpha = .6f), fontSize = 11.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = c.text, fontSize = 20.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(if (n.pinned) "Открепить" else "Закрепить") }, onClick = { menu = false; onPin() })
                    DropdownMenuItem(text = { Text("Удалить") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

/** Редактор заметки. Выход назад сохраняет изменения, если есть что сохранять. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditor(
    initial: NoteEntity?, initialMedia: List<MediaEntity>, onImport: suspend (android.net.Uri) -> MediaEntity?,
    defaultFolder: Long, folders: List<NoteFolderEntity>,
    onClose: () -> Unit, onSave: (NoteEntity, List<MediaEntity>) -> Unit, onDelete: (NoteEntity) -> Unit
) {
    val c = LocalPanel.current
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var body by remember { mutableStateOf(TextFieldValue(initial?.body ?: "")) }
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val media = remember { mutableStateListOf<MediaEntity>().apply { addAll(initialMedia) } }
    var preview by remember { mutableStateOf<MediaEntity?>(null) }
    // Системный выбор фото и видео: отдельных разрешений не нужно
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        scope.launch {
            var n = 0
            for (u in uris) onImport(u)?.let { media.add(it); n++ }
            if (uris.isNotEmpty()) Toast.makeText(ctx, if (n > 0) "Добавлено: $n" else "Не удалось добавить файл", Toast.LENGTH_SHORT).show()
        }
    }
    var folderId by remember { mutableLongStateOf(initial?.folderId ?: defaultFolder) }
    var color by remember { mutableIntStateOf(initial?.colorIdx ?: -1) }
    var pinned by remember { mutableStateOf(initial?.pinned ?: false) }

    fun finish() {
        val changed = initial == null || title != initial.title || body.text != initial.body ||
            folderId != initial.folderId || color != initial.colorIdx || pinned != initial.pinned ||
            media.map { it.id } != initialMedia.map { it.id }
        if (title.isBlank() && body.text.isBlank() && media.isEmpty()) { onClose(); return }   // пустую заметку не сохраняем
        if (!changed) { onClose(); return }
        onSave(
            NoteEntity(
                id = initial?.id ?: 0L, title = title.trim(), body = body.text, folderId = folderId,
                pinned = pinned, colorIdx = color, updatedAt = System.currentTimeMillis()
            ),
            media.toList()
        )
    }

    BackHandler { finish() }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(if (initial == null) "Новая заметка" else "Заметка", { finish() }, null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Заголовок") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            // Панель форматирования
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = { body = wrapSelection(body, "**") }, label = { Text("Ж жирный") })
                AssistChip(onClick = { body = wrapSelection(body, "*") }, label = { Text("К курсив") })
                AssistChip(onClick = { body = toggleLinePrefix(body, "# ") }, label = { Text("Заголовок") })
                AssistChip(onClick = { body = toggleLinePrefix(body, BULLET) }, label = { Text("• Список") })
                AssistChip(onClick = { body = toggleLinePrefix(body, BOX_OFF) }, label = { Text("☐ Чек-лист") })
                AssistChip(onClick = {
                    clipboard.setText(AnnotatedString(plainText(title + "\n\n" + body.text)))
                    Toast.makeText(ctx, "Скопировано", Toast.LENGTH_SHORT).show()
                }, label = { Text("Копировать") })
            }
            OutlinedTextField(
                body, { body = smartEdit(body, it) }, label = { Text("Текст") }, minLines = 8,
                modifier = Modifier.fillMaxWidth()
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
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).border(if (color == -1) 3.dp else 1.dp, c.text.copy(alpha = if (color == -1) 1f else .4f), CircleShape)
                        .clickable { color = -1 },
                    contentAlignment = Alignment.Center
                ) { Text("–", color = c.text) }
                EventColors.list.indices.forEach { i ->
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Color(EventColors.argb(i)))
                            .border(if (color == i) 3.dp else 0.dp, c.text, CircleShape)
                            .clickable { color = i }
                    )
                }
            }

            Text("Папка", color = c.accent, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(folderId == 0L, { folderId = 0L }, label = { Text("Без папки") })
                folders.forEach { f -> FilterChip(folderId == f.id, { folderId = f.id }, label = { Text(f.name) }) }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Закрепить сверху", color = c.text, modifier = Modifier.weight(1f))
                Switch(pinned, { pinned = it })
            }

            if (initial != null) {
                OutlinedButton(onClick = { onDelete(initial) }, modifier = Modifier.fillMaxWidth()) { Text("Удалить заметку", color = c.accent) }
            }
            Spacer(Modifier.height(80.dp))
        }
    }
}
