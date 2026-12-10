@file:OptIn(ExperimentalMaterial3Api::class)

package app.planner.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.AppViewModel
import app.planner.data.PresetEntity
import app.planner.data.PresetItemEntity
import app.planner.data.PresetRepo
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

private fun timeText(h: Int, m: Int) = "%02d:%02d".format(h, m)

/** Экран «Пресеты»: список распорядков, создание, правка, применение на день. */
@Composable
fun PresetsScreen(app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext
    val repo = remember { PresetRepo(ctx) }
    val scope = rememberCoroutineScope()

    val presetsFlow = remember { repo.observePresets() }
    val presets by presetsFlow.collectAsStateWithLifecycle(emptyList())
    val itemsFlow = remember { repo.observeItems() }
    val allItems by itemsFlow.collectAsStateWithLifecycle(emptyList())

    // Что сейчас открыто: список, редактор (новый или существующий) или окно применения
    var editing by remember { mutableStateOf<PresetEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf<PresetEntity?>(null) }

    if (creating || editing != null) {
        val p = editing
        PresetEditor(
            initialName = p?.name ?: "",
            initialItems = if (p == null) emptyList() else allItems.filter { it.presetId == p.id },
            onCancel = { creating = false; editing = null },
            onSave = { name, items ->
                val old = p
                val oldItems = if (p == null) emptyList() else allItems.filter { it.presetId == p.id }
                creating = false; editing = null
                scope.launch {
                    val id = repo.save(PresetEntity(id = old?.id ?: 0L, name = name), items)
                    if (old == null) app.pushUndo { repo.delete(id) }
                    else app.pushUndo { repo.save(old, oldItems) }
                }
            }
        )
        return
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Пресеты", onBack, onHome)
        Button(
            onClick = { creating = true },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
        ) { Text("+ Новый пресет") }

        if (presets.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Пресетов пока нет. Пресет — это набор задач со временем, например «Утро». " +
                        "Его можно одним нажатием применить на любой день.",
                    color = c.text.copy(alpha = .7f)
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp)) {
                items(presets) { p ->
                    val its = allItems.filter { it.presetId == p.id }.sortedBy { it.hour * 60 + it.minute }
                    var menu by remember { mutableStateOf(false) }
                    Surface(Modifier.fillMaxWidth().padding(vertical = 3.dp), color = c.surface, shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                Text(p.name, color = c.text, fontWeight = FontWeight.Bold)
                                val range = if (its.isEmpty()) "пока пустой"
                                else "${timeText(its.first().hour, its.first().minute)}–${timeText(its.last().hour, its.last().minute)} · задач: ${its.size}"
                                Text(range, color = c.text.copy(alpha = .65f), fontSize = 12.sp)
                            }
                            TextButton(onClick = { applying = p }, enabled = its.isNotEmpty()) { Text("Применить", color = c.accent) }
                            Box {
                                TextButton(onClick = { menu = true }) { Text("⋮", color = c.text, fontSize = 20.sp) }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Изменить") }, onClick = { menu = false; editing = p })
                                    DropdownMenuItem(text = { Text("Удалить") }, onClick = {
                                        menu = false
                                        scope.launch {
                                            val snap = repo.delete(p.id)
                                            if (snap != null) app.pushUndo { repo.restore(snap) }
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    applying?.let { p ->
        var offset by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { applying = null },
            title = { Text("Применить «${p.name}»") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("На какой день создать задачи из пресета?")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Сегодня", "Завтра", "Послезавтра").forEachIndexed { i, label ->
                            FilterChip(selected = offset == i, onClick = { offset = i }, label = { Text(label) })
                        }
                    }
                    Text(
                        "Создадутся обычные отдельные задачи. Если время сегодня уже прошло, такая задача будет пропущена. " +
                            "Позже можно изменить пресет, созданные задачи при этом не изменятся.",
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    applying = null
                    val day = LocalDate.now().toEpochDay() + offset
                    scope.launch {
                        val r = repo.apply(p.id, day) ?: return@launch
                        val msg = when {
                            r.created == 0 -> "Ничего не создано: время всех задач уже прошло"
                            r.skipped > 0 -> "Создано задач: ${r.created}. Пропущено (время прошло): ${r.skipped}"
                            else -> "Создано задач: ${r.created}"
                        }
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        if (r.created > 0) app.pushUndo { repo.removeRun(r.runId) }
                    }
                }) { Text("Применить", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { applying = null }) { Text("Отмена") } }
        )
    }
}

/** Редактор пресета: название и список задач со временем. */
@Composable
private fun PresetEditor(
    initialName: String, initialItems: List<PresetItemEntity>,
    onCancel: () -> Unit, onSave: (String, List<PresetItemEntity>) -> Unit
) {
    val c = LocalPanel.current
    var name by remember { mutableStateOf(initialName) }
    val items = remember { mutableStateListOf<PresetItemEntity>().apply { addAll(initialItems) } }
    var itemDialog by remember { mutableStateOf<Int?>(null) }   // -1 — новая задача, иначе номер в списке
    var error by remember { mutableStateOf<String?>(null) }

    // Системная кнопка «Назад» выходит из редактора без сохранения
    BackHandler { onCancel() }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(if (initialName.isEmpty() && initialItems.isEmpty()) "Новый пресет" else "Изменить пресет", onCancel, null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it; error = null }, label = { Text("Название (например, «Утро»)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Text("Задачи", color = c.accent, fontWeight = FontWeight.Bold)
            val sorted = items.withIndex().sortedBy { it.value.hour * 60 + it.value.minute }
            if (sorted.isEmpty()) Text("Пока ни одной задачи.", color = c.text.copy(alpha = .7f))
            sorted.forEach { (idx, item) ->
                Surface(Modifier.fillMaxWidth(), color = c.surface, shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(item.title, color = c.text, fontWeight = FontWeight.SemiBold)
                            val extra = buildList {
                                add(timeText(item.hour, item.minute))
                                if (!item.notify) add("без уведомления")
                                if (item.timerSec > 0) add("таймер ${item.timerSec / 60} мин")
                            }
                            Text(extra.joinToString(" · "), color = c.text.copy(alpha = .65f), fontSize = 12.sp)
                        }
                        TextButton(onClick = { itemDialog = idx }) { Text("Изменить", color = c.accent) }
                        TextButton(onClick = { items.removeAt(idx) }) { Text("✕", color = c.text) }
                    }
                }
            }
            OutlinedButton(onClick = { itemDialog = -1 }, modifier = Modifier.fillMaxWidth()) { Text("+ Добавить задачу", color = c.accent) }

            error?.let { Text(it, color = Color(0xFFD32F2F), fontSize = 13.sp) }
            Button(
                onClick = {
                    val n = name.trim()
                    when {
                        n.isEmpty() -> error = "Впиши название пресета"
                        items.isEmpty() -> error = "Добавь хотя бы одну задачу"
                        else -> onSave(n, items.toList())
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text("Сохранить пресет") }
            Spacer(Modifier.height(80.dp))
        }
    }

    itemDialog?.let { idx ->
        ItemDialog(
            initial = if (idx >= 0) items[idx] else null,
            onDismiss = { itemDialog = null },
            onSave = { item ->
                if (idx >= 0) items[idx] = item else items.add(item)
                itemDialog = null
            }
        )
    }
}

@Composable
private fun ItemDialog(initial: PresetItemEntity?, onDismiss: () -> Unit, onSave: (PresetItemEntity) -> Unit) {
    val c = LocalPanel.current
    val now = remember { LocalTime.now() }
    val time = rememberTimePickerState(initial?.hour ?: now.hour, initial?.minute ?: now.minute, true)
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var notify by remember { mutableStateOf(initial?.notify ?: true) }
    var timerMin by remember { mutableStateOf(if ((initial?.timerSec ?: 0) > 0) (initial!!.timerSec / 60).toString() else "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новая задача" else "Изменить задачу") },
        confirmButton = {
            TextButton(onClick = {
                val t = title.trim()
                if (t.isEmpty()) { error = "Впиши название"; return@TextButton }
                onSave(
                    PresetItemEntity(
                        id = initial?.id ?: 0L, presetId = initial?.presetId ?: 0L, title = t,
                        hour = time.hour, minute = time.minute, notify = notify,
                        timerSec = (timerMin.toIntOrNull() ?: 0).coerceIn(0, 24 * 60) * 60
                    )
                )
            }) { Text("Готово", color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it; error = null }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Время", fontWeight = FontWeight.SemiBold)
                TimeInput(state = time)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Показывать уведомление", modifier = Modifier.weight(1f))
                    Switch(notify, { notify = it })
                }
                OutlinedTextField(
                    timerMin, { timerMin = it.filter(Char::isDigit).take(4) },
                    label = { Text("Таймер после выполнения, минут (необязательно)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = Color(0xFFD32F2F), fontSize = 13.sp) }
            }
        }
    )
}
