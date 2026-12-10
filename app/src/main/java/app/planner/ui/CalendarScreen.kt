@file:OptIn(ExperimentalMaterial3Api::class)

package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.AppViewModel
import app.planner.data.EventEntity
import app.planner.data.EventRepo
import app.planner.data.OccView
import app.planner.data.PresetRepo
import app.planner.data.Status
import app.planner.data.TaskEntity
import app.planner.data.TaskRepo
import app.planner.logic.EventColors
import app.planner.logic.EventLogic
import app.planner.logic.Repeat
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

private val RU = Locale("ru")

private fun epochDayOf(millis: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()

/**
 * Будущие повторы задач хранятся не как записи, а как правило. Чтобы календарь показывал их заранее,
 * достраиваем «виртуальные» срабатывания по правилу (id = -1, только для просмотра).
 * Прошлые дни не достраиваем: там показываем только то, что реально было.
 */
private fun withProjected(stored: List<OccView>, tasks: List<TaskEntity>, from: Long, to: Long, zone: ZoneId): List<OccView> {
    val have = stored.map { it.taskId to it.dueMillis }.toHashSet()
    val now = System.currentTimeMillis()
    val out = stored.toMutableList()
    for (t in tasks) {
        var next: Long? = Repeat.nextDue(t.rule(), maxOf(from, now) - 1, zone)
        var n = 0
        while (n < 62) {
            val due: Long = next ?: break
            if (due >= to) break
            if (Pair(t.id, due) !in have) {
                out += OccView(-1L, t.id, t.title, due, Status.PENDING, null, t.timerSec, t.notify, t.alarm, t.repeatType)
            }
            next = Repeat.nextDue(t.rule(), due, zone)
            n++
        }
    }
    return out.sortedBy { it.dueMillis }
}

/** Календарь: месяц сеткой, нажатие на день показывает события и задачи этого дня. */
@Composable
fun CalendarScreen(app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext
    val repo = remember { TaskRepo(ctx) }
    val eventRepo = remember { EventRepo(ctx) }
    val presetRepo = remember { PresetRepo(ctx) }
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }

    var offset by rememberSaveable { mutableIntStateOf(0) }                 // сдвиг от текущего месяца
    var selected by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val ym = remember(offset) { YearMonth.now().plusMonths(offset.toLong()) }
    val from = remember(ym) { ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() }
    val to = remember(ym) { ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() }

    val storedFlow = remember(ym) { repo.observeRange(from, to) }
    val stored by storedFlow.collectAsStateWithLifecycle(emptyList())
    val tasksFlow = remember { repo.observeTasks() }
    val tasks by tasksFlow.collectAsStateWithLifecycle(emptyList())
    val eventsFlow = remember { eventRepo.observeAll() }
    val events by eventsFlow.collectAsStateWithLifecycle(emptyList())
    val presetsFlow = remember { presetRepo.observePresets() }
    val presets by presetsFlow.collectAsStateWithLifecycle(emptyList())
    val runsFlow = remember { presetRepo.observeRuns() }
    val runs by runsFlow.collectAsStateWithLifecycle(emptyList())
    val runTasksFlow = remember { presetRepo.observeRunTasks() }
    val runTasks by runTasksFlow.collectAsStateWithLifecycle(emptyList())
    val runOf = remember(runTasks) { runTasks.associate { it.taskId to it.runId } }
    val runName = remember(runs) { runs.associate { it.id to it.name } }

    val byDay = remember(stored, tasks, ym) { withProjected(stored, tasks, from, to, zone).groupBy { epochDayOf(it.dueMillis, zone) } }
    val today = LocalDate.now().toEpochDay()

    // Окно создания/правки события: null — закрыто
    var dialog by remember { mutableStateOf<EventDialogState?>(null) }
    var pickPreset by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Календарь", onBack, onHome)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            // Переключатель месяцев
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { offset-- }) { Text("‹", color = c.accent, fontSize = 28.sp) }
                Text(
                    ym.month.getDisplayName(TextStyle.FULL_STANDALONE, RU).replaceFirstChar { it.uppercase() } + " " + ym.year,
                    color = c.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center
                )
                TextButton(onClick = { offset++ }) { Text("›", color = c.accent, fontSize = 28.sp) }
            }
            if (offset != 0 || selected != today) {
                TextButton(onClick = { offset = 0; selected = today }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Сегодня", color = c.accent)
                }
            }

            // Названия дней недели
            Row {
                listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                    Text(it, color = c.text.copy(alpha = .6f), fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                }
            }

            // Сетка дней
            val lead = ym.atDay(1).dayOfWeek.value - 1
            val days = ym.lengthOfMonth()
            val rows = (lead + days + 6) / 7
            for (r in 0 until rows) {
                Row {
                    for (col in 0..6) {
                        val day = r * 7 + col - lead + 1
                        if (day in 1..days) {
                            val epoch = ym.atDay(day).toEpochDay()
                            DayCell(
                                day = day, isToday = epoch == today, isSelected = epoch == selected,
                                items = byDay[epoch].orEmpty(),
                                firstEventColor = events.firstOrNull { EventLogic.occursOn(it, epoch) }?.colorIdx,
                                modifier = Modifier.weight(1f),
                                onClick = { selected = epoch }
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dayHeader(selected), color = c.accent, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { pickPreset = true }, enabled = presets.isNotEmpty()) { Text("Пресет", color = c.accent) }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = { dialog = EventDialogState(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) { Text("+ Событие") }
            }

            // События дня: выше задач, потому что события важнее
            val dayEvents = events.filter { EventLogic.occursOn(it, selected) }.sortedBy { it.hour * 60 + it.minute }
            dayEvents.forEach { e ->
                EventRow(
                    e,
                    onToggle = { scope.launch { eventRepo.setDone(e.id, !e.done) } },
                    onEdit = { dialog = EventDialogState(e) },
                    onDelete = {
                        scope.launch {
                            val snap = eventRepo.delete(e.id)
                            if (snap != null) app.pushUndo { eventRepo.restore(snap) }
                        }
                    }
                )
            }

            val list = byDay[selected].orEmpty()
            if (dayEvents.isEmpty() && list.isEmpty()) {
                Text("На этот день ничего нет.", color = c.text.copy(alpha = .7f), modifier = Modifier.padding(vertical = 12.dp))
            }
            // Применённые пресеты: одна свёрнутая строка с названием и временем, раскрывается в список задач
            val groups = list.filter { it.id >= 0 && runOf[it.taskId] != null }.groupBy { runOf.getValue(it.taskId) }
            groups.forEach { (runId, occs) ->
                PresetGroup(
                    runId = runId, name = runName[runId] ?: "Пресет", occs = occs,
                    onDelete = {
                        scope.launch {
                            val snap = presetRepo.removeRun(runId)
                            if (snap != null) app.pushUndo { presetRepo.restoreRun(snap) }
                        }
                    }
                ) { o -> TaskRowFor(o, repo, app) }
            }
            list.filter { it.id < 0 || runOf[it.taskId] == null }.forEach { o ->
                if (o.id < 0) ProjectedRow(o) else TaskRowFor(o, repo, app)
            }
            Spacer(Modifier.height(96.dp))
        }
    }

    if (pickPreset) {
        PresetPickerDialog(
            presets = presets, dayTitle = dayHeader(selected),
            onDismiss = { pickPreset = false },
            onPick = { p ->
                pickPreset = false
                scope.launch {
                    val r = presetRepo.apply(p.id, selected) ?: return@launch
                    val msg = when {
                        r.created == 0 -> "Ничего не создано: время всех задач уже прошло"
                        r.skipped > 0 -> "Создано задач: ${r.created}. Пропущено (время прошло): ${r.skipped}"
                        else -> "Создано задач: ${r.created}"
                    }
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                    if (r.created > 0) app.pushUndo { presetRepo.removeRun(r.runId) }
                }
            }
        )
    }

    dialog?.let { st ->
        EventDialog(
            initial = st.event,
            epochDay = st.event?.epochDay ?: selected,
            onDismiss = { dialog = null },
            onSave = { e ->
                dialog = null
                scope.launch {
                    val old = st.event
                    val id = eventRepo.save(e)
                    // Undo: новое событие удаляем, старое возвращаем в прежнем виде
                    if (old == null) app.pushUndo { eventRepo.delete(id) } else app.pushUndo { eventRepo.restore(old) }
                }
            }
        )
    }
}

/** Применение пресета на выбранный день прямо из календаря. */
@Composable
private fun PresetPickerDialog(
    presets: List<app.planner.data.PresetEntity>, dayTitle: String,
    onPick: (app.planner.data.PresetEntity) -> Unit, onDismiss: () -> Unit
) {
    val c = LocalPanel.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Применить пресет") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("День: $dayTitle", fontSize = 12.sp)
                presets.forEach { p ->
                    TextButton(onClick = { onPick(p) }, modifier = Modifier.fillMaxWidth()) {
                        Text(p.name, color = c.accent, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Строка задачи с действиями: отметить, пропустить, удалить (с возможностью вернуть). */
@Composable
private fun TaskRowFor(o: OccView, repo: TaskRepo, app: AppViewModel) {
    val scope = rememberCoroutineScope()
    var late by remember { mutableStateOf(false) }
    if (late) LateDialog(o, repo, app) { late = false }
    OccRow(
        o,
        onLate = { late = true },
        onToggle = { scope.launch { if (o.status == Status.DONE) repo.reopen(o.id) else repo.complete(o.id, false) } },
        onSkip = { scope.launch { repo.skip(o.id) } },
        onDelete = {
            scope.launch {
                val snap = repo.delete(o.taskId)
                if (snap != null) app.pushUndo { repo.restore(snap) }
            }
        }
    )
}

/** Группа задач от одного применения пресета. Свёрнута: название, время от и до, сколько выполнено. */
@Composable
private fun PresetGroup(runId: Long, name: String, occs: List<OccView>, onDelete: () -> Unit, row: @Composable (OccView) -> Unit) {
    val c = LocalPanel.current
    var open by rememberSaveable(runId) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val sorted = occs.sortedBy { it.dueMillis }
    val done = sorted.count { it.status == Status.DONE }
    val fmt = SimpleDateFormat("HH:mm", RU)
    Surface(Modifier.fillMaxWidth().padding(vertical = 3.dp), color = c.surface, shape = RoundedCornerShape(14.dp)) {
        Column {
            Row(Modifier.clickable { open = !open }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (open) "▾" else "▸", color = c.accent, fontSize = 18.sp)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Text(name, color = c.text, fontWeight = FontWeight.Bold)
                    Text(
                        "${fmt.format(Date(sorted.first().dueMillis))}–${fmt.format(Date(sorted.last().dueMillis))} · выполнено $done из ${sorted.size}",
                        color = c.text.copy(alpha = .65f), fontSize = 12.sp
                    )
                }
                Box {
                    TextButton(onClick = { menu = true }) { Text("⋮", color = c.text, fontSize = 20.sp) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Удалить всю цепочку") }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            if (open) {
                Column(Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) { sorted.forEach { row(it) } }
            }
        }
    }
}

/** Что показывает окно события: null — создаём новое, иначе правим это. */
private class EventDialogState(val event: EventEntity?)

private fun dayHeader(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)).replaceFirstChar { it.uppercase() }

@Composable
private fun DayCell(
    day: Int, isToday: Boolean, isSelected: Boolean, items: List<OccView>, firstEventColor: Int?,
    modifier: Modifier, onClick: () -> Unit
) {
    val c = LocalPanel.current
    val bg = when {
        isSelected -> c.accent
        isToday -> c.surface
        else -> Color.Transparent
    }
    val fg = if (isSelected) Color.White else c.text
    val hasPending = items.any { it.status == Status.PENDING || it.status == Status.SNOOZED }
    Box(
        modifier.padding(2.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(day.toString(), color = fg, fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Normal)
        if (items.isNotEmpty() || firstEventColor != null) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                // Точка задач: яркая, если есть невыполненное; блёклая, если всё отмечено
                if (items.isNotEmpty()) {
                    Box(
                        Modifier.size(6.dp).clip(CircleShape)
                            .background((if (isSelected) Color.White else c.accent).copy(alpha = if (hasPending) 1f else .35f))
                    )
                }
                // Точка события — цвета самого события
                if (firstEventColor != null) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Color(EventColors.argb(firstEventColor))))
                }
            }
        }
    }
}

