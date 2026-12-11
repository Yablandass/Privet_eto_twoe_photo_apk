package app.planner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.AppViewModel
import app.planner.data.CheckItemEntity
import app.planner.data.CheckListEntity
import app.planner.data.ItemState
import app.planner.data.ListRepo
import kotlinx.coroutines.launch

private val GREEN = Color(0xFF4CAF50)
private val RED = Color(0xFFE5534B)

/** Списки (чек-листы). Шаг Л1: создание, пункты, три состояния, счётчик «3/15». */
@Composable
fun ListsScreen(app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext
    val repo = remember { ListRepo(ctx) }
    val scope = rememberCoroutineScope()
    val lists by remember { repo.observeLists() }.collectAsStateWithLifecycle(emptyList())
    val allItems by remember { repo.observeItems() }.collectAsStateWithLifecycle(emptyList())
    val byList = remember(allItems) { allItems.groupBy { it.listId } }

    var openId by remember { mutableStateOf<Long?>(null) }
    var creating by remember { mutableStateOf(false) }
    val open = lists.firstOrNull { it.id == openId }

    if (open != null) {
        BackHandler { openId = null }
        ListView(open, byList[open.id] ?: emptyList(), lists, repo, app, onBack = { openId = null }, onHome = onHome, onOpenOther = { openId = it })
        return
    }

    if (creating) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("Новый список") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    if (n.isEmpty()) return@TextButton
                    creating = false
                    scope.launch {
                        val id = repo.saveList(CheckListEntity(title = n))
                        app.pushUndo { repo.deleteList(id) }
                        openId = id
                    }
                }) { Text("Создать", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Отмена") } }
        )
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Списки", onBack, onHome)
        Button(
            onClick = { creating = true },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
        ) { Text("+ Новый список") }
        if (lists.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Списков пока нет. Нажми «+ Новый список».", color = c.text.copy(alpha = .7f))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp)) {
                items(lists, key = { it.id }) { l ->
                    val its = byList[l.id] ?: emptyList()
                    val done = its.count { it.state == ItemState.DONE }
                    Surface(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { openId = l.id },
                        color = c.surface, shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.title, color = c.text, fontWeight = FontWeight.Bold)
                                if (l.description.isNotBlank()) Text(l.description, color = c.text.copy(alpha = .7f), fontSize = 12.sp, maxLines = 1)
                            }
                            Text("$done/${its.size}", color = c.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListView(
    l: CheckListEntity, items: List<CheckItemEntity>, allLists: List<CheckListEntity>, repo: ListRepo, app: AppViewModel,
    onBack: () -> Unit, onHome: () -> Unit, onOpenOther: (Long) -> Unit
) {
    val c = LocalPanel.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    val done = items.count { it.state == ItemState.DONE }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var editItem by remember { mutableStateOf<CheckItemEntity?>(null) }
    var moveItem by remember { mutableStateOf<CheckItemEntity?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (renaming) {
        var t by remember { mutableStateOf(l.title) }
        var d by remember { mutableStateOf(l.description) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Название и описание") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(t, { t = it }, label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(d, { d = it }, label = { Text("Описание") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (t.isBlank()) return@TextButton
                    renaming = false
                    val old = l
                    scope.launch { repo.editList(l, t.trim(), d.trim()); app.pushUndo { repo.saveList(old) } }
                }) { Text("Сохранить", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Отмена") } }
        )
    }
    editItem?.let { it0 ->
        var t by remember(it0) { mutableStateOf(it0.text) }
        AlertDialog(
            onDismissRequest = { editItem = null },
            title = { Text("Изменить пункт") },
            text = { OutlinedTextField(t, { t = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (t.isBlank()) return@TextButton
                    editItem = null
                    scope.launch { repo.editItem(it0, t.trim()); app.pushUndo { repo.restoreItem(it0) } }
                }) { Text("Сохранить", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { editItem = null }) { Text("Отмена") } }
        )
    }
    moveItem?.let { it0 ->
        val others = allLists.filter { it.id != l.id }
        AlertDialog(
            onDismissRequest = { moveItem = null },
            title = { Text("Перенести в список") },
            text = {
                Column {
                    if (others.isEmpty()) Text("Других списков нет.")
                    others.forEach { o ->
                        TextButton(onClick = {
                            moveItem = null
                            scope.launch { repo.moveToList(it0, o.id); app.pushUndo { repo.restoreItem(it0) } }
                        }) { Text(o.title) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveItem = null }) { Text("Закрыть", color = c.accent) } }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить список?") },
            text = { Text("«${l.title}» и все его пункты будут удалены. Сразу после удаления это можно отменить.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { val snap = repo.deleteList(l.id); if (snap != null) app.pushUndo { repo.restoreList(snap) } }
                    onBack()
                }) { Text("Удалить", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } }
        )
    }

    fun add() {
        val t = text.trim()
        if (t.isEmpty()) return
        text = ""
        scope.launch { repo.addItem(l.id, t) }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(l.title, onBack, onHome)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Выполнено: $done/${items.size}", color = c.accent, fontWeight = FontWeight.Bold)
                if (l.description.isNotBlank()) Text(l.description, color = c.text.copy(alpha = .7f), fontSize = 12.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("Меню ⋮", color = c.accent) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Название и описание") }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(text = { Text("Дублировать список") }, onClick = {
                        menu = false
                        scope.launch { val id = repo.duplicate(l); app.pushUndo { repo.deleteList(id) }; onOpenOther(id) }
                    })
                    DropdownMenuItem(text = { Text("Очистить отметки «выполнено»") }, onClick = {
                        menu = false
                        scope.launch { val old = repo.clearDone(l.id); app.pushUndo { repo.putAll(old) } }
                    })
                    DropdownMenuItem(text = { Text("Сбросить список (всё как новое)") }, onClick = {
                        menu = false
                        scope.launch { val old = repo.resetAll(l.id); app.pushUndo { repo.putAll(old) } }
                    })
                    DropdownMenuItem(text = { Text("Удалить список") }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, placeholder = { Text("Новый пункт") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(onClick = { add() }, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)) { Text("+") }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 96.dp)) {
            itemsIndexed(items, key = { _, it -> it.id }) { idx, i ->
                ItemRow(
                    i,
                    onDone = { scope.launch { repo.toggleDone(i) } },
                    onCancel = { scope.launch { repo.toggleCancel(i) } },
                    onEdit = { editItem = i },
                    onUp = { scope.launch { val old = repo.move(items, idx, -1); if (old != null) app.pushUndo { repo.putAll(old) } } },
                    onDown = { scope.launch { val old = repo.move(items, idx, 1); if (old != null) app.pushUndo { repo.putAll(old) } } },
                    onMove = { moveItem = i },
                    onDelete = { scope.launch { repo.deleteItem(i); app.pushUndo { repo.restoreItem(i) } } }
                )
            }
        }
    }
}

/** Один пункт: круг слева (обычный / галочка / крестик), текст, красный крестик справа у обычного. */
@Composable
private fun ItemRow(
    i: CheckItemEntity, onDone: () -> Unit, onCancel: () -> Unit,
    onEdit: () -> Unit, onUp: () -> Unit, onDown: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val c = LocalPanel.current
    val normal = i.state == ItemState.NORMAL
    val done = i.state == ItemState.DONE
    val cancelled = i.state == ItemState.CANCELLED
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        // Слева: пустой круг → галочка (нажатие переключает); у отменённого — крестик (нажатие возвращает)
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable { if (cancelled) onCancel() else onDone() },
            contentAlignment = Alignment.Center
        ) {
            when {
                done -> Box(Modifier.size(26.dp).clip(CircleShape).background(GREEN), contentAlignment = Alignment.Center) { Text("✓", color = Color.White, fontSize = 16.sp) }
                cancelled -> Box(Modifier.size(26.dp).clip(CircleShape).background(RED), contentAlignment = Alignment.Center) { Text("✕", color = Color.White, fontSize = 14.sp) }
                else -> Box(Modifier.size(26.dp).clip(CircleShape).border(2.dp, c.text.copy(alpha = .5f), CircleShape))
            }
        }
        Text(
            i.text,
            color = when { done -> GREEN.copy(alpha = .8f); cancelled -> RED.copy(alpha = .8f); else -> c.text },
            fontSize = 18.sp,
            textDecoration = if (normal) null else TextDecoration.LineThrough,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
        )
        // Справа: красный крестик только у обычного пункта
        if (normal) {
            TextButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("✕", color = RED, fontSize = 20.sp) }
        } else Spacer(Modifier.width(40.dp))
        // Окончательное удаление — отдельное действие в меню пункта, чтобы не потерять данные случайно
        Box {
            TextButton(onClick = { menu = true }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("⋮", color = c.text, fontSize = 20.sp) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Изменить") }, onClick = { menu = false; onEdit() })
                DropdownMenuItem(text = { Text("Вверх") }, onClick = { menu = false; onUp() })
                DropdownMenuItem(text = { Text("Вниз") }, onClick = { menu = false; onDown() })
                DropdownMenuItem(text = { Text("В другой список…") }, onClick = { menu = false; onMove() })
                DropdownMenuItem(text = { Text("Удалить навсегда") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}
