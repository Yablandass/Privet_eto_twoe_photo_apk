@file:OptIn(ExperimentalMaterial3Api::class)

package app.planner.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import app.planner.data.PresetRunEntity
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

    val runsFlow = remember { repo.observeRuns() }
    val runs by runsFlow.collectAsStateWithLifecycle(emptyList())
    // Вопрос «обновить уже созданные задачи?» после правки пресета: номер пресета и подходящие применения
    var updateAsk by remember { mutableStateOf<Pair<Long, List<PresetRunEntity>>?>(null) }

    // Что сейчас открыто: список, редактор (новый или существующий) или окно применения
    var editing by remember { mutableStateOf<PresetEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf<PresetEntity?>(null) }

    if (creating || editing != null) {
        val p = editing
        PresetEditor(
            selfId = p?.id ?: 0L,
            initialName = p?.name ?: "",
            initialSeq = p?.sequential ?: false,
            initialItems = if (p == null) emptyList() else allItems.filter { it.presetId == p.id },
            others = presets.filter { it.id != (p?.id ?: 0L) },
            onCancel = { creating = false; editing = null },
            onSave = { name, seq, items ->
                val old = p
                val oldItems = if (p == null) emptyList() else allItems.filter { it.presetId == p.id }
                creating = false; editing = null
                scope.launch {
                    val id = repo.save(PresetEntity(id = old?.id ?: 0L, name = name, sequential = seq), items)
                    if (old == null) app.pushUndo { repo.delete(id) }
                    else {
                        app.pushUndo { repo.save(old, oldItems) }
                        // Предложить обновить будущие применения этого пресета
                        val today = LocalDate.now().toEpochDay()
                        val eligible = runs.filter { it.presetId == id && it.epochDay >= today }
                        if (eligible.isNotEmpty()) updateAsk = id to eligible
                    }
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
                    val raw = allItems.filter { it.presetId == p.id }
                    val its = if (p.sequential) raw else raw.sortedBy { it.hour * 60 + it.minute }
                    var menu by remember { mutableStateOf(false) }
                    Surface(Modifier.fillMaxWidth().padding(vertical = 3.dp), color = c.surface, shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                Text(p.name, color = c.text, fontWeight = FontWeight.Bold)
                                val range = if (its.isEmpty()) "пока пустой"
                                else if (p.sequential) "с ${timeText(its.first().hour, its.first().minute)} подряд · пунктов: ${its.size}"
                                else "${timeText(its.first().hour, its.first().minute)}–${timeText(its.last().hour, its.last().minute)} · пунктов: ${its.size}"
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

    updateAsk?.let { (presetId, eligible) ->
        val chosen = remember { mutableStateListOf<Long>().apply { addAll(eligible.map { it.id }) } }
        AlertDialog(
            onDismissRequest = { updateAsk = null },
            title = { Text("Обновить уже созданные задачи?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Пресет изменён. Выбери дни, где его надо применить заново. " +
                            "Задачи этих дней будут заменены новыми (отметки «выполнено» за эти дни сбросятся). " +
                            "Задачи, время которых уже прошло, не создаются.",
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    eligible.sortedBy { it.epochDay }.forEach { r ->
                        val d = LocalDate.ofEpochDay(r.epochDay)
                        val label = "%02d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(r.id in chosen, { on -> if (on) chosen.add(r.id) else chosen.remove(r.id) })
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ids = chosen.toList()
                    updateAsk = null
                    scope.launch {
                        val done = ArrayList<PresetRepo.UpdateResult>()
                        for (id in ids) repo.reapply(id)?.let { done.add(it) }
                        if (done.isNotEmpty()) {
                            Toast.makeText(ctx, "Обновлено дней: ${done.size}", Toast.LENGTH_SHORT).show()
                            app.pushUndo { done.reversed().forEach { repo.undoUpdate(it) } }
                        }
                    }
                }, enabled = chosen.isNotEmpty()) { Text("Обновить выбранные", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { updateAsk = null }) { Text("Не обновлять") } }
        )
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
                            "Если потом изменить пресет, приложение спросит, обновлять ли уже созданные задачи.",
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

/** Редактор пресета: название, режим, список задач и вложенных пресетов. */
@Composable
private fun PresetEditor(
    selfId: Long, initialName: String, initialSeq: Boolean, initialItems: List<PresetItemEntity>,
    others: List<PresetEntity>,
    onCancel: () -> Unit, onSave: (String, Boolean, List<PresetItemEntity>) -> Unit
) {
    val c = LocalPanel.current
    var name by remember { mutableStateOf(initialName) }
    var seq by remember { mutableStateOf(initialSeq) }
    val items = remember { mutableStateListOf<PresetItemEntity>().apply { addAll(initialItems) } }
    var itemDialog by remember { mutableStateOf<Int?>(null) }   // -1 — новая задача, иначе номер в списке
    var subDialog by remember { mutableStateOf<Int?>(null) }    // то же для вложенного пресета
    var error by remember { mutableStateOf<String?>(null) }

    // Системная кнопка «Назад» выходит из редактора без сохранения
    BackHandler { onCancel() }

    // Время начала каждой строки (минуты от полуночи): в режиме «подряд» считается от первой
    val starts = ArrayList<Int>()
    var cursor = 0
    items.forEachIndexed { i, it ->
        val at = if (seq && i > 0) cursor else it.hour * 60 + it.minute
        starts.add(at)
        cursor = at + it.durationMin
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(if (initialName.isEmpty() && initialItems.isEmpty()) "Новый пресет" else "Изменить пресет", onCancel, null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it; error = null }, label = { Text("Название (например, «Утро»)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Задачи идут подряд", color = c.text, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (seq) "Время задана только у первой. Остальные начинаются сразу после предыдущей."
                        else "У каждой задачи своё время.",
                        color = c.text.copy(alpha = .7f), fontSize = 12.sp
                    )
                }
                Switch(seq, { seq = it })
            }

            Text("Задачи", color = c.accent, fontWeight = FontWeight.Bold)
            val order = if (seq) items.indices.toList() else items.indices.sortedBy { starts[it] }
            if (order.isEmpty()) Text("Пока ни одной задачи.", color = c.text.copy(alpha = .7f))
            order.forEach { idx ->
                val item = items[idx]
                val isSub = item.subPresetId != 0L
                Surface(Modifier.fillMaxWidth(), color = c.surface, shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(if (isSub) "Пресет: ${item.title}" else item.title, color = c.text, fontWeight = FontWeight.SemiBold)
                            val st = starts[idx]
                            val extra = buildList {
                                add(timeText((st / 60) % 24, st % 60))
                                if (st >= 24 * 60) add("уйдёт за полночь, не создастся")
                                if (seq) add("${item.durationMin} мин")
                                if (!isSub && !item.notify) add("без уведомления")
                                if (!isSub && item.timerSec > 0) add("таймер ${item.timerSec / 60} мин")
                            }
                            Text(extra.joinToString(" · "), color = c.text.copy(alpha = .65f), fontSize = 12.sp)
                        }
                        if (seq) {
                            TextButton(onClick = {
                                if (idx > 0) { val a = items[idx]; items[idx] = items[idx - 1]; items[idx - 1] = a }
                            }, enabled = idx > 0) { Text("↑", color = c.accent) }
                            TextButton(onClick = {
                                if (idx < items.size - 1) { val a = items[idx]; items[idx] = items[idx + 1]; items[idx + 1] = a }
                            }, enabled = idx < items.size - 1) { Text("↓", color = c.accent) }
                        }
                        TextButton(onClick = { if (isSub) subDialog = idx else itemDialog = idx }) { Text("Изменить", color = c.accent) }
                        TextButton(onClick = { items.removeAt(idx) }) { Text("✕", color = c.text) }
                    }
                }
            }
            OutlinedButton(onClick = { itemDialog = -1 }, modifier = Modifier.fillMaxWidth()) { Text("+ Добавить задачу", color = c.accent) }
            OutlinedButton(onClick = { subDialog = -1 }, modifier = Modifier.fillMaxWidth()) { Text("+ Вставить другой пресет", color = c.accent) }

            error?.let { Text(it, color = Color(0xFFD32F2F), fontSize = 13.sp) }
            Button(
                onClick = {
                    val n = name.trim()
                    when {
                        n.isEmpty() -> error = "Впиши название пресета"
                        items.isEmpty() -> error = "Добавь хотя бы одну задачу"
                        else -> onSave(n, seq, items.toList())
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
            sequential = seq, showTime = !seq || (if (idx >= 0) idx == 0 else items.isEmpty()),
            candidates = null,
            onDismiss = { itemDialog = null },
            onSave = { item ->
                if (idx >= 0) items[idx] = item else items.add(item)
                itemDialog = null
            }
        )
    }
    subDialog?.let { idx ->
        ItemDialog(
            initial = if (idx >= 0) items[idx] else null,
            sequential = seq, showTime = !seq || (if (idx >= 0) idx == 0 else items.isEmpty()),
            candidates = others,
            onDismiss = { subDialog = null },
            onSave = { item ->
                if (idx >= 0) items[idx] = item else items.add(item)
                subDialog = null
            }
        )
    }
}

/** Окно задачи пресета. Если [candidates] задан — это вставка вложенного пресета. */
@Composable
private fun ItemDialog(
    initial: PresetItemEntity?, sequential: Boolean, showTime: Boolean, candidates: List<PresetEntity>?,
    onDismiss: () -> Unit, onSave: (PresetItemEntity) -> Unit
) {
    val c = LocalPanel.current
    val now = remember { LocalTime.now() }
    val time = rememberTimePickerState(initial?.hour ?: now.hour, initial?.minute ?: now.minute, true)
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var notify by remember { mutableStateOf(initial?.notify ?: true) }
    var timerMin by remember { mutableStateOf(if ((initial?.timerSec ?: 0) > 0) (initial!!.timerSec / 60).toString() else "") }
    var durMin by remember { mutableStateOf((initial?.durationMin ?: 30).toString()) }
    var chosen by remember { mutableStateOf(initial?.subPresetId ?: 0L) }
    var error by remember { mutableStateOf<String?>(null) }
    val isSub = candidates != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSub) "Вставить пресет" else if (initial == null) "Новая задача" else "Изменить задачу") },
        confirmButton = {
            TextButton(onClick = {
                val dur = (durMin.toIntOrNull() ?: 30).coerceIn(1, 24 * 60)
                if (isSub) {
                    val pick = candidates!!.firstOrNull { it.id == chosen }
                    if (pick == null) { error = "Выбери пресет"; return@TextButton }
                    onSave(
                        PresetItemEntity(
                            id = initial?.id ?: 0L, presetId = initial?.presetId ?: 0L, title = pick.name,
                            hour = time.hour, minute = time.minute, subPresetId = pick.id, durationMin = dur
                        )
                    )
                } else {
                    val t = title.trim()
                    if (t.isEmpty()) { error = "Впиши название"; return@TextButton }
                    onSave(
                        PresetItemEntity(
                            id = initial?.id ?: 0L, presetId = initial?.presetId ?: 0L, title = t,
                            hour = time.hour, minute = time.minute, notify = notify,
                            timerSec = (timerMin.toIntOrNull() ?: 0).coerceIn(0, 24 * 60) * 60,
                            durationMin = dur
                        )
                    )
                }
            }) { Text("Готово", color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isSub) {
                    if (candidates!!.isEmpty()) Text("Других пресетов пока нет. Сначала создай ещё один.")
                    else {
                        Text("Какой пресет вставить?", fontWeight = FontWeight.SemiBold)
                        candidates.forEach { p ->
                            Row(
                                Modifier.fillMaxWidth().clickable { chosen = p.id; error = null },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(chosen == p.id, { chosen = p.id; error = null })
                                Text(p.name)
                            }
                        }
                        Text("Его задачи встанут по порядку от времени этой строки.", fontSize = 12.sp)
                    }
                } else {
                    OutlinedTextField(title, { title = it; error = null }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (showTime) {
                    Text(if (sequential) "Время начала (первой задачи)" else "Время", fontWeight = FontWeight.SemiBold)
                    TimeInput(state = time)
                }
                if (sequential) {
                    OutlinedTextField(
                        durMin, { durMin = it.filter(Char::isDigit).take(4) },
                        label = { Text("Сколько минут занимает") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!isSub) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Показывать уведомление", modifier = Modifier.weight(1f))
                        Switch(notify, { notify = it })
                    }
                    OutlinedTextField(
                        timerMin, { timerMin = it.filter(Char::isDigit).take(4) },
                        label = { Text("Таймер после выполнения, минут (необязательно)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let { Text(it, color = Color(0xFFD32F2F), fontSize = 13.sp) }
            }
        }
    )
}