@Composable
private fun EventRow(e: EventEntity, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val c = LocalPanel.current
    var menu by remember { mutableStateOf(false) }
    val struck = e.done && !e.birthday
    Surface(Modifier.fillMaxWidth().padding(vertical = 3.dp), color = c.surface, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(Color(EventColors.argb(e.colorIdx))))
            if (e.birthday) {
                Text("🎂", fontSize = 20.sp, modifier = Modifier.padding(horizontal = 12.dp))
            } else {
                Checkbox(
                    checked = e.done, onCheckedChange = { onToggle() },
                    colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.text.copy(alpha = .6f))
                )
            }
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    e.title, color = c.text.copy(alpha = if (struck) .55f else 1f), fontWeight = FontWeight.SemiBold,
                    textDecoration = if (struck) TextDecoration.LineThrough else null
                )
                val extras = buildList {
                    add("%02d:%02d".format(e.hour, e.minute))
                    if (e.birthday) add("день рождения")
                    if (e.remindMin >= 0) add(EventLogic.remindLabel(e.remindMin))
                }
                Text(extras.joinToString(" · "), color = c.text.copy(alpha = .65f), fontSize = 12.sp)
                if (e.description.isNotBlank()) Text(e.description, color = c.text.copy(alpha = .8f), fontSize = 13.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = c.text, fontSize = 20.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Изменить") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Удалить") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

/** Окно создания и правки события. Дата — выбранный в календаре день. */
@Composable
private fun EventDialog(initial: EventEntity?, epochDay: Long, onDismiss: () -> Unit, onSave: (EventEntity) -> Unit) {
    val c = LocalPanel.current
    val now = remember { LocalTime.now() }
    val time = rememberTimePickerState(
        initialHour = initial?.hour ?: now.hour, initialMinute = initial?.minute ?: now.minute, is24Hour = true
    )
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var colorIdx by remember { mutableIntStateOf(initial?.colorIdx ?: 0) }
    var remind by remember { mutableIntStateOf(initial?.remindMin ?: 0) }
    var birthday by remember { mutableStateOf(initial?.birthday ?: false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новое событие" else "Изменить событие") },
        confirmButton = {
            TextButton(onClick = {
                val t = title.trim()
                if (t.isEmpty()) { error = "Впиши название"; return@TextButton }
                onSave(
                    EventEntity(
                        id = initial?.id ?: 0L, title = t, description = description.trim(), epochDay = epochDay,
                        hour = time.hour, minute = time.minute, colorIdx = colorIdx, remindMin = remind,
                        done = initial?.done ?: false, birthday = birthday
                    )
                )
            }) { Text("Сохранить", color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Дата: " + dayHeader(epochDay) + ". Чтобы выбрать другую, закрой окно и нажми на нужный день.", fontSize = 12.sp)
                OutlinedTextField(title, { title = it; error = null }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Описание") }, modifier = Modifier.fillMaxWidth())

                Text("Время", fontWeight = FontWeight.SemiBold)
                TimeInput(state = time)

                Text("Цвет", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EventColors.list.forEachIndexed { i, argb ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(argb))
                                .border(if (i == colorIdx) 3.dp else 0.dp, c.text, CircleShape)
                                .clickable { colorIdx = i }
                        )
                    }
                }

                Text("Напоминание", fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EventLogic.REMIND_OPTIONS.forEach { m ->
                        FilterChip(selected = remind == m, onClick = { remind = m }, label = { Text(EventLogic.remindLabel(m)) })
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("День рождения (каждый год)", modifier = Modifier.weight(1f))
                    Switch(birthday, { birthday = it })
                }
                error?.let { Text(it, color = Color(0xFFD32F2F), fontSize = 13.sp) }
            }
        }
    )
}

/** Будущее срабатывание по расписанию: показываем, но отмечать пока нельзя (его ещё не было). */
@Composable
private fun ProjectedRow(o: OccView) {
    val c = LocalPanel.current
    val time = SimpleDateFormat("HH:mm", RU).format(Date(o.dueMillis))
    Surface(Modifier.fillMaxWidth().padding(vertical = 3.dp), color = c.surface, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp, 10.dp)) {
            Text(o.title, color = c.text, fontWeight = FontWeight.SemiBold)
            val extra = buildList {
                add(time); add("по расписанию")
                if (o.alarm) add("будильник")
            }
            Text(extra.joinToString(" · "), color = c.text.copy(alpha = .65f), fontSize = 12.sp)
        }
    }
}
